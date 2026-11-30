package nl.lrvdlinden.bingr

// Build 206: beoordelingen van Trakt (parsing, null, cache, 429). Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/TraktRatingsLogic.kt tools/test/TraktRatingsLogicTest.kt \
//     -include-runtime -d /tmp/trakt-ratings.jar && java -jar /tmp/trakt-ratings.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=TraktRatingsLogicTest::$name") }
}

fun main() {
    val R = TraktRatingsLogic
    // paden
    eq("film", R.path("movie", "tt1160419"), "/movies/tt1160419/ratings")
    eq("serie", R.path("show", "tt0944947"), "/shows/tt0944947/ratings")
    eq("seizoen", R.path("show", "tt0944947", 2), "/shows/tt0944947/seasons/2/ratings")
    eq("aflevering", R.path("show", "tt0944947", 2, 5), "/shows/tt0944947/seasons/2/episodes/5/ratings")
    eq("slug", R.path("show", "breaking-bad"), "/shows/breaking-bad/ratings")
    eq("geen id", R.path("movie", null), null)
    eq("leeg id", R.path("movie", "  "), null)
    eq("pad-injectie", R.path("movie", "tt1/../x"), null)

    // volledig antwoord (extended=all, onder `ratings`)
    val dist = mapOf("1" to 10.0, "2" to 0.0, "3" to 5.0, "4" to 0.0, "5" to 0.0, "6" to 0.0, "7" to 20.0, "8" to 40.0, "9" to 80.0, "10" to 100.0)
    val full = mapOf("ratings" to mapOf(
        "trakt" to mapOf("rating" to 8.4567, "votes" to 12345.0, "distribution" to dist),
        "tmdb" to mapOf("rating" to 8.1, "votes" to 900.0),
        "imdb" to mapOf("rating" to 8.2, "votes" to 5000.0),
        "metascore" to mapOf("rating" to 75.0),
        "rotten_tomatoes" to mapOf("rating" to 91.0, "votes" to 300.0, "type" to "critic"),
        "myanimelist" to null))
    val p = R.parse(full)
    eq("trakt score 1 decimaal", p.trakt?.text, "8.5")
    eq("trakt stemmen", p.trakt?.votes, 12345)
    eq("trakt verdeling", p.trakt?.distribution, listOf(10, 0, 5, 0, 0, 0, 20, 40, 80, 100))
    eq("bronnen en volgorde", p.others.map { it.source }, listOf("TMDB", "IMDb", "Metascore", "Rotten Tomatoes"))
    eq("tmdb", p.others[0].text, "8.1")
    eq("metascore", p.others[2].text, "75")
    eq("rotten tomatoes", p.others[3].text, "91%")
    eq("myanimelist null: verborgen", p.others.any { it.source == "MyAnimeList" }, false)
    // MyAnimeList alleen als aanwezig
    eq("myanimelist aanwezig", R.parse(mapOf("myanimelist" to mapOf("rating" to 7.9))).others.map { it.source + " " + it.text }, listOf("MyAnimeList 7.9"))
    // waarden op het hoogste niveau, getallen zonder object
    val flat = R.parse(mapOf("trakt" to mapOf("rating" to 7.0, "votes" to 10.0), "imdb" to 6.5, "rotten_tomatoes" to 82.0, "metacritic" to 0.0))
    eq("plat: imdb", flat.others.map { it.source + " " + it.text }, listOf("IMDb 6.5", "Rotten Tomatoes 82%"))
    eq("onder external", R.parse(mapOf("external" to mapOf("tmdb" to 7.7))).others.map { it.text }, listOf("7.7"))
    eq("buiten bereik", R.parse(mapOf("imdb" to 81.0, "metascore" to 250.0)).isEmpty, true)
    // echte respons van Trakt (shows/nocturne/ratings?extended=all): alles bovenaan, links en state genegeerd
    val real = R.parse(mapOf(
        "trakt" to mapOf("rating" to 8.48202, "votes" to 751.0, "distribution" to mapOf("1" to 1.0, "10" to 302.0)),
        "tmdb" to mapOf("rating" to 7.644, "votes" to 73.0, "link" to "https://www.themoviedb.org/tv/292741"),
        "imdb" to mapOf("rating" to 7.4, "votes" to 5958.0, "link" to "https://www.imdb.com/title/tt0"),
        "metascore" to mapOf("link" to "https://x", "rating" to 70.0),
        "rotten_tomatoes" to mapOf("link" to "https://x", "rating" to 84.0, "state" to "fresh", "user_rating" to 60.0, "user_state" to "upright"),
        "mal" to mapOf("rating" to null, "votes" to 0.0, "link" to null)))
    eq("echt: trakt", real.trakt?.text, "8.5"); eq("echt: stemmen", real.trakt?.votes, 751)
    eq("echt: bronnen", real.others.map { it.source + " " + it.text }, listOf("TMDB 7.6", "IMDb 7.4", "Metascore 70", "Rotten Tomatoes 84%"))
    eq("echt: tmdb stemmen", real.others[0].votes, 73)
    eq("echt: metascore zonder stemmen", real.others[2].votes, null)
    eq("echt: RT publiek", real.others[3].audience, "60%")
    eq("echt: mal null verborgen", real.others.any { it.source == "MyAnimeList" }, false)
    eq("RT alleen publiek", R.parse(mapOf("rotten_tomatoes" to mapOf("rating" to null, "user_rating" to 55.0))).others.map { it.audience }, listOf("55%"))
    // klassiek antwoord zonder extended
    val classic = R.parse(mapOf("rating" to 8.0, "votes" to 50.0, "distribution" to dist))
    eq("klassiek: trakt", classic.trakt?.text, "8.0"); eq("klassiek: geen andere", classic.others.isEmpty(), true)
    // null, 0, rommel: verborgen, nooit een fout
    eq("null", R.parse(null).isEmpty, true)
    eq("lege map", R.parse(emptyMap<String, Any?>()).isEmpty, true)
    eq("rommel", R.parse("tekst").isEmpty, true)
    eq("lijst", R.parse(listOf(1, 2)).isEmpty, true)
    eq("alles 0", R.parse(mapOf("trakt" to mapOf("rating" to 0.0, "votes" to 0.0), "imdb" to 0.0, "tmdb" to null)).isEmpty, true)
    eq("tekstgetal", R.parse(mapOf("imdb" to "7.4")).others.map { it.text }, listOf("7.4"))
    eq("stemmen 0 verborgen", R.parse(mapOf("trakt" to mapOf("rating" to 5.0, "votes" to 0.0))).trakt?.votes, null)
    eq("verdeling leeg", R.parse(mapOf("trakt" to mapOf("rating" to 5.0, "distribution" to mapOf("1" to 0.0)))).trakt?.distribution, null)
    // staafdiagram
    eq("bars", R.bars(listOf(10, 0, 5, 0, 0, 0, 20, 40, 80, 100)).last(), 1f)
    eq("bars leeg", R.bars(null), emptyList<Float>())
    eq("bars nullen", R.bars(List(10) { 0 }), emptyList<Float>())
    eq("stemmen kort", listOf(R.votesText(999), R.votesText(1234), R.votesText(25000), R.votesText(1_500_000)), listOf("999", "1.2K", "25K", "1.5M"))

    // cache en 429
    val t0 = 1_000_000L
    eq("cache vers", R.fresh(t0, t0 + 11 * 3_600_000L), true)
    eq("cache verlopen", R.fresh(t0, t0 + 12 * 3_600_000L), false)
    eq("cache uit de toekomst", R.fresh(t0, t0 - 1), false)
    eq("cache: iets gevonden", R.cacheValid(t0, true, t0 + 11 * 3_600_000L), true)
    eq("cache: niets, na 30 min", R.cacheValid(t0, false, t0 + 1_800_000L), true)
    eq("cache: niets, na 2 uur", R.cacheValid(t0, false, t0 + 7_200_000L), false)
    eq("limiet: ruim", R.allowRequest(List(449) { t0 }, t0 + 1000), true)
    eq("limiet: vol", R.allowRequest(List(450) { t0 }, t0 + 1000), false)
    eq("limiet: venster voorbij", R.allowRequest(List(450) { t0 }, t0 + 301_000), true)
    eq("prune", R.prune(listOf(t0, t0 + 400_000), t0 + 400_000), listOf(t0 + 400_000))
    val shownE = R.parse(full).others
    eq("niet dubbel met MDBList", R.dropShown(shownE, listOf("imdb", "tomatoes", "metacritic", "tmdb")).map { it.source }, emptyList<String>())
    eq("publiek van RT is iets anders", R.dropShown(shownE, listOf("tomatoesaudience")).size, 4)
    eq("deels dubbel", R.dropShown(shownE, listOf("imdb")).map { it.source }, listOf("TMDB", "Metascore", "Rotten Tomatoes"))
    eq("429 met Retry-After", R.retryWaitMs(120), 120_000L)
    eq("429 zonder Retry-After", R.retryWaitMs(null), 60_000L)
    eq("429 te lang", R.retryWaitMs(999_999), 3_600_000L)
    eq("429 nul", R.retryWaitMs(0), 60_000L)

    println("TraktRatingsLogicTest: $checks controles, $failures fout(en)")
    if (failures > 0) System.exit(1)
}
