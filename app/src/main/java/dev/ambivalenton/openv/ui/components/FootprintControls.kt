// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import dev.ambivalenton.openv.ui.components.ThemedOutlinedButton

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.*
import kotlinx.coroutines.launch

@Composable fun FootprintControls(settings:AppSettings,update:((AppSettings)->AppSettings)->Unit) {
    val p=settings.footprints.normalized()
    // Build 147: the pace slider ends in the still trail (FOOTPRINT_STILL_STOP) after 200 %.
    var speed by rememberSaveable(settings.quietMode,p.sliderValue) {mutableFloatStateOf(p.sliderValue)}
    val chosen=p.atSlider(speed)
    var sizeControl by rememberSaveable(settings.quietMode,p.glyphScale) {mutableFloatStateOf(footprintScaleControl(p.glyphScale))}
    var shapes by rememberSaveable {mutableStateOf(false)}
    // Footprints are optional in the route timeline. A still wave marks a walk when the option is off.
    val shown=p.shown
    SettingsCard(Modifier.testTag("footprint-controls")) {
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                FittedText(tr("Fußabdrücke im Zeitstrahl"),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                Switch(shown,{on->update {it.copy(footprints=it.footprints.copy(shown=on))}},
                    Modifier.testTag("footprint-shown").semantics {contentDescription=tr("Fußabdrücke im Zeitstrahl zeigen")})
            }
            if(!shown) Text(tr("Fußwege erscheinen im Zeitstrahl als Welle."),style=MaterialTheme.typography.bodyMedium,modifier=Modifier.testTag("footprint-off-note"))
            Column(Modifier.alpha(if(shown)1f else .38f).testTag("footprint-options"),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            if(settings.quietMode) Text(tr("Im Ruhemodus markiert eine unbewegte Welle den Fußweg."),style=MaterialTheme.typography.bodyMedium)
            Text(when {
                chosen.still->tr("Feste Spur · ohne Bewegung")
                chosen.speed==0f->tr("Fußabdrücke aus · Welle")
                else->tr("Laufgeschwindigkeit · %1\$s %%",(chosen.speed*100).roundToInt())
            },style=MaterialTheme.typography.labelLarge,modifier=Modifier.testTag("footprint-speed-label"))
            Slider(speed,{speed=it},valueRange=0f..FOOTPRINT_STILL_STOP,steps=8,enabled=shown && !settings.quietMode,
                onValueChangeFinished={update {it.copy(footprints=it.footprints.atSlider(speed))}},modifier=Modifier.testTag("footprint-speed"))
            Text(tr("Ganz links eine Welle, ganz rechts eine gerade Spur aus unbewegten Fußabdrücken."),style=MaterialTheme.typography.bodySmall)
            Text(tr("Fußabdruck-Größe"),style=MaterialTheme.typography.labelLarge)
            Slider(sizeControl,{sizeControl=it},valueRange=0f..1f,steps=0,enabled=shown,
                onValueChangeFinished={update {it.copy(footprints=it.footprints.copy(glyphScale=footprintScaleAt(sizeControl)))}},
                modifier=Modifier.testTag("footprint-size").semantics {contentDescription=tr("Fußabdruck-Größe")})
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(tr("Kleinste"),style=MaterialTheme.typography.labelSmall)
                Text(tr("Größte"),style=MaterialTheme.typography.labelSmall)
            }
            FlowRow(Modifier.selectableGroup(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                FilterChip(p.path==FootprintPathMode.STRAIGHT,{update {it.copy(footprints=it.footprints.copy(path=FootprintPathMode.STRAIGHT))}},
                    label={Text(tr("Gerade"))},enabled=shown && !settings.quietMode && !chosen.still,modifier=Modifier.testTag("footprint-path-straight"))
                FilterChip(p.path==FootprintPathMode.RANDOM,{update {it.copy(footprints=it.footprints.copy(path=FootprintPathMode.RANDOM))}},
                    label={Text(tr("Zufällig"))},enabled=shown && !settings.quietMode && !chosen.still,modifier=Modifier.testTag("footprint-path-random"))
            }
            ThemedOutlinedButton({shapes=true},Modifier.fillMaxWidth().testTag("footprint-shape-open"),enabled=shown && !settings.quietMode) {
                FootprintSample(p.style,Modifier.size(48.dp),footprintScaleAt(sizeControl));Spacer(Modifier.width(12.dp));Text(tr("Form · %1\$s",p.style.title))
            }
            CompositionLocalProvider(LocalAppSettings provides settings.copy(footprints=chosen)) {
                Box(Modifier.fillMaxWidth().height(54.dp).testTag("footprint-speed-preview")) {
                    val color = MaterialTheme.colorScheme.primary
                    if (chosen.enabled && !settings.reduceMotion) {
                        WalkingFootprintTrack(color,Modifier.fillMaxSize(),"footprint-speed-preview",horizontal=true,glyphScale=footprintScaleAt(sizeControl))
                    } else {
                        WalkWave(color, Modifier.fillMaxSize().testTag("footprint-wave-preview"), horizontal = true)
                    }
                }
            }
            }
        }
    }
    if(shapes) FootprintShapePicker(p.style,{shape->update {it.copy(footprints=it.footprints.copy(style=shape))};shapes=false},{shapes=false},footprintScaleAt(sizeControl))
}

@Composable fun FootprintSample(style:FootprintStyle,modifier:Modifier=Modifier,glyphScale:Float=1f) {
    val color=MaterialTheme.colorScheme.onSurface
    Canvas(modifier) {
        val scale=size.height*.42f/FOOTPRINT_LENGTH_PX*glyphScale.coerceIn(.7f,2f)
        val foot=FootstepGeometry(size.width/2,size.height/2,0f,scale,true)
        val sample=if(style==FootprintStyle.CRUTCHES)listOf(foot.copy(fore=false),
            foot.copy(x=foot.x-9f*scale,y=foot.y-5f*scale,scale=scale*.28f,fore=true),
            foot.copy(x=foot.x+9f*scale,y=foot.y-5f*scale,scale=scale*.28f,fore=true,left=false))else listOf(foot)
        drawPath(footprintShapesPath(sample,style),color)
    }
}

@Composable fun FootprintShapePicker(selected:FootprintStyle,onSelect:(FootprintStyle)->Unit,onDismiss:()->Unit,glyphScale:Float=LocalAppSettings.current.footprints.normalized().glyphScale) {
    val scope=rememberCoroutineScope()
    val list=rememberLazyListState();val target=rememberJourneyScrollTarget(list)
    DirectModalSheet(onDismiss,target,"footprint-shape-picker") {motion,dismiss->
        Column(Modifier.fillMaxSize()) {
            DesignPickerHeader(tr("Fußabdruck-Form"),dismiss)
            LazyColumn(state=list,userScrollEnabled=false,modifier=Modifier.weight(1f).testTag("footprint-shape-list").semantics {
                    scrollBy {_,y->motion.cancelContentFling();list.dispatchRawDelta(y);true}
                    scrollToIndex {index->motion.cancelContentFling();scope.launch {list.scrollToItem(index)};true}
                },
                contentPadding=PaddingValues(start=16.dp,end=16.dp,top=8.dp,bottom=24.dp+LocalNavigationClearance.current),
                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                FootprintGroup.entries.forEach {group->
                    item(key="group-${group.name}") {Text(tr(group.titleKey),Modifier.padding(top=12.dp,bottom=4.dp).semantics {heading()},style=MaterialTheme.typography.titleLarge)}
                    items(FootprintStyle.entries.filter {it.group==group},key={it.name}) {style->FootprintChoice(style,style==selected,glyphScale) {onSelect(style)}}
                }
            }
        }
    }
}
@Composable private fun FootprintChoice(style:FootprintStyle,selected:Boolean,glyphScale:Float,onClick:()->Unit) {
    var root by remember {mutableStateOf(Offset.Zero)}
    var textPosition by remember {mutableStateOf(Offset.Zero)}
    var layout by remember {mutableStateOf<TextLayoutResult?>(null)}
    val textColor=MaterialTheme.colorScheme.onSurface
    val footColor=MaterialTheme.colorScheme.primary
    Surface(onClick=onClick,modifier=Modifier.fillMaxWidth().heightIn(min=92.dp).testTag("footprint-option-${style.name}"),
        color=if(selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        shape=MaterialTheme.shapes.medium,border=androidx.compose.foundation.BorderStroke(if(selected) 2.dp else 1.dp,
            if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
        Box(Modifier.fillMaxWidth().onGloballyPositioned {root=it.positionInRoot()}) {
            Row(Modifier.fillMaxWidth().padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                FootprintSample(style,Modifier.size(48.dp),glyphScale)
                FittedText(style.title,Modifier.weight(1f).onGloballyPositioned {textPosition=it.positionInRoot()},onTextLayout={layout=it},
                    style=MaterialTheme.typography.titleMedium,color=textColor)
                if(selected) AppIcon(R.drawable.ic_check,tr("Ausgewählt"))
            }
            WalkingFootprintTrack(footColor,Modifier.matchParentSize(),"shape-choice-${style.name}",
                clocks=layout?.let {listOf(FootprintClockText(it,textPosition-root,textColor))} ?: emptyList(),style=style,horizontal=true,glyphScale=glyphScale)
        }
    }
}

