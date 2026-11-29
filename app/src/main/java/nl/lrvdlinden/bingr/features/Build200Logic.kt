package nl.lrvdlinden.bingr

/**
 * Build 200 (versie 1.1.3): "Bekeken" klopt altijd met wat er nu bestaat, en geldt over alle servers. Pure logica zonder
 * Android, met unittests (tools/test/Build200LogicTest.kt). Dezelfde regels gelden op Apple en in de webspeler (web/js/build200.js).
 *
 * - Een serie is alleen bekeken als alle reguliere afleveringen (seizoen 1+, specials tellen niet) die nu bestaan bekeken
 *   zijn. De bewaarde `w:s:`-sleutel ("ooit helemaal gezien") telt alleen zolang er geen bekende, onbekeken reguliere
 *   aflevering is ([seriesWatched]); komt er een nieuwe aflevering bij, dan verdwijnt het vinkje meteen en komt de teller
 *   ("N BEKEKEN") terug. Zijn de afleveringen nog niet bekend, dan blijft de bewaarde sleutel gelden.
 * - Bekeken geldt voor dezelfde titel op elke server: de inhoudssleutels (tmdb, imdb, titel+jaar) staan al in de set; hier
 *   komt bij dat een ontbrekend jaar ("|0") aan een kant ook een titel met jaar op een andere server vindt, en omgekeerd
 *   ([expandYear]), dus ook zonder TMDB-id.
 */
object Build200Logic {
    /** Alleen reguliere afleveringen (seizoen 1+) tellen voor "bekeken". */
    fun isRegular(season: Int): Boolean = season > 0

    /**
     * [stored] = de serie staat als helemaal gezien opgeslagen (w:s:, of Trakt). [episodes] = (seizoen, nummer) van de nu
     * bekende afleveringen (leeg = nog niet bekend). [watched] = is die aflevering bekeken.
     */
    fun seriesWatched(stored: Boolean, episodes: List<Pair<Int, Int>>, watched: (Int, Int) -> Boolean): Boolean {
        if (!stored) return false
        val regular = episodes.filter { isRegular(it.first) }
        if (regular.isEmpty()) return true
        return regular.all { watched(it.first, it.second) }
    }

    private val titleKey = Regex("^(w:[mse]:t:[^|]*)\\|(\\d{4}|0)(\\|\\d+-\\d+)?$")

    /** Index van opgeslagen titelsleutels met een jaar: "w:s:t:naam|" + suffix → volledige sleutels. */
    fun yearIndex(stored: Collection<String>): Map<String, List<String>> {
        val out = HashMap<String, MutableList<String>>()
        for (k in stored) {
            if (!k.startsWith("w:")) continue
            val m = titleKey.matchEntire(k) ?: continue
            if (m.groupValues[2] == "0") continue
            out.getOrPut(m.groupValues[1] + "|" + m.groupValues[3]) { ArrayList(2) }.add(k)
        }
        return out
    }

    /**
     * Kandidaatsleutels aanvullen over een ontbrekend jaar: een titelsleutel met jaar krijgt ook de variant zonder jaar ("|0");
     * een titelsleutel zonder jaar krijgt ook alle opgeslagen sleutels van dezelfde titel mét jaar (uit [index]).
     */
    fun expandYear(cands: List<String>, index: Map<String, List<String>>): List<String> {
        var extra: ArrayList<String>? = null
        for (k in cands) {
            val m = titleKey.matchEntire(k) ?: continue
            val head = m.groupValues[1]; val suffix = m.groupValues[3]
            val add = if (m.groupValues[2] == "0") index[head + "|" + suffix].orEmpty() else listOf("$head|0$suffix")
            if (add.isEmpty()) continue
            if (extra == null) extra = ArrayList()
            extra.addAll(add)
        }
        if (extra == null) return cands
        return (cands + extra).distinct()
    }

    private val formRe = Regex("^(t:[^|]*)\\|(\\d{4}|0)$")

    /**
     * Hoort deze opgeslagen `<show>`-vorm (uit een w:e:-sleutel) bij een van de [forms] van de serie? Gelijk, of dezelfde titel
     * waarvan één kant geen jaar kent ("t:naam|0").
     */
    fun formMatches(stored: String, forms: Collection<String>): Boolean {
        if (stored in forms) return true
        val m = formRe.matchEntire(stored) ?: return false
        val head = m.groupValues[1]; val yr = m.groupValues[2]
        for (f in forms) {
            val n = formRe.matchEntire(f) ?: continue
            if (n.groupValues[1] != head) continue
            if (yr == "0" || n.groupValues[2] == "0") return true
        }
        return false
    }

    /** Status van een seizoen in de seizoenkeuze: alles bekeken, deels bekeken of nog niet gekeken. */
    enum class SeasonState { ALL, PARTIAL, NONE }

    fun seasonState(watched: Int, total: Int): SeasonState = when {
        total > 0 && watched >= total -> SeasonState.ALL
        watched > 0 -> SeasonState.PARTIAL
        else -> SeasonState.NONE
    }

    /**
     * Zonder plan geen toegang (Android en Android TV): een account met `access = "activate"` (geen Lifetime, geen proef,
     * geen lopend abonnement) gaat na inloggen of een nieuw account rechtstreeks naar de plankeuze en kan verder niets
     * (servers toevoegen, afspelen, koppelen, instellingen); alleen uitloggen kan.
     */
    object NoPlan {
        /** Na inloggen: de verse toegang is bekend en zegt "activate" -> meteen naar de plankeuze, niet eerst synchroniseren. */
        fun straightToPlan(freshAnswer: Boolean, access: String?): Boolean =
            freshAnswer && access?.trim()?.lowercase() == "activate"

        /** Afspelen (ook multiview, trailers) start niet zolang de plankeuze over alles heen staat. */
        fun mayPlay(planScreenShown: Boolean): Boolean = !planScreenShown
    }
}
