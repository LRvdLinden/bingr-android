package nl.lrvdlinden.bingr

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Poster in 2:3 met "bekeken"-vinkje, label en voortgangsbalk. */
@Composable
fun PosterCard(
    title: String,
    poster: String?,
    modifier: Modifier = Modifier,
    width: Dp = Theme.posterWidth,
    watched: Boolean = false,
    progress: Double? = null,
    badge: String? = null,
    rating: Double? = null,
    /** Kleur van de bron (build 51), als er meerdere bronnen door elkaar staan */
    accent: Color? = null,
    /** Taal van deze versie (build 59), bijv. "NL", "EN · NL ondertitels" of "Multi" — zie [ContentLanguage] */
    language: String? = null,
    /** Label [badge] linksboven in de hoek in plaats van midden onderaan (build 74, rij "Voor jou") */
    badgeTopStart: Boolean = false,
    /** Series (build 75): aantal bekeken afleveringen → rood label "N BEKEKEN" linksboven (onder [badge] als die daar staat) */
    watchedEpisodes: Int = 0,
    /** Extra ruimte boven de labels linksboven (Top 10: onder het "TOP 10"-merkje) */
    topStartInset: Dp = 0.dp,
    /** Build 176: vergrendeld met de pincode van het hoofdprofiel → slotje */
    locked: Boolean = false,
    /** Build 176: voorvertoning (trailer zonder geluid) over de poster, zie [PosterPreviewOverlay] */
    preview: (@Composable BoxScope.() -> Unit)? = null,
    /** Build 196: aantal ongeziene afleveringen na de laatst gekeken (Mijn lijst) → rode banner midden onderaan, 0 = niets */
    newEpisodes: Int = 0,
) {
    Box(modifier.width(width).height(width * 1.5f).clip(RoundedCornerShape(4.dp))) {
        // build 97: TalkBack leest de titel van de poster
        val shown = ContentLanguage.displayTitle(title)
        // build 176: de kleinste passende TMDB-maat voor deze kaart (minder bytes, Coil decodeert op kaartgrootte)
        val px = with(androidx.compose.ui.platform.LocalDensity.current) { width.roundToPx() }
        val sized = androidx.compose.runtime.remember(poster, px) { Build176Logic.Posters.sized(poster, px) }
        RemoteImage(sized, Modifier.matchParentSize(), placeholder = shown, contentDescription = shown)
        preview?.invoke(this)
        if (accent != null) Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(tvs(4)).background(accent))
        // build 154: serie helemaal gezien (`w:s:`) → vinkje in plaats van "N BEKEKEN"
        val seriesDone = watchedEpisodes == Playables.SERIES_WATCHED
        // build 176: het vinkje "Gezien" springt kort in beeld (kleine animatie, geen extra bestanden)
        PopIn(watched || seriesDone, Modifier.align(Alignment.TopEnd).padding(6.dp)) {
            Box(Modifier.size(tvs(20)).clip(CircleShape).background(Theme.red),
                contentAlignment = Alignment.Center) { Icon(Icons.Default.Check, null, tint = Theme.onAccent, modifier = Modifier.size(tvs(13))) }
        }
        if (locked) {
            Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(tvs(20)).clip(CircleShape).background(Color.Black.copy(alpha = 0.7f)),
                contentAlignment = Alignment.Center) { Icon(Icons.Default.Lock, L("Locked"), tint = Color.White, modifier = Modifier.size(tvs(12))) }
        }
        if (rating != null && rating > 0) {
            Row(Modifier.align(Alignment.TopEnd).padding(5.dp).clip(RoundedCornerShape(4.dp)).background(Theme.imdb)
                .padding(horizontal = 5.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Star, null, tint = Color.Black, modifier = Modifier.size(tvs(10)))
                Text(String.format(Localizer.locale, "%.1f", rating), color = Color.Black, fontSize = tsp(10), fontWeight = FontWeight.Bold)
            }
        }
        if (language != null) LanguageStrip(language, Modifier.align(Alignment.BottomCenter))
        if ((badge != null && badgeTopStart) || (watchedEpisodes > 0 && !seriesDone)) {
            Column(
                Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 6.dp + topStartInset + (if (accent != null) tvs(4) else 0.dp)),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (badge != null && badgeTopStart) PosterLabel(badge)
                if (watchedEpisodes > 0 && !seriesDone) PosterLabel(L("%d WATCHED", watchedEpisodes))
            }
        }
        if (badge != null && !badgeTopStart) {
            Text(badge, color = Theme.onAccent, fontSize = tsp(9), fontWeight = FontWeight.Black,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = (if (progress == null) 6.dp else 10.dp) + (if (language != null) tvs(16) else 0.dp))
                    .clip(RoundedCornerShape(2.dp)).background(Theme.red).padding(horizontal = 5.dp, vertical = 2.dp))
        }
        if (progress != null && progress > 0) ProgressBar(progress, Modifier.align(Alignment.BottomCenter))
        // build 196: boven de taalstrook, de voortgangsbalk en het label (midden onderaan)
        if (newEpisodes > 0) {
            NewEpisodesBanner(newEpisodes, Modifier.align(Alignment.BottomCenter).padding(bottom =
                (if (progress == null) 8.dp else 12.dp) + (if (language != null) tvs(16) else 0.dp) +
                    (if (badge != null && !badgeTopStart) tvs(20) else 0.dp)))
        }
    }
}

/**
 * Build 196: rode banner midden onderaan een cover: "Nieuwe aflevering" (één ongeziene) of "Nieuwe afleveringen" (meer).
 * Effen rood met witte tekst en een fijne donkere rand, dus leesbaar op elke cover; alleen tekenwerk (niet focusbaar).
 */
@Composable
fun NewEpisodesBanner(count: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val shape = RoundedCornerShape(3.dp)
    Box(modifier.fillMaxWidth().padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
        Text(if (count == 1) L("New episode") else L("New episodes"), color = Theme.onAccent, fontSize = tsp(9),
            fontWeight = FontWeight.Black, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.clip(shape).background(Theme.red).border(0.75.dp, Color.Black.copy(alpha = 0.4f), shape)
                .padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/** Rood label op een poster (SERIE/FILM, "N BEKEKEN"): witte, vette kleine kapitalen op rood, afgerond. */
@Composable
fun PosterLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Theme.onAccent, fontSize = tsp(9), fontWeight = FontWeight.Black, maxLines = 1,
        style = TextStyle(fontFeatureSettings = "smcp, c2sc"), letterSpacing = 0.3.sp,
        modifier = modifier.clip(RoundedCornerShape(2.dp)).background(Theme.red).padding(horizontal = 5.dp, vertical = 2.dp))
}

/**
 * Taalstrook onderaan een poster (build 59, idee uit UHF): doorschijnend donker, witte kleine kapitalen
 * ("NL", "IT", "EN · NL ondertitels", "Multi").
 */
@Composable
fun LanguageStrip(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(tvs(16)).background(Color.Black.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = Color.White, fontSize = tsp(9), fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp,
            style = TextStyle(fontFeatureSettings = "smcp, c2sc"), maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

/** Taallabel van een film of serie voor [PosterCard] (titel, categorie, anders TMDB). */
fun languageLabel(t: DetailTarget): String? = ContentLanguage.of(t)?.label
fun languageLabel(m: Movie): String? = ContentLanguage.of(m)?.label
fun languageLabel(s: Series): String? = ContentLanguage.of(s)?.label

/** Netflix-Top 10: groot zwart cijfer met grijze rand, poster schuift er half overheen. */
@Composable
fun Top10Card(rank: Int, title: String, poster: String?, watched: Boolean = false, badge: String? = null, language: String? = null,
              watchedEpisodes: Int = 0) {
    val w = Theme.posterWidth * 1.08f
    val h = w * 1.5f
    val measurer = rememberTextMeasurer()
    val numW = if (rank >= 10) h * 0.78f else h * 0.46f
    Row(verticalAlignment = Alignment.Bottom) {
        Box(Modifier.width(numW).height(h).drawWithContent {
            val style = TextStyle(fontSize = (h.value * 0.86f).sp, fontWeight = FontWeight.Black, letterSpacing = (-4).sp)
            val layout = measurer.measure("$rank", style)
            val x = size.width - layout.size.width + size.width * 0.12f
            val y = size.height - layout.size.height * 0.92f
            drawText(layout, color = Color.Black, topLeft = androidx.compose.ui.geometry.Offset(x, y))
            drawText(layout, color = Color(0xFF8C8C8C), topLeft = androidx.compose.ui.geometry.Offset(x, y),
                drawStyle = Stroke(width = (h.value / 45f).coerceAtLeast(3f)))
        })
        Box(Modifier.offset(x = -(h * 0.16f))) {
            PosterCard(title, poster, width = w, watched = watched, badge = badge, language = language,
                watchedEpisodes = watchedEpisodes, topStartInset = tvs(28))
            Column(Modifier.padding(5.dp).clip(RoundedCornerShape(2.dp)).background(Theme.red).padding(horizontal = 3.dp, vertical = 1.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("TOP", color = Theme.onAccent, fontSize = tsp(6), fontWeight = FontWeight.Black, lineHeight = tsp(7))
                Text("10", color = Theme.onAccent, fontSize = tsp(11), fontWeight = FontWeight.Black, lineHeight = tsp(11))
            }
        }
    }
}

/** Horizontale rij met titel en "Bekijk allemaal" (Netflix "rij"). */
@Composable
fun MediaRow(
    title: String,
    onSeeAll: (() -> Unit)? = null,
    /** Build 227: eigen kop (bijv. het BingrTV-logo) in plaats van de titeltekst; [title] blijft de naam van de rij. */
    titleContent: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Theme.edge), verticalAlignment = Alignment.CenterVertically) {
            if (titleContent != null) Box(Modifier.weight(1f)) { titleContent() }
            else Text(title, color = Color.White, fontSize = Theme.titleSize, fontWeight = FontWeight.Bold, maxLines = 1,
                modifier = Modifier.weight(1f))
            if (onSeeAll != null) {
                Text(L("See all"), color = Color.White, fontSize = tsp(14), fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.focusLift(1.06f, dimWhenIdle = true, onClick = onSeeAll).padding(6.dp))
            }
        }
        Spacer(Modifier.height(tvs(8)))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Theme.edge, vertical = if (AppState.isTV) 14.dp else 0.dp),
            horizontalArrangement = Arrangement.spacedBy(Theme.rowSpacing),
            content = content
        )
    }
}

/** Zenderkaart (logo + wat er nu speelt). */
@Composable
fun ChannelCard(channel: Channel, now: EPGProgram?, favorite: Boolean = false, modifier: Modifier = Modifier, accent: Color? = null) {
    Column(modifier.width(tvs(180)).clip(RoundedCornerShape(6.dp)).background(Theme.card)
        .then(if (accent != null) Modifier.border(2.dp, accent, RoundedCornerShape(6.dp)) else Modifier).padding(10.dp)) {
        Box(Modifier.fillMaxWidth().height(tvs(60))) {
            RemoteImage(channel.logo, Modifier.matchParentSize(), placeholder = channel.displayName.take(3), fit = true)
            if (favorite) Icon(Icons.Default.Star, null, tint = Theme.imdb, modifier = Modifier.align(Alignment.TopEnd).size(14.dp))
            // build 176: vergrendeld met de pincode van het hoofdprofiel
            if (Store.lockedChannels.isNotEmpty() && Store.isChannelLocked(channel.sourceID, channel.id))
                Icon(Icons.Default.Lock, L("Locked"), tint = Color.White, modifier = Modifier.align(Alignment.TopStart).size(14.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(channel.displayName, color = Color.White, fontSize = tsp(13), fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (now != null) {
            Text(now.title, color = Theme.secondary, fontSize = tsp(11), maxLines = 1)
            Spacer(Modifier.height(4.dp)); ProgressBar(now.progress)
        }
    }
}

/** Sectiekop zoals in Instellingen. */
@Composable
fun SectionHeader(text: String) {
    Text(text.uppercase(), color = Color(0xFF8E8E93), fontSize = tsp(12),
        modifier = Modifier.padding(start = Theme.edge + 16.dp, top = 18.dp, bottom = 6.dp), textAlign = TextAlign.Start)
}

// MARK: avatars (profielen en servers)

/** Drawable-id van een getekend figuurtje ("kid01" … "kid16", res/drawable-nodpi), of null. */
fun avatarDrawable(symbol: String): Int? = when (symbol) {
    "kid01" -> R.drawable.kid01; "kid02" -> R.drawable.kid02; "kid03" -> R.drawable.kid03; "kid04" -> R.drawable.kid04
    "kid05" -> R.drawable.kid05; "kid06" -> R.drawable.kid06; "kid07" -> R.drawable.kid07; "kid08" -> R.drawable.kid08
    "kid09" -> R.drawable.kid09; "kid10" -> R.drawable.kid10; "kid11" -> R.drawable.kid11; "kid12" -> R.drawable.kid12
    "kid13" -> R.drawable.kid13; "kid14" -> R.drawable.kid14; "kid15" -> R.drawable.kid15; "kid16" -> R.drawable.kid16
    else -> null
}

/** Drawable-id van het figuurtje van deze avatar (null = pictogram). */
val PlaylistAvatar.drawableRes: Int? get() = if (isIllustration) avatarDrawable(symbol) else null

/**
 * Ronde avatar: foto, getekend figuurtje of pictogram op kleurverloop.
 * [ring] = witte rand (focus op TV), [editing] = potloodje erover, [badge] = rood rondje met poppetje rechtsonder
 * (hoofdaccount).
 */
@Composable
fun AvatarView(
    avatar: PlaylistAvatar,
    photo: Bitmap?,
    size: Dp,
    ring: Boolean = false,
    editing: Boolean = false,
    badge: Boolean = false,
) {
    val pal = PlaylistAvatar.palettes[Math.floorMod(avatar.colorIndex, PlaylistAvatar.palettes.size)]
    val image = remember(photo) { photo?.asImageBitmap() }
    Box(Modifier.size(size)) {
        Box(
            Modifier.matchParentSize().clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(pal.first), Color(pal.second)))),
            contentAlignment = Alignment.Center
        ) {
            val res = avatar.drawableRes
            when {
                image != null -> Image(image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                res != null -> Image(painterResource(res), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                else -> AvatarGlyph(avatar.symbol, size * 0.5f)
            }
            if (editing) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Edit, null, tint = Color.White, modifier = Modifier.size(size * 0.3f))
                }
            }
        }
        if (ring) Box(Modifier.matchParentSize().border(tvs(3), Color.White, CircleShape))
        if (badge) {
            val b = (size * 0.24f).coerceIn(16.dp, 36.dp)
            Box(
                Modifier.align(Alignment.BottomEnd).size(b).clip(CircleShape).background(Theme.red)
                    .border(2.dp, Color.Black, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Person, null, tint = Theme.onAccent, modifier = Modifier.size(b * 0.6f))
            }
        }
    }
}

/**
 * Avatar van een kijkprofiel (standaard het actieve profiel): foto, figuurtje of emoji.
 * Zonder profiel een donkere cirkel.
 */
@Composable
fun ProfileAvatar(
    profile: ViewerProfile? = Store.activeProfile,
    size: Dp,
    ring: Boolean = false,
    editing: Boolean = false,
    badge: Boolean = false,
) {
    if (profile == null) {
        Box(Modifier.size(size).clip(CircleShape).background(Theme.elevated)
            .then(if (ring) Modifier.border(tvs(3), Color.White, CircleShape) else Modifier))
        return
    }
    val v = Store.photoVersion
    val photo = remember(profile.id, v) { Store.photo(profile.id) }
    AvatarView(profile.avatar, photo, size, ring = ring, editing = editing, badge = badge)
}

/** Kleur van een bron uit het avatar-palet (avatar.colorIndex), voor badges en accenten (build 51). */
fun sourceColor(p: PlaylistSource): Color {
    val pal = PlaylistAvatar.palettes[Math.floorMod(p.avatar.colorIndex, PlaylistAvatar.palettes.size)]
    return Color(pal.first)
}

/** Klein label met de naam en kleur van een bron. */
@Composable
fun SourceBadge(p: PlaylistSource) {
    val c = sourceColor(p)
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.22f)).border(1.dp, c, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(tvs(7)).clip(CircleShape).background(c))
        Spacer(Modifier.width(5.dp))
        Text(p.name, color = Color.White, fontSize = tsp(10), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}


/**
 * Build 176: kleine animatie voor een vinkje, belletje of plus/vinkje (Gezien, herinnering, Mijn lijst): springt met een
 * veer in beeld en krimpt weg. Compose-animatie, geen Lottie-bestanden (lichter, geen extra bibliotheek).
 */
@Composable
fun PopIn(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.animation.AnimatedVisibility(
        visible, modifier,
        enter = androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f), initialScale = 0.3f) +
            androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.scaleOut(targetScale = 0.6f) + androidx.compose.animation.fadeOut(),
    ) { content() }
}

/** Build 176: een icoon dat bij elke wissel (bijv. belletje aan/uit, plus → vinkje) even opveert en kantelt. */
@Composable
fun Modifier.bounceOnChange(key: Any?): Modifier {
    val scale = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    val rot = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    var first by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    androidx.compose.runtime.LaunchedEffect(key) {
        if (first) { first = false; return@LaunchedEffect }
        kotlinx.coroutines.coroutineScope {
            launch { scale.snapTo(0.7f); scale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.35f, stiffness = 600f)) }
            launch { rot.animateTo(0f, androidx.compose.animation.core.keyframes { durationMillis = 420; -14f at 80; 12f at 180; -6f at 280; 0f at 420 }) }
        }
    }
    return this.graphicsLayer { scaleX = scale.value; scaleY = scale.value; rotationZ = rot.value }
}
