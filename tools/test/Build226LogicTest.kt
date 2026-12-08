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

    println("Build226LogicTest: $checks controles, $failures fout(en)")
    if (failures > 0) System.exit(1)
}
