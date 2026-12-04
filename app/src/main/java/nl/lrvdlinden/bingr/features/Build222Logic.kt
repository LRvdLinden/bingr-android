package nl.lrvdlinden.bingr

/**
 * Build 222 (Apple) / 223 (Android), versie 1.1.7: het scherm "Verbinding vereist" onderscheidt "geen verbinding" van
 * "server weigert of faalt", met een korte foutcode in kleine tekst, en een nieuw gratis account wordt bij een onbekende
 * of 5xx-fout tijdelijk doorgelaten (coulance). Pure logica zonder Android, geen netwerk en geen persoonsgegevens, met
 * unittests (tools/test/Build222LogicTest.kt). Gelijk aan Build222.swift in de Apple-apps.
 */
object Build222Logic {
    /** Waarom het toegangsrecht niet kwam. */
    sealed class Failure {
        /** Geen antwoord van de server (offline, time-out, DNS, TLS). */
        object Network : Failure()
        /** De server antwoordde met een andere status dan 2xx (401, 403, 429, 5xx, ...). */
        data class Status(val code: Int) : Failure()
        /** De server antwoordde 200, maar zonder bruikbaar toegangsrecht (ontbrekend of onbekend `plan`). */
        object NoPlan : Failure()
        /** Het account is geblokkeerd. */
        object Banned : Failure()
    }

    /** Korte foutcode voor kleine tekst; geen tokens, adressen of persoonsgegevens. Bijv. "net · entitlements", "503 · entitlements". */
    fun code(f: Failure, source: String = "entitlements"): String {
        val head = when (f) {
            Failure.Network -> "net"
            is Failure.Status -> f.code.toString()
            Failure.NoPlan -> "noplan"
            Failure.Banned -> "ban"
        }
        return "$head · $source"
    }

    /** Bereikte de app de server (hij antwoordde, maar weigerde of faalde)? Dan is "Connect to the internet" misleidend. */
    fun serverReached(f: Failure): Boolean = f != Failure.Network

    /**
     * Mag een nieuw gratis account bij deze fout tijdelijk door? Alleen bij een onbekende serverkant: 5xx, 429 (te druk) en
     * een 200 zonder bruikbaar recht. Niet bij een netwerkfout (offline blijft vereist, zoals build 201) en niet bij een
     * duidelijke weigering: 401, 403, andere 4xx en een ban.
     */
    fun grantsGrace(f: Failure): Boolean = when (f) {
        Failure.Network, Failure.Banned -> false
        Failure.NoPlan -> true
        is Failure.Status -> f.code == 429 || f.code in 500..599
    }

    /** Duur van de coulance voor een nieuw gratis account: 20 minuten (binnen de afgesproken 15 tot 30). */
    const val NEW_ACCOUNT_GRACE_MS = 20L * 60 * 1000

    /**
     * Is de coulance nu actief? Alleen voor een account dat nog nooit een geldig antwoord had ([hasEntitlements] false),
     * met een begintijd binnen de coulanceperiode en een laatste fout die coulance toestaat.
     */
    fun graceActive(start: Long?, now: Long, hasEntitlements: Boolean, failure: Failure?): Boolean {
        if (hasEntitlements || start == null || failure == null || !grantsGrace(failure)) return false
        val age = now - start
        return age >= 0 && age < NEW_ACCOUNT_GRACE_MS
    }

    /** Wachttijd (ms) voor de achtergrond-herhaling (poging 0 = eerste herhaling): 15 s, 30 s, 60 s, 2 min, daarna 4 min. */
    fun retryDelayMs(attempt: Int): Long {
        val steps = longArrayOf(15_000, 30_000, 60_000, 120_000, 240_000)
        return steps[attempt.coerceIn(0, steps.size - 1)]
    }
}
