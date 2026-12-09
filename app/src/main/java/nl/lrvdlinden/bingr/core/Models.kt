package nl.lrvdlinden.bingr

import kotlinx.serialization.Serializable
import java.util.UUID

// Alle code van de Android-app staat in één package (nl.lrvdlinden.bingr); mappen zijn alleen ordening.
// Tijden zijn epoch-milliseconden (Long), URL's zijn Strings.

@Serializable
enum class PlaylistKind(val raw: String) {
    M3U("M3U / M3U8"), XTREAM("Xtream Codes"), STALKER("Stalker / MAC-portal"),
    PLEX("Plex"), JELLYFIN("Jellyfin"), EMBY("Emby"), STREMIO("Stremio"),
    /** Build 179: WebDAV-map als bron (films en series, geen live tv) */
    WEBDAV("WebDAV");

    val title: String
        get() = when (this) {
            M3U -> "M3U"; XTREAM -> "Xtream"; STALKER -> L("MAC portal"); else -> raw
        }
    val isMediaServer: Boolean get() = this in setOf(PLEX, JELLYFIN, EMBY, STREMIO, WEBDAV)
}

/**
 * Avatar van een profiel/bron: pictogram op een kleurverloop (Netflix-stijl; sinds build 197 geen emoji meer), of een getekend figuurtje
 * ([symbol] begint met "kid": res/drawable-nodpi/kid01.png … kid16.png, zie [avatarDrawable]).
 */
@Serializable
data class PlaylistAvatar(val symbol: String = "tv", val colorIndex: Int = 0) {
    /** Getekend figuurtje (kid01…kid16) in plaats van een pictogram */
    val isIllustration: Boolean get() = symbol.startsWith("kid")

    companion object {
        /** Getekende figuurtjes (res/drawable-nodpi/kid01.png …), te kiezen als profielafbeelding. */
        val illustrations: List<String> = (1..16).map { String.format(java.util.Locale.ROOT, "kid%02d", it) }
        /** Sleutels van de pictogrammen (zie [AvatarIcons]); een oud opgeslagen emoji-teken wordt bij het tonen omgezet. */
        val symbols: List<String> get() = Build197Logic.Avatar.keys
        val palettes: List<Pair<Long, Long>> = listOf(
            0xFFE50914 to 0xFF7A0008, 0xFF2563EB to 0xFF1E1B4B, 0xFF10B981 to 0xFF064E3B, 0xFFF59E0B to 0xFF9A3412,
            0xFFA855F7 to 0xFF3B0764, 0xFFEC4899 to 0xFF831843, 0xFF14B8A6 to 0xFF0C4A6E, 0xFF64748B to 0xFF0F172A
        )
        fun random() = PlaylistAvatar(symbols.random(), palettes.indices.random())
        /** Willekeurig getekend figuurtje (kinderprofiel). */
        fun randomIllustration() = PlaylistAvatar(illustrations.random(), palettes.indices.random())
    }
}

/**
 * Kijkprofiel ("Wie kijkt er?"). Alle profielen gebruiken dezelfde server(s) van het hoofdaccount,
 * maar hebben elk hun eigen Mijn lijst, favorieten, voortgang, bekeken, recente zenders, geschiedenis,
 * kijkvoorkeuren, pincode en leeftijdsgrens (= ViewerProfile in Models.swift).
 * Foto: [Store.photo] met [id]. Pincode: [ParentalControl.hasPIN] (profiel).
 */
@Serializable
data class ViewerProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val avatar: PlaylistAvatar = PlaylistAvatar.random(),
    /** Leeftijdsfilter (null = geen), bijv. 12 voor een kinderprofiel */
    val ageLimit: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    // Persoonlijke kijkvoorkeuren (null = nog niet ingesteld)
    val autoSubtitles: Boolean? = null,
    /** OpenSubtitles-standaardtaal ("" = alle talen) */
    val subtitleLanguage: String? = null,
    /** standaard audiotaal in de stream ("" = zoals de stream) */
    val audioLanguage: String? = null,
    /** standaard ondertitelspoor in de stream ("" / "off" / code) */
    val streamSubtitleLanguage: String? = null,
    /** Kinderprofiel: alleen kinderinhoud (standaard t/m 12 jaar) */
    val isKids: Boolean? = null,
    /** Accentkleur van dit profiel (build 54): "red", "blue", "green", "purple", "orange" of "pink"; null = rood */
    val accentColor: String? = null,
    /** Automatische ondertitels (build 59): "off", "whenNeeded" of "always"; null = niet ingesteld */
    val autoSubtitleMode: String? = null,
) {
    /** Build 153: naam zoals getoond (pipe-aanduidingen als "┃NL┃" weg). */
    val displayName: String get() = ContentLanguage.plainName(name)
    /** Ondertitelstand van dit profiel; een oude aan/uit-keuze (vóór build 59) telt als "always". */
    val subtitleMode: String? get() = autoSubtitleMode ?: if (autoSubtitles == true) TrackPreferences.AUTO_ALWAYS else null
    val kids: Boolean get() = isKids ?: false
    /** Leeftijdsgrens die echt geldt (kinderprofiel zonder grens = t/m 12) */
    val effectiveAgeLimit: Int? get() = ageLimit ?: if (kids) 12 else null
    /** Streng filteren (alleen zeker geschikte titels): kinderprofiel of grens t/m 12 */
    val strictAgeFilter: Boolean get() = kids || (effectiveAgeLimit ?: 99) <= 12
}

/** Een bron/profiel. Wachtwoord staat apart in [Store.secret] onder [passwordKey]. */
@Serializable
data class PlaylistSource(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: PlaylistKind,
    val avatar: PlaylistAvatar = PlaylistAvatar.random(),
    val m3uURL: String = "",
    val epgURL: String = "",
    val serverURL: String = "",
    val username: String = "",
    val macAddress: String = "",
    val preferHLS: Boolean = false,
    /** Verouderd (van vóór de kijkprofielen): leeftijdsfilter staat nu op [ViewerProfile.ageLimit]. Alleen nog voor migratie. */
    val ageLimit: Int? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Terugkijk-correctie per zender in minuten (−120…120), gedeeld met iOS en de website (build 51). */
    val catchupOffsets: Map<String, Int> = emptyMap(),
) {
    val passwordKey: String get() = "playlist.$id.password"
    /** Build 153: naam zoals getoond (pipe-aanduidingen als "┃NL┃" weg). */
    val displayName: String get() = ContentLanguage.plainName(name)
}

@Serializable
enum class MediaType { LIVE, MOVIE, SERIES, EPISODE }

@Serializable
data class Channel(
    val id: String,
    val name: String,
    val logo: String? = null,
    val group: String = "",
    val streamURL: String? = null,
    val epgID: String? = null,
    val number: Int? = null,
    val catchupDays: Int = 0,
    /** Stalker: commando om een link te genereren */
    val stalkerCmd: String? = null,
    /** Build 128: server van deze zender als die niet de actieve is (null = de actieve server). */
    val sourceID: String? = null,
    /** Build 171: radiozender volgens de server (Xtream `radio_streams`, M3U `radio="true"`). */
    val radio: Boolean = false,
    /** Build 178: M3U-terugkijken: catchup-type (kleine letters) en catchup-source (sjabloon); null = niet opgegeven */
    val catchupType: String? = null,
    val catchupSource: String? = null,
    /** Build 194: terugkijken via een tweeling (zelfde zender met catch-up op dezelfde server, zie Build194Logic.Twin): id, stream en commando van de tweeling. Live blijft deze zender. */
    val replayID: String? = null,
    val replayStreamURL: String? = null,
    val replayCmd: String? = null,
) {
    /** Build 194: de zender waarmee terugkijken gebouwd wordt: de tweeling als die er is, anders deze zelf. */
    val replayView: Channel get() = if (replayID == null) this else copy(id = replayID, streamURL = replayStreamURL, stalkerCmd = replayCmd, replayID = null)

    /** Build 153: naam zoals de app hem toont ("┃NL┃ NPO 1 HD" → "NPO 1"); [name] blijft voor sleutels, id's en afspelen. */
    val displayName: String get() = ContentLanguage.channelTitle(name)
}

@Serializable
data class Movie(
    val id: String,
    val title: String,
    val year: Int? = null,
    val poster: String? = null,
    val group: String = "",
    val streamURL: String? = null,
    val imdbID: String? = null,
    val rating: Double? = null,
    val plot: String? = null,
    val addedAt: Long? = null,
    val stalkerCmd: String? = null,
    val xtreamVodID: Int? = null,
    /** Build 128: server van deze film als die niet de actieve is (null = de actieve server). */
    val sourceID: String? = null,
    /** Build 154: TMDB-id van de server (Xtream `tmdb`/`tmdb_id`), voor de inhoudssleutels van "gezien" en Trakt. */
    val tmdbID: String? = null,
) {
    /** Build 153: titel zoals de app hem toont (taal- en pipe-aanduidingen weg); [title] blijft voor sleutels en matchen. */
    val displayTitle: String get() = ContentLanguage.displayTitle(title)
}

@Serializable
data class Series(
    val id: String,
    val title: String,
    val year: Int? = null,
    val poster: String? = null,
    val group: String = "",
    val imdbID: String? = null,
    val plot: String? = null,
    val rating: Double? = null,
    /** ID bij Plex/Jellyfin/Emby/Stremio (afleveringen worden later opgehaald) */
    val remoteID: String? = null,
    val xtreamSeriesID: Int? = null,
    /** Bij M3U zitten afleveringen al in de lijst */
    val episodes: List<Episode> = emptyList(),
    /** Build 111: laatst toegevoegd/bijgewerkt op de server (Xtream `last_modified`, epoch-ms), voor "Nieuw toegevoegd" */
    val addedAt: Long? = null,
    /** Build 128: server van deze serie als die niet de actieve is (null = de actieve server). */
    val sourceID: String? = null,
    /** Build 154: TMDB-id van de server (Xtream `tmdb`/`tmdb_id`). */
    val tmdbID: String? = null,
) {
    /** Build 153: titel zoals de app hem toont; [title] blijft voor sleutels en matchen. */
    val displayTitle: String get() = ContentLanguage.displayTitle(title)
}

@Serializable
data class Episode(
    val id: String,
    val seriesID: String,
    val season: Int,
    val number: Int,
    val title: String,
    val streamURL: String? = null,
    val still: String? = null,
    val plot: String? = null,
    val durationSeconds: Int? = null,
) {
    /** Build 153: titel zoals de app hem toont. */
    val displayTitle: String get() = ContentLanguage.displayTitle(title)
}

@Serializable
data class EPGProgram(
    val channelID: String,
    val title: String,
    val description: String? = null,
    val start: Long,
    val end: Long,
    /** Build 178: terug te kijken volgens de server (Xtream has_archive); null = onbekend (dan de termijn van de zender) */
    val archive: Boolean? = null,
    /** Build 197: afbeelding van het programma (XMLTV <icon src>), alleen een http(s)-adres; null = geen. Oude caches hebben hem niet (default null). */
    val image: String? = null,
) {
    val id: String get() = "$channelID-${start / 1000}"
    /** Build 153: titel zoals de app hem toont (taal- en pipe-aanduidingen weg). */
    val displayTitle: String get() = ContentLanguage.displayTitle(title)
    val isNow: Boolean get() { val n = System.currentTimeMillis(); return start <= n && n < end }
    val progress: Double get() {
        val total = (end - start).toDouble(); if (total <= 0) return 0.0
        return ((System.currentTimeMillis() - start) / total).coerceIn(0.0, 1.0)
    }
}

/** Inhoud van één geladen afspeellijst. */
@Serializable
data class Library(
    val channels: List<Channel> = emptyList(),
    val movies: List<Movie> = emptyList(),
    val series: List<Series> = emptyList(),
    /** key = epgID of channel.id */
    val epg: Map<String, List<EPGProgram>> = emptyMap(),
    /**
     * Build 149: items uit verborgen categorieën die niet zijn ingelezen (niet in het geheugen en niet in de cache), per
     * "live|groep", "movie|groep" of "series|groep" het aantal. Gaat zo'n categorie weer aan, dan wordt de server opnieuw
     * opgehaald ([Playlists]).
     */
    val hiddenGroups: Map<String, Int> = emptyMap(),
) {
    /** Build 149: aantal niet ingelezen items van een soort ("live", "movie", "series"). */
    fun hiddenCount(kind: String): Int { var n = 0; val p = "$kind|"; for ((k, v) in hiddenGroups) if (k.startsWith(p)) n += v; return n }
    /** Build 149: namen van de niet ingelezen categorieën van een soort. */
    fun hiddenGroupNames(kind: String): List<String> { val p = "$kind|"; return hiddenGroups.keys.filter { it.startsWith(p) }.map { it.substring(p.length) } }

    // Build 56: één keer uitrekenen per bibliotheek (werd bij elke aanroep, ook tijdens het tekenen, over de hele lijst gedaan)
    val channelGroups: List<String> by lazy { channels.map { it.group }.distinct() }
    val movieGroups: List<String> by lazy { movies.map { it.group }.distinct() }
    val seriesGroups: List<String> by lazy { series.map { it.group }.distinct() }

    /** Wat nu speelt: binair zoeken in de (op starttijd gesorteerde) gids van de zender. */
    fun nowPlaying(c: Channel): EPGProgram? {
        val list = epg[c.epgID ?: c.id] ?: return null
        val i = EPGIndex.indexAt(list, System.currentTimeMillis())
        return if (i >= 0 && list[i].isNow) list[i] else null
    }
    fun upcoming(c: Channel, count: Int = 6): List<EPGProgram> {
        val list = epg[c.epgID ?: c.id] ?: return emptyList()
        val now = System.currentTimeMillis()
        val i = EPGIndex.firstEndingAfter(list, now)
        if (i < 0) return emptyList()
        return list.subList(i, minOf(list.size, i + count)).filter { it.end > now }
    }
    val isEmpty: Boolean get() = channels.isEmpty() && movies.isEmpty() && series.isEmpty()
}

/** Eén afspeelbaar item, met alles wat Trakt/OpenSubtitles nodig hebben. */
data class PlayableItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val url: String? = null,
    val type: MediaType,
    val imdbID: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val artwork: String? = null,
    val stalkerCmd: String? = null,
    /** 0...1 */
    val resumeAt: Double = 0.0,
    /** Stremio: "movie|tt123" of "series|tt123:1:2" */
    val stremio: String? = null,
    /** Kanaal (catch-up/timeshift en zappen) */
    val channelID: String? = null,
    /** Afleveringen: id van de serie (voor "aflevering bekeken" per profiel en de volgende aflevering) */
    val seriesID: String? = null,
    /** Build 128: server waarop dit item staat als dat niet de actieve is (afspelen zonder te wisselen) */
    val sourceID: String? = null,
    /** Build 154: TMDB-id (film of serie) en jaar, voor de inhoudssleutels van "gezien" en `ids` naar Trakt */
    val tmdbID: String? = null,
    val year: Int? = null,
    /** Build 194: terugkijken uit de gids: begin en einde van het programma (epoch-ms), voor spoelen met de lengte uit de gids */
    val replayStart: Long? = null,
    val replayEnd: Long? = null,
) {
    /** Build 153: titel zoals de app hem toont (zender: opgeschoonde zendernaam); [title] blijft voor sleutels. */
    val displayTitle: String get() = if (type == MediaType.LIVE) ContentLanguage.channelTitle(title) else ContentLanguage.displayTitle(title)
    /** Build 153: ondertitel zoals getoond (bij catch-up de zendernaam). */
    val displaySubtitle: String? get() = subtitle?.let { if (type == MediaType.LIVE) ContentLanguage.channelTitle(it) else ContentLanguage.displayTitle(it) }
}

/** Wat op een detailpagina getoond wordt. */
sealed class DetailTarget {
    data class MovieT(val movie: Movie) : DetailTarget()
    data class SeriesT(val series: Series) : DetailTarget()
    val id: String get() = when (this) { is MovieT -> movie.id; is SeriesT -> series.id }
    val title: String get() = when (this) { is MovieT -> movie.title; is SeriesT -> series.title }
    /** Build 153: titel zoals de app hem toont. */
    val displayTitle: String get() = ContentLanguage.displayTitle(title)
    val poster: String? get() = when (this) { is MovieT -> movie.poster; is SeriesT -> series.poster }
    val group: String get() = when (this) { is MovieT -> movie.group; is SeriesT -> series.group }
    val rating: Double? get() = when (this) { is MovieT -> movie.rating; is SeriesT -> series.rating }
    val year: Int? get() = when (this) { is MovieT -> movie.year; is SeriesT -> series.year }
    val isSeries: Boolean get() = this is SeriesT
    /** Build 128: server van deze titel als die niet de actieve is (null = de actieve server). */
    val sourceID: String? get() = when (this) { is MovieT -> movie.sourceID; is SeriesT -> series.sourceID }
}

@Serializable
data class TitleMetadata(
    val imdbID: String,
    val title: String,
    val year: String? = null,
    val rated: String? = null,
    val runtime: String? = null,
    val genre: String? = null,
    val director: String? = null,
    val actors: String? = null,
    val plot: String? = null,
    val poster: String? = null,
    val imdbRating: String? = null,
    val imdbVotes: String? = null,
    val type: String? = null,
    val totalSeasons: Int? = null,
    val trailerYouTubeID: String? = null,
    val traktSlug: String? = null,
)

// --- Opgeslagen gebruikersgegevens -------------------------------------------------

@Serializable
data class ProgressEntry(
    val fraction: Double,
    val position: Double,
    val updated: Long,
    val title: String,
    val artwork: String? = null,
    val playlistID: String? = null,
    /** Van welk kijkprofiel (null = van vóór de profielen → hoort bij het hoofdaccount) */
    val profileID: String? = null,
    /** Build 229 (BingrTV): serie-uuid (of video-uuid van een losse video), seizoen en aflevering; extra velden van de sync, alleen voor `playlistID` "bingrtv". */
    val show: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
) {
    /** Build 153: titel zoals de app hem toont. */
    val displayTitle: String get() = ContentLanguage.displayTitle(title)
}

/** Aanpassingen van de gebruiker op een afspeellijst. */
@Serializable
data class Customization(
    /** item-id of "group:<naam>" → nieuwe naam */
    val renamed: Map<String, String> = emptyMap(),
    /** item-id of "group:<naam>" */
    val hidden: Set<String> = emptySet(),
    /** groepen in eigen volgorde (live) */
    val groupOrder: List<String> = emptyList(),
    /** groep → kanaal-id's */
    val channelOrder: Map<String, List<String>> = emptyMap(),
    /** groep → doelgroep */
    val merged: Map<String, String> = emptyMap(),
) {
    companion object { fun groupKey(g: String) = "group:$g" }
}

@Serializable
data class ParentalSettings(
    val enabled: Boolean = false,
    /** "<playlistID>|<groep>" */
    val lockedGroups: Set<String> = emptySet(),
    val autoLockAdult: Boolean = true,
)

@Serializable
data class ProgramReminder(
    /** "<zender>-<start in s>"; bij een ander profiel dan het hoofdprofiel "p:<profiel>:<zender>-<start>" (zie [Reminders.makeID]) */
    val id: String,
    val playlistID: String,
    val channelID: String,
    val channelName: String,
    val title: String,
    val start: Long,
    /** Van welk profiel (kleine letters); null = hoofdprofiel, of van vóór de herinneringen per profiel */
    val profileID: String? = null,
    /** Build 172 (Sport, docs/ACCOUNT.md → "Build 172: Sport"): minuten vooraf (0/5/15; null = 2 min zoals altijd) */
    val leadMin: Int? = null,
    /** Build 172: competitie voor de tekst */
    val competition: String? = null,
    /** Build 172: vaste sleutel van de wedstrijd ("sport:…"); maakt het een sportherinnering */
    val matchKey: String? = null,
    /** Build 172: automatisch gezet (favoriet team of competitie) */
    val auto: Boolean? = null,
    /** Build 176 (docs/ACCOUNT.md "Build 176", 4): "release" = belletje op de releasedatum van een titel (TMDB) */
    val kind: String? = null,
    val tmdb: Int? = null,
    /** "movie" of "tv" */
    val mediaType: String? = null,
    /** Alleen bij een nieuw seizoen */
    val season: Int? = null,
) {
    val isSport: Boolean get() = matchKey != null
    /** Build 176: herinnering op de releasedatum (melding precies op [start], 09:00 lokale tijd). */
    val isRelease: Boolean get() = kind == "release"
    /**
     * Moment van de melding: sport `leadMin` minuten vooraf (0/5/15, anders 5; zelfde regel als Build173Logic.lead, hier
     * zonder die afhankelijkheid: Models.kt wordt in de belastingtest los gebouwd), anders 2 minuten.
     */
    val notifyAt: Long get() = if (isRelease) start else start - (if (isSport) (leadMin?.takeIf { it == 0 || it == 5 || it == 15 } ?: 5) else 2) * 60_000L
    /** Build 153: zendernaam zoals de app hem toont. */
    val displayChannelName: String get() = ContentLanguage.channelTitle(channelName)
}

@Serializable
data class HistoryEntry(
    val itemID: String,
    val playlistID: String? = null,
    val title: String,
    val subtitle: String? = null,
    val artwork: String? = null,
    val type: MediaType,
    val channelID: String? = null,
    val date: Long,
    /** Van welk kijkprofiel (null = van vóór de profielen → hoort bij het hoofdaccount) */
    val profileID: String? = null,
) {
    val id: String get() = "${playlistID ?: "-"}|$itemID"
    /** Build 153: titel zoals de app hem toont (zender: opgeschoonde zendernaam). */
    val displayTitle: String get() = if (type == MediaType.LIVE) ContentLanguage.channelTitle(title) else ContentLanguage.displayTitle(title)
}

/** Zelf toegevoegde netwerkschijf (SMB). Wachtwoord in [Store.secret]. */
@Serializable
data class NASServer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val share: String = "",
    val username: String = "",
) {
    val passwordKey: String get() = "nas.$id.password"
}

/**
 * Snel zoeken in de gids van één zender (build 56). Lijsten zijn normaal op starttijd gesorteerd (XMLTV, Xtream);
 * is een lijst dat niet, dan valt het terug op lineair zoeken, zodat de uitkomst altijd klopt.
 */
object EPGIndex {
    fun isSorted(list: List<EPGProgram>): Boolean =
        list.size < 2 || (list.first().start <= list[list.size / 2].start && list[list.size / 2].start <= list.last().start)

    /** Index van het programma dat op [t] loopt, of -1. */
    fun indexAt(list: List<EPGProgram>, t: Long): Int {
        if (list.isEmpty()) return -1
        if (!isSorted(list)) return list.indexOfFirst { it.start <= t && t < it.end }
        var lo = 0; var hi = list.size - 1; var best = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (list[mid].start <= t) { best = mid; lo = mid + 1 } else hi = mid - 1
        }
        if (best >= 0 && t < list[best].end) return best
        // overlappende programma's: een paar stappen terugkijken
        var j = best - 1
        while (j >= 0 && j >= best - 3) { if (list[j].start <= t && t < list[j].end) return j; j-- }
        return -1
    }

    /** Eerste programma dat na [t] eindigt (nu of later), of -1. */
    fun firstEndingAfter(list: List<EPGProgram>, t: Long): Int {
        if (list.isEmpty()) return -1
        if (!isSorted(list)) return list.indexOfFirst { it.end > t }
        val at = indexAt(list, t)
        if (at >= 0) return at
        var lo = 0; var hi = list.size - 1; var best = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (list[mid].start > t) { best = mid; hi = mid - 1 } else lo = mid + 1
        }
        return best
    }
}
