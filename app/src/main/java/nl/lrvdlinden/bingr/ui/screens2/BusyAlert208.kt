package nl.lrvdlinden.bingr

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Build 208: bovenop alles (ook de speler): de korte banner na een omleiding naar een andere server en de melding
 * "Alle streams bezet". Geen van beide raakt wat er speelt: de banner neemt geen focus en de melding wordt alleen
 * getoond als de nieuwe start NIET is begonnen.
 */
@Composable
fun BusyOverlay208() {
    Failover208.banner?.let { BusyBanner208(it) }
    Failover208.alert?.let { BusyAlertDialog208(it) }
}

@Composable
private fun BusyBanner208(text: String) {
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp, start = Theme.edge, end = Theme.edge),
        contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier.widthIn(max = 760.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Theme.elevated).padding(tvs(14)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tvs(14))
        ) {
            Icon(Icons.Filled.SwapHoriz, null, tint = Theme.red, modifier = Modifier.size(tvs(22)))
            Text(text, color = Color.White, fontSize = tsp(14), fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BusyAlertDialog208(a: Failover208.Alert) {
    // TV: focus op de eerste knop (ook na de spinner van "Opnieuw proberen")
    val first = rememberInitialFocus(key = a to Failover208.retrying)
    BackHandler { Failover208.close() }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f))
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = Theme.edge)
                .clip(RoundedCornerShape(18.dp)).background(Theme.elevated).padding(tvs(22)),
            verticalArrangement = Arrangement.spacedBy(tvs(12))
        ) {
            Text(L("All streams busy"), color = Color.White, fontSize = tsp(22), fontWeight = FontWeight.Bold)
            Text(
                if (Build208Logic.bodyKind(a.somethingPlaying) == Build208Logic.BodyKind.KEEPS_PLAYING)
                    L("None of your servers has a free stream for %@. What you are already watching keeps playing.", a.itemTitle)
                else L("None of your servers has a free stream for %@. Try again later.", a.itemTitle),
                color = Theme.secondary, fontSize = tsp(15)
            )
            Column(verticalArrangement = Arrangement.spacedBy(tvs(6))) {
                for (r in a.rows) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(tvs(10))) {
                        Text(r.serverName, color = Color.White, fontSize = tsp(15), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (r.status == Build208Logic.Status.BUSY) (L("busy") + Build208Logic.counts(r.max, r.active).let { if (it.isEmpty()) "" else " $it" }) else L("not available"),
                            color = if (r.status == Build208Logic.Status.BUSY) Theme.red else Theme.secondary, fontSize = tsp(14))
                    }
                }
            }
            if (a.watchers.isNotEmpty() || a.noOtherDevice) {
                Column(verticalArrangement = Arrangement.spacedBy(tvs(4))) {
                    if (a.noOtherDevice) Text(L("No other device of your account is watching; your provider still reports the connection as busy (it may be another account or an app outside Bingr)."),
                        color = Theme.secondary, fontSize = tsp(14))
                    for (w in a.watchers) Text(w, color = Color.White, fontSize = tsp(14), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = tvs(8)), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                if (Failover208.retrying) CircularProgressIndicator(color = Theme.red)
                else {
                    NetflixButton(L("Retry search"), Icons.Filled.Refresh, modifier = Modifier.focusRequester(first)) { Failover208.retry() }
                    NetflixButton(L("Close"), Icons.Filled.Close, kind = NetflixKind.SECONDARY) { Failover208.close() }
                }
            }
        }
    }
}
