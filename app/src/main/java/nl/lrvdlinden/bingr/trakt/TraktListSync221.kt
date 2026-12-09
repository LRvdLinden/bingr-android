package nl.lrvdlinden.bingr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Build 221 (1.1.7): Mijn lijst van het hoofdaccount <-> de Trakt-kijklijst ("Beginnen met kijken" in Trakt en Bingr Track),
 * twee kanten op. Alleen met een Trakt-koppeling. Direct na een wijziging in Mijn lijst (2 s wachten, dan één ronde) en bij
 * het openen van de app (na het verversen van Trakt, hooguit eens per minuut).
 *
 * De beslissing (wat erbij, wat eraf, welke kant) staat in [Build221Logic.plan] (drie-weg met de stand van de vorige ronde,
 * dus een verwijdering volgt op de andere kant en komt niet terug). Titels staan in Mijn lijst als
 * `<server-id>|tmdb-movie-<id>` / `<server-id>|tmdb-tv-<id>` (zelfde als Ontdekken en Bingr Track); titels in je eigen
 * bibliotheek met een bekende TMDB-id (meta, details) doen mee, titels zonder TMDB-id niet (die blijven ongemoeid).
 */
object TraktListSync221 {
    private const val BASE_KEY = "trakt.mylist.base.v221"
    private val mutex = Mutex()
    private var job: Job? = null
    @Volatile private var lastRun = 0L
    /** Tijdens het toepassen van een ronde geen nieuwe ronde starten door onze eigen wijzigingen in Mijn lijst. */
    @Volatile private var applying = false

    /** Aanroepen na een wijziging in Mijn lijst, of (fromRefresh) na het verversen van Trakt bij het openen van de app. */
    fun requestSync(fromRefresh: Boolean = false) {
        if (applying || !Trakt.syncAllowed) return
        if (fromRefresh && System.currentTimeMillis() - lastRun < Build221Logic.MIN_INTERVAL_MS) return
        job?.cancel()
        job = AppScope.launch {
            delay(if (fromRefresh) 500L else Build221Logic.DEBOUNCE_MS)
            runCatching { syncNow() }
        }
    }

    private fun baseKey(): String = BASE_KEY + "." + (Store.activeProfileID ?: "")

    private class Local(val entries: List<Build221Logic.Entry>)

    /** Mijn lijst als [Build221Logic.Entry]-lijst, met alles wat de app van die titels weet (TMDB-id, titel, jaar, soort). */
    private suspend fun localEntries(keys: Set<String>): Local = withContext(Dispatchers.Default) {
        if (keys.isEmpty()) return@withContext Local(emptyList())
        val lib = Playlists.library
        val activeSid = Playlists.source?.id
        // bibliotheek van de actieve server alleen opbouwen als er sleutels van die server in de lijst staan
        val needLib = keys.any { k -> Build221Logic.parseExternal(AllServersLogic.itemOf(k)) == null && AllServersLogic.sameServer(AllServersLogic.serverOf(k), activeSid) }
        val movieByID = if (needLib) lib.movies.associateBy { it.id } else emptyMap()
        val seriesByID = if (needLib) lib.series.associateBy { it.id } else emptyMap()
        Local(keys.map { k ->
            val item = AllServersLogic.itemOf(k)
            val ext = Build221Logic.parseExternal(item)
            if (ext != null) {
                val known = DiscoverKnown.item(item)
                return@map Build221Logic.Entry(k, tmdb = ext.first, isShow = ext.second, title = known?.title, year = known?.year)
            }
            if (AllServersLogic.sameServer(AllServersLogic.serverOf(k), activeSid)) {
                val m = movieByID[item]
                val s = if (m == null) seriesByID[item] else null
                when {
                    m != null -> Build221Logic.Entry(k, tmdb = m.tmdbID?.toIntOrNull()?.takeIf { it > 0 } ?: Details.cachedTMDB(m.id),
                        isShow = false, title = m.title, year = m.year)
                    s != null -> Build221Logic.Entry(k, tmdb = s.tmdbID?.toIntOrNull()?.takeIf { it > 0 } ?: Details.cachedTMDB(s.id),
                        isShow = true, title = s.title, year = s.year)
                    else -> Build221Logic.Entry(k)
                }
            } else {
                val kind = CatalogMeta.kind(k)
                Build221Logic.Entry(k, tmdb = CatalogMeta.item(k).jI("tmdb")?.takeIf { it > 0 },
                    isShow = when (kind) { "series" -> true; "movie" -> false; else -> null },
                    title = CatalogMeta.title(k), year = CatalogMeta.year(k))
            }
        })
    }

    /** Eén ronde: Trakt-kijklijst ophalen, plan maken, toepassen, stand bewaren. Gooit bij een netwerkfout (basis blijft dan zoals hij was). */
    suspend fun syncNow() = mutex.withLock {
        if (!Trakt.syncAllowed || Store.activeProfileID == null) return@withLock
        lastRun = System.currentTimeMillis()
        val remote = Trakt.reloadWatchlist().filter { it.tmdb != null }
        // build 229: BingrTV-series horen niet in de Trakt-kijklijst (geen Trakt-id; geen server): nooit meenemen
        val keys = withContext(Dispatchers.Main.immediate) { Store.myList.filterNot { Build229Logic.Keys.isBingrKey(it) }.toSet() }
        val entries = localEntries(keys).entries

        // wat staat er in Mijn lijst, uitgedrukt in verwijzingen (tmdb-movie-1 / tmdb-tv-2)
        val localRefs = HashSet<String>()
        val matched = HashSet<String>()
        for (w in remote) {
            val ref = Build221Logic.ref(w.tmdb!!, w.isShow)
            val probe = Build221Logic.Probe(null, ref, w.tmdb, w.isShow, w.title, w.year)
            val hits = Build221Logic.matching(probe, entries)
            if (hits.isNotEmpty()) { localRefs += ref; matched += hits }
        }
        for (e in entries) {
            if (e.key in matched) continue
            val ext = Build221Logic.parseExternal(AllServersLogic.itemOf(e.key))
            val tmdb = ext?.first ?: e.tmdb
            val show = ext?.second ?: e.isShow
            if (tmdb != null && show != null) localRefs += Build221Logic.ref(tmdb, show)
        }
        val remoteRefs = remote.mapTo(HashSet()) { Build221Logic.ref(it.tmdb!!, it.isShow) }
        val base = Build221Logic.decodeBase(Prefs.string(baseKey()))
        val plan = Build221Logic.plan(localRefs, remoteRefs, base)

        if (!Build221Logic.isIdle(plan)) {
            // Trakt eerst (kan mislukken; dan blijft de basis staan en proberen we het de volgende ronde opnieuw)
            fun ids(refs: Set<String>, show: Boolean) = refs.mapNotNull { Build221Logic.parseExternal(it) }.filter { it.second == show }.map { it.first }
            Trakt.setWatchlistByTmdb(ids(plan.addRemote, false), ids(plan.addRemote, true), on = true)
            Trakt.setWatchlistByTmdb(ids(plan.removeRemote, false), ids(plan.removeRemote, true), on = false)
            applyLocal(plan, entries, remote)
            Trakt.reloadWatchlist()
        }
        Prefs.put(baseKey(), Build221Logic.encodeBase(plan.base))
    }

    private suspend fun applyLocal(plan: Build221Logic.Plan, entries: List<Build221Logic.Entry>, remote: List<Trakt.WatchlistItem>) {
        if (plan.addLocal.isEmpty() && plan.removeLocal.isEmpty()) return
        val toResolve = ArrayList<String>()
        withContext(Dispatchers.Main.immediate) {
            applying = true
            try {
                val existing = Store.myList.filterNot { Build229Logic.Keys.isBingrKey(it) }.toSet()
                val activeSid = Playlists.source?.id
                    ?: existing.firstNotNullOfOrNull { AllServersLogic.serverOf(it) }
                for (ref in plan.addLocal) {
                    val sid = activeSid ?: break
                    val key = Build141Feedback.MyListKeys.keyFor(existing, sid, ref)
                    Store.setMyList(AllServersLogic.serverOf(key) ?: sid, ref, true)
                    toResolve += ref
                }
                for (ref in plan.removeLocal) {
                    val (tmdb, show) = Build221Logic.parseExternal(ref) ?: continue
                    val title = remote.firstOrNull { it.tmdb == tmdb && it.isShow == show }
                    val probe = Build221Logic.Probe(null, ref, tmdb, show, title?.title, title?.year)
                    for (key in Build221Logic.matching(probe, entries)) {
                        Store.setMyList(AllServersLogic.serverOf(key) ?: continue, AllServersLogic.itemOf(key), false)
                    }
                }
            } finally {
                applying = false
            }
        }
        // titels die dit apparaat nog niet kent (poster, naam) opzoeken, daarna de rij Mijn lijst verversen
        if (toResolve.isNotEmpty()) runCatching { DiscoverStore.resolve(toResolve) }
        withContext(Dispatchers.Main.immediate) { AllServers.refreshLists() }
    }

    /** Bij uitloggen bij Trakt: de stand vergeten (bij opnieuw koppelen begint het weer met samenvoegen). */
    fun reset() { Prefs.remove(baseKey()) }
}
