package nl.lrvdlinden.bingr

// Build 220: titels van een verwijderde server terugvinden op de andere servers (providerlabels weg, tweede poging).
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/AllServersLogic.kt tools/test/Build220LogicTest.kt \
//     -include-runtime -d /tmp/b220.jar && java -jar /tmp/b220.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build220LogicTest::$name") }
}

fun main() {
    val L = AllServersLogic
    // labels
    eq("NF - titel", L.normTitle("NF - UNABOMBER"), "unabomber")
    eq("NF – (en-streep)", L.normTitle("NF – Unabomber"), "unabomber")
    eq("NF: titel", L.normTitle("NF: Unabomber"), "unabomber")
    eq("AMZN - titel", L.normTitle("AMZN - The Boys"), "the boys")
    eq("4K - titel", L.normTitle("4K - Dune"), "dune")
    eq("UHD: titel", L.normTitle("UHD: Dune"), "dune")
    eq("NL | titel blijft werken", L.normTitle("NL | Dune: Part Two (2024) 4K"), "dune part two")
    // echte titels blijven heel
    eq("24 - Hour blijft", L.normTitle("24 - Hour"), "24 hour")
    eq("X-Men blijft", L.normTitle("X-Men"), "x men")
    eq("Dune - Part Two blijft", L.normTitle("Dune - Part Two"), "dune part two")
    eq("Se7en - blijft", L.normTitle("Alien - Romulus"), "alien romulus")
    eq("label eet alles: terugval", L.normTitle("NF - HD"), "nf")

    // matchen: exact (best)
    val c = listOf(
        AllServersLogic.Candidate("s2", "10", "movie", "UNABOMBER", year = 2025),
        AllServersLogic.Candidate("s3", "11", "movie", "Unabomber: In His Own Words", year = 2025),
        AllServersLogic.Candidate("s3", "12", "movie", "Dune", year = 2021),
        AllServersLogic.Candidate("s3", "13", "movie", "Dune: Part Two", year = 2024),
        AllServersLogic.Candidate("s3", "14", "movie", "Dune", year = 1984),
    )
    val w = AllServersLogic.Wanted("movie", "NF - UNABOMBER", 2025)
    eq("exact via labelstrip", L.best(w, c, listOf("s2", "s3"))?.key, "s2|10")

    // tweede poging
    val onlyLong = listOf(AllServersLogic.Candidate("s3", "11", "movie", "Unabomber: In His Own Words", year = 2025))
    eq("best vindt het niet", L.best(w, onlyLong, listOf("s3")), null)
    eq("bestLoose: begint-met, jaar gelijk", L.bestLoose(w, onlyLong, listOf("s3"))?.key, "s3|11")
    eq("bestLoose: jaar wijkt af", L.bestLoose(AllServersLogic.Wanted("movie", "NF - UNABOMBER", 2019), onlyLong, listOf("s3")), null)
    eq("bestLoose: onbekend jaar, uniek", L.bestLoose(AllServersLogic.Wanted("movie", "NF - UNABOMBER", null), onlyLong, listOf("s3"))?.key, "s3|11")
    val two = listOf(
        AllServersLogic.Candidate("s3", "21", "movie", "Unabomber: In His Own Words"),
        AllServersLogic.Candidate("s3", "22", "movie", "Unabomber Special"),
    )
    eq("bestLoose: dubbelzinnig zonder jaar = geen match", L.bestLoose(AllServersLogic.Wanted("movie", "NF - UNABOMBER", null), two, listOf("s3")), null)
    eq("bestLoose: dubbelzinnig, jaar beslist", L.bestLoose(AllServersLogic.Wanted("movie", "Unabomber", 2020),
        listOf(AllServersLogic.Candidate("s3", "21", "movie", "Unabomber: In His Own Words", year = 2020), AllServersLogic.Candidate("s3", "22", "movie", "Unabomber Special", year = 2010)),
        listOf("s3"))?.key, "s3|21")
    eq("bestLoose: TMDB verschilt = uit", L.bestLoose(AllServersLogic.Wanted("movie", "Unabomber", 2025, tmdb = 1),
        listOf(AllServersLogic.Candidate("s3", "30", "movie", "Unabomber: In His Own Words", year = 2025, tmdb = 2)), listOf("s3")), null)
    eq("bestLoose: korte titel zonder woordgrens = uit", L.bestLoose(AllServersLogic.Wanted("movie", "Up", 2009),
        listOf(AllServersLogic.Candidate("s3", "31", "movie", "Upgrade", year = 2009)), listOf("s3")), null)
    eq("bestLoose: te kort om te raden", L.bestLoose(AllServersLogic.Wanted("movie", "Her", 2013),
        listOf(AllServersLogic.Candidate("s3", "32", "movie", "Her Smell", year = 2013)), listOf("s3")), null)
    eq("bestLoose: kanaal doet niet mee", L.bestLoose(AllServersLogic.Wanted("channel", "Unabomber", 2025), onlyLong, listOf("s3")), null)
    eq("bestLoose: oude server uitgesloten", L.bestLoose(w, onlyLong, listOf("s3"), exclude = setOf("S3")), null)
    eq("bestLoose: Dune vs Dune: Part Two met jaar", L.bestLoose(AllServersLogic.Wanted("movie", "NF - Dune", 2021),
        listOf(AllServersLogic.Candidate("s3", "13", "movie", "Dune: Part Two", year = 2024), AllServersLogic.Candidate("s3", "12", "movie", "Dune", year = 2021)), listOf("s3"))?.key, "s3|12")

    // build 220 (pariteit met web): bevat-matching, ander soort
    eq("bestLoose: bevat, klein verschil", L.bestLoose(AllServersLogic.Wanted("movie", "Unabomber", 2025),
        listOf(AllServersLogic.Candidate("s3", "40", "movie", "The Unabomber", year = 2025)), listOf("s3"))?.key, "s3|40")
    eq("bestLoose: bevat, te groot verschil", L.bestLoose(AllServersLogic.Wanted("movie", "Unabomber", 2025),
        listOf(AllServersLogic.Candidate("s3", "41", "movie", "The Hunt For The Unabomber Special", year = 2025)), listOf("s3")), null)
    eq("bestLoose: film is op andere server serie, jaar past", L.bestLoose(AllServersLogic.Wanted("movie", "NF - UNABOMBER", 2025),
        listOf(AllServersLogic.Candidate("s3", "42", "series", "UNABOMBER", year = 2025)), listOf("s3"))?.key, "s3|42")
    eq("bestLoose: ander soort zonder jaar = geen match", L.bestLoose(AllServersLogic.Wanted("movie", "NF - UNABOMBER", null),
        listOf(AllServersLogic.Candidate("s3", "42", "series", "UNABOMBER")), listOf("s3")), null)
    eq("bestLoose: ander soort, twee kandidaten = geen match", L.bestLoose(AllServersLogic.Wanted("movie", "UNABOMBER", 2025),
        listOf(AllServersLogic.Candidate("s3", "42", "series", "UNABOMBER", year = 2025), AllServersLogic.Candidate("s4", "43", "series", "UNABOMBER", year = 2025)), listOf("s3", "s4")), null)

    println("Build 220: $checks controles, $failures fout")
    if (failures > 0) System.exit(1)
}
