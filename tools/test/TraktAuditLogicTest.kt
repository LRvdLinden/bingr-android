package nl.lrvdlinden.bingr

// Trakt-audit: waarom Trakt niet meedoet, aflevering zonder nummers, zoektreffer bij een serie met een afwijkend jaar en
// één keer per kijksessie naar Trakt. Draaien zonder Android:
//   kotlinc app/src/main/java/nl/lrvdlinden/bingr/meta/TitleCleaner.kt app/src/main/java/nl/lrvdlinden/bingr/features/Build150Logic.kt \
//     app/src/main/java/nl/lrvdlinden/bingr/features/Build154Logic.kt app/src/main/java/nl/lrvdlinden/bingr/features/TraktAuditLogic.kt \
//     tools/test/TraktAuditLogicTest.kt -include-runtime -d /tmp/trakt-audit.jar && java -jar /tmp/trakt-audit.jar

private var failures = 0
private var checks = 0
private fun eq(name: String, got: Any?, want: Any?) {
    checks++
    if (got != want) { failures++; println("FOUT $name kreeg <$got>, verwacht <$want>"); println("::error title=TraktAuditLogicTest::$name") }
}

private data class Hit(val title: String, val year: Int?)

fun main() {
    val A = TraktAuditLogic
    // skipReason: alleen melden bij een koppeling; volgorde profiel, abonnement, schakelaar
    eq("geen koppeling", A.skipReason(false, false, false, false), null)
    eq("alles goed", A.skipReason(true, true, true, true), null)
    eq("ander profiel", A.skipReason(true, false, true, true), TraktAuditLogic.Skip.PROFILE)
    eq("ander profiel gaat voor", A.skipReason(true, false, false, false), TraktAuditLogic.Skip.PROFILE)
    eq("geen Lifetime", A.skipReason(true, true, false, true), TraktAuditLogic.Skip.PLAN)
    eq("geen Lifetime gaat voor uit", A.skipReason(true, true, false, false), TraktAuditLogic.Skip.PLAN)
    eq("schakelaar uit", A.skipReason(true, true, true, false), TraktAuditLogic.Skip.SCROBBLE_OFF)

    // aflevering zonder nummers
    eq("film", A.episodeIncomplete(false, null, null), false)
    eq("aflevering compleet", A.episodeIncomplete(true, 2, 5), false)
    eq("zonder seizoen", A.episodeIncomplete(true, null, 5), true)
    eq("zonder aflevering", A.episodeIncomplete(true, 2, null), true)
    eq("seizoen 0 (special) telt als nummer", A.episodeIncomplete(true, 0, 1), false)

    // een melding per reden
    val once = TraktAuditLogic.Once()
    eq("eerste keer profiel", once.first(TraktAuditLogic.Skip.PROFILE), true)
    eq("tweede keer profiel", once.first(TraktAuditLogic.Skip.PROFILE), false)
    eq("andere reden", once.first(TraktAuditLogic.Skip.PLAN), true)

    // zoektreffer: Black Doves (2024), aanbieder zet 2026 (laatste seizoen)
    val bd = Hit("Black Doves", 2024)
    val pick = { title: String, year: Int?, show: Boolean, hits: List<Hit> -> A.pickLenient(title, year, show, hits, { it.title }, { it.year }) }
    eq("jaar klopt", pick("Black Doves", 2024, true, listOf(bd)), bd)
    eq("jaar ±1", pick("Black Doves", 2025, true, listOf(bd)), bd)
    eq("serie met afwijkend jaar, één treffer", pick("Black Doves", 2026, true, listOf(bd, Hit("Doves", 2020))), bd)
    eq("film met afwijkend jaar: strikt", pick("Black Doves", 2026, false, listOf(bd)), null)
    eq("serie: twee treffers met dezelfde titel", pick("The Office", 2023, true, listOf(Hit("The Office", 2001), Hit("The Office", 2005))), null)
    eq("serie: aanbiedersjaar vóór de serie (latere reboot)", pick("Dallas", 1984, true, listOf(Hit("Dallas", 2012))), null)
    eq("serie: ander jaar, geen titel-treffer", pick("Black Doves", 2026, true, listOf(Hit("Black Mirror", 2011))), null)
    eq("serie zonder jaar: één treffer", pick("Black Doves", null, true, listOf(bd)), bd)
    eq("serie zonder jaar: twee treffers", pick("The Office", null, true, listOf(Hit("The Office", 2001), Hit("The Office", 2005))), null)
    eq("serie met titelopschoning", pick("NL | Black Doves (2024) 4K", 2024, true, listOf(bd)), bd)

    // één keer per kijksessie naar Trakt
    eq("eerste keer", A.shouldMarkFromPlayer(null, "ep1"), true)
    eq("zelfde item nog eens in deze sessie", A.shouldMarkFromPlayer("ep1", "ep1"), false)
    eq("volgende aflevering", A.shouldMarkFromPlayer("ep1", "ep2"), true)

    // build 206: OAuth-hosts, invalid_grant, scrobble-stop 422, User-Agent, dubbele plays
    eq("oauth: auth eerst", TraktAuditLogic.OAUTH_PRIMARY, "https://auth.trakt.tv")
    eq("oauth: api terugval", TraktAuditLogic.OAUTH_FALLBACK, "https://api.trakt.tv")
    eq("terugval: netwerkfout", A.oauthFallback(null), true)
    eq("terugval: 500", A.oauthFallback(500), true)
    eq("terugval: 503", A.oauthFallback(503), true)
    eq("terugval: 400 niet", A.oauthFallback(400), false)
    eq("terugval: 401 niet", A.oauthFallback(401), false)
    eq("terugval: 200 niet", A.oauthFallback(200), false)
    eq("invalid_grant", A.isInvalidGrant(400, "{\"error\":\"invalid_grant\",\"error_description\":\"session not found\"}"), true)
    eq("400 andere fout", A.isInvalidGrant(400, "{\"error\":\"invalid_request\"}"), false)
    eq("401 is geen invalid_grant", A.isInvalidGrant(401, "invalid_grant"), false)
    eq("zonder body", A.isInvalidGrant(400, null), false)
    eq("reauth: invalid_grant", A.refreshNeedsReauth(listOf(400, 400), listOf("invalid_grant", "invalid_grant")), true)
    eq("reauth: invalid_grant en netwerkfout", A.refreshNeedsReauth(listOf(400, null), listOf("{\"error\":\"invalid_grant\"}", null)), true)
    eq("reauth: alleen 400/401/403", A.refreshNeedsReauth(listOf(400, 401), listOf("x", "y")), true)
    eq("geen reauth: netwerkfout", A.refreshNeedsReauth(listOf(null, null), listOf(null, null)), false)
    eq("geen reauth: 503", A.refreshNeedsReauth(listOf(503), listOf("")), false)
    eq("geen reauth: 400 en 503", A.refreshNeedsReauth(listOf(400, 503), listOf("x", "")), false)
    eq("geen reauth: leeg", A.refreshNeedsReauth(emptyList(), emptyList()), false)
    eq("scrobble stop 422 onder 1%", A.scrobbleStopIgnorable("STOP", 422, 0.4), true)
    eq("scrobble stop 422 op 0", A.scrobbleStopIgnorable("stop", 422, 0.0), true)
    eq("scrobble stop 422 boven 1%", A.scrobbleStopIgnorable("STOP", 422, 5.0), false)
    eq("scrobble start 422", A.scrobbleStopIgnorable("START", 422, 0.0), false)
    eq("scrobble stop 500", A.scrobbleStopIgnorable("STOP", 500, 0.0), false)
    eq("user-agent", A.userAgent("1.1.4"), "Bingr/1.1.4")
    eq("user-agent leeg", A.userAgent(" "), "Bingr/1")
    // lokaal is leidend: zonder Trakt-token en na invalid_grant blijft lokaal gezien/hervatten gelden
    eq("gezien: lokaal, zonder Trakt", A.watchedWith(true, false, false), true)
    eq("gezien: lokaal, Trakt doet mee zonder treffer", A.watchedWith(true, true, false), true)
    eq("gezien: niet lokaal, geen Trakt", A.watchedWith(false, false, true), false)
    eq("gezien: Trakt als extra laag", A.watchedWith(false, true, true), true)
    eq("gezien: niets", A.watchedWith(false, true, false), false)
    val afterInvalidGrant = A.refreshNeedsReauth(listOf(400, 400), listOf("{\"error\":\"invalid_grant\"}", "{\"error\":\"invalid_grant\"}"))
    eq("invalid_grant: opnieuw koppelen", afterInvalidGrant, true)
    // na invalid_grant doet Trakt niet meer mee (token weg), maar het lokale gezien blijft gelden
    eq("na invalid_grant: lokaal gezien blijft", A.watchedWith(true, false, false), true)
    eq("hervatten: lokaal gaat voor", A.resumeFraction(0.4, 0.9), 0.4)
    eq("hervatten: zonder Trakt", A.resumeFraction(0.4, null), 0.4)
    eq("hervatten: Trakt als er lokaal niets is", A.resumeFraction(null, 0.9), 0.9)
    eq("hervatten: niets", A.resumeFraction(null, null), 0.0)
    // last_activities per onderdeel
    eq("activiteit: onderdelen", A.activitySignature("X", listOf("m1", "e1", "mp", null, "w1")), "m1|e1|mp||w1")
    eq("activiteit: alleen `all` verandert (waardering): zelfde", A.activitySignature("Y", listOf("m1", "e1", "mp", null, "w1")), "m1|e1|mp||w1")
    eq("activiteit: terugval op all", A.activitySignature("X", listOf(null, null, "", null, null)), "X")
    eq("activiteit: gezien verandert", A.activitySignature("X", listOf("m2", "e1", "mp", null, "w1")) == "m1|e1|mp||w1", false)
    val sent = HashSet<String>()
    val k1 = A.playKeys("tt1", listOf(1 to 2, 1 to 2, 1 to 3), "2026-11-30T10:00:00Z")
    eq("playKeys: dubbele aflevering weg", k1.size, 2)
    eq("play: eerste keer", A.alreadySent(sent, k1), false)
    eq("play: zelfde nog eens", A.alreadySent(sent, k1), true)
    eq("play: ander tijdstip", A.alreadySent(sent, A.playKeys("tt1", listOf(1 to 2), "2026-11-30T11:00:00Z")), false)
    eq("play: andere aflevering", A.alreadySent(sent, A.playKeys("tt1", listOf(1 to 4), "2026-11-30T10:00:00Z")), false)
    eq("play: film", A.alreadySent(sent, A.playKeys("tt9", null, "x")), false)
    eq("play: film nog eens", A.alreadySent(sent, A.playKeys("tt9", null, "x")), true)
    eq("play: leeg", A.alreadySent(sent, emptyList()), false)

    println("TraktAuditLogicTest: $checks controles, $failures fout(en)")
    if (failures > 0) System.exit(1)
}
