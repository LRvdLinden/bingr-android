package nl.lrvdlinden.bingr

/**
 * Build 221 (versie 1.1.7), pure logica zonder Android (unittests: tools/test/Build221LogicTest.kt):
 *
 * 1. Mijn lijst over server-ids heen: een titel telt als "in Mijn lijst" als hij onder een andere server-id staat
 *    (bijvoorbeeld toegevoegd via Bingr Track als `<server>|tmdb-movie-123`, of op een andere server), herkend op
 *    TMDB-id of genormaliseerde titel (+ jaar ±1, zelfde soort). Verwijderen haalt alle schrijfwijzen weg.
 * 2. Sync Mijn lijst <-> Trakt-kijklijst ("Beginnen met kijken" in Trakt en Bingr Track), twee kanten op, drie-weg met de
 *    stand van de vorige sync: toevoegen = samenvoegen, verwijderen volgt op de andere kant en komt niet terug.
 * 3. Home met Trakt gekoppeld: "Voor jou" uit Trakt-aanbevelingen en een rij "Populair" onder de Top 10.
 *
 * Contract met de andere platforms: docs/SYNC221.md in iptv-ios-appletv (sleutel `<server-id>|tmdb-movie-<id>` /
 * `<server-id>|tmdb-tv-<id>`, referentie van een titel in de sync: `tmdb-movie-<id>` / `tmdb-tv-<id>`).
 */
object Build221Logic {
    private val X = AllServersLogic

    // MARK: 1. Mijn lijst over server-ids heen

    /** De titel waarvan de knop de stand toont. */
    data class Probe(val serverID: String?, val itemID: String, val tmdb: Int?, val isShow: Boolean, val title: String?, val year: Int?)

    /** Eén sleutel uit Mijn lijst met wat er van bekend is (uit de meta, de TMDB-cache of de bibliotheek). */
    data class Entry(val key: String, val tmdb: Int? = null, val isShow: Boolean? = null, val title: String? = null, val year: Int? = null)

    /** "tmdb-movie-123" / "tmdb-tv-123" -> (123, isShow); anders null (zelfde regels als DiscoverItem.parse). */
    fun parseExternal(item: String): Pair<Int, Boolean>? {
        if (!item.startsWith("tmdb-")) return null
        val parts = item.removePrefix("tmdb-").split("-")
        if (parts.size != 2 || (parts[0] != "tv" && parts[0] != "movie")) return null
        val n = parts[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
        return n to (parts[0] == "tv")
    }

    fun ref(tmdb: Int, isShow: Boolean): String = "tmdb-${if (isShow) "tv" else "movie"}-$tmdb"

    fun matches(p: Probe, e: Entry): Boolean {
        val eItem = X.itemOf(e.key)
        // dezelfde sleutel (server-id hoofdletterongevoelig)
        if (X.sameServer(X.serverOf(e.key), p.serverID) && eItem == p.itemID) return true
        val ext = parseExternal(eItem)
        // dezelfde TMDB-titel onder een andere server-id (Track schrijft de server die al in de lijst staat)
        if (ext != null && parseExternal(p.itemID) == ext) return true
        val eTmdb = ext?.first ?: e.tmdb
        val eShow = ext?.second ?: e.isShow
        if (p.tmdb != null && eTmdb != null) return p.tmdb == eTmdb && (eShow == null || eShow == p.isShow)
        // geen TMDB-id aan een kant: genormaliseerde titel, zelfde soort, jaar ±1 als beide bekend zijn
        val pt = p.title?.let { X.normTitle(it) }.orEmpty()
        val et = e.title?.let { X.normTitle(it) }.orEmpty()
        if (pt.isEmpty() || et.isEmpty() || pt != et) return false
        if (eShow != null && eShow != p.isShow) return false
        val py = p.year ?: p.title?.let { X.yearIn(it) }
        val ey = e.year ?: e.title?.let { X.yearIn(it) }
        return py == null || ey == null || kotlin.math.abs(py - ey) <= 1
    }

    /** Alle sleutels uit [entries] die dezelfde titel zijn als [p]. */
    fun matching(p: Probe, entries: Collection<Entry>): List<String> = entries.filter { matches(p, it) }.map { it.key }

    // MARK: 2. Sync Mijn lijst <-> Trakt

    /**
     * Uitkomst van één sync-ronde. Verwijzingen zijn `tmdb-movie-<id>` / `tmdb-tv-<id>`.
     * [base] is de stand na deze ronde: bij de volgende ronde weten we daardoor wat er aan welke kant is verwijderd.
     */
    data class Plan(
        val addLocal: Set<String>, val removeLocal: Set<String>,
        val addRemote: Set<String>, val removeRemote: Set<String>,
        val base: Set<String>,
    )

    /**
     * Drie-weg samenvoegen. [local] = titels in Mijn lijst, [remote] = Trakt-kijklijst, [base] = stand na de vorige geslaagde
     * ronde (null = eerste keer: alleen samenvoegen, niets verwijderen).
     * - alleen aan één kant en niet in de basis: nieuw -> naar de andere kant (beide opnemen);
     * - alleen aan één kant maar wel in de basis: aan de andere kant verwijderd -> hier ook verwijderen (komt niet terug).
     * Veiligheid: zou één ronde meer dan de helft van Mijn lijst (en minstens 5) lokaal verwijderen, dan gebeurt dat niet
     * (een lege of mislukte Trakt-lijst mag je lijst nooit wissen); de titels blijven dan staan en gaan weer naar Trakt.
     */
    fun plan(local: Set<String>, remote: Set<String>, base: Set<String>?): Plan {
        val addLocal = LinkedHashSet<String>(); val removeLocal = LinkedHashSet<String>()
        val addRemote = LinkedHashSet<String>(); val removeRemote = LinkedHashSet<String>()
        for (r in remote.sorted()) if (r !in local) { if (base != null && r in base) removeRemote += r else addLocal += r }
        for (l in local.sorted()) if (l !in remote) { if (base != null && l in base) removeLocal += l else addRemote += l }
        if (removeLocal.size >= 5 && removeLocal.size * 2 > local.size) {
            addRemote += removeLocal
            removeLocal.clear()
        }
        if (removeRemote.size >= 5 && removeRemote.size * 2 > remote.size) {
            addLocal += removeRemote
            removeRemote.clear()
        }
        val after = (local + remote + addLocal + addRemote) - removeLocal - removeRemote
        return Plan(addLocal, removeLocal, addRemote, removeRemote, after)
    }

    /** Is er iets te doen in deze ronde? */
    fun isIdle(p: Plan): Boolean = p.addLocal.isEmpty() && p.removeLocal.isEmpty() && p.addRemote.isEmpty() && p.removeRemote.isEmpty()

    /** Wachttijd na een wijziging in Mijn lijst voordat er gesynct wordt (meerdere wijzigingen achter elkaar = één ronde). */
    const val DEBOUNCE_MS = 3_000L
    /** Minimale tijd tussen twee rondes bij het openen van de app. */
    const val MIN_INTERVAL_MS = 60_000L

    /** Basis (stand van de vorige ronde) als tekst opslaan en teruglezen. */
    fun encodeBase(base: Set<String>): String = base.sorted().joinToString(",")
    fun decodeBase(s: String?): Set<String>? =
        if (s == null) null else s.split(',').map { it.trim() }.filter { parseExternal(it) != null }.toSet()

    // MARK: 3. Home met Trakt: Voor jou en Populair

    /** Trakt-titels voor Home: alleen als Trakt gekoppeld is en dit het hoofdaccount is (de watchlist hoort bij het hoofdaccount). */
    fun useTrakt(loggedIn: Boolean, mainActive: Boolean): Boolean = loggedIn && mainActive

    /** "Voor jou" uit Trakt-aanbevelingen alleen als er genoeg titels in je bibliotheek staan; anders de eigen logica. */
    const val MIN_FOR_YOU = 5

    fun forYouFromTrakt(useTrakt: Boolean, matched: Int): Boolean = useTrakt && matched >= MIN_FOR_YOU

    /** Films en series om en om (film, serie, film, ...), zonder dubbelen; de ene lijst eerst als [moviesFirst]. */
    fun <T> interleave(movies: List<T>, shows: List<T>, moviesFirst: Boolean = true): List<T> {
        val out = ArrayList<T>(movies.size + shows.size)
        val seen = HashSet<T>()
        val a = if (moviesFirst) movies else shows
        val b = if (moviesFirst) shows else movies
        var i = 0
        while (i < a.size || i < b.size) {
            if (i < a.size && seen.add(a[i])) out += a[i]
            if (i < b.size && seen.add(b[i])) out += b[i]
            i++
        }
        return out
    }

    /** De rij "Populair" op Home: alleen met Trakt (hoofdaccount) en minstens één titel uit je bibliotheek; max. 30 titels. */
    const val POPULAR_MAX = 20
    const val POPULAR_MIN = 4
    fun showPopular(useTrakt: Boolean, count: Int): Boolean = useTrakt && count >= POPULAR_MIN

    /** Trakt-lijsten (aanbevolen, populair) worden kort bewaard in het geheugen. */
    const val TRAKT_LISTS_TTL_MS = 6 * 3_600_000L
    fun fresh(at: Long, now: Long): Boolean = at > 0 && now - at in 0..TRAKT_LISTS_TTL_MS
}
