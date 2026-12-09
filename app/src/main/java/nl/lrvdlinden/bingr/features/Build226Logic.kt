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

    /**
     * Build 227: delen en openen van een BingrTV-serie: `https://bingr.online/titel/?btv=<uuid>` (universele link en deelpagina)
     * en `bingr://bingrtv?id=<uuid>`. Geeft alleen een geldige uuid terug; al het andere is "geen BingrTV-link".
     */
    object Link {
        private val UUID = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

        /** De uuid in kleine letters als [value] er een is, anders null. */
        fun validUuid(value: String?): String? {
            val v = value?.trim() ?: return null
            return if (UUID.matches(v)) v.lowercase(Locale.ROOT) else null
        }

        /** De link die de deelknop deelt. */
        fun url(uuid: String): String = "https://bingr.online/titel/?btv=" + uuid.lowercase(Locale.ROOT)

        /**
         * Uuid uit een link. [btv] = waarde van `btv` (https) en [id] = waarde van `id` (bingr://bingrtv); [scheme], [host] en [path]
         * zoals Android ze geeft. Geen BingrTV-link of een ongeldige uuid = null.
         */
        fun parse(scheme: String?, host: String?, path: String?, btv: String?, id: String?): String? {
            val s = scheme?.lowercase(Locale.ROOT)
            val h = host?.lowercase(Locale.ROOT)
            return when (s) {
                "https", "http" -> {
                    val p = (path ?: "").lowercase(Locale.ROOT)
                    if ((h == "bingr.online" || h == "www.bingr.online") && (p == "/titel" || p.startsWith("/titel/"))) validUuid(btv) else null
                }
                "bingr" -> if (h == "bingrtv") validUuid(id) else null
                else -> null
            }
        }
    }

    object Pin {
        /** Build 227: [pinned] (de eerste BingrTV-zender) staat bovenaan [list]; null = niets vastpinnen; nooit dubbel. */
        fun <T> first(list: List<T>, pinned: T?): List<T> =
            if (pinned == null) list else listOf(pinned) + list.filter { it != pinned }

        /** Build 230: alle [pinned] BingrTV-zenders (al op volgorde) bovenaan [list]; nooit dubbel. */
        fun <T> all(list: List<T>, pinned: List<T>): List<T> =
            if (pinned.isEmpty()) list else pinned + list.filter { it !in pinned }

        /**
         * Build 230: volgorde van de BingrTV-video's in de gids, oud naar nieuw: eerst `sort` oplopend, bij gelijke `sort`
         * de omgekeerde serverlijst (de server geeft de nieuwste eerst).
         */
        fun <T> guideOrder(items: List<T>, sortOf: (T) -> Int): List<T> =
            items.withIndex().sortedWith(compareBy<IndexedValue<T>> { sortOf(it.value) }.thenByDescending { it.index }).map { it.value }
    }

    /**
     * Build 230: BingrTV is één zender met een nagebootst dagschema (zoals een echte zender): de (al geordende) video's krijgen
     * elk een even lang blok van de dag, in volgorde; het laatste blok loopt door tot het einde van de dag.
     */
    object Schedule {
        data class Slot(val index: Int, val start: Long, val end: Long)

        fun slots(count: Int, dayStart: Long, nextDayStart: Long): List<Slot> {
            if (count <= 0 || nextDayStart <= dayStart) return emptyList()
            val minutes = maxOf(1, 1440 / count)
            return (0 until count).map { k ->
                Slot(k, dayStart + k * minutes * 60_000L, if (k == count - 1) nextDayStart else dayStart + (k + 1) * minutes * 60_000L)
            }
        }

        fun nowSlot(slots: List<Slot>, now: Long): Slot? = slots.firstOrNull { it.start <= now && now < it.end }
    }

    object Poster {
        /** Een link uit de lijst: alleen een http(s)-adres telt, anders null (ook bij een lege tekst of JSON-null). */
        fun clean(url: String?): String? = if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) url else null

        /** Series (rij, detail, Verder kijken, Mijn lijst) tonen de 2:3 poster als die er is, anders de cover; Live TV altijd de cover. */
        fun forSeries(poster: String?, cover: String?): String? = clean(poster) ?: clean(cover)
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

    /**
     * Alleen lokaal op dit apparaat (Prefs-sleutel [PREF_KEY], nooit account, cloud-sync, TMDB of Trakt): afspeelvoortgang per
     * video (hervatten en Verder kijken) en Mijn lijst. Opslag als tekst met een regel per item, velden gescheiden door een tab:
     * `p`, id, fractie, positie (s), bijgewerkt (ms), titel, cover en `m`, video-id.
     */
    object Local {
        const val PREF_KEY = "bingrtv_local_v1"
        /** Vanaf deze fractie telt een video als gezien (geen hervatpunt, niet meer in Verder kijken). */
        const val WATCHED_FRACTION = 0.95
        /** Onder deze fractie is er niets om te hervatten. */
        const val MIN_FRACTION = 0.02
        /** Voortgang bewaren: elke 10 s tijdens het kijken (en bij stoppen). */
        const val SAVE_INTERVAL_MS = 10_000L
        const val MAX_ENTRIES = 100
        const val MAX_LIST = 200

        data class Entry(val id: String, val fraction: Double, val position: Double, val updated: Long, val title: String, val artwork: String?)
        /** Build 228: [watched] = id's (btv:e:/btv:l:) van afleveringen en video's die uitgekeken zijn (blijft staan, ook als de voortgang weg is). */
        data class State(val progress: List<Entry>, val myList: List<String>, val watched: List<String> = emptyList())

        val EMPTY = State(emptyList(), emptyList())

        fun isWatched(fraction: Double): Boolean = fraction >= WATCHED_FRACTION
        fun isUnfinished(fraction: Double): Boolean = fraction >= MIN_FRACTION && fraction < WATCHED_FRACTION

        /** Fractie (0...1) om mee te hervatten: 0 bij niets bewaard, bijna begin of gezien. */
        fun resumeFraction(e: Entry?): Double = if (e != null && isUnfinished(e.fraction)) e.fraction else 0.0

        /** Is het weer tijd om de voortgang te bewaren? (Ook bij een klok die terugsprong.) */
        fun due(lastMs: Long, now: Long): Boolean = now < lastMs || now - lastMs >= SAVE_INTERVAL_MS

        fun remove(list: List<Entry>, id: String): List<Entry> = list.filter { it.id != id }

        /**
         * Nieuwe voortgang van [e]: gezien (vanaf 95%) haalt het item weg; bijna nog niet begonnen laat de lijst zoals hij was;
         * anders vervangt het de oude waarde. Nieuwste bovenaan, hooguit [MAX_ENTRIES].
         */
        fun record(list: List<Entry>, e: Entry): List<Entry> {
            if (isWatched(e.fraction)) return remove(list, e.id)
            if (e.fraction < MIN_FRACTION) return list
            val out = ArrayList<Entry>(list.size + 1)
            out.add(e)
            for (x in list) if (x.id != e.id) out.add(x)
            return out.sortedByDescending { it.updated }.take(MAX_ENTRIES)
        }

        /** Onafgemaakte video's voor Verder kijken: alleen die nog in de lijst van BingrTV staan ([known] = video-id's), nieuwste eerst. */
        fun continueList(list: List<Entry>, known: Set<String>, limit: Int = 20): List<Entry> =
            list.filter { isUnfinished(it.fraction) && Ids.uuid(it.id) in known }.sortedByDescending { it.updated }.take(limit)

        /** Mijn lijst: [uuid] erbij (vooraan) of eruit. */
        fun setListed(list: List<String>, uuid: String, on: Boolean): List<String> {
            val rest = list.filter { it != uuid }
            return if (on) (listOf(uuid) + rest).take(MAX_LIST) else rest
        }

        const val MAX_WATCHED = 500

        /** Build 228: [id] als gezien bewaren (vooraan, nooit dubbel, hooguit [MAX_WATCHED]). */
        fun markWatched(list: List<String>, id: String): List<String> = (listOf(id) + list.filter { it != id }).take(MAX_WATCHED)

        /** Build 228: [id] weer als niet gezien (bijvoorbeeld bij opnieuw beginnen te kijken). */
        fun unmarkWatched(list: List<String>, id: String): List<String> = if (id in list) list.filter { it != id } else list

        private fun clean(s: String): String = s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

        fun encode(state: State): String {
            val sb = StringBuilder()
            for (e in state.progress) {
                sb.append("p\t").append(clean(e.id)).append('\t').append(e.fraction).append('\t').append(e.position).append('\t')
                    .append(e.updated).append('\t').append(clean(e.title)).append('\t').append(clean(e.artwork ?: "")).append('\n')
            }
            for (m in state.myList) sb.append("m\t").append(clean(m)).append('\n')
            for (w in state.watched) sb.append("w\t").append(clean(w)).append('\n')
            return sb.toString()
        }

        /** Tekst terug naar de toestand; kapotte regels worden overgeslagen, null of leeg geeft een lege toestand. */
        fun decode(text: String?): State {
            if (text.isNullOrBlank()) return EMPTY
            val progress = ArrayList<Entry>()
            val mine = ArrayList<String>()
            val seen = ArrayList<String>()
            for (line in text.split('\n')) {
                if (line.isEmpty()) continue
                val f = line.split('\t', limit = 7)
                if (f[0] == "p" && f.size >= 6) {
                    val fraction = f[2].toDoubleOrNull()
                    val position = f[3].toDoubleOrNull()
                    val updated = f[4].toLongOrNull()
                    if (f[1].isEmpty() || fraction == null || position == null || updated == null) continue
                    progress.add(Entry(f[1], fraction, position, updated, f[5], if (f.size >= 7 && f[6].isNotEmpty()) f[6] else null))
                } else if (f[0] == "m" && f.size >= 2 && f[1].isNotEmpty()) {
                    mine.add(f[1])
                } else if (f[0] == "w" && f.size >= 2 && f[1].isNotEmpty()) {
                    seen.add(f[1])
                }
            }
            return State(progress, mine, seen)
        }
    }
}
