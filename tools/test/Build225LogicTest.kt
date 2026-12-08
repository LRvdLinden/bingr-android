package nl.lrvdlinden.bingr

// Build 225: hash-controle van de catalogus, publiceer-beslissing, inleesstrategie en lichte instellingen (Build225Logic.kt).
// Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build225Logic.kt tools/test/Build225LogicTest.kt -include-runtime -d /tmp/b225.jar
//   java -jar /tmp/b225.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build225LogicTest::$name") }
}

fun main() {
    val F = Build225Logic.Fingerprint
    val P = Build225Logic.Publish

    // --- SHA-256: bekende waarden en stukken
    eq("sha256 leeg", F.sha256(""), "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
    eq("sha256 abc", F.sha256("abc"), "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    val big = buildString { repeat(50_000) { append("zender ").append(it).append(" é中 😀;") } }
    val direct = F.hex(java.security.MessageDigest.getInstance("SHA-256").digest(big.toByteArray(Charsets.UTF_8)))
    eq("sha256 in stukken = in een keer (ook met emoji over de stukgrens)", F.sha256(big), direct)
    eq("sha256 StringBuilder = String", F.sha256(StringBuilder(big)), direct)
    eq("andere tekst, andere hash", F.sha256("a") == F.sha256("b"), false)

    // --- signatuur
    val cred = listOf("http://srv:8080", "gebruiker", "geheim")
    val sig = F.signature(100, "Other", "ts", cred, setOf("NL | XXX", "Adult"))
    eq("signatuur is vast", sig, F.signature(100, "Other", "ts", cred, setOf("NL | XXX", "Adult")))
    eq("signatuur: volgorde verborgen maakt niet uit", sig, F.signature(100, "Other", "ts", cred, listOf("Adult", "NL | XXX")))
    eq("signatuur: dubbele verborgen telt een keer", sig, F.signature(100, "Other", "ts", cred, listOf("Adult", "NL | XXX", "Adult")))
    eq("signatuur: andere build", sig == F.signature(101, "Other", "ts", cred, setOf("NL | XXX", "Adult")), false)
    eq("signatuur: andere taal van Other", sig == F.signature(100, "Overig", "ts", cred, setOf("NL | XXX", "Adult")), false)
    eq("signatuur: HLS i.p.v. ts", sig == F.signature(100, "Other", "m3u8", cred, setOf("NL | XXX", "Adult")), false)
    eq("signatuur: ander wachtwoord", sig == F.signature(100, "Other", "ts", listOf("http://srv:8080", "gebruiker", "ander"), setOf("NL | XXX", "Adult")), false)
    eq("signatuur: categorie verborgen erbij", sig == F.signature(100, "Other", "ts", cred, setOf("NL | XXX", "Adult", "Sport")), false)
    eq("signatuur: categorie weer aan", sig == F.signature(100, "Other", "ts", cred, setOf("Adult")), false)
    eq("signatuur: niets verborgen", sig == F.signature(100, "Other", "ts", cred, emptySet()), false)
    val merged = F.signature(100, "Other", "ts", cred, setOf("Adult"), mapOf("XXX" to "Adult"))
    eq("signatuur: samenvoegen naar verborgen telt mee", merged == F.signature(100, "Other", "ts", cred, setOf("Adult")), false)
    eq("signatuur: volgorde samenvoegen maakt niet uit", merged,
        F.signature(100, "Other", "ts", cred, setOf("Adult"), linkedMapOf("XXX" to "Adult")))
    // geen botsing door aaneenplakken
    eq("signatuur: geen botsing a|bc / ab|c", F.signature(1, "a", "ts", listOf("bc"), emptySet()) == F.signature(1, "ab", "ts", listOf("c"), emptySet()), false)
    eq("signatuur: hex van 64 tekens", sig.length, 64)

    // --- stored
    val hashes = F.ACTIONS.associateWith { F.sha256("lijst $it") }
    val st = F.stored(sig, hashes, clean = true)
    eq("stored: alles compleet", st != null, true)
    eq("stored: schema", st?.schema, F.SCHEMA)
    eq("stored: niet schoon = niets bewaren", F.stored(sig, hashes, clean = false), null)
    eq("stored: een lijst mislukt (null) = niets bewaren", F.stored(sig, hashes + ("get_vod_streams" to null), true), null)
    eq("stored: lege hash = niets bewaren", F.stored(sig, hashes + ("get_series" to ""), true), null)
    eq("stored: lijst ontbreekt = niets bewaren", F.stored(sig, hashes - "get_live_streams", true), null)

    // --- encode / decode
    val text = F.encode(st!!)
    eq("decode(encode) = origineel", F.decode(text), st)
    eq("decode null", F.decode(null), null)
    eq("decode leeg", F.decode(""), null)
    eq("decode rommel", F.decode("rommel"), null)
    eq("decode ander schema", F.decode(text.replaceFirst("${F.SCHEMA}|", "${F.SCHEMA + 1}|")), null)
    eq("decode mist een lijst", F.decode(text.substringBeforeLast('\n')), null)
    eq("decode lege hash", F.decode(text.replace(F.ACTIONS.last() + "=" + hashes[F.ACTIONS.last()], F.ACTIONS.last() + "=")), null)
    eq("decode zonder =", F.decode(text + "\nkapot"), null)
    eq("prefKey kleine letters", F.prefKey("AbC-12"), "catfp225.abc-12")

    // --- unchanged
    fun un(prior: Build225Logic.Fingerprint.Stored? = st, h: Map<String, String?> = hashes, s: String = sig, cache: Boolean = true, force: Boolean = false) =
        F.unchanged(prior, h, s, cache, force)
    eq("alles gelijk = overslaan", un(), true)
    eq("handmatig vernieuwen negeert de controle", un(force = true), false)
    eq("geen bewaarde catalogus = niet overslaan", un(cache = false), false)
    eq("geen vorige import = niet overslaan", un(prior = null), false)
    eq("andere signatuur = niet overslaan", un(s = F.signature(100, "Other", "ts", cred, emptySet())), false)
    for (a in F.ACTIONS) {
        eq("een lijst veranderd ($a)", un(h = hashes + (a to F.sha256("anders"))), false)
        eq("een lijst mislukt ($a)", un(h = hashes + (a to null)), false)
        eq("een lijst leeg ($a)", un(h = hashes + (a to "")), false)
        eq("een lijst ontbreekt ($a)", un(h = hashes - a), false)
    }
    eq("ander schema bewaard", un(prior = st.copy(schema = F.SCHEMA + 1)), false)
    eq("extra lijst in nieuwe hashes is geen probleem", un(h = hashes + ("extra" to "x")), true)

    // --- publiceren
    eq("zelfde lijst: identiteit", P.sameList(listOf(1, 2), listOf(1, 2)), true)
    val l = listOf("a", "b", "c")
    eq("zelfde lijst: dezelfde instantie", P.sameList(l, l), true)
    eq("andere aantallen", P.sameList(listOf("a", "b"), listOf("a", "b", "c")), false)
    eq("zelfde aantal, ander item", P.sameList(listOf("a", "b", "c"), listOf("a", "x", "c")), false)
    eq("andere volgorde", P.sameList(listOf("a", "b"), listOf("b", "a")), false)
    eq("leeg = leeg", P.sameList(emptyList<String>(), emptyList()), true)

    eq("busy: Live TV", P.isBusy(P.LIVE_TAB, playing = false, multiview = false), true)
    eq("busy: speler", P.isBusy(0, playing = true, multiview = false), true)
    eq("busy: multiview", P.isBusy(2, playing = false, multiview = true), true)
    eq("niet busy: Home", P.isBusy(0, playing = false, multiview = false), false)
    eq("niet busy: Films", P.isBusy(2, playing = false, multiview = false), false)

    eq("gelijk = overslaan (niet busy)", P.decide(true, true, false, false), Build225Logic.Publish.Action.SKIP)
    eq("gelijk = overslaan (busy)", P.decide(true, true, false, true), Build225Logic.Publish.Action.SKIP)
    eq("andere lijst, niet busy = toepassen", P.decide(false, true, false, false), Build225Logic.Publish.Action.APPLY)
    eq("andere lijst, busy = wachten", P.decide(false, true, false, true), Build225Logic.Publish.Action.QUEUE)
    eq("alleen de gids anders, busy = wachten", P.decide(true, false, false, true), Build225Logic.Publish.Action.QUEUE)
    eq("alleen de gids anders, niet busy = toepassen", P.decide(true, false, false, false), Build225Logic.Publish.Action.APPLY)
    eq("nog niets op het scherm = toepassen, ook busy", P.decide(false, false, true, true), Build225Logic.Publish.Action.APPLY)
    eq("gelijk maar leeg staat er al: overslaan", P.decide(true, true, true, false), Build225Logic.Publish.Action.SKIP)

    eq("flush: niet meer busy", P.mayFlush(busy = false, backgrounded = false, queuedForMs = 0), true)
    eq("flush: nog busy, net gewacht", P.mayFlush(busy = true, backgrounded = false, queuedForMs = 1_000), false)
    eq("flush: nog busy, naar de achtergrond", P.mayFlush(busy = true, backgrounded = true, queuedForMs = 1_000), true)
    eq("flush: nog busy, 9 min 59 s", P.mayFlush(busy = true, backgrounded = false, queuedForMs = P.MAX_QUEUE_MS - 1), false)
    eq("flush: nog busy, 10 min", P.mayFlush(busy = true, backgrounded = false, queuedForMs = P.MAX_QUEUE_MS), true)
    eq("max wachttijd is 10 minuten", P.MAX_QUEUE_MS, 600_000L)

    // --- inlezen: parallel of na elkaar
    val mb = 1024L * 1024L
    val I = Build225Logic.Import
    eq("kleine server, grote heap = parallel", I.parallel(20 * mb, 512 * mb, false), true)
    eq("precies 1/8 van de heap = parallel", I.parallel(32 * mb, 256 * mb, false), true)
    eq("net boven 1/8 = na elkaar", I.parallel(32 * mb + 1, 256 * mb, false), false)
    eq("grote server (50 MB) op tv-heap 192 MB = na elkaar", I.parallel(50 * mb, 192 * mb, false), false)
    eq("weinig geheugen = altijd na elkaar", I.parallel(1 * mb, 512 * mb, true), false)
    eq("onbekende heap = na elkaar", I.parallel(1 * mb, 0, false), false)
    eq("negatieve grootte = na elkaar", I.parallel(-1, 512 * mb, false), false)
    eq("lege lijsten = parallel", I.parallel(0, 256 * mb, false), true)

    // --- apparaten met weinig geheugen
    val D = Build225Logic.Device
    eq("isLowRamDevice = weinig", D.isLow(true, 512), true)
    eq("heap 128 MB = weinig", D.isLow(false, 128), true)
    eq("heap 192 MB = weinig", D.isLow(false, 192), true)
    eq("heap 256 MB = normaal", D.isLow(false, 256), false)
    eq("heap 512 MB = normaal", D.isLow(false, 512), false)
    eq("onbekende heap (0) = normaal", D.isLow(false, 0), false)
    eq("voorbeeld later op weinig geheugen", D.previewDelayMs(true) > D.previewDelayMs(false), true)
    eq("voorbeeld standaard 1,2 s", D.previewDelayMs(false), 1_200L)
    eq("afbeeldingscache kleiner op weinig geheugen", D.imageCacheShare(true) < D.imageCacheShare(false), true)
    eq("afbeeldingscache standaard 20%", D.imageCacheShare(false), 0.20)
    eq("gids in geheugen: minder zenders op weinig geheugen", D.epgCacheSize(true) < D.epgCacheSize(false), true)
    eq("gids in geheugen standaard 400", D.epgCacheSize(false), 400)

    println(if (failures == 0) "Build 225: alle $checks controles geslaagd" else "Build 225: $failures van $checks controles mislukt")
    if (failures > 0) kotlin.system.exitProcess(1)
}
