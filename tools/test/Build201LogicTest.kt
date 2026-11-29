package nl.lrvdlinden.bingr

// Build 201: toegangscontrole faalt dicht (TTL, einddatum, stream_start) en de update-popup (Build201Logic.kt). Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build201Logic.kt tools/test/Build201LogicTest.kt -include-runtime -d /tmp/b201.jar
//   java -jar /tmp/b201.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build201LogicTest::$name") }
}

fun main() {
    val L = Build201Logic
    val D = Build201Logic.DAY_MS
    val t0 = 1_800_000_000_000L

    // TTL: gratis/proef 7 dagen, betaald 30
    eq("ttl gratis", L.ttl(false), 7 * D)
    eq("ttl betaald", L.ttl(true), 30 * D)
    eq("gratis is niet betaald", L.isPaid("free", null), false)
    eq("onbekend plan is niet betaald", L.isPaid(null, null), false)
    eq("lifetime is betaald", L.isPaid("lifetime", "lifetime"), true)
    eq("abonnement is betaald", L.isPaid("lifetime", "active"), true)
    eq("oude server zonder status is betaald", L.isPaid("Lifetime", null), true)
    eq("proef is niet betaald", L.isPaid("lifetime", "trialing"), false)

    // einddatum
    eq("gratis: existing_from", L.bound("free", null, null, null, t0 + 3 * D), t0 + 3 * D)
    eq("gratis zonder existing_from", L.bound("free", null, null, null, null), null)
    eq("gratis negeert expires_at", L.bound("free", "expired", t0 + D, null, null), null)
    eq("lifetime: geen einddatum", L.bound("lifetime", "lifetime", t0 + D, null, null), null)
    eq("abonnement: expires_at", L.bound("lifetime", "active", t0 + 10 * D, null, null), t0 + 10 * D)
    eq("abonnement zonder expires_at", L.bound("lifetime", "active", null, null, null), null)
    eq("proef: vroegste van expires_at en trial_until", L.bound("lifetime", "trialing", t0 + 5 * D, t0 + 3 * D, null), t0 + 3 * D)
    eq("opgezegd abonnement", L.bound("lifetime", "canceled", t0 + 2 * D, null, null), t0 + 2 * D)

    // geldigheid
    eq("validUntil gratis", L.validUntil(t0, false, null), t0 + 7 * D)
    eq("validUntil betaald", L.validUntil(t0, true, null), t0 + 30 * D)
    eq("validUntil nooit voorbij einddatum", L.validUntil(t0, true, t0 + 2 * D), t0 + 2 * D)
    eq("validUntil einddatum na TTL telt niet", L.validUntil(t0, false, t0 + 20 * D), t0 + 7 * D)
    val g = L.validUntil(t0, false, null)
    eq("vers", L.cacheValid(t0, t0, g), true)
    eq("net binnen TTL", L.cacheValid(t0 + 7 * D - 1, t0, g), true)
    eq("precies op de TTL", L.cacheValid(t0 + 7 * D, t0, g), false)
    eq("na de TTL", L.cacheValid(t0 + 8 * D, t0, g), false)
    eq("betaald na 8 dagen nog geldig", L.cacheValid(t0 + 8 * D, t0, L.validUntil(t0, true, null)), true)
    eq("betaald na 31 dagen niet meer", L.cacheValid(t0 + 31 * D, t0, L.validUntil(t0, true, null)), false)
    eq("gratis recht na existing_from", L.cacheValid(t0 + 3 * D, t0, L.validUntil(t0, false, t0 + 2 * D)), false)
    eq("abonnement na expires_at", L.cacheValid(t0 + 11 * D, t0, L.validUntil(t0, true, t0 + 10 * D)), false)
    eq("nooit antwoord", L.cacheValid(t0, null, null), false)
    eq("geen einde bekend", L.cacheValid(t0, t0, null), false)
    eq("klok teruggezet", L.cacheValid(t0 - 2 * D, t0, g), false)
    eq("kleine klokafwijking", L.cacheValid(t0 - 60_000L, t0, g), true)

    // scherm Verbinding vereist
    eq("geldig recht: geen scherm", L.connectRequired(true, true, true, true), false)
    eq("verlopen en geen antwoord", L.connectRequired(true, true, false, true), true)
    eq("nooit antwoord gehad, laatste poging mislukt", L.connectRequired(true, true, false, true), true)
    eq("ophalen loopt nog: geen scherm", L.connectRequired(true, true, false, false), false)
    eq("niet ingelogd", L.connectRequired(false, true, false, true), false)
    eq("zonder Supabase-configuratie", L.connectRequired(true, false, false, true), false)

    // stream_start zonder antwoord
    eq("stream: geldig recht speelt door", L.streamFailureAllowed(true, true, true), true)
    eq("stream: verlopen recht niet", L.streamFailureAllowed(true, true, false), false)
    eq("stream: nooit antwoord niet", L.streamFailureAllowed(true, true, false), false)
    eq("stream: zonder configuratie", L.streamFailureAllowed(true, false, false), true)
    eq("stream: niet ingelogd", L.streamFailureAllowed(false, true, false), true)

    // update-popup
    val U = Build201Logic.Update
    eq("update: verplicht", U.interpret(200, true, true, 205, "https://x.nl/a"), Build201Logic.Update.Result(true, 205, "https://x.nl/a"))
    eq("update: niet verplicht", U.interpret(200, true, false, null, null), Build201Logic.Update.Result(false, null, null))
    eq("update: 500 = geen popup", U.interpret(500, true, true, 205, null), null)
    eq("update: 404", U.interpret(404, null, null, null, null), null)
    eq("update: ok false", U.interpret(200, false, true, 205, null), null)
    eq("update: ongeldige JSON (alles null)", U.interpret(200, null, null, null, null), null)
    eq("update: required ontbreekt", U.interpret(200, true, null, 205, null), null)
    eq("update: min_build 0 telt niet", U.interpret(200, true, true, 0, null)?.minBuild, null)
    eq("mustUpdate onder min_build", U.mustUpdate(Build201Logic.Update.Result(true, 205, null), 201), true)
    eq("mustUpdate op min_build", U.mustUpdate(Build201Logic.Update.Result(true, 201, null), 201), false)
    eq("mustUpdate zonder min_build", U.mustUpdate(Build201Logic.Update.Result(true, null, null), 201), true)
    eq("mustUpdate niet verplicht", U.mustUpdate(Build201Logic.Update.Result(false, 300, null), 201), false)
    eq("mustUpdate zonder antwoord", U.mustUpdate(null, 201), false)
    eq("url: standaard", U.downloadUrl(null), "https://bingr.online/apk")
    eq("url: https", U.downloadUrl(" https://bingr.online/apk/x "), "https://bingr.online/apk/x")
    eq("url: http geweigerd", U.downloadUrl("http://x.nl"), "https://bingr.online/apk")
    eq("url: javascript geweigerd", U.downloadUrl("javascript:alert(1)"), "https://bingr.online/apk")
    eq("url: witruimte geweigerd", U.downloadUrl("https://a b"), "https://bingr.online/apk")
    eq("url: leeg", U.downloadUrl("https://"), "https://bingr.online/apk")
    eq("due: eerste keer", U.due(t0, null), true)
    eq("due: binnen een uur", U.due(t0 + 59 * 60_000L, t0), false)
    eq("due: na een uur", U.due(t0 + 60 * 60_000L, t0), true)
    eq("due: klok teruggezet", U.due(t0 - 1, t0), true)

    println("build201: $checks controles, $failures fout(en)")
    if (failures > 0) kotlin.system.exitProcess(1)
}
