package nl.lrvdlinden.bingr

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Theaters
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameMillis

/** Splash → inloggen (Bingr-account) → profielkeuze → hoofdscherm; speler en multiview volledig erboven. */
@Composable
fun BingrRoot() {
    Box(Modifier.fillMaxSize().background(Theme.bg)) {
        // register_device gaf device_limit → "Too many devices" over alles heen
        val limit = Account.deviceLimit?.takeIf { Account.isSignedIn }
        // build 167: alleen Lifetime: na de overgangsdatum (access "activate" of stream_start 403 activation_required)
        // het scherm Activeer Lifetime over alles heen (na "Too many devices"; niet op splash en inloggen)
        val activate = limit == null && (Activation.required || Entitlements.connectRequired) &&
            (AppState.stage == AppState.Stage.PICKER || AppState.stage == AppState.Stage.MAIN)
        // build 208: de melding "Alle streams bezet" ligt boven alles; daaronder (ook de speler) neemt geen focus
        val busyAlert = Failover208.alert != null
        val covered = AppState.playing != null || AppState.showMultiview || limit != null || activate || busyAlert
        Box(Modifier.fillMaxSize().blockFocus(covered)) {
            Crossfade(targetState = AppState.stage, animationSpec = tween(450), label = "stage") { stage ->
                when (stage) {
                    AppState.Stage.SPLASH -> SplashScreen(onFinished = { AppState.splashFinished() })
                    AppState.Stage.AUTH -> AuthScreen()
                    AppState.Stage.PICKER -> PlaylistPickerScreen()
                    AppState.Stage.MAIN -> MainScreen()
                }
            }
        }
        // herinnering die nu begint (van elk profiel, met de profielnaam), zoals de banner op Apple TV; onder de speler
        val due = Reminders.due
        if (due != null && limit == null && !activate && AppState.stage != AppState.Stage.SPLASH) {
            key(due.id) { ReminderBanner(due) }
        }
        if (AppState.showMultiview) {
            FullLayer(Modifier.blockFocus(AppState.playing != null || limit != null || activate || busyAlert)) {
                MultiviewScreen(onClose = { AppState.showMultiview = false })
            }
        }
        val item = AppState.playing
        if (item != null) {
            FullLayer(Modifier.blockFocus(limit != null || activate || busyAlert)) { PlayerScreen(item = item, onClose = { AppState.playing = null }) }
        }
        if (limit != null) {
            FullLayer { TooManyDevicesScreen(limit) }
        }
        if (activate) {
            // build 201: geen geldig toegangsrecht en geen antwoord van de server: Verbinding vereist
            FullLayer {
                if (!Activation.required && Entitlements.connectRequired) ConnectRequiredScreen()
                else if (Activation.premiumPaywall) PremiumPaywallScreen() else ActivateLifetimeScreen()
            }
        }
        // build 201: verplichte update (app-update); over alles heen, ook over de andere schermen
        if (AppUpdate.required) {
            FullLayer { UpdateRequiredScreen() }
        }
        // beheerberichten komen als pushmelding (docs/PUSH.md in iptv-ios-appletv); de in-app mededelingen van build 62 zijn weg.
        // In het hoofdscherm: één keer uitleg + toestemming voor meldingen (Android 13+), daarna een tik op een melding afhandelen
        if (!covered && AppState.stage == AppState.Stage.MAIN && Push.showPrimer) {
            NotificationPrimerDialog()
        }
        LaunchedEffect(AppState.stage) {
            // build 146: mijlpalen van de startdiagnose
            StartDiagnostics.mark(when (AppState.stage) {
                AppState.Stage.SPLASH -> "splash"
                AppState.Stage.AUTH -> "auth"
                AppState.Stage.PICKER -> "profiles"
                AppState.Stage.MAIN -> "home"
            })
            if (AppState.stage == AppState.Stage.MAIN) {
                Push.mainShown()
                PushNav.consume()
            }
        }
        LaunchedEffect(PushNav.pending) {
            if (PushNav.pending != null && AppState.stage == AppState.Stage.MAIN) PushNav.consume()
        }
        LaunchedEffect(limit != null) {
            if (limit != null) { AppState.playing = null; AppState.showMultiview = false }
        }
        LaunchedEffect(activate) {
            if (activate) { AppState.playing = null; AppState.showMultiview = false; Upgrade.close() }
        }
        // build 88: upgraden naar Lifetime (boven alles, ook boven de speler en "Too many devices")
        UpgradeDialogHost()
        // build 208: banner na een omleiding naar een andere server en de melding "Alle streams bezet"
        if (limit == null && !activate) BusyOverlay208()
    }
}

// MARK: herinnering

/**
 * Banner bovenin als een herinnering begint (= reminderBanner in BingrApp.swift). Verdwijnt na 20 s.
 * "Watch" alleen als [Reminders.canWatch]: een kinderprofiel opent geen zender via de herinnering van een ander profiel.
 */
@Composable
private fun ReminderBanner(r: ProgramReminder) {
    LaunchedEffect(r.id) {
        delay(20_000)
        if (Reminders.due?.id == r.id) Reminders.due = null
    }
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp, start = Theme.edge, end = Theme.edge),
        contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier.widthIn(max = 760.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(Theme.elevated).padding(tvs(14)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tvs(14))
        ) {
            Icon(Icons.Default.Notifications, null, tint = Theme.red, modifier = Modifier.size(tvs(22)))
            Column(Modifier.weight(1f)) {
                Text(Reminders.displayTitle(r), color = Color.White, fontSize = tsp(15), fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Reminders.bannerLine(r), color = Theme.secondary, fontSize = tsp(12),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (r.isRelease) {
                // build 176: releaseherinnering: de titel openen (op een server van het account, anders de TMDB-pagina)
                NetflixButton(L("View"), Icons.Default.PlayArrow, kind = NetflixKind.PLAY) {
                    Reminders.due = null
                    PushNav.handle(android.content.Intent(android.content.Intent.ACTION_VIEW, Reminders.releaseLink(r)))
                }
            } else if (Reminders.canWatch(r)) {
                NetflixButton(L("Watch"), Icons.Default.PlayArrow, kind = NetflixKind.PLAY) {
                    Reminders.due = null
                    val c = Playlists.library.channels.firstOrNull { it.id == r.channelID }
                    if (c != null) {
                        AppState.play(Playables.channel(c, Playlists.library.nowPlaying(c)), zap = Playlists.library.channels)
                    } else {
                        Store.playlists.firstOrNull { it.id == r.playlistID }?.let { AppState.open(it, thenShow = r.channelID) }
                    }
                }
            }
            Box(Modifier.size(tvs(36)).clip(RoundedCornerShape(18.dp)).focusLift(onClick = { Reminders.due = null }),
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Close, L("Close"), tint = Color.White, modifier = Modifier.size(tvs(20)))
            }
        }
    }
}

// MARK: splash

private class SplashTile(
    val url: String?, val seed: Int, val x: Float, val width: Float,
    val delayMs: Float, val durationMs: Float, val startRotation: Float, val endRotation: Float,
)

/** Voorspelbare "willekeur" zodat de compositie elke keer mooi verdeeld is. */
private class SeededRandom(seed: ULong) {
    private var state: ULong = seed * 6364136223846793005UL + 1442695040888963407UL
    fun next(): Float {
        state = state * 6364136223846793005UL + 1442695040888963407UL
        return ((state shr 11).toDouble() / (1L shl 53).toDouble()).toFloat()
    }
}

/**
 * Intro: covers uit je afspeellijst regenen naar beneden, daarna springen de letters
 * van BINGR één voor één omhoog en verschijnt de rode streep (= SplashView.swift).
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val tv = AppState.isTV
    var posters by remember { mutableStateOf(runCatching { Playlists.splashPosters() }.getOrDefault(emptyList()).shuffled()) }
    // build 211: allereerste start (nog geen lijst): even proberen de top 10 op te halen; anders op de achtergrond verversen
    LaunchedEffect(Unit) {
        if (SplashCovers211.stored().isEmpty()) {
            if (SplashCovers211.refresh(1500)) posters = runCatching { Playlists.splashPosters() }.getOrDefault(emptyList())
        } else SplashCovers211.refreshInBackground()
    }
    var elapsed by remember { mutableLongStateOf(0L) }
    var dim by remember { mutableStateOf(false) }
    var lettersIn by remember { mutableIntStateOf(0) }
    var shine by remember { mutableStateOf(false) }
    var out by remember { mutableStateOf(false) }
    val fallStart = 100f

    LaunchedEffect(Unit) {
        launch {
            val start = withFrameMillis { it }
            while (isActive) {
                val now = withFrameMillis { it }
                elapsed = now - start
                if (elapsed > 3500) break
            }
        }
        delay(1050); dim = true
        delay(200)
        for (i in 1..5) { lettersIn = i; delay(80) }
        delay(120); shine = true
        delay(650); out = true
        delay(300); onFinished()
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val tiles = remember(wPx, posters) {
            val columns = if (tv) 9 else 5
            val perColumn = 3
            val colW = wPx / columns
            val g = SeededRandom(42UL)
            val list = ArrayList<SplashTile>()
            for (c in 0 until columns) for (r in 0 until perColumn) {
                val i = c * perColumn + r
                val url = if (posters.isEmpty()) null else posters[i % posters.size]
                val w = colW * (0.82f + g.next() * 0.25f)
                list.add(
                    SplashTile(
                        url = url, seed = i,
                        x = colW * (c + 0.5f) + (g.next() - 0.5f) * colW * 0.3f,
                        width = w,
                        delayMs = (r * 0.32f + g.next() * 0.35f) * 1000f,
                        durationMs = (1.15f + g.next() * 0.55f) * 1000f,
                        startRotation = (g.next() - 0.5f) * 16f,
                        endRotation = (g.next() - 0.5f) * 30f,
                    )
                )
            }
            list
        }

        // vallende covers
        tiles.forEach { t ->
            val wDp = with(density) { t.width.toDp() }
            Box(
                Modifier
                    .size(wDp, wDp * 1.5f)
                    .graphicsLayer {
                        val p = ((elapsed - fallStart - t.delayMs) / t.durationMs).coerceIn(0f, 1f)
                        val e = p * p
                        val h = t.width * 1.5f
                        val y = -t.width * 1.6f + (hPx + t.width * 3.2f) * e
                        translationX = t.x - t.width / 2f
                        translationY = y - h / 2f
                        rotationZ = t.startRotation + (t.endRotation - t.startRotation) * e
                        shadowElevation = 16f
                        shape = RoundedCornerShape(8.dp)
                        clip = true
                    }
            ) { FallingCover(t.url, t.seed) }
        }

        // donker worden zodat de naam eruit springt
        val dimAlpha by animateFloatAsState(if (dim) 1f else 0f, tween(500), label = "dim")
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = dimAlpha }.background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.2f), Color.Black.copy(alpha = 0.95f), Color.Black.copy(alpha = 0.2f)))
            )
        )

        // app-naam
        val letterSize = if (tv) 64f else 70f
        val outScale by animateFloatAsState(if (out) 1.15f else 1f, tween(300), label = "outS")
        val outAlpha by animateFloatAsState(if (out) 0f else 1f, tween(300), label = "outA")
        val lineW by animateDpAsState(if (shine) (letterSize * 3.4f).dp else 0.dp, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow), label = "line")
        Column(
            Modifier.align(Alignment.Center).graphicsLayer { scaleX = outScale; scaleY = outScale; alpha = outAlpha },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((letterSize * 0.02f).dp)) {
                "BINGR".forEachIndexed { i, ch ->
                    val a by animateFloatAsState(
                        if (lettersIn > i) 1f else 0f,
                        spring(dampingRatio = 0.55f, stiffness = 380f), label = "l$i"
                    )
                    Text(
                        ch.toString(), color = Color.White, fontWeight = FontWeight.Black, fontSize = letterSize.sp,
                        modifier = Modifier.graphicsLayer {
                            transformOrigin = TransformOrigin(0.5f, 1f)
                            translationY = (1f - a) * (letterSize * 0.9f).dp.toPx()
                            alpha = a.coerceIn(0f, 1f)
                            val s = 0.6f + 0.4f * a
                            scaleX = s; scaleY = s
                        }
                    )
                }
            }
            Box(
                Modifier.padding(top = 2.dp).width(lineW).height((letterSize * 0.08f).dp)
                    .clip(RoundedCornerShape(50)).background(Theme.red)
            )
        }
    }
}

/** Eén cover; zonder afbeelding een kleurige kaart met filmicoon. */
@Composable
private fun FallingCover(url: String?, seed: Int) {
    val p = PlaylistAvatar.palettes[seed % PlaylistAvatar.palettes.size]
    val icons = listOf(Icons.Default.Movie, Icons.Default.Tv, Icons.Default.Theaters, Icons.Default.LiveTv, Icons.Default.PlayCircle)
    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(p.first), Color(p.second)))),
        contentAlignment = Alignment.Center
    ) {
        Icon(icons[seed % icons.size], null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(tvs(26)))
        if (url != null) {
            coil.compose.AsyncImage(
                model = url, contentDescription = null, modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        }
    }
}
