package nl.lrvdlinden.bingr

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Build 217: genrefilter naast "Sorteren" in categorie- en serverlijsten (logica: Build217Logic, tests: Build217LogicTest).
 * Genres van een titel: TMDB-genre-id's (AgeRatings, op de achtergrond aangevuld en gecachet) en de genretekst van de metadata
 * (Metadata, "Action, Sci-Fi" / "Komedie/Actie"), genormaliseerd naar vaste slugs; meerdere genres tegelijk = AND.
 */
object GenreFilter217 {
    /** Slugs van één titel uit wat er in de caches staat (dit wordt completer naarmate de aanvulling op de achtergrond klaar is). */
    fun genresOf(t: DetailTarget): Set<String> {
        val omdb = when (t) {
            is DetailTarget.MovieT -> Metadata.cached(t.movie)?.genre
            is DetailTarget.SeriesT -> Metadata.cached(t.series)?.genre
        }
        val out = HashSet<String>()
        Genres.of(AgeRatings.cached(t)?.genres, omdb, t.isSeries, out)
        out.addAll(Build217Logic.fromNames(omdb))
        return out
    }

    /** Sleutel van een titel in de lijst (soort + id), zoals het raster ze al gebruikt. */
    fun key(t: DetailTarget): String = (if (t.isSeries) "s:" else "m:") + t.id

    fun label(slug: String): String = Genres.bySlug[slug]?.name?.let { L(it) } ?: slug
}

/**
 * Het uitklapmenu van het genrefilter: meerdere genres aan/uit (het menu blijft open), met aantallen en "Wis filter".
 * Zelfde stijl als het sorteermenu; het eerste item krijgt focus (afstandsbediening/D-pad op Android TV).
 */
@Composable
fun GenreFilterMenu(
    open: Boolean,
    options: List<Pair<String, Int>>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    filling: Boolean = false,
) {
    DropdownMenu(
        expanded = open,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(Theme.elevated).heightIn(max = 460.dp)
    ) {
        val fr = remember { FocusRequester() }
        val note = Build217Logic.note(options.isNotEmpty(), filling)
        if (selected.isNotEmpty()) {
            DropdownMenuItem(
                text = { Text(L("Clear filter"), color = Theme.red, fontSize = tsp(15), fontWeight = FontWeight.SemiBold) },
                onClick = onClear,
                modifier = Modifier.focusRequester(fr)
            )
        }
        options.forEachIndexed { i, (slug, n) ->
            val isSel = slug in selected
            DropdownMenuItem(
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(GenreFilter217.label(slug), color = Color.White, fontSize = tsp(15),
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal)
                        Text("  $n", color = Theme.secondary, fontSize = tsp(13))
                    }
                },
                trailingIcon = { if (isSel) Icon(Icons.Default.Check, null, tint = Theme.red, modifier = Modifier.size(tvs(20))) },
                onClick = { onToggle(slug) },
                modifier = if (i == 0 && selected.isEmpty()) Modifier.focusRequester(fr) else Modifier
            )
        }
        // build 218: de genres die er al zijn staan er meteen; "Bezig met aanvullen…" is alleen een kleine regel onderaan
        // (of de enige regel zolang er nog geen genre bekend is) en verdwijnt zodra de aanvulling klaar is
        if (note != Build217Logic.Note.NONE) {
            DropdownMenuItem(
                text = { Text(L("Filling in…"), color = Theme.secondary, fontSize = tsp(if (note == Build217Logic.Note.SMALL) 12 else 14)) },
                onClick = {},
                enabled = false,
            )
        }
        LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    }
}
