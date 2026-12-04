package nl.lrvdlinden.bingr

/**
 * Build 208: bezette provider-stream: automatisch naar een andere server van het account. Pure logica zonder Android,
 * met unittests (tools/test/Build208LogicTest.kt). Dezelfde regels gelden op Apple en op het web.
 *
 * - "Bezet" = de verbindingslimiet van de IPTV-provider (Xtream `max_connections` / `active_cons`). Dit staat los van
 *   de streamlimiet van het Bingr-account (403 stream_limit, "Too many people are watching"): dat blijft zoals het is.
 * - De eigen lopende stream telt mee in `active_cons`. Wordt hij door de nieuwe start vervangen (zelfde speler, zelfde
 *   server), dan komt zijn verbinding vrij. Streams die blijven doorspelen (multiview) tellen altijd mee, ook als
 *   `active_cons` van de provider achterloopt.
 * - Er wordt gecontroleerd VOORDAT de huidige stream wordt gestopt. Deze logica stopt of pauzeert nooit iets.
 */
object Build208Logic {
    /** Provider-HTTP-codes die op een verbindingslimiet duiden (te veel verbindingen / te veel verzoeken). */
    val BUSY_HTTP_CODES: Set<Int> = setOf(429, 509, 884)

    fun statusMeansBusy(code: Int): Boolean = code in BUSY_HTTP_CODES

    /**
     * Is er geen vrije verbinding meer? [max] <= 0 = onbekend of onbeperkt (nooit bezet). [replacedOwn]: eigen
     * streams op deze server die door de nieuwe start worden vervangen (komen vrij). [keptOwn]: eigen streams die
     * blijven doorspelen (minimaal zoveel verbindingen zijn dus in gebruik, ook als de provider het nog niet meldt).
     */
    fun isBusy(max: Int, active: Int, replacedOwn: Int = 0, keptOwn: Int = 0, recentlyReleased: Int = 0): Boolean {
        if (max <= 0) return false
        val inUse = maxOf(active - maxOf(replacedOwn, 0) - maxOf(recentlyReleased, 0), maxOf(keptOwn, 0), 0)
        return inUse >= max
    }

    // Build 221 (punt 5): providers laten `active_cons` 30-60 s achterlopen. Een net gestopte of vervangen eigen stream op
    // dezelfde provider (server + gebruiker) telt daarom ~60 s niet mee; een tweede, verse controle (zonder cache, na ~3 s)
    // gaat vooraf aan de melding. Zelfde regels als Apple en web.
    const val RELEASE_GRACE_MS = 60_000L
    const val RECHECK_DELAY_MS = 3_000L
    /** Een kijkregel uit list_streams met last_ping ouder dan dit telt niet meer mee. */
    const val WATCHER_STALE_MS = 90_000L

    /** Aantal eigen streams (tijdstippen van stoppen/vervangen, ms) dat binnen [graceMs] voor [now] is gestopt. */
    fun recentStops(stoppedAt: List<Long>, now: Long, graceMs: Long = RELEASE_GRACE_MS): Int =
        stoppedAt.count { now - it in 0..graceMs }

    /** "1/1" voor de melding en het logboek; leeg als de limiet onbekend is. */
    fun counts(max: Int, active: Int): String = if (max > 0) "${maxOf(active, 0)}/$max" else ""

    /** Wie kijkt er nu (uit device-auth list_streams). */
    data class Watcher(val deviceName: String, val profileName: String, val title: String, val lastPingMs: Long?, val thisDevice: Boolean)

    /** Alleen wie nog pingt (last_ping <= 90 s oud; onbekend telt mee), eigen apparaat eerst niet bevoordeeld: volgorde blijft. */
    fun activeWatchers(all: List<Watcher>, nowMs: Long): List<Watcher> =
        all.filter { it.lastPingMs == null || nowMs - it.lastPingMs <= WATCHER_STALE_MS }

    /**
     * Regel "<profiel> op <apparaat> kijkt <titel>": [format] krijgt (profiel, apparaat, titel) en zet de vertaalde zin
     * in elkaar; het eigen apparaat heet [thisDeviceLabel] ("dit apparaat"). Een leeg profiel valt terug op het apparaat,
     * een lege titel wordt "?".
     */
    fun watcherLine(w: Watcher, thisDeviceLabel: String, format: (String, String, String) -> String): String {
        val device = if (w.thisDevice) thisDeviceLabel else w.deviceName.ifBlank { "?" }
        val profile = w.profileName.ifBlank { device }
        val title = w.title.ifBlank { "?" }
        return format(profile, device, title)
    }

    enum class Status { FREE, BUSY, UNAVAILABLE }

    /** Eén server met wat bekend is over de gezochte titel daarop. */
    data class Candidate(
        val id: String,
        val name: String,
        /** de titel staat op deze server (en is te starten) */
        val hasTitle: Boolean,
        /** de server is bezet (provider-limiet bereikt) */
        val busy: Boolean,
        /** providerlimiet en actieve verbindingen zoals de laatste controle ze meldde (0 = onbekend) */
        val max: Int = 0,
        val active: Int = 0,
    )

    /** Eerste server (op volgorde) met de titel en een vrije stream; de oorspronkelijke server en bekend-bezette overslaan. */
    fun pickNext(candidates: List<Candidate>, originalID: String, knownBusy: Set<String> = emptySet()): Candidate? =
        candidates.firstOrNull { c ->
            !c.id.equals(originalID, ignoreCase = true) &&
                knownBusy.none { it.equals(c.id, ignoreCase = true) } &&
                c.hasTitle && !c.busy
        }

    data class Row(val serverName: String, val status: Status, val max: Int = 0, val active: Int = 0)

    /** De lijst "geprobeerde servers" voor de melding: eerst de oorspronkelijke, daarna de rest op volgorde. */
    fun report(original: Candidate, others: List<Candidate>): List<Row> =
        listOf(Row(original.name, Status.BUSY, original.max, original.active)) + others.filter { !it.id.equals(original.id, ignoreCase = true) }
            .map { Row(it.name, if (!it.hasTitle) Status.UNAVAILABLE else if (it.busy) Status.BUSY else Status.FREE, it.max, it.active) }

    sealed class Outcome {
        /** Gewoon afspelen zoals gevraagd (niet bezet, of niet te controleren). */
        object Proceed : Outcome()
        /** Afspelen via een andere server; [bannerFrom] en [bannerTo] zijn de servernamen voor de banner. */
        data class Switch(val serverID: String, val bannerFrom: String, val bannerTo: String) : Outcome()
        /** Niets vrij: melding met deze rijen. */
        data class AllBusy(val rows: List<Row>) : Outcome()
    }

    /**
     * Beslissing voor een start: [original] bezet? Dan de eerste vrije server met de titel, anders de melding.
     * [original] bezet = [originalBusy]; [others] in volgorde van voorkeur.
     */
    fun decide(original: Candidate, originalBusy: Boolean, others: List<Candidate>): Outcome {
        if (!originalBusy) return Outcome.Proceed
        val next = pickNext(others, original.id)
        if (next != null) return Outcome.Switch(next.id, original.name, next.name)
        return Outcome.AllBusy(report(original, others))
    }

    /** Alleen als er een zoekopdracht nodig is: geen alternatieven zoeken voor wat nooit kan (stremio, terugkijken). */
    fun canSearchAlternatives(type: String, hasStremio: Boolean, isReplay: Boolean): Boolean =
        !hasStremio && !isReplay && type in setOf("LIVE", "MOVIE", "EPISODE")

    /** Welke tekstvariant: speelt er nog iets dat doorspeelt? */
    fun bodyKind(somethingPlaying: Boolean): BodyKind = if (somethingPlaying) BodyKind.KEEPS_PLAYING else BodyKind.TRY_LATER
    enum class BodyKind { KEEPS_PLAYING, TRY_LATER }

    /** De cache van de providerlimiet mag worden gebruikt (nog verser dan [maxAgeMs] en niet bezet) om niet vooraf te hoeven wachten. */
    fun cacheUsable(ageMs: Long, busy: Boolean, maxAgeMs: Long = 15_000L): Boolean = !busy && ageMs in 0..maxAgeMs
}
