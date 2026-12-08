package nl.lrvdlinden.bingr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pagina's van Mijn Bingr (build 72): overzicht, Instellingen, Profielen beheren, Account en apparaten, Trakt. */
enum class MyBingrPage { ROOT, SETTINGS, PROFILES, ACCOUNT, TRAKT }

/** Build 146: de tabs van Instellingen (op alle apps gelijk). */
enum class SettingsTab { GENERAL, PLAYBACK, LANGUAGE, SERVERS, PROFILES, ACCOUNT, CONNECTIONS, SUPPORT, DIAGNOSE, ABOUT }

/**
 * Navigatie naar (een pagina van) Mijn Bingr, ook vanuit het profielmenu bovenin (build 72).
 * [jumps] telt op bij elke sprong, zodat Mijn Bingr open subschermen (geschiedenis, collecties…) sluit.
 */
object MyBingrNav {
    var page by mutableStateOf(MyBingrPage.ROOT)
    var jumps by mutableIntStateOf(0)
        private set
    /** Gevraagd tabblad (5 = Mijn Bingr); MainScreen neemt het over en zet het terug op null. */
    var tabRequest by mutableStateOf<Int?>(null)
    /** Build 146: open tab van Instellingen. */
    var settingsTab by mutableStateOf(SettingsTab.GENERAL)

    fun go(p: MyBingrPage) {
        // build 146: Account en apparaten = de tab Account van Instellingen
        if (p == MyBingrPage.ACCOUNT) { openSettings(SettingsTab.ACCOUNT); return }
        page = p
        jumps++
        tabRequest = 5
    }

    /** Build 146: Instellingen op een bepaalde tab (vanuit het profielmenu, Mijn Bingr of een melding). */
    fun openSettings(tab: SettingsTab) {
        settingsTab = tab
        page = MyBingrPage.SETTINGS
        jumps++
        tabRequest = 5
    }
}

/**
 * Ronde avatar van het actieve profiel met een pijltje; tik/OK opent het profielmenu (zoals op bingr.online).
 * Telefoon/tablet: in de bovenbalk; tv: aan het eind van de tabbalk.
 */
@Composable
fun ProfileMenuButton(avatarSize: Dp, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val tv = AppState.isTV
    Box(modifier) {
        Row(
            Modifier.onFocusChanged { focused = it.isFocused }
                .focusLift(1.1f) { open = true }
                .clip(RoundedCornerShape(50))
                .background(if (focused && tv) Color.White.copy(alpha = 0.18f) else Color.Transparent)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(if (focused && tv) Modifier.border(2.dp, Color.White, CircleShape) else Modifier) {
                ProfileAvatar(size = avatarSize)
                // build 146: ongelezen antwoorden van support (Instellingen → Support)
                SupportBadge(SupportCenter.unread, Modifier.align(Alignment.TopEnd))
            }
            Spacer(Modifier.width(4.dp))
            Icon(if (open) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, L("Switch profile"),
                tint = Color.White, modifier = Modifier.size(tvs(18)))
        }
        ProfileMenu(open) { open = false }
    }
}

/**
 * Het profielmenu: de andere profielen (direct wisselen, met pincode als dat profiel er een heeft), dan
 * Wissel van profiel, Profielen beheren (alleen hoofdprofiel), Mijn Bingr, Instellingen, Account en apparaten, Uitloggen.
 * Een DropdownMenu, dus ook met de afstandsbediening te bedienen (eerste item krijgt focus op tv).
 */
@Composable
fun ProfileMenu(expanded: Boolean, onDismiss: () -> Unit) {
    var pinFor by remember { mutableStateOf<ViewerProfile?>(null) }
    var confirmSignOut by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val tv = AppState.isTV

    fun switchTo(p: ViewerProfile) {
        MyBingrNav.page = MyBingrPage.ROOT
        AppState.open(p)
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(Theme.elevated).widthIn(min = if (tv) 300.dp else 240.dp)
    ) {
        val first = remember { FocusRequester() }
        var firstUsed = false
        fun firstOnce(): FocusRequester? = if (!firstUsed) { firstUsed = true; first } else null

        val others = Store.profiles.filter { it.id != Store.activeProfileID }
        others.forEach { p ->
            val locked = ParentalControl.hasPIN(p)
            ProfileMenuItem(p.name, focus = firstOnce(), leading = { ProfileAvatar(p, tvs(30)) }, locked = locked) {
                onDismiss()
                // build 140: een kinderprofiel verlaten = eerst de rekensom (ouderpoort)
                KidsGate.guard { if (ParentalControl.hasPIN(p)) pinFor = p else switchTo(p) }
            }
        }
        if (others.isNotEmpty()) ProfileMenuDivider()
        // build 224: de servers van het account (alleen bij 2 of meer), vinkje bij de actieve; één tik = wisselen, zoals in
        // Instellingen > Servers (AppState.open). Een kinderprofiel moet eerst de rekensom doen.
        val serverEntries = Build224Logic.entries(Store.playlists.map { it.id to it.displayName }, Playlists.source?.id)
        if (serverEntries.isNotEmpty()) {
            Text(L("Servers"), color = Theme.secondary, fontSize = tsp(12), maxLines = 1,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
            serverEntries.forEach { e ->
                val src = Store.playlists.firstOrNull { it.id == e.id }
                ProfileMenuItem(e.title, focus = firstOnce(), checked = e.active,
                    leading = if (src != null) ({ AvatarCircle(src, tvs(30)) }) else null) {
                    onDismiss()
                    if (src != null && Build224Logic.shouldSwitch(e.id, Playlists.source?.id, Store.playlists.map { it.id })) {
                        KidsGate.guard { MyBingrNav.page = MyBingrPage.ROOT; AppState.open(src) }
                    }
                }
            }
            ProfileMenuDivider()
        }
        // build 173: Categorieën (hetzelfde overzicht als het tabblad) boven "Servers vernieuwen": op de telefoon staat Sport in de
        // onderbalk op de plek van Categorieën
        ProfileMenuItem(L("Categories"), Icons.Default.Category, focus = firstOnce()) {
            onDismiss(); ScreensNav.push(ScreenEntry.Categories(Filter.ALL))
        }
        // build 146: alle servers vernieuwen (één voor één, met de bijwerk-indicator), direct boven "Wissel profiel";
        // niet bij een kinderprofiel
        if (Store.activeProfile?.kids != true && Store.playlists.isNotEmpty()) {
            ProfileMenuItem(L("Refresh servers"), Icons.Default.Refresh, focus = firstOnce()) {
                onDismiss()
                if (!Playlists.refreshingAll) AppScope.launch { runCatching { Playlists.refreshAll(spinner = true) } }
            }
        }
        ProfileMenuItem(L("Switch profile"), Icons.Default.People, focus = firstOnce()) {
            onDismiss(); KidsGate.guard { AppState.switchPlaylist() }
        }
        // profielen beheren: alleen het hoofdprofiel (zelfde regel als in Mijn Bingr)
        if (Store.canManage) {
            ProfileMenuItem(L("Manage profiles"), Icons.Default.Edit) { onDismiss(); MyBingrNav.go(MyBingrPage.PROFILES) }
        }
        // build 140: Mijn Bingr, Instellingen en Account vanuit een kinderprofiel: de rekensom zit in MainScreen (tabRequest 5)
        ProfileMenuItem(L("My Bingr"), Icons.Default.Person) { onDismiss(); MyBingrNav.go(MyBingrPage.ROOT) }
        ProfileMenuItem(L("Settings"), Icons.Default.Settings, badge = SupportCenter.unread) { onDismiss(); MyBingrNav.openSettings(SettingsTab.GENERAL) }
        if (Account.isSignedIn) {
            ProfileMenuItem(L("Account & devices"), Icons.Default.AccountCircle) { onDismiss(); MyBingrNav.openSettings(SettingsTab.ACCOUNT) }
        }
        // build 146: Support is een tab in Instellingen (tickets en diagnose)
        ProfileMenuItem(L("Support"), Icons.Default.SupportAgent, badge = SupportCenter.unread) { onDismiss(); MyBingrNav.openSettings(SettingsTab.SUPPORT) }
        if (Account.isSignedIn) {
            ProfileMenuDivider()
            ProfileMenuItem(L("Sign out"), Icons.AutoMirrored.Filled.Logout) { onDismiss(); KidsGate.guard { confirmSignOut = true } }
        }
        LaunchedEffect(Unit) { if (tv) runCatching { first.requestFocus() } }
    }

    pinFor?.let { p ->
        PinPad(L("PIN for %@", p.name), onDismiss = { pinFor = null }, profile = p) { pin ->
            if (ParentalControl.verify(pin, p)) {
                scope.launch { delay(80); switchTo(p) }
                true
            } else false
        }
    }
    if (confirmSignOut) {
        S2ActionDialog(
            L("Sign out of Bingr on this device?"),
            listOf(S2Action(L("Sign out"), Icons.AutoMirrored.Filled.Logout, destructive = true) {
                AppScope.launch { Account.signOut(); AppState.signedOut() }
            }),
            onDismiss = { confirmSignOut = false }
        )
    }
}

@Composable
private fun ProfileMenuItem(
    title: String,
    icon: ImageVector? = null,
    focus: FocusRequester? = null,
    leading: (@Composable () -> Unit)? = null,
    locked: Boolean = false,
    badge: Int = 0,
    checked: Boolean = false,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val lit = focused && AppState.isTV
    val fg = if (lit) Color.Black else Color.White
    DropdownMenuItem(
        text = { Text(title, color = fg, fontSize = tsp(15), maxLines = 1) },
        leadingIcon = {
            if (leading != null) leading()
            else if (icon != null) Icon(icon, null, tint = if (lit) Color.Black else Theme.secondary, modifier = Modifier.size(tvs(20)))
        },
        trailingIcon = {
            if (locked) Icon(Icons.Default.Lock, null, tint = if (lit) Color.Black else Theme.secondary, modifier = Modifier.size(tvs(14)))
            if (checked) Icon(Icons.Default.Check, null, tint = if (lit) Color.Black else Theme.red, modifier = Modifier.size(tvs(18)))
            SupportBadge(badge)
        },
        onClick = onClick,
        modifier = Modifier
            .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .background(if (lit) Color.White else Color.Transparent)
    )
}

@Composable
private fun ProfileMenuDivider() {
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(0.5.dp).background(Color.White.copy(alpha = 0.14f)))
}
