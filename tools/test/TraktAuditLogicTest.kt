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

    println("TraktAuditLogicTest: $checks controles, $failures fout(en)")
    if (failures > 0) System.exit(1)
}
