// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.onboarding.mordorOverviewExample
import dev.ambivalenton.openv.ui.theme.appCorner

internal data class OverviewDesignExample(val entry:OverviewEntry?,val fictional:Boolean)
/** Preview the first actual overview row. Fiction is used only when no favourite exists. */
internal fun overviewDesignExample(store:StoredState,overview:OverviewUiState):OverviewDesignExample {
    if(store.favorites.isEmpty()){
        val (favorite,trip)=mordorOverviewExample()
        return OverviewDesignExample(OverviewEntry(favorite,0,trip=trip,loading=false),true)
    }
    val entry=overview.entries.firstOrNull()
    return OverviewDesignExample(entry?:if(!overview.ready)OverviewEntry(store.favorites.first(),0)else null,false)
}
/**
 * Build 162 · the page "Übersicht-Design". The preview sits on a stage of fixed height at the top and does not scroll
 * with the options: when a choice makes it taller (say "Ausführlich" in the text view), it is zoomed out to fit
 * instead of pushing the page down, so no option ever moves under the finger. Below the stage the options scroll in
 * calm sections: the view, how that view looks (folds), which details are shown (the quick choice always, the single
 * pills fold) and the frame of the sayings. On short screens (landscape, very large type) the stage scrolls along.
 */
@Composable internal fun OverviewDesignSettings(store:StoredState,overview:OverviewUiState,onRefresh:()->Unit={},
    update:((AppSettings)->AppSettings)->Unit,modifier:Modifier=Modifier){
    val app=store.settings;val settings=app.overview
    var picker by rememberSaveable{mutableStateOf(false)}
    var styleOpen by rememberSaveable{mutableStateOf(true)}
    var detailsOpen by rememberSaveable{mutableStateOf(false)}
    val example=remember(store.favorites,store.network,store.settings.originMode,store.settings.manualOrigin,overview){overviewDesignExample(store,overview)}
    val onOverview:((OverviewSettings)->OverviewSettings)->Unit={change->update{it.copy(overview=change(it.overview))}}
    val quotes=app.layout.shows(PageBlock.OVERVIEW_HEADER)&&!app.quietMode&&!app.minimalistMode
    val zoom=rememberPreviewZoom()
    BoxWithConstraints(modifier.fillMaxSize()){
        val pinned=maxHeight>=520.dp
        // Build 164: the preview is the overview page in miniature, in its real proportions; it floats above the options.
        // Build 167: pinned at the top right and smaller; a tap lets it spring into the middle, larger, for two seconds.
        val stageHeight=if(pinned)((maxHeight*.4f).coerceIn(220.dp,360.dp)*.58f) else 260.dp
        val scroll=rememberScrollState()
        // Build 168: the caption beside the preview leaves as soon as the options scroll or the preview grows.
        val scrolled by remember(scroll){derivedStateOf{scroll.value>0}}
        val stage:@Composable (Modifier)->Unit={m->OverviewPreviewStage(store,overview,example,quotes,{picker=true},onRefresh,stageHeight,m,
            zoom=zoom.takeIf{pinned},captionAway=scrolled||zoom.open)}
        Box(Modifier.fillMaxSize().onGloballyPositioned{zoom.page=it.boundsInRoot()}){
            Column(Modifier.fillMaxSize().verticalScroll(scroll)
                .testTag("overview-design-options").padding(start=20.dp,end=20.dp,top=if(pinned)stageHeight+30.dp else 16.dp,bottom=20.dp),
                verticalArrangement=Arrangement.spacedBy(14.dp)){
                if(!pinned)stage(Modifier)
                SettingsCard(Modifier.testTag("overview-view-chooser")){
                    Column(Modifier.padding(14.dp)){OverviewViewChooser(settings,onOverview)}
                }
                OverviewFoldSection(when(settings.shownView){
                    OverviewView.TEXT->tr("Textansicht gestalten")
                    OverviewView.SCREEN->tr("Bildschirmansicht gestalten")
                    OverviewView.CARDS->tr("Kartenansicht gestalten")
                },overviewViewSummary(settings),"overview-section-style",styleOpen,{styleOpen=!styleOpen}){
                    OverviewViewOptions(settings,onOverview,store)
                }
                val details=remember{overviewDetails()}
                val chosen=details.filter{it.get(settings)}
                OverviewFoldSection(tr("Angaben in der Übersicht"),
                    if(chosen.isEmpty())tr("Keine Angaben") else chosen.joinToString(", "){it.label},
                    "overview-section-details",detailsOpen,{detailsOpen=!detailsOpen},
                    peek={OverviewDetailChooser(settings,framed=false,expanded=detailsOpen,onChange=onOverview)})
                if(quotes)OverviewQuoteChoice(settings.quoteDecoration){picker=true}
            }
            if(pinned){
                // While the preview is large the options step back under a light scrim (drawn only, never in the way).
                val scrim=MaterialTheme.colorScheme.scrim
                Spacer(Modifier.fillMaxSize().drawBehind{val t=zoom.progress.value.coerceIn(0f,1f);if(t>0f)drawRect(scrim,alpha=.28f*t)}
                    .then(if(zoom.open)Modifier.clickable(interactionSource=null,indication=null,onClickLabel=tr("Vorschau verkleinern")){zoom.hide()} else Modifier))
                stage(Modifier.align(Alignment.TopCenter).padding(top=12.dp,start=20.dp,end=20.dp))
            }
        }
    }
    if(picker)QuoteDesignPicker(settings.quoteDecoration,{design->update{it.copy(overview=it.overview.copy(quoteDecoration=design))};picker=false},{picker=false})
}

/**
 * Build 164 · the overview page in miniature: drawn at the size of the real page ([OverviewViewport], measured on the
 * overview; before that the window less its bars) and shrunk as a whole, so text wraps exactly as on the page. What
 * does not fit the page is cut off at its lower edge, as on the device. The miniature floats with a shadow.
 */
@Composable private fun OverviewPreviewStage(store:StoredState,overview:OverviewUiState,example:OverviewDesignExample,quotes:Boolean,
    onFrame:()->Unit,onRefresh:()->Unit,height:androidx.compose.ui.unit.Dp,modifier:Modifier,zoom:PreviewZoom?=null,captionAway:Boolean=false){
    val app=store.settings;val settings=app.overview
    val window=androidx.compose.ui.platform.LocalConfiguration.current
    val page=OverviewViewport.size?.takeIf{it.width>0.dp&&it.height>0.dp}
        ?:androidx.compose.ui.unit.DpSize(window.screenWidthDp.dp,(window.screenHeightDp-OVERVIEW_PAGE_BARS_DP).coerceAtLeast(200).dp)
    BoxWithConstraints(modifier.fillMaxWidth().height(height),contentAlignment=if(zoom!=null)Alignment.TopEnd else Alignment.TopCenter){
        val scale=overviewMiniatureScale(page.width.value,page.height.value,maxWidth.value,maxHeight.value)
        val shape=appCorner(if(zoom!=null)14.dp else 18.dp)
        if(zoom!=null)PreviewCaption(captionAway,{zoom.show()},Modifier.align(Alignment.TopEnd).padding(top=12.dp,end=page.width*scale+10.dp))
        Surface(Modifier.size(page.width*scale,page.height*scale).then(zoom?.let{Modifier.previewZoom(it)}?:Modifier)
            .testTag("overview-design-preview"),shape=shape,
            color=MaterialTheme.colorScheme.background,shadowElevation=12.dp,tonalElevation=2.dp,
            border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)){
            // Build 173: no frosted glass inside the miniature. The blur samples the real page by screen position, which
            // a shrunk copy cannot line up with (it showed hard edges and black patches in the cards).
            Box(Modifier.fillMaxSize().clipToBounds()){
                CompositionLocalProvider(dev.ambivalenton.openv.ui.theme.LocalFrostSource provides null){
                Column(Modifier.miniature(page.width,page.height,scale).padding(start=24.dp,end=24.dp,top=20.dp),
                    verticalArrangement=Arrangement.spacedBy(24.dp)){
                    if(quotes)QuoteFrame(settings.quoteDecoration,Modifier.fillMaxWidth().testTag("overview-preview-frame").clickable(role=Role.Button,onClick=onFrame)){ink->
                        Box(Modifier.fillMaxWidth().heightIn(min=56.dp),contentAlignment=Alignment.Center){
                            FittedText(tr("Rahmen ändern"),Modifier.fillMaxWidth(),color=ink,
                                style=MaterialTheme.typography.titleLarge.copy(textAlign=TextAlign.Center))
                        }
                    }
                    LoadingWave(isLoading=false)
                    val entry=example.entry
                    if(entry!=null){
                        when(settings.shownView){
                            OverviewView.CARDS->OverviewConnectionCard(entry,settings,{},Modifier.testTag("overview-preview-card"))
                            OverviewView.SCREEN->OverviewScreenBoard(store,overviewPreviewEntries(store,overview,entry),settings.screen,{},modifier=Modifier.testTag("overview-preview-screen"))
                            OverviewView.TEXT->OverviewPreviewParagraph(entry,settings,app)
                        }
                        entry.error?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium);TextButton(onRefresh){Text(tr("Erneut versuchen"))}}
                    }else Text(overview.error?:tr("Aktuell sind keine Favoriten in deiner Übersicht sichtbar."),style=MaterialTheme.typography.bodyLarge,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(example.fictional)Text(tr("Fiktives Beispiel · Reise nach Mordor"),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                }
                // Small, the whole miniature is one button that enlarges it; large, a tap sends it straight back (build 173).
                if(zoom!=null&&!zoom.open)Box(Modifier.matchParentSize().clickable(role=Role.Button,onClickLabel=tr("Vorschau vergrößern")){zoom.show()}
                    .testTag("overview-preview-zoom"))
                if(zoom!=null&&zoom.open)Box(Modifier.matchParentSize().clickable(role=Role.Button,onClickLabel=tr("Vorschau verkleinern")){zoom.hide()}
                    .testTag("overview-preview-unzoom"))
            }
        }
    }
}

/** Build 164 · the room of the status bar, the title bar and the navigation under it (dp), until the page was measured. */
private const val OVERVIEW_PAGE_BARS_DP = 170

/**
 * Build 164 · lays the content out at the full page size ([width] × [height]) and shows it shrunk by [scale] from its top
 * left corner; it takes only the shrunk room. Content taller than the page is cut by the caller's clip.
 */
private fun Modifier.miniature(width:androidx.compose.ui.unit.Dp,height:androidx.compose.ui.unit.Dp,scale:Float):Modifier=layout{measurable,_->
    val placeable=measurable.measure(Constraints(minWidth=width.roundToPx(),maxWidth=width.roundToPx(),minHeight=0,maxHeight=Constraints.Infinity))
    layout((width.toPx()*scale).toInt(),(height.toPx()*scale).toInt()){
        placeable.placeWithLayer(0,0){scaleX=scale;scaleY=scale;transformOrigin=TransformOrigin(0f,0f)}
    }
}

/** Build 164 · how far a page of [pageWidth] × [pageHeight] is shrunk to stand whole in [width] × [height] (never enlarged; pure). */
internal fun overviewMiniatureScale(pageWidth:Float,pageHeight:Float,width:Float,height:Float):Float =
    if(pageWidth<=0f||pageHeight<=0f||width<=0f||height<=0f)1f else minOf(1f,width/pageWidth,height/pageHeight)

/**
 * Build 162 · a section of the page that folds: title, a one-line summary of what is set and a turning chevron. The
 * optional [peek] stays visible when folded (the quick choice of the details).
 */
@Composable private fun OverviewFoldSection(title:String,summary:String,tag:String,expanded:Boolean,onToggle:()->Unit,
    peek:(@Composable ColumnScope.()->Unit)?=null,content:(@Composable ColumnScope.()->Unit)?=null){
    val calm=LocalAppSettings.current.reduceMotion
    val colors=MaterialTheme.colorScheme
    SettingsCard(Modifier.testTag(tag)){
        Column(Modifier.padding(bottom=16.dp)){
            Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClickLabel=tr(if(expanded)"Bereich einklappen" else "Bereich ausklappen"),onClick=onToggle)
                .semantics{stateDescription=tr(if(expanded)"Ausgeklappt" else "Eingeklappt")}.testTag("$tag-header")
                .padding(start=16.dp,end=12.dp,top=14.dp,bottom=if(peek!=null||expanded)12.dp else 0.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    FittedText(title,style=MaterialTheme.typography.titleMedium)
                    // One line only, so a changed summary never changes the height of the section.
                    AnimatedContent(summary,transitionSpec={fadeIn(tween(if(calm)0 else 180)) togetherWith fadeOut(tween(if(calm)0 else 120))},
                        label="$tag-summary"){text->
                        Text(text,Modifier.fillMaxWidth().testTag("$tag-summary"),style=MaterialTheme.typography.bodySmall,
                            color=colors.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
                val turn by animateFloatAsState(if(expanded)180f else 0f,
                    if(calm)snap() else spring(dampingRatio=.62f,stiffness=Spring.StiffnessMediumLow),label="$tag-chevron")
                Surface(Modifier.size(36.dp),shape=CircleShape,color=if(expanded)colors.secondaryContainer else colors.surfaceContainerHighest,
                    contentColor=if(expanded)colors.onSecondaryContainer else colors.onSurfaceVariant){
                    Box(contentAlignment=Alignment.Center){AppIcon(R.drawable.ic_expand,null,Modifier.size(20.dp).graphicsLayer{rotationZ=turn})}
                }
            }
            peek?.let{Column(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=it)}
            content?.let{inner->
                CalmVisibility(expanded,enter=fadeIn(tween(180))+expandVertically(spring(dampingRatio=.9f,stiffness=Spring.StiffnessMediumLow),expandFrom=Alignment.Top),
                    exit=fadeOut(tween(120))+shrinkVertically(spring(stiffness=Spring.StiffnessMedium),shrinkTowards=Alignment.Top),label="$tag-content"){
                    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(14.dp),content=inner)
                }
            }
        }
    }
}

/** Build 162 · the frame of the sayings as a row of its own: a small sample of the frame, its name, and it opens the choice. */
@Composable private fun OverviewQuoteChoice(design:QuoteDecoration,onClick:()->Unit){
    SettingsCard(Modifier.testTag("overview-quote-choice")){
        Row(Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onClick).padding(14.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
            QuoteFrame(design,Modifier.width(72.dp)){ink->Box(Modifier.fillMaxWidth().height(28.dp))}
            Column(Modifier.weight(1f)){
                FittedText(tr("Rahmen der Sprüche"),style=MaterialTheme.typography.titleMedium)
                Text(design.title,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            AppIcon(R.drawable.ic_chevron_right,tr("Rahmen ändern"))
        }
    }
}

/**
 * "Übersicht-Design" on the design page like the other design entries: a framed card with
 * title, the current presentation and a preview of the first overview row; it opens the page.
 */
@Composable internal fun OverviewDesignSelector(store:StoredState,overview:OverviewUiState,onClick:()->Unit){
    val app=store.settings;val settings=app.overview
    val example=remember(store.favorites,store.network,store.settings.originMode,store.settings.manualOrigin,overview){overviewDesignExample(store,overview)}
    Surface(onClick=onClick,modifier=Modifier.fillMaxWidth().testTag("overview-design-selector"),shape=MaterialTheme.shapes.large,
        color=MaterialTheme.colorScheme.primaryContainer,contentColor=MaterialTheme.colorScheme.onPrimaryContainer,
        border=BorderStroke(1.dp,MaterialTheme.colorScheme.primary.copy(alpha=.35f))){
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                AppIcon(R.drawable.ic_overview,null,Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(horizontal=10.dp)){
                    FittedText(tr("Übersicht-Design"),style=MaterialTheme.typography.titleMedium)
                    Text(settings.shownView.title,style=MaterialTheme.typography.bodySmall)
                }
                AppIcon(R.drawable.ic_chevron_right,tr("Übersicht-Design öffnen"))
            }
            // The preview sits on the app's own background, as the overview itself. Build 173: it is a picture, not a set
            // of buttons – a tap anywhere on it opens the page (before, the card inside caught the tap and nothing happened).
            Surface(Modifier.fillMaxWidth().testTag("overview-design-selector-preview"),shape=appCorner(18.dp),
                color=MaterialTheme.colorScheme.background,contentColor=MaterialTheme.colorScheme.onSurface){
                Box{
                Column(Modifier.padding(14.dp).clearAndSetSemantics{},verticalArrangement=Arrangement.spacedBy(10.dp)){
                    if(app.layout.shows(PageBlock.OVERVIEW_HEADER) && !app.quietMode && !app.minimalistMode)QuoteFrame(settings.quoteDecoration,Modifier.fillMaxWidth()){ink->
                        Box(Modifier.fillMaxWidth().heightIn(min=40.dp),contentAlignment=Alignment.Center){
                            FittedText(tr("Sprüche & Fakten"),Modifier.fillMaxWidth(),color=ink,
                                style=MaterialTheme.typography.titleSmall.copy(textAlign=TextAlign.Center))
                        }
                    }
                    val entry=example.entry
                    if(entry!=null){
                        when(settings.shownView){
                            OverviewView.CARDS->OverviewConnectionCard(entry,settings,{},Modifier)
                            OverviewView.SCREEN->OverviewScreenBoard(store,overviewPreviewEntries(store,overview,entry),settings.screen,{})
                            OverviewView.TEXT->OverviewPreviewParagraph(entry,settings,app)
                        }
                    }else Text(tr("Aktuell sind keine Favoriten in deiner Übersicht sichtbar."),style=MaterialTheme.typography.bodyMedium,
                        color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.matchParentSize().clickable(onClickLabel=tr("Übersicht-Design öffnen"),onClick=onClick).testTag("overview-design-selector-open"))
                }
            }
        }
    }
}
/** Build 161: the screen preview shows the real rows (up to three) or, with fiction only, the example. */
internal fun overviewPreviewEntries(store:StoredState,overview:OverviewUiState,example:OverviewEntry):List<OverviewEntry> =
    if(store.favorites.isEmpty())listOf(example) else overview.entries.take(3).ifEmpty{listOf(example)}

@Composable private fun OverviewPreviewParagraph(entry:OverviewEntry,settings:OverviewSettings,app:AppSettings){
    val size=OVERVIEW_BODY_SIZE*app.readability.normalized().textScale*settings.text.sizeFactor
    val trip=entry.trip
    val parts=if(trip!=null)OverviewSentenceGenerator.sentence(entry.favorite,trip,settings,entry.variant,entry.weather,entry.network?.anchorIcon)
        else listOf(OverviewTextPart(if(entry.loading)tr("Die nächste Verbindung zu ")else tr("Für dein Ziel ")),
            OverviewTextPart(entry.favorite.label,OverviewEmphasis.PLACE),OverviewTextPart(if(entry.loading)tr(" wird gesucht …")else tr(" ist noch keine Verbindung verfügbar.")))
    val highlights=overviewFavoriteHighlights(entry.favorite.accentSeed)
    val origin=overviewFavoriteHighlights(if(entry.favorite.counterpole!=null)entry.favorite.originAccentSeed else entry.favorite.accentSeed)
    val marks=overviewAccents(settings.text.highlight,OverviewAccents(highlights.original,highlights.tonal,origin.original,origin.tonal),
        MaterialTheme.colorScheme.primary,MaterialTheme.colorScheme.onSurface)
    val previewText=overviewAnnotatedString(parts,marks.accent,baseSize=size,mutedAccent=marks.muted,originAccent=marks.origin,originMutedAccent=marks.originMuted)
    OverviewStoryText(previewText,parts,MaterialTheme.typography.bodyLarge.copy(fontSize=size,
        lineHeight=OVERVIEW_LINE_HEIGHT*app.readability.normalized().textScale*settings.text.sizeFactor*settings.text.spacingFactor).overviewText(settings.text,dev.ambivalenton.openv.ui.theme.appFontFamily(settings.text.fontId)),
        MaterialTheme.colorScheme.onSurface,Modifier.fillMaxWidth().testTag("overview-preview-paragraph"))
}
