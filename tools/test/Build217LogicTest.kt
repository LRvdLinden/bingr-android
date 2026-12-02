package nl.lrvdlinden.bingr

// Build 217: genrefilter (meerdere genres, AND, aantallen, NL/EN-namen). Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build217Logic.kt tools/test/Build217LogicTest.kt -include-runtime -d /tmp/b217.jar
//   java -jar /tmp/b217.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build217LogicTest::$name") }
}

fun main() {
    val B = Build217Logic
    // splitsen
    eq("komma", B.split("Action, Sci-Fi"), listOf("action", "sci-fi"))
    eq("schuine streep", B.split("Komedie/Actie"), listOf("komedie", "actie"))
    eq("puntkomma en streep", B.split("Drama; Thriller | Crime"), listOf("drama", "thriller", "crime"))
    eq("leeg", B.split("  "), emptyList<String>())
    eq("null", B.split(null), emptyList<String>())
    // namen -> slugs, NL en EN één genre
    eq("Comedy en Komedie", B.slugOf("Comedy") == B.slugOf("Komedie") && B.slugOf("Comedy") == "comedy", true)
    eq("Actie", B.slugOf(" Actie "), "action")
    eq("Misdaad", B.slugOf("misdaad"), "crime")
    eq("Sci-Fi", B.slugOf("Sci-Fi"), "scifi")
    eq("onbekend", B.slugOf("Telenovela-special"), null)
    eq("fromNames mix", B.fromNames("Comedy, Actie, Onzin"), setOf("comedy", "action"))
    eq("Sci-Fi & Fantasy = twee genres", B.fromNames("Sci-Fi & Fantasy, Drama"), setOf("scifi", "fantasy", "drama"))
    eq("Action & Adventure = twee genres", B.fromNames("Action & Adventure"), setOf("action", "adventure"))
    eq("fromNames leeg", B.fromNames(null), emptySet<String>())
    // AND-filter
    val titles = listOf(setOf("comedy", "action"), setOf("comedy"), setOf("action", "drama"), emptySet(), setOf("comedy", "action", "drama"))
    eq("geen keuze = alles", B.filter(titles, emptySet()), listOf(0, 1, 2, 3, 4))
    eq("één genre", B.filter(titles, setOf("comedy")), listOf(0, 1, 4))
    eq("twee genres = AND", B.filter(titles, setOf("comedy", "action")), listOf(0, 4))
    eq("drie genres", B.filter(titles, setOf("comedy", "action", "drama")), listOf(4))
    eq("geen treffer", B.filter(titles, setOf("horror")), emptyList<Int>())
    // aantallen en opties
    val c = B.counts(titles)
    eq("aantal comedy", c["comedy"], 3)
    eq("aantal action", c["action"], 3)
    eq("aantal drama", c["drama"], 2)
    eq("horror komt niet voor", c["horror"], null)
    eq("opties in menuvolgorde", B.options(c, emptySet()), listOf("action" to 3, "comedy" to 3, "drama" to 2))
    eq("gekozen genre zonder titels blijft in het menu", B.options(c, setOf("horror")).map { it.first }, listOf("action", "comedy", "drama", "horror"))
    eq("aantallen binnen de keuze", B.countsWith(titles, setOf("comedy")), mapOf("comedy" to 3, "action" to 2, "drama" to 1))
    eq("countsWith zonder keuze = counts", B.countsWith(titles, emptySet()), c)
    // opschonen van de keuze
    eq("prune onvolledig laat staan", B.prune(setOf("horror"), c, false), setOf("horror"))
    eq("prune volledig haalt weg", B.prune(setOf("horror", "comedy"), c, true), setOf("comedy"))
    eq("badge", B.badge(setOf("a", "b")), 2)

    // build 218: de genres die er al zijn staan meteen in het menu; "Bezig met aanvullen…" is alleen een regel erbij
    eq("knop: genres bekend, niet aan het aanvullen", B.showButton(true, false), true)
    eq("knop: genres bekend, aanvulling bezig", B.showButton(true, true), true)
    eq("knop: nog geen genres maar aanvulling bezig", B.showButton(false, true), true)
    eq("knop: geen genres en niets te doen", B.showButton(false, false), false)
    eq("regel: klaar = geen regel", B.note(true, false), Build217Logic.Note.NONE)
    eq("regel: klaar zonder genres = geen regel", B.note(false, false), Build217Logic.Note.NONE)
    eq("regel: genres bekend en bezig = kleine regel onderaan", B.note(true, true), Build217Logic.Note.SMALL)
    eq("regel: nog geen genre bekend en bezig = alleen de regel", B.note(false, true), Build217Logic.Note.ONLY)
    // halverwege het aanvullen: alleen een deel van de titels heeft genres; die staan er al in en de rest volgt
    val partial = listOf(setOf("comedy"), setOf("comedy", "action"), emptySet<String>(), emptySet<String>())
    val pc = B.counts(partial)
    eq("halverwege: bekende genres direct in het menu", B.options(pc, emptySet()), listOf("action" to 1, "comedy" to 2))
    val full = partial.take(2) + listOf(setOf("drama"), setOf("action", "drama"))
    val fc = B.counts(full)
    eq("daarna: aantallen groeien en er komt een genre bij", B.options(fc, emptySet()), listOf("action" to 2, "comedy" to 2, "drama" to 2))
    eq("gekozen genre blijft staan terwijl de aanvulling doorloopt", B.options(pc, setOf("comedy")).map { it.first }, listOf("action", "comedy"))
    eq("filter werkt op wat al bekend is", B.filter(partial, setOf("comedy")), listOf(0, 1))

    println("Build 217/218: $checks controles, $failures fout")
    if (failures > 0) System.exit(1)
}
