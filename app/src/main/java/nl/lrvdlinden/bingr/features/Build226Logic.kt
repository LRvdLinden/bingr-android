package nl.lrvdlinden.bingr

import java.util.Locale

/**
 * Build 226 (Android en Android TV): BingrTV, eigen video's van Bingr (mp4 + cover van https://bingrtv.bingr.online) in Live TV
 * (categorie "BingrTV", per video één kanaal) en in Series (rij "BingrTV", per video één serie met één aflevering).
 * Pure logica zonder Android en zonder netwerk; nooit loggen. Unittests: tools/test/Build226LogicTest.kt.
 *
 * - [Ids]: id's van de kanalen, series en afleveringen en het herkennen daarvan (speler, Trakt, voortgang, provider-controle).
 * - [Gate]: wanneer BingrTV zichtbaar is (schakelaar aan, minstens één server, nooit in een kinderprofiel, er zijn video's).
 * - [Video]: welke mp4 (4K of 1080p) bij dit apparaat hoort.
 * - [Watermark]: plek en grootte van het logo rechtsboven in het beeld.
 * - [Session]: kijktijd, het moment van een nieuw event en de body van een event aan de functie `bingrtv`.
 * - [Refresh]: wanneer de lijst met (6 uur geldige) links vernieuwd moet worden.
 */
object Build226Logic {

    /** Opslagsleutel van de schakelaar in de instellingen (per apparaat, standaard aan). */
    const val PREF_ENABLED = "bingrtv.enabled"
    /** Naam van de categorie en van de rij. */
    const val TITLE = "BingrTV"

    object Ids {
        const val PREFIX = "btv:"
        const val CHANNEL = "btv:l:"
        const val SERIES = "btv:s:"
        const val EPISODE = "btv:e:"

        fun channel(uuid: String): String = CHANNEL + uuid
        fun series(uuid: String): String = SERIES + uuid
        fun episode(uuid: String): String = EPISODE + uuid

        /** Is dit een id van BingrTV (kanaal, serie of aflevering)? */
        fun isBingrTV(id: String?): Boolean = id != null && id.startsWith(PREFIX)
        fun isChannel(id: String?): Boolean = id != null && id.startsWith(CHANNEL)

        /** Het id van de video zoals de functie `bingrtv` het kent (het deel achter het laatste dubbele punt). */
        fun uuid(id: String): String = id.substringAfterLast(':')
    }

    object Gate {
        /**
         * BingrTV is zichtbaar als de gebruiker het aan heeft, er minstens één server (aanbieder) is toegevoegd, het
         * actieve profiel geen kinderprofiel is en de lijst minstens één video heeft.
         */
        fun visible(enabled: Boolean, serverCount: Int, kidsProfile: Boolean, itemCount: Int): Boolean =
            enabled && serverCount > 0 && !kidsProfile && itemCount > 0

        /** Moet de lijst opgehaald worden? Zelfde voorwaarden, zonder dat er al video's hoeven te zijn. */
        fun mayFetch(enabled: Boolean, serverCount: Int, kidsProfile: Boolean): Boolean =
            enabled && serverCount > 0 && !kidsProfile
    }

    object Video {
        /** Zwakke apparaten (weinig geheugen) en de lichte modus kiezen de 1080p-variant als die er is, anders de 4K. */
        fun pick(video: String, videoHd: String?, light: Boolean): String =
            if (light && !videoHd.isNullOrBlank()) videoHd else video
    }

    object Watermark {
        /** Breedte van het logo als deel van de breedte van het videovlak. */
        const val WIDTH_FRACTION = 0.15f
        /** Marge vanaf boven en rechts als deel van de breedte van het videovlak. */
        const val MARGIN_FRACTION = 0.03f
        /** Dekking van het logo. */
        const val ALPHA = 0.58f
        /** Verhouding breedte:hoogte van het logo (viewBox 9895 x 2169). */
        const val LOGO_RATIO = 9895f / 2169f
        /** Verhouding van de video's van BingrTV. */
        const val VIDEO_RATIO = 16f / 9f

        /** [x], [y] = linkerbovenhoek van het logo ten opzichte van het speleroppervlak, [width] = breedte; alles in dezelfde eenheid als de invoer. */
        data class Place(val x: Float, val y: Float, val width: Float) {
            val height: Float get() = width / LOGO_RATIO
        }

        /**
         * Plek van het logo voor een speleroppervlak van [w] x [h]. Het videovlak is de video met [ratio] die in het oppervlak
         * past (gecentreerd, met zwarte balken); het logo staat rechtsboven in dat videovlak.
         */
        fun place(w: Float, h: Float, ratio: Float = VIDEO_RATIO): Place {
            if (!(w > 0f) || !(h > 0f) || !(ratio > 0f)) return Place(0f, 0f, 0f)
            val vw = minOf(w, h * ratio)
            val vh = vw / ratio
            val left = (w - vw) / 2f
            val top = (h - vh) / 2f
            val width = vw * WIDTH_FRACTION
            val margin = vw * MARGIN_FRACTION
            return Place(left + vw - margin - width, top + margin, width)
        }
    }

    object Session {
        /** Elke zoveel seconden kijktijd een event. */
        const val INTERVAL = 60
        /** Het scherm waar de video startte: Series (aflevering) of Live TV (kanaal). */
        fun surface(isSeries: Boolean): String = if (isSeries) "series" else "live"

        /** Is er [INTERVAL] seconden kijktijd bijgekomen sinds het laatste event? */
        fun due(seconds: Int, lastSent: Int): Boolean = seconds - lastSent >= INTERVAL

        /** Alleen toegestane tekens van de functie: letters, cijfers, spatie en , . - _ ; samengevouwen en op 40 tekens afgekapt. */
        fun device(manufacturer: String?, model: String?): String {
            val m = (manufacturer ?: "").trim()
            val d = (model ?: "").trim()
            // veel modellen beginnen al met het merk ("samsung SM-G991B"): dan niet dubbel
            val raw = when {
                m.isEmpty() -> d
                d.isEmpty() -> m
                d.startsWith(m, ignoreCase = true) -> d
                else -> "$m $d"
            }
            val sb = StringBuilder()
            for (ch in raw) {
                val ok = ch.isLetterOrDigit() && ch.code < 128 || ch == ' ' || ch == ',' || ch == '.' || ch == '-' || ch == '_'
                sb.append(if (ok) ch else ' ')
            }
            val clean = sb.toString().replace(Regex(" {2,}"), " ").trim()
            return clean.take(40).trim()
        }

        fun escape(s: String): String {
            val sb = StringBuilder(s.length + 2)
            for (c in s) when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c.code < 0x20 -> sb.append(String.format(Locale.ROOT, "\\u%04x", c.code))
                else -> sb.append(c)
            }
            return sb.toString()
        }

        /** Body van `{"action":"event", …}`; null als iets ontbreekt of de waarden niet kloppen. Geen account-id, geen e-mail. */
        fun eventBody(session: String, item: String, surface: String, platform: String, device: String, seconds: Int): String? {
            if (session.isBlank() || item.isBlank()) return null
            if (surface != "live" && surface != "series") return null
            if (platform != "android" && platform != "androidtv") return null
            val s = seconds.coerceAtLeast(0)
            return "{\"action\":\"event\",\"session\":\"" + escape(session) + "\",\"item\":\"" + escape(item) +
                "\",\"surface\":\"" + surface + "\",\"platform\":\"" + platform + "\",\"device\":\"" + escape(device) +
                "\",\"seconds\":" + s + "}"
        }
    }

    object Refresh {
        /** Zoveel ms voor het verlopen van de links vernieuwen we de lijst alvast. */
        const val MARGIN_MS = 10 * 60 * 1000L
        /** Standaard geldigheid als het antwoord geen `ttl` geeft (6 uur). */
        const val DEFAULT_TTL_SECONDS = 6 * 3600

        /** Geldigheid uit het antwoord: een zinnige waarde, anders de standaard. */
        fun ttl(seconds: Int?): Int = if (seconds != null && seconds in 60..(7 * 24 * 3600)) seconds else DEFAULT_TTL_SECONDS

        /** Moet de lijst vernieuwd worden? Nooit opgehaald, of de links verlopen binnenkort. */
        fun stale(fetchedAt: Long, ttlSeconds: Int, now: Long): Boolean =
            fetchedAt <= 0L || now < fetchedAt || now - fetchedAt >= ttlSeconds * 1000L - MARGIN_MS
    }
}
