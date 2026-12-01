package nl.lrvdlinden.bingr

// Build 211: top 10 covers voor splash en inlogscherm (SplashCovers211Logic.kt). Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/SplashCovers211Logic.kt tools/test/SplashCovers211LogicTest.kt -include-runtime -d /tmp/s211.jar
//   java -jar /tmp/s211.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=SplashCovers211LogicTest::$name") }
}

fun main() {
    val L = SplashCovers211Logic
    fun p(n: Int) = "https://image.tmdb.org/t/p/w500/abc$n.jpg"
    eq("geldige poster", L.validPoster(p(1)), true)
    eq("http geweigerd", L.validPoster("http://image.tmdb.org/t/p/w500/a.jpg"), false)
    eq("andere host geweigerd", L.validPoster("https://evil.example/t/p/a.jpg"), false)
    eq("null geweigerd", L.validPoster(null), false)
    eq("spatie geweigerd", L.validPoster("https://image.tmdb.org/a b.jpg"), false)

    val m = (1..10).map { p(it) }; val t = (11..20).map { p(it) }
    val all = L.merge(m, t)
    eq("20 covers", all.size, 20)
    eq("afwisselend film/serie", all.take(4), listOf(p(1), p(11), p(2), p(12)))
    eq("maximaal 10 per soort", L.merge((1..15).map { p(it) }, emptyList()).size, 10)
    eq("dubbele eruit", L.merge(listOf(p(1), p(1), p(2)), (11..14).map { p(it) }).size, 6)
    eq("ongeldige eruit", L.merge(listOf("http://x", null, p(1)), listOf(p(11), p(12), p(13), p(14), p(15))).size, 6)
    eq("te weinig = leeg", L.merge(listOf(p(1), p(2)), listOf(p(11))), emptyList<String>())

    val now = 1_800_000_000_000L
    eq("geen lijst = verversen", L.due(false, now, now), true)
    eq("vers = niet", L.due(true, now - 1000, now), false)
    eq("ouder dan 24 uur", L.due(true, now - 25 * 3600_000, now), true)
    eq("klok terug", L.due(true, now + 5000, now), true)
    eq("nooit opgehaald", L.due(true, 0, now), true)

    println("splash-covers 211: $checks controles, $failures fouten")
    if (failures > 0) System.exit(1)
}
