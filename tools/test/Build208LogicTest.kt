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

    // build 221 (punt 5): net gestopte eigen stream, tweede controle, aantallen, wie kijkt er
    eq("net gestopte eigen stream telt niet mee (1/1)", L.isBusy(1, 1, recentlyReleased = 1), false)
    eq("zonder net gestopte stream blijft het bezet", L.isBusy(1, 1), true)
    eq("net gestopt, maar een andere gebruiker houdt hem bezet (2/2, 1 vrij)", L.isBusy(2, 2, recentlyReleased = 1), false)
    eq("net gestopt telt nooit onder nul", L.isBusy(1, 0, recentlyReleased = 3), false)
    eq("doorspelende eigen stream blijft meetellen", L.isBusy(1, 0, keptOwn = 1, recentlyReleased = 1), true)
    eq("vervangen en net gestopt samen", L.isBusy(2, 2, replacedOwn = 1, recentlyReleased = 1), false)
    eq("recentStops: binnen 60 s", L.recentStops(listOf(100_000L, 130_000L), now = 150_000L), 2)
    eq("recentStops: ouder dan 60 s telt niet", L.recentStops(listOf(80_000L, 130_000L), now = 150_000L), 1)
    eq("recentStops: precies 60 s telt nog", L.recentStops(listOf(90_000L), now = 150_000L), 1)
    eq("recentStops: tijd in de toekomst telt niet", L.recentStops(listOf(160_000L), now = 150_000L), 0)
    eq("regels: 60 s en 3 s", L.RELEASE_GRACE_MS to L.RECHECK_DELAY_MS, 60_000L to 3_000L)
    eq("aantallen 1/1", L.counts(1, 1), "1/1")
    eq("aantallen 2/3", L.counts(3, 2), "2/3")
    eq("aantallen onbekend", L.counts(0, 0), "")
    eq("rij met aantallen", L.report(Build208Logic.Candidate("a", "A", true, true, max = 1, active = 1), listOf(Build208Logic.Candidate("b", "B", true, true, max = 2, active = 2))),
        listOf(Build208Logic.Row("A", Build208Logic.Status.BUSY, 1, 1), Build208Logic.Row("B", Build208Logic.Status.BUSY, 2, 2)))
    val now = 1_000_000L
    val ws = listOf(
        Build208Logic.Watcher("iPhone van Léon", "Léon", "NPO 1 · Journaal", now - 20_000, false),
        Build208Logic.Watcher("Pixel", "Kids", "Bluey", now - 91_000, false),
        Build208Logic.Watcher("Fire TV", "", "", null, true),
    )
    val act = L.activeWatchers(ws, now)
    eq("last_ping ouder dan 90 s valt weg", act.map { it.deviceName }, listOf("iPhone van Léon", "Fire TV"))
    eq("precies 90 s telt nog", L.activeWatchers(listOf(Build208Logic.Watcher("X", "P", "T", now - 90_000, false)), now).size, 1)
    val fmt = { p: String, d: String, t: String -> "$p op $d kijkt $t" }
    eq("regel: profiel op apparaat kijkt titel", L.watcherLine(ws[0], "dit apparaat", fmt), "Léon op iPhone van Léon kijkt NPO 1 · Journaal")
    eq("regel: eigen apparaat", L.watcherLine(Build208Logic.Watcher("Pixel", "Kids", "Bluey", now, true), "dit apparaat", fmt), "Kids op dit apparaat kijkt Bluey")
    eq("regel: leeg profiel en titel", L.watcherLine(ws[2], "dit apparaat", fmt), "dit apparaat op dit apparaat kijkt ?")
    eq("lege lijst blijft leeg", L.activeWatchers(emptyList(), now), emptyList<Build208Logic.Watcher>())

    println(if (failures == 0) "Build208LogicTest: alle $checks controles geslaagd" else "Build208LogicTest: $failures van $checks controles mislukt")
    if (failures > 0) kotlin.system.exitProcess(1)
}
