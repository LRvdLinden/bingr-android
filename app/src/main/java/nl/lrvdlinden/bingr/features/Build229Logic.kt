package nl.lrvdlinden.bingr

import java.util.Locale

/**
 * Build 229 (Android en Android TV): BingrTV in de gewone Mijn lijst, voortgang en gezien van het profiel (geen eigen lijst of
 * lokale opslag meer). Pure logica zonder Android en zonder netwerk. Unittests: tools/test/Build229LogicTest.kt
 * (samen met Build226Logic.kt en Build228Logic.kt).
 *
 * Opslag in het gewone profiel van het account (syncs mee, ook naar BingrTrack):
 * - Mijn lijst (`myList`): `bingrtv|bingrtv:<serie-uuid>` (bij een losse video de uuid van de video).
 * - Voortgang (`progress`): sleutel `bingrtv:<video-uuid>`, `playlistID` "bingrtv", met serie, seizoen en aflevering.
 * - Gezien (`watched`): `bingrtv|bingrtv:<video-uuid>`; de voortgang van die video valt dan weg.
 *
 * `bingrtv` is geen echte server: die sleutels worden nooit als server behandeld, geteld of weggegooid.
 */
object Build229Logic {

    /** Vlag in de lokale Prefs: de lokale BingrTV-opslag van build 226 tot 228 is overgezet naar het profiel. */
    const val MIGRATED_FLAG = "bingrtv.migrated229"

    object Keys {
        /** De vaste "server-id" van BingrTV in de sleutels en in `playlistID` van de voortgang (kleine letters). */
        const val SERVER = "bingrtv"
        private const val LIST_PREFIX = "bingrtv|"
        private const val PROGRESS_PREFIX = "bingrtv:"

        private fun norm(uuid: String): String = uuid.trim().lowercase(Locale.ROOT)

        /** Sleutel in `myList` en `watched`: `bingrtv|bingrtv:<uuid>`. */
        fun listKey(uuid: String): String = LIST_PREFIX + PROGRESS_PREFIX + norm(uuid)

        /** Sleutel in `progress`: `bingrtv:<video-uuid>`. */
        fun progressKey(uuid: String): String = PROGRESS_PREFIX + norm(uuid)

        /** Het item-deel van een lijstsleutel ("bingrtv:<uuid>"), zoals `Store.setMyList(SERVER, item, …)` het wil. */
        fun item(uuid: String): String = PROGRESS_PREFIX + norm(uuid)

        fun isServer(sid: String?): Boolean = sid != null && sid.equals(SERVER, ignoreCase = true)

        /** Is dit een sleutel van `myList` of `watched` van BingrTV? */
        fun isListKey(key: String?): Boolean = key != null && key.startsWith(LIST_PREFIX, ignoreCase = true)

        /** Is dit een sleutel van `progress` van BingrTV? */
        fun isProgressKey(key: String?): Boolean = key != null && key.startsWith(PROGRESS_PREFIX, ignoreCase = true)

        /** Elke sleutel van BingrTV (lijst, gezien of voortgang). Zulke sleutels horen bij geen enkele server. */
        fun isBingrKey(key: String?): Boolean = isListKey(key) || isProgressKey(key)

        /** Voortgang van BingrTV: aan de sleutel of aan `playlistID` te herkennen. */
        fun isServerProgress(key: String?, playlistID: String?): Boolean = isProgressKey(key) || isServer(playlistID)

        /** De uuid achter de laatste dubbele punt (kleine letters), of null bij een andere sleutel of een lege uuid. */
        fun uuidOf(key: String?): String? {
            if (!isBingrKey(key)) return null
            val u = key!!.substringAfterLast(':').trim().lowercase(Locale.ROOT)
            return u.ifEmpty { null }
        }

        /** Sleutels die geen BingrTV zijn (voor alles wat sleutels als "<server>|<item>" leest). */
        fun withoutBingr(keys: Collection<String>): List<String> = keys.filterNot { isBingrKey(it) }

        /** Alleen de BingrTV-sleutels van een lijst- of gezien-set. */
        fun onlyList(keys: Collection<String>): List<String> = keys.filter { isListKey(it) }
    }

    /** Wat er met de voortgang gebeurt bij een nieuwe kijkstand. */
    enum class Action { NONE, PROGRESS, WATCHED }

    /** Vanaf deze fractie telt een video als gezien (voortgang valt weg, `watched` krijgt de sleutel). */
    const val WATCHED_FRACTION = Build226Logic.Local.WATCHED_FRACTION
    /** Onder deze fractie is er niets te bewaren. */
    const val MIN_FRACTION = Build226Logic.Local.MIN_FRACTION

    fun decide(fraction: Double): Action = when {
        fraction >= WATCHED_FRACTION -> Action.WATCHED
        fraction >= MIN_FRACTION -> Action.PROGRESS
        else -> Action.NONE
    }

    /** Titel in de voortgang: "<serietitel> S1 E2" (zonder seizoen en aflevering alleen de titel). */
    fun progressTitle(title: String, season: Int?, episode: Int?): String =
        if (season != null && episode != null) title + " " + Build228Logic.tag(season, episode) else title

    /** Is [uuid] (video of serie) in [watched] als gezien bewaard? */
    fun isWatched(watched: Collection<String>, uuid: String): Boolean {
        val k = Keys.listKey(uuid)
        return watched.any { it.equals(k, ignoreCase = true) }
    }

    // ---------------------------------------------------------------- Mijn lijst

    /** Een serie uit Mijn lijst met het moment van toevoegen. */
    data class Listed(val show: Build228Logic.Show, val at: Long)

    /**
     * Mijn lijst van BingrTV uit de sleutels van het profiel: elke sleutel naar zijn serie (een video van een serie geeft die serie,
     * een losse video zichzelf), zonder dubbelen, nieuwste eerst (`at` uit [times], onbekend = 0; bij gelijke tijd de volgorde van [keys]).
     * Sleutels waarvan de serie niet (meer) in de lijst van `bingrtv` staat, worden alleen niet getoond (ze blijven in het profiel).
     */
    fun listed(keys: Collection<String>, shows: List<Build228Logic.Show>, times: Map<String, Long>): List<Listed> {
        val out = ArrayList<Listed>()
        val seen = HashSet<String>()
        for (k in keys.filter { Keys.isListKey(it) }.sortedByDescending { times[it] ?: 0L }) {
            val u = Keys.uuidOf(k) ?: continue
            val s = Build228Logic.showFor(shows, u) ?: continue
            if (seen.add(s.id.lowercase(Locale.ROOT))) out.add(Listed(s, times[k] ?: 0L))
        }
        return out
    }

    /** De sleutels in [keys] die bij de serie [showId] horen (ook de oude sleutel onder de uuid van een losse video). */
    fun keysFor(keys: Collection<String>, shows: List<Build228Logic.Show>, showId: String): List<String> =
        keys.filter { k ->
            if (!Keys.isListKey(k)) return@filter false
            val u = Keys.uuidOf(k) ?: return@filter false
            u.equals(showId, ignoreCase = true) || Build228Logic.showFor(shows, u)?.id.equals(showId, ignoreCase = true)
        }

    /**
     * Staat de serie of video [uuid] in Mijn lijst? Een video van een serie telt voor zijn serie. Is de lijst van `bingrtv` nog niet
     * geladen, dan telt een sleutel met precies deze uuid.
     */
    fun inList(keys: Collection<String>, shows: List<Build228Logic.Show>, uuid: String): Boolean {
        val show = Build228Logic.showFor(shows, uuid)
        val id = show?.id ?: uuid
        return keysFor(keys, shows, id).isNotEmpty()
    }

    /** De uuid waaronder een serie of video in Mijn lijst komt: de serie-uuid als de lijst hem kent, anders [uuid] zelf. */
    fun listUuid(shows: List<Build228Logic.Show>, uuid: String): String = Build228Logic.showFor(shows, uuid)?.id ?: uuid

    // ---------------------------------------------------------------- Verder kijken

    /** Voortgang van één video zoals het profiel hem bewaart (`progress["bingrtv:<uuid>"]`). */
    data class Prog(val key: String, val fraction: Double, val position: Double, val updated: Long, val title: String, val artwork: String?)

    /** Een rij voor Verder kijken: [playableId] is het afspeel-id (`btv:e:<uuid>` voor een aflevering, `btv:l:<uuid>` voor een zender). */
    data class Row(val prog: Prog, val video: Build228Logic.Video, val show: Build228Logic.Show?, val playableId: String)

    /**
     * Verder kijken uit de voortgang van het profiel (alleen de sleutels van BingrTV), nieuwste eerst: onafgemaakte afleveringen (als Series
     * zichtbaar is; hooguit één rij per serie, de laatst gekeken aflevering) en onafgemaakte zenders-video's (als Live TV zichtbaar is). Wat
     * al als gezien in [watched] staat, een video die niet (meer) in de lijst staat of niet zichtbaar is, valt weg.
     */
    fun continueRows(progress: Collection<Prog>, watched: Collection<String>, c: Build228Logic.Catalog, shows: List<Build228Logic.Show>,
                     liveOn: Boolean, seriesOn: Boolean, limit: Int = 20): List<Row> {
        val out = ArrayList<Row>()
        val seenShows = HashSet<String>()
        val watchedSet = watched.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
        for (p in progress.filter { Keys.isProgressKey(it.key) && Build226Logic.Local.isUnfinished(it.fraction) }.sortedByDescending { it.updated }) {
            val uuid = Keys.uuidOf(p.key) ?: continue
            if (Keys.listKey(uuid) in watchedSet) continue
            val ep = if (seriesOn) Build228Logic.episodeFor(shows, uuid) else null
            if (ep != null) {
                if (!seenShows.add(ep.first.id)) continue
                out.add(Row(p, ep.second, ep.first, Build226Logic.Ids.episode(ep.second.id)))
            } else if (liveOn) {
                val v = c.videos.firstOrNull { it.id.equals(uuid, ignoreCase = true) && it.live } ?: continue
                out.add(Row(p, v, null, Build226Logic.Ids.channel(v.id)))
            } else continue
            if (out.size >= limit) break
        }
        return out
    }

    // ---------------------------------------------------------------- eenmalige migratie

    /** Een voortgangsregel die naar het profiel gaat. */
    data class MigratedProgress(val key: String, val fraction: Double, val position: Double, val updated: Long, val title: String, val artwork: String?)

    /**
     * Wat de migratie naar het profiel schrijft. [list] = (sleutel, `at`), oudste eerst (zo blijft de volgorde van de oude lijst);
     * [watched] = sleutels voor `watched`.
     */
    data class Plan(val list: List<Pair<String, Long>>, val progress: List<MigratedProgress>, val watched: List<String>) {
        val isEmpty: Boolean get() = list.isEmpty() && progress.isEmpty() && watched.isEmpty()
    }

    /**
     * De lokale opslag van build 226 tot 228 ([legacy]) omzetten naar het profiel. Wat het profiel al heeft blijft staan: een lijstsleutel
     * die er al is wordt niet opnieuw gezet, voortgang wint op `updated` (nieuwste), gezien komt er alleen bij. De oude lijst heeft geen
     * tijden: de nieuwste staat op [now], elke volgende een milliseconde eerder. Voortgang gebruikt zijn eigen `updated`.
     */
    fun plan(legacy: Build226Logic.Local.State, existingList: Collection<String>, existingProgress: Map<String, Long>,
             existingWatched: Collection<String>, now: Long): Plan {
        val haveList = existingList.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
        val list = ArrayList<Pair<String, Long>>()
        val seenList = HashSet<String>()
        legacy.myList.forEachIndexed { i, uuid ->
            if (uuid.isBlank()) return@forEachIndexed
            val k = Keys.listKey(uuid)
            if (k in haveList || !seenList.add(k)) return@forEachIndexed
            list.add(k to now - i)
        }
        list.reverse()

        val best = LinkedHashMap<String, MigratedProgress>()
        for (e in legacy.progress) {
            if (e.id.isBlank() || !Build226Logic.Ids.isBingrTV(e.id)) continue
            val uuid = Build226Logic.Ids.uuid(e.id)
            if (uuid.isBlank() || !Build226Logic.Local.isUnfinished(e.fraction)) continue
            val k = Keys.progressKey(uuid)
            val cur = best[k]
            if (cur == null || e.updated > cur.updated) best[k] = MigratedProgress(k, e.fraction, e.position, e.updated, e.title, e.artwork)
        }
        val progress = best.values.filter { (existingProgress[it.key] ?: Long.MIN_VALUE) < it.updated }.sortedBy { it.updated }

        val haveWatched = existingWatched.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
        val watched = ArrayList<String>()
        for (id in legacy.watched) {
            if (id.isBlank() || !Build226Logic.Ids.isBingrTV(id)) continue
            val k = Keys.listKey(Build226Logic.Ids.uuid(id))
            if (k !in haveWatched && k !in watched) watched.add(k)
        }
        return Plan(list, progress, watched)
    }
}
