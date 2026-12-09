package nl.lrvdlinden.bingr

/**
 * Build 228 (Android en Android TV): BingrTV-series met seizoenen en afleveringen, en zenders voor Live TV.
 * Pure logica zonder Android en zonder netwerk. Unittests: tools/test/Build228LogicTest.kt (samen met Build226Logic.kt).
 *
 * De functie `bingrtv` geeft met `{"action":"list","v":2}` video's (`items`, elk met `live`, `inSeries`, `seriesId`, `season`,
 * `episode`) en series (`series`). Een antwoord zonder `series` is van een oude functie: dan is elke video een losse serie
 * (met één aflevering) én een zender.
 *
 * - Live TV: zenders = video's met `live`.
 * - Series en Home: één serie per `series`-regel (afleveringen = video's met `inSeries` en die `seriesId`), en elke losse video met
 *   `inSeries` is een serie met één aflevering (id = de uuid van de video, zoals in build 227).
 */
object Build228Logic {

    /** Eén video uit de lijst; links zijn ondertekend en 6 uur geldig. */
    data class Video(
        val id: String,
        val title: String,
        val description: String?,
        val cover: String?,
        val poster: String?,
        val video: String,
        val videoHd: String?,
        val sort: Int,
        val live: Boolean,
        val inSeries: Boolean,
        val seriesId: String?,
        val season: Int,
        val episode: Int,
    )

    /** Een serie-regel van de functie (eigen titel, beschrijving, 16:9-cover en optionele 2:3-poster). */
    data class Line(val id: String, val title: String, val description: String?, val cover: String?, val poster: String?, val sort: Int)

    /** De lijst zoals de functie hem gaf, na [normalize]. */
    data class Catalog(val videos: List<Video>, val series: List<Line>) {
        companion object { val EMPTY = Catalog(emptyList(), emptyList()) }
    }

    /** Een serie zoals de app hem toont. [loose] = een losse video (serie met één aflevering, id = uuid van de video). */
    data class Show(
        val id: String,
        val title: String,
        val description: String?,
        val cover: String?,
        val poster: String?,
        val sort: Int,
        val episodes: List<Video>,
        val loose: Boolean,
    )

    /**
     * Maakt de lijst klaar. [lines] = null betekent: het antwoord had geen `series` (oude functie). Dan is elke video een zender én
     * een losse serie met één aflevering (seizoen 1, aflevering 1). Anders komen alleen video's die live of in een serie zijn mee.
     */
    fun normalize(videos: List<Video>, lines: List<Line>?): Catalog {
        if (lines == null) {
            return Catalog(videos.map { it.copy(live = true, inSeries = true, seriesId = null, season = 1, episode = 1) }, emptyList())
        }
        return Catalog(videos.filter { it.live || it.inSeries }, lines)
    }

    /** Zenders voor Live TV: video's met `live`, in de volgorde van de functie. */
    fun channels(c: Catalog): List<Video> = c.videos.filter { it.live }

    /**
     * Series voor Series en Home, op `sort` (bij gelijke waarde: de volgorde van de functie, series vóór losse video's).
     * Een serie zonder afleveringen telt niet mee. Afleveringen staan op seizoen, aflevering, dan `sort`.
     */
    fun shows(c: Catalog): List<Show> {
        val bySeries = c.videos.filter { it.inSeries && it.seriesId != null }.groupBy { it.seriesId!! }
        val out = ArrayList<Show>()
        for (l in c.series) {
            val eps = bySeries[l.id] ?: continue
            if (eps.isEmpty()) continue
            out.add(Show(l.id, l.title, l.description, l.cover, l.poster, l.sort,
                eps.sortedWith(compareBy<Video>({ it.season }, { it.episode }, { it.sort })), false))
        }
        for (v in c.videos) {
            if (v.inSeries && v.seriesId == null) {
                out.add(Show(v.id, v.title, v.description, v.cover, v.poster, v.sort, listOf(v.copy(season = 1, episode = 1)), true))
            }
        }
        return out.sortedBy { it.sort }
    }

    /** Zichtbaarheid van Live TV: de gewone voorwaarden (schakelaar, server, geen kinderprofiel) en minstens één zender. */
    fun liveVisible(enabled: Boolean, serverCount: Int, kidsProfile: Boolean, channelCount: Int): Boolean =
        Build226Logic.Gate.visible(enabled, serverCount, kidsProfile, channelCount)

    /** Zichtbaarheid van Series en de rij op Home: de gewone voorwaarden en minstens één serie. */
    fun seriesVisible(enabled: Boolean, serverCount: Int, kidsProfile: Boolean, showCount: Int): Boolean =
        Build226Logic.Gate.visible(enabled, serverCount, kidsProfile, showCount)

    /** De serie bij [uuid]: een serie-uuid, of de uuid van een video (een aflevering opent zijn serie, een losse video zichzelf). */
    fun showFor(shows: List<Show>, uuid: String): Show? =
        shows.firstOrNull { it.id.equals(uuid, ignoreCase = true) }
            ?: shows.firstOrNull { s -> s.episodes.any { it.id.equals(uuid, ignoreCase = true) } }

    /** De aflevering met video-uuid [uuid] binnen [shows] (met zijn serie), of null. */
    fun episodeFor(shows: List<Show>, uuid: String): Pair<Show, Video>? {
        for (s in shows) {
            val e = s.episodes.firstOrNull { it.id.equals(uuid, ignoreCase = true) }
            if (e != null) return s to e
        }
        return null
    }

    /** De aflevering na [uuid] in dezelfde serie (ook over seizoenen heen); null bij de laatste of een onbekende aflevering. */
    fun nextAfter(shows: List<Show>, uuid: String): Video? {
        val (s, e) = episodeFor(shows, uuid) ?: return null
        val i = s.episodes.indexOfFirst { it.id == e.id }
        return if (i >= 0 && i + 1 < s.episodes.size) s.episodes[i + 1] else null
    }

    /** Kort label voor Verder kijken: "S1 E2". */
    fun tag(season: Int, episode: Int): String = "S$season E$episode"

    /** Mijn lijst: de opgeslagen uuid's (serie of losse video) omgezet naar series, op volgorde van de lijst en zonder dubbelen. */
    fun myShows(listed: List<String>, shows: List<Show>): List<Show> {
        val out = ArrayList<Show>()
        for (u in listed) {
            val s = showFor(shows, u) ?: continue
            if (out.none { it.id == s.id }) out.add(s)
        }
        return out
    }

    /** Is [uuid] (serie of video) de serie [showId]? Voor de knop Mijn lijst op de detailpagina. */
    fun sameShow(shows: List<Show>, uuid: String, showId: String): Boolean = showFor(shows, uuid)?.id.equals(showId, ignoreCase = true)

    /** Een rij voor Verder kijken. [show] is null bij een zender (video zonder serie-rol). */
    data class ContinueRow(val entry: Build226Logic.Local.Entry, val video: Video, val show: Show?)

    /**
     * Verder kijken: onafgemaakte zenders-video's en afleveringen, nieuwste eerst. Per serie hooguit één rij (de laatst gekeken
     * aflevering). Alleen wat nog in de lijst staat en zichtbaar is voor die plek ([liveOn], [seriesOn]).
     */
    fun continueRows(entries: List<Build226Logic.Local.Entry>, c: Catalog, shows: List<Show>, liveOn: Boolean, seriesOn: Boolean, limit: Int = 20): List<ContinueRow> {
        val out = ArrayList<ContinueRow>()
        val seenShows = HashSet<String>()
        for (e in entries.filter { Build226Logic.Local.isUnfinished(it.fraction) }.sortedByDescending { it.updated }) {
            val uuid = Build226Logic.Ids.uuid(e.id)
            if (Build226Logic.Ids.isChannel(e.id)) {
                if (!liveOn) continue
                val v = c.videos.firstOrNull { it.id == uuid && it.live } ?: continue
                out.add(ContinueRow(e, v, null))
            } else {
                if (!seriesOn) continue
                val (s, v) = episodeFor(shows, uuid) ?: continue
                if (!seenShows.add(s.id)) continue
                out.add(ContinueRow(e, v, s))
            }
            if (out.size >= limit) break
        }
        return out
    }

    /** Kijkfractie van een aflevering voor weergave: gezien telt als 1. [fraction] = bewaarde fractie of null, [watched] = uitgekeken. */
    fun shownFraction(fraction: Double?, watched: Boolean): Double =
        if (watched) 1.0 else (fraction ?: 0.0).coerceIn(0.0, 1.0)

    /** Is [id] uitgekeken volgens de bewaarde lijst? */
    fun isWatched(watched: List<String>, id: String): Boolean = id in watched
}
