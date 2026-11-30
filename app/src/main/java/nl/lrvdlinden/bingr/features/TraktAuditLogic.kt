package nl.lrvdlinden.bingr

/**
 * Trakt-audit: pure logica (zonder Android, getest in tools/test/TraktAuditLogicTest.kt).
 *
 * - [skipReason]: waarom Trakt niet meedoet terwijl er wel een koppeling is (voor een zichtbare melding in de speler).
 * - [episodeIncomplete]: een aflevering zonder seizoen of aflevering mag nooit als film naar Trakt (tmdb-id's van series
 *   en films zijn andere reeksen: dat markeert een andere film als gezien).
 * - [pickLenient]: zoektreffer bij Trakt; bij een serie telt een enkele treffer met precies dezelfde titel ook als het
 *   jaar van de aanbieder afwijkt (aanbieders zetten bij series vaak het jaar van het laatste seizoen).
 * - [shouldMarkFromPlayer]: elke keer kijken tot de gezien-grens gaat één keer naar Trakt, ook bij opnieuw kijken
 *   (zoals Apple en web), niet alleen de eerste keer dat het lokaal als gezien werd gemarkeerd.
 */
object TraktAuditLogic {
    enum class Skip { PROFILE, PLAN, SCROBBLE_OFF }

    /** null = alles in orde, of geen Trakt-koppeling (dan valt er niets te melden). Volgorde: profiel, abonnement, schakelaar. */
    fun skipReason(linked: Boolean, profileAllowed: Boolean, entitled: Boolean, scrobbleEnabled: Boolean): Skip? = when {
        !linked -> null
        !profileAllowed -> Skip.PROFILE
        !entitled -> Skip.PLAN
        !scrobbleEnabled -> Skip.SCROBBLE_OFF
        else -> null
    }

    fun episodeIncomplete(isEpisode: Boolean, season: Int?, episode: Int?): Boolean =
        isEpisode && (season == null || episode == null)

    /** Per reden hooguit één melding per app-start (een kinderprofiel krijgt niet bij elke aflevering dezelfde melding). */
    class Once {
        private val seen = HashSet<Skip>()
        @Synchronized fun first(s: Skip): Boolean = seen.add(s)
    }

    /**
     * Beste treffer: eerst zoals [Build154Logic.Search.pick] (titel en jaar ±1). Alleen bij een serie met jaar, zonder zulke
     * treffer: de enige treffer met precies deze titel, als het jaar van de aanbieder niet vóór het begin van de serie ligt
     * (een latere serie met dezelfde naam is een andere serie).
     */
    fun <T> pickLenient(title: String, year: Int?, show: Boolean, hits: List<T>, t: (T) -> String?, y: (T) -> Int?): T? {
        val S = Build154Logic.Search
        S.pick(title, year, hits, t, y)?.let { return it }
        if (!show || year == null || year <= 0) return null
        val same = hits.filter { S.accept(title, null, t(it), y(it)) }
        val one = same.singleOrNull() ?: return null
        val start = y(one)
        return if (start == null || year >= start - 1) one else null
    }

    /** [markedFor]: id van het item waarvoor in deze kijksessie al naar Trakt is doorgegeven (null = nog niet). */
    fun shouldMarkFromPlayer(markedFor: String?, itemID: String): Boolean = markedFor != itemID

    // MARK: build 206 (Trakt-documentatie gelezen op developer.trakt.tv)

    /** OAuth (device code, token, verversen, intrekken) gaat naar auth.trakt.tv; api.trakt.tv alleen als terugval. */
    const val OAUTH_PRIMARY = "https://auth.trakt.tv"
    const val OAUTH_FALLBACK = "https://api.trakt.tv"

    /**
     * Terugvallen op de andere OAuth-host? Alleen bij een netwerkfout (status null) of een 5xx. Een antwoord als
     * 400 `invalid_grant` is een echt antwoord van Trakt: dat wordt niet bij een andere host herhaald.
     */
    fun oauthFallback(status: Int?): Boolean = status == null || status in 500..599

    /** 400 met `invalid_grant` (bijv. "session not found": tokens van vóór de Trakt-migratie). */
    fun isInvalidGrant(status: Int?, body: String?): Boolean =
        status == 400 && body != null && body.contains("invalid_grant", ignoreCase = true)

    /**
     * Opnieuw koppelen met Trakt nodig na een mislukte verversing: `invalid_grant` bij een poging, of elke poging
     * een definitieve weigering (400/401/403). Netwerkfouten en 5xx alleen: later opnieuw proberen.
     */
    fun refreshNeedsReauth(statuses: List<Int?>, bodies: List<String?>): Boolean {
        if (statuses.indices.any { isInvalidGrant(statuses[it], bodies.getOrNull(it)) }) return true
        return statuses.isNotEmpty() && statuses.all { it != null && (it == 400 || it == 401 || it == 403) }
    }

    /**
     * Scrobble-stop onder 1%: Trakt antwoordt 422 (te weinig voortgang). Bewust overgeslagen, geen fout.
     * [progress] in procenten (0..100).
     */
    fun scrobbleStopIgnorable(action: String, status: Int, progress: Double): Boolean =
        action.equals("stop", ignoreCase = true) && status == 422 && progress < 1.0

    /** User-Agent voor Trakt-aanvragen. */
    fun userAgent(version: String): String = "Bingr/" + version.trim().ifEmpty { "1" }

    /**
     * Build 206: wat lokaal gezien is, is leidend; Trakt is alleen een extra laag. Gezien = lokaal gezien, of (alleen als Trakt
     * meedoet: gekoppeld, hoofdprofiel, Lifetime) een treffer van Trakt. Zonder token, na uitloggen of na `invalid_grant`
     * verandert er dus niets aan wat lokaal gezien is.
     */
    fun watchedWith(local: Boolean, traktOn: Boolean, traktHit: Boolean): Boolean = local || (traktOn && traktHit)

    /** Build 206: hervatpunt: lokaal eerst, Trakt alleen als er lokaal niets is; zonder beide 0. */
    fun resumeFraction(local: Double?, trakt: Double?): Double = local ?: trakt ?: 0.0

    /**
     * Build 206: vergelijkingswaarde van /sync/last_activities per onderdeel (movies.watched_at, episodes.watched_at,
     * movies.paused_at, episodes.paused_at, watchlist.updated_at) in plaats van alleen `all` (dat ook bij waarderingen en
     * lijsten verandert). Zijn alle onderdelen onbekend, dan terugval op [all].
     */
    fun activitySignature(all: String?, parts: List<String?>): String? {
        if (parts.all { it.isNullOrEmpty() }) return all
        return parts.joinToString("|") { it ?: "" }
    }

    /** Sleutels van de plays in één geschiedenis-aanvraag: titel-id + seizoen-aflevering (of film) + watched_at. */
    fun playKeys(idKey: String, eps: List<Pair<Int, Int>>?, at: String): List<String> =
        if (eps == null) listOf("$idKey|m|$at") else eps.map { "$idKey|${it.first}-${it.second}|$at" }.distinct()

    /**
     * Dubbele plays in de wachtrij: dezelfde titel/aflevering met hetzelfde `watched_at` wordt niet twee keer naar
     * Trakt gestuurd (Trakt telt anders twee plays). True = alles zat al in [sent] (overslaan); anders worden de
     * sleutels onthouden.
     */
    fun alreadySent(sent: MutableSet<String>, keys: List<String>): Boolean {
        if (keys.isNotEmpty() && keys.all { it in sent }) return true
        sent.addAll(keys)
        return false
    }
}
