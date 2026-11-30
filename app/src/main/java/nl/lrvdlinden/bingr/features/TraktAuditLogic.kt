package nl.lrvdlinden.bingr

/**
 * Trakt-audit: pure logica (zonder Android, getest in tools/test/TraktAuditLogicTest.kt).
 *
 * - [skipReason]: waarom Trakt niet meedoet terwijl er wel een koppeling is (voor een zichtbare melding in de speler).
 * - [episodeIncomplete]: een aflevering zonder seizoen of aflevering mag nooit als film naar Trakt (tmdb-id's van series
 *   en films zijn andere reeksen: dat markeert een andere film als gezien).
 * - [pickLenient]: zoektreffer bij Trakt; bij een serie telt een enkele treffer met precies dezelfde titel ook als het
 *   jaar van de aanbieder afwijkt (aanbieders zetten bij series vaak het jaar van het laatste seizoen).
 * - [shouldMarkFromPlayer]: elke keer kijken tot de gezien-grens gaat één keer naar Trakt, ook bij opnieuw kijken
 *   (zoals Apple en web), niet alleen de eerste keer dat het lokaal als gezien werd gemarkeerd.
 */
object TraktAuditLogic {
    enum class Skip { PROFILE, PLAN, SCROBBLE_OFF }

    /** null = alles in orde, of geen Trakt-koppeling (dan valt er niets te melden). Volgorde: profiel, abonnement, schakelaar. */
    fun skipReason(linked: Boolean, profileAllowed: Boolean, entitled: Boolean, scrobbleEnabled: Boolean): Skip? = when {
        !linked -> null
        !profileAllowed -> Skip.PROFILE
        !entitled -> Skip.PLAN
        !scrobbleEnabled -> Skip.SCROBBLE_OFF
        else -> null
    }

    fun episodeIncomplete(isEpisode: Boolean, season: Int?, episode: Int?): Boolean =
        isEpisode && (season == null || episode == null)

    /** Per reden hooguit één melding per app-start (een kinderprofiel krijgt niet bij elke aflevering dezelfde melding). */
    class Once {
        private val seen = HashSet<Skip>()
        @Synchronized fun first(s: Skip): Boolean = seen.add(s)
    }

    /**
     * Beste treffer: eerst zoals [Build154Logic.Search.pick] (titel en jaar ±1). Alleen bij een serie met jaar, zonder zulke
     * treffer: de enige treffer met precies deze titel, als het jaar van de aanbieder niet vóór het begin van de serie ligt
     * (een latere serie met dezelfde naam is een andere serie).
     */
    fun <T> pickLenient(title: String, year: Int?, show: Boolean, hits: List<T>, t: (T) -> String?, y: (T) -> Int?): T? {
        val S = Build154Logic.Search
        S.pick(title, year, hits, t, y)?.let { return it }
        if (!show || year == null || year <= 0) return null
        val same = hits.filter { S.accept(title, null, t(it), y(it)) }
        val one = same.singleOrNull() ?: return null
        val start = y(one)
        return if (start == null || year >= start - 1) one else null
    }

    /** [markedFor]: id van het item waarvoor in deze kijksessie al naar Trakt is doorgegeven (null = nog niet). */
    fun shouldMarkFromPlayer(markedFor: String?, itemID: String): Boolean = markedFor != itemID
}
