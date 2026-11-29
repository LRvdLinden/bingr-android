package nl.lrvdlinden.bingr

import androidx.compose.runtime.mutableStateMapOf
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Build 198: afbeelding bij het programma dat nu loopt in de Live TV-gids als de XMLTV-gids geen `<icon>` meegeeft:
 * de titel zoeken bij TMDB en de backdrop tonen. Regels en begrenzing: zie [Build198Logic.ProgramArt] (gelijk aan Apple).
 * Alleen wat in beeld is vraagt erom (de gids vraagt vanuit LazyColumn/LazyRow-items); zonder TMDB-sleutel gebeurt er niets.
 * Het resultaat staat in een Compose-state, zodat de tegel vanzelf de afbeelding krijgt zodra hij binnen is.
 */
object ProgramArt198 {
    private val A = Build198Logic.ProgramArt

    /** Gevonden afbeeldingen per sleutel (alleen treffers; Compose leest dit per sleutel). */
    private val urls = mutableStateMapOf<String, String>()
    private val entries = ConcurrentHashMap<String, Build198Logic.ProgramArt.Entry>()
    private val retryAt = ConcurrentHashMap<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var queue: List<String> = emptyList()
    private val queued = HashMap<String, Build198Logic.ProgramArt.Query>()
    private var running = false
    private var lastAt = 0L
    private var doneThisSession = 0
    @Volatile private var loaded = false
    @Volatile private var savedAt = 0L

    /** Cachesleutel van deze programmatitel; null = geen afbeelding te zoeken (nieuws, weer, sport, lege of te korte titel). */
    fun keyFor(title: String?): String? = A.key(title)

    /** De gevonden afbeelding (https-adres), of null. */
    fun url(key: String?): String? = key?.let { urls[it] }

    private fun file(): File = File(AppState.appContext.cacheDir, "guideart198.json")

    private fun load() {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val now = System.currentTimeMillis()
            runCatching {
                val f = file()
                if (f.exists()) {
                    val o = Http.json.parseToJsonElement(f.readText()) as? JsonObject
                    for ((k, v) in o ?: JsonObject(emptyMap())) {
                        val a = v as? JsonArray ?: continue
                        val u = (a.getOrNull(0) as? JsonPrimitive)?.content?.takeIf { it.startsWith("https://image.tmdb.org/") }
                        val at = (a.getOrNull(1) as? JsonPrimitive)?.content?.toLongOrNull() ?: continue
                        val e = Build198Logic.ProgramArt.Entry(u, at)
                        if (!A.fresh(e, now)) continue
                        entries[k] = e
                        if (u != null) urls[k] = u
                    }
                }
            }
            loaded = true
        }
    }

    private fun save() {
        val now = System.currentTimeMillis()
        if (now - savedAt < 5_000L) return
        savedAt = now
        runCatching {
            val o = JsonObject(entries.toMap().mapValues { (_, e) -> JsonArray(listOf(JsonPrimitive(e.url ?: ""), JsonPrimitive(e.at.toString()))) })
            file().writeText(o.toString())
        }
    }

    /**
     * Zet de afbeelding bij deze programmatitel in de wachtrij (op de achtergrond); doet niets als er een verse regel is,
     * als er net een fout was (60 s), als de titel al wacht of als de sessie vol is. De gids roept dit elke minuut opnieuw
     * aan voor wat in beeld is, dus een gemiste of mislukte poging komt vanzelf terug.
     */
    fun request(title: String?) {
        val q = A.query(title) ?: return
        val key = A.key(title) ?: return
        if (!Secrets.isSet(Secrets.tmdbAPIKey)) return
        load()
        val now = System.currentTimeMillis()
        val have = entries[key]
        if (A.fresh(have, now)) { have?.url?.let { u -> if (urls[key] == null) urls[key] = u }; return }
        if ((retryAt[key] ?: 0L) > now) return
        synchronized(lock) {
            if (doneThisSession >= A.MAX_PER_SESSION || key in queued) return
            val next = A.enqueue(queue, key)
            for (dropped in queue.filter { it !in next }) queued.remove(dropped)
            queue = next
            queued[key] = q
            if (!running) { running = true; scope.launch { work() } }
        }
    }

    /** Eén zoekopdracht per 1,5 seconde, de nieuwste (zichtbare) eerst, tot de wachtrij leeg is (of de sessie vol). */
    private suspend fun work() {
        try {
            while (true) {
                val wait = synchronized(lock) {
                    if (doneThisSession >= A.MAX_PER_SESSION) { queue = emptyList(); queued.clear() }
                    if (queue.isEmpty()) { running = false; -1L }
                    else maxOf(0L, A.SPACING_MS - (System.currentTimeMillis() - lastAt))
                }
                if (wait < 0) return
                if (wait > 0) delay(wait)
                val job = synchronized(lock) {
                    val key = queue.lastOrNull()
                    if (key == null) null else {
                        queue = queue.dropLast(1)
                        val q = queued.remove(key)
                        if (q == null) null else { lastAt = System.currentTimeMillis(); doneThisSession++; key to q }
                    }
                } ?: continue
                resolve(job.first, job.second)
            }
        } catch (e: Throwable) {
            synchronized(lock) { running = false }
            throw e
        }
    }

    private suspend fun resolve(key: String, q: Build198Logic.ProgramArt.Query) {
        var found: String? = null
        for (term in A.searches(q)) {
            val r = TMDB.request("/search/multi", listOf(
                "query" to term, "language" to TMDB.appLanguage, "include_adult" to "false", "page" to "1"))
            if (r == null) { retryAt[key] = System.currentTimeMillis() + A.RETRY_SECONDS * 1000L; return }   // netwerkfout: niets bewaren
            val hits = r.jList("results").map { i ->
                Build198Logic.ProgramArt.Hit(
                    mediaType = i.jS("media_type") ?: "",
                    names = listOfNotNull(i.jS("title"), i.jS("name"), i.jS("original_title"), i.jS("original_name")),
                    year = (i.jS("release_date") ?: i.jS("first_air_date"))?.take(4)?.toIntOrNull(),
                    backdrop = A.imageURL(i.jS("backdrop_path")),
                    genres = i.jList("genre_ids").mapNotNull { (it as? JsonPrimitive)?.content?.toIntOrNull() },
                    popularity = i.jD("popularity") ?: 0.0,
                )
            }
            found = A.pick(q, term, hits)
            if (found != null) break
        }
        val now = System.currentTimeMillis()
        entries[key] = Build198Logic.ProgramArt.Entry(found, now)
        if (found != null) urls[key] = found
        // begrensd: hooguit 400 titels, verlopen en oudste eerst weg
        for (k in A.trim(entries.toMap(), now)) { entries.remove(k); urls.remove(k) }
        save()
    }
}
