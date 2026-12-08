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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * Build 226 (Android): BingrTV, de Android-kant van [Build226Logic] (logica en tests staan daar).
 *
 * Eigen video's van Bingr (functie `bingrtv`): in Live TV de categorie "BingrTV" (een kanaal per video, speelt de mp4 vanaf het
 * begin) en in Series de rij "BingrTV" (een serie per video met één aflevering). Zichtbaar als de schakelaar in de instellingen
 * aan staat, er minstens één server is en het profiel geen kinderprofiel is. Tijdens afspelen staat het logo rechtsboven en gaat
 * er anoniem een sessie-event naar de functie (start, elke 60 s kijktijd, stop).
 */
object BingrTV {
    /** Eén video uit de lijst van de functie. [cover], [video] en [videoHd] zijn ondertekende links die 6 uur geldig zijn. */
    data class Item(
        val id: String,
        val title: String,
        val description: String?,
        val cover: String?,
        /** 2:3 poster voor Series (optioneel); Live TV gebruikt altijd [cover]. */
        val poster: String?,
        val video: String,
        val videoHd: String?,
        val sort: Int,
    )

    private class Parsed(val items: List<Item>, val ttl: Int)

    /** De lijst zoals de functie hem gaf (alleen zichtbare video's, op volgorde). Leeg zolang er niets is opgehaald. */
    var items by mutableStateOf(listOf<Item>()); private set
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

    /** Moet BingrTV nu in Live TV en Series staan? */
    val visible: Boolean
        get() = Build226Logic.Gate.visible(enabledState, Store.playlists.size, kids(), items.size)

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
            items = parsed.items
            ttl = parsed.ttl
            fetchedAt = System.currentTimeMillis()
        }
        return true
    }

    private suspend fun fetch(): Parsed? {
        return try {
            val r = Http.request(Secrets.supabaseUrl + "/functions/v1/bingrtv", method = "POST",
                headers = mapOf("apikey" to Secrets.supabaseAnonKey, "Accept" to "application/json"),
                jsonBody = "{\"action\":\"list\"}")
            if (r.ok) parse(r.body) else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun parse(body: String): Parsed? {
        val root = Http.json.parseToJsonElement(body).jsonObject
        if (root["ok"]?.jsonPrimitive?.booleanOrNull != true) return null
        val arr = root["items"]?.jsonArray ?: return null
        val out = ArrayList<Item>(arr.size)
        for (el in arr) {
            val o: JsonObject = el.jsonObject
            val id = o["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue
            val video = o["video"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") } ?: continue
            out.add(Item(
                id = id,
                title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: continue,
                description = o["description"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                cover = o["cover"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") },
                poster = Build226Logic.Poster.clean(o["poster"]?.jsonPrimitive?.contentOrNull),
                video = video,
                videoHd = o["videoHd"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") },
                sort = o["sort"]?.jsonPrimitive?.intOrNull ?: 100,
            ))
        }
        return Parsed(out, Build226Logic.Refresh.ttl(root["ttl"]?.jsonPrimitive?.intOrNull))
    }

    /** Nieuwe afspeellink voor een item (id van kanaal, serie of aflevering) na een fout, bijvoorbeeld een verlopen link (403). */
    suspend fun freshURL(playableID: String): String? {
        if (!load()) return null
        val uuid = Build226Logic.Ids.uuid(playableID)
        val i = items.firstOrNull { it.id == uuid } ?: return null
        return videoOf(i)
    }

    private fun videoOf(i: Item): String = Build226Logic.Video.pick(i.video, i.videoHd, Device225.low)

    // MARK: Live TV en Series

    /** Kanalen voor de categorie "BingrTV" in Live TV (per video één, zonder gids). */
    fun channels(): List<Channel> {
        if (!visible) return emptyList()
        return items.map { i ->
            Channel(id = Build226Logic.Ids.channel(i.id), name = i.title, logo = i.cover, group = Build226Logic.TITLE, streamURL = videoOf(i))
        }
    }

    /** Series voor de rij "BingrTV": één seizoen met één aflevering (de mp4). */
    fun series(): List<Series> {
        if (!visible) return emptyList()
        return items.map { i ->
            val sid = Build226Logic.Ids.series(i.id)
            Series(
                id = sid, title = i.title, poster = Build226Logic.Poster.forSeries(i.poster, i.cover), group = Build226Logic.TITLE, plot = i.description,
                episodes = listOf(Episode(
                    id = Build226Logic.Ids.episode(i.id), seriesID = sid, season = 1, number = 1,
                    title = L("Episode %d", 1), streamURL = videoOf(i), still = i.cover, plot = i.description,
                )),
            )
        }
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

    /** BingrTV-series in Mijn lijst (alleen lokaal), laatst toegevoegd eerst. */
    fun mySeries(): List<Series> {
        val listed = BingrTVLocal.myList
        if (listed.isEmpty()) return emptyList()
        val all = series()
        return listed.mapNotNull { u -> all.firstOrNull { Build226Logic.Ids.uuid(it.id) == u } }
    }

    /** Verder kijken: een video hervatten op het bewaarde punt (kanaal of de aflevering van de serie). */
    fun resume(playableID: String) {
        val uuid = Build226Logic.Ids.uuid(playableID)
        if (Build226Logic.Ids.isChannel(playableID)) {
            val c = channels().firstOrNull { Build226Logic.Ids.uuid(it.id) == uuid } ?: return
            play(c)
            return
        }
        val s = series().firstOrNull { Build226Logic.Ids.uuid(it.id) == uuid } ?: return
        val e = s.episodes.firstOrNull() ?: return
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
 * Build 226: wat BingrTV alleen op dit apparaat bewaart: afspeelvoortgang (hervatten en Verder kijken) en Mijn lijst. Staat in
 * de lokale Prefs onder [Build226Logic.Local.PREF_KEY]: nooit via het account of de cloud, en nooit naar TMDB of Trakt.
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

    /** Mijn lijst: video-id's (zonder voorvoegsel), laatst toegevoegd eerst. */
    val myList: List<String>
        get() {
            @Suppress("UNUSED_VARIABLE") val v = version
            ensure()
            return state.myList
        }

    fun inMyList(playableID: String): Boolean = Build226Logic.Ids.uuid(playableID) in myList

    fun setMyList(playableID: String, on: Boolean) {
        ensure()
        change(state.copy(myList = Build226Logic.Local.setListed(state.myList, Build226Logic.Ids.uuid(playableID), on)))
    }

    /** Fractie (0...1) om mee te hervatten voor dit afspeel-id (kanaal of aflevering); 0 = van het begin. */
    fun resume(playableID: String): Double {
        ensure()
        return Build226Logic.Local.resumeFraction(state.progress.firstOrNull { it.id == playableID })
    }

    /** Voortgang bewaren (de speler doet dit elke 10 s en bij stoppen); vanaf 95% telt het als gezien. */
    fun save(playableID: String, title: String, artwork: String?, fraction: Double, seconds: Double) {
        ensure()
        val e = Build226Logic.Local.Entry(playableID, fraction, seconds, System.currentTimeMillis(), title, artwork)
        val next = Build226Logic.Local.record(state.progress, e)
        if (next !== state.progress) change(state.copy(progress = next))
    }

    fun clear(playableID: String) {
        ensure()
        change(state.copy(progress = Build226Logic.Local.remove(state.progress, playableID)))
    }

    /** Tegels voor Verder kijken: alleen als BingrTV zichtbaar is (aan, server, geen kinderprofiel); [filter] zoals bij de andere tegels. */
    fun continueItems(filter: Filter): List<ContinueItem> {
        if (!BingrTV.visible) return emptyList()
        @Suppress("UNUSED_VARIABLE") val v = version
        ensure()
        val known = BingrTV.items.mapTo(HashSet()) { it.id }
        val out = ArrayList<ContinueItem>()
        for (e in Build226Logic.Local.continueList(state.progress, known)) {
            val isMovie = Build226Logic.Ids.isChannel(e.id)
            if (filter == Filter.MOVIES && !isMovie) continue
            if (filter == Filter.SERIES && isMovie) continue
            val left = if (e.fraction > 0.0) maxOf(0.0, e.position / e.fraction - e.position) else 0.0
            // series: de 2:3 poster (anders de cover) uit de huidige lijst; kanaal: de cover; het bewaarde beeld als terugval
            val item = BingrTV.items.firstOrNull { it.id == Build226Logic.Ids.uuid(e.id) }
            val art = if (isMovie) item?.cover ?: e.artwork else Build226Logic.Poster.forSeries(item?.poster, item?.cover) ?: e.artwork
            out.add(ContinueItem(e.id, e.title.ifBlank { Build226Logic.TITLE }, L("%d min left", (left / 60).toInt()), art,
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
