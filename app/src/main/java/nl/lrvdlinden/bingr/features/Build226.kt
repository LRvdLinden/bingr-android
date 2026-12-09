package nl.lrvdlinden.bingr

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * Build 226 (Android): BingrTV, de Android-kant van [Build226Logic] en (build 228) [Build228Logic] (logica en tests staan daar).
 *
 * Eigen video's van Bingr (functie `bingrtv`): in Live TV de categorie "BingrTV" (een zender per video met `live`, speelt de mp4
 * vanaf het begin) en in Series en op Home de rij "BingrTV" (een kaart per serie met seizoenen en afleveringen; een losse video is een
 * serie met één aflevering). Zichtbaar als de schakelaar in de instellingen aan staat, er minstens één server is, het profiel geen
 * kinderprofiel is en er voor die plek iets is (Live TV: een zender, Series en Home: een serie). Tijdens afspelen staat het logo
 * rechtsboven en gaat er anoniem een sessie-event naar de functie (start, elke 60 s kijktijd, stop).
 */
object BingrTV {
    private class Parsed(val catalog: Build228Logic.Catalog, val ttl: Int)

    /** De lijst zoals de functie hem gaf (build 228: video's en series). Leeg zolang er niets is opgehaald. */
    var catalog by mutableStateOf(Build228Logic.Catalog.EMPTY); private set
    /** Alle video's uit de lijst (zenders en afleveringen), op volgorde. */
    val items: List<Build228Logic.Video> get() = catalog.videos
    private var enabledState by mutableStateOf(Prefs.bool(Build226Logic.PREF_ENABLED, true))
    @Volatile private var fetchedAt = 0L
    @Volatile private var ttl = Build226Logic.Refresh.DEFAULT_TTL_SECONDS
    private var job: Job? = null

    /** Schakelaar in de instellingen (per apparaat, standaard aan). Aanzetten haalt de lijst meteen op. */
    var enabled: Boolean
        get() = enabledState
        set(v) {
            enabledState = v
            Prefs.put(Build226Logic.PREF_ENABLED, v)
            if (v) refresh(force = true)
        }

    private fun kids(): Boolean = Store.activeProfile?.kids == true

    /** Moet BingrTV nu in Live TV staan (minstens één zender)? */
    val liveVisible: Boolean
        get() = Build228Logic.liveVisible(enabledState, Store.playlists.size, kids(), Build228Logic.channels(catalog).size)

    /** Moet BingrTV nu in Series en op Home staan (minstens één serie)? */
    val seriesVisible: Boolean
        get() = Build228Logic.seriesVisible(enabledState, Store.playlists.size, kids(), Build228Logic.shows(catalog).size)

    /** Staat BingrTV ergens (Live TV of Series)? */
    val visible: Boolean get() = liveVisible || seriesVisible

    /** Mag de schakelaar in de instellingen getoond worden (er is een server en het is geen kinderprofiel)? */
    val settingAvailable: Boolean
        get() = Store.playlists.isNotEmpty() && !kids()

    fun isChannel(c: Channel): Boolean = Build226Logic.Ids.isChannel(c.id)
    fun isID(id: String?): Boolean = Build226Logic.Ids.isBingrTV(id)

    // MARK: ophalen

    /**
     * Lijst ophalen bij het starten van de app en als de links bijna verlopen zijn ([force]: altijd). Doet niets zonder server,
     * in een kinderprofiel of als de schakelaar uit staat. Een fout laat de oude lijst staan.
     */
    fun refresh(force: Boolean = false) {
        if (!Secrets.accountsConfigured) return
        if (!Build226Logic.Gate.mayFetch(enabledState, Store.playlists.size, kids())) return
        if (!force && !Build226Logic.Refresh.stale(fetchedAt, ttl, System.currentTimeMillis())) return
        if (job?.isActive == true) return
        job = AppScope.launch(Dispatchers.IO) { load() }
    }

    /** Eén keer de lijst ophalen en bewaren. True = gelukt. */
    private suspend fun load(): Boolean {
        val parsed = fetch() ?: return false
        withContext(Dispatchers.Main) {
            catalog = parsed.catalog
            ttl = parsed.ttl
            fetchedAt = System.currentTimeMillis()
        }
        return true
    }

    private suspend fun fetch(): Parsed? {
        return try {
            // build 228: v=2 geeft ook de series; een oude functie antwoordt zonder `series` en dan is elke video een losse serie
            val r = Http.request(Secrets.supabaseUrl + "/functions/v1/bingrtv", method = "POST",
                headers = mapOf("apikey" to Secrets.supabaseAnonKey, "Accept" to "application/json"),
                jsonBody = "{\"action\":\"list\",\"v\":2}")
            if (r.ok) parse(r.body) else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun str(o: JsonObject, k: String): String? = o[k]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun url(o: JsonObject, k: String): String? = o[k]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }

    private fun parse(body: String): Parsed? {
        val root = Http.json.parseToJsonElement(body).jsonObject
        if (root["ok"]?.jsonPrimitive?.booleanOrNull != true) return null
        val arr = root["items"]?.jsonArray ?: return null
        val videos = ArrayList<Build228Logic.Video>(arr.size)
        for (el in arr) {
            val o: JsonObject = el.jsonObject
            val id = str(o, "id") ?: continue
            val video = url(o, "video") ?: continue
            videos.add(Build228Logic.Video(
                id = id,
                title = str(o, "title") ?: continue,
                description = str(o, "description"),
                cover = url(o, "cover"),
                poster = Build226Logic.Poster.clean(o["poster"]?.jsonPrimitive?.contentOrNull),
                video = video,
                videoHd = url(o, "videoHd"),
                sort = o["sort"]?.jsonPrimitive?.intOrNull ?: 100,
                live = o["live"]?.jsonPrimitive?.booleanOrNull ?: true,
                inSeries = o["inSeries"]?.jsonPrimitive?.booleanOrNull ?: true,
                seriesId = str(o, "seriesId"),
                season = (o["season"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 99),
                episode = (o["episode"]?.jsonPrimitive?.intOrNull ?: 1).coerceIn(1, 9999),
            ))
        }
        // geen `series` (of geen lijst) = antwoord van een oude functie
        val seriesArr = root["series"] as? JsonArray
        val lines: List<Build228Logic.Line>? = seriesArr?.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = str(o, "id") ?: return@mapNotNull null
            val title = str(o, "title") ?: return@mapNotNull null
            Build228Logic.Line(id, title, str(o, "description"), url(o, "cover"), Build226Logic.Poster.clean(o["poster"]?.jsonPrimitive?.contentOrNull),
                o["sort"]?.jsonPrimitive?.intOrNull ?: 100)
        }
        return Parsed(Build228Logic.normalize(videos, lines), Build226Logic.Refresh.ttl(root["ttl"]?.jsonPrimitive?.intOrNull))
    }

    /** Nieuwe afspeellink voor een item (id van kanaal, serie of aflevering) na een fout, bijvoorbeeld een verlopen link (403). */
    suspend fun freshURL(playableID: String): String? {
        if (!load()) return null
        val uuid = Build226Logic.Ids.uuid(playableID)
        val v = catalog.videos.firstOrNull { it.id == uuid } ?: return null
        return videoOf(v)
    }

    private fun videoOf(i: Build228Logic.Video): String = Build226Logic.Video.pick(i.video, i.videoHd, Device225.low)

    // MARK: Live TV en Series

    /** Zenders voor de categorie "BingrTV" in Live TV: video's met `live` (zonder gids). */
    fun channels(): List<Channel> {
        if (!liveVisible) return emptyList()
        return Build228Logic.channels(catalog).map { i ->
            Channel(id = Build226Logic.Ids.channel(i.id), name = i.title, logo = i.cover, group = Build226Logic.TITLE, streamURL = videoOf(i))
        }
    }

    private fun toSeries(s: Build228Logic.Show): Series {
        val sid = Build226Logic.Ids.series(s.id)
        return Series(
            id = sid, title = s.title, poster = Build226Logic.Poster.forSeries(s.poster, s.cover), group = Build226Logic.TITLE, plot = s.description,
            episodes = s.episodes.map { v ->
                Episode(
                    id = Build226Logic.Ids.episode(v.id), seriesID = sid, season = v.season, number = v.episode,
                    // een losse video heeft geen eigen afleveringstitel (de serie is de video): "Aflevering 1"
                    title = if (s.loose) L("Episode %d", 1) else v.title,
                    streamURL = videoOf(v), still = v.cover, plot = if (s.loose) s.description else (v.description ?: s.description),
                )
            },
        )
    }

    /** Series voor de rij "BingrTV" (Series en Home): een kaart per serie; een losse video is een serie met één aflevering. */
    fun series(): List<Series> {
        if (!seriesVisible) return emptyList()
        return Build228Logic.shows(catalog).map { toSeries(it) }
    }

    /** De serie bij een uuid van een serie of een video (voor links); null als de lijst hem niet kent of BingrTV niet zichtbaar is. */
    fun seriesFor(uuid: String): Series? {
        if (!seriesVisible) return null
        return Build228Logic.showFor(Build228Logic.shows(catalog), uuid)?.let { toSeries(it) }
    }

    /** "Seizoen 1 · Aflevering 2" (en bij een echte aflevering ook de titel erachter) voor de speler. */
    fun episodeSubtitle(e: Episode): String {
        val label = L("Season %d · Episode %d", e.season, e.number)
        val loose = Build228Logic.shows(catalog).firstOrNull { it.loose && Build226Logic.Ids.series(it.id) == e.seriesID } != null
        return if (loose || e.title.isBlank()) label else label + " · " + e.title
    }

    /** De aflevering na [itm] in dezelfde serie (voor "Volgende aflevering"); null bij de laatste of als de lijst hem niet kent. */
    fun nextEpisode(itm: PlayableItem): PlayableItem? {
        val next = Build228Logic.nextAfter(Build228Logic.shows(catalog), Build226Logic.Ids.uuid(itm.id)) ?: return null
        val shows = Build228Logic.shows(catalog)
        val (show, _) = Build228Logic.episodeFor(shows, next.id) ?: return null
        val s = toSeries(show)
        val e = s.episodes.firstOrNull { it.id == Build226Logic.Ids.episode(next.id) } ?: return null
        return Playables.episode(e, s, null)
    }

    /**
     * Een BingrTV-kanaal afspelen. Het is een gewone video (spoelbaar, vanaf het begin) en geen live-zender: geen zappen,
     * geen gids, geen terugkijken.
     */
    fun play(c: Channel) {
        val url = c.streamURL ?: return
        AppState.play(PlayableItem(id = c.id, title = c.name, subtitle = Build226Logic.TITLE, url = url, type = MediaType.MOVIE,
            artwork = c.logo, resumeAt = BingrTVLocal.resume(c.id)))
    }

    /** BingrTV-series in Mijn lijst (alleen lokaal), laatst toegevoegd eerst; bewaard onder de uuid van de serie (of van een losse video). */
    fun mySeries(): List<Series> {
        val listed = BingrTVLocal.myList
        if (listed.isEmpty() || !seriesVisible) return emptyList()
        return Build228Logic.myShows(listed, Build228Logic.shows(catalog)).map { toSeries(it) }
    }

    /** Staat deze serie (of video) in Mijn lijst? Een video van een serie telt voor zijn serie. */
    fun inMyList(playableID: String): Boolean {
        val uuid = Build226Logic.Ids.uuid(playableID)
        val listed = BingrTVLocal.myList
        if (uuid in listed) return true
        val shows = Build228Logic.shows(catalog)
        val show = Build228Logic.showFor(shows, uuid) ?: return false
        return listed.any { Build228Logic.sameShow(shows, it, show.id) }
    }

    /** Verder kijken: een video hervatten op het bewaarde punt (zender of de aflevering van de serie). */
    fun resume(playableID: String) {
        val uuid = Build226Logic.Ids.uuid(playableID)
        if (Build226Logic.Ids.isChannel(playableID)) {
            val c = channels().firstOrNull { Build226Logic.Ids.uuid(it.id) == uuid } ?: return
            play(c)
            return
        }
        val (show, v) = Build228Logic.episodeFor(Build228Logic.shows(catalog), uuid) ?: return
        val s = toSeries(show)
        val e = s.episodes.firstOrNull { it.id == Build226Logic.Ids.episode(v.id) } ?: return
        AppState.play(Playables.episode(e, s, null))
    }

    // MARK: sessie-events

    private val device: String by lazy { Build226Logic.Session.device(Build.MANUFACTURER, Build.MODEL) }

    /** Eén anoniem event (de functie bewaart per sessie de hoogste kijktijd). Gaat op de achtergrond weg; het antwoord wordt genegeerd. */
    fun sendEvent(session: String, itemUUID: String, surface: String, seconds: Int) {
        if (!Secrets.accountsConfigured) return
        val body = Build226Logic.Session.eventBody(session, itemUUID, surface, Entitlements.platform, device, seconds) ?: return
        AppScope.launch(Dispatchers.IO) {
            try {
                withTimeoutOrNull(8_000L) {
                    Http.request(Secrets.supabaseUrl + "/functions/v1/bingrtv", method = "POST",
                        headers = mapOf("apikey" to Secrets.supabaseAnonKey, "Accept" to "application/json"), jsonBody = body)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // een event dat niet aankomt is niet erg
            }
        }
    }
}

/**
 * Build 226: wat BingrTV alleen op dit apparaat bewaart: afspeelvoortgang (hervatten en Verder kijken), uitgekeken video's
 * (build 228, per aflevering) en Mijn lijst. Staat in de lokale Prefs onder [Build226Logic.Local.PREF_KEY]: nooit via het account
 * of de cloud, en nooit naar TMDB of Trakt.
 */
object BingrTVLocal {
    private var state: Build226Logic.Local.State = Build226Logic.Local.EMPTY
    private var loaded = false
    /** Telt op bij elke wijziging (voor Verder kijken, Mijn lijst en de knop op de detailpagina). */
    var version by mutableIntStateOf(0); private set

    private fun ensure() {
        if (loaded) return
        state = Build226Logic.Local.decode(Prefs.string(Build226Logic.Local.PREF_KEY))
        loaded = true
    }

    private fun change(next: Build226Logic.Local.State) {
        state = next
        Prefs.put(Build226Logic.Local.PREF_KEY, Build226Logic.Local.encode(next))
        version++
    }

    /** Mijn lijst: uuid's van series (of losse video's, zonder voorvoegsel), laatst toegevoegd eerst. */
    val myList: List<String>
        get() {
            @Suppress("UNUSED_VARIABLE") val v = version
            ensure()
            return state.myList
        }

    fun inMyList(playableID: String): Boolean = BingrTV.inMyList(playableID)

    /**
     * Mijn lijst aan of uit voor een serie. Uit haalt ook de oude vermelding onder de uuid van een losse video weg
     * (build 227 bewaarde de uuid van de video).
     */
    fun setMyList(playableID: String, on: Boolean) {
        ensure()
        val uuid = Build226Logic.Ids.uuid(playableID)
        var list = state.myList
        if (!on) {
            val shows = Build228Logic.shows(BingrTV.catalog)
            val show = Build228Logic.showFor(shows, uuid)
            if (show != null) for (u in list.toList()) if (Build228Logic.sameShow(shows, u, show.id)) list = Build226Logic.Local.setListed(list, u, false)
        }
        change(state.copy(myList = Build226Logic.Local.setListed(list, uuid, on)))
    }

    /** Fractie (0...1) om mee te hervatten voor dit afspeel-id (zender of aflevering); 0 = van het begin. */
    fun resume(playableID: String): Double {
        ensure()
        return Build226Logic.Local.resumeFraction(state.progress.firstOrNull { it.id == playableID })
    }

    /** Is deze aflevering (of video) uitgekeken? */
    fun isWatched(playableID: String): Boolean {
        @Suppress("UNUSED_VARIABLE") val v = version
        ensure()
        return Build228Logic.isWatched(state.watched, playableID)
    }

    /** Fractie voor de balk bij een aflevering: null = niets om te tonen, 1 = uitgekeken. */
    fun fraction(playableID: String): Double? {
        @Suppress("UNUSED_VARIABLE") val v = version
        ensure()
        val f = Build228Logic.shownFraction(state.progress.firstOrNull { it.id == playableID }?.fraction, isWatched(playableID))
        return if (f > 0.0) f else null
    }

    /** [base] (de gewone voortgang) aangevuld met de lokale voortgang van BingrTV, voor de detailpagina van een serie. */
    fun overlay(base: Map<String, ProgressEntry>): Map<String, ProgressEntry> {
        @Suppress("UNUSED_VARIABLE") val v = version
        ensure()
        if (state.progress.isEmpty()) return base
        val m = HashMap(base)
        for (e in state.progress) m[e.id] = ProgressEntry(fraction = e.fraction, position = e.position, updated = e.updated, title = e.title, artwork = e.artwork)
        return m
    }

    /** Afleveringen als gezien of niet gezien markeren (de knop op de detailpagina). */
    fun setWatched(ids: List<String>, watched: Boolean) {
        ensure()
        var w = state.watched
        var p = state.progress
        for (id in ids) {
            if (watched) { w = Build226Logic.Local.markWatched(w, id); p = Build226Logic.Local.remove(p, id) }
            else w = Build226Logic.Local.unmarkWatched(w, id)
        }
        change(state.copy(progress = p, watched = w))
    }

    /** Voortgang bewaren (de speler doet dit elke 10 s en bij stoppen); vanaf 95% telt het als gezien. */
    fun save(playableID: String, title: String, artwork: String?, fraction: Double, seconds: Double) {
        ensure()
        val e = Build226Logic.Local.Entry(playableID, fraction, seconds, System.currentTimeMillis(), title, artwork)
        val next = Build226Logic.Local.record(state.progress, e)
        // build 228: uitgekeken blijft per aflevering bewaard; opnieuw beginnen te kijken (vanaf 2%) haalt het weg
        val w = if (Build226Logic.Local.isWatched(fraction)) Build226Logic.Local.markWatched(state.watched, playableID)
            else if (fraction >= Build226Logic.Local.MIN_FRACTION) Build226Logic.Local.unmarkWatched(state.watched, playableID)
            else state.watched
        if (next !== state.progress || w !== state.watched) change(state.copy(progress = next, watched = w))
    }

    fun clear(playableID: String) {
        ensure()
        change(state.copy(progress = Build226Logic.Local.remove(state.progress, playableID)))
    }

    /**
     * Tegels voor Verder kijken: alleen onafgemaakte zenders-video's (als Live TV zichtbaar is) en afleveringen (als Series zichtbaar is),
     * een tegel per serie met de poster van de serie, de serietitel en "S1 E2 · x min over"; [filter] zoals bij de andere tegels.
     */
    fun continueItems(filter: Filter): List<ContinueItem> {
        val liveOn = BingrTV.liveVisible
        val seriesOn = BingrTV.seriesVisible
        if (!liveOn && !seriesOn) return emptyList()
        @Suppress("UNUSED_VARIABLE") val v = version
        ensure()
        val cat = BingrTV.catalog
        val rows = Build228Logic.continueRows(state.progress, cat, Build228Logic.shows(cat), liveOn, seriesOn)
        val out = ArrayList<ContinueItem>()
        for (r in rows) {
            val e = r.entry
            val sh = r.show
            val isMovie = sh == null
            if (filter == Filter.MOVIES && !isMovie) continue
            if (filter == Filter.SERIES && isMovie) continue
            val left = if (e.fraction > 0.0) maxOf(0.0, e.position / e.fraction - e.position) else 0.0
            val min = L("%d min left", (left / 60).toInt())
            // aflevering: poster van de serie (anders de cover), serietitel en "S1 E2 · x min over"; zender: de cover van de video
            val title = if (sh == null) r.video.title else sh.title
            val sub = if (sh == null) min else Build228Logic.tag(r.video.season, r.video.episode) + " · " + min
            val art = if (sh == null) r.video.cover ?: e.artwork else Build226Logic.Poster.forSeries(sh.poster, sh.cover) ?: e.artwork
            out.add(ContinueItem(e.id, title.ifBlank { Build226Logic.TITLE }, sub, art,
                e.fraction, e.updated, isMovie, position = if (e.position > 0) e.position else null))
        }
        return out
    }
}

/** Het BingrTV-logo (witte letters, voor donkere achtergronden) met een vaste hoogte. */
@Composable
fun BingrTVLogo(height: Dp, modifier: Modifier = Modifier, onLight: Boolean = false) {
    Image(
        painterResource(if (onLight) R.drawable.bingrtv_logo_ink else R.drawable.bingrtv_logo),
        contentDescription = Build226Logic.TITLE,
        modifier = modifier.height(height).aspectRatio(Build226Logic.Watermark.LOGO_RATIO),
        contentScale = ContentScale.Fit,
    )
}

/**
 * In de speler bij een BingrTV-item: het watermerk rechtsboven (15% van de breedte van het videovlak, dekking 0,58, niet
 * focusbaar en niet klikbaar), de sessie-events en één nieuwe poging met een verse link als de afspeellink geweigerd werd.
 * Bij andere items doet dit niets.
 */
@Composable
fun BingrTVPlayerHooks(player: PlayerController) {
    val itm = player.item
    if (!Build226Logic.Ids.isBingrTV(itm.id)) return
    val itemID = itm.id
    val isEpisode = itm.type == MediaType.EPISODE

    // sessie: start (0 s), elke 60 s kijktijd en bij stoppen
    LaunchedEffect(itemID) {
        val session = java.util.UUID.randomUUID().toString()
        val uuid = Build226Logic.Ids.uuid(itemID)
        val surface = Build226Logic.Session.surface(isEpisode)
        var seconds = 0
        var sent = 0
        BingrTV.sendEvent(session, uuid, surface, 0)
        try {
            while (true) {
                delay(1_000L)
                if (player.isPlaying) seconds++
                if (Build226Logic.Session.due(seconds, sent)) {
                    sent = seconds
                    BingrTV.sendEvent(session, uuid, surface, seconds)
                }
            }
        } finally {
            BingrTV.sendEvent(session, uuid, surface, seconds)
        }
    }

    // verlopen of geweigerde link (403): lijst vernieuwen en één keer opnieuw proberen met de nieuwe link
    var retried by remember(itemID) { mutableStateOf(false) }
    val failed = player.errorText != null
    LaunchedEffect(itemID, failed) {
        if (!failed || retried) return@LaunchedEffect
        retried = true
        val url = BingrTV.freshURL(itemID) ?: return@LaunchedEffect
        if (player.dismissed || player.item.id != itemID) return@LaunchedEffect
        player.playAlternative(url)
    }

    // watermerk
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val place = Build226Logic.Watermark.place(maxWidth.value, maxHeight.value)
        if (place.width > 0f) {
            Image(
                painterResource(R.drawable.bingrtv_logo),
                contentDescription = null,
                modifier = Modifier.offset(place.x.dp, place.y.dp).width(place.width.dp)
                    .aspectRatio(Build226Logic.Watermark.LOGO_RATIO).alpha(Build226Logic.Watermark.ALPHA),
                contentScale = ContentScale.Fit,
            )
        }
    }
}
