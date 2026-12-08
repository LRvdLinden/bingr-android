package nl.lrvdlinden.bingr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Build 208: bezette provider-stream → dezelfde titel automatisch op een andere server van het account.
 * De beslissingen staan in [Build208Logic] (met unittests); dit is de Android-kant: controleren, alternatief zoeken,
 * banner en melding "Alle streams bezet".
 *
 * Wat er al speelt wordt hier NOOIT gestopt of gepauzeerd: [attempt] controleert en zoekt eerst (alleen netwerkverzoeken
 * naar user_info en de cache van de andere servers) en roept pas daarna [go] aan, de plek waar de huidige speler
 * wordt vervangen. Is er niets vrij, dan wordt [go] niet aangeroepen en blijft alles zoals het was.
 *
 * Staat los van de streamlimiet van het Bingr-account (403 stream_limit, "Too many people are watching"): dat blijft
 * zoals het is, zie PlayerController.blockedByLimit en Account.streamStart.
 */
/** Build 221 (punt 5): wanneer een eigen stream op een provider (server + gebruiker) voor het laatst is gestopt of vervangen. */
object OwnStops208 {
    private val stops = java.util.concurrent.ConcurrentHashMap<String, MutableList<Long>>()

    private fun key(s: PlaylistSource) = "${Net.normalizedServer(s.serverURL)}|${s.username}"

    fun note(item: PlayableItem) {
        val src = Store.playlists.firstOrNull { it.id.equals(item.sourceID ?: Playlists.source?.id ?: "", ignoreCase = true) } ?: return
        if (src.kind != PlaylistKind.XTREAM) return
        val list = stops.getOrPut(key(src)) { java.util.Collections.synchronizedList(ArrayList()) }
        val now = System.currentTimeMillis()
        synchronized(list) { list.removeAll { now - it > Build208Logic.RELEASE_GRACE_MS * 2 }; list.add(now) }
    }

    /** Eigen streams op deze provider die de laatste ~60 s zijn gestopt of vervangen. */
    fun recent(src: PlaylistSource): Int {
        val list = stops[key(src)] ?: return 0
        return synchronized(list) { Build208Logic.recentStops(list.toList(), System.currentTimeMillis()) }
    }
}

object Failover208 {
    /** Korte banner na een geslaagde omleiding (verdwijnt vanzelf, blokkeert niets). */
    var banner by mutableStateOf<String?>(null); private set
    /** Melding "Alle streams bezet" (null = geen). */
    var alert by mutableStateOf<Alert?>(null); private set
    /** "Opnieuw proberen" loopt. */
    var retrying by mutableStateOf(false); private set

    /** Servers van de tegels in multiview (blijven doorspelen, tellen mee als eigen verbindingen). */
    var keptTiles: List<String?> = emptyList()

    class Alert(
        val itemTitle: String,
        val rows: List<Build208Logic.Row>,
        val somethingPlaying: Boolean,
        /** build 221: "<profiel> op <apparaat> kijkt <titel>" voor wie nog kijkt (leeg = niemand of onbekend) */
        val watchers: List<String> = emptyList(),
        /** build 221: list_streams gelukt en geen enkel ander apparaat kijkt */
        val noOtherDevice: Boolean = false,
        internal val retry: () -> Unit,
    )

    private var job: Job? = null
    private var bannerJob: Job? = null

    // MARK: voorcontrole (synchroon, zonder netwerk)

    private fun serverID(item: PlayableItem): String? = item.sourceID ?: Playlists.source?.id
    private fun sourceOf(id: String?): PlaylistSource? =
        id?.let { i -> Store.playlists.firstOrNull { it.id.equals(i, ignoreCase = true) } }

    private fun replacedOwn(serverID: String, replacing: Boolean): Int {
        if (!replacing) return 0
        val cur = AppState.playing ?: return 0
        return if ((cur.sourceID ?: Playlists.source?.id)?.equals(serverID, ignoreCase = true) == true) 1 else 0
    }

    private fun keptOwn(serverID: String): Int {
        if (!AppState.showMultiview) return 0
        val active = Playlists.source?.id
        return keptTiles.count { (it ?: active)?.equals(serverID, ignoreCase = true) == true }
    }

    /** Heeft deze start een controle nodig? Alleen Xtream (daar staat de limiet), en niet als de verse cache al zegt dat er plek is. */
    fun needsCheck(item: PlayableItem, replacing: Boolean = true): Boolean {
        if (item.stremio != null) return false
        if (BingrTV.isID(item.id)) return false   // build 226: BingrTV komt niet van de provider
        val src = sourceOf(serverID(item)) ?: return false
        if (src.kind != PlaylistKind.XTREAM) return false
        val c = ProviderLimit.cached(src) ?: return true
        val busy = Build208Logic.isBusy(c.first.max, c.first.active, replacedOwn(src.id, replacing), keptOwn(src.id), OwnStops208.recent(src))
        return !Build208Logic.cacheUsable(c.second, busy)
    }

    // MARK: de poging

    /**
     * Controleer of [item] kan starten en roep dan [go] aan met het item om af te spelen (het oorspronkelijke, of
     * hetzelfde op een andere server). [replacing]: de nieuwe start vervangt de speler die nu speelt (die verbinding
     * komt dan vrij). [knownBusy]: de oorspronkelijke server is al als bezet gebleken (herstel na een mislukte start).
     */
    fun attempt(item: PlayableItem, replacing: Boolean, knownBusy: Boolean = false, onBlocked: () -> Unit = {}, go: (PlayableItem) -> Unit) {
        job?.cancel()
        job = AppScope.launch {
            val r = try { resolve(item, replacing, knownBusy) } catch (e: CancellationException) { throw e } catch (_: Exception) { Result.Proceed }
            when (r) {
                is Result.Proceed -> { clearAlert(); go(item) }
                is Result.Redirect -> { clearAlert(); go(r.item); showBanner(L("%@ is busy. Bingr is now playing %@ via %@.", r.from, item.displayTitle, r.to)) }
                is Result.Blocked -> {
                    onBlocked()
                    retrying = false
                    val others = playsOnWhileTrying(replacing, knownBusy)
                    val w = fetchWatchers()
                    alert = Alert(item.displayTitle, r.rows, others, w?.first ?: emptyList(), w?.second ?: false) { attempt(item, replacing, knownBusy, onBlocked, go) }
                }
            }
        }
    }

    /** Speelt er iets dat gewoon doorspeelt? Dan staat dat in de tekst van de melding. */
    private fun playsOnWhileTrying(replacing: Boolean, recovering: Boolean): Boolean {
        val player = AppState.playing != null && replacing && !recovering
        return player || AppState.showMultiview || runCatching { Radio.playing }.getOrDefault(false)
    }

    private sealed class Result {
        object Proceed : Result()
        class Redirect(val item: PlayableItem, val from: String, val to: String) : Result()
        class Blocked(val rows: List<Build208Logic.Row>) : Result()
    }

    private suspend fun resolve(item: PlayableItem, replacing: Boolean, knownBusy: Boolean, second: Boolean = false): Result {
        if (item.stremio != null) return Result.Proceed
        val src = sourceOf(serverID(item)) ?: return Result.Proceed
        if (src.kind != PlaylistKind.XTREAM) return Result.Proceed
        var origC: ProviderConnections? = null
        if (!knownBusy || second) {
            // build 221: de tweede ronde vraagt de provider opnieuw (zonder cache); ProviderLimit.fresh doet altijd een verse aanroep
            origC = ProviderLimit.fresh(src)
            if (origC == null) { if (!knownBusy) return Result.Proceed }       // onbekend: gewoon proberen
            else if (!Build208Logic.isBusy(origC.max, origC.active, replacedOwn(src.id, replacing), keptOwn(src.id), OwnStops208.recent(src))) return Result.Proceed
        }
        // oorspronkelijke server is bezet: dezelfde titel op de andere servers zoeken, op volgorde
        val original = Build208Logic.Candidate(src.id, src.name, hasTitle = true, busy = true, max = origC?.max ?: 0, active = origC?.active ?: 0)
        val isReplay = item.id.contains("-cu-")
        val canSearch = Build208Logic.canSearchAlternatives(item.type.name, item.stremio != null, isReplay)
        val found = if (canSearch) alternatives(item, src) else emptyMap()
        val others = ArrayList<Build208Logic.Candidate>()
        val items = HashMap<String, PlayableItem>()
        for (p in Store.playlists) {
            if (p.id.equals(src.id, ignoreCase = true)) continue
            val alt = found[p.id.lowercase()]
            var busy = false
            var play: PlayableItem? = null
            var conn: ProviderConnections? = null
            if (alt != null) {
                if (p.kind == PlaylistKind.XTREAM) {
                    conn = ProviderLimit.fresh(p)
                    busy = conn != null && Build208Logic.isBusy(conn.max, conn.active, replacedOwn(p.id, replacing), keptOwn(p.id), OwnStops208.recent(p))
                }
                if (!busy) play = alt()                      // MAC-portal: pas nu de afspeellink aanmaken
            }
            others += Build208Logic.Candidate(p.id, p.name, hasTitle = alt != null && (busy || play != null), busy = busy,
                max = conn?.max ?: 0, active = conn?.active ?: 0)
            if (play != null) items[p.id] = play
            Build208Logic.pickNext(others, src.id)?.let { n ->
                items[n.id]?.let { return Result.Redirect(it, original.name, n.name) }
            }
        }
        val rows = Build208Logic.report(original, others)
        // logboek: alleen aantallen (actief/limiet) per server, nooit namen of adressen
        android.util.Log.i("Bingr", "provider bezet, controle ${if (second) 2 else 1}: " +
            rows.mapIndexed { i, r -> "server${i + 1} ${r.status.name.lowercase()} ${Build208Logic.counts(r.max, r.active)}".trim() }.joinToString("; "))
        if (!second) {
            // build 221: providers laten active_cons 30-60 s achterlopen: één verse tweede controle voor de melding
            delay(Build208Logic.RECHECK_DELAY_MS)
            return resolve(item, replacing, knownBusy, second = true)
        }
        return Result.Blocked(rows)
    }

    /** Build 221: wie van het account kijkt er nu (list_streams, korte time-out, fouten stil). null = onbekend. */
    private suspend fun fetchWatchers(): Pair<List<String>, Boolean>? {
        var list: Account.StreamList? = null
        try { list = kotlinx.coroutines.withTimeoutOrNull(4_000) { Account.listStreams() } }
        catch (e: CancellationException) { throw e } catch (_: Exception) { }
        val l = list ?: return null
        val now = System.currentTimeMillis()
        val active = Build208Logic.activeWatchers(
            l.streams.map { Build208Logic.Watcher(it.deviceName, it.profileName, it.title, it.lastPing, it.current) }, now)
        val label = L("this device")
        val lines = active.map { w -> Build208Logic.watcherLine(w, label) { p, d, t -> L("%@ on %@ is watching %@", p, d, t) } }
        return lines to lines.isEmpty()
    }

    // MARK: dezelfde titel op andere servers (hergebruikt de "andere bronnen"-zoeklogica)

    /** server-id (kleine letters) → afspeelbaar item op die server; lazy, want een MAC-portal maakt pas bij afspelen een link. */
    private suspend fun alternatives(item: PlayableItem, src: PlaylistSource): Map<String, suspend () -> PlayableItem?> {
        val out = LinkedHashMap<String, suspend () -> PlayableItem?>()
        when (item.type) {
            MediaType.LIVE -> {
                val ch = channelOf(item, src) ?: return out
                for (h in BackupSources.channels(ch, excludeID = src.id)) {
                    out[h.source.id.lowercase()] = {
                        BackupSources.resolve(h, live = true)?.let { u ->
                            item.copy(url = u, stalkerCmd = null, sourceID = h.source.id, channelID = null)
                        }
                    }
                }
            }
            MediaType.MOVIE -> {
                for (h in BackupSources.movies(item.title, item.year ?: item.subtitle?.toIntOrNull(), excludeID = src.id)) {
                    out[h.source.id.lowercase()] = {
                        BackupSources.resolve(h, live = false)?.let { u ->
                            item.copy(url = u, stalkerCmd = null, sourceID = h.source.id)
                        }
                    }
                }
            }
            MediaType.EPISODE -> {
                val season = item.season ?: return out
                val number = item.episode ?: return out
                val hits = runCatching { Playlists.otherSources(item.title, item.year, isShow = true, excludingID = item.seriesID ?: "") }
                    .getOrDefault(emptyList())
                for (h in hits) {
                    if (h.playlist.id.equals(src.id, ignoreCase = true) || out.containsKey(h.playlist.id.lowercase())) continue
                    val series = h.item as? Series ?: continue
                    out[h.playlist.id.lowercase()] = {
                        val eps = runCatching { Playlists.episodes(series) }.getOrDefault(emptyList())
                        eps.firstOrNull { it.season == season && it.number == number }?.takeIf { it.streamURL != null }?.let { e ->
                            Playables.episode(e, series, item.imdbID).copy(resumeAt = item.resumeAt)
                        }
                    }
                }
            }
            else -> {}
        }
        return out
    }

    private suspend fun channelOf(item: PlayableItem, src: PlaylistSource): Channel? {
        val id = item.channelID ?: item.id
        if (AllServers.isActive(src.id)) {
            return Playlists.library.channels.firstOrNull { it.id == id }
                ?: Playlists.rawLibrary.channels.firstOrNull { it.id == id }
        }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { Playlists.readCatalog(src) }.getOrNull()?.channels?.firstOrNull { it.id == id }
        }
    }

    // MARK: banner en melding

    private fun showBanner(text: String) {
        banner = text
        bannerJob?.cancel()
        bannerJob = AppScope.launch { delay(6_000); banner = null }
    }

    fun dismissBanner() { banner = null }

    /** "Opnieuw proberen": herhaalt het zoeken; de melding blijft staan (met spinner) tot er iets vrij is of de gebruiker sluit. */
    fun retry() {
        val a = alert ?: return
        if (retrying) return
        retrying = true
        a.retry()
    }

    /** Melding sluiten (ook het lopende zoeken stopt). Wat al speelt blijft ongemoeid. */
    fun close() { job?.cancel(); retrying = false; alert = null }

    private fun clearAlert() { alert = null; retrying = false }
}
