package nl.lrvdlinden.bingr

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.Collator
import java.util.Locale

/** Een audio- of ondertitelspoor uit een stream (beide engines). */
data class MediaTrack(val id: String, val name: String, val lang: String? = null)

/**
 * Standaard audio- en ondertiteltaal (Mijn Bingr → Speler).
 * Wordt toegepast zodra een stream zijn sporen bekendmaakt, in beide engines.
 */
object TrackPreferences {
    const val audioKey = "player.audioLanguage"       // "" = zoals de stream
    const val subtitleKey = "player.subtitleLanguage" // "" = de app-taal; oud "off" = automatische ondertitels uit

    /** Verhoogt bij elke wijziging zodat Compose opnieuw tekent. */
    private var version by mutableStateOf(0)

    var audio: String
        get() { version; return Prefs.string(audioKey) ?: "" }
        set(v) { Prefs.put(audioKey, v); version++ }

    var subtitle: String
        get() { version; return Prefs.string(subtitleKey) ?: "" }
        set(v) { Prefs.put(subtitleKey, v); version++ }

    // MARK: build 59: voorkeurstalen en automatische ondertitels

    /** Prefs-sleutel van de ondertitelstand (gesynchroniseerd als `settings.shared.autoSubtitles`). */
    const val autoSubtitlesKey = "player.autoSubtitles"
    const val AUTO_OFF = "off"
    const val AUTO_WHEN_NEEDED = "whenNeeded"
    const val AUTO_ALWAYS = "always"
    /** Audio "zoals de stream": niets automatisch kiezen. */
    const val STREAM = "stream"

    /** Taal van de app als ISO 639-1 ("zh-Hans" → "zh"). */
    val appLanguage: String get() = Localizer.language.take(2).lowercase()

    /**
     * Automatische ondertitels: "off", "whenNeeded" (standaard) of "always". Oude waarde (bool "autoSubtitles"
     * van vóór build 59): aan = "always", uit = de nieuwe standaard.
     */
    var autoSubtitles: String
        get() {
            version
            Prefs.string(autoSubtitlesKey)?.let { normalizedMode(it)?.let { m -> return m } }
            if (Prefs.bool("autoSubtitles", false)) return AUTO_ALWAYS
            // build 60: oud "Standaard ondertiteltaal: Uit" (vóór build 59) = geen automatische ondertitels (docs/ACCOUNT.md)
            return if (Prefs.string(subtitleKey) == "off") AUTO_OFF else AUTO_WHEN_NEEDED
        }
        set(v) { Prefs.put(autoSubtitlesKey, normalizedMode(v) ?: AUTO_WHEN_NEEDED); version++ }

    /** Stand uit de sync (string, of bool van een oudere app) → "off" / "whenNeeded" / "always"; null = onbekend. */
    fun normalizedMode(v: String?): String? = when (v?.trim()?.lowercase()) {
        "off", "none", "never" -> AUTO_OFF
        "whenneeded", "when_needed", "auto", "needed" -> AUTO_WHEN_NEEDED
        "always", "on" -> AUTO_ALWAYS
        "true", "1" -> AUTO_ALWAYS
        "false", "0" -> AUTO_WHEN_NEEDED
        else -> null
    }

    /** Voorkeurs-audiotaal: ingesteld, anders de taal van de app; null = "zoals de stream". */
    val preferredAudio: String?
        get() = when (val a = audio) {
            STREAM -> null
            "" -> appLanguage
            else -> a
        }

    /** Voorkeurs-ondertiteltaal: ingestelde taal, anders de taal van de app. */
    val preferredSubtitle: String
        get() = subtitle.takeIf { it.length in 2..3 && it != "off" } ?: appLanguage

    /** ISO 639-1 van een spoor (taalcode van de stream, anders herkend aan de naam); null = onbekend. */
    fun codeOf(t: MediaTrack): String? {
        val l = t.lang?.lowercase()?.split('-', '_')?.firstOrNull()?.takeIf { it.isNotEmpty() && it != "und" }
        if (l != null) {
            if (l.length == 2) return l
            languages.firstOrNull { l in it.second }?.let { return it.first }
        }
        return languages.map { it.first }.firstOrNull { matches(t, it) }
    }

    /** Talen die je kunt kiezen (ISO 639-1) met hun ISO 639-2-varianten (zoals streams ze vaak noemen). */
    val languages: List<Pair<String, List<String>>> = listOf(
        "nl" to listOf("nld", "dut", "vlaams", "flemish"), "en" to listOf("eng"), "de" to listOf("deu", "ger"),
        "fr" to listOf("fra", "fre"), "es" to listOf("spa", "esp", "castellano", "latino"), "it" to listOf("ita"),
        "pt" to listOf("por", "brazil", "brasil"), "tr" to listOf("tur"), "ar" to listOf("ara"), "pl" to listOf("pol"),
        "zh" to listOf("zho", "chi", "chs", "cht", "mandarin", "cantonese"), "ja" to listOf("jpn"),
        "ko" to listOf("kor"), "ru" to listOf("rus"), "uk" to listOf("ukr"), "hi" to listOf("hin"), "sv" to listOf("swe"),
        "da" to listOf("dan"), "no" to listOf("nor", "nob", "nno"), "fi" to listOf("fin"), "el" to listOf("ell", "gre"),
        "he" to listOf("heb"), "hu" to listOf("hun"), "cs" to listOf("ces", "cze"), "ro" to listOf("ron", "rum"),
        "bg" to listOf("bul"), "hr" to listOf("hrv"), "sr" to listOf("srp"), "fa" to listOf("fas", "per"),
        "ur" to listOf("urd"), "th" to listOf("tha"), "vi" to listOf("vie"), "id" to listOf("ind"),
        "ms" to listOf("msa", "may"), "ta" to listOf("tam"), "pa" to listOf("pan"), "bn" to listOf("ben"),
        "sq" to listOf("sqi", "alb"), "ku" to listOf("kur"), "so" to listOf("som"),
    )

    private fun alts(code: String): List<String> = languages.firstOrNull { it.first == code }?.second ?: emptyList()

    /** Taalnaam in de taal van de app. */
    fun name(code: String): String {
        val loc = Localizer.locale
        val n = Locale(code).getDisplayLanguage(loc)
        if (n.isNullOrBlank()) return code
        return n.replaceFirstChar { if (it.isLowerCase()) it.titlecase(loc) else it.toString() }
    }

    /**
     * Build 197: geen vlag-emoji meer. De taal staat als naam in de lijst; een landkeuze is hier nooit aan de orde,
     * want een taal is geen land.
     */
    fun label(code: String): String = name(code)

    /** Talen alfabetisch op naam. */
    val sortedCodes: List<String>
        get() {
            val col = Collator.getInstance(Localizer.locale).apply { strength = Collator.PRIMARY }
            return languages.map { it.first }.sortedWith { a, b -> col.compare(name(a), name(b)) }
        }

    /** Past een spoor bij deze taal? Kijkt naar de taalcode (ExoPlayer) en naar de naam (VLC: "Dutch - [Nederlands]"). */
    fun matches(t: MediaTrack, code: String): Boolean {
        val l = t.lang?.lowercase()
        if (!l.isNullOrEmpty()) {
            val base = l.split('-', '_').firstOrNull() ?: ""
            if (base == code || base in alts(code)) return true
        }
        val n = t.name.lowercase()
        val words = n.split(Regex("[^\\p{L}]+")).filter { it.isNotEmpty() }.toSet()
        val needles = mutableListOf(code)
        needles += alts(code)
        for (id in listOf("en", code, Localizer.language)) {
            val s = Locale(code).getDisplayLanguage(Locale(id)).lowercase()
            if (s.isNotBlank() && s != code) needles += s
        }
        return needles.any { s -> if (s.length <= 3) s in words else n.contains(s) }
    }
}
