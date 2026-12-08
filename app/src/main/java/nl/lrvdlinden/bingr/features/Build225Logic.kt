package nl.lrvdlinden.bingr

import java.security.MessageDigest

/**
 * Build 225 (Android): een verversing van de catalogus doet niets meer als er niets veranderd is, en een veranderde lijst
 * verschijnt niet midden in Live TV, de gids of de speler. Pure logica zonder Android, geen netwerk, geen persoonsgegevens en
 * nooit loggen: alleen vingerafdrukken (SHA-256) van de downloads. Unittests: tools/test/Build225LogicTest.kt.
 *
 * - [Fingerprint]: per Xtream-lijst (6 stuks) een SHA-256 van de download, plus een signatuur van alles wat de uitkomst van het
 *   inlezen bepaalt (verborgen categorieën, samenvoegen, taal van "Other", HLS/ts, inloggegevens, appbuild). Alles gelijk én de
 *   bewaarde catalogus aanwezig = inlezen, publiceren, wegschrijven en opruimen overslaan.
 * - [Publish]: een gelijke lijst wordt niet opnieuw gepubliceerd; een veranderde lijst wacht (laatste versie wint) zolang de
 *   gebruiker in Live TV, de gids of de speler zit.
 * - [Import]: parallel of na elkaar inlezen (piekgeheugen), [Device]: lichtere instellingen op apparaten met weinig geheugen.
 */
object Build225Logic {

    object Fingerprint {
        /** Verhoog bij een wijziging in de opbouw van [Stored] of van de signatuur: bewaarde vingerafdrukken gelden dan niet meer. */
        const val SCHEMA = 1

        /** De zes Xtream-lijsten, in vaste volgorde. */
        val ACTIONS = listOf(
            "get_live_categories", "get_live_streams", "get_vod_categories", "get_vod_streams", "get_series_categories", "get_series",
        )

        private const val PREFIX = "catfp225."
        /** Sleutel in de lokale voorkeuren (alleen op dit apparaat, nooit gesynct). */
        fun prefKey(serverID: String): String = PREFIX + serverID.lowercase(java.util.Locale.ROOT)

        /** SHA-256 (hex) van [text] als UTF-8, in stukken (geen tweede kopie van de hele tekst). */
        fun sha256(text: CharSequence): String {
            val md = MessageDigest.getInstance("SHA-256")
            var i = 0
            val chunk = 16 * 1024
            while (i < text.length) {
                var end = minOf(text.length, i + chunk)
                // een surrogaatpaar niet midden doorknippen
                if (end < text.length && Character.isHighSurrogate(text[end - 1])) end--
                md.update(text.subSequence(i, end).toString().toByteArray(Charsets.UTF_8))
                i = end
            }
            return hex(md.digest())
        }

        fun hex(bytes: ByteArray): String {
            val sb = StringBuilder(bytes.size * 2)
            for (b in bytes) { val v = b.toInt() and 0xff; sb.append("0123456789abcdef"[v ushr 4]).append("0123456789abcdef"[v and 15]) }
            return sb.toString()
        }

        /** Wat na een geslaagde import bewaard wordt: de signatuur en per lijst de hash. */
        data class Stored(val schema: Int, val signature: String, val hashes: Map<String, String>)

        /**
         * Signatuur van alles wat bepaalt hoe de lijsten worden ingelezen (de downloads zelf zitten in de hashes):
         * [appBuild] (andere code = opnieuw inlezen), [other] (de vertaalde naam "Other" van groepen zonder categorie), [liveExt]
         * ("ts" of "m3u8": zit in de stream-adressen), [credentials] (server, gebruiker, wachtwoord: ook in de stream-adressen),
         * [hidden] (verborgen categorieën: die worden niet ingelezen) en [mergedIntoHidden] (samengevoegde categorie → doel dat
         * verborgen is). Volgorde van [hidden] en [mergedIntoHidden] maakt niet uit.
         */
        fun signature(
            appBuild: Int, other: String, liveExt: String, credentials: List<String>,
            hidden: Collection<String>, mergedIntoHidden: Map<String, String> = emptyMap(),
        ): String {
            val sb = StringBuilder()
            fun part(s: String) { sb.append(s.length).append(':').append(s).append('\u0000') }
            part("s$SCHEMA"); part("b$appBuild"); part(other); part(liveExt)
            part(credentials.size.toString()); credentials.forEach { part(it) }
            val h = hidden.toSortedSet()
            part(h.size.toString()); h.forEach { part(it) }
            val m = mergedIntoHidden.entries.sortedWith(compareBy({ it.key }, { it.value }))
            part(m.size.toString()); m.forEach { part(it.key); part(it.value) }
            return sha256(sb)
        }

        /**
         * Wat bewaard wordt, of null als er niets bewaard mag worden: niet alle zes de downloads gelukt ([hashes] mist een lijst)
         * of het inlezen niet zonder fouten ([clean] false).
         */
        fun stored(signature: String, hashes: Map<String, String?>, clean: Boolean): Stored? {
            if (!clean) return null
            val out = LinkedHashMap<String, String>()
            for (a in ACTIONS) out[a] = hashes[a]?.takeIf { it.isNotEmpty() } ?: return null
            return Stored(SCHEMA, signature, out)
        }

        /** Compact in één tekst voor de voorkeuren: eerste regel `schema|signatuur`, dan `actie=hash`. */
        fun encode(s: Stored): String = buildString {
            append(s.schema).append('|').append(s.signature)
            for (a in ACTIONS) s.hashes[a]?.let { append('\n').append(a).append('=').append(it) }
        }

        /** Terug uit [encode]; elke afwijking (andere schema, ontbrekende lijst, rommel) = null (dan niet overslaan). */
        fun decode(raw: String?): Stored? {
            if (raw.isNullOrEmpty()) return null
            val lines = raw.split('\n')
            val head = lines.first().split('|')
            if (head.size != 2) return null
            val schema = head[0].toIntOrNull() ?: return null
            if (schema != SCHEMA || head[1].isEmpty()) return null
            val map = HashMap<String, String>()
            for (l in lines.drop(1)) {
                val at = l.indexOf('=')
                if (at <= 0 || at == l.length - 1) return null
                map[l.substring(0, at)] = l.substring(at + 1)
            }
            return stored(head[1], map, true)
        }

        /**
         * Overslaan? Alleen als niet [force] (handmatig vernieuwen negeert de controle), er een bewaarde vorige import is, de
         * bewaarde catalogus er nog staat ([cachePresent]), de signatuur gelijk is en alle zes de nieuwe hashes er zijn en gelijk
         * zijn aan de bewaarde. Een ontbrekende of mislukte download = nooit overslaan.
         */
        fun unchanged(prior: Stored?, hashes: Map<String, String?>, signature: String, cachePresent: Boolean, force: Boolean): Boolean {
            if (force || !cachePresent || prior == null) return false
            if (prior.schema != SCHEMA || prior.signature != signature) return false
            for (a in ACTIONS) {
                val now = hashes[a]
                if (now.isNullOrEmpty() || prior.hashes[a] != now) return false
            }
            return true
        }
    }

    object Publish {
        enum class Action { SKIP, APPLY, QUEUE }

        /** Een wachtende (nog niet toegepaste) lijst wordt na zoveel ms toch toegepast. */
        const val MAX_QUEUE_MS = 10 * 60_000L
        /** Tabblad Live TV (en daarin de gids), zie Main.kt. */
        const val LIVE_TAB = 1

        /** Zelfde lijst (identiteit of inhoud)? Eerst de aantallen, dan pas de items. */
        fun <T> sameList(old: List<T>, new: List<T>): Boolean = old === new || (old.size == new.size && old == new)

        /** In Live TV/gids, de speler of multiview zitten. */
        fun isBusy(tab: Int, playing: Boolean, multiview: Boolean): Boolean = tab == LIVE_TAB || playing || multiview

        /**
         * Wat te doen met een nieuwe bibliotheek: niets als lijsten én gids gelijk zijn ([sameContent], [sameEpg]); direct
         * toepassen als er nog niets staat of de gebruiker niet [busy] is; anders wachten.
         */
        fun decide(sameContent: Boolean, sameEpg: Boolean, currentEmpty: Boolean, busy: Boolean): Action = when {
            sameContent && sameEpg -> Action.SKIP
            currentEmpty -> Action.APPLY
            busy -> Action.QUEUE
            else -> Action.APPLY
        }

        /** Een wachtende lijst nu toepassen: niet meer bezig, de app gaat naar de achtergrond, of hij wacht al [MAX_QUEUE_MS]. */
        fun mayFlush(busy: Boolean, backgrounded: Boolean, queuedForMs: Long): Boolean =
            !busy || backgrounded || queuedForMs >= MAX_QUEUE_MS
    }

    object Import {
        /**
         * De drie grote lijsten tegelijk inlezen (sneller op meerdere kernen) alleen als ze samen klein zijn ten opzichte van
         * de heap (maximaal 1/8) en het geen apparaat met weinig geheugen is; anders na elkaar (één lijst tegelijk in het geheugen).
         */
        fun parallel(totalBytes: Long, maxHeapBytes: Long, lowRam: Boolean): Boolean =
            !lowRam && maxHeapBytes > 0 && totalBytes >= 0 && totalBytes * 8 <= maxHeapBytes
    }

    object Device {
        /** Weinig geheugen: [isLowRamDevice] van Android, of een kleine heap per app (Android TV-boxen en Fire TV-sticks). */
        fun isLow(isLowRamDevice: Boolean, memoryClassMB: Int): Boolean = isLowRamDevice || (memoryClassMB in 1..192)

        /** Live voorbeeld in de gids pas na zoveel ms stilstaande focus (standaard 1,2 s). */
        fun previewDelayMs(low: Boolean): Long = if (low) 3_500L else 1_200L

        /** Aandeel van het geheugen voor de afbeeldingscache (Coil), standaard 20%. */
        fun imageCacheShare(low: Boolean): Double = if (low) 0.10 else 0.20

        /** Aantal zenders waarvan de gids in het geheugen blijft (DiskEpg), standaard 400. */
        fun epgCacheSize(low: Boolean): Int = if (low) 120 else 400
    }
}
