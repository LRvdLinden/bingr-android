package nl.lrvdlinden.bingr

// Build 229: BingrTV in de gewone Mijn lijst, voortgang en gezien van het profiel (Build229Logic.kt, met Build226Logic.kt en Build228Logic.kt).
// Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build226Logic.kt app/src/main/java/nl/lrvdlinden/bingr/features/Build228Logic.kt \
//     app/src/main/java/nl/lrvdlinden/bingr/features/Build229Logic.kt tools/test/Build229LogicTest.kt -include-runtime -d /tmp/b229.jar && java -jar /tmp/b229.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build229LogicTest::$name") }
}

private const val U1 = "11111111-1111-1111-1111-111111111111"
private const val U2 = "22222222-2222-2222-2222-222222222222"
private const val U3 = "33333333-3333-3333-3333-333333333333"
private const val S1 = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"

private fun v(id: String, sort: Int = 100, live: Boolean = true, inSeries: Boolean = true, seriesId: String? = null, season: Int = 1, episode: Int = 1) =
    Build228Logic.Video(id, "T$id", "d$id", "https://c/$id", null, "https://v/$id", null, sort, live, inSeries, seriesId, season, episode)

private fun line(id: String, sort: Int = 100) = Build228Logic.Line(id, "S$id", "ds$id", "https://c/$id", "https://p/$id", sort)

fun main() {
    val B = Build229Logic
    val K = Build229Logic.Keys
    val L = Build226Logic.Local

    // --- sleutels
    eq("lijstsleutel", K.listKey(U1), "bingrtv|bingrtv:$U1")
    eq("lijstsleutel: kleine letters", K.listKey("ABC"), "bingrtv|bingrtv:abc")
    eq("voortgangssleutel", K.progressKey(U1), "bingrtv:$U1")
    eq("itemdeel", K.item(U1), "bingrtv:$U1")
    eq("server", K.isServer("bingrtv"), true)
    eq("server: hoofdletters", K.isServer("BingrTV"), true)
    eq("server: ander", K.isServer("srv1"), false)
    eq("server: null", K.isServer(null), false)
    eq("lijstsleutel herkend", K.isListKey("bingrtv|bingrtv:$U1"), true)
    eq("lijstsleutel: gewone sleutel niet", K.isListKey("srv1|m1"), false)
    eq("voortgangssleutel herkend", K.isProgressKey("bingrtv:$U1"), true)
    eq("voortgangssleutel: lijstsleutel is het niet", K.isProgressKey("bingrtv|bingrtv:$U1"), false)
    eq("bingr-sleutel: beide", K.isBingrKey("bingrtv|x") && K.isBingrKey("bingrtv:x"), true)
    eq("bingr-sleutel: tmdb niet", K.isBingrKey("srv1|tmdb-movie-1"), false)
    eq("bingr-sleutel: null", K.isBingrKey(null), false)
    eq("voortgang van server: via playlistID", K.isServerProgress("x", "bingrtv"), true)
    eq("voortgang van server: via sleutel", K.isServerProgress("bingrtv:$U1", null), true)
    eq("voortgang van server: gewone", K.isServerProgress("m1", "srv1"), false)
    eq("uuid uit lijstsleutel", K.uuidOf("bingrtv|bingrtv:${U1.uppercase()}"), U1)
    eq("uuid uit voortgangssleutel", K.uuidOf("bingrtv:$U2"), U2)
    eq("uuid uit andere sleutel", K.uuidOf("srv1|m1"), null)
    eq("uuid leeg", K.uuidOf("bingrtv|bingrtv:"), null)
    eq("zonder bingr-sleutels", K.withoutBingr(listOf("srv1|m1", "bingrtv|bingrtv:$U1", "srv2|s1")), listOf("srv1|m1", "srv2|s1"))
    eq("alleen lijst", K.onlyList(listOf("srv1|m1", "bingrtv|bingrtv:$U1")), listOf("bingrtv|bingrtv:$U1"))

    // --- voortgang: wat gebeurt er
    eq("beslissing: bijna begin", B.decide(0.01), Build229Logic.Action.NONE)
    eq("beslissing: onderweg", B.decide(0.5), Build229Logic.Action.PROGRESS)
    eq("beslissing: grens onder", B.decide(0.02), Build229Logic.Action.PROGRESS)
    eq("beslissing: gezien", B.decide(0.95), Build229Logic.Action.WATCHED)
    eq("beslissing: bijna gezien", B.decide(0.949), Build229Logic.Action.PROGRESS)
    eq("titel met seizoen en aflevering", B.progressTitle("Noorse Kerst", 1, 2), "Noorse Kerst S1 E2")
    eq("titel zonder aflevering", B.progressTitle("Noorse Kerst", null, null), "Noorse Kerst")
    eq("gezien: gevonden", B.isWatched(listOf("bingrtv|bingrtv:$U1"), U1), true)
    eq("gezien: hoofdletters", B.isWatched(listOf("BINGRTV|bingrtv:${U1.uppercase()}"), U1), true)
    eq("gezien: niet", B.isWatched(listOf("bingrtv|bingrtv:$U2"), U1), false)

    // --- Mijn lijst: een serie, een losse video, een onbekende
    val vids = listOf(v("e1", seriesId = S1, episode = 1), v("e2", seriesId = S1, episode = 2), v(U2, sort = 5), v("liveOnly", inSeries = false))
    val cat = Build228Logic.normalize(vids, listOf(line(S1, sort = 10)))
    val shows = Build228Logic.shows(cat)
    val keys = setOf(K.listKey(S1), K.listKey(U2), K.listKey(U3), "srv1|m1")
    val times = mapOf(K.listKey(S1) to 300L, K.listKey(U2) to 500L, K.listKey(U3) to 900L, "srv1|m1" to 999L)
    val l = B.listed(keys, shows, times)
    eq("lijst: nieuwste eerst, onbekende en servers weg", l.map { it.show.id }, listOf(U2, S1))
    eq("lijst: tijden mee", l.map { it.at }, listOf(500L, 300L))
    eq("onbekende serie blijft in de sleutels", keys.contains(K.listKey(U3)), true)
    eq("lijst: leeg zonder series (niet zichtbaar)", B.listed(keys, emptyList(), times), emptyList<Build229Logic.Listed>())
    // een video van een serie telt voor zijn serie; geen dubbelen
    val dubbel = B.listed(setOf(K.listKey(S1), K.listKey("e1")), shows, mapOf(K.listKey("e1") to 700L, K.listKey(S1) to 100L))
    eq("lijst: video van serie = serie, één keer", dubbel.map { it.show.id }, listOf(S1))
    eq("lijst: de nieuwste tijd telt", dubbel.map { it.at }, listOf(700L))
    eq("in lijst: serie", B.inList(keys, shows, S1), true)
    eq("in lijst: aflevering van de serie", B.inList(keys, shows, "e1"), true)
    eq("in lijst: losse video", B.inList(keys, shows, U2), true)
    eq("in lijst: niet", B.inList(setOf(K.listKey(U2)), shows, S1), false)
    eq("in lijst: lijst nog niet geladen (exacte uuid)", B.inList(keys, emptyList(), S1), true)
    eq("in lijst: lijst nog niet geladen, andere uuid", B.inList(keys, emptyList(), "zz"), false)
    eq("sleutels van de serie (ook oude sleutel van een video)", B.keysFor(setOf(K.listKey(S1), K.listKey("e1"), K.listKey(U2), "srv1|m1"), shows, S1).sorted(),
        listOf(K.listKey("e1"), K.listKey(S1)).sorted())
    eq("sleutels: andere serie niet", B.keysFor(keys, shows, U2), listOf(K.listKey(U2)))
    eq("lijst-uuid: serie van een aflevering", B.listUuid(shows, "e2"), S1)
    eq("lijst-uuid: onbekend blijft", B.listUuid(shows, "zz"), "zz")

    // --- Verder kijken uit de voortgang van het profiel
    fun p(uuid: String, fraction: Double, updated: Long) = Build229Logic.Prog(K.progressKey(uuid), fraction, fraction * 1000, updated, "t", "a")
    val prog = listOf(p("e1", 0.3, 10), p("e2", 0.5, 20), p("liveOnly", 0.4, 15), p(U2, 0.2, 5), p("e3", 0.1, 30), p("zz", 0.5, 40))
    val rows = B.continueRows(prog, emptyList(), cat, shows, liveOn = true, seriesOn = true)
    eq("verder kijken: één rij per serie, nieuwste eerst, onbekend weg", rows.map { it.playableId },
        listOf("btv:e:e2", "btv:l:liveOnly", "btv:e:$U2"))
    eq("verder kijken: serie bij aflevering", rows.first().show?.id, S1)
    eq("verder kijken: zender heeft geen serie", rows[1].show, null)
    val seriesOff = B.continueRows(prog, emptyList(), cat, shows, liveOn = true, seriesOn = false)
    eq("verder kijken: Series uit = alleen zenders (de video's zijn ook live)", seriesOff.map { it.playableId }, listOf("btv:l:e2", "btv:l:liveOnly", "btv:l:e1", "btv:l:$U2"))
    val liveOff = B.continueRows(prog, emptyList(), cat, shows, liveOn = false, seriesOn = true)
    eq("verder kijken: Live TV uit = alleen afleveringen", liveOff.map { it.playableId }, listOf("btv:e:e2", "btv:e:$U2"))
    eq("verder kijken: allebei uit", B.continueRows(prog, emptyList(), cat, shows, liveOn = false, seriesOn = false), emptyList<Build229Logic.Row>())
    val seen = B.continueRows(prog, listOf(K.listKey("e2")), cat, shows, liveOn = true, seriesOn = true)
    eq("verder kijken: gezien valt weg, andere aflevering van de serie komt dan", seen.map { it.playableId }, listOf("btv:l:liveOnly", "btv:e:e1", "btv:e:$U2"))
    eq("verder kijken: gezien aflevering niet als rij", seen.none { it.playableId == "btv:e:e2" }, true)
    eq("verder kijken: bijna klaar valt weg", B.continueRows(listOf(p("e1", 0.97, 1)), emptyList(), cat, shows, true, true), emptyList<Build229Logic.Row>())
    eq("verder kijken: andere sleutels genegeerd", B.continueRows(listOf(Build229Logic.Prog("srv1|x", 0.4, 1.0, 1L, "t", null)), emptyList(), cat, shows, true, true), emptyList<Build229Logic.Row>())
    eq("verder kijken: maximum", B.continueRows((1..30).map { p("e1", 0.3, it.toLong()) }, emptyList(), cat, shows, true, true, limit = 1).size, 1)

    // --- migratie van de lokale opslag
    fun ent(id: String, f: Double, upd: Long) = Build226Logic.Local.Entry(id, f, f * 100, upd, "t$id", null)
    val legacy = Build226Logic.Local.State(
        progress = listOf(ent("btv:e:e1", 0.4, 100), ent("btv:l:e1", 0.5, 200), ent("btv:e:e2", 0.98, 50), ent("btv:e:e9", 0.3, 10), ent("x:y", 0.3, 10)),
        myList = listOf(S1, U2, S1),
        watched = listOf("btv:e:e3", "btv:l:e3", "btv:e:e4"),
    )
    val plan = B.plan(legacy, existingList = emptyList(), existingProgress = emptyMap(), existingWatched = emptyList(), now = 1000L)
    eq("migratie: lijst oudste eerst", plan.list, listOf(K.listKey(U2) to 999L, K.listKey(S1) to 1000L))
    eq("migratie: voortgang nieuwste per video, uitgekeken weg", plan.progress.map { it.key to it.updated }, listOf(K.progressKey("e9") to 10L, K.progressKey("e1") to 200L))
    eq("migratie: gezien per video", plan.watched, listOf(K.listKey("e3"), K.listKey("e4")))
    eq("migratie: niet leeg", plan.isEmpty, false)
    // wat het profiel al heeft blijft
    val plan2 = B.plan(legacy, existingList = listOf(K.listKey(S1)), existingProgress = mapOf(K.progressKey("e1") to 300L), existingWatched = listOf(K.listKey("e3")), now = 1000L)
    eq("migratie: bestaande lijstsleutel blijft", plan2.list.map { it.first }, listOf(K.listKey(U2)))
    eq("migratie: nieuwere voortgang in profiel wint", plan2.progress.map { it.key }, listOf(K.progressKey("e9")))
    eq("migratie: bestaand gezien niet opnieuw", plan2.watched, listOf(K.listKey("e4")))
    val plan3 = B.plan(legacy, listOf(K.listKey(S1)), mapOf(K.progressKey("e1") to 150L), emptyList(), 1000L)
    eq("migratie: oudere voortgang in profiel wordt vervangen", plan3.progress.map { it.key }, listOf(K.progressKey("e9"), K.progressKey("e1")))
    eq("migratie: lege opslag", B.plan(L.EMPTY, emptyList(), emptyMap(), emptyList(), 1L).isEmpty, true)
    eq("migratie: vlag", B.MIGRATED_FLAG, "bingrtv.migrated229")
    // de opslag van het oude formaat leest nog (voor de migratie)
    val oldText = L.encode(legacy)
    eq("oude opslag: terug te lezen", L.decode(oldText).myList, legacy.myList)

    println("Build229LogicTest: $checks controles, $failures fout(en)")
    if (failures > 0) System.exit(1)
}
