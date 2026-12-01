package nl.lrvdlinden.bingr

/**
 * Build 211: de splash en het inlogscherm tonen de echte covers van de 10 populairste films en 10 populairste series van de
 * week (server `splash-covers`, publiek, TMDB-sleutel alleen daar). Pure logica zonder Android, met unittests
 * (tools/test/SplashCovers211LogicTest.kt). Dezelfde regels gelden op Apple (SplashCovers211.swift).
 */
object SplashCovers211Logic {
    const val MAX_AGE_MS = 24L * 3600_000
    private const val HOST = "https://image.tmdb.org/"

    /** Alleen https-URL's van image.tmdb.org (de server geeft er niets anders). */
    fun validPoster(url: String?): Boolean = url != null && url.startsWith(HOST) && url.length < 200 && !url.contains(' ')

    /** Films en series afwisselend, maximaal 10 van elk; te weinig (< 6) = geen lijst (dan blijft de oude staan). */
    fun merge(movies: List<String?>, tv: List<String?>): List<String> {
        val m = movies.filter { validPoster(it) }.map { it!! }.distinct().take(10)
        val t = tv.filter { validPoster(it) }.map { it!! }.distinct().take(10)
        val out = ArrayList<String>()
        for (i in 0 until maxOf(m.size, t.size)) {
            if (i < m.size) out.add(m[i])
            if (i < t.size) out.add(t[i])
        }
        return if (out.size >= 6) out else emptyList()
    }

    /** Verversen als er geen lijst is, hij ouder is dan 24 uur, of de klok terugliep. */
    fun due(hasList: Boolean, lastMs: Long, now: Long): Boolean = !hasList || lastMs <= 0 || now - lastMs > MAX_AGE_MS || lastMs > now
}
