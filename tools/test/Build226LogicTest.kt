package nl.lrvdlinden.bingr

// Build 226: BingrTV (Build226Logic.kt): id's, zichtbaarheid, video-keuze, watermerk, sessie-events en verversen van de lijst.
// Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build226Logic.kt tools/test/Build226LogicTest.kt -include-runtime -d /tmp/b226.jar
//   java -jar /tmp/b226.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build226LogicTest::$name") }
}
private fun near(name: String, got: Float, want: Float) = eq(name, kotlin.math.abs(got - want) < 0.001f, true)

fun main() {
    val I = Build226Logic.Ids
    val G = Build226Logic.Gate
    val W = Build226Logic.Watermark
    val S = Build226Logic.Session
    val R = Build226Logic.Refresh

    // --- id's
    eq("kanaal-id", I.channel("abc"), "btv:l:abc")
    eq("serie-id", I.series("abc"), "btv:s:abc")
    eq("aflevering-id", I.episode("abc"), "btv:e:abc")
    eq("herkent kanaal", I.isBingrTV(I.channel("x")), true)
    eq("herkent serie", I.isBingrTV(I.series("x")), true)
    eq("herkent aflevering", I.isBingrTV(I.episode("x")), true)
    eq("gewoon id is geen BingrTV", I.isBingrTV("12345"), false)
    eq("null is geen BingrTV", I.isBingrTV(null), false)
    eq("isChannel kanaal", I.isChannel(I.channel("x")), true)
    eq("isChannel serie", I.isChannel(I.series("x")), false)
    eq("uuid uit kanaal", I.uuid(I.channel("1f0e-aa")), "1f0e-aa")
    eq("uuid uit aflevering", I.uuid(I.episode("1f0e-aa")), "1f0e-aa")

    // --- zichtbaarheid
    eq("zichtbaar", G.visible(true, 1, false, 3), true)
    eq("uit", G.visible(false, 1, false, 3), false)
    eq("geen server", G.visible(true, 0, false, 3), false)
    eq("kinderprofiel", G.visible(true, 2, true, 3), false)
    eq("geen video's", G.visible(true, 1, false, 0), false)
    eq("ophalen mag", G.mayFetch(true, 1, false), true)
    eq("ophalen niet: kinderprofiel", G.mayFetch(true, 1, true), false)
    eq("ophalen niet: uit", G.mayFetch(false, 1, false), false)
    eq("ophalen niet: geen server", G.mayFetch(true, 0, false), false)

    // --- poster (optioneel): Series poster ?: cover, Live TV cover
    val PO = Build226Logic.Poster
    eq("poster aanwezig gaat voor", PO.forSeries("https://p/2x3.jpg", "https://c/16x9.jpg"), "https://p/2x3.jpg")
    eq("poster null: cover", PO.forSeries(null, "https://c/16x9.jpg"), "https://c/16x9.jpg")
    eq("poster leeg: cover", PO.forSeries("", "https://c/16x9.jpg"), "https://c/16x9.jpg")
    eq("poster geen http: cover", PO.forSeries("play.php?f=x", "https://c/16x9.jpg"), "https://c/16x9.jpg")
    eq("geen poster en geen cover", PO.forSeries(null, null), null)
    eq("alleen poster", PO.forSeries("https://p/2x3.jpg", null), "https://p/2x3.jpg")
    eq("clean http", PO.clean("http://x/y.png"), "http://x/y.png")
    eq("clean null", PO.clean(null), null)

    // --- vastpinnen van de eerste BingrTV-zender (build 227)
    eq("pin: bovenaan", Build226Logic.Pin.first(listOf("a", "b"), "x"), listOf("x", "a", "b"))
    eq("pin: niet dubbel", Build226Logic.Pin.first(listOf("a", "x", "b"), "x"), listOf("x", "a", "b"))
    eq("pin: niets vastpinnen", Build226Logic.Pin.first(listOf("a", "b"), null), listOf("a", "b"))
    eq("pin: lege categorie", Build226Logic.Pin.first(emptyList<String>(), "x"), listOf("x"))
    // --- alle BingrTV-video's in de gids, oud naar nieuw (build 230)
    eq("gids: gelijke sort = omgekeerde serverlijst", Build226Logic.Pin.guideOrder(listOf("n3" to 100, "n2" to 100, "n1" to 100)) { it.second }.map { it.first }, listOf("n1", "n2", "n3"))
    eq("gids: eigen sort gaat voor", Build226Logic.Pin.guideOrder(listOf("n3" to 100, "n2" to 5, "n1" to 100)) { it.second }.map { it.first }, listOf("n2", "n1", "n3"))
    eq("gids: leeg", Build226Logic.Pin.guideOrder(emptyList<Int>()) { it }, emptyList<Int>())
    eq("pin alle: bovenaan, niet dubbel", Build226Logic.Pin.all(listOf("a", "x", "b"), listOf("x", "y")), listOf("x", "y", "a", "b"))
    eq("pin alle: niets", Build226Logic.Pin.all(listOf("a"), emptyList()), listOf("a"))
    // --- één zender met een nagebootst dagschema (build 230)
    val d0 = 1_800_000_000_000L; val d1 = d0 + 86_400_000L
    val sc3 = Build226Logic.Schedule.slots(3, d0, d1)
    eq("schema: drie blokken", sc3.size, 3)
    eq("schema: eerste blok begint bij het begin van de dag", sc3[0].start, d0)
    eq("schema: blokken even lang (24 u / 3)", sc3[1].start, d0 + 8 * 3_600_000L)
    eq("schema: laatste blok tot het einde van de dag", sc3[2].end, d1)
    val sc7 = Build226Logic.Schedule.slots(7, d0, d1)
    eq("schema: 7 video's sluiten op het einde van de dag", sc7.last().end, d1)
    eq("schema: blokken sluiten aan", sc7.zipWithNext().all { it.first.end == it.second.start }, true)
    eq("schema: geen video's", Build226Logic.Schedule.slots(0, d0, d1).size, 0)
    eq("schema: één video = hele dag", Build226Logic.Schedule.slots(1, d0, d1).first().end, d1)
    eq("schema: om 9 uur de tweede video", Build226Logic.Schedule.nowSlot(sc3, d0 + 9 * 3_600_000L)?.index, 1)
    eq("schema: buiten het schema niets", Build226Logic.Schedule.nowSlot(sc3, d1 + 1), null)

    // --- delen en openen (build 227)
    val LK = Build226Logic.Link
    val u1 = "1F0E5A7C-3B2D-4C6E-9A10-0123456789AB"
    eq("uuid geldig, kleine letters", LK.validUuid(u1), "1f0e5a7c-3b2d-4c6e-9a10-0123456789ab")
    eq("uuid met spaties", LK.validUuid("  " + u1 + " "), "1f0e5a7c-3b2d-4c6e-9a10-0123456789ab")
    eq("uuid te kort", LK.validUuid("1f0e5a7c-3b2d"), null)
    eq("uuid met onzin", LK.validUuid("1f0e5a7c-3b2d-4c6e-9a10-0123456789zz"), null)
    eq("uuid null", LK.validUuid(null), null)
    eq("uuid met pad-tekens", LK.validUuid("../../x"), null)
    eq("deel-url", LK.url(u1), "https://bingr.online/titel/?btv=1f0e5a7c-3b2d-4c6e-9a10-0123456789ab")
    eq("https-link", LK.parse("https", "bingr.online", "/titel/", u1, null), "1f0e5a7c-3b2d-4c6e-9a10-0123456789ab")
    eq("https www zonder slash", LK.parse("https", "www.bingr.online", "/titel", u1, null), "1f0e5a7c-3b2d-4c6e-9a10-0123456789ab")
    eq("https: andere host", LK.parse("https", "evil.example", "/titel/", u1, null), null)
    eq("https: ander pad", LK.parse("https", "bingr.online", "/web/", u1, null), null)
    eq("https: geen btv (gewone titel-link)", LK.parse("https", "bingr.online", "/titel/", null, null), null)
    eq("https: ongeldige uuid", LK.parse("https", "bingr.online", "/titel/", "abc", null), null)
    eq("deeplink", LK.parse("bingr", "bingrtv", null, null, u1), "1f0e5a7c-3b2d-4c6e-9a10-0123456789ab")
    eq("deeplink: andere host", LK.parse("bingr", "title", null, null, u1), null)
    eq("deeplink: ongeldige uuid", LK.parse("bingr", "bingrtv", null, null, "x"), null)
    eq("ander schema", LK.parse("ftp", "bingr.online", "/titel/", u1, u1), null)
    eq("zonder schema", LK.parse(null, null, null, u1, u1), null)

    // --- video
    eq("sterk apparaat: 4K", Build226Logic.Video.pick("4k", "hd", false), "4k")
    eq("zwak apparaat: 1080p", Build226Logic.Video.pick("4k", "hd", true), "hd")
    eq("zwak apparaat zonder 1080p: 4K", Build226Logic.Video.pick("4k", null, true), "4k")
    eq("zwak apparaat met lege 1080p: 4K", Build226Logic.Video.pick("4k", " ", true), "4k")

    // --- watermerk: 1920x1080 (16:9 vult het oppervlak)
    val p = W.place(1920f, 1080f)
    near("breedte 15%", p.width, 288f)
    near("marge rechts 3%", 1920f - (p.x + p.width), 57.6f)
    near("marge boven 3%", p.y, 57.6f)
    near("hoogte volgens logo", p.height, 288f / (9895f / 2169f))
    // liggend telefoonscherm 20:9: video 16:9 met balken links en rechts
    val q = W.place(2400f, 1080f)
    near("breedte op 20:9 = 15% van het videovlak (1920)", q.width, 288f)
    near("rechtsboven in het videovlak", q.x + q.width, (2400f - 1920f) / 2f + 1920f - 57.6f)
    // staand scherm: video past op de breedte, balken boven en onder
    val r = W.place(1080f, 1920f)
    near("staand: breedte 15% van 1080", r.width, 162f)
    near("staand: y = balk boven + marge", r.y, (1920f - 607.5f) / 2f + 32.4f)
    eq("ongeldige maat geeft niets", W.place(0f, 100f).width, 0f)
    eq("dekking", W.ALPHA, 0.58f)

    // --- sessie
    eq("scherm series", S.surface(true), "series")
    eq("scherm live", S.surface(false), "live")
    eq("nog niet", S.due(59, 0), false)
    eq("na 60 s", S.due(60, 0), true)
    eq("na 120 s met 60 verstuurd", S.due(119, 60), false)
    eq("na 120 s", S.due(120, 60), true)
    eq("apparaat: merk + model", S.device("NVIDIA", "SHIELD Android TV"), "NVIDIA SHIELD Android TV")
    eq("apparaat: model begint met merk", S.device("samsung", "Samsung SM-G991B"), "Samsung SM-G991B")
    eq("apparaat: vreemde tekens weg", S.device("Xiaomi", "Mi Box (4K)/S"), "Xiaomi Mi Box 4K S")
    eq("apparaat: afgekapt op 40", S.device("A".repeat(30), "B".repeat(30)).length <= 40, true)
    eq("apparaat: leeg", S.device(null, null), "")
    eq("apparaat: toegestane leestekens", S.device("Amazon", "AFTMM, v1.2_a-b"), "Amazon AFTMM, v1.2_a-b")
    val body = S.eventBody("s-1", "i-1", "series", "androidtv", "NVIDIA SHIELD", 125)
    eq("event-body", body, "{\"action\":\"event\",\"session\":\"s-1\",\"item\":\"i-1\",\"surface\":\"series\",\"platform\":\"androidtv\",\"device\":\"NVIDIA SHIELD\",\"seconds\":125}")
    eq("event: negatieve seconden", S.eventBody("s", "i", "live", "android", "d", -5)!!.endsWith("\"seconds\":0}"), true)
    eq("event: onbekend scherm", S.eventBody("s", "i", "web", "android", "d", 1), null)
    eq("event: onbekend platform", S.eventBody("s", "i", "live", "ios", "d", 1), null)
    eq("event: lege sessie", S.eventBody("", "i", "live", "android", "d", 1), null)
    eq("event: aanhalingsteken ontsnapt", S.eventBody("s", "i", "live", "android", "a\"b", 1)!!.contains("a\\\"b"), true)

    // --- verversen
    eq("ttl uit antwoord", R.ttl(21600), 21600)
    eq("ttl ontbreekt", R.ttl(null), 6 * 3600)
    eq("ttl onzinnig", R.ttl(5), 6 * 3600)
    eq("nooit opgehaald", R.stale(0L, 21600, 1_000_000L), true)
    eq("vers", R.stale(1_000_000L, 21600, 1_000_000L + 3_600_000L), false)
    eq("bijna verlopen", R.stale(1_000_000L, 21600, 1_000_000L + 21_600_000L - 5 * 60_000L), true)
    eq("net voor de marge", R.stale(1_000_000L, 21600, 1_000_000L + 21_600_000L - 11 * 60_000L), false)
    eq("klok teruggezet", R.stale(2_000_000L, 21600, 1_000_000L), true)


    // --- lokaal: voortgang, Verder kijken en Mijn lijst
    val L = Build226Logic.Local
    fun e(id: String, f: Double, at: Long, title: String = "T") = Build226Logic.Local.Entry(id, f, f * 600.0, at, title, "https://x/c.jpg")
    eq("sleutel", L.PREF_KEY, "bingrtv_local_v1")
    eq("gezien vanaf 95%", L.isWatched(0.95), true)
    eq("94% is niet gezien", L.isWatched(0.94), false)
    eq("onafgemaakt 50%", L.isUnfinished(0.5), true)
    eq("onafgemaakt: bijna begin niet", L.isUnfinished(0.01), false)
    eq("onafgemaakt: gezien niet", L.isUnfinished(0.97), false)
    eq("hervatten zonder voortgang", L.resumeFraction(null), 0.0)
    eq("hervatten halverwege", L.resumeFraction(e("btv:l:a", 0.4, 1)), 0.4)
    eq("hervatten na gezien", L.resumeFraction(e("btv:l:a", 0.96, 1)), 0.0)
    eq("bewaren na 10 s", L.due(1_000L, 11_000L), true)
    eq("bewaren niet na 9 s", L.due(1_000L, 10_000L), false)
    eq("bewaren bij klok terug", L.due(5_000L, 1_000L), true)
    var list = L.record(emptyList(), e("btv:l:a", 0.4, 100))
    eq("nieuw item", list.size, 1)
    list = L.record(list, e("btv:e:b", 0.2, 200))
    eq("nieuwste bovenaan", list.map { it.id }, listOf("btv:e:b", "btv:l:a"))
    list = L.record(list, e("btv:l:a", 0.6, 300))
    eq("zelfde item vervangt en komt bovenaan", list.map { it.id }, listOf("btv:l:a", "btv:e:b"))
    eq("nieuwe waarde", list[0].fraction, 0.6)
    eq("bijna begin verandert niets", L.record(list, e("btv:l:a", 0.005, 400)), list)
    list = L.record(list, e("btv:e:b", 0.99, 500))
    eq("gezien haalt het item weg", list.map { it.id }, listOf("btv:l:a"))
    eq("verwijderen", L.remove(list, "btv:l:a"), emptyList<Build226Logic.Local.Entry>())
    val many = (1..150).fold(emptyList<Build226Logic.Local.Entry>()) { acc, i -> L.record(acc, e("btv:l:$i", 0.5, i.toLong())) }
    eq("hooguit 100 items", many.size, 100)
    val cl = L.continueList(listOf(e("btv:l:a", 0.4, 100), e("btv:e:b", 0.5, 200), e("btv:l:gone", 0.3, 300), e("btv:l:c", 0.97, 400)), setOf("a", "b", "c"))
    eq("Verder kijken: alleen bekende en onafgemaakte, nieuwste eerst", cl.map { it.id }, listOf("btv:e:b", "btv:l:a"))
    eq("Verder kijken: limiet", L.continueList(many, many.map { Build226Logic.Ids.uuid(it.id) }.toSet(), 5).size, 5)
    var mine = L.setListed(emptyList(), "a", true)
    mine = L.setListed(mine, "b", true)
    eq("Mijn lijst: nieuwste voorop", mine, listOf("b", "a"))
    eq("Mijn lijst: dubbel telt een keer", L.setListed(mine, "a", true), listOf("a", "b"))
    eq("Mijn lijst: eruit", L.setListed(mine, "b", false), listOf("a"))
    val st = Build226Logic.Local.State(listOf(Build226Logic.Local.Entry("btv:l:a", 0.4, 240.5, 1234L, "Titel met\ttab", "https://x/c.jpg"), Build226Logic.Local.Entry("btv:e:b", 0.2, 120.0, 99L, "", null)), listOf("b", "a"))
    val back = L.decode(L.encode(st))
    eq("opslag: voortgang terug", back.progress.map { it.id to it.fraction }, listOf("btv:l:a" to 0.4, "btv:e:b" to 0.2))
    eq("opslag: positie en tijd", back.progress[0].position to back.progress[0].updated, 240.5 to 1234L)
    eq("opslag: tab in titel wordt spatie", back.progress[0].title, "Titel met tab")
    eq("opslag: lege cover is null", back.progress[1].artwork, null)
    eq("opslag: cover blijft", back.progress[0].artwork, "https://x/c.jpg")
    eq("opslag: Mijn lijst terug", back.myList, listOf("b", "a"))
    eq("opslag: leeg", L.decode(null), L.EMPTY)
    eq("opslag: kapotte regels overgeslagen", L.decode("p\tx\tabc\t1\t2\tT\t\nzomaar\nm\tq\n").let { it.progress.size to it.myList }, 0 to listOf("q"))

    println("Build226LogicTest: $checks controles, $failures fout(en)")
    if (failures > 0) System.exit(1)
}
