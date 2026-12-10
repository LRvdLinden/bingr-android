package nl.lrvdlinden.bingr

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
    /** Build 229: de titel van de video achter een BingrTV-zender (de zender zelf heet BingrTV) */
    fun videoTitle(c: Channel): String? = if (isChannel(c)) items.firstOrNull { Build226Logic.Ids.channel(it.id) == c.id }?.title else null
    fun isID(id: String?): Boolean = Build226Logic.Ids.isBingrTV(id)

    // MARK: ophalen

    /**
     * Lijst ophalen bij het starten van de app en als de links bijna verlopen zijn ([force]: altijd). Doet niets zonder server,
     * in een kinderprofiel of als de schakelaar uit staat. Een fout laat de oude lijst staan.
     */
    fun refresh(force: Boolean = false) {
        BingrTVProfile.migrateIfNeeded()   // build 229: eenmalig de lokale opslag naar het profiel (wacht op een actief profiel)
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

    /** Build 230: de Live TV-video's op volgorde voor de gids, oud naar nieuw. */
    private fun guideVideos(): List<Build228Logic.Video> = Build226Logic.Pin.guideOrder(Build228Logic.channels(catalog)) { it.sort }

    /**
     * Build 230: BingrTV is in de gids één zender (zoals een echte zender); hij wijst naar de video die in het nagebootste
     * dagschema nu "loopt". De gids zet de video's als programma's onder de zender ([guidePrograms]).
     */
    fun guideChannels(): List<Channel> {
        if (!liveVisible) return emptyList()
        val v = guideVideos()
        val now = System.currentTimeMillis()
        val slots = Build226Logic.Schedule.slots(v.size, Build164Logic.Days.start(now, 0), Build164Logic.Days.end(now, 0))
        val i = (Build226Logic.Schedule.nowSlot(slots, now) ?: slots.firstOrNull())?.let { v[it.index] } ?: return emptyList()
        return listOf(Channel(id = Build226Logic.Ids.channel(i.id), name = Build226Logic.TITLE, logo = i.cover, group = Build226Logic.TITLE, streamURL = videoOf(i)))
    }

    /** Build 230: het nagebootste dagschema van BingrTV (gisteren, vandaag, morgen): elke video een programma met eigen titel en cover. */
    fun guidePrograms(): List<EPGProgram> {
        if (!liveVisible) return emptyList()
        val v = guideVideos()
        val now = System.currentTimeMillis()
        return (-1..1).flatMap { off ->
            Build226Logic.Schedule.slots(v.size, Build164Logic.Days.start(now, off), Build164Logic.Days.end(now, off)).map { sl ->
                val i = v[sl.index]
                EPGProgram(channelID = Build226Logic.Ids.channel(i.id), title = i.title, description = i.description, start = sl.start, end = sl.end, image = i.cover)
            }
        }
    }

    /** Build 230: een regel in het schema speelt meteen die video; false = niet van BingrTV. */
    fun playProgram(p: EPGProgram): Boolean {
        val i = items.firstOrNull { Build226Logic.Ids.channel(it.id) == p.channelID } ?: return false
        play(Channel(id = p.channelID, name = i.title, logo = i.cover, group = Build226Logic.TITLE, streamURL = videoOf(i)))
        return true
    }

    /** Zenders voor de categorie "BingrTV" in Live TV: video's met `live` (zonder gids). */
    fun channels(): List<Channel> {
        if (!liveVisible) return emptyList()
        return Build228Logic.channels(catalog).map { i ->
            Channel(id = Build226Logic.Ids.channel(i.id), name = Build226Logic.TITLE, logo = i.cover, group = Build226Logic.TITLE, streamURL = videoOf(i))   // build 229: zendernaam BingrTV (balk: logo op zwart; kaart: de cover)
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
            artwork = c.logo, resumeAt = BingrTVProfile.resume(c.id)))
    }

    /**
     * De serie bij een sleutel uit Mijn lijst (`bingrtv|bingrtv:<uuid>`, build 229: gewoon in het profiel); null als de lijst hem niet kent of
     * BingrTV niet zichtbaar is (de sleutel blijft dan in het profiel staan, hij wordt alleen niet getoond).
     */
    fun seriesForKey(key: String): Series? {
        val u = Build229Logic.Keys.uuidOf(key) ?: return null
        return seriesFor(u)
    }

    /** Staat deze serie (of video) in Mijn lijst? Een video van een serie telt voor zijn serie. */
    fun inMyList(playableID: String): Boolean = BingrTVProfile.inMyList(playableID)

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


/** Build 229: de BingrTV-zender in Live TV is een zwart vlak met het BingrTV-logo (geen cover). */
@Composable
fun BingrTVChannelArt(modifier: Modifier = Modifier, logoHeight: Dp = 14.dp) {
    // build 231: het logo blijft binnen 68% van de breedte van het vlak, zodat het niet tegen de randen aan loopt
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.background(androidx.compose.ui.graphics.Color.Black), contentAlignment = androidx.compose.ui.Alignment.Center) {
        val maxH = maxWidth * 0.68f / Build226Logic.Watermark.LOGO_RATIO
        BingrTVLogo(if (logoHeight < maxH) logoHeight else maxH)
    }
}
