package nl.lrvdlinden.bingr

import java.util.Locale

/**
 * Build 206: beoordelingen zoals Trakt ze toont (GET /movies|shows/{id}/ratings?extended=all, ook per seizoen en
 * aflevering). Pure logica zonder Android, getest in tools/test/TraktRatingsLogicTest.kt.
 *
 * - Publiek endpoint: alleen `trakt-api-key`, geen token (dus ook zonder Trakt-account). Raakt de lokale kijkstatus niet.
 * - [parse] leest Trakt-score (0-10), aantal stemmen, verdeling (1-10) en de externe waarden TMDB, IMDb, Metascore, Rotten
 *   Tomatoes en MyAnimeList; null/0/ongeldig = weglaten. Tolerant voor de vorm van `extended=all` (waarden op het hoogste
 *   niveau of onder `ratings`, getal of object met rating/votes/distribution).
 * - Cache 12 uur ([fresh]); bij 429 wachten tot `Retry-After` ([retryWaitMs]).
 */
object TraktRatingsLogic {
    const val TTL_MS = 12L * 3_600_000L
    const val MAX_CACHE = 60
    /** Niets gevonden (404, nog geen stemmen): korter bewaren, zodat het niet bij elk openen opnieuw gevraagd wordt. */
    const val MISS_TTL_MS = 3_600_000L
    /** Trakt: 1000 GET per 5 minuten per client-id en IP; Bingr blijft ruim eronder. */
    const val WINDOW_MS = 300_000L
    const val MAX_PER_WINDOW = 450
    const val DEFAULT_WAIT_MS = 60_000L
    const val MAX_WAIT_MS = 3_600_000L

    data class Entry(val source: String, val text: String, val score: Double, val votes: Int?, val distribution: List<Int>?,
                     /** Rotten Tomatoes: publiek-% (user_rating), naast het criticus-% in [text]; anders null */ val audience: String? = null)
    data class Result(val trakt: Entry?, val others: List<Entry>) {
        val isEmpty: Boolean get() = trakt == null && others.isEmpty()
    }

    /** Pad voor Trakt (zonder query); [id] = IMDb-id of slug. kind = "movie" of "show"; null bij een leeg id. */
    fun path(kind: String, id: String?, season: Int? = null, episode: Int? = null): String? {
        val i = id?.trim().orEmpty()
        if (i.isEmpty() || i.contains('/') || i.contains('?')) return null
        if (kind == "movie") return "/movies/$i/ratings"
        if (season == null) return "/shows/$i/ratings"
        if (episode == null) return "/shows/$i/seasons/$season/ratings"
        return "/shows/$i/seasons/$season/episodes/$episode/ratings"
    }

    fun fresh(fetchedAt: Long, now: Long, ttl: Long = TTL_MS): Boolean = now - fetchedAt in 0 until ttl

    /** Cache geldig: 12 uur als er gegevens waren, 1 uur als er niets was. */
    fun cacheValid(fetchedAt: Long, found: Boolean, now: Long): Boolean = fresh(fetchedAt, now, if (found) TTL_MS else MISS_TTL_MS)

    /** Mag er nog een aanvraag naar Trakt? (history = tijdstippen van eerdere aanvragen, ms) */
    fun allowRequest(history: List<Long>, now: Long): Boolean = history.count { now - it in 0 until WINDOW_MS } < MAX_PER_WINDOW
    fun prune(history: List<Long>, now: Long): List<Long> = history.filter { now - it in 0 until WINDOW_MS }

    private val SHOWN = mapOf(
        "IMDb" to setOf("imdb"), "TMDB" to setOf("tmdb"), "Metascore" to setOf("metacritic", "metascore"),
        "Rotten Tomatoes" to setOf("tomatoes", "rottentomatoes", "rotten_tomatoes"), "MyAnimeList" to setOf("myanimelist", "mal"))

    /** Waarden die al in de bestaande Beoordelingen-rij (MDBList) staan niet dubbel tonen. [shown] = bronsleutels van die rij. */
    fun dropShown(others: List<Entry>, shown: Collection<String>): List<Entry> {
        val s = shown.map { it.lowercase(Locale.ROOT) }.toSet()
        return others.filter { e -> SHOWN[e.source]?.none { it in s } ?: true }
    }

    /** Wachttijd na een 429: `Retry-After` in seconden (max. een uur), anders een minuut. */
    fun retryWaitMs(retryAfterSec: Long?): Long =
        if (retryAfterSec != null && retryAfterSec > 0) minOf(retryAfterSec * 1000, MAX_WAIT_MS) else DEFAULT_WAIT_MS

    private fun num(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }?.takeIf { !it.isNaN() && !it.isInfinite() }

    private val TENS = setOf("trakt", "tmdb", "imdb", "myanimelist")
    private val ORDER = listOf("tmdb", "imdb", "metascore", "rotten_tomatoes", "myanimelist")
    private val ALIASES = mapOf(
        "trakt" to listOf("trakt"),
        "tmdb" to listOf("tmdb", "themoviedb"),
        "imdb" to listOf("imdb"),
        "metascore" to listOf("metascore", "metacritic", "metacritic_score"),
        "rotten_tomatoes" to listOf("rotten_tomatoes", "rottentomatoes", "tomatometer", "rotten"),
        "myanimelist" to listOf("myanimelist", "mal"),
    )
    val NAMES = mapOf("trakt" to "Trakt", "tmdb" to "TMDB", "imdb" to "IMDb", "metascore" to "Metascore",
        "rotten_tomatoes" to "Rotten Tomatoes", "myanimelist" to "MyAnimeList")

    private fun distribution(v: Any?): List<Int>? {
        val out = IntArray(10)
        when (v) {
            is Map<*, *> -> for (i in 1..10) out[i - 1] = (num(v[i.toString()]) ?: 0.0).toInt().coerceAtLeast(0)
            is List<*> -> if (v.size == 10) for (i in 0 until 10) out[i] = (num(v[i]) ?: 0.0).toInt().coerceAtLeast(0) else return null
            else -> return null
        }
        return if (out.sum() > 0) out.toList() else null
    }

    private fun entry(key: String, v: Any?): Entry? {
        val raw: Double?; var votes: Int? = null; var dist: List<Int>? = null; var audience: String? = null
        if (v is Map<*, *>) {
            // echte vorm: rotten_tomatoes {rating = criticus-%, state, user_rating = publiek-%, user_state, link}
            if (key == "rotten_tomatoes") num(v["user_rating"])?.takeIf { it > 0.0 && it <= 100.0 }?.let { audience = Math.round(it).toString() + "%" }
            raw = num(v["rating"] ?: v["score"] ?: v["value"])
            votes = num(v["votes"])?.toInt()?.takeIf { it > 0 }
            dist = distribution(v["distribution"])
        } else raw = num(v)
        if (raw == null || raw <= 0.0) {
            // alleen publiek-% bekend (geen criticus-%): toch tonen
            return if (audience != null) Entry(NAMES.getValue(key), "-", 0.0, null, null, audience) else null
        }
        val tens = key in TENS
        // zoals Apple: Trakt, TMDB, IMDb en MyAnimeList 0-10; Metascore en Rotten Tomatoes 0-100 (niet herschaald)
        val score = raw
        if (score > 100.0 || (tens && score > 10.0)) return null
        val text = when {
            tens -> String.format(Locale.ROOT, "%.1f", score)
            key == "rotten_tomatoes" -> Math.round(score).toString() + "%"
            else -> Math.round(score).toString()
        }
        return Entry(NAMES.getValue(key), text, score, votes, dist, audience)
    }

    /** [root] = antwoord als Map/List/getal/tekst/null (zie Trakt.plain). */
    fun parse(root: Any?): Result {
        val m = root as? Map<*, *> ?: return Result(null, emptyList())
        val layers = listOfNotNull(m, m["ratings"] as? Map<*, *>, m["external"] as? Map<*, *>, m["external_ratings"] as? Map<*, *>)
        fun find(key: String): Any? {
            for (l in layers) for (a in ALIASES.getValue(key)) if (l[a] != null) return l[a]
            return null
        }
        // klassiek: {rating, votes, distribution} op het hoogste niveau
        val trakt = entry("trakt", find("trakt")) ?: if (m["rating"] != null) entry("trakt", m) else null
        val others = ORDER.mapNotNull { entry(it, find(it)) }
        return Result(trakt, others)
    }

    /** Staafhoogtes 0..1 (grootste staaf = 1) voor het kleine staafdiagram. */
    fun bars(dist: List<Int>?): List<Float> {
        if (dist == null || dist.size != 10) return emptyList()
        val mx = dist.max()
        return if (mx <= 0) emptyList() else dist.map { it.toFloat() / mx }
    }

    /** Stemmen kort: 1234 -> "1.2K", 1_500_000 -> "1.5M". */
    fun votesText(v: Int): String = when {
        v >= 1_000_000 -> String.format(Locale.ROOT, "%.1fM", v / 1_000_000.0)
        v >= 10_000 -> (v / 1000).toString() + "K"
        v >= 1000 -> String.format(Locale.ROOT, "%.1fK", v / 1000.0)
        else -> v.toString()
    }
}
