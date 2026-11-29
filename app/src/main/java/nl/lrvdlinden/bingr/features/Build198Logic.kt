package nl.lrvdlinden.bingr

/**
 * Build 198 (versie 1.1.3): afbeelding bij het programma dat nu loopt in de Live TV-gids, ook als de XMLTV-gids geen
 * `<icon>` meegeeft. Terugval: de titel zoeken bij TMDB (search/multi) en de achtergrond (backdrop, w780) van de treffer
 * tonen. Pure logica zonder Android, met unittests (tools/test/Build198LogicTest.kt). Dezelfde regels gelden in de
 * Apple-apps (Shared/Account/Build198.swift, docs/ACCOUNT.md "Build 198") en op het web (web/js/build198.js).
 *
 * Regels:
 *  - Alleen voor het programma dat nu loopt, en alleen als het in beeld is (lazy lijst/kolom).
 *  - Titel opgeschoond (jaartal als hint, aflevering-, seizoen- en haakjesaanduidingen weg); nooit voor nieuws, weer, sport,
 *    reclame en lege, te korte of te lange titels.
 *  - Alleen een film of serie met precies dezelfde titel (genormaliseerd, titel of originele titel), met een backdrop,
 *    nooit het genre Nieuws, bij een bekend jaar hooguit 1 jaar ernaast; bij meer treffers de populairste. Liever geen
 *    plaatje dan een verkeerd plaatje.
 *  - Bewaard per genormaliseerde titel: gevonden 30 dagen, niet gevonden 3 dagen, hooguit 400 titels. Een netwerkfout
 *    wordt niet bewaard (60 s later weer proberen; de gids ververst het Nu-programma elke minuut).
 *  - Begrensd en traag: hooguit 12 titels in de wachtrij (de nieuwste, dus zichtbare, eerst), een zoekopdracht per
 *    1,5 seconde, hooguit 250 per sessie. Alleen de programmatitel gaat naar TMDB.
 */
object Build198Logic {
    object ProgramArt {
        const val MAX_ENTRIES = 400
        const val HIT_DAYS = 30
        const val MISS_DAYS = 3
        const val RETRY_SECONDS = 60
        const val MAX_QUEUE = 12
        const val MAX_PER_SESSION = 250
        const val SPACING_MS = 1500L
        const val IMAGE_SIZE = "w780"
        /** TMDB-genre "News" (tv): programma's in dit genre krijgen nooit een afbeelding. */
        const val NEWS_GENRE = 10763

        /** Woorden waarbij nooit een afbeelding gezocht wordt: nieuws, weer, sport, reclame en lege titels (gelijk aan Apple). */
        private val skipWords = listOf(
            "nieuws", "journaal", "news", "weer", "weerbericht", "weather", "actualiteiten", "nos", "sport", "sportnieuws",
            "voetbal", "football", "soccer", "eredivisie", "keuken kampioen divisie", "champions league", "europa league",
            "conference league", "formule 1", "formula 1", "f1", "grand prix", "motogp", "motorsport", "tennis", "wielrennen",
            "tour de france", "schaatsen", "darts", "golf", "basketbal", "basketball", "nba", "nfl", "nhl", "handbal", "volleybal",
            "hockey", "rugby", "cricket", "boksen", "mma", "ufc", "wedstrijd", "match", "live", "studio", "olympische spelen",
            "marathon", "reclame", "teleshopping", "teletekst", "tekst tv", "gesloten", "geen informatie", "no information",
            "programma", "uitzending", "to be announced", "nader te bepalen", "tba", "tbc", "close", "off air", "zendpauze",
        )
        private val skipRegex = Regex(
            "(?<![\\p{L}\\p{N}])(?:" + skipWords.joinToString("|") { Regex.escape(it) } + ")(?![\\p{L}\\p{N}])",
            RegexOption.IGNORE_CASE)

        private val articles = setOf("the", "de", "het", "een", "a", "an", "la", "le", "les", "el", "der", "die", "das")
        private val diacritics = Regex("\\p{Mn}+")

        /** Vergelijkbare vorm: kleine letters, zonder accenten en leestekens, enkele spaties, zonder lidwoord vooraan. */
        fun normalize(s: String): String {
            val t = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKD).replace(diacritics, "").lowercase()
                .replace(Regex("[^\\p{L}\\p{Nd}]+"), " ").trim()
            val words = t.split(' ').filter { it.isNotEmpty() }
            return (if (words.size > 1 && words[0] in articles) words.drop(1) else words).joinToString(" ")
        }

        data class Query(val title: String, val year: Int?)

        private val yearParen = Regex("\\(((?:18|19|20)\\d{2})\\)")
        private val prefix = Regex("^(?:film|serie|docu|documentaire|speelfilm|kinderfilm|tv-film)\\s*:\\s*", RegexOption.IGNORE_CASE)
        private val episode = Regex(
            "\\s*[-:|]?\\s*\\b(?:s\\d{1,2}\\s*[ea]\\d{1,3}|afl(?:evering)?\\.?\\s*\\d+|ep(?:isode)?\\.?\\s*\\d+|seizoen\\s*\\d+|season\\s*\\d+|\\d{1,2}x\\d{1,3})\\b.*$",
            RegexOption.IGNORE_CASE)

        /** Programmatitel uit de gids -> zoekopdracht, of null als er geen afbeelding bij hoort of te zoeken valt. */
        fun query(raw: String?): Query? {
            if (raw == null) return null
            var s = raw.replace('\u00A0', ' ').replace(Regex("[\\u0000-\\u001f\\u007f]"), " ").trim()
            if (s.isEmpty() || s.length > 120) return null
            val year = yearParen.find(s)?.groupValues?.get(1)?.toIntOrNull()
            s = s.replace(yearParen, " ").replace(Regex("\\([^)]*\\)|\\[[^\\]]*\\]"), " ")
            s = s.replace(prefix, "").replace(episode, "")
            s = s.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").trim(' ', '-', ':', '|', '.', ',')
            if (s.length < 3 || s.length > 60 || s.none { it.isLetter() }) return null
            if (skipRegex.containsMatchIn(s)) return null
            if (normalize(s).length < 3) return null
            return Query(s, year)
        }

        /** Cachesleutel (genormaliseerde titel, met jaartal als dat is opgegeven); null = geen afbeelding te zoeken. */
        fun key(raw: String?): String? = query(raw)?.let { normalize(it.title) + "|" + (it.year ?: 0) }

        /** Zoektermen in volgorde: de hele titel, en bij "Naam: ondertitel" ook alleen de naam (minstens 4 tekens). */
        fun searches(q: Query): List<String> {
            val out = arrayListOf(q.title)
            val head = q.title.substringBefore(':', "").trim()
            if (head.length >= 4 && head != q.title) out += head
            return out
        }

        /** Een zoekresultaat van TMDB (search/multi), al platgeslagen. */
        data class Hit(
            val mediaType: String, val names: List<String>, val year: Int?, val backdrop: String?,
            val genres: List<Int> = emptyList(), val popularity: Double = 0.0,
        )

        /** Streng: dezelfde titel (zoekterm of de hele titel), film of serie met backdrop, niet Nieuws, jaar hooguit 1 ernaast; populairste wint. */
        fun pick(q: Query, term: String, hits: List<Hit>): String? {
            val wanted = setOf(normalize(term), normalize(q.title)).filter { it.length >= 3 }
            val ok = hits.filter { h ->
                (h.mediaType == "movie" || h.mediaType == "tv") && !h.backdrop.isNullOrEmpty() && NEWS_GENRE !in h.genres &&
                    h.names.any { normalize(it) in wanted } &&
                    (q.year == null || h.year == null || kotlin.math.abs(h.year - q.year) <= 1)
            }
            return ok.maxByOrNull { it.popularity }?.backdrop
        }

        /** TMDB-pad (/abc.jpg) -> adres; null bij een ongeldig pad. */
        fun imageURL(path: String?): String? {
            val p = path?.trim() ?: return null
            if (!Regex("^/[A-Za-z0-9_\\-]{3,80}\\.(?:jpg|jpeg|png|webp)$").matches(p)) return null
            return "https://image.tmdb.org/t/p/$IMAGE_SIZE$p"
        }

        /** Bewaarde regel: url = null betekent "niet gevonden". */
        data class Entry(val url: String?, val at: Long)

        fun fresh(e: Entry?, now: Long): Boolean {
            if (e == null || now < e.at - 3_600_000L) return false
            val ttl = (if (e.url != null) HIT_DAYS else MISS_DAYS) * 86_400_000L
            return now - e.at < ttl
        }

        /** Sleutels die weg moeten om hooguit [max] te houden (verlopen eerst, dan de oudste). */
        fun trim(entries: Map<String, Entry>, now: Long, max: Int = MAX_ENTRIES): List<String> {
            val drop = entries.filter { !fresh(it.value, now) }.keys.toMutableList()
            val rest = entries.filterKeys { it !in drop }
            if (rest.size > max) drop += rest.entries.sortedBy { it.value.at }.take(rest.size - max).map { it.key }
            return drop
        }

        /** Wachtrij: een nieuwe sleutel komt achteraan (de nieuwste is eerst aan de beurt); boven [max] valt de oudste af. Wie al wacht, blijft staan. */
        fun enqueue(queue: List<String>, key: String, max: Int = MAX_QUEUE): List<String> {
            if (key in queue) return queue
            val q = queue + key
            return if (q.size > max) q.drop(q.size - max) else q
        }

        /** Mag er nu een zoekopdracht? Minstens [SPACING_MS] sinds de vorige en hooguit [MAX_PER_SESSION] in deze sessie. */
        fun mayLookup(sinceLastMs: Long, doneThisSession: Int): Boolean = doneThisSession < MAX_PER_SESSION && sinceLastMs >= SPACING_MS
    }
}
