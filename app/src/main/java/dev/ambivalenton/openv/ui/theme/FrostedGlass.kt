// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import android.os.Build
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.AppTheme
import dev.ambivalenton.openv.data.model.DesignLanguage
import kotlin.math.ceil

/*
 * Build 140 · Mattglas – the app's own blur.
 *
 * Glass that only lets colour through looked clear, not frosted, and above the pages it let text show through sharply
 * (so the floating panes had to be closed). Two pictures are now kept as hardware layers (Android 12 and later):
 *
 *  - The design's backdrop, recorded and blurred once – again only when it changes (a new design, a new size, the shapes
 *    of a "Mattglas" design drifting after a page change). A glass card draws the part of it behind itself: one texture
 *    draw per card, no blur per card, nothing at all while nothing moves.
 *  - The pages as drawn, for the surfaces that float above them (navigation bar, resting and hovering journey card).
 *    Each of them blurs only the strip behind itself; the pages' own layers update it while they scroll.
 *
 * Without hardware blur (before Android 12, software rendering, previews and tests) nothing is recorded and every
 * surface keeps the closed milky fill of build 137. Only surfaces of the same window use the pictures (dialogs and
 * pop-ups have their own windows), and only surfaces outside a picture draw it, so no layer can contain itself.
 */

/** How strongly the design's backdrop is blurred behind glass cards. */
internal val FrostBackdropRadius = 30.dp
/** How strongly the pages are blurred behind the floating surfaces. */
internal val FrostPagesRadius = 24.dp

@Stable class FrostSource internal constructor(internal val owner:View,internal val backdrop:GraphicsLayer,internal val pages:GraphicsLayer,
    /**
     * Where the shapes behind a "Mattglas" design stand: the pages' position followed by a soft spring (0 at the first
     * page). Read while the backdrop is drawn, so it moves without recomposing.
     */
    val drift:State<Float>?=null) {
    /** The hardware can blur here: Android 12 or later, drawn by the GPU. */
    val supported:Boolean get()=Build.VERSION.SDK_INT>=31 && owner.isHardwareAccelerated
    internal var backdropReady by mutableStateOf(false)
    internal var backdropOrigin=Offset.Zero
    /** The design whose backdrop the picture holds: a preview of another design never shows it. */
    internal var backdropTheme:AppTheme?=null
    internal var pagesReady by mutableStateOf(false)
    internal var pagesOrigin=Offset.Zero
}

/** The pictures of this window; null outside the main screen (onboarding, dialogs, previews). */
val LocalFrostSource=staticCompositionLocalOf<FrostSource?> {null}

/** True for surfaces that float above the pages (outside their picture): they blur the pages, not only the backdrop. */
val LocalFrostAbove=staticCompositionLocalOf {false}

@Composable fun rememberFrostSource(drift:State<Float>?=null):FrostSource {
    val view=LocalView.current
    val backdrop=rememberGraphicsLayer()
    val pages=rememberGraphicsLayer()
    return remember(view,backdrop,pages,drift) {FrostSource(view,backdrop,pages,drift)}
}

/** Designs whose cards are frosted glass over the blurred backdrop. */
val AppTheme.frostedCards:Boolean get()=language==DesignLanguage.GLASS

/**
 * Designs whose floating surfaces blur the pages beneath them: every translucent one (glass, Aero and the like) and,
 * since build 142, the modern languages too (Material, light, neon and chrome): their navigation bar becomes satin glass
 * in its own colour and dialogs lie on blurred pages. Print, paper, brutal and pixel languages keep solid surfaces.
 */
val AppTheme.frostedChrome:Boolean get()=glassOpacity<1f || language in setOf(DesignLanguage.GLASS,DesignLanguage.AURORA,DesignLanguage.NEON,
    DesignLanguage.CHROME,DesignLanguage.MATERIAL)

/** The blur is used here: supported by the device and not switched off by high text contrast. */
@Composable fun frostActive(theme:AppTheme?=LocalAppVisuals.current.theme):FrostSource? {
    val source=LocalFrostSource.current ?: return null
    if(theme==null || !source.supported || LocalAppVisuals.current.readability.contrast==dev.ambivalenton.openv.data.model.AppContrast.HIGH) return null
    if(LocalView.current!==source.owner) return null
    return source
}

/** Records the pages for the surfaces above them (only while one of them wants the picture). */
fun Modifier.frostPagesCapture(source:FrostSource?):Modifier {
    if(source==null) return this
    return onGloballyPositioned {source.pagesOrigin=it.positionInRoot()}.drawWithContent {
        if(!source.supported || !drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            if(source.pagesReady) source.pagesReady=false
            drawContent();return@drawWithContent
        }
        source.pages.record {this@drawWithContent.drawContent()}
        drawLayer(source.pages)
        if(!source.pagesReady) source.pagesReady=true
    }
}

/**
 * Draws what lies behind [path] (in this scope's coordinates, the scope standing at [origin] in the root), blurred:
 * the pages for a surface above them, else the design's backdrop. [scratch] is a layer of the caller, used for the
 * pages' blur. Returns false when nothing could be drawn – the caller keeps its closed milky fill then.
 */
fun DrawScope.drawFrost(source:FrostSource,origin:Offset,path:Path,above:Boolean,scratch:GraphicsLayer?,
    radius:Float=(if(above) FrostPagesRadius else FrostBackdropRadius).toPx(),lens:Float=1f,theme:AppTheme?=null):Boolean {
    if(!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return false
    if(above) {
        if(!source.pagesReady || scratch==null) return false
        // Only the strip behind the surface is blurred, with a margin so its edges see what lies beyond them.
        val margin=ceil(radius*1.5f)
        val bounds=path.getBounds()
        val w=ceil(bounds.width+2*margin).toInt();val h=ceil(bounds.height+2*margin).toInt()
        if(w<=0 || h<=0) return false
        val left=bounds.left-margin;val top=bounds.top-margin
        val effect=BlurEffect(radius,radius,TileMode.Clamp)
        if(scratch.renderEffect!=effect) scratch.renderEffect=effect
        scratch.record(IntSize(w,h)) {
            val c=bounds.center
            // A lens (the drop of the navigation bar) magnifies what it lies on.
            scale(lens,lens,Offset(c.x-left,c.y-top)) {
                translate(source.pagesOrigin.x-origin.x-left,source.pagesOrigin.y-origin.y-top) {drawLayer(source.pages)}
            }
        }
        clipPath(path) {translate(left,top) {drawLayer(scratch)}}
        return true
    }
    if(!source.backdropReady || source.backdropTheme!=theme) return false
    clipPath(path) {translate(source.backdropOrigin.x-origin.x,source.backdropOrigin.y-origin.y) {drawLayer(source.backdrop)}}
    return true
}

/**
 * The blurred picture behind a surface of [shape], under everything the surface draws itself (its translucent fill,
 * sheen and content). Follows the surface while it scrolls; does nothing where the blur is not available.
 */
fun Modifier.frostedGlass(source:FrostSource?,shape:Shape,above:Boolean,theme:AppTheme?):Modifier=
    if(source==null) this else this.then(FrostedGlassElement(source,shape,above,theme))

private data class FrostedGlassElement(val source:FrostSource,val shape:Shape,val above:Boolean,val theme:AppTheme?):ModifierNodeElement<FrostedGlassNode>() {
    override fun create()=FrostedGlassNode(source,shape,above,theme)
    override fun update(node:FrostedGlassNode) {node.source=source;node.shape=shape;node.above=above;node.theme=theme;node.invalidateDraw()}
    override fun InspectorInfo.inspectableProperties() {name="frostedGlass"}
}

private class FrostedGlassNode(var source:FrostSource,var shape:Shape,var above:Boolean,var theme:AppTheme?):Modifier.Node(),DrawModifierNode,GlobalPositionAwareModifierNode {
    private var origin=Offset.Unspecified
    private var scratch:GraphicsLayer?=null
    private val path=Path()

    override fun onGloballyPositioned(coordinates:LayoutCoordinates) {
        val p=coordinates.positionInRoot()
        // A scrolling list moves its cards every frame: the picture behind them follows.
        if(p!=origin) {origin=p;invalidateDraw()}
    }

    override fun ContentDrawScope.draw() {
        if(origin.isSpecified && size.width>0 && size.height>0) {
            if(above && scratch==null) scratch=requireGraphicsContext().createGraphicsLayer()
            path.reset();path.addOutline(shape.createOutline(size,layoutDirection,this))
            drawFrost(source,origin,path,above,scratch,theme=theme)
        }
        drawContent()
    }

    override fun onDetach() {
        scratch?.let {requireGraphicsContext().releaseGraphicsLayer(it)}
        scratch=null
    }
}

/** Build 141: how strongly a dialog blurs what lies behind it in translucent designs. */
internal val FrostDialogRadius = 18.dp

/** Dialogs of translucent designs lie on blurred pages: their glass must never show text sharply through text. */
@Composable fun frostedDialogs():Boolean {
    val visuals=LocalAppVisuals.current
    return Build.VERSION.SDK_INT>=31 && visuals.theme?.frostedChrome==true &&
        visuals.readability.contrast!=dev.ambivalenton.openv.data.model.AppContrast.HIGH
}

/**
 * Build 141 · a platform dialog window of a translucent design blurs the window behind it (Android 12+, where the
 * device offers cross-window blur; elsewhere the usual dim stays). Called inside the dialog's content.
 */
@Composable fun FrostedWindowEffect() {
    val wanted=frostedDialogs()
    val view=LocalView.current
    val window=(view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
    val radius=with(androidx.compose.ui.platform.LocalDensity.current) {FrostDialogRadius.roundToPx()}
    androidx.compose.runtime.DisposableEffect(window,wanted,radius) {
        if(window!=null && wanted && Build.VERSION.SDK_INT>=31) {
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes=window.attributes.apply {blurBehindRadius=radius}
        }
        onDispose {}
    }
}
