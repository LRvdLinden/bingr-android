package nl.lrvdlinden.bingr

import java.io.File

// Build 197: geen emoji meer (Build197Logic.kt). Draaien zonder Android, vanuit de map van de repo:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build197Logic.kt tools/test/Build197LogicTest.kt -include-runtime -d /tmp/b197.jar
//   java -jar /tmp/b197.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build197LogicTest::$name") }
}

private fun cp(vararg c: Int): String = String(c, 0, c.size)

fun main() {
    val A = Build197Logic.Avatar
    eq("24 pictogrammen", A.keys.size, 24)
    eq("sleutels uniek", A.keys.toSet().size, A.keys.size)
    eq("sleutel blijft", A.canonical("film"), "film")
    eq("kidNN blijft", A.canonical("kid07"), "kid07")
    eq("leeg wordt tv", A.canonical(""), "tv")
    eq("onbekend wordt tv", A.canonical("xyz"), "tv")
    eq("oude emoji tv", A.canonical(cp(0x1F4FA)), "tv")
    eq("oude emoji hart met variatiekeuze", A.canonical(cp(0x2764, 0xFE0F)), "heart")
    eq("oude emoji beker", A.canonical(cp(0x1F3C6)), "crown")
    eq("oude emoji ster", A.canonical(cp(0x2B50)), "star")
    eq("oude emoji paraplu met variatiekeuze", A.canonical(cp(0x2602, 0xFE0F)), "umbrella")
    eq("oud teken is legacy", A.isLegacy(cp(0x1F680)), true)
    eq("sleutel is geen legacy", A.isLegacy("hare"), false)
    // elk van de 24 vroegere emoji van de kiezer komt op een sleutel uit
    val old = listOf(0x1F4FA, 0x1F310, 0x26BD, 0x1F451, 0x1F525, 0x1F3AC, 0x1F37F, 0x2B50, 0x1F3AE, 0x1F319, 0x26A1, 0x2764, 0x1F3B5,
        0x1F3C6, 0x1F430, 0x1F981, 0x1F680, 0x1F308, 0x1F3AD, 0x1F9F8, 0x1F984, 0x1F43C, 0x2615, 0x1F3A7)
    eq("alle oude emoji omgezet", old.all { A.canonical(cp(it)) in A.keys }, true)
    eq("oude emoji omgezet zonder terugval", old.count { A.canonical(cp(it)) == "tv" }, 1)


    // programma-afbeelding en tegelkleur
    val I = Build197Logic.Images
    eq("afbeelding https", I.clean(" https://x.nl/a.jpg "), "https://x.nl/a.jpg")
    eq("afbeelding http", I.clean("http://x.nl/a.jpg"), "http://x.nl/a.jpg")
    eq("afbeelding data", I.clean("data:image/png;base64,AAAA"), null)
    eq("afbeelding leeg", I.clean("  "), null)
    eq("afbeelding null", I.clean(null), null)
    eq("afbeelding spatie", I.clean("https://x.nl/a b.jpg"), null)
    val T = Build197Logic.Tile
    eq("tint stabiel", T.tint("NPO 1"), T.tint(" npo 1 "))
    val tints = listOf("NPO 1", "NPO 2", "RTL 4", "SBS6", "Veronica", "Net5", "Discovery", "Eurosport", "Ziggo Sport", "Comedy Central").map { T.tint(it) }.toSet()
    eq("tinten verschillen", tints.size >= 7, true)
    eq("tint donker", listOf("A", "BBC", "CNN", "Q").all { n -> val c = T.tint(n); maxOf((c shr 16) and 255, (c shr 8) and 255, c and 255) <= 70 }, true)
    eq("tint ondoorzichtig", (T.tint("X") ushr 24), 255)
    eq("dag voor vandaag", Build197Logic.Days.isPast(-1), true)
    eq("vandaag niet voorbij", Build197Logic.Days.isPast(0), false)

    val E = Build197Logic::hasEmoji
    eq("gewone tekst", E("Bingr: Terugkijken, 12 van 24 · A–Z « » •"), false)
    eq("menupad met pijl mag", E("Mijn Bingr → PIN code"), false)
    eq("emoji", E("Hallo " + cp(0x1F4FA)), true)
    eq("vlag-indicatoren", E(cp(0x1F1F3, 0x1F1F1)), true)
    eq("ster", E(cp(0x2605) + " 8,1"), true)
    eq("vinkje", E("Klaar " + cp(0x2713)), true)
    eq("terugspoelen", E(cp(0x23EA)), true)
    eq("afspeeldriehoek", E(cp(0x25B6)), true)
    eq("stip", E(cp(0x25CF)), true)
    eq("variatiekeuze", E("a" + cp(0xFE0F)), true)
    eq("wistoets", E(cp(0x232B)), true)

    // de bron zelf: geen emoji-tekens in app-zichtbare teksten (regels met 'emoji-ok' zijn uitgezonderd)
    val root = File("app/src/main")
    if (root.isDirectory) {
        var scanned = 0
        val bad = ArrayList<String>()
        root.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "xml", "json", "js", "html") }.forEach { f ->
            scanned++
            f.readLines().forEachIndexed { i, l -> if ("emoji-ok" !in l && E(l)) bad.add("${f.path}:${i + 1}") }
        }
        eq("bronbestanden gelezen", scanned > 100, true)
        eq("geen emoji in de bron " + bad.take(5), bad.size, 0)
    } else println("(bronmap niet gevonden: bronscan overgeslagen)")

    println("$checks controles, $failures fout(en)")
    if (failures > 0) kotlin.system.exitProcess(1)
}
