package nl.lrvdlinden.bingr

// Build 199: "Nieuwe aflevering" en Mijn lijst spelen altijd af via de eigen server (Build199Logic.kt). Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build199Logic.kt tools/test/Build199LogicTest.kt -include-runtime -d /tmp/b199.jar
//   java -jar /tmp/b199.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build199LogicTest::$name") }
}

private data class E(val id: String, val s: Int, val n: Int)

fun main() {
    val B = Build199Logic
    // route
    eq("serie en aflevering: afspelen", B.route(true, true, false), Build199Logic.Route.PLAY)
    eq("geen aflevering: seriepagina", B.route(true, false, false), Build199Logic.Route.OPEN)
    eq("geen serie: seriepagina", B.route(false, true, false), Build199Logic.Route.OPEN)
    eq("leeftijdsgrens: seriepagina (classificatie)", B.route(true, true, true), Build199Logic.Route.OPEN)
    eq("niets: seriepagina, nooit stil niets", B.route(false, false, false), Build199Logic.Route.OPEN)
    // aflevering zoeken
    val eps = listOf(E("a", 1, 1), E("b", 1, 2), E("c", 2, 1), E("d", 2, 1))
    eq("zoek op seizoen en nummer", B.find(eps, 2, 1, { it.s }, { it.n })?.id, "c")
    eq("andere server, ander id: toch gevonden op S/E", B.find(listOf(E("x9", 1, 2)), 1, 2, { it.s }, { it.n })?.id, "x9")
    eq("niet gevonden", B.find(eps, 3, 1, { it.s }, { it.n }), null)
    eq("lege lijst", B.find(emptyList<E>(), 1, 1, { it.s }, { it.n }), null)
    // laden
    eq("stub van andere server laden", B.needsLoad(false, true, false), true)
    eq("al geladen", B.needsLoad(false, true, true), false)
    eq("actieve server", B.needsLoad(true, true, false), false)
    eq("geen stub", B.needsLoad(false, false, false), false)

    println("Build 199: $checks controles, $failures fout")
    if (failures > 0) System.exit(1)
}
