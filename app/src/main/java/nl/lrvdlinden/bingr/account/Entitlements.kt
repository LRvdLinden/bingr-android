package nl.lrvdlinden.bingr

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Abonnement (build 88): Gratis of Lifetime, via device-auth `entitlements` (en eventueel `entitlements` in het
 * antwoord van `config` / `heartbeat`). Bewaard per account (eigen SharedPreferences-bestand), zodat de sloten ook
 * offline kloppen. Onbekend (nog nooit opgehaald, niet ingelogd of netwerkfout zonder cache) = alles open, zoals
 * Lifetime: we sluiten nooit iets af door een fout.
 */
object Entitlements {
    data class Info(
        val plan: String,
        val streams: Int?,
        val devices: Int?,
        /** null = onbeperkt */
        val servers: Int?,
        val stats: Boolean,
        val nowWatching: Boolean,
        val trakt: Boolean,
        val multiServer: Boolean,
        val themes: Boolean,
        /** Build 157: Verder kijken, kinderprofielen en OpenSubtitles horen bij Lifetime. */
        val continueWatching: Boolean = !plan.equals("free", true),
        val kidsProfiles: Boolean = !plan.equals("free", true),
        val openSubtitles: Boolean = !plan.equals("free", true),
        /** Build 157: standaardlimieten van beide abonnementen (`plans`) voor de vergelijking. */
        val freePlan: Build157Logic.Plans.Limits = Build157Logic.Plans.FREE,
        val lifetimePlan: Build157Logic.Plans.Limits = Build157Logic.Plans.LIFETIME,
        val upgradeUrl: String,
        val upgradeLink: Boolean,
        val price: String,
        val priceEn: String,
        /** Build 167: "full" of "activate" (ontbreekt = "full", oudere server). */
        val access: String = Build167Logic.FULL,
        /** Build 167: blok `lifetime_only` (alleen als de server het aan heeft staan). */
        val lifetimeOnly: Build167Logic.LifetimeOnly? = null,
        /** Build 181: blok `premium` (Bingr Premium); null = oudere server (alles zoals build 180). */
        val premium: Build181Logic.Premium? = null,
        /** Build 201: `premium.existing_from` (epoch-ms) als de server het meestuurt: einde van de gratis toegang. */
        val existingFrom: Long? = null,
    ) {
        val isFree: Boolean get() = plan == "free"
    }

    enum class Feature(val key: String) {
        STATS("stats"), NOW_WATCHING("now_watching"), TRAKT("trakt"), MULTI_SERVER("multi_server"), THEMES("themes"),
        CONTINUE_WATCHING(Build157Logic.CONTINUE_WATCHING), KIDS_PROFILES(Build157Logic.KIDS_PROFILES),
        OPENSUBTITLES(Build157Logic.OPENSUBTITLES),
        STREAMS("streams"), DEVICES("devices");

        companion object {
            fun from(k: String?): Feature? = entries.firstOrNull { it.key == k?.lowercase() }
                ?: when (k?.lowercase()) {
                    "now-watching", "watching", "list_streams", "watch_log", "history" -> NOW_WATCHING
                    "watch_stats", "statistics" -> STATS
                    "servers" -> MULTI_SERVER
                    "theme", "accent", "accent_color" -> THEMES
                    else -> Build157Logic.Flags.key(k)?.let { b -> entries.firstOrNull { it.key == b } }
                }
        }
    }

    const val DEFAULT_URL = "https://bingr.online/upgrade/"
    const val DEFAULT_PRICE = "€ 4,99"
    const val DEFAULT_PRICE_EN = "€4.99"

    /** Limieten van de abonnementen voor de vergelijking als de server geen `plans` geeft (build 157: Gratis 2 apparaten). */
    // gelijktijdige kijkers: Bingr-telling op de server, los van de limiet van de IPTV-provider
    val FREE_STREAMS get() = Build157Logic.Plans.FREE.streams
    val FREE_DEVICES get() = Build157Logic.Plans.FREE.devices
    val FREE_SERVERS get() = Build157Logic.Plans.FREE.servers ?: 1
    val LIFETIME_STREAMS get() = Build157Logic.Plans.LIFETIME.streams
    val LIFETIME_DEVICES get() = Build157Logic.Plans.LIFETIME.devices

    /** Standaardlimieten voor de vergelijking: `plans` van de server, anders de vaste waarden. */
    val freePlan: Build157Logic.Plans.Limits get() = current?.freePlan ?: Build157Logic.Plans.FREE
    val lifetimePlan: Build157Logic.Plans.Limits get() = current?.lifetimePlan ?: Build157Logic.Plans.LIFETIME

    /** Huidig abonnement; null = onbekend (gedraagt zich als Lifetime). */
    var current by mutableStateOf<Info?>(null)
        private set

    private var sp: SharedPreferences? = null
    private var owner: String? = null
    private var lastFetch = 0L
    /** Build 201: moment van het laatste echte antwoord van de server voor dit account (epoch-ms); null = nooit. */
    private var fetchedAt: Long? = null
    /** Build 201: het laatste ophalen kreeg geen antwoord. */
    private var noAnswer = false
    /** Build 201: geen geldig bewaard recht en geen antwoord van de server: scherm "Verbinding vereist". */
    var connectRequired by mutableStateOf(false)
        private set
    private var job: kotlinx.coroutines.Job? = null

    /** Build 223: waarom het laatste ophalen mislukte (null = gelukt of nog niet geprobeerd); voor de foutcode op het scherm en in de Diagnostiek. */
    var lastFailure by mutableStateOf<Build222Logic.Failure?>(null)
        private set
    /** Build 223: begin van de coulance voor een nieuw gratis account (bewaard per account, zodat herstarten hem niet verlengt). */
    private var graceStart: Long? = null
    /** Build 223: loopt de coulance (nieuw account zonder eerder geldig antwoord, onbekende of 5xx-fout)? Dan gelden strikt de gratis functies. */
    var graceActive by mutableStateOf(false)
        private set
    private var retryJob: kotlinx.coroutines.Job? = null
    private var graceEndJob: kotlinx.coroutines.Job? = null
    private var retryAttempt = 0

    /** Build 223: korte foutcode voor kleine tekst, bijv. "503 · entitlements" (null = geen fout). */
    val failureCode: String? get() = lastFailure?.let { Build222Logic.code(it) }
    /** Build 223: heeft de app de server wel bereikt (die weigerde of faalde)? Dan staat er geen "Connect to the internet". */
    val serverReached: Boolean get() = lastFailure?.let { Build222Logic.serverReached(it) } ?: false

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("bingr.entitlements", Context.MODE_PRIVATE)
    }

    // MARK: wat mag er

    val isFree: Boolean get() = current?.isFree == true
    val isLifetime: Boolean get() = current?.isFree == false
    val stats: Boolean get() = current?.stats ?: !graceActive
    val nowWatching: Boolean get() = current?.nowWatching ?: !graceActive
    val trakt: Boolean get() = current?.trakt ?: !graceActive
    val themes: Boolean get() = current?.themes ?: !graceActive
    /** Build 157: rij Verder kijken (de voortgang wordt altijd bewaard en gesynct). */
    val continueWatching: Boolean get() = current?.continueWatching ?: !graceActive
    /** Build 157: kinderprofielen maken of instellen (bestaande blijven altijd gefilterd). */
    val kidsProfiles: Boolean get() = current?.kidsProfiles ?: !graceActive
    /** Build 157: OpenSubtitles zoeken en downloaden (een bestaande koppeling blijft bewaard). */
    val openSubtitles: Boolean get() = current?.openSubtitles ?: !graceActive
    val upgradeUrl: String get() = current?.upgradeUrl ?: DEFAULT_URL
    val upgradeLink: Boolean get() = current?.upgradeLink ?: true

    /** Build 167: "full" of "activate"; onbekend (geen cache, oudere server) = "full". */
    val access: String get() = Build167Logic.Access.parse(current?.access)
    /** Build 181: `premium` (null = oudere server of nog nooit opgehaald). */
    val premium: Build181Logic.Premium? get() = current?.premium
    /** Build 181: de laatste poging om het abonnement op te halen kreeg geen antwoord (offline) en er is sinds het starten
     *  nog geen antwoord geweest. Dan blokkeert een opgezegd, verlopen abonnement ook zonder server (§10). */
    var offline by mutableStateOf(false)
        private set
    /** Build 181: wat de app toont (blokkeren, paywall, beheren); pure logica in Build181Logic.screen. */
    val premiumScreen: Build181Logic.Screen
        get() = Build181Logic.screen(access, premium, System.currentTimeMillis(), offline)

    /** Build 167: `lifetime_only` (null = uit of oudere server). */
    val lifetimeOnly: Build167Logic.LifetimeOnly? get() = current?.lifetimeOnly
    /** Build 167: eigen kortingscode (alleen gratis account, ongebruikt en nog geldig); Android mag hem tonen. */
    val lifetimeCode: String? get() = Build167Logic.Notice.visibleCode(lifetimeOnly, System.currentTimeMillis())
    /** Build 167: betaalpagina met `?code=` als er een eigen code is. */
    val upgradeUrlWithCode: String get() = Build167Logic.Links.upgradeUrl(upgradeUrl, lifetimeCode)

    /** Prijs in de taal van de app ("€ 4,99" in het Nederlands, anders "€4.99"). */
    val price: String
        get() = if (Localizer.language.startsWith("nl")) current?.price ?: DEFAULT_PRICE else current?.priceEn ?: DEFAULT_PRICE_EN

    /** Mag er nog een server bij? Bestaande extra servers blijven gewoon werken. */
    fun canAddServer(existing: Int): Boolean {
        val c = current ?: return if (graceActive) existing < (Build157Logic.Plans.FREE.servers ?: Int.MAX_VALUE) else true
        if (c.multiServer) return true
        val max = c.servers ?: return true
        return existing < max
    }

    fun allowed(f: Feature): Boolean = if (current == null && graceActive) false else allowedByPlan(f)

    private fun allowedByPlan(f: Feature): Boolean = when (f) {
        Feature.STATS -> stats
        Feature.NOW_WATCHING -> nowWatching
        Feature.TRAKT -> trakt
        Feature.THEMES -> themes
        Feature.MULTI_SERVER -> current?.multiServer ?: true
        Feature.CONTINUE_WATCHING -> continueWatching
        Feature.KIDS_PROFILES -> kidsProfiles
        Feature.OPENSUBTITLES -> openSubtitles
        Feature.STREAMS, Feature.DEVICES -> !isFree
    }

    // MARK: geldigheid van het bewaarde recht (build 201)

    private fun validUntil(): Long? {
        val at = fetchedAt ?: return null
        val c = current ?: return null
        val pm = c.premium
        val paid = Build201Logic.isPaid(c.plan, pm?.status)
        return Build201Logic.validUntil(at, paid, Build201Logic.bound(c.plan, pm?.status, pm?.expiresAt, pm?.trialUntil, c.existingFrom))
    }

    /** Is het bewaarde recht nu geldig (jonger dan de TTL en niet voorbij een einddatum)? */
    fun cacheValid(now: Long = System.currentTimeMillis()): Boolean = Build201Logic.cacheValid(now, fetchedAt, validUntil())

    private fun gateUpdate() {
        val now = System.currentTimeMillis()
        graceActive = Account.isSignedIn && Account.configured &&
            Build222Logic.graceActive(graceStart, now, current != null, lastFailure)
        // build 223: nieuw account, onbekende serverfout: tijdelijk door (strikt gratis), niet vastzetten
        connectRequired = !graceActive && Build201Logic.connectRequired(Account.isSignedIn, Account.configured, cacheValid(), noAnswer)
        scheduleGraceEnd()
    }

    /** `stream_start` kreeg geen antwoord: mag de speler doorgaan op het bewaarde recht? Zo niet: scherm "Verbinding vereist". */
    fun streamFailureAllowed(): Boolean {
        val ok = Build201Logic.streamFailureAllowed(Account.isSignedIn, Account.configured, cacheValid()) || graceActive
        if (!ok) { noAnswer = true; gateUpdate() }
        return ok
    }

    // MARK: per account bewaren

    /** Ander (of geen) account: cache van dat account laden. */
    fun onAccount(userId: String?) {
        if (userId == owner && (userId == null || current != null)) return
        owner = userId
        lastFetch = 0L
        current = userId?.let { uid -> sp?.getString("e.$uid", null)?.let { parseStored(it) } }
        fetchedAt = userId?.let { uid -> loadFetchedAt(uid) }
        noAnswer = false
        lastFailure = null
        graceStart = userId?.let { uid -> sp?.getLong("g.$uid", 0L)?.takeIf { it > 0L } }
        retryAttempt = 0; retryJob?.cancel(); retryJob = null
        gateUpdate()
    }

    /** Moment van het bewaarde antwoord. Een recht van vóór build 201 heeft er geen: dat telt vanaf nu (eenmalig bewaard). */
    private fun loadFetchedAt(uid: String): Long? {
        if (current == null) return null
        val t = sp?.getLong("t.$uid", 0L) ?: 0L
        if (t > 0L) return t
        val now = System.currentTimeMillis()
        sp?.edit()?.putLong("t.$uid", now)?.apply()
        return now
    }

    fun signedOut() {
        val owner0 = owner
        owner = null; current = null; lastFetch = 0L; offline = false
        fetchedAt = null; noAnswer = false; connectRequired = false
        lastFailure = null; clearGrace(owner0)
        job?.cancel(); job = null
        Activation.cleared()
    }

    private fun parseStored(s: String): Info? = runCatching { parse(Http.json.parseToJsonElement(s)) }.getOrNull()

    private fun save(raw: JsonElement, at: Long) {
        val uid = owner ?: Account.userId ?: return
        sp?.edit()?.putString("e.$uid", raw.toString())?.putLong("t.$uid", at)?.apply()
    }

    // MARK: lezen

    fun parse(j: JsonElement?): Info? {
        val o = j.jObj ?: return null
        val plan = o.jS("plan")?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val free = plan == "free"
        val limits = o["limits"] as? JsonObject
        val features = o["features"] as? JsonObject
        val upgrade = o["upgrade"] as? JsonObject
        fun feature(k: String): Boolean = Build157Logic.Flags.feature(plan, features.jB(k))
        val plans = o["plans"] as? JsonObject
        fun planLimits(name: String, fallback: Build157Logic.Plans.Limits): Build157Logic.Plans.Limits {
            val p = plans?.get(name) as? JsonObject
            return Build157Logic.Plans.limits(fallback, p != null, p.jI("streams"), p.jI("devices"),
                p?.containsKey("servers") == true, p.jI("servers"))
        }
        // build 167: alleen Lifetime (contract docs/ACCOUNT.md in iptv-ios-appletv)
        val lo = o["lifetime_only"] as? JsonObject
        val lifetimeOnly = Build167Logic.Notice.parse(
            present = lo != null, enabled = lo.jB("enabled"), announced = lo.jB("announced"), cutoverAt = lo.jS("cutover_at"),
            code = lo.jS("code"), codeValidUntil = lo.jS("code_valid_until"), discountPct = lo.jI("discount_pct"),
            trialUntil = lo.jS("trial_until"), parseTime = { Net.parseISODate(it) },
        )
        // build 181: Bingr Premium (contract docs/ACCOUNT.md, "Build 181: Bingr Premium" §4)
        val pm = o["premium"] as? JsonObject
        val pmPrices = pm?.get("prices") as? JsonObject
        val premium = Build181Logic.parse(
            present = pm != null, enabled = pm.jB("enabled"), active = pm.jB("active"), source = pm.jS("source"), plan = pm.jS("plan"),
            status = pm.jS("status"), expiresAt = pm.jS("expires_at"), trialUntil = pm.jS("trial_until"), willRenew = pm.jB("will_renew"),
            required = pm.jB("required"), trialEligible = pm.jB("trial_eligible"), legacyOffer = pm.jB("legacy_offer"),
            manage = pm.jS("manage"), test = pm.jB("test"),
            priceMonth = pmPrices.jI("month"), priceHalf = pmPrices.jI("half"), priceYear = pmPrices.jI("year"),
            priceLifetime = pmPrices.jI("lifetime"), parseTime = { Net.parseISODate(it) },
        )
        val servers = if (limits?.containsKey("servers") == true) limits.jI("servers") else (if (free) FREE_SERVERS else null)
        return Info(
            plan = plan,
            streams = limits.jI("streams"),
            devices = limits.jI("devices"),
            servers = servers,
            stats = feature("stats"),
            nowWatching = feature("now_watching"),
            trakt = feature("trakt"),
            multiServer = feature("multi_server"),
            themes = feature("themes"),
            continueWatching = feature(Build157Logic.CONTINUE_WATCHING),
            kidsProfiles = feature(Build157Logic.KIDS_PROFILES),
            openSubtitles = feature(Build157Logic.OPENSUBTITLES),
            freePlan = planLimits("free", Build157Logic.Plans.FREE),
            lifetimePlan = planLimits("lifetime", Build157Logic.Plans.LIFETIME),
            upgradeUrl = upgrade.jS("url")?.takeIf { it.startsWith("https://") } ?: DEFAULT_URL,
            upgradeLink = upgrade.jB("link") ?: true,
            price = upgrade.jS("price")?.takeIf { it.isNotBlank() } ?: DEFAULT_PRICE,
            priceEn = upgrade.jS("price_en")?.takeIf { it.isNotBlank() } ?: DEFAULT_PRICE_EN,
            access = Build167Logic.Access.parse(o.jS("access")),
            lifetimeOnly = lifetimeOnly,
            premium = premium,
            existingFrom = Net.parseISODate(pm.jS("existing_from")),
        )
    }

    /** Antwoord van `entitlements` (of het veld `entitlements` in config/heartbeat) overnemen en bewaren. */
    fun apply(j: JsonElement?): Boolean {
        val info = parse(j) ?: return false
        if (owner == null) owner = Account.userId
        val wasFree = current?.isFree
        current = info
        offline = false
        lastFetch = System.currentTimeMillis()
        fetchedAt = lastFetch
        noAnswer = false
        connectRequired = false
        lastFailure = null
        clearGrace(owner)   // build 223: een geldig antwoord beëindigt de coulance en de herhaling
        save(j!!, lastFetch)
        if (wasFree == true && !info.isFree) Upgrade.upgraded()
        // build 167: de server geeft weer volledige toegang (gekocht, proefperiode) → het blok van stream_start vervalt
        if (Build167Logic.Access.parse(info.access) == Build167Logic.FULL) Activation.cleared()
        Funnel.checked(returned = false)   // build 193: een gestarte aankoop is gelukt zodra het account Premium of Lifetime heeft
        return true
    }

    /** Server meldt 403 feature_locked: dat onderdeel meteen dicht en het abonnement opnieuw ophalen. */
    fun locked(feature: String?) {
        val c = current ?: Info(
            plan = "free", streams = FREE_STREAMS, devices = FREE_DEVICES, servers = FREE_SERVERS,
            stats = true, nowWatching = true, trakt = true, multiServer = true, themes = true,
            continueWatching = true, kidsProfiles = true, openSubtitles = true,
            upgradeUrl = DEFAULT_URL, upgradeLink = true, price = DEFAULT_PRICE, priceEn = DEFAULT_PRICE_EN,
        )
        current = when (Feature.from(feature)) {
            Feature.STATS -> c.copy(plan = "free", stats = false)
            Feature.NOW_WATCHING -> c.copy(plan = "free", nowWatching = false)
            Feature.TRAKT -> c.copy(plan = "free", trakt = false)
            Feature.MULTI_SERVER -> c.copy(plan = "free", multiServer = false)
            Feature.THEMES -> c.copy(plan = "free", themes = false)
            Feature.CONTINUE_WATCHING -> c.copy(plan = "free", continueWatching = false)
            Feature.KIDS_PROFILES -> c.copy(plan = "free", kidsProfiles = false)
            Feature.OPENSUBTITLES -> c.copy(plan = "free", openSubtitles = false)
            else -> c.copy(plan = "free")
        }
        launchFetch(force = true)
    }

    // MARK: ophalen

    val platform: String get() = if (AppState.isTV) "androidtv" else "android"

    /** device-auth `entitlements`; false = niet gelukt (cache blijft staan, of alles open zonder cache). */
    suspend fun fetch(): Boolean {
        if (!Account.isSignedIn || !Account.configured) return false
        onAccount(Account.userId)
        val r = Account.entitlementsResult(platform)
        val j = r.json
        if (j != null && parse(j) != null) return apply(j)
        // build 223: onthoud de reden (netwerk, status of 200 zonder bruikbaar recht)
        val failure = r.failure ?: Build222Logic.Failure.NoPlan
        // build 181: geen antwoord en sinds het starten nog nooit een: offline (zie [offline])
        if (lastFetch == 0L && failure == Build222Logic.Failure.Network) offline = true
        noteFailure(failure)
        return false
    }

    // MARK: coulance en herhaling (build 223)

    private fun clearGrace(uid: String?) {
        graceStart = null
        graceActive = false
        if (uid != null) sp?.edit()?.remove("g.$uid")?.apply()
        retryJob?.cancel(); retryJob = null
        graceEndJob?.cancel(); graceEndJob = null
        retryAttempt = 0
    }

    /**
     * Het ophalen mislukte: onthoud de reden. Een nieuw account (nog nooit een geldig antwoord) krijgt bij een onbekende
     * of 5xx-fout een coulanceperiode; daarna probeert de app het op de achtergrond opnieuw (backoff 15 s tot 4 min).
     */
    private fun noteFailure(f: Build222Logic.Failure) {
        lastFailure = f
        noAnswer = true
        if (current == null && Build222Logic.grantsGrace(f) && graceStart == null) {
            val now = System.currentTimeMillis()
            graceStart = now
            (owner ?: Account.userId)?.let { uid -> sp?.edit()?.putLong("g.$uid", now)?.apply() }
        }
        gateUpdate()
        if (current == null && Account.isSignedIn && Build222Logic.grantsGrace(f)) scheduleRetry()
    }

    /** Herhaal het ophalen op de achtergrond zolang er geen geldig antwoord is (alleen bij een fout die coulance toestaat). */
    private fun scheduleRetry() {
        if (retryJob?.isActive == true) return
        val delay = Build222Logic.retryDelayMs(retryAttempt)
        retryAttempt++
        retryJob = AppScope.launch {
            kotlinx.coroutines.delay(delay)
            retryJob = null
            if (current != null || !Account.isSignedIn || !Account.configured) return@launch
            try { fetch() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { }
        }
    }

    /** Op het einde van de coulance het scherm bijwerken. */
    private fun scheduleGraceEnd() {
        graceEndJob?.cancel(); graceEndJob = null
        val s = graceStart ?: return
        val left = s + Build222Logic.NEW_ACCOUNT_GRACE_MS - System.currentTimeMillis()
        if (left <= 0L) return
        graceEndJob = AppScope.launch {
            kotlinx.coroutines.delay(left + 1000)
            gateUpdate()
        }
    }

    /** Op de achtergrond ophalen (na inloggen, bij het starten, bij terugkeer naar de voorgrond); hooguit eens per minuut. */
    fun launchFetch(force: Boolean = false) {
        if (!Account.isSignedIn || !Account.configured) return
        if (job?.isActive == true) return
        if (!force && System.currentTimeMillis() - lastFetch < 60_000L) return
        job = AppScope.launch {
            try { fetch() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { }
        }
    }
}

/** 403 feature_locked van de server (Gratis). */
class FeatureLockedException(val feature: String?) : Exception("feature_locked")
