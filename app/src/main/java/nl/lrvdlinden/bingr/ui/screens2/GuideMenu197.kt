package nl.lrvdlinden.bingr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// MARK: - Build 197: Live TV-gids: ronde menuknop + zoekknop en het menu (gelijk aan Apple TV) --------------------
// De kopregel van de gids heeft nog maar twee ronde knoppen: het menu (schuifjes) en zoeken. Het menu bevat: de categorie
// (opent het submenu met precies de lijst van de vroegere categoriekiezer), de weergave (Raster of Lijst) en Ga naar
// (Radio en Multiview). D-pad: de focus staat bij openen op de eerste rij, terug sluit eerst het submenu.

/** Ronde knop (menu of zoeken) in de kopregel van de gids: donker, op TV bij focus wit met zwart icoon. */
@Composable
internal fun GuideRoundIcon(icon: ImageVector, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val light = focused && AppState.isTV
    Box(
        modifier.size(tvs(40)).onFocusChanged { focused = it.isFocused }
            .focusLift(1.1f, onClick = onClick)
            .clip(CircleShape).background(if (light) Color.White else Theme.elevated),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, tint = if (light) Color.Black else Color.White, modifier = Modifier.size(tvs(20)))
    }
}

/** De twee knoppen naast elkaar: menu en zoeken. */
@Composable
internal fun GuideMenuButtons(onMenu: () -> Unit, onSearch: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        GuideRoundIcon(Icons.Default.Tune, L("Menu"), onClick = onMenu)
        GuideRoundIcon(Icons.Default.Search, L("Search"), onClick = onSearch)
    }
}

/** Pictogram van een groep (categorie) in het submenu. */
internal fun guideGroupIcon(key: String): ImageVector? = when {
    key == "*" -> Icons.Default.Tv
    key == "@fav" -> Icons.Default.Star
    key == "@recent" -> Icons.Default.Schedule
    key == Build194Logic.GROUP_KEY -> Icons.Default.History
    key == "@events" -> Icons.Default.Bolt
    key == "@radio" -> Icons.Default.Radio
    key.startsWith("@col:") -> Icons.Default.VideoLibrary
    else -> null
}

@Composable
private fun MenuHeading(text: String) {
    Text(text.uppercase(), color = Theme.secondary, fontSize = tsp(11), fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp))
}

@Composable
private fun MenuRow(
    title: String, icon: ImageVector?, modifier: Modifier = Modifier, value: String? = null, chevron: Boolean = false,
    selected: Boolean = false, focusRequester: FocusRequester? = null, onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val fg = if (focused) Color.Black else Color.White
    val sub = if (focused) Color(0xFF444444) else Theme.secondary
    Row(
        modifier.fillMaxWidth().then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusLift(1f, onClick = onClick)
            .clip(shape).background(if (focused) Color.White else if (selected) Color(0xFF2B2B2B) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = tvs(11)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = fg, modifier = Modifier.size(tvs(20))); Spacer(Modifier.width(12.dp)) }
        else Spacer(Modifier.width(tvs(32)))
        Text(title, color = fg, fontSize = tsp(16), fontWeight = if (selected || chevron) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (value != null) { Spacer(Modifier.width(8.dp)); Text(value, color = sub, fontSize = tsp(13), maxLines = 1) }
        if (chevron) { Spacer(Modifier.width(4.dp)); Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = sub, modifier = Modifier.size(tvs(22))) }
        if (selected) { Spacer(Modifier.width(8.dp)); Icon(Icons.Default.Check, null, tint = fg, modifier = Modifier.size(tvs(18))) }
    }
}

@Composable
private fun MenuSegment(title: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(9.dp)
    val light = on || focused
    Row(
        modifier.onFocusChanged { focused = it.isFocused }.focusLift(1f, onClick = onClick).clip(shape)
            .background(if (light) Color.White else Color.Transparent)
            .then(if (focused && !on) Modifier.border(2.dp, Color.White, shape) else Modifier)
            .padding(vertical = tvs(10)),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = if (light) Color.Black else Color.White, modifier = Modifier.size(tvs(18)))
        Spacer(Modifier.width(8.dp))
        Text(title, color = if (light) Color.Black else Color.White, fontSize = tsp(15), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/**
 * Het menu van de gids. [groupsIn] zijn dezelfde sleutels als de vroegere categoriekiezer ([titleOf] geeft de naam), [current]
 * de gekozen groep. Elke keuze sluit het menu; Raster/Lijst wisselt de weergave ([onGrid]).
 */
@Composable
fun GuideMenuDialog(
    groupsIn: List<String>,
    current: String,
    searching: Boolean,
    titleOf: (String) -> String,
    grid: Boolean,
    hasRadio: Boolean,
    multiviewEnabled: Boolean,
    onPickGroup: (String) -> Unit,
    onAllCategories: () -> Unit,
    onGrid: (Boolean) -> Unit,
    onRadio: () -> Unit,
    onMultiview: () -> Unit,
    onDismiss: () -> Unit,
) {
    val groups = remember(groupsIn) { groupsIn.distinct() }   // sleutels in een lazy lijst moeten uniek zijn
    var sub by remember { mutableStateOf(false) }
    val tv = AppState.isTV
    val cfg = LocalConfiguration.current
    val maxH = (cfg.screenHeightDp * 0.78f).dp
    Dialog(
        onDismissRequest = { if (sub) sub = false else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(Modifier.fillMaxSize().systemBarsPadding().pointerInput(Unit) { detectTapGestures { onDismiss() } }) {
            Column(
                Modifier.align(Alignment.TopStart)
                    .padding(start = if (tv) 36.dp else 12.dp, end = 12.dp, top = if (tv) tvs(104) else 96.dp)
                    .widthIn(min = 260.dp, max = if (tv) 480.dp else 380.dp).fillMaxWidth()
                    .heightIn(max = maxH)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .clip(RoundedCornerShape(18.dp)).background(Color(0xFF161616))
                    .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(18.dp))
                    .padding(8.dp)
            ) {
                if (!sub) {
                    val first = remember { FocusRequester() }
                    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        MenuHeading(L("Channels"))
                        MenuRow(if (searching) L("All channels") else titleOf(current), guideGroupIcon(current) ?: Icons.Default.Tv,
                            chevron = true, focusRequester = first) { sub = true }
                        MenuHeading(L("Display"))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).clip(RoundedCornerShape(11.dp))
                            .background(Color(0xFF0C0C0C)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            MenuSegment(L("Grid"), Icons.Default.GridView, grid, Modifier.weight(1f)) { onDismiss(); onGrid(true) }
                            MenuSegment(L("List"), Icons.AutoMirrored.Filled.List, !grid, Modifier.weight(1f)) { onDismiss(); onGrid(false) }
                        }
                        if (hasRadio || multiviewEnabled) MenuHeading(L("Go to"))
                        if (hasRadio) MenuRow(L("Radio"), Icons.Default.Radio, chevron = true) { onDismiss(); onRadio() }
                        if (multiviewEnabled) MenuRow("Multiview", Icons.Default.GridView, chevron = true) { onDismiss(); onMultiview() }
                    }
                } else {
                    // submenu Categorie: terugknop, "Alle categorieën" en de groepen, de gekozen gemarkeerd
                    val back = remember { FocusRequester() }
                    val cur = remember { FocusRequester() }
                    val state = rememberLazyListState()
                    val idx = groups.indexOf(current).let { if (it >= 0 && !searching) it + 1 else -1 }
                    LaunchedEffect(Unit) {
                        if (idx >= 0) { runCatching { state.scrollToItem(idx) }; withFrameNanos { }; runCatching { cur.requestFocus() } }
                        else runCatching { back.requestFocus() }
                    }
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        GuideRoundIcon(Icons.AutoMirrored.Filled.ArrowBack, L("Back"), Modifier.focusRequester(back)) { sub = false }
                        Spacer(Modifier.width(12.dp))
                        Text(L("Category"), color = Color.White, fontSize = tsp(20), fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    LazyColumn(Modifier.fillMaxWidth(), state = state) {
                        item(key = "all-categories") {
                            MenuRow(L("All categories"), Icons.Default.GridView, chevron = true) { onDismiss(); onAllCategories() }
                        }
                        itemsIndexed(groups, key = { _, g -> g }) { i, g ->
                            val on = g == current && !searching
                            MenuRow(titleOf(g), guideGroupIcon(g), selected = on,
                                focusRequester = if (i + 1 == idx) cur else null) { onDismiss(); onPickGroup(g) }
                        }
                    }
                }
            }
        }
    }
}
