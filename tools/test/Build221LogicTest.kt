package nl.lrvdlinden.bingr

// Build 221: Mijn lijst over server-ids heen, sync met Trakt (drie-weg), Home met Trakt. Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/AllServersLogic.kt app/src/main/java/nl/lrvdlinden/bingr/features/Build221Logic.kt \
//     tools/test/Build221LogicTest.kt -include-runtime -d /tmp/b221.jar && java -jar /tmp/b221.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build221LogicTest::$name") }
}

fun main() {
    val B = Build221Logic
    // MARK: 1. Mijn lijst over server-ids heen
    val movie = Build221Logic.Probe("srvA", "m100", 603, false, "NL | The Matrix (1999) 4K", 1999)
    eq("zelfde sleutel", B.matches(movie, Build221Logic.Entry("srvA|m100")), true)
    eq("server-id hoofdletterongevoelig", B.matches(movie, Build221Logic.Entry("SRVA|m100")), true)
    eq("Track-sleutel op andere server-id, zelfde TMDB-id", B.matches(movie, Build221Logic.Entry("zzz|tmdb-movie-603")), true)
    eq("TMDB-serie met hetzelfde nummer is een andere titel", B.matches(movie, Build221Logic.Entry("zzz|tmdb-tv-603")), false)
    eq("andere TMDB-titel", B.matches(movie, Build221Logic.Entry("zzz|tmdb-movie-604")), false)
    eq("andere server, bekende TMDB-id uit de meta", B.matches(movie, Build221Logic.Entry("srvB|x9", tmdb = 603, isShow = false)), true)
    eq("andere server, andere TMDB-id: geen titelmatch", B.matches(movie, Build221Logic.Entry("srvB|x9", tmdb = 999, isShow = false, title = "The Matrix", year = 1999)), false)
    eq("andere server op titel + jaar", B.matches(movie.copy(tmdb = null), Build221Logic.Entry("srvB|x9", isShow = false, title = "The Matrix", year = 1999)), true)
    eq("jaar een jaar verschil", B.matches(movie.copy(tmdb = null), Build221Logic.Entry("srvB|x9", isShow = false, title = "The Matrix", year = 2000)), true)
    eq("jaar twee jaar verschil", B.matches(movie.copy(tmdb = null), Build221Logic.Entry("srvB|x9", isShow = false, title = "The Matrix", year = 2001)), false)
    eq("film is geen serie", B.matches(movie.copy(tmdb = null), Build221Logic.Entry("srvB|x9", isShow = true, title = "The Matrix", year = 1999)), false)
    eq("andere titel", B.matches(movie.copy(tmdb = null), Build221Logic.Entry("srvB|x9", isShow = false, title = "The Matrix Reloaded", year = 2003)), false)
    eq("lege titel matcht nooit", B.matches(movie.copy(tmdb = null, title = "4K"), Build221Logic.Entry("srvB|x9", isShow = false, title = "4K")), false)
    eq("zonder jaar telt de titel", B.matches(movie.copy(tmdb = null, title = "The Matrix", year = null), Build221Logic.Entry("srvB|x9", isShow = false, title = "The Matrix", year = 1999)), true)
    val all = listOf(Build221Logic.Entry("srvA|m100"), Build221Logic.Entry("zzz|tmdb-movie-603"), Build221Logic.Entry("srvB|x9", tmdb = 603, isShow = false), Build221Logic.Entry("srvB|y1", tmdb = 1, isShow = false))
    eq("matching geeft alle schrijfwijzen", B.matching(movie, all), listOf("srvA|m100", "zzz|tmdb-movie-603", "srvB|x9"))
    eq("parseExternal film", B.parseExternal("tmdb-movie-12"), 12 to false)
    eq("parseExternal serie", B.parseExternal("tmdb-tv-7"), 7 to true)
    eq("parseExternal onzin", B.parseExternal("tmdb-x-7"), null)
    eq("parseExternal nul", B.parseExternal("tmdb-movie-0"), null)
    eq("ref", B.ref(5, true), "tmdb-tv-5")

    // MARK: 2. sync (drie-weg)
    val m1 = "tmdb-movie-1"; val m2 = "tmdb-movie-2"; val s3 = "tmdb-tv-3"; val m4 = "tmdb-movie-4"
    // eerste keer: samenvoegen, niets weg
    var p = B.plan(setOf(m1, m2), setOf(m2, s3), null)
    eq("eerste sync addLocal", p.addLocal, setOf(s3))
    eq("eerste sync addRemote", p.addRemote, setOf(m1))
    eq("eerste sync niets verwijderd", p.removeLocal + p.removeRemote, emptySet<String>())
    eq("eerste sync basis", p.base, setOf(m1, m2, s3))
    // toevoegen aan één kant
    p = B.plan(setOf(m1, m2, m4), setOf(m1, m2), setOf(m1, m2))
    eq("nieuw lokaal gaat naar Trakt", p.addRemote, setOf(m4))
    p = B.plan(setOf(m1, m2), setOf(m1, m2, s3), setOf(m1, m2))
    eq("nieuw bij Trakt/Track komt in Mijn lijst", p.addLocal, setOf(s3))
    // verwijderen aan één kant volgt
    p = B.plan(setOf(m1), setOf(m1, m2), setOf(m1, m2))
    eq("lokaal verwijderd gaat ook bij Trakt weg", p.removeRemote, setOf(m2))
    eq("en komt niet terug", p.addLocal, emptySet<String>())
    eq("basis zonder verwijderde", p.base, setOf(m1))
    p = B.plan(setOf(m1, m2), setOf(m1), setOf(m1, m2))
    eq("bij Trakt verwijderd gaat ook lokaal weg", p.removeLocal, setOf(m2))
    eq("en komt niet terug op Trakt", p.addRemote, emptySet<String>())
    // beide kanten verwijderd of gelijk
    p = B.plan(setOf(m1), setOf(m1), setOf(m1, m2))
    eq("beide weg: niets te doen", B.isIdle(p), true)
    eq("beide weg: basis", p.base, setOf(m1))
    // beide nieuw (hetzelfde) of verschillend: beide opnemen
    p = B.plan(setOf(m1, m4), setOf(m1, s3), setOf(m1))
    eq("beide nieuw: lokaal erbij", p.addLocal, setOf(s3))
    eq("beide nieuw: Trakt erbij", p.addRemote, setOf(m4))
    eq("beide nieuw: basis", p.base, setOf(m1, m4, s3))
    // veiligheid: lege Trakt-lijst wist Mijn lijst niet
    val six = (1..6).map { "tmdb-movie-$it" }.toSet()
    p = B.plan(six, emptySet(), six)
    eq("lege Trakt-lijst: lokaal niets verwijderd", p.removeLocal, emptySet<String>())
    eq("lege Trakt-lijst: alles weer naar Trakt", p.addRemote, six)
    p = B.plan(emptySet(), six, six)
    eq("lege Mijn lijst: Trakt niet gewist", p.removeRemote, emptySet<String>())
    eq("lege Mijn lijst: alles terug", p.addLocal, six)
    // kleine lijst: verwijderen mag wel
    p = B.plan(setOf(m1), setOf(m1, m2), setOf(m1, m2))
    eq("kleine lijst verwijderen", p.removeRemote, setOf(m2))
    // basis opslaan
    eq("basis roundtrip", B.decodeBase(B.encodeBase(setOf(m2, m1, s3))), setOf(m1, m2, s3))
    eq("basis leeg", B.decodeBase(""), emptySet<String>())
    eq("basis ontbreekt", B.decodeBase(null), null)
    eq("basis negeert rommel", B.decodeBase("tmdb-movie-1,onzin,tmdb-tv-2"), setOf("tmdb-movie-1", "tmdb-tv-2"))

    // MARK: 3. Home met Trakt
    eq("useTrakt hoofdaccount", B.useTrakt(true, true), true)
    eq("useTrakt kinderprofiel", B.useTrakt(true, false), false)
    eq("useTrakt niet gekoppeld", B.useTrakt(false, true), false)
    eq("Voor jou uit Trakt met genoeg treffers", B.forYouFromTrakt(true, 5), true)
    eq("Voor jou eigen logica bij te weinig", B.forYouFromTrakt(true, 4), false)
    eq("Voor jou eigen logica zonder koppeling", B.forYouFromTrakt(false, 40), false)
    eq("interleave films eerst", B.interleave(listOf("m1", "m2", "m3"), listOf("s1", "s2")), listOf("m1", "s1", "m2", "s2", "m3"))
    eq("interleave series eerst", B.interleave(listOf("m1"), listOf("s1", "s2"), moviesFirst = false), listOf("s1", "m1", "s2"))
    eq("interleave zonder dubbelen", B.interleave(listOf("a", "a"), listOf("a", "b")), listOf("a", "b"))
    eq("Populair zichtbaar", B.showPopular(true, 4), true)
    eq("Populair weg onder 4", B.showPopular(true, 3), false)
    eq("Populair weg zonder koppeling", B.showPopular(false, 3), false)
    eq("Populair weg zonder titels", B.showPopular(true, 0), false)
    eq("vers", B.fresh(1_000, 1_000 + B.TRAKT_LISTS_TTL_MS), true)
    eq("verlopen", B.fresh(1_000, 1_001 + B.TRAKT_LISTS_TTL_MS), false)
    eq("nooit geladen", B.fresh(0, 5), false)

    println(if (failures == 0) "Build221LogicTest: alle $checks controles goed" else "Build221LogicTest: $failures van $checks fout")
    if (failures > 0) kotlin.system.exitProcess(1)
}
