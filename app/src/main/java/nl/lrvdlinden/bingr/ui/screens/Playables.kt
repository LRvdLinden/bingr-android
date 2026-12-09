package nl.lrvdlinden.bingr

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.Locale

/** Bouwt afspeelbare items en combineert "bekeken"-status van Trakt + lokaal (= Playables.swift). */
object Playables {
    fun movie(m: Movie, imdb: String?): PlayableItem {
        val id = m.imdbID ?: imdb
        val stremio = if (m.streamURL == null && m.stalkerCmd == null && id != null) "movie|$id" else null
        return PlayableItem(
            id = m.id, title = m.title, subtitle = m.year?.toString(), url = m.streamURL, type = MediaType.MOVIE,
            imdbID = imdb, artwork = m.poster, stalkerCmd = m.stalkerCmd, resumeAt = resume(m.id, imdb), stremio = stremio,
            sourceID = m.sourceID, tmdbID = Watched.tmdb(m), year = m.year,
        )
    }

    fun episode(e: Episode, s: Series, imdb: String?): PlayableItem {
        val stremio = if (e.streamURL == null && e.id.startsWith("se")) "series|${e.id.drop(2)}" else null
        return PlayableItem(
            id = e.id, title = s.title,
            // build 228: BingrTV: "Seizoen 1 · Aflevering 2 · titel"
            subtitle = if (BingrTV.isID(e.id)) BingrTV.episodeSubtitle(e) else L("S%d:E%d · %@", e.season, e.number, cleanEpisodeTitle(e)),
            url = e.streamURL, type = MediaType.EPISODE, imdbID = imdb, season = e.season, episode = e.number,
            artwork = e.still ?: s.poster, resumeAt = resume(e.id, null), stremio = stremio,
            seriesID = s.id, sourceID = s.sourceID, tmdbID = Watched.tmdb(s), year = s.year,
        )
    }

    fun channel(c: Channel, now: EPGProgram?): PlayableItem = PlayableItem(
        id = c.id, title = c.name, subtitle = now?.title, url = c.streamURL, type = MediaType.LIVE,
        artwork = c.logo, stalkerCmd = c.stalkerCmd, channelID = c.id, sourceID = c.sourceID,
    )

    fun resume(id: String, imdb: String?): Double =
        if (BingrTV.isID(id)) BingrTVProfile.resume(id)   // build 229: BingrTV: de voortgang van het profiel (geen Trakt)
        else TraktAuditLogic.resumeFraction(Store.progress[id]?.fraction, runCatching { Trakt.playbackProgress(imdb) }.getOrNull())

    /** Build 154: Trakt (inhoudssleutels) of lokaal (id-sleutel of een inhoudssleutel, dus ook van een andere server). */
    fun isWatched(m: Movie, imdb: String?): Boolean = Watched.isWatched(m, imdb)

    /** Trakt, of lokaal (per profiel) via aflevering-id, seizoen-aflevering-sleutel of inhoudssleutel van de serie. */
    fun isWatched(e: Episode, imdb: String?): Boolean =
        if (BingrTV.isID(e.id)) BingrTVProfile.isWatched(e.id) else Watched.isWatched(e, imdb)   // build 229: BingrTV: `watched` van het profiel, geen Trakt

    /** Build 154: serie helemaal gezien (`w:s:` in de set, of alle uitgezonden afleveringen gezien op Trakt). */
    fun isWatched(s: Series): Boolean = Watched.isSeriesWatched(s)

    /**
     * Aantal bekeken afleveringen van een serie voor het label "N BEKEKEN" op de poster (build 75): de vereniging van
     * Trakt (alleen hoofdaccount) en wat dit profiel in Bingr afvinkte/uitkeek (seizoen-aflevering-sleutels,
     * aflevering-id's en sinds build 154 de inhoudssleutels `w:e:`, ook van een andere server).
     */
    fun watchedEpisodeCount(s: Series, imdb: String? = Trakt.imdb(s)): Int = Watched.episodeSet(s, imdb).size

    /** Build 154: waarde voor [PosterCard.watchedEpisodes] als de serie helemaal gezien is (vinkje). */
    const val SERIES_WATCHED = Int.MAX_VALUE

    /** Voor een seriekaart: [SERIES_WATCHED] als `w:s:` erin staat, anders het aantal bekeken afleveringen. */
    fun seriesCardCount(s: Series, imdb: String? = Trakt.imdb(s)): Int =
        if (Watched.isSeriesWatched(s, imdb)) SERIES_WATCHED else watchedEpisodeCount(s, imdb)

    fun cleanEpisodeTitle(e: Episode): String {
        val parts = e.title.split(" - ")
        if (parts.size >= 3) {
            val last = parts.last()
            if (TitleCleaner.parse(last).season == null) return last.trim()
        }
        val p = TitleCleaner.parse(e.title)
        return if (p.season != null || p.title.isEmpty()) L("Episode %d", e.number) else p.title
    }

    /** Afspeelpositie (seconden) leesbaar: 1:02:03 of 4:05. */
    fun formatPosition(s: Double): String {
        if (!s.isFinite() || s < 0) return "0:00"
        val t = s.toInt(); val h = t / 3600; val m = (t % 3600) / 60; val sec = t % 60
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) else String.format(Locale.ROOT, "%d:%02d", m, sec)
    }
}

/** Een aangetikte titel uit "Verder kijken": kiezen tussen hervatten en opnieuw kijken (= ResumeChoice in ContinueWatching.swift). */
data class ResumeChoice(
    /** voortgangssleutel (film- of aflevering-id) */
    val id: String,
    val title: String,
    val fraction: Double,
    /** seconden (null = onbekend) */
    val position: Double? = null,
    val detail: DetailTarget? = null,
    /** Build 128: server van dit item als die niet de actieve is */
    val sourceID: String? = null,
)

/** Speelt een film of aflevering af op basis van de voortgangssleutel (= ResumePlayer in ContinueWatching.swift). */
object ResumePlayer {
    /** Lukt afspelen niet, dan de serie/film om te openen (anders null). */
    suspend fun play(key: String, title: String, restart: Boolean, sourceID: String? = null): DetailTarget? {
        // build 128: van een andere (of verwijderde) server, zonder te wisselen
        if (sourceID != null && !AllServers.isActive(sourceID)) return AllServers.resume(sourceID, key, title, restart)
        val lib = Playlists.library
        val m = lib.movies.firstOrNull { it.id == key }
        if (m != null) {
            var item = Playables.movie(m, Trakt.imdb(m))
            if (restart) item = item.copy(resumeAt = 0.0)
            AppState.play(item)
            return null
        }
        // aflevering: eerst de serie met dezelfde titel, anders de serie waar de aflevering in zit
        var candidates = lib.series.filter { it.title == title }
        if (candidates.isEmpty()) candidates = lib.series.filter { s -> s.episodes.any { it.id == key } }
        for (s in candidates) {
            val eps = if (s.episodes.any { it.id == key }) s.episodes
            else screensSafe { Playlists.episodes(s) } ?: emptyList()
            val e = eps.firstOrNull { it.id == key } ?: continue
            var item = Playables.episode(e, s, Trakt.imdb(s))
            if (restart) item = item.copy(resumeAt = 0.0)
            AppState.play(item)
            return null
        }
        return candidates.firstOrNull()?.let { DetailTarget.SeriesT(it) }
    }
}

/** Trailers (YouTube): eerst de YouTube-app (ook op Android TV), anders de browser. */
object Trailer {
    fun open(ctx: Context, youtubeID: String) {
        val app = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$youtubeID")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$youtubeID")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(app)
        } catch (_: ActivityNotFoundException) {
            runCatching { ctx.startActivity(web) }
        } catch (_: Exception) {
            runCatching { ctx.startActivity(web) }
        }
    }
}

/** Delen via het Android-deelmenu (WhatsApp, Berichten, …). Titels: link uit [TitleShare.url] (build 132). */
object ShareSheet {
    fun share(ctx: Context, subject: String, text: String, url: String?): Boolean = runCatching {
        val body = if (url != null) "$text\n$url" else text
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        ctx.startActivity(Intent.createChooser(send, L("Share")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
}
