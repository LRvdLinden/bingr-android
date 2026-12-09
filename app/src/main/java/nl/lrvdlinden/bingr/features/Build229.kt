package nl.lrvdlinden.bingr

/**
 * Build 229 (Android): BingrTV bewaart zijn Mijn lijst, voortgang en gezien in het gewone profiel van het account
 * ([Store.myList], [Store.progress], [Store.localWatched]; syncs mee en is zichtbaar in BingrTrack), niet meer lokaal.
 * De sleutels en de pure logica staan in [Build229Logic]; er is geen aparte BingrTV-lijst meer.
 *
 * - Mijn lijst: `bingrtv|bingrtv:<serie-uuid>` (bij een losse video de uuid van de video).
 * - Voortgang: `bingrtv:<video-uuid>` met `playlistID` "bingrtv", serie, seizoen en aflevering.
 * - Gezien: `bingrtv|bingrtv:<video-uuid>` in `watched`; de voortgang van die video valt dan weg.
 *
 * Afspeel-id's in de speler blijven `btv:e:<uuid>` (aflevering) en `btv:l:<uuid>` (zender); hier worden ze naar de sleutels vertaald.
 * De Compose-toestanden van [Store] worden gelezen, dus schermen verversen vanzelf.
 */
object BingrTVProfile {
    private fun uuid(playableID: String): String = Build226Logic.Ids.uuid(playableID)
    private fun active(): String? = Store.activeProfileID

    // MARK: Mijn lijst

    fun inMyList(playableID: String): Boolean =
        Build229Logic.inList(Store.myList, Build228Logic.shows(BingrTV.catalog), uuid(playableID))

    /**
     * Mijn lijst aan of uit voor een serie (of losse video). Uit haalt ook de oude sleutel onder de uuid van een losse video weg
     * (build 227 bewaarde de uuid van de video).
     */
    fun setMyList(playableID: String, on: Boolean) {
        val shows = Build228Logic.shows(BingrTV.catalog)
        val u = uuid(playableID)
        val id = Build229Logic.listUuid(shows, u)
        if (on) {
            Store.setMyList(Build229Logic.Keys.SERVER, Build229Logic.Keys.item(id), true)
        } else {
            for (k in Build229Logic.keysFor(Store.myList, shows, id)) {
                val uu = Build229Logic.Keys.uuidOf(k) ?: continue
                Store.setMyList(Build229Logic.Keys.SERVER, Build229Logic.Keys.item(uu), false)
            }
        }
    }

    // MARK: voortgang en gezien

    private fun entryOf(playableID: String): ProgressEntry? = Store.progress[Build229Logic.Keys.progressKey(uuid(playableID))]

    /** Fractie (0...1) om mee te hervatten voor dit afspeel-id (zender of aflevering); 0 = van het begin. */
    fun resume(playableID: String): Double {
        val e = entryOf(playableID)
        return if (e != null && Build226Logic.Local.isUnfinished(e.fraction)) e.fraction else 0.0
    }

    /** Is deze aflevering (of video) uitgekeken? */
    fun isWatched(playableID: String): Boolean = Build229Logic.isWatched(Store.localWatched, uuid(playableID))

    /** Fractie voor de balk bij een aflevering: null = niets om te tonen, 1 = uitgekeken. */
    fun fraction(playableID: String): Double? {
        val f = Build228Logic.shownFraction(entryOf(playableID)?.fraction, isWatched(playableID))
        return if (f > 0.0) f else null
    }

    /** [base] (de gewone voortgang) aangevuld met de voortgang van BingrTV onder de afspeel-id's van afleveringen (`btv:e:<uuid>`). */
    fun overlay(base: Map<String, ProgressEntry>): Map<String, ProgressEntry> {
        var m: HashMap<String, ProgressEntry>? = null
        for ((k, e) in Store.progress) {
            if (!Build229Logic.Keys.isServerProgress(k, e.playlistID)) continue
            val u = Build229Logic.Keys.uuidOf(k) ?: continue
            val o = m ?: HashMap(base).also { m = it }
            o[Build226Logic.Ids.episode(u)] = e
        }
        return m ?: base
    }

    /** Afleveringen als gezien of niet gezien markeren (de knop op de detailpagina, het menu van een aflevering). Schrijft naar `watched` en `progress`. */
    fun setWatched(playableIDs: List<String>, watched: Boolean) {
        val keys = playableIDs.map { Build229Logic.Keys.listKey(uuid(it)) }.distinct()
        if (keys.isEmpty()) return
        if (watched) {
            Store.updateWatched(keys, emptyList(), notify = false)
            StateSync.restampWatched(active(), keys)
            for (id in playableIDs) Store.clearProgress(Build229Logic.Keys.progressKey(uuid(id)))
        } else {
            Store.updateWatched(emptyList(), keys)
        }
    }

    /**
     * Voortgang bewaren (de speler doet dit elke 10 s en bij stoppen); vanaf 95% telt het als gezien (voortgang weg, `watched` erbij).
     * [show] = serie-uuid (of null bij een zender), [title] = titel van de serie of video.
     */
    fun save(playableID: String, title: String, artwork: String?, show: String?, season: Int?, episode: Int?, fraction: Double, seconds: Double) {
        val u = uuid(playableID)
        val pk = Build229Logic.Keys.progressKey(u)
        val wk = Build229Logic.Keys.listKey(u)
        when (Build229Logic.decide(fraction)) {
            Build229Logic.Action.WATCHED -> {
                if (!Build229Logic.isWatched(Store.localWatched, u)) {
                    Store.updateWatched(listOf(wk), emptyList(), notify = false)
                    StateSync.restampWatched(active(), listOf(wk))
                }
                Store.clearProgress(pk)
            }
            Build229Logic.Action.PROGRESS -> {
                // opnieuw beginnen te kijken (vanaf 2%) haalt het gezien weg
                if (Build229Logic.isWatched(Store.localWatched, u)) Store.updateWatched(emptyList(), listOf(wk))
                Store.setProgress(pk, ProgressEntry(
                    fraction = fraction, position = seconds, updated = System.currentTimeMillis(),
                    title = Build229Logic.progressTitle(title, season, episode), artwork = artwork,
                    playlistID = Build229Logic.Keys.SERVER, profileID = active(),
                    show = show?.lowercase(), season = season, episode = episode,
                ))
            }
            Build229Logic.Action.NONE -> Unit
        }
    }

    /** Uit Verder kijken halen (alleen de voortgang; vastgelegd als verwijdering in het profiel). */
    fun clear(playableID: String) = Store.clearProgress(Build229Logic.Keys.progressKey(uuid(playableID)))

    /**
     * Tegels voor Verder kijken uit de voortgang van het profiel: onafgemaakte zenders-video's (als Live TV zichtbaar is) en afleveringen (als
     * Series zichtbaar is), een tegel per serie met de poster van de serie, de serietitel en "S1 E2 · x min over".
     */
    fun continueItems(filter: Filter): List<ContinueItem> {
        val liveOn = BingrTV.liveVisible
        val seriesOn = BingrTV.seriesVisible
        if (!liveOn && !seriesOn) return emptyList()
        val progress = Store.progress.filter { (k, e) -> Build229Logic.Keys.isServerProgress(k, e.playlistID) && Store.belongsToActive(e.profileID) }
            .map { (k, e) -> Build229Logic.Prog(k, e.fraction, e.position, e.updated, e.title, e.artwork) }
        if (progress.isEmpty()) return emptyList()
        val cat = BingrTV.catalog
        val rows = Build229Logic.continueRows(progress, Store.localWatched, cat, Build228Logic.shows(cat), liveOn, seriesOn)
        val out = ArrayList<ContinueItem>()
        for (r in rows) {
            val e = r.prog
            val sh = r.show
            val isMovie = sh == null
            if (filter == Filter.MOVIES && !isMovie) continue
            if (filter == Filter.SERIES && isMovie) continue
            val left = if (e.fraction > 0.0) maxOf(0.0, e.position / e.fraction - e.position) else 0.0
            val min = L("%d min left", (left / 60).toInt())
            // aflevering: poster van de serie (anders de cover), serietitel en "S1 E2 · x min over"; zender: de cover van de video
            val title = if (sh == null) r.video.title else sh.title
            val sub = if (sh == null) min else Build228Logic.tag(r.video.season, r.video.episode) + " · " + min
            val art = if (sh == null) r.video.cover ?: e.artwork else Build226Logic.Poster.forSeries(sh.poster, sh.cover) ?: e.artwork
            out.add(ContinueItem(r.playableId, title.ifBlank { Build226Logic.TITLE }, sub, art,
                e.fraction, e.updated, isMovie, position = if (e.position > 0) e.position else null))
        }
        return out
    }

    // MARK: eenmalige migratie

    /**
     * Eenmalig (vlag [Build229Logic.MIGRATED_FLAG]): de lokale opslag van build 226 tot 228 (`bingrtv_local_v1`) naar het actieve profiel
     * overzetten (Mijn lijst, voortgang, gezien; wat het profiel al heeft blijft, voortgang: nieuwste wint) en de lokale opslag leegmaken.
     * Wacht tot er een actief profiel is. Op de main thread aanroepen.
     */
    fun migrateIfNeeded() {
        if (Prefs.bool(Build229Logic.MIGRATED_FLAG, false)) return
        val text = Prefs.string(Build226Logic.Local.PREF_KEY)
        val legacy = Build226Logic.Local.decode(text)
        val pid = active()
        if (legacy.myList.isEmpty() && legacy.progress.isEmpty() && legacy.watched.isEmpty()) {
            Prefs.remove(Build226Logic.Local.PREF_KEY)
            Prefs.put(Build229Logic.MIGRATED_FLAG, true)
            return
        }
        if (pid == null || Store.profiles.none { it.id == pid }) return
        val now = System.currentTimeMillis()
        val plan = Build229Logic.plan(legacy, Store.myList, Store.progress.mapValues { it.value.updated }, Store.localWatched, now)
        // Mijn lijst: eerst de `at` vastleggen (zo blijft de oude volgorde), daarna meteen in de lijst zetten
        if (plan.list.isNotEmpty()) {
            val accepted = StateSync.seedAt(pid, "myList", plan.list.toMap())
            for ((k, _) in plan.list) if (k in accepted) {
                val u = Build229Logic.Keys.uuidOf(k) ?: continue
                Store.setMyList(Build229Logic.Keys.SERVER, Build229Logic.Keys.item(u), true)
            }
        }
        for (p in plan.progress) {
            Store.setProgress(p.key, ProgressEntry(p.fraction, p.position, p.updated, p.title, p.artwork,
                playlistID = Build229Logic.Keys.SERVER, profileID = pid, show = null, season = null, episode = null))
        }
        if (plan.watched.isNotEmpty()) {
            Store.updateWatched(plan.watched, emptyList(), notify = false)
            StateSync.restampWatched(pid, plan.watched)
        }
        // daarna wordt er niets meer lokaal bewaard voor BingrTV (alleen de vlag)
        Prefs.remove(Build226Logic.Local.PREF_KEY)
        Prefs.put(Build229Logic.MIGRATED_FLAG, true)
    }
}
