package nl.lrvdlinden.bingr

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalMovies
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp

/**
 * Build 197: profiel- en collectie-symbolen zijn echte pictogrammen (Material Icons), nergens meer emoji-tekens.
 * De sleutels zijn de gedeelde symboolnamen (SF Symbols op Apple; dezelfde naam gaat naar de server en de webspeler),
 * zie [Build197Logic.Avatar]. Oudere opgeslagen of gesynchroniseerde emoji-tekens worden bij het lezen omgezet
 * ([canonical]).
 */
object AvatarIcons {
    /** De keuze in de kiezers (zelfde volgorde als vroeger de emoji). */
    val keys: List<String> get() = Build197Logic.Avatar.keys

    /** De sleutel voor een opgeslagen symbool: sleutel/kidNN blijft, een oud emoji-teken wordt omgezet, de rest wordt "tv". */
    fun canonical(symbol: String): String = Build197Logic.Avatar.canonical(symbol)

    fun vector(symbol: String): ImageVector = when (canonical(symbol)) {
        "globe" -> Icons.Default.Public
        "sportscourt" -> Icons.Default.SportsSoccer
        "crown" -> Icons.Default.WorkspacePremium
        "flame" -> Icons.Default.LocalFireDepartment
        "film" -> Icons.Default.Movie
        "popcorn" -> Icons.Default.LocalMovies
        "star" -> Icons.Default.Star
        "gamecontroller" -> Icons.Default.SportsEsports
        "moon.stars" -> Icons.Default.NightsStay
        "bolt" -> Icons.Default.Bolt
        "heart" -> Icons.Default.Favorite
        "waveform.path.ecg" -> Icons.Default.Headphones
        "hare" -> Icons.Default.Pets
        "forward" -> Icons.Default.RocketLaunch
        "sparkle" -> Icons.Default.AutoAwesome
        "link" -> Icons.Default.Link
        "bubble.left" -> Icons.Default.ChatBubble
        "wifi" -> Icons.Default.Wifi
        "umbrella" -> Icons.Default.BeachAccess
        "play" -> Icons.Default.PlayArrow
        "book.closed" -> Icons.Default.AutoStories
        "person" -> Icons.Default.Person
        "paintbrush" -> Icons.Default.Palette
        else -> Icons.Default.Tv
    }
}

/** Het pictogram van een profiel- of collectiesymbool (vervangt het emoji-teken). */
@Composable
fun AvatarGlyph(symbol: String, size: Dp, tint: Color = Color.White) {
    Icon(AvatarIcons.vector(symbol), null, tint = tint, modifier = Modifier.size(size))
}
