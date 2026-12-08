package nl.lrvdlinden.bingr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Xtream Codes player_api.php */
class XtreamClient(source: PlaylistSource, val password: String) {
    val server: String = Net.normalizedServer(source.serverURL)
    val username: String = source.username
    val preferHLS: Boolean = source.preferHLS

    private fun api(action: String? = null, extra: List<Pair<String, String>> = emptyList()): String? {
        val q = mutableListOf("username" to username, "password" to password)
        if (action != null) q.add("action" to action)
        q.addAll(extra)
        return Net.url("$server/player_api.php", q)
    }

    companion object {
        // build 149: alleen deze velden per item (zelfde als Xtream.KEYS in tizen/js/providers.js)
        val KEYS_LIVE = listOf("stream_id", "name", "stream_icon", "category_id", "epg_channel_id", "num", "tv_archive", "tv_archive_duration", "stream_type")
        val KEYS_VOD = listOf("stream_id", "name", "stream_icon", "category_id", "container_extension", "rating", "added", "year", "tmdb", "tmdb_id")
        val KEYS_SERIES = listOf("series_id", "name", "year", "releaseDate", "cover", "category_id", "plot", "rating", "last_modified", "tmdb", "tmdb_id")

        val authError: ServiceException
            get() = ServiceException(L("Couldn't sign in to the server. Check the server, username and password."))

        /** Afleveringen per seizoen: object {"1": [...]} of (bij sommige panelen) een lijst met lijsten. */
        fun episodeGroups(info: JsonElement?): List<Pair<String, List<JsonElement>>> =
            when (val eps = info.jObj?.get("episodes")) {
                // {"1": [ep, ep]} of {"1": {"0": ep, "1": ep}}
                is JsonObject -> eps.entries.map { (k, v) ->
                    k to when (v) {
                        is JsonObject -> v.entries.sortedBy { it.key.toIntOrNull() ?: 0 }.map { it.value }
                        else -> v.jItems
                    }
                }
                is JsonArray -> eps.mapIndexed { i, v ->
                    when (v) {
                        is JsonArray -> (i + 1).toString() to v.toList()
                        else -> (v.jS("season") ?: (i + 1).toString()) to listOf(v)
                    }
                }
                else -> emptyList()
            }
    }

    // MARK: calls

    suspend fun authenticate() {
        val u = api() ?: throw Net.badURL()
        val r = Net.json(u)
        if (r.jO("user_info").jI("auth") != 1) throw authError
        ProviderConnections.from(r.jO("user_info"))?.let { ProviderLimit.store(server, username, it) }
        XtreamTimeZone178.store(r.jO("server_info").jS("timezone"), server, username)   // build 178
    }

    /**
     * Verbindingslimiet van de provider (user_info.max_connections / active_cons), of null als de server die niet
     * meestuurt. Korte time-out: alleen om bij een mislukte stream de juiste foutmelding te kiezen.
     */
    suspend fun connections(): ProviderConnections? {
        val u = api() ?: return null
        val r = runCatching { withTimeoutOrNull(6_000) { Net.json(u) } }.getOrNull() ?: return null
        val c = ProviderConnections.from(r.jO("user_info")) ?: return null
        ProviderLimit.store(server, username, c)
        return c
    }

    /**
     * Build 147 (diagnose): korte foutcode per mislukte lijst (`get_series` → "timeout", "http_500", …; nooit een URL).
     * Een mislukte lijst blijft leeg en raakt de andere lijsten niet (ze worden los en parallel opgehaald).
     */
    val errors = java.util.concurrent.ConcurrentHashMap<String, String>()

    private suspend fun list(action: String): List<JsonElement> {
        val u = api(action) ?: return emptyList()
        return try {
            Net.json(u).jItems.also { errors.remove(action) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            errors[action] = Build147Logic.Fetch.errorCode(e.javaClass.simpleName, e.message, (e as? StatusException)?.code)
            emptyList()
        }
    }

    /** Build 147: foutcode per soort (live, movie, series) van de laatste [rawLists]; de lijst zelf telt, niet de categorieën. */
    fun kindErrors(): Map<String, String> = buildMap {
        errors["get_live_streams"]?.let { put("live", it) }
        errors["get_vod_streams"]?.let { put("movie", it) }
        errors["get_series"]?.let { put("series", it) }
    }

    /** Ruwe Xtream-lijsten (zoals de server ze stuurt), voor [parse] en het bron-controlescherm. */
    data class RawLists(
        val liveCats: List<JsonElement>, val live: List<JsonElement>,
        val vodCats: List<JsonElement>, val vod: List<JsonElement>,
        val serCats: List<JsonElement>, val ser: List<JsonElement>,
    )

    /** Volledig antwoord van de inlog-aanroep (user_info/server_info), voor het bron-controlescherm. */
    suspend fun accountInfo(): JsonElement {
        val u = api() ?: throw Net.badURL()
        val r = Net.json(u)
        if (r.jO("user_info").jI("auth") != 1) throw authError
        return r
    }

    /** De zes lijsten parallel ophalen (een mislukte lijst = leeg). */
    suspend fun rawLists(): RawLists = coroutineScope {
        val liveCats = async { list("get_live_categories") }
        val live = async { list("get_live_streams") }
        val vodCats = async { list("get_vod_categories") }
        val vod = async { list("get_vod_streams") }
        val serCats = async { list("get_series_categories") }
        val ser = async { list("get_series") }
        RawLists(liveCats.await(), live.await(), vodCats.await(), vod.await(), serCats.await(), ser.await())
    }

    /**
     * Build 225: uitkomst van [library]: [library] = null betekent "ongewijzigd" (alle zes de downloads zijn gelijk aan die van
     * de vorige geslaagde import, de bewaarde catalogus geldt nog); [stored] = wat na een geslaagd wegschrijven bewaard mag
     * worden (null = niets bewaren: een lijst mislukt of fouten bij het inlezen).
     */
    class Imported(val library: Library?, val stored: Build225Logic.Fingerprint.Stored?)

    private suspend fun download(action: String, dest: java.io.File): Http.Saved? {
        val u = api(action) ?: return null
        return try {
            val r = Http.save(u, dest)
            if (!r.ok) throw Net.statusError(r.code, r.head)
            errors.remove(action)
            r
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            errors[action] = Build147Logic.Fetch.errorCode(e.javaClass.simpleName, e.message, (e as? StatusException)?.code)
            null
        }
    }

    private fun readText(f: java.io.File, charset: String): String {
        val cs = runCatching { java.nio.charset.Charset.forName(charset) }.getOrDefault(Charsets.UTF_8)
        var s = String(f.readBytes(), cs)
        if (s.isNotEmpty() && s[0] == '\uFEFF') s = s.substring(1)
        return s
    }

    /**
     * Live, films en series in één keer; omzetten op Dispatchers.Default. Series-info pas bij openen ([episodes]).
     * Build 148: elke lijst wordt na het ophalen omgezet en de ruwe JSON daarna losgelaten. [onFetched] = alle lijsten zijn binnen
     * (einde van "ophalen").
     *
     * Build 225: de zes lijsten (drie categorieën, drie streamlijsten) gaan parallel naar tijdelijke bestanden (met een SHA-256
     * tijdens het downloaden, niets in het geheugen). Zijn alle zes gelijk aan [prior], is [signature] gelijk en staat de bewaarde
     * catalogus er nog ([cachePresent]) en is het niet [force] (handmatig vernieuwen), dan wordt er niets ingelezen
     * ([Imported.library] = null). Anders worden de lijsten uit de bestanden ingelezen: bij grote servers of weinig geheugen
     * één lijst tegelijk (piekgeheugen = de grootste lijst, niet de som), anders parallel.
     */
    suspend fun library(
        onFetched: () -> Unit = {}, hidden: ((String) -> Boolean)? = null,
        signature: String, prior: Build225Logic.Fingerprint.Stored?, cachePresent: Boolean, force: Boolean,
    ): Imported = withContext(Dispatchers.Default) {
        val F = Build225Logic.Fingerprint
        val dir = java.io.File(AppState.appContext.cacheDir, "catalog225")
        // restanten van een eerder afgebroken download opruimen
        runCatching { dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3_600_000L) it.delete() } }
        val tag = System.nanoTime().toString(36)
        val files = F.ACTIONS.associateWith { java.io.File(dir, "$tag-$it.json") }
        try {
            val saved = coroutineScope {
                F.ACTIONS.map { a -> a to async(Dispatchers.IO) { download(a, files.getValue(a)) } }.associate { (a, d) -> a to d.await() }
            }
            onFetched()
            val hashes = F.ACTIONS.associateWith { a -> saved[a]?.takeIf { it.ok }?.sha256 }
            if (F.unchanged(prior, hashes, signature, cachePresent, force)) return@withContext Imported(null, prior)

            fun text(a: String): String? {
                val s = saved[a]?.takeIf { it.ok } ?: return null
                return readText(files.getValue(a), s.charset)
            }
            fun cats(a: String): Map<String, String> {
                try {
                    val t = text(a) ?: return emptyMap()
                    return categoryMap(Net.parse(t).jItems)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    errors[a] = Build147Logic.Fetch.errorCode(e.javaClass.simpleName, e.message, (e as? StatusException)?.code)
                    return emptyMap()
                }
            }
            val lc = cats("get_live_categories"); val vc = cats("get_vod_categories"); val sc = cats("get_series_categories")
            val other = L("Other")
            val liveExt = if (preferHLS) "m3u8" else "ts"
            // build 149: streamend per item inlezen (alleen de nodige velden, geen JSON-boom van de hele lijst); items uit
            // verborgen categorieën worden alleen geteld (Library.hiddenGroups) en pas bij weer aanzetten opgehaald
            val skipL = hidden?.let { Build149Logic.Skip(it) }
            val skipM = hidden?.let { Build149Logic.Skip(it) }
            val skipS = hidden?.let { Build149Logic.Skip(it) }
            val total = F.ACTIONS.sumOf { saved[it]?.bytes ?: 0L }
            val parallel = Build225Logic.Import.parallel(total, Runtime.getRuntime().maxMemory(), Device225.low)
            val gate = kotlinx.coroutines.sync.Semaphore(if (parallel) 3 else 1)
            val (channels, movies, series) = coroutineScope {
                val ch = async { gate.withPermit { streamLive(text("get_live_streams"), lc, other, liveExt, skipL) } }
                val mv = async { gate.withPermit { streamVod(text("get_vod_streams"), vc, other, skipM) } }
                val se = async { gate.withPermit { streamSeries(text("get_series"), sc, other, skipS) } }
                Triple(ch.await(), mv.await(), se.await())
            }
            val hg = LinkedHashMap<String, Int>()
            skipL?.counts?.forEach { (g, n) -> hg["live|$g"] = n }
            skipM?.counts?.forEach { (g, n) -> hg["movie|$g"] = n }
            skipS?.counts?.forEach { (g, n) -> hg["series|$g"] = n }
            Imported(Library(channels = channels, movies = movies, series = series, hiddenGroups = hg),
                F.stored(signature, hashes, clean = errors.isEmpty()))
        } finally {
            files.values.forEach { runCatching { it.delete() } }
        }
    }

    private fun stream(text: String?, action: String, keys: List<String>, block: (Build149Logic.Row) -> Unit) {
        if (text.isNullOrEmpty()) return
        try {
            Build149Logic.Stream.forEach(text, keys, MemoryGuard.check, block)
        } catch (e: Build149Logic.TooLarge) {
            throw MemoryGuard.tooLarge()
        } catch (e: IllegalArgumentException) {
            errors[action] = "bad_json"
        }
    }

    private fun streamLive(text: String?, lcMap: Map<String, String>, other: String, liveExt: String, skip: Build149Logic.Skip?): List<Channel> {
        val out = ArrayList<Channel>()
        stream(text, "get_live_streams", KEYS_LIVE) { l ->
            val sid = l["stream_id"] ?: return@stream
            val group = lcMap[l["category_id"] ?: ""] ?: other
            if (skip != null && skip.skip(group)) return@stream
            out += Channel(id = "x$sid", name = l["name"] ?: "Channel", logo = Net.urlValue(l["stream_icon"]), group = group,
                streamURL = "$server/live/$username/$password/$sid.$liveExt",
                epgID = l["epg_channel_id"]?.takeIf { it.isNotEmpty() },
                number = l.int("num"),
                catchupDays = Build178Logic.xtreamDays(l["tv_archive"], l["tv_archive_duration"]),
                radio = l["stream_type"] == "radio_streams")
        }
        out.trimToSize(); return out
    }

    private fun streamVod(text: String?, vcMap: Map<String, String>, other: String, skip: Build149Logic.Skip?): List<Movie> {
        val out = ArrayList<Movie>()
        stream(text, "get_vod_streams", KEYS_VOD) { v ->
            val sid = v["stream_id"] ?: return@stream
            val group = vcMap[v["category_id"] ?: ""] ?: other
            if (skip != null && skip.skip(group)) return@stream
            val p = TitleCleaner.parse(v["name"] ?: "")
            out += Movie(id = "xv$sid", title = p.title, year = v.int("year") ?: p.year, poster = Net.urlValue(v["stream_icon"]),
                group = group,
                streamURL = "$server/movie/$username/$password/$sid.${v["container_extension"] ?: "mp4"}",
                rating = v.double("rating"),
                addedAt = v.double("added")?.let { (it * 1000).toLong() },
                xtreamVodID = sid.toIntOrNull(), tmdbID = tmdbOf(v["tmdb"], v["tmdb_id"]))
        }
        out.trimToSize(); return out
    }

    private fun streamSeries(text: String?, scMap: Map<String, String>, other: String, skip: Build149Logic.Skip?): List<Series> {
        val out = ArrayList<Series>()
        stream(text, "get_series", KEYS_SERIES) { s ->
            val sid = s.int("series_id") ?: return@stream
            val group = scMap[s["category_id"] ?: ""] ?: other
            if (skip != null && skip.skip(group)) return@stream
            val p = TitleCleaner.parse(s["name"] ?: "")
            val y = s.int("year") ?: s["releaseDate"]?.take(4)?.toIntOrNull() ?: p.year
            out += Series(id = "xs$sid", title = p.title, year = y, poster = Net.urlValue(s["cover"]), group = group,
                plot = s["plot"], rating = s.double("rating"), xtreamSeriesID = sid,
                addedAt = s.double("last_modified")?.takeIf { it > 0 }?.let { (it * 1000).toLong() },
                tmdbID = tmdbOf(s["tmdb"], s["tmdb_id"]))
        }
        out.trimToSize(); return out
    }

    /** Build 154: TMDB-id uit `tmdb`/`tmdb_id` (getal of tekst); "0", leeg of geen getal = onbekend. */
    private fun tmdbOf(a: String?, b: String?): String? {
        for (v in listOf(a, b)) {
            val t = v?.trim()?.removeSuffix(".0") ?: continue
            if (t.isNotEmpty() && t != "0" && t.all { it.isDigit() }) return t.trimStart('0').ifEmpty { null }
        }
        return null
    }

    /** Categorie-id → naam (zoals [parse] ze gebruikt). */
    fun categoryMap(cats: List<JsonElement>): Map<String, String> {
        val other = L("Other")
        val m = HashMap<String, String>()
        for (c in cats) { val id = c.jS("category_id") ?: continue; if (id !in m) m[id] = c.jS("category_name") ?: other }
        return m
    }

    /** Ruwe lijsten omzetten naar een [Library] (zwaar: buiten de main thread aanroepen). */
    fun parse(raw: RawLists): Library {
        val other = L("Other")
        val liveExt = if (preferHLS) "m3u8" else "ts"
        return Library(channels = parseLive(raw.live, categoryMap(raw.liveCats), other, liveExt),
            movies = parseVod(raw.vod, categoryMap(raw.vodCats), other), series = parseSeries(raw.ser, categoryMap(raw.serCats), other))
    }

    private fun parseLive(list: List<JsonElement>, lcMap: Map<String, String>, other: String, liveExt: String): List<Channel> =
        list.mapNotNull { l ->
            val sid = l.jS("stream_id") ?: return@mapNotNull null
            Channel(id = "x$sid", name = l.jS("name") ?: "Channel", logo = Net.urlValue(l.jS("stream_icon")),
                group = lcMap[l.jS("category_id") ?: ""] ?: other,
                streamURL = "$server/live/$username/$password/$sid.$liveExt",
                epgID = l.jS("epg_channel_id")?.takeIf { it.isNotEmpty() },
                number = l.jI("num"),
                catchupDays = Build178Logic.xtreamDays(l.jS("tv_archive"), l.jS("tv_archive_duration")),
                radio = l.jS("stream_type") == "radio_streams")
        }

    private fun parseVod(list: List<JsonElement>, vcMap: Map<String, String>, other: String): List<Movie> =
        list.mapNotNull { v ->
            val sid = v.jS("stream_id") ?: return@mapNotNull null
            val p = TitleCleaner.parse(v.jS("name") ?: "")
            Movie(id = "xv$sid", title = p.title, year = v.jI("year") ?: p.year, poster = Net.urlValue(v.jS("stream_icon")),
                group = vcMap[v.jS("category_id") ?: ""] ?: other,
                streamURL = "$server/movie/$username/$password/$sid.${v.jS("container_extension") ?: "mp4"}",
                rating = v.jD("rating"),
                addedAt = v.jD("added")?.let { (it * 1000).toLong() },
                xtreamVodID = sid.toIntOrNull(), tmdbID = tmdbOf(v.jS("tmdb"), v.jS("tmdb_id")))
        }

    private fun parseSeries(list: List<JsonElement>, scMap: Map<String, String>, other: String): List<Series> =
        list.mapNotNull { s ->
            val sid = s.jI("series_id") ?: return@mapNotNull null
            val p = TitleCleaner.parse(s.jS("name") ?: "")
            val y = s.jI("year") ?: s.jS("releaseDate")?.take(4)?.toIntOrNull() ?: p.year
            Series(id = "xs$sid", title = p.title, year = y, poster = Net.urlValue(s.jS("cover")),
                group = scMap[s.jS("category_id") ?: ""] ?: other,
                plot = s.jS("plot"), rating = s.jD("rating"), xtreamSeriesID = sid,
                addedAt = s.jD("last_modified")?.takeIf { it > 0 }?.let { (it * 1000).toLong() },
                tmdbID = tmdbOf(s.jS("tmdb"), s.jS("tmdb_id")))
        }

    suspend fun episodes(series: Series): List<Episode> {
        val sid = series.xtreamSeriesID ?: return emptyList()
        val u = api("get_series_info", listOf("series_id" to sid.toString())) ?: return emptyList()
        val info = Net.json(u)
        val out = ArrayList<Episode>()
        val seen = HashSet<String>()
        for ((seasonKey, eps) in episodeGroups(info)) {
            for (e in eps) {
                val eid = e.jS("id") ?: e.jS("stream_id") ?: continue
                if (!seen.add(eid)) continue
                val i = e.jO("info")
                out.add(Episode(id = "xe$eid", seriesID = series.id,
                    season = e.jI("season") ?: seasonKey.toIntOrNull() ?: 1,
                    number = e.jI("episode_num") ?: 0,
                    title = e.jS("title") ?: e.jS("name") ?: L("Episode"),
                    streamURL = "$server/series/$username/$password/$eid.${e.jS("container_extension") ?: "mp4"}",
                    still = Net.urlValue(i.jS("movie_image")), plot = i.jS("plot"),
                    durationSeconds = i.jI("duration_secs")))
            }
        }
        return out.sortedWith(compareBy<Episode>({ it.season }, { it.number }))
    }

    /** Ruwe get_series_info (voor de detailpagina). */
    suspend fun seriesInfo(seriesID: Int): JsonObject? {
        val u = api("get_series_info", listOf("series_id" to seriesID.toString())) ?: return null
        return runCatching { Net.json(u).jObj }.getOrNull()
    }

    /** "info" uit get_vod_info (voor de detailpagina). */
    suspend fun vodInfo(vodID: Int): JsonObject? {
        val u = api("get_vod_info", listOf("vod_id" to vodID.toString())) ?: return null
        return runCatching { Net.json(u).jO("info") }.getOrNull()
    }

    val xmltvURL: String? get() = Net.url("$server/xmltv.php", listOf("username" to username, "password" to password))

    /**
     * Catch-up / terugkijken (tv_archive). Build 178: de tijd in de tijdzone van de server (server_info.timezone;
     * onbekend = die van het apparaat, zoals voorheen) en de duur naar boven afgerond.
     */
    fun catchupURL(channel: Channel, start: Long, end: Long): String? {
        if (!channel.id.startsWith("x")) return null
        return Build178Logic.xtreamURL(server, username, password, channel.id.drop(1), start, end, XtreamTimeZone178.zone(server, username))
    }

    /** Build 178: de gids van één zender met archief (get_simple_data_table, met has_archive). Leeg bij een fout. */
    suspend fun archiveEPG(channel: Channel): List<EPGProgram> {
        if (!channel.id.startsWith("x")) return emptyList()
        val u = api("get_simple_data_table", listOf("stream_id" to channel.id.drop(1))) ?: return emptyList()
        val r = runCatching { withTimeoutOrNull(20_000) { Net.json(u) } }.getOrNull() ?: return emptyList()
        val o = r.jObj ?: return emptyList()
        val raw = o["epg_listings"]
        val items: List<JsonElement> = when (raw) {
            is kotlinx.serialization.json.JsonArray -> raw.toList()
            is kotlinx.serialization.json.JsonObject -> raw.values.toList()
            else -> emptyList()
        }
        val maps = items.mapNotNull { it.jObj }.map { m -> m.keys.associateWith { k -> m.jS(k) } }
        val key = channel.epgID ?: channel.id
        return Build178Logic.simpleTable(maps).map { EPGProgram(key, it.title, it.description, it.start, it.end, archive = it.archive) }
    }
}

/**
 * Limiet van de IPTV-provider (Xtream). Staat los van de streamlimiet van Bingr (eigen telling op de server, zie
 * CONTRACT.md); die wordt hier nooit uit afgeleid. Alleen om bij een mislukte stream te kunnen zeggen dat de provider
 * vol zit, in plaats van een algemene fout. Niet vooraf blokkeren: active_cons loopt bij providers achter.
 */
data class ProviderConnections(
    /** max_connections; 0 = onbekend of onbeperkt */
    val max: Int,
    /** active_cons */
    val active: Int,
) {
    /** Alle verbindingen van de provider in gebruik */
    val atLimit: Boolean get() = max > 0 && active >= max

    /** Melding als het afspelen mislukt en de provider vol zit */
    val message: String
        get() = if (max == 1)
            L("Your IPTV subscription allows 1 connection at a time and it is in use. This is a limit of your provider, not of Bingr.")
        else L("Your IPTV subscription allows up to %d connections at the same time and they are all in use. This is a limit of your provider, not of Bingr.", max)

    companion object {
        fun from(userInfo: JsonObject?): ProviderConnections? {
            val m = userInfo.jI("max_connections") ?: return null
            return ProviderConnections(m, userInfo.jI("active_cons") ?: 0)
        }
    }
}

/** Laatst bekende providerlimiet per server + gebruikersnaam (geheugen, niet bewaard). */
/**
 * Build 178: tijdzone van een Xtream-server (server_info.timezone bij het inloggen), bewaard per server en gebruiker
 * (sleutel gehasht, alleen de naam van de tijdzone). Onbekend = de tijdzone van het apparaat.
 */
object XtreamTimeZone178 {
    private val memory = java.util.concurrent.ConcurrentHashMap<String, String>()
    private fun key(server: String, username: String) = "tz." + (server + "|" + username).hashCode().toUInt().toString(36)
    private val prefs get() = runCatching {
        nl.lrvdlinden.bingr.AppState.appContext.getSharedPreferences("bingr.xtreamtz", android.content.Context.MODE_PRIVATE)
    }.getOrNull()

    fun store(name: String?, server: String, username: String) {
        val n = name?.trim().orEmpty()
        if (n.isEmpty() || !java.util.TimeZone.getAvailableIDs().contains(n)) return
        val k = key(server, username)
        memory[k] = n
        prefs?.edit()?.putString(k, n)?.apply()
    }

    fun zone(server: String, username: String): java.util.TimeZone {
        val k = key(server, username)
        val n = memory[k] ?: prefs?.getString(k, null)?.also { memory[k] = it }
        return Build178Logic.zone(n)
    }
}

object ProviderLimit {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Pair<ProviderConnections, Long>>()

    fun store(server: String, username: String, c: ProviderConnections) {
        cache["$server|$username"] = c to System.currentTimeMillis()
    }

    private fun client(s: PlaylistSource?): XtreamClient? =
        s?.takeIf { it.kind == PlaylistKind.XTREAM }?.let { XtreamClient(it, Store.secret(it.passwordKey) ?: "") }

    /** Build 208: laatst bekende limiet van deze server (Xtream) en hoe oud die is (ms), of null. */
    fun cached(s: PlaylistSource?): Pair<ProviderConnections, Long>? {
        val x = client(s) ?: return null
        val e = cache["${x.server}|${x.username}"] ?: return null
        return e.first to (System.currentTimeMillis() - e.second)
    }

    /**
     * Build 208: verse stand van de provider (user_info) vóór het starten van een stream; null als er geen Xtream-server
     * is, de server de limiet niet meestuurt of niet binnen [timeoutMs] antwoordt. Stopt of start zelf geen stream.
     */
    suspend fun fresh(s: PlaylistSource?, timeoutMs: Long = 3_000): ProviderConnections? {
        val x = client(s) ?: return null
        return runCatching { kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { x.connections() } }.getOrNull()
    }

    /** Vóór het afspelen: de limiet van de provider alvast ophalen (alleen Xtream; blokkeert niets). */
    suspend fun prime(s: PlaylistSource?) {
        val x = client(s) ?: return
        val t = cache["${x.server}|${x.username}"]?.second
        if (t != null && System.currentTimeMillis() - t < 60_000) return
        x.connections()
    }

    /**
     * Na een mislukte stream: opnieuw controleren. Geeft de melding als alle verbindingen van de provider in gebruik
     * zijn, anders null (dan blijft de gewone foutmelding staan). M3U e.d.: altijd null.
     */
    suspend fun failureMessage(s: PlaylistSource?): String? {
        val x = client(s) ?: return null
        val c = x.connections() ?: cache["${x.server}|${x.username}"]?.first ?: return null
        return if (c.atLimit) c.message + "\n\n" + tip else null
    }

    /** Tip onder de providermelding: een net gesloten verbinding telt bij de provider vaak nog even mee. */
    val tip: String
        get() = L("Stop the stream on your other device, or wait a moment: your provider sometimes only releases a connection you just closed after a minute.")
}
