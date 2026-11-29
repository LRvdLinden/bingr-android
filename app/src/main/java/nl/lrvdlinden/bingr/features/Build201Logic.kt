package nl.lrvdlinden.bingr

/**
 * Build 201: de toegangscontrole faalt dicht, en de update-popup. Pure logica zonder Android, met unittests
 * (tools/test/Build201LogicTest.kt). Dezelfde regels gelden in de webspeler (web/js/build201.js) en op Apple.
 *
 * - Het bewaarde toegangsrecht (entitlements) is alleen geldig zolang het jonger is dan de TTL (gratis of proef 7 dagen,
 *   betaald plan 30 dagen) en nooit voorbij een bekende einddatum (`existing_from` bij gratis, `expires_at` bij een abonnement;
 *   Lifetime heeft er geen). Zonder vers antwoord na de TTL: scherm "Verbinding vereist" in plaats van alles toestaan.
 * - `stream_start` zonder antwoord (netwerkfout, 5xx, 401, timeout) speelt alleen door als het bewaarde recht nog geldig is.
 * - Een ingelogd account zonder geldig recht en zonder antwoord mag niet kijken. Zonder Supabase-configuratie of zonder
 *   account verandert er niets.
 * - [Update]: verplichte update (app-update), altijd fail-open.
 */
object Build201Logic {
    const val DAY_MS = 24L * 60 * 60 * 1000
    /** Gratis account of proefperiode. */
    const val FREE_TTL_MS = 7 * DAY_MS
    /** Betaald plan (Lifetime of lopend abonnement). */
    const val PAID_TTL_MS = 30 * DAY_MS
    /** Staat de klok meer dan dit achter het moment van het antwoord, dan telt het bewaarde recht niet. */
    const val CLOCK_SKEW_MS = 10L * 60 * 1000

    private fun lc(s: String?): String = s?.trim()?.lowercase() ?: ""

    /** Betaald = niveau Lifetime (ook een abonnement) en niet in de proef. Onbekend of gratis = korte TTL. */
    fun isPaid(plan: String?, status: String?): Boolean = lc(plan) == "lifetime" && lc(status) != "trialing"

    fun ttl(paid: Boolean): Long = if (paid) PAID_TTL_MS else FREE_TTL_MS

    /**
     * Bekende einddatum (epoch-ms) of null. Gratis: [existingFrom]. Lifetime (status lifetime): geen. Abonnement of proef:
     * `expires_at` (en bij een proef ook `trial_until`), de vroegste.
     */
    fun bound(plan: String?, status: String?, expiresAt: Long?, trialUntil: Long?, existingFrom: Long?): Long? {
        if (lc(plan) != "lifetime") return existingFrom
        if (lc(status) == "lifetime") return null
        val trial = if (lc(status) == "trialing") trialUntil else null
        return listOfNotNull(expiresAt, trial).minOrNull()
    }

    /** Tot wanneer het bewaarde recht geldt: antwoord + TTL, nooit voorbij [bound]. */
    fun validUntil(fetchedAt: Long, paid: Boolean, bound: Long?): Long {
        val t = fetchedAt + ttl(paid)
        return if (bound != null && bound < t) bound else t
    }

    /** Is het bewaarde recht nu geldig? Geen antwoord ooit ([fetchedAt] null) of een klok die achterloopt = nee. */
    fun cacheValid(now: Long, fetchedAt: Long?, validUntil: Long?): Boolean {
        if (fetchedAt == null || validUntil == null) return false
        if (now < fetchedAt - CLOCK_SKEW_MS) return false
        return now < validUntil
    }

    /** Het scherm "Verbinding vereist": ingelogd, geconfigureerd, geen geldig recht en het laatste ophalen kreeg geen antwoord. */
    fun connectRequired(signedIn: Boolean, configured: Boolean, cacheValid: Boolean, noAnswer: Boolean): Boolean =
        signedIn && configured && !cacheValid && noAnswer

    /** `stream_start` kreeg geen bruikbaar antwoord: doorspelen alleen op een geldig bewaard recht. */
    fun streamFailureAllowed(signedIn: Boolean, configured: Boolean, cacheValid: Boolean): Boolean =
        !signedIn || !configured || cacheValid

    /** Verplichte update (build 201): `app-update`, publiek, zonder login. Altijd fail-open. */
    object Update {
        const val CHECK_INTERVAL_MS = 60L * 60 * 1000
        const val TIMEOUT_MS = 5000L
        const val DEFAULT_URL = "https://bingr.online/apk"

        data class Result(val required: Boolean, val minBuild: Int?, val url: String?)

        /** Antwoord lezen; null (= geen popup, stand ongewijzigd) bij een fout, een ongeldig of onvolledig antwoord. */
        fun interpret(httpCode: Int, ok: Boolean?, required: Boolean?, minBuild: Int?, url: String?): Result? {
            if (httpCode !in 200..299 || ok != true || required == null) return null
            return Result(required, minBuild?.takeIf { it > 0 }, url)
        }

        /** Alleen blokkeren als de server het vraagt én deze build onder `min_build` zit (als die er is). */
        fun mustUpdate(r: Result?, currentBuild: Int): Boolean {
            if (r == null || !r.required) return false
            val min = r.minBuild ?: return true
            return currentBuild < min
        }

        /** Alleen een https-adres zonder witruimte; anders het standaardadres. */
        fun downloadUrl(url: String?): String {
            val u = url?.trim()
            return if (u != null && u.startsWith("https://") && u.length > 8 && u.none { it.isWhitespace() }) u else DEFAULT_URL
        }

        /** Eerste controle meteen, daarna hooguit één keer per uur. */
        fun due(now: Long, lastCheck: Long?): Boolean = lastCheck == null || now - lastCheck >= CHECK_INTERVAL_MS || now < lastCheck
    }
}
