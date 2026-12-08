package nl.lrvdlinden.bingr

// Build 224: serverlijst in het profielmenu (Build224Logic.kt). Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build224Logic.kt tools/test/Build224LogicTest.kt -include-runtime -d /tmp/b224.jar
//   java -jar /tmp/b224.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build224LogicTest::$name") }
}

fun main() {
    val L = Build224Logic

    // alleen bij 2 of meer servers
    eq("0 servers", L.showsList(0), false)
    eq("1 server", L.showsList(1), false)
    eq("2 servers", L.showsList(2), true)
    eq("5 servers", L.showsList(5), true)
    eq("1 server geeft geen regels", L.entries(listOf("a" to "Een"), "a"), emptyList<Build224Logic.Entry>())
    eq("0 servers geeft geen regels", L.entries(emptyList(), null), emptyList<Build224Logic.Entry>())

    // volgorde en vinkje
    val two = listOf("a" to "Xtream thuis", "b" to "Plex")
    eq("2 regels, a actief", L.entries(two, "a"), listOf(Build224Logic.Entry("a", "Xtream thuis", true), Build224Logic.Entry("b", "Plex", false)))
    eq("2 regels, b actief", L.entries(two, "b").map { it.active }, listOf(false, true))
    eq("volgorde blijft", L.entries(listOf("z" to "Z", "m" to "M", "a" to "A"), "m").map { it.id }, listOf("z", "m", "a"))

    // geen of onbekend actief id: geen vinkje
    eq("null actief", L.entries(two, null).map { it.active }, listOf(false, false))
    eq("onbekend actief", L.entries(two, "x").map { it.active }, listOf(false, false))

    // dubbel id: maar één vinkje
    eq("dubbel id één vinkje", L.entries(listOf("a" to "Een", "a" to "Twee"), "a").map { it.active }, listOf(true, false))

    // lege naam krijgt de terugvaltekst, spaties weg
    eq("lege naam", L.entries(listOf("a" to "  ", "b" to "M3U"), "b", "Server").map { it.title }, listOf("Server", "M3U"))
    eq("naam getrimd", L.entries(listOf("a" to " Jellyfin ", "b" to "Emby"), "a").first().title, "Jellyfin")

    // wisselen
    val known = listOf("a", "b", "c")
    eq("tik op andere", L.shouldSwitch("b", "a", known), true)
    eq("tik op actieve", L.shouldSwitch("a", "a", known), false)
    eq("tik op onbekende", L.shouldSwitch("x", "a", known), false)
    eq("geen actieve", L.shouldSwitch("b", null, known), true)

    println(if (failures == 0) "OK: $checks controles geslaagd" else "$failures van $checks controles mislukt")
    if (failures > 0) System.exit(1)
}
