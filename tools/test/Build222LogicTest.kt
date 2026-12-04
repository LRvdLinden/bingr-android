package nl.lrvdlinden.bingr

import nl.lrvdlinden.bingr.Build222Logic.Failure as F

// Build 222/223: foutcode, "server bereikt" en coulance voor een nieuw account (Build222Logic.kt). Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build222Logic.kt tools/test/Build222LogicTest.kt -include-runtime -d /tmp/b222.jar
//   java -jar /tmp/b222.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build222LogicTest::$name") }
}

fun main() {
    val L = Build222Logic
    val t0 = 1_800_000_000_000L
    val min = 60_000L

    // foutcode
    eq("code net", L.code(F.Network), "net · entitlements")
    eq("code 503", L.code(F.Status(503)), "503 · entitlements")
    eq("code 401", L.code(F.Status(401)), "401 · entitlements")
    eq("code noplan", L.code(F.NoPlan), "noplan · entitlements")
    eq("code ban", L.code(F.Banned), "ban · entitlements")
    eq("code andere bron", L.code(F.Status(500), "stream_start"), "500 · stream_start")

    // server bereikt: alles behalve geen antwoord
    eq("netwerk = niet bereikt", L.serverReached(F.Network), false)
    eq("503 = bereikt", L.serverReached(F.Status(503)), true)
    eq("401 = bereikt", L.serverReached(F.Status(401)), true)
    eq("noplan = bereikt", L.serverReached(F.NoPlan), true)
    eq("ban = bereikt", L.serverReached(F.Banned), true)

    // coulance alleen bij onbekende serverkant
    eq("coulance 500", L.grantsGrace(F.Status(500)), true)
    eq("coulance 502", L.grantsGrace(F.Status(502)), true)
    eq("coulance 503", L.grantsGrace(F.Status(503)), true)
    eq("coulance 599", L.grantsGrace(F.Status(599)), true)
    eq("coulance 429", L.grantsGrace(F.Status(429)), true)
    eq("coulance noplan", L.grantsGrace(F.NoPlan), true)
    eq("geen coulance offline", L.grantsGrace(F.Network), false)
    eq("geen coulance 401", L.grantsGrace(F.Status(401)), false)
    eq("geen coulance 403", L.grantsGrace(F.Status(403)), false)
    eq("geen coulance 404", L.grantsGrace(F.Status(404)), false)
    eq("geen coulance 400", L.grantsGrace(F.Status(400)), false)
    eq("geen coulance 600", L.grantsGrace(F.Status(600)), false)
    eq("geen coulance ban", L.grantsGrace(F.Banned), false)

    // duur
    eq("duur 20 min", L.NEW_ACCOUNT_GRACE_MS, 20 * min)
    eq("actief na 1 min", L.graceActive(t0, t0 + min, false, F.Status(503)), true)
    eq("actief na 19 min", L.graceActive(t0, t0 + 19 * min, false, F.Status(503)), true)
    eq("niet actief na 20 min", L.graceActive(t0, t0 + 20 * min, false, F.Status(503)), false)
    eq("niet actief na 2 uur", L.graceActive(t0, t0 + 120 * min, false, F.NoPlan), false)
    eq("niet actief met geldig recht", L.graceActive(t0, t0 + min, true, F.Status(503)), false)
    eq("niet actief zonder begintijd", L.graceActive(null, t0, false, F.Status(503)), false)
    eq("niet actief zonder fout", L.graceActive(t0, t0 + min, false, null), false)
    eq("niet actief offline", L.graceActive(t0, t0 + min, false, F.Network), false)
    eq("niet actief bij 403", L.graceActive(t0, t0 + min, false, F.Status(403)), false)
    eq("niet actief bij ban", L.graceActive(t0, t0 + min, false, F.Banned), false)
    eq("niet actief als de klok achterloopt", L.graceActive(t0, t0 - min, false, F.Status(503)), false)
    // een nieuwe fout na de coulance verlengt haar niet: begintijd blijft die van de eerste fout
    eq("na verlopen blijft het dicht", L.graceActive(t0, t0 + 25 * min, false, F.Status(503)), false)

    // herhaling: 15 s, 30 s, 60 s, 2 min, daarna 4 min
    eq("herhaling 0", L.retryDelayMs(0), 15_000L)
    eq("herhaling 1", L.retryDelayMs(1), 30_000L)
    eq("herhaling 2", L.retryDelayMs(2), 60_000L)
    eq("herhaling 3", L.retryDelayMs(3), 120_000L)
    eq("herhaling 4", L.retryDelayMs(4), 240_000L)
    eq("herhaling 9", L.retryDelayMs(9), 240_000L)
    eq("herhaling negatief", L.retryDelayMs(-3), 15_000L)

    // samen met build 201: de coulance zet het scherm uit, offline blijft vereist
    eq("201 zonder coulance: vereist", Build201Logic.connectRequired(true, true, false, true), true)

    println("Build222LogicTest: $checks controles, $failures fouten")
    if (failures > 0) kotlin.system.exitProcess(1)
}
