package nl.lrvdlinden.bingr

// Build 198: programma-afbeelding via TMDB in de Live TV-gids (Build198Logic.kt). Draaien zonder Android, vanuit de map van de repo:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build198Logic.kt tools/test/Build198LogicTest.kt -include-runtime -d /tmp/b198.jar
//   java -jar /tmp/b198.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build198LogicTest::$name") }
}

fun main() {
    val A = Build198Logic.ProgramArt
    fun q(s: String?) = A.query(s)?.let { it.title to it.year }

    // opschonen
    eq("gewone titel", q("Brandweerman Sam"), "Brandweerman Sam" to null)
    eq("jaartal als hint", q("Gladiator (2000)"), "Gladiator" to 2000)
    eq("aflevering weg", q("The Rookie S07E03"), "The Rookie" to null)
    eq("aflevering weg met streepje", q("Tatort - S12 A3 Het einde"), "Tatort" to null)
    eq("afl. weg", q("Goede Tijden, Slechte Tijden Afl. 6123"), "Goede Tijden, Slechte Tijden" to null)
    eq("seizoen weg", q("Heel Holland Bakt seizoen 12"), "Heel Holland Bakt" to null)
    eq("voorvoegsel film", q("Film: Taken 3"), "Taken 3" to null)
    eq("haakjes weg", q("Vandaag Inside [HD] (NL)"), "Vandaag Inside" to null)
    eq("1x03", q("Dark 1x03"), "Dark" to null)
    eq("alleen spaties en streepjes", q("  - "), null)
    eq("accenten blijven in de titel", q("Shōgun"), "Shōgun" to null)
    eq("Black Doves blijft", q("Black Doves"), "Black Doves" to null)

    // geen zoekopdracht
    for (g in listOf("Nieuws", "NOS Journaal", "Het weer", "Weerbericht", "Geen uitzending", "Programma-informatie niet beschikbaar",
        "Teleshopping", "Reclame", "12", "ab", "", "Eredivisie Live: Ajax - PSV", "Formule 1: Grand Prix van Brazilie", "Champions League",
        "NOS Sportjournaal", "Studio Sport", "Tennis: Australian Open", "Darts")) eq("overgeslagen <$g>", A.query(g), null)
    eq("null", A.query(null), null)
    eq("te lang", A.query("x".repeat(81)), null)

    // sleutel
    eq("sleutel normaal", A.key("Brandweerman Sam"), "brandweerman sam|0")
    eq("sleutel hoofdletters en accenten", A.key("SHŌGUN"), "shogun|0")
    eq("sleutel met jaar", A.key("Gladiator (2000)"), "gladiator|2000")
    eq("sleutel gelijk bij ander formaat", A.key("The Rookie S07E03"), A.key("The Rookie S01E01"))
    eq("sleutel generiek", A.key("Nieuws"), null)

    // zoektermen
    eq("zoektermen enkel", A.searches(Build198Logic.ProgramArt.Query("Dark", null)), listOf("Dark"))
    eq("zoektermen met ondertitel", A.searches(Build198Logic.ProgramArt.Query("Tatort: Zwischen den Fronten", null)), listOf("Tatort: Zwischen den Fronten", "Tatort"))
    eq("zoektermen korte naam voor dubbele punt", A.searches(Build198Logic.ProgramArt.Query("It: Welcome", null)), listOf("It: Welcome"))

    // treffer kiezen
    fun hit(t: String, y: Int?, b: String?, kind: String = "tv", orig: String? = null, genres: List<Int> = emptyList(), pop: Double = 0.0) =
        Build198Logic.ProgramArt.Hit(kind, listOfNotNull(t, orig), y, b, genres, pop)
    val bd = "/abc123.jpg"
    eq("exacte titel", A.pick(Build198Logic.ProgramArt.Query("Black Doves", null), "Black Doves", listOf(hit("Black Doves", 2024, bd))), bd)
    eq("andere titel geen treffer", A.pick(Build198Logic.ProgramArt.Query("Black Doves", null), "Black Doves", listOf(hit("Black Dove Ranch", 2024, bd))), null)
    eq("zonder backdrop geen treffer", A.pick(Build198Logic.ProgramArt.Query("Black Doves", null), "Black Doves", listOf(hit("Black Doves", 2024, null))), null)
    eq("persoon telt niet", A.pick(Build198Logic.ProgramArt.Query("Dark", null), "Dark", listOf(hit("Dark", null, bd, "person"))), null)
    eq("originele titel telt", A.pick(Build198Logic.ProgramArt.Query("Dark", null), "Dark", listOf(hit("Duister", 2017, bd, orig = "Dark"))), bd)
    eq("accent en hoofdletters", A.pick(Build198Logic.ProgramArt.Query("shogun", null), "shogun", listOf(hit("Shōgun", 2024, bd))), bd)
    eq("jaar kiest de juiste", A.pick(Build198Logic.ProgramArt.Query("Dune", 2021), "Dune", listOf(hit("Dune", 1984, "/old.jpg", "movie"), hit("Dune", 2021, "/new.jpg", "movie"))), "/new.jpg")
    eq("jaar te ver weg", A.pick(Build198Logic.ProgramArt.Query("Dune", 2021), "Dune", listOf(hit("Dune", 1984, "/old.jpg", "movie"))), null)
    eq("jaar 1 verschil mag", A.pick(Build198Logic.ProgramArt.Query("Dune", 2021), "Dune", listOf(hit("Dune", 2022, "/x.jpg", "movie"))), "/x.jpg")
    eq("zonder jaar de populairste", A.pick(Build198Logic.ProgramArt.Query("Dune", null), "Dune",
        listOf(hit("Dune", 1984, "/old.jpg", "movie", pop = 20.0), hit("Dune", 2021, "/new.jpg", "movie", pop = 90.0))), "/new.jpg")
    eq("genre nieuws nooit", A.pick(Build198Logic.ProgramArt.Query("Dagelijks Overzicht", null), "Dagelijks Overzicht",
        listOf(hit("Dagelijks Overzicht", 2020, bd, genres = listOf(10763)))), null)
    eq("lidwoord vooraan telt niet", A.pick(Build198Logic.ProgramArt.Query("Rookie", null), "Rookie", listOf(hit("The Rookie", 2018, bd))), bd)
    eq("naam voor dubbele punt", A.pick(Build198Logic.ProgramArt.Query("Tatort: Zwischen den Fronten", null), "Tatort", listOf(hit("Tatort", 1970, bd))), bd)
    eq("lege lijst", A.pick(Build198Logic.ProgramArt.Query("Dark", null), "Dark", emptyList()), null)

    // afbeeldingsadres
    eq("adres", A.imageURL("/abc123.jpg"), "https://image.tmdb.org/t/p/w780/abc123.jpg")
    eq("adres zonder slash", A.imageURL("abc123.jpg"), null)
    eq("adres met pad omhoog", A.imageURL("/../x.jpg"), null)
    eq("adres leeg", A.imageURL(""), null)
    eq("adres null", A.imageURL(null), null)

    // cache
    val day = 86_400_000L; val hour = 3_600_000L; val t0 = 1_800_000_000_000L
    eq("treffer 29 dagen vers", A.fresh(Build198Logic.ProgramArt.Entry("u", t0), t0 + 29 * day), true)
    eq("treffer 31 dagen oud", A.fresh(Build198Logic.ProgramArt.Entry("u", t0), t0 + 31 * day), false)
    eq("niet gevonden 71 uur vers", A.fresh(Build198Logic.ProgramArt.Entry(null, t0), t0 + 71 * hour), true)
    eq("niet gevonden 73 uur oud", A.fresh(Build198Logic.ProgramArt.Entry(null, t0), t0 + 73 * hour), false)
    eq("ver in de toekomst is niet vers", A.fresh(Build198Logic.ProgramArt.Entry("u", t0 + 5 * hour), t0), false)
    eq("geen regel", A.fresh(null, t0), false)

    val many = (0 until 450).associate { "k$it" to Build198Logic.ProgramArt.Entry("u", t0 + it) }
    val drop = A.trim(many, t0 + 1000)
    eq("450 -> 400: 50 weg", drop.size, 50)
    eq("oudste weg", drop.toSet(), (0 until 50).map { "k$it" }.toSet())
    eq("verlopen eerst weg", A.trim(mapOf("a" to Build198Logic.ProgramArt.Entry("u", t0 - 40 * day), "b" to Build198Logic.ProgramArt.Entry("u", t0)), t0 + hour), listOf("a"))
    eq("onder de grens niets weg", A.trim(mapOf("a" to Build198Logic.ProgramArt.Entry("u", t0)), t0 + hour), emptyList<String>())

    // wachtrij en tempo
    eq("wachtrij nieuwe achteraan", A.enqueue(listOf("a", "b"), "c"), listOf("a", "b", "c"))
    eq("wachtrij dubbel blijft staan", A.enqueue(listOf("a", "b"), "a"), listOf("a", "b"))
    eq("wachtrij oudste valt af", A.enqueue((1..12).map { "k$it" }, "nieuw"), (2..12).map { "k$it" } + "nieuw")
    eq("tempo te snel", A.mayLookup(1000, 0), false)
    eq("tempo na 1,5 s", A.mayLookup(1500, 0), true)
    eq("sessie vol", A.mayLookup(5000, 250), false)
    eq("sessie net niet vol", A.mayLookup(5000, 249), true)

    println("Build198LogicTest: $checks controles, $failures fouten")
    if (failures > 0) System.exit(1)
}
