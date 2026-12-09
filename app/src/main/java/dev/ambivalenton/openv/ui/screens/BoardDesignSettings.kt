// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
// Modified for the Öpen-V 1.0 FOSS release (2026-10-27).

package dev.ambivalenton.openv.ui.screens

import dev.ambivalenton.openv.ui.components.FittedText


import dev.ambivalenton.openv.localization.tr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.graphicsLayer
import dev.ambivalenton.openv.rendering.iconResource
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.boardCandidates
import dev.ambivalenton.openv.data.repository.boardLocationKey
import dev.ambivalenton.openv.rendering.boardPresentation
import dev.ambivalenton.openv.rendering.BoardRenderer
import dev.ambivalenton.openv.ui.AppViewModel
import dev.ambivalenton.openv.ui.components.ColorPickerSheet
import dev.ambivalenton.openv.ui.components.ColorSelectionButton

@Composable
internal fun BoardDesignSettings(state: StoredState,vm: AppViewModel,onOptions:(()->Unit)?=null) {
    BoardDesignSettingsContent(state,onOptions) {change->vm.settings(change)}
}

/**
 * The board's look. Build 170: what the board shows (transport modes, changing stops) lives under "Abfahrten &
 * Tafel"; [onOptions] leads there. Build 171: the design picker shows only designs (the options frame lives there).
 */
@Composable
internal fun BoardDesignSettingsContent(state: StoredState,onOptions:(()->Unit)?=null,update: ((AppSettings)->AppSettings)->Unit) {
    var picker by rememberSaveable {mutableStateOf(false)}
    dev.ambivalenton.openv.ui.components.BoardDesignSelector(state) {picker=true}
    onOptions?.let {open->
        SettingsFrame(tr("Was die Tafel zeigt"),"board-options-link",
            tr("Verkehrsmittel, Wechsel der Haltestellen und die Quelle der Tafel stellst du unter „Abfahrten & Tafel“ ein.")) {
            TextButton(open,Modifier.heightIn(min=48.dp).testTag("board-open-departures")) {Text(tr("Zu Abfahrten & Tafel"))}
        }
    }
    if(picker) dev.ambivalenton.openv.ui.components.BoardDesignPicker(state,{design ->
        update {it.copy(board=it.board.copy(design=design))}
    },{picker=false},update=update)
}

/**
 * Build 162 · "Anzeigeoptionen" in one frame of its own, above the designs: which kinds of transport the board shows,
 * and whether it changes through the stop list by itself (off, or every 10 to 60 seconds). Nothing else.
 */
@Composable internal fun BoardOptionsFrame(state:StoredState,update:((AppSettings)->AppSettings)->Unit) {
    val options=state.settings.board
    dev.ambivalenton.openv.ui.components.SettingsCard(Modifier.testTag("board-display-options")) {
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            BoardProductPicker(options.products) {products->update {it.copy(board=it.board.copy(products=products))}}
            BoardRotationIntervalSetting(options.rotationSeconds) {seconds->
                update {it.copy(board=it.board.copy(rotationIntervalSeconds=seconds,autoRotate=seconds>0))}
            }
        }
    }
}

/**
 * Build 162 · the kinds of transport as tiles in a grid: a chosen one is filled in the accent colour and carries a tick,
 * one left out is only outlined and pale. At least one stays chosen (the board would otherwise stay empty).
 */
@Composable internal fun BoardProductPicker(selected:Set<LineType>,onChange:(Set<LineType>)->Unit) {
    val products=selectableProducts.sortedBy {productOrder.indexOf(it).let {i->if(i<0)99 else i}}
    val colors=MaterialTheme.colorScheme
    val calm=dev.ambivalenton.openv.ui.theme.LocalAppSettings.current.reduceMotion
    val haptics=androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
            FittedText(tr("Verkehrsmittel"),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
            Text(tr("%1\$s von %2\$s",products.count {it in selected},products.size),Modifier.testTag("board-products-count"),
                style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant)
        }
        Column(Modifier.testTag("board-products"),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            products.chunked(4).forEach {row->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    row.forEach {product->
                        val on=product in selected
                        val fill by androidx.compose.animation.animateColorAsState(if(on)colors.primary else colors.surface.copy(alpha=0f),
                            if(calm)androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(stiffness=600f),label="product-fill")
                        val ink by androidx.compose.animation.animateColorAsState(if(on)colors.onPrimary else colors.onSurfaceVariant.copy(alpha=.72f),
                            if(calm)androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(stiffness=600f),label="product-ink")
                        val tick by androidx.compose.animation.core.animateFloatAsState(if(on)1f else 0f,
                            if(calm)androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio=.45f,stiffness=520f),label="product-tick")
                        Surface(Modifier.weight(1f).height(64.dp).testTag("board-product-${product.name}")
                            .checkTile(on) {wanted->
                                val next=if(wanted)selected+product else selected-product
                                if(next.isEmpty()) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Reject)
                                else onChange(next)
                            },
                            shape=dev.ambivalenton.openv.ui.theme.appCorner(16.dp),color=fill,contentColor=ink,
                            border=androidx.compose.foundation.BorderStroke(if(on)0.dp else 1.dp,if(on)colors.primary else colors.outlineVariant)) {
                            Box {
                                Column(Modifier.fillMaxSize().padding(horizontal=4.dp,vertical=6.dp),
                                    horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                                    dev.ambivalenton.openv.ui.components.AppIcon(product.iconResource(),null,Modifier.size(22.dp),tint=ink)
                                    FittedText(product.label,style=MaterialTheme.typography.labelMedium.copy(
                                        fontWeight=if(on)androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal),
                                        color=ink,textAlign=androidx.compose.ui.text.style.TextAlign.Center,maxLines=1)
                                }
                                if(tick>.01f) Box(Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(4.dp).size(14.dp)
                                    .graphicsLayer {scaleX=tick;scaleY=tick;alpha=tick.coerceIn(0f,1f)}
                                    .background(colors.onPrimary,androidx.compose.foundation.shape.CircleShape),
                                    contentAlignment=androidx.compose.ui.Alignment.Center) {
                                    dev.ambivalenton.openv.ui.components.AppIcon(dev.ambivalenton.openv.R.drawable.ic_check,null,Modifier.size(10.dp),tint=colors.primary)
                                }
                            }
                        }
                    }
                    repeat(4-row.size) {Spacer(Modifier.weight(1f))}
                }
            }
        }
    }
}

/** The order of the tiles: from the local lines to the long-distance trains, ferries and the rest at the end. */
private val productOrder=listOf(LineType.SUBURBAN,LineType.SUBWAY,LineType.TRAM,LineType.BUS,LineType.REGIONAL,LineType.ICE,LineType.FERRY,LineType.OTHER)

/** A tile that switches on and off like a check box (TalkBack reads it as one). */
private fun Modifier.checkTile(on:Boolean,onChange:(Boolean)->Unit)=
    this.toggleable(on,role=androidx.compose.ui.semantics.Role.Checkbox,onValueChange=onChange)

/** The stops of "Haltestellen automatisch wechseln" (build 162): off, then every 10 to 60 seconds. */
internal val boardRotationStops=listOf(10f,20f,30f,40f,50f,60f)

/** Build 162 · the board's change through the stop list: a separate dot for "Aus", then stops every 10 seconds up to 60. */
@Composable internal fun BoardRotationIntervalSetting(seconds:Int,onChange:(Int)->Unit) {
    dev.ambivalenton.openv.ui.components.OffDotSlider(
        title=tr("Haltestellen automatisch wechseln"),
        value=seconds.takeIf {it>0}?.toFloat(),
        range=10f..60f,
        onChange={value->onChange(value?.roundToInt() ?: 0)},
        tag="board-rotation-interval",
        valueLabel={value->if(value==null)tr("Aus") else tr("Alle %1\$s Sekunden",value.roundToInt())},
        stops=boardRotationStops,
        offLabel=tr("Aus"),
        stopLabel={it.roundToInt().toString()},
    )
}

@Composable
private fun BoardDesignPreview(state: StoredState) {
    val clock = dev.ambivalenton.openv.ui.components.rememberWallClock().toInstant().toEpochMilli()
    val context = androidx.compose.ui.platform.LocalContext.current
    val live = boardPresentation(state, MaterialTheme.colorScheme, inApp = true, now = clock,typeface=dev.ambivalenton.openv.ui.theme.AppTypefaces.get(context,state.settings.fontId),
        themeTypeface=dev.ambivalenton.openv.ui.theme.AppTypefaces.get(context,state.settings.appTheme?.bodyFace))
    val sampleStop = Location(tr("Öpen-V · Vorschau"), "preview")
    val model = if (live.rows.isNotEmpty()) live else live.copy(
        title = tr("Öpen-V · Vorschau"),
        caption = tr("Designvorschau"),
        rows = listOf(
            Departure("sample-bus", sampleStop, "42", LineType.BUS, tr("Zentrum"), clock + 180_000, clock + 180_000, DelayInfo(), "2"),
            Departure("sample-subway", sampleStop, "U1", LineType.SUBWAY, tr("Stadtpark"), clock + 360_000, clock + 360_000, DelayInfo(), "1"),
            Departure("sample-train", sampleStop, "RE1", LineType.REGIONAL, tr("Hauptbahnhof"), clock + 540_000, clock + 540_000, DelayInfo(), "4"),
        ),
    )
    val font = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val height = 172f * font.coerceIn(1f, 1.6f)
        val pixels = androidx.compose.ui.platform.LocalDensity.current.density
        val bitmap = remember(model, maxWidth, font, pixels) { BoardRenderer.render(model, maxWidth.value, height, font, density = pixels) }
        Image(bitmap.asImageBitmap(), tr("Designvorschau: %1\$s. %2\$s", model.design.title, model.description()),
            Modifier.fillMaxWidth().height(height.dp), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickDesignSettings(state: StoredState, vm: AppViewModel) {
    val style = state.settings.widget
    var role by rememberSaveable { mutableStateOf<String?>(null) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ColorSelectionButton(tr("Hintergrund"), style.backgroundColor, { role = tr("Hintergrund") })
        ColorSelectionButton(tr("Symbole"), style.iconColor, { role = tr("Symbole") })
    }
    // Build 107: the widget is flat (no shadows to switch); background and symbol colours remain.
    role?.let { selectedRole ->
        ColorPickerSheet(
            tr("Favoriten · %1\$s", selectedRole),
            if (selectedRole == tr("Hintergrund")) style.backgroundColor else style.iconColor,
            tr("App-Farbe / automatisch"),
            { value ->
                vm.quickWidgetSettings {
                    if (selectedRole == tr("Hintergrund")) it.copy(backgroundColor = value)
                    else it.copy(iconColor = value)
                }
                role = null
            },
            { role = null },
            allowAlpha = false,
        )
    }
}
