// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Build 142 · "Hintergrund" in Design & Darstellung, tidied into four choices on one springy switch:
 *  - Design: the design's own ground (colour and gradient).
 *  - Farben: the person's own colour field. In the studio, spots of colour are set on a grid like the network plan's
 *    (tap an empty point), moved (drag), mixed (drag onto another) and removed (tap); "Übernehmen" lets them spread
 *    evenly over the grid and melt into one another – how far, the softness slider decides.
 *  - Motiv: wallpaper illustrations organised by the app's design sections.
 *  - Foto: the person's pictures (up to six), sharp or softened.
 * A veil in the design's ground colour keeps text readable. The new background spreads like a liquid from the place
 * that was tapped (Wallpaper.kt).
 */
/** Build 172: each choice has its own symbol above its name, so a longer name like "Generator" never gets cut off. */
private enum class BackgroundTab(val titleKey: String, val icon: Int) {
    DESIGN("Design", R.drawable.ic_bg_design), COLORS("Generator", R.drawable.ic_bg_generator),
    MOTIF("Motiv", R.drawable.ic_bg_motif), PHOTO("Foto", R.drawable.ic_bg_photo)
}

private fun WallpaperSettings.tab() = when (kind) {
    WallpaperKind.DESIGN -> BackgroundTab.DESIGN
    WallpaperKind.PLAIN, WallpaperKind.COLOR, WallpaperKind.GRADIENT -> BackgroundTab.COLORS
    WallpaperKind.MOTIF -> BackgroundTab.MOTIF
    WallpaperKind.PICTURE -> BackgroundTab.PHOTO
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperFrame(settings: AppSettings, update: (Boolean, (WallpaperSettings) -> WallpaperSettings) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val stage = LocalWallpaperStage.current
    val scheme = MaterialTheme.colorScheme
    val systemDark = isSystemInDarkTheme()
    val activeNight = settings.dayNightIsNight(systemDark)
    val currentActiveNight by rememberUpdatedState(activeNight)
    // Build 153: no own day/night switch any more – the frame edits the background of the half shown now
    // (sun or moon at the top). Day and night keep their backgrounds independently.
    val night = activeNight
    val paper = settings.wallpaperFor(night)
    val otherSettings = remember(settings, night, activeNight, systemDark) {
        if (night == activeNight) null else settings.withDayNight(night, systemDark)
    }
    val otherScheme = remember(otherSettings, context, systemDark) {
        otherSettings?.let { resolveColorScheme(context, it, systemDark) }
    }
    val editorScheme = otherScheme ?: scheme
    val editorTheme = if (otherSettings != null) otherSettings.appTheme else LocalAppVisuals.current.theme
    var tab by remember(night) { mutableStateOf(paper.tab()) }
    var busy by remember { mutableStateOf(false) }
    var failedNight by remember { mutableStateOf<Boolean?>(null) }
    var studio by remember(night) { mutableStateOf(false) }
    var allMotifs by remember(night) { mutableStateOf(false) }
    var addOrigin by remember { mutableStateOf<Offset?>(null) }
    var photoNight by rememberSaveable { mutableStateOf<Boolean?>(null) }
    fun choose(origin: Offset?, change: (WallpaperSettings) -> WallpaperSettings) {
        if (night == activeNight) stage?.origin = origin
        update(night, change)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val targetNight = photoNight ?: night
        photoNight = null
        if (uri == null) return@rememberLauncherForActivityResult
        val origin = addOrigin
        scope.launch {
            busy = true
            failedNight = null
            val metrics = context.resources.displayMetrics
            val name = runCatching {
                withContext(Dispatchers.IO) { WallpaperFiles.import(context.applicationContext, uri, maxOf(metrics.widthPixels, metrics.heightPixels)) }
            }.getOrNull()
            busy = false
            if (name == null) {
                failedNight = targetNight
                return@launch
            }
            if (targetNight == currentActiveNight) stage?.origin = origin
            update(targetNight) { it.showingPicture(name) }
        }
    }
    SettingsCard(Modifier.testTag("wallpaper-frame")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FittedText(tr("Hintergrund"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                // Which half this background belongs to – a quiet note, not a switch.
                SunMoonGlyph(if (night) 1f else 0f, scheme.primary, Modifier.size(18.dp))
                Text(if (night) tr("Nacht-Design") else tr("Tag-Design"), Modifier.testTag("wallpaper-phase"),
                    style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
            BackgroundSwitch(tab) { next, origin ->
                tab = next
                if (next == BackgroundTab.DESIGN) choose(origin) { it.showingDesign() }
            }
            AnimatedContent(tab, transitionSpec = {
                val forward = targetState.ordinal > initialState.ordinal
                (fadeIn(spring(stiffness = 500f)) + androidx.compose.animation.slideInHorizontally(spring(dampingRatio = .8f, stiffness = 420f)) { if (forward) it / 5 else -it / 5 }) togetherWith
                    (fadeOut(spring(stiffness = 700f)) + androidx.compose.animation.slideOutHorizontally(spring(stiffness = 600f)) { if (forward) -it / 5 else it / 5 })
            }, label = "background-tab") { shown ->
                when (shown) {
                    BackgroundTab.DESIGN -> Spacer(Modifier.height(0.dp))
                    BackgroundTab.COLORS -> FieldPreview(paper, applied = paper.tab() == BackgroundTab.COLORS, onOpen = { studio = true },
                        onUse = { origin -> choose(origin) { it.showingField(it.field.ifEmpty { suggestedField(editorScheme) }, it.softness) } })
                    BackgroundTab.MOTIF -> TileRow {
                        val group = editorTheme?.let(::appThemeGroup) ?: AppThemeGroup.CLEAN
                        val chosen = wallpaperMotif(paper.motif).takeIf { paper.kind == WallpaperKind.MOTIF }
                        val featured = remember(chosen, group) {
                            (listOfNotNull(chosen) + featuredWallpaperMotifs(group)).distinctBy { it.id }.take(4)
                        }
                        featured.forEach { motif ->
                            key(motif.id) {
                                WindowTile(tr(motif.titleKey), chosen == motif, "wallpaper-motif-${motif.id}",
                                    onClick = { origin -> choose(origin) { it.showingMotif(motif.id) } }) {
                                    MotifThumb(motif, paper.shownVeil, Modifier.fillMaxSize())
                                }
                            }
                        }
                        WindowTile(tr("Alle Motive"), false, "wallpaper-motifs-all", onClick = { allMotifs = true }) {
                            Box(Modifier.fillMaxSize().background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                Text("${wallpaperMotifs.size}", style = MaterialTheme.typography.titleMedium, color = scheme.onSecondaryContainer)
                            }
                        }
                    }
                    BackgroundTab.PHOTO -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TileRow {
                            paper.gallery.forEachIndexed { index, name ->
                                key(name) {
                                    val thumb by produceState<ImageBitmap?>(null, name) {
                                        value = withContext(Dispatchers.IO) { WallpaperFiles.loadThumbnail(context.applicationContext, name) }
                                    }
                                    val shown = paper.kind == WallpaperKind.PICTURE && paper.image == name
                                    Box {
                                        WindowTile(tr("Bild %1\$s", index + 1), shown, "wallpaper-picture-$index",
                                            onClick = { o -> choose(o) { it.showingPicture(name) } }) {
                                            thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                                ?: Box(Modifier.fillMaxSize().background(scheme.surfaceVariant))
                                        }
                                        if (shown) Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(24.dp).clip(CircleShape)
                                            .background(scheme.inverseSurface).clickable(role = Role.Button, onClickLabel = tr("Bild entfernen")) {
                                                choose(null) { it.withoutPicture(name) }
                                            }.testTag("wallpaper-remove"), contentAlignment = Alignment.Center) {
                                            AppIcon(R.drawable.ic_close, tr("Bild entfernen"), Modifier.size(14.dp), tint = scheme.inverseOnSurface)
                                        }
                                    }
                                }
                            }
                            WindowTile(tr("Bild hinzufügen"), false, "wallpaper-pick", enabled = !busy,
                                onClick = { o -> addOrigin = o; photoNight = night; failedNight = null; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                                Box(Modifier.fillMaxSize().background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = scheme.onSecondaryContainer)
                                    else AppIcon(R.drawable.ic_add, null, Modifier.size(22.dp), tint = scheme.onSecondaryContainer)
                                }
                            }
                        }
                        if (failedNight == night) Text(tr("Das Bild konnte nicht geöffnet werden."), style = MaterialTheme.typography.labelMedium, color = scheme.error)
                        if (paper.hasImage) SettledSlider(tr("Weichzeichnen"), paper.pictureBlur, 0f..1f, "wallpaper-blur") { v ->
                            update(night) { it.copy(pictureBlur = v) } }
                    }
                }
            }
            AnimatedVisibility(paper.active && paper.kind != WallpaperKind.PLAIN && paper.tab() == tab,
                enter = expandVertically(spring(dampingRatio = .8f, stiffness = 420f)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = 520f)) + fadeOut()) {
                SettledSlider(tr("Schleier"), paper.shownVeil, WALLPAPER_MIN_VEIL..WALLPAPER_MAX_VEIL, "wallpaper-veil") { v ->
                    update(night) { it.copy(veil = v) } }
            }
            if (paper.active && LocalAppVisuals.current.readability.contrast == AppContrast.HIGH)
                Text(tr("Mit „Hoher Textkontrast“ bleibt der Hintergrund schlicht."), style = MaterialTheme.typography.labelMedium)
        }
    }
    if (studio) ColorFieldStudio(paper.field.ifEmpty { suggestedField(editorScheme) }, paper.softness, paper.style,
        onDismiss = { studio = false }) { spots, softness, style, origin ->
        studio = false
        choose(origin) { it.showingField(spots, softness, style) }
    }
    if (allMotifs) MotifSheet(wallpaperMotif(paper.motif)?.id.takeIf { paper.kind == WallpaperKind.MOTIF }, paper.shownVeil,
        onDismiss = { allMotifs = false }) { id, origin ->
        allMotifs = false
        choose(origin) { it.showingMotif(id) }
    }
}

/**
 * Build 171 · a field to start with, from the current design: its accent in one corner, a neighbouring hue of it and
 * the design's second colour nearby (similar), and the accent's opposite hue across the field (contrasting) – so the
 * first field already belongs to the design and still has tension.
 */
internal fun suggestedField(scheme: ColorScheme): List<WallpaperDot> {
    val h = themeHarmonies(scheme)
    return listOf(
        WallpaperDot(0, 0, h.base),
        WallpaperDot(WALLPAPER_GRID_COLUMNS - 1, 1, h.similar.first()),
        WallpaperDot(WALLPAPER_GRID_COLUMNS / 2, WALLPAPER_GRID_ROWS / 2, argbOf(scheme.secondary)),
        WallpaperDot(0, WALLPAPER_GRID_ROWS - 2, argbOf(scheme.tertiary)),
        WallpaperDot(WALLPAPER_GRID_COLUMNS - 1, WALLPAPER_GRID_ROWS - 1, h.contrasting.first()))
}

private fun argbOf(c: Color) = c.toArgb().toLong() and 0xffffffffL

/** Build 171 · colours derived from the design's accent: [similar] neighbouring hues, [contrasting] opposite ones. */
internal class ThemeHarmonies(val base: Long, val similar: List<Long>, val contrasting: List<Long>)

/**
 * The accent turned around the hue circle in Oklch (lightness and colourfulness kept, so the new colours sit at the
 * same visual weight): ±30° for similar colours, 180° and ±150° for contrasting ones. A grey accent gets a little
 * colour first, otherwise every turn would give the same grey.
 */
internal fun themeHarmonies(scheme: ColorScheme): ThemeHarmonies {
    val lab = scheme.primary.convert(ColorSpaces.Oklab)
    val l = lab.red.coerceIn(.3f, .85f)
    var chroma = kotlin.math.sqrt(lab.green * lab.green + lab.blue * lab.blue)
    val hue = kotlin.math.atan2(lab.blue, lab.green)
    chroma = chroma.coerceIn(.07f, .2f)
    fun turned(degrees: Float): Long {
        val t = hue + degrees / 180f * kotlin.math.PI.toFloat()
        return argbOf(Color(l, chroma * kotlin.math.cos(t), chroma * kotlin.math.sin(t), 1f, ColorSpaces.Oklab).convert(ColorSpaces.Srgb))
    }
    return ThemeHarmonies(argbOf(scheme.primary), listOf(turned(30f), turned(-30f)), listOf(turned(180f), turned(150f), turned(-150f)))
}

/**
 * The four choices on one track. Build 143: the bright capsule moves like the navigation pill and the
 * "Abfahrt/Ankunft" switch – its leading edge runs ahead on a quick spring, the trailing one follows on a softer one, so
 * it stretches on its way and draws together with a little overshoot where it lands. It can also be dragged along the
 * track (each choice passed ticks) and is let go into the nearest one; the labels take the capsule's ink as it covers
 * them.
 */
@Composable private fun BackgroundSwitch(current: BackgroundTab, onSelect: (BackgroundTab, Offset?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val quiet = LocalAppSettings.current.reduceMotion
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val count = BackgroundTab.entries.size
    val lead = remember { Animatable(current.ordinal.toFloat()) }
    val trail = remember { Animatable(current.ordinal.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    val centers = remember { arrayOfNulls<Offset>(count) }
    val latestSelect by rememberUpdatedState(onSelect)
    LaunchedEffect(current, quiet) {
        if (dragging) return@LaunchedEffect
        val target = current.ordinal.toFloat()
        if (quiet) { lead.snapTo(target); trail.snapTo(target); return@LaunchedEffect }
        launch { lead.animateTo(target, spring(dampingRatio = .58f, stiffness = 620f)) }
        launch { trail.animateTo(target, spring(dampingRatio = .72f, stiffness = 230f)) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(60.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(30.dp)).background(scheme.surfaceContainerHighest).testTag("wallpaper-switch")) {
        val cellPx = constraints.maxWidth.toFloat() / count
        // Build 172: one size for every name – the largest at which the longest still fits its cell, so with large
        // system type "Generator" is not set smaller than "Foto".
        val labelStyle = MaterialTheme.typography.labelMedium
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val names = BackgroundTab.entries.map { tr(it.titleKey) }
        val room = cellPx - with(androidx.compose.ui.platform.LocalDensity.current) { 22.dp.toPx() }
        val labelSize = remember(names, room, labelStyle) {
            var size = labelStyle.fontSize.value
            while (size > 8f && names.any { measurer.measure(it, labelStyle.copy(fontSize = size.sp), maxLines = 1).size.width > room }) size -= .5f
            size.sp
        }
        val inset = with(androidx.compose.ui.platform.LocalDensity.current) { 4.dp.toPx() }
        Canvas(Modifier.matchParentSize()) {
            val from = minOf(lead.value, trail.value); val to = maxOf(lead.value, trail.value)
            val stretch = (to - from).coerceIn(0f, 1f)
            // Thinner while stretched, like a drop pulled along.
            val squeeze = size.height * .06f * stretch
            val left = from * cellPx + inset; val right = (to + 1f) * cellPx - inset
            val top = inset + squeeze; val bottom = size.height - inset - squeeze
            drawRoundRect(scheme.primary, Offset(left, top), androidx.compose.ui.geometry.Size(right - left, bottom - top),
                androidx.compose.ui.geometry.CornerRadius(minOf((bottom - top) / 2f, 25.dp.toPx())))
        }
        Row(Modifier.fillMaxSize().pointerInput(count, cellPx) {
            var last = -1
            detectHorizontalDragGestures(
                onDragStart = { p -> dragging = true; last = (p.x / cellPx).toInt().coerceIn(0, count - 1) },
                onDragEnd = {
                    dragging = false
                    val chosen = BackgroundTab.entries[lead.value.roundToInt().coerceIn(0, count - 1)]
                    latestSelect(chosen, centers[chosen.ordinal])
                    scope.launch { lead.animateTo(chosen.ordinal.toFloat(), spring(dampingRatio = .58f, stiffness = 620f)) }
                    scope.launch { trail.animateTo(chosen.ordinal.toFloat(), spring(dampingRatio = .72f, stiffness = 230f)) }
                },
                onDragCancel = { dragging = false }) { change, _ ->
                change.consume()
                val at = (change.position.x / cellPx - .5f).coerceIn(0f, count - 1f)
                scope.launch { lead.snapTo(at) }
                scope.launch { trail.animateTo(at, spring(dampingRatio = .8f, stiffness = 300f)) }
                val cell = at.roundToInt()
                if (cell != last) { last = cell; haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
            }
        }) {
            BackgroundTab.entries.forEach { tab ->
                val chosen = tab == current
                Box(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { centers[tab.ordinal] = it.boundsInRoot().center }
                    .clickable(role = Role.Tab, interactionSource = null, indication = null) {
                        if (!chosen) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onSelect(tab, centers[tab.ordinal]) }
                    .semantics { selected = chosen }.testTag("wallpaper-tab-${tab.name.lowercase()}"), contentAlignment = Alignment.Center) {
                    // The label takes the capsule's ink as far as the capsule covers it.
                    val cover = run {
                        val from = minOf(lead.value, trail.value); val to = maxOf(lead.value, trail.value) + 1f
                        (minOf(to, tab.ordinal + 1f) - maxOf(from, tab.ordinal.toFloat())).coerceIn(0f, 1f)
                    }
                    val ink = androidx.compose.ui.graphics.lerp(scheme.onSurfaceVariant, scheme.onPrimary, cover)
                    Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        // The chosen symbol grows a little as the capsule arrives.
                        Icon(androidx.compose.ui.res.painterResource(tab.icon), null, Modifier.size(20.dp).graphicsLayer { val g = 1f + .1f * cover; scaleX = g; scaleY = g }, tint = ink)
                        Text(tr(tab.titleKey), color = ink, style = labelStyle.copy(fontSize = labelSize), textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

/** The colour field as a wide window; tapping it (or "Gestalten") opens the studio. */
@Composable private fun FieldPreview(paper: WallpaperSettings, applied: Boolean, onOpen: () -> Unit, onUse: (Offset?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val spots = paper.field.ifEmpty { suggestedField(scheme) }
    // Build 167: a styled field takes longer, so it is painted off the main thread (the plain one at once, as before).
    val look = paper.style.shown.copy(grain = 0f)
    val first = remember { if (look.plain) colourField(spots, paper.softness) else null }
    val image by produceState(first, spots, paper.softness, look) {
        value = withContext(Dispatchers.Default) { colourField(spots, paper.softness, look) }
    }
    var center by remember { mutableStateOf<Offset?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().height(96.dp).clip(appCorner(18.dp)).onGloballyPositioned { center = it.boundsInRoot().center }
            .clickable(role = Role.Button, onClickLabel = tr("Farbfeld gestalten")) { onOpen() }.testTag("wallpaper-field-preview")) {
            val shown = image
            if (shown == null) drawRect(scheme.surfaceVariant) else {
                drawImage(shown, IntOffset.Zero, IntSize(shown.width, shown.height), IntOffset.Zero, IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    filterQuality = FilterQuality.High)
                drawFieldGrain(paper.style.shown.grain)
            }
        }
        // Build 171: the way into the generator is the page's main action – a full button in the middle, with its symbol.
        Button(onOpen, Modifier.heightIn(min = 52.dp).testTag("wallpaper-field-open"),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)) {
            AppIcon(R.drawable.ic_palette, null, Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(tr("Hintergrund gestalten"), style = MaterialTheme.typography.titleSmall)
        }
        if (!applied) TextButton({ onUse(center) }, Modifier.testTag("wallpaper-field-use")) { Text(tr("Verwenden")) }
    }
}

/** A slider that only writes when let go (one change instead of one per frame). */
@Composable private fun SettledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, tag: String,
    modifier: Modifier = Modifier, enabled: Boolean = true, signed: Boolean = false, onChange: ((Float) -> Unit)? = null, onSettled: (Float) -> Unit) {
    var shown by remember(value) { mutableFloatStateOf(value) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false))
            val percent = (shown * 100).roundToInt()
            Text(tr("%1\$s %%", if (signed && percent > 0) "+$percent" else percent), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(shown, { shown = it; onChange?.invoke(it) }, Modifier.testTag(tag), enabled = enabled, valueRange = range,
            onValueChangeFinished = { onSettled(shown) })
    }
}

@Composable private fun TileRow(content: @Composable RowScope.() -> Unit) =
    // Build 143: room on every side, so a chosen (lifted) tile and its × are never cut off by the scrolling row.
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top, content = content)

/**
 * One choice: a small window shaped like the screen, ringed and lifted with a spring while it is on show. [onClick]
 * gets the window's centre in the root, where the new background starts to spread.
 */
@Composable private fun WindowTile(description: String, chosen: Boolean, tag: String, enabled: Boolean = true,
    onClick: (Offset?) -> Unit, content: @Composable BoxScope.() -> Unit) {
    val quiet = LocalAppSettings.current.reduceMotion
    val lift by animateFloatAsState(if (chosen) 1.07f else 1f, if (quiet) snap() else spring(dampingRatio = .45f, stiffness = 520f), label = "window-tile")
    var center by remember { mutableStateOf<Offset?>(null) }
    val shape = appCorner(14.dp)
    Box(Modifier.size(54.dp, 84.dp).graphicsLayer { scaleX = lift; scaleY = lift }
        .onGloballyPositioned { center = it.boundsInRoot().center }
        .clip(shape)
        .border(if (chosen) 3.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
        .clickable(enabled = enabled, role = Role.RadioButton) { onClick(center) }
        .semantics { contentDescription = description; selected = chosen }
        .testTag(tag), content = content)
}

/** The motif's own palette is visible even when the rest of the app uses the opposite tone. */
@Composable private fun MotifThumb(motif: WallpaperMotif, veil: Float, modifier: Modifier) {
    Spacer(modifier.drawWithCache {
        val artwork = createWallpaperMotifArtwork(motif, size)
        onDrawBehind { artwork.draw(this, pageOffset = 0f, veil = veil) }
    })
}

/** The gallery follows the order of the app-design picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun MotifSheet(chosen: String?, veil: Float, onDismiss: () -> Unit, onChoose: (String, Offset?) -> Unit) {
    AppModalBottomSheet(onDismiss, Modifier.testTag("wallpaper-motif-sheet")) {
        Text(tr("Motive"), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge)
        LazyVerticalGrid(GridCells.Adaptive(94.dp), Modifier.fillMaxWidth().heightIn(max = 620.dp),
            contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DesignSection.entries.forEach { section ->
                item(span = { GridItemSpan(maxLineSpan) }, key = "section-${section.name}") {
                    Text(section.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(wallpaperMotifsBySection.getValue(section), key = { it.id }) { motif ->
                    var center by remember { mutableStateOf<Offset?>(null) }
                    val shape = appCorner(14.dp)
                    val on = motif.id == chosen
                    Column(Modifier.onGloballyPositioned { center = it.boundsInRoot().center }
                        .clickable(role = Role.RadioButton) { onChoose(motif.id, center) }
                        .semantics { selected = on }.testTag("motif-${motif.id}"),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MotifThumb(motif, veil, Modifier.fillMaxWidth().aspectRatio(.64f).clip(shape)
                            .border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape))
                        Text(tr(motif.titleKey), style = MaterialTheme.typography.labelSmall, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** A spot in the studio, with an identity of its own so it can move with a spring. */
private data class StudioSpot(val id: Int, val column: Int, val row: Int, val color: Long)

private fun mixed(a: Long, b: Long): Long {
    val x = Color(a).convert(ColorSpaces.Oklab); val y = Color(b).convert(ColorSpaces.Oklab)
    return Color((x.red + y.red) / 2, (x.green + y.green) / 2, (x.blue + y.blue) / 2, 1f, ColorSpaces.Oklab)
        .convert(ColorSpaces.Srgb).toArgb().toLong() and 0xffffffffL
}

/**
 * Build 142 · the colour-field studio. A grid like the network plan's: grey crosses mark the free points. Tap a point to
 * set a spot in the chosen colour, tap a spot to take it away, drag it to another point, or onto another spot to mix
 * them (a splash, then one spot in the mixed colour). The field below shows live how they spread; "Übernehmen" lets
 * the spots spread over the whole grid and melt (the crosses and spots dissolve into the field), then the background
 * flows over the screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ColorFieldStudio(start: List<WallpaperDot>, startSoftness: Float, startStyle: FieldStyle, onDismiss: () -> Unit,
    onApply: (List<WallpaperDot>, Float, FieldStyle, Offset?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val quiet = LocalAppSettings.current.reduceMotion
    val scope = rememberCoroutineScope()
    val theme = LocalAppVisuals.current.theme
    // Build 171: the first colours come from the design – its own three, neighbouring hues of the accent, its opposites –
    // then the design family's colours.
    val palette = remember(theme, scheme) {
        val h = themeHarmonies(scheme)
        (listOf(scheme.primary, scheme.secondary, scheme.tertiary).map(::argbOf) + h.similar + h.contrasting +
            (theme?.let(::appColorFamily) ?: DesignColorFamily.PRIMARY).colors.map { it.color }).distinct().take(14)
    }
    var nextId by remember { mutableIntStateOf(start.size) }
    var spots by remember { mutableStateOf(start.mapIndexed { i, d -> StudioSpot(i, d.column, d.row, d.color) }) }
    var brush by remember { mutableLongStateOf(palette.first()) }
    var softness by remember { mutableFloatStateOf(startSoftness) }
    var style by remember { mutableStateOf(startStyle.shown) }
    // Build 167: while a slider moves, the field follows at a coarser grain; let go, it is painted in full.
    var draftBlend by remember { mutableStateOf<Float?>(null) }
    var draftVibrance by remember { mutableStateOf<Float?>(null) }
    // Build 171: the other sliders (texture strength, lightness, vignette) draft the same way.
    var draftStyle by remember { mutableStateOf<FieldStyle?>(null) }
    var customColor by remember { mutableStateOf(false) }
    val places = remember { mutableMapOf<Int, Animatable<Offset, AnimationVector2D>>() }
    val pops = remember { mutableMapOf<Int, Animatable<Float, androidx.compose.animation.core.AnimationVector1D>>() }
    val splash = remember { Animatable(1f) }
    var splashAt by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf<Pair<Int, Offset>?>(null) }
    val spread = remember { Animatable(0f) }
    var gridCenter by remember { mutableStateOf<Offset?>(null) }
    // Every spot glides (or pops) to its point with a spring.
    LaunchedEffect(spots) {
        spots.forEach { s ->
            val target = Offset(s.column + .5f, s.row + .5f)
            val place = places.getOrPut(s.id) { Animatable(target, Offset.VectorConverter) }
            val pop = pops.getOrPut(s.id) { Animatable(if (quiet) 1f else 0f) }
            launch { if (quiet) place.snapTo(target) else place.animateTo(target, spring(dampingRatio = .55f, stiffness = 380f)) }
            launch { if (quiet) pop.snapTo(1f) else pop.animateTo(1f, spring(dampingRatio = .42f, stiffness = 420f)) }
        }
        val alive = spots.map { it.id }.toSet()
        places.keys.retainAll(alive); pops.keys.retainAll(alive)
    }
    val dots = spots.map { WallpaperDot(it.column, it.row, it.color) }
    val blendValues = draftBlend?.let(::fieldBlendValues)
    val lookSoftness = blendValues?.first ?: softness
    val look = (draftStyle ?: style).copy(flow = blendValues?.second ?: style.flow, vibrance = draftVibrance ?: style.vibrance, grain = 0f).shown
    val live = draftBlend != null || draftVibrance != null || draftStyle != null
    val rendered by produceState<ImageBitmap?>(null, dots, lookSoftness, look, live) {
        value = withContext(Dispatchers.Default) {
            colourField(dots, lookSoftness, look, styledPerCell = if (live) 8 else STYLED_FIELD_PIXELS_PER_CELL)
        }
    }
    // A new picture fades in over the last one with a soft spring; nothing ever blinks empty.
    var front by remember { mutableStateOf<ImageBitmap?>(null) }
    var back by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(rendered) {
        val next = rendered ?: return@LaunchedEffect
        if (front == null || quiet || live) { front = next; back = null; fade.snapTo(1f); return@LaunchedEffect }
        back = front; front = next
        fade.snapTo(0f); fade.animateTo(1f, spring(stiffness = 240f)); back = null
    }
    val crisp = remember(dots) { colourField(dots, 0f) }
    val cols = WALLPAPER_GRID_COLUMNS; val rows = WALLPAPER_GRID_ROWS
    val canApply = spots.isNotEmpty() && !spread.isRunning
    AppModalBottomSheet(onDismiss, Modifier.testTag("wallpaper-studio")) {
        Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Farbfeld"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton({ spots = emptyList(); haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }, Modifier.testTag("studio-clear"),
                    enabled = spots.isNotEmpty() && !spread.isRunning) { Text(tr("Leeren")) }
            }
            Text(tr("Tippen setzt einen Farbklecks, Ziehen verschiebt ihn, auf einen anderen gezogen mischen sich beide."),
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val height = minOf(maxWidth * rows / cols, 380.dp)
                val width = height * cols / rows
                Canvas(Modifier.size(width, height).clip(appCorner(20.dp)).onGloballyPositioned { gridCenter = it.boundsInRoot().center }
                    .semantics { contentDescription = tr("Farbfeld mit %1\$s Farbklecksen", spots.size) }
                    .testTag("studio-grid")
                    .pointerInput(cols, rows) {
                        val cell = size.width.toFloat() / cols
                        fun cellAt(p: Offset) = (p.x / cell).toInt().coerceIn(0, cols - 1) to (p.y / cell).toInt().coerceIn(0, rows - 1)
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val (c0, r0) = cellAt(down.position)
                            val hit = spots.firstOrNull { it.column == c0 && it.row == r0 }
                            var moved = false
                            var last = down.position
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                last = change.position
                                if (!moved && (last - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                                if (moved && hit != null) { change.consume(); dragging = hit.id to Offset(last.x / cell, last.y / cell) }
                            }
                            val (c, r) = cellAt(last)
                            when {
                                hit != null && moved -> {
                                    val other = spots.firstOrNull { it.column == c && it.row == r && it.id != hit.id }
                                    spots = if (other != null) {
                                        // Mixed: one spot in the colour between them, with a splash.
                                        splashAt = Offset(c + .5f, r + .5f); scope.launch { splash.snapTo(0f); splash.animateTo(1f, tween(520)) }
                                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                                        spots.filter { it.id != hit.id }.map { if (it.id == other.id) it.copy(color = mixed(it.color, hit.color)) else it }
                                    } else {
                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        spots.map { if (it.id == hit.id) it.copy(column = c, row = r) else it }
                                    }
                                    // The spot lands where it was let go, then springs onto its point.
                                    places[hit.id]?.let { a -> scope.launch { a.snapTo(Offset(last.x / cell, last.y / cell)) } }
                                    dragging = null
                                }
                                hit != null -> { spots = spots.filter { it.id != hit.id }; haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
                                // Build 167: a swipe over the free grid (scrolling the studio) sets nothing.
                                !moved && spots.size < WALLPAPER_MAX_DOTS -> {
                                    spots = spots + StudioSpot(nextId++, c0, r0, brush); haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                            }
                        }
                    }) {
                    val cell = size.width / cols
                    val t = spread.value
                    // The field: while setting spots it shows how they spread; on "Übernehmen" it melts from clear patches.
                    fun paint(image: ImageBitmap, alpha: Float) = drawImage(image, IntOffset.Zero, IntSize(image.width, image.height), IntOffset.Zero,
                        IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = alpha, filterQuality = FilterQuality.High)
                    if (spots.isEmpty()) drawRect(scheme.surfaceContainerHighest)
                    else if (t > 0f) { paint(crisp, 1f); front?.let { paint(it, t) } }
                    else { back?.let { paint(it, 1f) }; front?.let { paint(it, fade.value) } ?: paint(crisp, 1f) }
                    if (spots.isNotEmpty()) drawFieldGrain(style.grain)
                    // The free points, as in the network plan.
                    val cross = scheme.onSurface.copy(alpha = .28f * (1f - t))
                    val arm = cell * .1f
                    for (c in 0 until cols) for (r in 0 until rows) {
                        if (spots.any { it.column == c && it.row == r }) continue
                        val p = Offset((c + .5f) * cell, (r + .5f) * cell)
                        drawLine(cross, p - Offset(arm, 0f), p + Offset(arm, 0f), 1.5f * density)
                        drawLine(cross, p - Offset(0f, arm), p + Offset(0f, arm), 1.5f * density)
                    }
                    // The spots: round drops with a white rim, a little lifted.
                    spots.forEach { s ->
                        val at = dragging?.takeIf { it.first == s.id }?.second ?: places[s.id]?.value ?: Offset(s.column + .5f, s.row + .5f)
                        val pop = pops[s.id]?.value ?: 1f
                        val lifted = if (dragging?.first == s.id) 1.2f else 1f
                        val r = cell * .32f * pop * lifted * (1f + t * 1.6f)
                        val center = Offset(at.x * cell, at.y * cell)
                        val alpha = (1f - t).coerceIn(0f, 1f)
                        drawCircle(Color.Black.copy(alpha = .18f * alpha), r * 1.06f, center + Offset(0f, r * .12f))
                        drawCircle(Color(s.color).copy(alpha = alpha), r, center)
                        drawCircle(Color.White.copy(alpha = .9f * alpha), r, center, style = Stroke(2.2f * density))
                    }
                    if (splash.value < 1f) {
                        val c = Offset(splashAt.x * cell, splashAt.y * cell)
                        drawCircle(Color.White.copy(alpha = .7f * (1f - splash.value)), cell * (.4f + splash.value * 1.1f), c, style = Stroke(3f * density))
                    }
                }
            }
            // The colours to set: the design's own, and any other.
            // Build 153: room around the drops inside the scrolling strip, so the lifted (chosen) drop and the ones
            // at both ends are never cut off by the strip's edge.
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 6.dp).testTag("studio-brushes"),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                palette.forEach { c -> BrushDrop(Color(c), brush == c, "studio-brush-$c") { brush = c } }
                BrushDrop(null, palette.none { it == brush }, "studio-brush-own", outline = Color(brush)) { customColor = true }
            }
            FieldBlendSlider(fieldBlendPosition(softness, style.flow), onChange = { draftBlend = it }, onSettled = { v ->
                val (soft, flow) = fieldBlendValues(v)
                softness = soft; style = style.copy(flow = flow); draftBlend = null
            })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Struktur"), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                FieldReshuffleButton(enabled = style.reshuffles && spots.isNotEmpty()) {
                    style = style.copy(seed = style.seed + 1); haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
            FieldTextureChooser(dots, softness, style) { t ->
                style = style.copy(texture = t); haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SettledSlider(tr("Körnung"), style.grain, 0f..1f, "studio-grain", Modifier.weight(1f),
                    onChange = { style = style.copy(grain = it) }) { style = style.copy(grain = it) }
                SettledSlider(tr("Farbkraft"), style.vibrance, FIELD_VIBRANCE_MIN..FIELD_VIBRANCE_MAX, "studio-vibrance", Modifier.weight(1f),
                    onChange = { draftVibrance = it }) { style = style.copy(vibrance = it); draftVibrance = null }
            }
            // Build 171: how strongly the structure shows, how light the whole field is, and light gathered in the middle.
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SettledSlider(tr("Strukturstärke"), style.textureStrength, FIELD_TEXTURE_STRENGTH_MIN..1f, "studio-texture-strength", Modifier.weight(1f),
                    enabled = style.texture != FieldTexture.SMOOTH,
                    onChange = { draftStyle = style.copy(textureStrength = it) }) { style = style.copy(textureStrength = it); draftStyle = null }
                SettledSlider(tr("Helligkeit"), style.lightness, -FIELD_LIGHTNESS_RANGE..FIELD_LIGHTNESS_RANGE, "studio-lightness", Modifier.weight(1f),
                    signed = true,
                    onChange = { draftStyle = style.copy(lightness = it) }) { style = style.copy(lightness = it); draftStyle = null }
            }
            SettledSlider(tr("Vignette"), style.vignette, 0f..1f, "studio-vignette", Modifier.fillMaxWidth(.5f).padding(end = 8.dp),
                onChange = { draftStyle = style.copy(vignette = it) }) { style = style.copy(vignette = it); draftStyle = null }
        }
        // Build 171: "Übernehmen" is the sheet's main action – an extended FAB that stays in reach while the studio scrolls.
        ExtendedFloatingActionButton(
            onClick = {
                if (canApply) scope.launch {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    if (!quiet) spread.animateTo(1f, tween(720, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                    onApply(dots, softness, style, gridCenter)
                }
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 20.dp).testTag("studio-apply")
                .semantics { if (!canApply) disabled() },
            icon = { AppIcon(R.drawable.ic_check, null, Modifier.size(22.dp)) },
            text = { Text(tr("Übernehmen")) },
            containerColor = if (canApply) scheme.primaryContainer else scheme.surfaceContainerHighest,
            contentColor = if (canApply) scheme.onPrimaryContainer else scheme.onSurface.copy(alpha = .38f))
        }
    }
    if (customColor) ColorStudioDialog(brush, false, onConfirm = { c -> customColor = false; brush = c or 0xff000000L }, onDismiss = { customColor = false })
}

/** One colour to paint with; the chosen one carries a ring and stands a little taller. */
@Composable private fun BrushDrop(color: Color?, chosen: Boolean, tag: String, outline: Color? = null, onClick: () -> Unit) {
    val quiet = LocalAppSettings.current.reduceMotion
    val lift by animateFloatAsState(if (chosen) 1.15f else 1f, if (quiet) snap() else spring(dampingRatio = .45f, stiffness = 520f), label = "brush")
    val ring = MaterialTheme.colorScheme.primary
    // Build 171: the free colour's drop wears the colour painted with right now as a bold ring.
    val own by animateColorAsState(outline ?: ring, if (quiet) snap() else spring(stiffness = 380f), label = "brush-own-ring")
    Box(Modifier.size(40.dp).graphicsLayer { scaleX = lift; scaleY = lift }.clip(CircleShape)
        .then(if (color != null) Modifier.background(color) else Modifier.background(androidx.compose.ui.graphics.Brush.sweepGradient(
            listOf(Color(0xFFFF6B6B), Color(0xFFFFD93D), Color(0xFF6BCB77), Color(0xFF4D96FF), Color(0xFFB980F0), Color(0xFFFF6B6B)))))
        .then(if (outline != null) Modifier.border(if (chosen) 6.dp else 5.dp, own, CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = .6f), CircleShape)
            else Modifier.border(if (chosen) 3.dp else 1.dp, if (chosen) ring else MaterialTheme.colorScheme.outlineVariant, CircleShape))
        .clickable(role = Role.RadioButton) { onClick() }
        .semantics { selected = chosen; contentDescription = if (color == null) tr("Eigene Farbe") else tr("Farbe") }
        .testTag(tag), contentAlignment = Alignment.Center) {
        if (color == null) AppIcon(R.drawable.ic_add, null, Modifier.size(18.dp), tint = Color.White)
    }
}
