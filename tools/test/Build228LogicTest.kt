package nl.lrvdlinden.bingr

// Build 228: BingrTV-series met afleveringen en zenders (Build228Logic.kt, met Build226Logic.kt voor id's en lokale opslag).
// Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/features/Build226Logic.kt app/src/main/java/nl/lrvdlinden/bingr/features/Build228Logic.kt \
//     tools/test/Build228LogicTest.kt -include-runtime -d /tmp/b228.jar && java -jar /tmp/b228.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=Build228LogicTest::$name") }
}

private fun v(id: String, sort: Int = 100, live: Boolean = true, inSeries: Boolean = true, seriesId: String? = null, season: Int = 1, episode: Int = 1,
              title: String = "T$id") =
    Build228Logic.Video(id, title, "d$id", "https://c/$id", null, "https://v/$id", null, sort, live, inSeries, seriesId, season, episode)

private fun line(id: String, sort: Int = 100) = Build228Logic.Line(id, "S$id", "ds$id", "https://c/$id", "https://p/$id", sort)

fun main() {
    val B = Build228Logic
    val L = Build226Logic.Local

    // --- oud antwoord (zonder `series`): elke video is zender en losse serie
    val old = B.normalize(listOf(v("a", live = false, inSeries = false, seriesId = "x", season = 5, episode = 7), v("b")), null)
    eq("oud: twee video's", old.videos.size, 2)
    eq("oud: beide zenders", B.channels(old).map { it.id }, listOf("a", "b"))
    val oldShows = B.shows(old)
    eq("oud: beide losse series", oldShows.map { it.id to it.loose }, listOf("a" to true, "b" to true))
    eq("oud: seizoen 1 aflevering 1", oldShows[0].episodes.map { it.season to it.episode }, listOf(1 to 1))

    // --- nieuw antwoord
    val vids = listOf(
        v("e2", sort = 20, seriesId = "s1", season = 1, episode = 2, live = false),
        v("e1", sort = 10, seriesId = "s1", season = 1, episode = 1),
        v("e3", sort = 30, seriesId = "s1", season = 2, episode = 1, live = false),
        v("loose", sort = 5),
        v("liveOnly", sort = 50, inSeries = false),
        v("seriesOnly", sort = 60, live = false),
        v("hidden", sort = 70, live = false, inSeries = false),
        v("orphan", sort = 80, live = false, seriesId = "unknown"),
    )
    val c = B.normalize(vids, listOf(line("s1", sort = 10), line("s2", sort = 1)))
    eq("verborgen video valt weg", c.videos.any { it.id == "hidden" }, false)
    eq("zenders: alleen live", B.channels(c).map { it.id }, listOf("e1", "loose", "liveOnly"))
    val shows = B.shows(c)
    // s2 heeft geen afleveringen: geen serie. Volgorde op sort: loose(5), s1(10), seriesOnly(60)
    eq("series op sort", shows.map { it.id }, listOf("loose", "s1", "seriesOnly"))
    eq("serie zonder afleveringen telt niet", shows.any { it.id == "s2" }, false)
    eq("verweesde aflevering (onbekende serie) geen serie", shows.any { it.id == "orphan" || it.id == "unknown" }, false)
    val s1 = shows.first { it.id == "s1" }
    eq("afleveringen op seizoen, aflevering", s1.episodes.map { it.id }, listOf("e1", "e2", "e3"))
    eq("serie heeft eigen titel", s1.title, "Ss1")
    eq("serie is niet los", s1.loose, false)
    eq("live-only video is geen aflevering", shows.any { s -> s.episodes.any { it.id == "liveOnly" } }, false)
    eq("losse video is losse serie", shows.first { it.id == "loose" }.loose, true)

    // zelfde sort: volgorde van de functie, series voor losse video's
    val tie = B.shows(B.normalize(listOf(v("x", sort = 10), v("y", sort = 10, seriesId = "t")), listOf(line("t", sort = 10))))
    eq("gelijke sort: serie voor losse video", tie.map { it.id }, listOf("t", "x"))
    // gelijke seizoen en aflevering: sort beslist
    val dup = B.shows(B.normalize(listOf(v("p", sort = 9, seriesId = "t", episode = 1), v("q", sort = 3, seriesId = "t", episode = 1)), listOf(line("t"))))
    eq("zelfde aflevering: sort", dup[0].episodes.map { it.id }, listOf("q", "p"))

    // --- zichtbaarheid per plek
    eq("Live TV zichtbaar", B.liveVisible(true, 1, false, 1), true)
    eq("Live TV zonder zender", B.liveVisible(true, 1, false, 0), false)
    eq("Live TV: uit", B.liveVisible(false, 1, false, 3), false)
    eq("Live TV: kinderprofiel", B.liveVisible(true, 1, true, 3), false)
    eq("Live TV: geen server", B.liveVisible(true, 0, false, 3), false)
    eq("Series zichtbaar", B.seriesVisible(true, 2, false, 1), true)
    eq("Series zonder serie", B.seriesVisible(true, 2, false, 0), false)
    eq("Series: kinderprofiel", B.seriesVisible(true, 2, true, 1), false)
    val onlyLive = B.normalize(listOf(v("z", inSeries = false)), emptyList())
    eq("alleen Live TV: geen series", B.shows(onlyLive).isEmpty(), true)
    eq("alleen Live TV: wel zender", B.channels(onlyLive).size, 1)
    val onlySeries = B.normalize(listOf(v("z", live = false)), emptyList())
    eq("alleen Series: geen zenders", B.channels(onlySeries).isEmpty(), true)
    eq("alleen Series: wel serie", B.shows(onlySeries).size, 1)

    // --- links: serie-uuid of video-uuid
    eq("serie-uuid", B.showFor(shows, "s1")?.id, "s1")
    eq("aflevering opent zijn serie", B.showFor(shows, "e3")?.id, "s1")
    eq("losse video opent zichzelf", B.showFor(shows, "loose")?.id, "loose")
    eq("hoofdletters", B.showFor(shows, "E2")?.id, "s1")
    eq("onbekend", B.showFor(shows, "nope"), null)
    eq("live-only video is geen serie", B.showFor(shows, "liveOnly"), null)

    // --- volgende aflevering
    eq("volgende: binnen seizoen", B.nextAfter(shows, "e1")?.id, "e2")
    eq("volgende: over seizoenen", B.nextAfter(shows, "e2")?.id, "e3")
    eq("volgende: laatste", B.nextAfter(shows, "e3"), null)
    eq("volgende: losse video", B.nextAfter(shows, "loose"), null)
    eq("volgende: onbekend", B.nextAfter(shows, "nope"), null)
    eq("label", B.tag(1, 2), "S1 E2")

    // --- Mijn lijst per serie
    eq("Mijn lijst: serie", B.myShows(listOf("s1"), shows).map { it.id }, listOf("s1"))
    eq("Mijn lijst: aflevering-uuid wordt zijn serie, geen dubbel", B.myShows(listOf("e1", "s1", "loose"), shows).map { it.id }, listOf("s1", "loose"))
    eq("Mijn lijst: onbekend valt weg", B.myShows(listOf("nope", "s1"), shows).map { it.id }, listOf("s1"))
    eq("zelfde serie", B.sameShow(shows, "e2", "s1"), true)
    eq("andere serie", B.sameShow(shows, "loose", "s1"), false)

    // --- Verder kijken
    fun e(id: String, f: Double, at: Long) = Build226Logic.Local.Entry(id, f, f * 600.0, at, "x", null)
    val entries = listOf(
        e("btv:e:e1", 0.4, 100), e("btv:e:e2", 0.5, 200),   // zelfde serie: alleen de nieuwste
        e("btv:l:liveOnly", 0.3, 150), e("btv:e:loose", 0.2, 50),
        e("btv:e:e3", 0.99, 300),   // uitgekeken: niet in Verder kijken
        e("btv:e:gone", 0.4, 400),  // niet meer in de lijst
        e("btv:l:seriesOnly", 0.4, 500),  // is geen zender
    )
    val rows = B.continueRows(entries, c, shows, true, true)
    eq("verder: nieuwste eerst, een per serie", rows.map { it.entry.id }, listOf("btv:e:e2", "btv:l:liveOnly", "btv:e:loose"))
    eq("verder: serie bij aflevering", rows[0].show?.id, "s1")
    eq("verder: aflevering S1 E2", B.tag(rows[0].video.season, rows[0].video.episode), "S1 E2")
    eq("verder: zender heeft geen serie", rows[1].show, null)
    eq("verder: alleen Series", B.continueRows(entries, c, shows, false, true).map { it.entry.id }, listOf("btv:e:e2", "btv:e:loose"))
    eq("verder: alleen Live TV", B.continueRows(entries, c, shows, true, false).map { it.entry.id }, listOf("btv:l:liveOnly"))
    eq("verder: niets zichtbaar", B.continueRows(entries, c, shows, false, false), emptyList<Build228Logic.ContinueRow>())
    eq("verder: limiet", B.continueRows(entries, c, shows, true, true, limit = 1).size, 1)
    // aflevering van 227 (losse video, id btv:e:<video>) blijft werken
    eq("verder: 227-voortgang van losse video", rows[2].show?.loose, true)

    // --- gezien per aflevering (lokale opslag)
    var w = emptyList<String>()
    w = L.markWatched(w, "btv:e:e1"); w = L.markWatched(w, "btv:e:e2"); w = L.markWatched(w, "btv:e:e1")
    eq("gezien: nieuwste voorop, nooit dubbel", w, listOf("btv:e:e1", "btv:e:e2"))
    eq("gezien: per aflevering", B.isWatched(w, "btv:e:e2") to B.isWatched(w, "btv:e:e3"), true to false)
    eq("niet meer gezien", L.unmarkWatched(w, "btv:e:e1"), listOf("btv:e:e2"))
    eq("niet meer gezien: onbekend blijft gelijk", L.unmarkWatched(w, "btv:e:zz") === w, true)
    eq("gezien: maximum", (1..600).fold(emptyList<String>()) { a, i -> L.markWatched(a, "i$i") }.size, L.MAX_WATCHED)
    eq("fractie: gezien telt 1", B.shownFraction(0.2, true), 1.0)
    eq("fractie: onderweg", B.shownFraction(0.4, false), 0.4)
    eq("fractie: niets", B.shownFraction(null, false), 0.0)
    val st = Build226Logic.Local.State(emptyList(), listOf("s1"), listOf("btv:e:e1", "btv:l:q"))
    val back = L.decode(L.encode(st))
    eq("opslag: gezien terug", back.watched, listOf("btv:e:e1", "btv:l:q"))
    eq("opslag: Mijn lijst blijft", back.myList, listOf("s1"))
    eq("opslag: oude tekst zonder gezien", L.decode("m\tq\n").watched, emptyList<String>())

    println("Build228LogicTest: $checks controles, $failures fout(en)")
    if (failures > 0) System.exit(1)
}
