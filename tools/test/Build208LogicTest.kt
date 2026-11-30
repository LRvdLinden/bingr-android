package nl.lrvdlinden.bingr

// Build 208: bezette provider-stream, automatisch een andere server (Build208Logic.kt). Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build208Logic.kt tools/test/Build208LogicTest.kt -include-runtime -d /tmp/b208.jar
//   java -jar /tmp/b208.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build208LogicTest::$name") }
}

fun main() {
    val L = Build208Logic

    // bezet herkennen
    eq("onbekend (max 0) is nooit bezet", L.isBusy(0, 5), false)
    eq("max 1, 0 actief = vrij", L.isBusy(1, 0), false)
    eq("max 1, 1 actief = bezet", L.isBusy(1, 1), true)
    eq("max 2, 1 actief = vrij", L.isBusy(2, 1), false)
    eq("max 2, 2 actief = bezet", L.isBusy(2, 2), true)
    eq("meer actief dan max = bezet", L.isBusy(2, 3), true)
    // eigen stream die wordt vervangen komt vrij
    eq("max 1, eigen stream wordt vervangen = vrij", L.isBusy(1, 1, replacedOwn = 1), false)
    eq("max 2, 2 actief waarvan 1 eigen vervangen = vrij", L.isBusy(2, 2, replacedOwn = 1), false)
    eq("max 1, 1 actief van een ander apparaat = bezet", L.isBusy(1, 1, replacedOwn = 0), true)
    // eigen stream die blijft doorspelen telt mee, ook als active_cons achterloopt
    eq("multiview-stream blijft: max 1, provider meldt 0 = bezet", L.isBusy(1, 0, keptOwn = 1), true)
    eq("2 tegels, max 2, provider meldt 0 = bezet", L.isBusy(2, 0, keptOwn = 2), true)
    eq("1 tegel, max 2 = vrij", L.isBusy(2, 0, keptOwn = 1), false)
    eq("negatieve invoer breekt niets", L.isBusy(1, -3, replacedOwn = -1, keptOwn = -2), false)

    // HTTP-codes
    eq("429 = bezet", L.statusMeansBusy(429), true)
    eq("509 = bezet", L.statusMeansBusy(509), true)
    eq("884 = bezet", L.statusMeansBusy(884), true)
    eq("403 is geen providerlimiet (dat is stream_limit van Bingr)", L.statusMeansBusy(403), false)
    eq("404 niet", L.statusMeansBusy(404), false)
    eq("200 niet", L.statusMeansBusy(200), false)

    val a = Build208Logic.Candidate("a", "Server A", hasTitle = true, busy = true)
    fun c(id: String, name: String, has: Boolean, busy: Boolean) = Build208Logic.Candidate(id, name, has, busy)

    // volgende server kiezen: op volgorde, eerste met titel en vrij
    val others = listOf(c("b", "Server B", true, true), c("c", "Server C", false, false), c("d", "Server D", true, false), c("e", "Server E", true, false))
    eq("pickNext slaat bezet en zonder titel over", L.pickNext(others, "a")?.id, "d")
    eq("pickNext slaat bekend-bezette over", L.pickNext(others, "a", setOf("D"))?.id, "e")
    eq("pickNext nooit de oorspronkelijke", L.pickNext(listOf(c("a", "Server A", true, false)), "A"), null)
    eq("pickNext zonder kandidaten", L.pickNext(emptyList(), "a"), null)
    eq("pickNext alles bezet", L.pickNext(listOf(c("b", "B", true, true), c("c", "C", true, true)), "a"), null)

    // beslissing
    eq("niet bezet = gewoon afspelen", L.decide(a, false, others), Build208Logic.Outcome.Proceed)
    eq("bezet met vrije server = wisselen", L.decide(a, true, others), Build208Logic.Outcome.Switch("d", "Server A", "Server D"))
    val all = listOf(c("b", "Server B", true, true), c("c", "Server C", false, false))
    val ab = L.decide(a, true, all)
    eq("alles bezet = melding", ab is Build208Logic.Outcome.AllBusy, true)
    eq("melding: rijen", (ab as Build208Logic.Outcome.AllBusy).rows, listOf(
        Build208Logic.Row("Server A", Build208Logic.Status.BUSY), Build208Logic.Row("Server B", Build208Logic.Status.BUSY), Build208Logic.Row("Server C", Build208Logic.Status.UNAVAILABLE)))
    eq("geen andere servers = melding met alleen de eigen", (L.decide(a, true, emptyList()) as Build208Logic.Outcome.AllBusy).rows, listOf(Build208Logic.Row("Server A", Build208Logic.Status.BUSY)))
    eq("oorspronkelijke staat niet dubbel in de lijst",
        (L.decide(a, true, listOf(a, c("b", "B", true, true))) as Build208Logic.Outcome.AllBusy).rows.map { it.serverName }, listOf("Server A", "B"))
    eq("vrije server zonder titel is niet beschikbaar", L.report(a, listOf(c("c", "C", false, false))).last().status, Build208Logic.Status.UNAVAILABLE)

    // zoeken naar alternatieven
    eq("film: zoeken", L.canSearchAlternatives("MOVIE", false, false), true)
    eq("zender: zoeken", L.canSearchAlternatives("LIVE", false, false), true)
    eq("aflevering: zoeken", L.canSearchAlternatives("EPISODE", false, false), true)
    eq("stremio: niet", L.canSearchAlternatives("MOVIE", true, false), false)
    eq("terugkijken: niet", L.canSearchAlternatives("LIVE", false, true), false)

    // tekstvariant
    eq("iets speelt door", L.bodyKind(true), Build208Logic.BodyKind.KEEPS_PLAYING)
    eq("niets speelt", L.bodyKind(false), Build208Logic.BodyKind.TRY_LATER)

    // cache van de providerlimiet
    eq("verse cache, niet bezet: bruikbaar", L.cacheUsable(5_000, false), true)
    eq("verse cache, bezet: opnieuw vragen", L.cacheUsable(5_000, true), false)
    eq("oude cache: opnieuw vragen", L.cacheUsable(60_000, false), false)
    eq("klok achteruit: opnieuw vragen", L.cacheUsable(-1, false), false)

    println(if (failures == 0) "Build208LogicTest: alle $checks controles geslaagd" else "Build208LogicTest: $failures van $checks controles mislukt")
    if (failures > 0) kotlin.system.exitProcess(1)
}
