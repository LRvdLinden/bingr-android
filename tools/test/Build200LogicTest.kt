package nl.lrvdlinden.bingr

// Build 200: bekeken klopt met wat er nu bestaat en geldt over alle servers (Build200Logic.kt). Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build200Logic.kt tools/test/Build200LogicTest.kt -include-runtime -d /tmp/b200.jar
//   java -jar /tmp/b200.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build200LogicTest::$name") }
}

fun main() {
    val L = Build200Logic
    val seen = setOf(1 to 1, 1 to 2, 2 to 1)
    val w = { s: Int, n: Int -> (s to n) in seen }
    // serie bekeken alleen als alles wat nu bestaat bekeken is
    eq("alles bekeken", L.seriesWatched(true, listOf(1 to 1, 1 to 2, 2 to 1), w), true)
    eq("nieuwe aflevering: geen vinkje meer", L.seriesWatched(true, listOf(1 to 1, 1 to 2, 2 to 1, 2 to 2), w), false)
    eq("nieuw seizoen: geen vinkje meer", L.seriesWatched(true, listOf(1 to 1, 1 to 2, 2 to 1, 3 to 1), w), false)
    eq("special telt niet", L.seriesWatched(true, listOf(0 to 1, 1 to 1, 1 to 2, 2 to 1), w), true)
    eq("alleen specials onbekeken", L.seriesWatched(true, listOf(0 to 1, 0 to 2), w), true)
    eq("afleveringen onbekend: bewaarde sleutel geldt", L.seriesWatched(true, emptyList(), w), true)
    eq("niet opgeslagen: niet bekeken, ook als alles bekend is", L.seriesWatched(false, listOf(1 to 1, 1 to 2, 2 to 1), w), false)
    eq("niet opgeslagen en onbekend", L.seriesWatched(false, emptyList(), w), false)
    eq("aflevering weer onbekeken", L.seriesWatched(true, listOf(1 to 1, 1 to 2, 2 to 1), { s, n -> !(s == 1 && n == 2) && w(s, n) }), false)

    // zonder plan geen toegang
    eq("activate vers: naar de plankeuze", Build200Logic.NoPlan.straightToPlan(true, "activate"), true)
    eq("activate hoofdletters", Build200Logic.NoPlan.straightToPlan(true, " Activate "), true)
    eq("full: gewoon door", Build200Logic.NoPlan.straightToPlan(true, "full"), false)
    eq("geen vers antwoord: niet blokkeren op oude cache", Build200Logic.NoPlan.straightToPlan(false, "activate"), false)
    eq("onbekend", Build200Logic.NoPlan.straightToPlan(true, null), false)
    eq("plankeuze staat erover: niet afspelen", Build200Logic.NoPlan.mayPlay(true), false)
    eq("geen plankeuze: afspelen mag", Build200Logic.NoPlan.mayPlay(false), true)

    // jaar over servers
    val stored = setOf("w:s:t:dark|2017", "w:m:t:heat|1995", "w:e:t:dark|2017|1-2", "w:s:t:other|0", "w:s:tmdb:5")
    val idx = L.yearIndex(stored)
    eq("index bevat titel met jaar", idx["w:s:t:dark|"], listOf("w:s:t:dark|2017"))
    eq("index: aflevering met suffix apart", idx["w:e:t:dark||1-2"], listOf("w:e:t:dark|2017|1-2"))
    eq("index slaat jaar 0 en id-sleutels over", idx.keys.any { it.contains("other") || it.contains("tmdb") }, false)
    // lezer zonder jaar vindt opslag met jaar
    eq("zonder jaar vindt met jaar", L.expandYear(listOf("w:s:t:dark|0"), idx).contains("w:s:t:dark|2017"), true)
    eq("aflevering zonder jaar vindt met jaar", L.expandYear(listOf("w:e:t:dark|0|1-2"), idx).contains("w:e:t:dark|2017|1-2"), true)
    // lezer met jaar vindt opslag zonder jaar
    eq("met jaar vindt zonder jaar", L.expandYear(listOf("w:s:t:other|2020", "w:s:t:other|2019", "w:s:t:other|2021"), idx).contains("w:s:t:other|0"), true)
    eq("film met jaar vindt zonder jaar", L.expandYear(listOf("w:m:t:heat|1995"), idx).contains("w:m:t:heat|0"), true)
    // niets te doen
    val same = listOf("w:s:tmdb:5", "w:s:imdb:tt1")
    eq("id-sleutels ongemoeid", L.expandYear(same, idx), same)
    eq("andere titel zonder jaar vindt niets", L.expandYear(listOf("w:s:t:nope|0"), idx), listOf("w:s:t:nope|0"))
    eq("geen dubbelen", L.expandYear(listOf("w:s:t:dark|0", "w:s:t:dark|2017"), idx).count { it == "w:s:t:dark|2017" }, 1)

    // opgeslagen aflevering-vorm tegen de vormen van de serie
    eq("zelfde vorm", L.formMatches("t:dark|2017", listOf("tmdb:1", "t:dark|2017")), true)
    eq("opslag zonder jaar, serie met jaar", L.formMatches("t:dark|0", listOf("t:dark|2017")), true)
    eq("opslag met jaar, serie zonder jaar", L.formMatches("t:dark|2017", listOf("t:dark|0")), true)
    eq("ander jaar blijft anders", L.formMatches("t:dark|2010", listOf("t:dark|2017")), false)
    eq("andere titel", L.formMatches("t:other|0", listOf("t:dark|2017")), false)
    eq("id-vorm gelijk", L.formMatches("tmdb:5", listOf("tmdb:5")), true)

    // seizoenstatus (seizoenkeuze)
    eq("alles bekeken", L.seasonState(6, 6), Build200Logic.SeasonState.ALL)
    eq("deels bekeken", L.seasonState(4, 6), Build200Logic.SeasonState.PARTIAL)
    eq("nog niet gekeken", L.seasonState(0, 6), Build200Logic.SeasonState.NONE)
    eq("leeg seizoen", L.seasonState(0, 0), Build200Logic.SeasonState.NONE)
    eq("meer bekeken dan bekend", L.seasonState(7, 6), Build200Logic.SeasonState.ALL)

    println("Build 200: $checks controles, $failures fout")
    if (failures > 0) System.exit(1)
}
