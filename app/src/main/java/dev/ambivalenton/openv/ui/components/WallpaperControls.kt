// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.LocalAppVisuals
import dev.ambivalenton.openv.ui.theme.LocalWallpaperStage
import dev.ambivalenton.openv.ui.theme.WallpaperFiles
import dev.ambivalenton.openv.ui.theme.appCorner
import dev.ambivalenton.openv.ui.theme.appThemeBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Build 141 · "Hintergrund" in Design & Darstellung (between "Tag & Nacht" and "Schrift & Lesbarkeit"): one frame of
 * small tiles – the design's own backdrop, its plain ground, colours of the design's family (and one of the person's
 * own), curated gradients and the person's pictures (up to six, to switch between). The tapped tile is where the new
 * background starts spreading like a liquid. The system's photo picker needs no permission; pictures are copied at
 * screen size into the app's own storage (WallpaperFiles).
 */
@Composable fun WallpaperFrame(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val paper = settings.wallpaper
    val stage = LocalWallpaperStage.current
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var customColor by remember { mutableStateOf(false) }
    // Where the tapped tile sits: the new background spreads from there.
    var addOrigin by remember { mutableStateOf<Offset?>(null) }
    fun choose(origin: Offset?, change: (WallpaperSettings) -> WallpaperSettings) {
        stage?.origin = origin
        update { it.copy(wallpaper = change(it.wallpaper)) }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true; failed = false
            val metrics = context.resources.displayMetrics
            val name = runCatching {
                withContext(Dispatchers.IO) { WallpaperFiles.import(context.applicationContext, uri, maxOf(metrics.widthPixels, metrics.heightPixels)) }
            }.getOrNull()
            busy = false
            if (name == null) { failed = true; return@launch }
            val before = paper
            val after = before.showingPicture(name)
            choose(addOrigin) { it.showingPicture(name) }
            val dropped = before.droppedBy(after)
            if (dropped.isNotEmpty()) withContext(Dispatchers.IO) { dropped.forEach { WallpaperFiles.delete(context.applicationContext, it) } }
        }
    }
    val theme = LocalAppVisuals.current.theme
    val swatches = remember(theme) { (theme?.let(::appColorFamily) ?: DesignColorFamily.PRIMARY).colors.take(8) }
    val scheme = MaterialTheme.colorScheme
    SettingsCard(Modifier.testTag("wallpaper-frame")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FittedText(tr("Hintergrund"), style = MaterialTheme.typography.titleMedium)
            Text(tr("Was hinter der App liegt: der Hintergrund des Designs, eine Farbe, ein Verlauf oder dein eigenes Bild. Ein Wechsel fließt vom angetippten Feld über den Bildschirm."),
                style = MaterialTheme.typography.bodySmall)
            TileRow {
                BackdropTile(tr("Design"), paper.kind == WallpaperKind.DESIGN, "wallpaper-design", label = tr("Design"),
                    onClick = { o -> choose(o) { it.showingDesign() } }) {
                    Box(Modifier.fillMaxSize().appThemeBackground())
                }
                BackdropTile(tr("Schlicht"), paper.kind == WallpaperKind.PLAIN, "wallpaper-plain", label = tr("Schlicht"),
                    onClick = { o -> choose(o) { it.showingPlain() } }) {
                    Box(Modifier.fillMaxSize().background(scheme.background))
                }
            }
            SectionLabel(tr("Farben"))
            TileRow {
                swatches.forEach { swatch ->
                    BackdropTile(tr(swatch.nameKey), paper.kind == WallpaperKind.COLOR && paper.color == swatch.color, "wallpaper-color-${swatch.color}",
                        onClick = { o -> choose(o) { it.showingColor(swatch.color) } }) {
                        Box(Modifier.fillMaxSize().background(Color(swatch.color)))
                    }
                }
                val own = paper.color?.takeIf { c -> swatches.none { it.color == c } }
                BackdropTile(tr("Eigene Farbe"), paper.kind == WallpaperKind.COLOR && own != null, "wallpaper-color-own",
                    onClick = { o -> stage?.origin = o; customColor = true }) {
                    Box(Modifier.fillMaxSize().background(own?.let { Color(it) } ?: Color.Transparent).drawBehind {
                        if (own == null) drawRect(Brush.sweepGradient(listOf(Color(0xFFFF6B6B), Color(0xFFFFD93D), Color(0xFF6BCB77),
                            Color(0xFF4D96FF), Color(0xFFB980F0), Color(0xFFFF6B6B))))
                    }, contentAlignment = Alignment.Center) {
                        if (own == null) AppIcon(R.drawable.ic_add, null, Modifier.size(20.dp), tint = Color.White)
                    }
                }
            }
            SectionLabel(tr("Verläufe"))
            TileRow {
                wallpaperGradients.forEach { g ->
                    BackdropTile(tr(g.nameKey), paper.kind == WallpaperKind.GRADIENT && paper.gradient == g.colors, "wallpaper-gradient-${g.nameKey}",
                        onClick = { o -> choose(o) { it.showingGradient(g.colors) } }) {
                        Box(Modifier.fillMaxSize().background(Brush.linearGradient(g.colors.map { Color(it) })))
                    }
                }
            }
            SectionLabel(tr("Eigene Bilder"))
            TileRow {
                paper.gallery.forEachIndexed { index, name ->
                    key(name) {
                        val thumb by produceState<ImageBitmap?>(null, name) {
                            value = withContext(Dispatchers.IO) { WallpaperFiles.loadThumbnail(context.applicationContext, name) }
                        }
                        val shown = paper.kind == WallpaperKind.PICTURE && paper.image == name
                        Box {
                            BackdropTile(tr("Bild %1\$s", index + 1), shown, "wallpaper-picture-$index",
                                onClick = { o -> choose(o) { it.showingPicture(name) } }) {
                                thumb?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                    ?: Box(Modifier.fillMaxSize().background(scheme.surfaceVariant))
                            }
                            // The picture on show can be removed (the next one, or the design's backdrop, takes its place).
                            if (shown) Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(24.dp).clip(CircleShape)
                                .background(scheme.inverseSurface).clickable(role = Role.Button, onClickLabel = tr("Bild entfernen")) {
                                    choose(null) { it.withoutPicture(name) }
                                    scope.launch(Dispatchers.IO) { WallpaperFiles.delete(context.applicationContext, name) }
                                }.testTag("wallpaper-remove"), contentAlignment = Alignment.Center) {
                                AppIcon(R.drawable.ic_close, tr("Bild entfernen"), Modifier.size(14.dp), tint = scheme.inverseOnSurface)
                            }
                        }
                    }
                }
                BackdropTile(tr("Bild hinzufügen"), false, "wallpaper-pick", enabled = !busy,
                    onClick = { o -> addOrigin = o; failed = false; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Box(Modifier.fillMaxSize().background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = scheme.onSecondaryContainer)
                        else AppIcon(R.drawable.ic_add, null, Modifier.size(22.dp), tint = scheme.onSecondaryContainer)
                    }
                }
            }
            if (busy) Text(tr("Bild wird vorbereitet …"), style = MaterialTheme.typography.labelMedium)
            if (failed) Text(tr("Das Bild konnte nicht geöffnet werden."), style = MaterialTheme.typography.labelMedium, color = scheme.error)
            AnimatedVisibility(paper.active && paper.kind != WallpaperKind.PLAIN,
                enter = expandVertically(spring(dampingRatio = .8f, stiffness = 420f)) + fadeIn(),
                exit = shrinkVertically(spring(stiffness = 520f)) + fadeOut()) {
                Column {
                    // Moved freely, kept when let go (one write instead of one per frame).
                    var veil by remember(paper.veil) { mutableFloatStateOf(paper.shownVeil) }
                    Text(tr("Schleier · %1\$s %%", (veil * 100).roundToInt()), style = MaterialTheme.typography.labelLarge)
                    Slider(veil, { veil = it }, Modifier.testTag("wallpaper-veil"), valueRange = WALLPAPER_MIN_VEIL..WALLPAPER_MAX_VEIL,
                        onValueChangeFinished = { update { it.copy(wallpaper = it.wallpaper.copy(veil = veil)) } })
                }
            }
            if (paper.active && LocalAppVisuals.current.readability.contrast == AppContrast.HIGH)
                Text(tr("Mit „Hoher Textkontrast“ bleibt der Hintergrund schlicht."), style = MaterialTheme.typography.labelMedium)
        }
    }
    if (customColor) ColorStudioDialog(paper.color ?: scheme.primary.toArgb().toLong() and 0xffffffffL, false,
        onConfirm = { c -> customColor = false; update { it.copy(wallpaper = it.wallpaper.showingColor(c or 0xff000000L)) } },
        onDismiss = { customColor = false; stage?.origin = null })
}

@Composable private fun SectionLabel(text: String) =
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable private fun TileRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 2.dp, end = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top, content = content)

/**
 * One choice: a small rounded window onto the background, ringed and lifted with a spring while it is on show.
 * [onClick] gets the tile's centre in the root, where the new background starts to spread.
 */
@Composable private fun BackdropTile(description: String, chosen: Boolean, tag: String, label: String? = null, enabled: Boolean = true,
    onClick: (Offset?) -> Unit, content: @Composable BoxScope.() -> Unit) {
    val quiet = LocalAppSettings.current.reduceMotion
    val lift by animateFloatAsState(if (chosen) 1.08f else 1f, if (quiet) spring(stiffness = 10_000f) else spring(dampingRatio = .45f, stiffness = 520f),
        label = "backdrop-tile")
    var center by remember { mutableStateOf<Offset?>(null) }
    val shape = appCorner(16.dp)
    val ring = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(52.dp).graphicsLayer { scaleX = lift; scaleY = lift }
            .onGloballyPositioned { center = it.boundsInRoot().center }
            .clip(shape)
            .border(if (chosen) 3.dp else 1.dp, if (chosen) ring else MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(enabled = enabled, role = Role.RadioButton) { onClick(center) }
            .semantics { contentDescription = description; selected = chosen }
            .testTag(tag), content = content)
        if (label != null) Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
