package nl.lrvdlinden.bingr

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Build 201: scherm "Verbinding vereist" (over alles heen): het bewaarde toegangsrecht is verlopen en de server geeft geen
 * antwoord. Niets wordt gewist; Opnieuw proberen haalt het recht op, Uitloggen kan altijd.
 */
@Composable
fun ConnectRequiredScreen() {
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val first = rememberInitialFocus(key = "connect")
    BackHandler { MainActivity.current?.moveTaskToBack(true) }
    Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = tvs(28)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BingrLogo(tsp(30))
            Spacer(Modifier.height(tvs(22)))
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = Theme.edge),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(tvs(12)),
            ) {
                // build 223: bereikte de app de server wel (weigert of faalt), dan geen "Connect to the internet" maar een neutrale tekst
                val reached = Entitlements.serverReached
                Text(if (reached) L("Can't check your account") else L("Connection required"), color = Color.White, fontSize = tsp(24),
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(if (reached) L("Bingr reached the server, but it couldn't confirm your account right now. This is usually temporary. Try again in a moment. Your servers, lists, profiles and settings are saved.")
                     else L("Bingr could not check your account for a while, so watching is paused. Connect to the internet and try again. Your servers, lists, profiles and settings are saved."),
                    color = Theme.secondary, fontSize = tsp(15), textAlign = TextAlign.Center)
                error?.let { Text(it, color = Theme.red, fontSize = tsp(13), textAlign = TextAlign.Center) }
                if (working) CircularProgressIndicator(color = Theme.red)
                Spacer(Modifier.height(tvs(4)))
                NetflixButton(L("Try again"), Icons.Default.Refresh, kind = NetflixKind.PRIMARY,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).focusRequester(first)) {
                    if (working) return@NetflixButton
                    working = true; error = null
                    AppScope.launch {
                        val ok = runCatching { Entitlements.fetch() }.getOrDefault(false)
                        // build 223: de melding volgt de laatste fout: alleen "geen internet" als er echt geen verbinding was
                        if (!ok && !Entitlements.serverReached) error = L("No internet connection.")
                        working = false
                    }
                }
                // build 223: korte foutcode in kleine tekst (geen tokens, adressen of persoonsgegevens)
                Entitlements.failureCode?.let { c ->
                    Text(L("Code: %@", c), color = Theme.secondary.copy(alpha = 0.7f), fontSize = tsp(11),
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, textAlign = TextAlign.Center)
                }
                NetflixButton(L("Sign out"), Icons.AutoMirrored.Filled.Logout, kind = NetflixKind.SECONDARY,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp)) { confirmSignOut = true }
            }
        }
    }
    if (confirmSignOut) {
        S2ActionDialog(
            L("Sign out of Bingr on this device?"),
            listOf(S2Action(L("Sign out"), Icons.AutoMirrored.Filled.Logout, destructive = true) {
                AppScope.launch { runCatching { Account.signOut() }; AppState.signedOut() }
            }),
            onDismiss = { confirmSignOut = false }
        )
    }
}

/**
 * Build 201: verplichte update. Blokkerend scherm met één knop "Download update" (opent het adres van de server, standaard
 * https://bingr.online/apk). Kan er geen browser open (Android TV), dan staan het adres en een QR-code op het scherm.
 */
@Composable
fun UpdateRequiredScreen() {
    val ctx = LocalContext.current
    var noBrowser by remember { mutableStateOf(AppState.isTV) }
    val first = rememberInitialFocus(key = "update")
    val url = AppUpdate.url
    BackHandler { MainActivity.current?.moveTaskToBack(true) }
    Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = tvs(28)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BingrLogo(tsp(30))
            Spacer(Modifier.height(tvs(22)))
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = Theme.edge),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(tvs(12)),
            ) {
                Text(L("Update available"), color = Color.White, fontSize = tsp(24), fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center)
                Text(L("Update Bingr to continue."), color = Theme.secondary, fontSize = tsp(15), textAlign = TextAlign.Center)
                Spacer(Modifier.height(tvs(4)))
                NetflixButton(L("Download update"), Icons.Default.OpenInBrowser, kind = NetflixKind.PRIMARY,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).focusRequester(first)) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        .addCategory(Intent.CATEGORY_BROWSABLE)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (runCatching { ctx.startActivity(intent) }.isFailure) noBrowser = true
                }
                if (noBrowser) {
                    Text(url, color = Color.White, fontSize = tsp(14), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    QrCodeImage(url, tvs(170))
                }
            }
        }
    }
}
