package nl.lrvdlinden.bingr

import java.util.Locale

/**
 * Build 217 (versie 1.1.6): genrefilter in categorie- en serverlijsten (films en series), naast "Sorteren".
 * Meerdere genres tegelijk (een titel moet ze ALLEMAAL hebben), alleen genres die in de lijst voorkomen, met aantallen.
 * Pure logica zonder Android, met unittests (tools/test/Build217LogicTest.kt). Dezelfde regels gelden op Apple en op het web.
 *
 * Genres van een titel komen uit de metadata van de provider (tekst als "Action, Sci-Fi" of "Komedie/Actie"; splitsen op
 * , / ; | &) en uit TMDB (dat de app op de achtergrond aanvult en cachet); de namen worden genormaliseerd naar vaste
 * slugs (NL en EN), zodat "Comedy" en "Komedie" één genre zijn.
 */
object Build217Logic {
    /** Vaste slugs in de volgorde van het menu (gelijk aan `Genres.all` in Categories.kt). */
    val SLUGS = listOf(
        "action", "adventure", "comedy", "drama", "thriller", "crime", "scifi", "fantasy", "horror", "mystery", "romance",
        "animation", "family", "kids", "documentary", "history", "war", "western", "music", "reality", "soap",
    )

    private val NAMES: Map<String, String> = buildMap {
        fun add(slug: String, vararg names: String) { for (n in names) put(n, slug) }
        add("action", "action", "actie", "action & adventure", "actie & avontuur")
        add("adventure", "adventure", "avontuur", "avonturen")
        add("comedy", "comedy", "komedie", "komisch", "humor")
        add("drama", "drama")
        add("thriller", "thriller", "spanning")
        add("crime", "crime", "misdaad", "film-noir", "film noir", "krimi")
        add("scifi", "sci-fi", "scifi", "science fiction", "science-fiction", "sf", "sci-fi & fantasy")
        add("fantasy", "fantasy", "fantastisch")
        add("horror", "horror")
        add("mystery", "mystery", "mysterie", "mysterieus")
        add("romance", "romance", "romantiek", "romantisch", "liefde")
        add("animation", "animation", "animatie", "animated", "anime", "tekenfilm")
        add("family", "family", "familie", "gezin")
        add("kids", "kids", "kinderen", "kinder", "children", "jeugd")
        add("documentary", "documentary", "documentaire", "docu")
        add("history", "history", "geschiedenis", "historisch", "biography", "biografie", "historical")
        add("war", "war", "oorlog", "war & politics")
        add("western", "western")
        add("music", "music", "muziek", "musical")
        add("reality", "reality", "reality-tv", "reality tv", "realityshow")
        add("soap", "soap", "soapserie")
    }

    /** Alleen "Sci-Fi & Fantasy" en "Action & Adventure" (TMDB-serie-genres) zijn twee genres in één naam. */
    private val COMBINED = mapOf(
        "sci-fi & fantasy" to listOf("scifi", "fantasy"),
        "action & adventure" to listOf("action", "adventure"),
        "actie & avontuur" to listOf("action", "adventure"),
    )

    /** Splitst een genretekst van de provider op `,` `/` `;` `|` (en "&" tussen losse woorden), zonder lege stukken. */
    fun split(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val low = raw.lowercase(Locale.ROOT)
        val out = ArrayList<String>()
        // samengestelde TMDB-namen eerst heel laten
        var rest = low
        for (c in COMBINED.keys) if (rest.contains(c)) { out.add(c); rest = rest.replace(c, ",") }
        for (p in rest.split(',', '/', ';', '|')) {
            val t = p.trim()
            if (t.isNotEmpty()) out.add(t)
        }
        return out
    }

    /** Eén genrenaam → slug (NL of EN), of null als het genre niet bekend is. */
    fun slugOf(name: String): String? = NAMES[name.trim().lowercase(Locale.ROOT)]

    /** Alle bekende genres in een genretekst als slugs. */
    fun fromNames(raw: String?): Set<String> {
        val out = LinkedHashSet<String>()
        for (p in split(raw)) {
            val combo = COMBINED[p]
            if (combo != null) out.addAll(combo) else slugOf(p)?.let { out.add(it) }
        }
        return out
    }

    /** AND: de titel heeft alle gekozen genres; zonder keuze geldt iedere titel. */
    fun matches(titleGenres: Set<String>, selected: Set<String>): Boolean = selected.all { it in titleGenres }

    /** Indexen van de titels die door het filter komen (volgorde blijft). */
    fun filter(perTitle: List<Set<String>>, selected: Set<String>): List<Int> =
        if (selected.isEmpty()) perTitle.indices.toList() else perTitle.indices.filter { matches(perTitle[it], selected) }

    /** Aantal titels per genre in de lijst (alleen genres die voorkomen). */
    fun counts(perTitle: List<Set<String>>): Map<String, Int> {
        val m = HashMap<String, Int>()
        for (g in perTitle) for (s in g) m[s] = (m[s] ?: 0) + 1
        return m
    }

    /** Menu-opties: de genres die in de lijst voorkomen, in menuvolgorde; gekozen genres blijven staan ook bij 0 titels. */
    fun options(counts: Map<String, Int>, selected: Set<String>): List<Pair<String, Int>> =
        SLUGS.filter { (counts[it] ?: 0) > 0 || it in selected }.map { it to (counts[it] ?: 0) }

    /**
     * Aantal titels dat een genre er nog bij heeft als het wordt aangezet naast de al gekozen genres (AND): zo laat het
     * menu zien hoeveel er overblijven. Zonder keuze gelijk aan [counts].
     */
    fun countsWith(perTitle: List<Set<String>>, selected: Set<String>): Map<String, Int> =
        counts(perTitle.filter { matches(it, selected) })

    /** Gekozen genres die niet meer in de lijst voorkomen (andere soort of nieuwe lijst) vallen weg. */
    fun prune(selected: Set<String>, counts: Map<String, Int>, complete: Boolean): Set<String> =
        if (complete) selected.filter { (counts[it] ?: 0) > 0 }.toSet() else selected

    /** Tekst op de knop: "Genre" of "Genre · 2". */
    fun badge(selected: Set<String>): Int = selected.size

    /** Build 218: wat het genre-menu laat zien terwijl TMDB nog aanvult. */
    enum class Note { NONE, SMALL, ONLY }

    /** De knop "Genre" staat er zodra er genres bekend zijn, of (zonder genres) zolang er wordt aangevuld. */
    fun showButton(hasOptions: Boolean, filling: Boolean): Boolean = hasOptions || filling

    /**
     * Regel "Bezig met aanvullen…" in het menu: niets als het aanvullen klaar is, een kleine regel onderaan onder de
     * genres die er al zijn, en alleen die regel als er nog geen enkel genre bekend is.
     */
    fun note(hasOptions: Boolean, filling: Boolean): Note =
        if (!filling) Note.NONE else if (hasOptions) Note.SMALL else Note.ONLY
}
