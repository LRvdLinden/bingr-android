package nl.lrvdlinden.bingr

/**
 * Build 221 (1.1.7): Home met een Trakt-koppeling. "Voor jou" toont dan de aanbevelingen van Trakt (alleen titels die in je
 * bibliotheek staan, dus meteen afspeelbaar) en onder "Top 10 films vandaag" staat een rij "Populair" (populair op Trakt,
 * ook alleen uit je bibliotheek). Zonder koppeling (of op een kinderprofiel) blijft alles zoals voorheen: onze eigen logica.
 * Trakt-lijsten blijven 6 uur in het geheugen; de eerste keer komen ze van het netwerk, daarna uit het geheugen.
 */
object TraktHome221 {
    class Lists(val at: Long, val movies: List<ExternalTitle>, val shows: List<ExternalTitle>)

    @Volatile private var recs: Lists? = null
    @Volatile private var popular: Lists? = null

    /** Doet Trakt mee op Home: gekoppeld, hoofdaccount (of enige profiel) en het abonnement staat het toe? */
    fun active(): Boolean = Build221Logic.useTrakt(Trakt.syncAllowed, true)

    /** Wat er al in het geheugen staat (ook verouderd: beter iets dan niets terwijl het netwerk ververst). */
    fun cachedRecommended(): Lists? = recs
    fun cachedPopular(): Lists? = popular

    suspend fun recommended(): Lists? {
        val now = System.currentTimeMillis()
        recs?.let { if (Build221Logic.fresh(it.at, now)) return it }
        val m = Trakt.recommendations(false)
        val s = Trakt.recommendations(true)
        if (m.isEmpty() && s.isEmpty()) return recs
        return Lists(now, m, s).also { recs = it }
    }

    suspend fun popularList(): Lists? {
        val now = System.currentTimeMillis()
        popular?.let { if (Build221Logic.fresh(it.at, now)) return it }
        val m = Trakt.popular(false)
        val s = Trakt.popular(true)
        if (m.isEmpty() && s.isEmpty()) return popular
        return Lists(now, m, s).also { popular = it }
    }

    /** Bij uitloggen of een ander profiel: niets van het vorige account laten staan. */
    fun clear() { recs = null; popular = null }
}
