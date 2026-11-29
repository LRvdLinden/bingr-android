package nl.lrvdlinden.bingr

/**
 * Build 197 (versie 1.1.3): nergens meer emoji. Profiel- en collectiesymbolen zijn pictogrammen met een gedeelde sleutel
 * (de symboolnamen die ook naar de server gaan); een oud opgeslagen of gesynchroniseerd emoji-teken wordt bij het lezen
 * omgezet naar zo'n sleutel. De bron bevat zelf geen emoji: alleen codepunten. Pure logica zonder Android, met
 * unittests (tools/test/Build197LogicTest.kt).
 */
object Build197Logic {
    object Avatar {
        /** De keuze in de kiezers, in vaste volgorde. */
        val keys: List<String> = listOf(
            "tv", "globe", "sportscourt", "crown", "flame", "film", "popcorn", "star", "gamecontroller", "moon.stars", "bolt",
            "heart", "waveform.path.ecg", "hare", "forward", "sparkle", "link", "bubble.left", "wifi", "umbrella", "play",
            "book.closed", "person", "paintbrush",
        )

        /** Eerste codepunt van een vroeger opgeslagen emoji -> sleutel. */
        private val legacy: Map<Int, String> = mapOf(
            0x1F4FA to "tv", 0x1F310 to "globe", 0x26BD to "sportscourt", 0x1F451 to "crown", 0x1F525 to "flame",
            0x1F3AC to "film", 0x1F37F to "popcorn", 0x2B50 to "star", 0x1F3AE to "gamecontroller", 0x1F319 to "moon.stars",
            0x26A1 to "bolt", 0x2764 to "heart", 0x1F3A7 to "waveform.path.ecg", 0x1F3B5 to "waveform.path.ecg",
            0x1F430 to "hare", 0x1F981 to "hare", 0x1F43C to "hare", 0x1F680 to "forward", 0x1F308 to "sparkle",
            0x1F984 to "sparkle", 0x1F517 to "link", 0x1F4AC to "bubble.left", 0x1F4F6 to "wifi", 0x2602 to "umbrella",
            0x25B6 to "play", 0x1F4D5 to "book.closed", 0x1F9F8 to "person", 0x1F3AD to "paintbrush",
            0x1F3C6 to "crown", 0x2615 to "heart",
        )

        /** Sleutel voor een opgeslagen symbool: sleutel of kidNN blijft, een oud emoji-teken wordt omgezet, de rest wordt "tv". */
        fun canonical(symbol: String): String = when {
            symbol in keys || symbol.startsWith("kid") -> symbol
            symbol.isEmpty() -> "tv"
            else -> legacy[symbol.codePointAt(0)] ?: "tv"
        }

        /** Is dit een oud emoji-teken (geen sleutel, geen kidNN)? */
        fun isLegacy(symbol: String): Boolean = symbol.isNotEmpty() && symbol !in keys && !symbol.startsWith("kid")
    }

    /** Programma-afbeelding uit de gids (XMLTV <icon src>). */
    object Images {
        /** Alleen een bruikbaar http(s)-adres (geen data:, geen lege of te lange tekst), anders null. */
        fun clean(src: String?): String? {
            val t = src?.trim() ?: return null
            if (t.isEmpty() || t.length > 600 || t.any { it.isWhitespace() }) return null
            val l = t.lowercase()
            return if (l.startsWith("http://") || l.startsWith("https://")) t else null
        }
    }

    /** Donkere tegel met een eigen kleur per zender (zonder programma-afbeelding), stabiel per naam. */
    object Tile {
        /** Tint als ARGB-getal: tint(naam) is altijd donker (waarde 0,24), tint per zendernaam gespreid over de kleurencirkel. */
        fun tint(name: String): Int {
            val h = ((name.trim().lowercase().hashCode().toLong() and 0x7fffffffL) % 360L).toInt()
            return hsv(h.toFloat(), 0.5f, 0.26f)
        }

        fun hsv(h: Float, s: Float, v: Float): Int {
            val c = v * s
            val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
            val m = v - c
            val (r, g, b) = when {
                h < 60f -> Triple(c, x, 0f)
                h < 120f -> Triple(x, c, 0f)
                h < 180f -> Triple(0f, c, x)
                h < 240f -> Triple(0f, x, c)
                h < 300f -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
            fun ch(f: Float) = ((f + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
        }
    }

    /** Dagenrij van de gids: dagen vóór vandaag iets donkerder dan de dagen erna. */
    object Days {
        fun isPast(offset: Int): Boolean = offset < 0
    }

    /** Zelfde bereiken als tools/check_no_emoji.py: emoji, pictogrammen, symbolen, variatiekeuze en vlag-indicatoren. */
    fun hasEmoji(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            if (cp in 0x1F000..0x1FFFF || cp in 0xE0020..0xE007F || cp in 0x2600..0x27BF || cp in 0x2300..0x23FF ||
                cp in 0x2B00..0x2BFF || cp in 0x2900..0x297F || cp in 0x25A0..0x25FF || cp in 0x2194..0x21FF ||
                cp == 0x203C || cp == 0x2049 || cp == 0x2122 || cp == 0x2139 || cp == 0x24C2 || cp == 0x3030 ||
                cp == 0x303D || cp == 0x3297 || cp == 0x3299 || cp == 0xFE0F || cp == 0x200D || cp == 0x20E3) return true
        }
        return false
    }
}
