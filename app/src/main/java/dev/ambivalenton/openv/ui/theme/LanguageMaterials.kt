// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import kotlin.math.min

/*
 * The material layer of the design languages. Every effect is a static vector drawn inside
 * the composable's own draw pass: no bitmaps, no animation clock, no platform elevation shadow (which
 * hung on concave outlines, see build 67). Quiet mode and "Hoher Textkontrast" remove all decoration
 * except outlines, so the structure of a surface never depends on an effect.
 */

/** Colours a language needs, resolved once from the active scheme. */
@Immutable data class LanguageInk(val language:DesignLanguage,val dark:Boolean,val background:Color,val surface:Color,
    val primary:Color,val secondary:Color,val tertiary:Color,val onSurface:Color,val outline:Color,val outlineVariant:Color,
    val quiet:Boolean,
    /** Build 137: the surface floats above content (see [FrostedLayer]); its fill becomes milky and opaque. */
    val floating:Boolean=false,
    /** Build 139: how much of a floating pane covers (1 = closed milky glass; the navigation bar lets a little through). */
    val pane:Float=1f,
    /** Build 141 · "Lichtspuren": glass edges catch the coloured light behind them. */
    val edgeLight:Boolean=false) {
    val spec get()=language.spec
    val active get()=language!=DesignLanguage.MATERIAL
    /** Hard offset shadows: black ink on light designs, the accent on dark ones (expressionist colour shadow). */
    val hardInk get()=if(dark) primary.copy(alpha=.85f) else onSurface
}

@Composable fun languageInk():LanguageInk {
    val visuals=LocalAppVisuals.current;val scheme=MaterialTheme.colorScheme
    val quiet=LocalAppSettings.current.reduceMotion || visuals.readability.contrast==AppContrast.HIGH
    val pane=LocalFloatingSurface.current
    val lit=visuals.theme?.let {it.language==DesignLanguage.GLASS && it.glassField.lit}==true
    return scheme.languageInk(visuals.language,quiet,pane!=null,pane ?: 1f,lit)
}
fun ColorScheme.languageInk(language:DesignLanguage,quiet:Boolean=false,floating:Boolean=false,pane:Float=1f,edgeLight:Boolean=false)=LanguageInk(language,background.luminance()<.3f,
    background,surface,primary,secondary,tertiary,onSurface,outline,outlineVariant,quiet,floating,pane,edgeLight)

/**
 * Build 137 · true inside a surface that floats above other content: the pinned journey card (it stays on top while
 * the overview scrolls beneath), the navigation bar and the hover card. Translucent designs show content through
 * their panes; above content that made both texts unreadable. Such surfaces are closed milky glass instead.
 */
val LocalFloatingSurface=androidx.compose.runtime.staticCompositionLocalOf<Float?> {null}

/**
 * A translucent fill made milky and opaque: half its own colour, half as it looks over the page. Without a real blur of
 * what lies behind, any transparency left lets text show through sharply (checked at 95 %), so the pane is closed;
 * the glass keeps its rim and sheen.
 */
fun Color.frosted(under:Color,pane:Float=1f):Color = if(alpha>=pane) this else lerp(compositeOver(under),copy(alpha=1f),.5f).copy(alpha=pane)

/**
 * Build 137 · content that floats above other content: card fills of the design language become milky (see
 * [LanguageInk.floating]) and the translucent containers of the colour scheme are frosted the same way.
 */
@Composable fun FrostedLayer(pane:Float=1f,content:@Composable ()->Unit) {
    val scheme=MaterialTheme.colorScheme
    val frosted=androidx.compose.runtime.remember(scheme,pane) {
        val under=scheme.background
        scheme.copy(surfaceContainerLowest=scheme.surfaceContainerLowest.frosted(under,pane),surfaceContainerLow=scheme.surfaceContainerLow.frosted(under,pane),
            surfaceContainer=scheme.surfaceContainer.frosted(under,pane),surfaceContainerHigh=scheme.surfaceContainerHigh.frosted(under,pane),
            surfaceContainerHighest=scheme.surfaceContainerHighest.frosted(under,pane),surfaceVariant=scheme.surfaceVariant.frosted(under,pane),
            surface=scheme.surface.frosted(under,pane))
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalFloatingSurface provides pane) {
        MaterialTheme(colorScheme=frosted,typography=MaterialTheme.typography,shapes=MaterialTheme.shapes,content=content)
    }
}

/** Fill of a card-like surface: [base] is the colour the call site asked for. */
fun LanguageInk.fill(base:Color):Color=when(spec.fill) {
    LanguageFill.CONTAINER->base
    LanguageFill.BACKGROUND->background
    LanguageFill.SURFACE->if(dark) lerp(surface,onSurface,.04f) else lerp(surface,Color.White,.6f)
    // Build 135: milkier and more translucent – the coloured light behind stays visible through every pane.
    // Build 140: milkier again – the light behind now arrives blurred (FrostedGlass.kt), as through satin glass.
    LanguageFill.GLASS->(if(dark) lerp(surface,onSurface,.08f) else lerp(surface,Color.White,.6f)).copy(alpha=if(dark).68f else .64f)
    LanguageFill.TINTED->lerp(base,primary,if(dark).12f else .09f)
}.let {if(language==DesignLanguage.MATERIAL) base else it}.let {if(floating) it.frosted(background,pane) else it}

/** Outline of a card-like surface, or null where the language draws none (or draws it itself). */
fun LanguageInk.border():BorderStroke?=when(language) {
    // Build 135: a gilded rim, light catching the metal top left.
    DesignLanguage.ORNATE->BorderStroke(spec.border.dp,ornateGilt(ornateMetal(primary,secondary)))
    DesignLanguage.MATERIAL,DesignLanguage.FLAT,DesignLanguage.SOFT,DesignLanguage.CLAY,DesignLanguage.SWISS,
    DesignLanguage.PAPER,DesignLanguage.EDITORIAL,DesignLanguage.TERMINAL,DesignLanguage.STITCH->null
    // Build 141: the light behind "Lichtspuren" catches in the edge; the other glass shows a faint prismatic tint.
    DesignLanguage.GLASS->if(edgeLight && !quiet) BorderStroke(1.3.dp,Brush.linearGradient(listOf(primary.copy(alpha=.95f),
        secondary.copy(alpha=.45f),primary.copy(alpha=.10f),secondary.copy(alpha=.75f))))
    else BorderStroke(1.dp,Brush.linearGradient(listOf(Color.White.copy(alpha=if(dark).30f else .9f),
        lerp(Color.White,primary,.35f).copy(alpha=if(dark).14f else .42f),Color.White.copy(alpha=if(dark).06f else .25f),onSurface.copy(alpha=.10f))))
    DesignLanguage.AURORA->BorderStroke(spec.border.dp,Brush.linearGradient(listOf(primary,secondary,tertiary)))
    // Build 142: a two-coloured tube of light, brightest where it bends towards the light.
    DesignLanguage.NEON->BorderStroke(1.4.dp,Brush.linearGradient(listOf(primary,lerp(primary,secondary,.5f),secondary,primary.copy(alpha=.85f))))
    DesignLanguage.CHROME->BorderStroke(1.dp,Brush.verticalGradient(listOf(Color.White.copy(alpha=.95f),
        lerp(onSurface,background,.55f),Color.White.copy(alpha=.7f))))
    DesignLanguage.OUTLINE->BorderStroke(1.dp,outline)
    DesignLanguage.BENTO->BorderStroke(1.dp,outlineVariant.copy(alpha=.6f))
    DesignLanguage.BRUTAL,DesignLanguage.INK,DesignLanguage.PIXEL->BorderStroke(spec.border.dp,onSurface)
}

/** Outer effect of a card-like surface (shadow, glow or stacked layers), drawn outside its bounds. */
fun Modifier.languageShadow(shape:Shape,ink:LanguageInk,lifted:Boolean=true):Modifier {
    if(!ink.active || !lifted) return this
    if(ink.quiet) return when(ink.spec.shadow) {
        // Structure stays: the offset ink of neo-brutalism is part of the contour.
        LanguageShadow.HARD,LanguageShadow.STEPPED->hardShadow(shape,ink.hardInk,if(ink.spec.shadow==LanguageShadow.STEPPED)3f else 4f)
        else->this
    }
    return when(ink.spec.shadow) {
        LanguageShadow.NONE->this
        LanguageShadow.SOFT->dropShadow(shape,Shadow(radius=10.dp,offset=DpOffset(0.dp,3.dp),
            color=lerp(Color.Black,ink.primary,.15f).copy(alpha=if(ink.dark).34f else .10f)))
        LanguageShadow.NEUMORPHIC->this
            .dropShadow(shape,Shadow(radius=12.dp,offset=DpOffset(5.dp,5.dp),color=Color.Black.copy(alpha=if(ink.dark).50f else .15f)))
            .dropShadow(shape,Shadow(radius=12.dp,offset=DpOffset((-5).dp,(-5).dp),color=Color.White.copy(alpha=if(ink.dark).055f else .92f)))
        LanguageShadow.CLAY->dropShadow(shape,Shadow(radius=18.dp,offset=DpOffset(0.dp,8.dp),
            color=lerp(ink.primary,Color.Black,.25f).copy(alpha=if(ink.dark).40f else .22f)))
        LanguageShadow.HARD->hardShadow(shape,ink.hardInk,4f)
        LanguageShadow.STEPPED->hardShadow(shape,ink.hardInk,3f)
        // Build 142: the tube glows twice – close in its own colour, wide and faint in the second one.
        LanguageShadow.GLOW->dropShadow(shape,Shadow(radius=26.dp,color=ink.secondary.copy(alpha=if(ink.dark).16f else .10f)))
            .dropShadow(shape,Shadow(radius=12.dp,color=ink.primary.copy(alpha=if(ink.dark).40f else .24f)))
        LanguageShadow.LAYERED->drawWithCache {
            val outline=shape.createOutline(size,layoutDirection,this)
            val back=lerp(ink.background,ink.secondary,if(ink.dark).30f else .22f)
            val middle=lerp(ink.background,ink.primary,if(ink.dark).26f else .18f)
            onDrawBehind {
                translate(5.dp.toPx(),6.dp.toPx()) {drawOutline(outline,back)}
                translate(2.5.dp.toPx(),3.dp.toPx()) {drawOutline(outline,middle)}
            }
        }
    }
}

/** A shadow without blur: the outline translated by [offsetDp] in ink. Works for every outline. */
fun Modifier.hardShadow(shape:Shape,color:Color,offsetDp:Float):Modifier=drawWithCache {
    val outline=shape.createOutline(size,layoutDirection,this)
    val o=offsetDp.dp.toPx()
    onDrawBehind {translate(o,o) {drawOutline(outline,color)}}
}

/** Inner effects drawn above the fill and below the content: sheen, clay light, stripes and rules. */
fun Modifier.languageInnerMaterial(shape:Shape,ink:LanguageInk):Modifier {
    if(!ink.active) return this
    val inner=if(!ink.quiet && ink.spec.shadow==LanguageShadow.CLAY) this
        .innerShadow(shape,Shadow(radius=10.dp,offset=DpOffset(0.dp,5.dp),color=Color.White.copy(alpha=if(ink.dark).10f else .55f)))
        .innerShadow(shape,Shadow(radius=12.dp,offset=DpOffset(0.dp,(-5).dp),color=Color.Black.copy(alpha=if(ink.dark).30f else .08f)))
    else this
    return inner.drawWithCache {
        val outline=shape.createOutline(size,layoutDirection,this)
        val path=Path().apply {addOutline(outline)}
        val w=size.width;val h=size.height
        onDrawBehind {
            when(ink.language) {
                DesignLanguage.GLASS->if(!ink.quiet) clipPath(path) {
                    drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha=if(ink.dark).10f else .34f),Color.Transparent),
                        start=Offset.Zero,end=Offset(w*.55f,h*.9f)))
                    // Build 135: a specular line along the top edge and a faint refraction at the bottom, as on real glass.
                    val y=1.2.dp.toPx()
                    drawLine(Brush.horizontalGradient(listOf(Color.Transparent,Color.White.copy(alpha=if(ink.dark).38f else .9f),Color.Transparent),w*.06f,w*.94f),
                        Offset(w*.06f,y),Offset(w*.94f,y),1.2.dp.toPx(),StrokeCap.Round)
                    drawLine(Brush.horizontalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=if(ink.dark).22f else .06f),Color.Transparent),w*.1f,w*.9f),
                        Offset(w*.1f,h-y),Offset(w*.9f,h-y),1.dp.toPx(),StrokeCap.Round)
                }
                // Build 142: neon light bleeds a little into the card along its tube.
                DesignLanguage.NEON->if(!ink.quiet) clipPath(path) {
                    drawPath(path,ink.primary.copy(alpha=if(ink.dark).10f else .06f),style=Stroke(18.dp.toPx()))
                    drawPath(path,ink.primary.copy(alpha=if(ink.dark).16f else .09f),style=Stroke(7.dp.toPx()))
                }
                DesignLanguage.ORNATE->drawOrnateFrame(shape,ink,w,h)
                DesignLanguage.CHROME->if(!ink.quiet) clipPath(path) {
                    drawRect(Brush.verticalGradient(0f to Color.White.copy(alpha=.55f),.48f to Color.White.copy(alpha=.10f),
                        .5f to Color.Transparent,1f to Color.Black.copy(alpha=.06f)))
                }
                DesignLanguage.SWISS->clipPath(path) {drawRect(ink.primary,size=Size(min(5.dp.toPx(),w*.04f),h))}
                DesignLanguage.EDITORIAL->{
                    drawLine(ink.onSurface,Offset(0f,.75.dp.toPx()),Offset(w,.75.dp.toPx()),1.5.dp.toPx())
                    drawLine(ink.onSurface.copy(alpha=.35f),Offset(0f,h-.5.dp.toPx()),Offset(w,h-.5.dp.toPx()),1.dp.toPx())
                }
                DesignLanguage.TERMINAL->drawOutline(outline,ink.primary.copy(alpha=.7f),style=Stroke(1.dp.toPx(),
                    pathEffect=PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(),3.dp.toPx()))))
                // Cloth: a fine weave under a running stitch just inside the edge, in the thread colour.
                DesignLanguage.STITCH->{
                    if(!ink.quiet) clipPath(path) {drawWeave(ink.onSurface.copy(alpha=if(ink.dark).05f else .045f),4.dp.toPx())}
                    drawSeam(outline,lerp(ink.secondary,ink.onSurface,.15f).copy(alpha=.75f),5.dp.toPx(),1.2.dp.toPx())
                }
                else->Unit
            }
        }
    }
}

/** The design's single backdrop accent. Plain is plain; none of these repeat as a pattern. */
internal fun DrawScope.drawLanguageBackdrop(theme:AppTheme,bg:Color,primary:Color,secondary:Color,drift:Float=0f) {
    val dark=bg.luminance()<.3f
    val backdrop=theme.backdrop ?: theme.language.spec.backdrop
    if(backdrop==LanguageBackdrop.GLOW && theme.language==DesignLanguage.GLASS) drawGlassField(theme.glassField,bg,primary,secondary,dark,drift)
    else drawBackdropMotif(backdrop,bg,primary,secondary)
}

/** Build 142: one backdrop of the design languages on its own (since then a motif under "Hintergrund"). */
internal fun DrawScope.drawBackdropMotif(backdrop:LanguageBackdrop,bg:Color,primary:Color,secondary:Color) {
    val w=size.width;val h=size.height;val dark=bg.luminance()<.3f
    when(backdrop) {
        LanguageBackdrop.PLAIN->Unit
        LanguageBackdrop.TINT->drawRect(Brush.verticalGradient(listOf(bg,lerp(bg,secondary,if(dark).06f else .05f))))
        // Build 111: glass designs float over a field of coloured light – four large soft lights in the
        // design's own hues, kept near the ground's brightness so every text on it stays readable.
        LanguageBackdrop.GLOW->{
            val r1=maxOf(w,h)*.62f;val c1=Offset(w*.08f,h*.12f)
            drawCircle(Brush.radialGradient(listOf(primary.copy(alpha=if(dark).20f else .16f),Color.Transparent),c1,r1),r1,c1)
            val r2=maxOf(w,h)*.7f;val c2=Offset(w*.98f,h*.78f)
            drawCircle(Brush.radialGradient(listOf(secondary.copy(alpha=if(dark).18f else .15f),Color.Transparent),c2,r2),r2,c2)
        }
        LanguageBackdrop.AURORA->{
            val band=Path().apply {moveTo(0f,h*.05f);cubicTo(w*.35f,h*.18f,w*.6f,-h*.02f,w,h*.12f);lineTo(w,h*.34f)
                cubicTo(w*.62f,h*.2f,w*.3f,h*.42f,0f,h*.3f);close()}
            drawPath(band,Brush.linearGradient(listOf(primary.copy(alpha=.0f),primary.copy(alpha=if(dark).16f else .10f),
                secondary.copy(alpha=if(dark).18f else .11f),secondary.copy(alpha=0f)),start=Offset(0f,0f),end=Offset(w,h*.3f)))
        }
        LanguageBackdrop.HORIZON->{
            // One large, faint disc low on the right: a sun, a moon or an ensō – never a texture.
            val r=min(w,h)*.42f;val c=Offset(w*.86f,h*.74f)
            drawCircle(lerp(bg,primary,if(dark).10f else .075f),r,c)
            drawCircle(lerp(bg,secondary,if(dark).10f else .06f),r*.62f,c+Offset(-r*.18f,r*.12f))
        }
        LanguageBackdrop.CRESCENT->{
            val r=min(w,h)*.22f;val c=Offset(w*.82f,h*.16f)
            val moon=Path().apply {addOval(Rect(c,r))}
            val bite=Path().apply {addOval(Rect(c+Offset(r*.42f,-r*.18f),r*.92f))}
            drawPath(Path.combine(PathOperation.Difference,moon,bite),primary.copy(alpha=if(dark).14f else .10f))
        }
        LanguageBackdrop.MEDALLION->drawMedallion(ornateMetal(primary,secondary),dark)
        LanguageBackdrop.SHAPES->drawBauhausShapes(bg,primary,secondary,dark)
        LanguageBackdrop.DOTS->{
            val step=28.dp.toPx();val ink=primary.copy(alpha=.10f);val r=.9.dp.toPx()
            val cols=(w/step).toInt().coerceAtMost(60);val rows=(h/step).toInt().coerceAtMost(120)
            for(x in 1..cols) for(y in 1..rows) drawCircle(ink,r,Offset(x*step,y*step))
        }
    }
}

/** Flag colours of the rainbow designs; drawn as a slim band, no longer as a full background. */
fun prideStripes(theme:AppTheme?):List<Long> = when(theme) {
    AppTheme.RAINBOW_CLASSIC->listOf(0xFFE40303,0xFFFF8C00,0xFFFFED00,0xFF008026,0xFF2446AD,0xFF732982)
    AppTheme.RAINBOW_SKY->listOf(0xFF5BCEFA,0xFFF5A9B8,0xFFFFFFFF,0xFFF5A9B8,0xFF5BCEFA)
    AppTheme.RAINBOW_BERRY->listOf(0xFFD60270,0xFFD60270,0xFF9B4F96,0xFF0038A8,0xFF0038A8)
    AppTheme.RAINBOW_CITRUS->listOf(0xFFFF218C,0xFFFFD800,0xFF21B1FF)
    AppTheme.RAINBOW_MOON->listOf(0xFFFFF430,0xFFFFFFFF,0xFF9C59D1,0xFF2C2C2C)
    AppTheme.RAINBOW_SUNSET->listOf(0xFFD52D00,0xFFEF7627,0xFFFF9A56,0xFFFFFFFF,0xFFD162A4,0xFFB55690,0xFFA30262)
    AppTheme.RAINBOW_TIDAL->listOf(0xFF078D70,0xFF26CEAA,0xFF98E8C1,0xFFFFFFFF,0xFF7BADE2,0xFF5049CC,0xFF3D1A78)
    AppTheme.RAINBOW_AMETHYST->listOf(0xFF141414,0xFFA3A3A3,0xFFFFFFFF,0xFF800080)
    AppTheme.RAINBOW_FERN->listOf(0xFF3DA542,0xFFA7D379,0xFFFFFFFF,0xFFA9A9A9,0xFF242424)
    AppTheme.RAINBOW_SOLAR->listOf(0xFFFFD800,0xFF7902AA,0xFFFFD800)
    AppTheme.RAINBOW_FLUID->listOf(0xFFFF75A2,0xFFFFFFFF,0xFFBE18D6,0xFF202020,0xFF333EBD)
    AppTheme.RAINBOW_MEADOW->listOf(0xFF202020,0xFFB9B9B9,0xFFFFFFFF,0xFFB8F483,0xFFFFFFFF,0xFFB9B9B9,0xFF202020)
    AppTheme.RAINBOW_LILAC->listOf(0xFFB57EDC,0xFFFFFFFF,0xFF4A8123)
    else->emptyList()
}

/** A horizontal band of [stripes] between [top] and [top]+[height] (thin vertical segments, left to right). */
fun DrawScope.drawStripeBand(stripes:List<Long>,top:Float,height:Float,left:Float=0f,right:Float=size.width,alpha:Float=1f) {
    if(stripes.isEmpty() || height<=0f) return
    val segment=(right-left)/stripes.size
    stripes.forEachIndexed {i,c->val color=Color(c);drawRect(color.copy(alpha=color.alpha*alpha),Offset(left+i*segment,top),Size(segment+.5f,height))}
}

/** Header treatment below the status bar ([top]) of a language theme. */
internal fun DrawScope.drawLanguageHeader(theme:AppTheme,ink:LanguageInk,top:Float,ruleAlpha:Float=1f) {
    val w=size.width;val h=size.height;val bottom=h
    fun Color.rule() = copy(alpha = alpha * ruleAlpha)
    when(theme.language.spec.header) {
        LanguageHeader.NONE->Unit
        LanguageHeader.HAIRLINE->drawLine(ink.outlineVariant.rule(),Offset(0f,bottom-.5.dp.toPx()),Offset(w,bottom-.5.dp.toPx()),1.dp.toPx())
        LanguageHeader.RULE->drawRect(ink.onSurface.rule(),Offset(0f,bottom-2.5.dp.toPx()),Size(w,2.5.dp.toPx()))
        LanguageHeader.DOUBLE->{
            drawRect(ink.onSurface.rule(),Offset(16.dp.toPx(),bottom-5.dp.toPx()),Size(w-32.dp.toPx(),1.5.dp.toPx()))
            drawRect(ink.onSurface.copy(alpha=.7f).rule(),Offset(16.dp.toPx(),bottom-1.75.dp.toPx()),Size(w-32.dp.toPx(),.75.dp.toPx()))
        }
        LanguageHeader.BLOCK->drawRect(ink.primary,Offset(0f,top),Size(w,(bottom-top).coerceAtLeast(0f)))
        LanguageHeader.GRADIENT->drawRect(Brush.horizontalGradient(listOf(ink.primary.rule(),ink.secondary.rule(),ink.tertiary.rule())),
            Offset(0f,bottom-2.dp.toPx()),Size(w,2.dp.toPx()))
        LanguageHeader.DASHED->drawLine(ink.primary.copy(alpha=.8f).rule(),Offset(0f,bottom-1.dp.toPx()),Offset(w,bottom-1.dp.toPx()),1.dp.toPx(),
            pathEffect=PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(),4.dp.toPx())))
        LanguageHeader.GLASS->{
            drawRect(ink.glassHeaderMaterial(),Offset(0f,0f),Size(w,h))
            drawLine(Color.White.copy(alpha=if(ink.dark).14f else .8f).rule(),Offset(0f,bottom-.5.dp.toPx()),Offset(w,bottom-.5.dp.toPx()),1.dp.toPx())
        }
    }
    // Rainbow designs: the flag as a slim band at the lower edge of the header.
    val stripes=prideStripes(theme)
    if(stripes.isNotEmpty() && ruleAlpha > 0f) drawStripeBand(stripes,bottom-4.dp.toPx(),4.dp.toPx(), alpha = ruleAlpha)
}

internal fun LanguageInk.glassHeaderMaterial(): Color =
    lerp(surface, Color.White, if (dark) .04f else .5f).copy(alpha = if (dark) .45f else .55f)

/** Ink of header text and icons: on the coloured block of Swiss designs it follows the block. */
fun LanguageInk.headerContent(default:Color):Color=if(active && spec.header==LanguageHeader.BLOCK) contrastContentColor(primary) else default

/** A woven ground: fine warp and weft threads every [step]. */
internal fun DrawScope.drawWeave(thread:Color,step:Float) {
    val w=size.width;val h=size.height;var x=0f;var n=0
    while(x<w && n<400){drawLine(thread,Offset(x,0f),Offset(x,h),step*.35f);x+=step;n++}
    var y=0f;n=0
    while(y<h && n<400){drawLine(thread.copy(alpha=thread.alpha*.7f),Offset(0f,y),Offset(w,y),step*.35f);y+=step;n++}
}

/** A running stitch [inset] inside [outline]: the same shape, scaled about its centre, dashed. */
internal fun DrawScope.drawSeam(outline:Outline,thread:Color,inset:Float,width:Float) {
    val w=size.width;val h=size.height
    if(w<=inset*3 || h<=inset*3) return
    withTransform({scale((w-2*inset)/w,(h-2*inset)/h,center)}) {
        drawOutline(outline,thread,style=Stroke(width,cap=StrokeCap.Round,
            pathEffect=PathEffect.dashPathEffect(floatArrayOf(width*4.2f,width*3f))))
    }
}

/** Colours of the four lights behind glass (HCT tone near the ground's own, so text stays readable). */
internal fun glassFieldColors(bg:Color,primary:Color,secondary:Color,dark:Boolean):List<Color> {
    val ground=dev.ambivalenton.openv.color.utilities.Hct.fromInt(bg.toArgb())
    val a=dev.ambivalenton.openv.color.utilities.Hct.fromInt(primary.toArgb())
    val b=dev.ambivalenton.openv.color.utilities.Hct.fromInt(secondary.toArgb())
    // Lights a little brighter than a dark ground or a little deeper than a light one: colour, not contrast.
    // Build 135: a little more colour, so the panes visibly lie in front of something.
    val tone=if(dark) (ground.tone+16).coerceIn(20.0,36.0) else (ground.tone-12).coerceIn(74.0,88.0)
    fun light(hue:Double,chroma:Double)=Color(dev.ambivalenton.openv.color.utilities.Hct.from(hue,chroma.coerceIn(34.0,60.0),tone).toInt())
    val mid=((a.hue+b.hue)/2+if(kotlin.math.abs(a.hue-b.hue)>180) 180 else 0)%360
    return listOf(light(a.hue,a.chroma),light(b.hue,b.chroma),light(mid,(a.chroma+b.chroma)/2),light((a.hue+150)%360,a.chroma*.8))
}
internal fun glassFieldStrength(dark:Boolean)=if(dark) .9f else .85f

/** Light behind glass: four soft lights in the design's hues at the ground's own brightness (HCT tone). */
internal fun DrawScope.drawGlassField(bg:Color,primary:Color,secondary:Color,dark:Boolean)=drawGlassField(GlassField.LIGHTS,bg,primary,secondary,dark)

/** Build 135 · what lies behind a glass design: soft lights, or one motif of its own. */
internal fun DrawScope.drawGlassField(field:GlassField,bg:Color,primary:Color,secondary:Color,dark:Boolean,drift:Float=0f) {
    when(field) {
        GlassField.ORBS,GlassField.RIBBONS,GlassField.SHARDS->{drawSatinScene(field,bg,primary,secondary,dark,drift);return}
        GlassField.TRAILS,GlassField.TUNNEL,GlassField.BEAMS->{drawTrailScene(field,bg,primary,secondary,dark,drift);return}
        else->Unit
    }
    // Build 141: the lights behind the older glass follow the pages too, a little (parallax), the motif a little more.
    translate(-drift*size.width*.04f,0f) {
        when(field) {
            GlassField.AURORA->{drawLights(bg,primary,secondary,dark,.55f);translate(-drift*size.width*.03f,0f) {drawAuroraCurtains(bg,primary,secondary,dark)}}
            GlassField.PRISM->{drawLights(bg,primary,secondary,dark,.6f);translate(-drift*size.width*.03f,0f) {drawPrismBeams(bg,dark)}}
            GlassField.PLUMAGE->{drawLights(bg,primary,secondary,dark,.5f);translate(-drift*size.width*.03f,0f) {drawPeacockEye(bg,primary,secondary,dark)}}
            GlassField.SKY->drawAeroSky(bg,primary,secondary)
            else->drawLights(bg,primary,secondary,dark,1f)
        }
    }
}

private fun DrawScope.drawLights(bg:Color,primary:Color,secondary:Color,dark:Boolean,share:Float) {
    val w=size.width;val h=size.height;val m=maxOf(w,h)
    val colors=glassFieldColors(bg,primary,secondary,dark)
    val places=listOf(Offset(w*.05f,h*.1f) to m*.72f,Offset(w*1.02f,h*.42f) to m*.66f,Offset(w*.18f,h*.86f) to m*.7f,Offset(w*.88f,h*1.04f) to m*.5f)
    val strength=glassFieldStrength(dark)*share
    colors.zip(places).forEach {(color,place)->
        val (c,r)=place
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha=strength),color.copy(alpha=strength*.45f),Color.Transparent),c,r),r,c)
    }
}


/** Build 135 · the light behind a glass design. Build 140: ORBS, RIBBONS and SHARDS stand behind "Mattglas". */
enum class GlassField { LIGHTS, AURORA, PRISM, PLUMAGE, SKY, ORBS, RIBBONS, SHARDS, TRAILS, TUNNEL, BEAMS;
    /** Build 141: every glass backdrop follows the pages while they are swiped (parallax). */
    val drifts get()=true
    /** Build 141 · "Lichtspuren": light behind the glass; the cards carry a coloured edge of light. */
    val lit get()=this==TRAILS || this==TUNNEL || this==BEAMS
}

/** Each member of "Glas & Licht" lies in front of a light of its own; other glass designs keep the soft lights. */
val AppTheme.glassField:GlassField get()=when(this) {
    AppTheme.AURORA_VEIL->GlassField.AURORA
    AppTheme.PRISM_STUDIO->GlassField.PRISM
    AppTheme.PEACOCK->GlassField.PLUMAGE
    AppTheme.AERO_SKY->GlassField.SKY
    AppTheme.SATIN_DAWN,AppTheme.SATIN_NIGHT->GlassField.ORBS
    AppTheme.SATIN_MEADOW,AppTheme.SATIN_EMBER->GlassField.RIBBONS
    AppTheme.SATIN_GLACIER,AppTheme.SATIN_ABYSS,AppTheme.NOCTURNE_MIRROR,AppTheme.FACET_RUBY,AppTheme.FACET_OBSIDIAN,AppTheme.FACET_CITRINE->GlassField.SHARDS
    AppTheme.FACET_SAPPHIRE->GlassField.PRISM
    AppTheme.FACET_POLAR->GlassField.AURORA
    AppTheme.FACET_ROSEQUARTZ->GlassField.ORBS
    AppTheme.FACET_JADE->GlassField.BEAMS
    AppTheme.TRAIL_NIGHT,AppTheme.TRAIL_MORNING->GlassField.TRAILS
    AppTheme.TRAIL_TUNNEL,AppTheme.TRAIL_HALL->GlassField.TUNNEL
    AppTheme.TRAIL_STAGE,AppTheme.TRAIL_SUN->GlassField.BEAMS
    else->GlassField.LIGHTS
}

private fun hct(c:Color)=dev.ambivalenton.openv.color.utilities.Hct.fromInt(c.toArgb())
private fun hctColor(hue:Double,chroma:Double,tone:Double)=Color(dev.ambivalenton.openv.color.utilities.Hct.from(((hue%360)+360)%360,chroma,tone).toInt())

/** Curtains of light hanging from the top, waving, fading downwards: green, teal and violet. */
private fun DrawScope.drawAuroraCurtains(bg:Color,primary:Color,secondary:Color,dark:Boolean) {
    val w=size.width;val h=size.height
    val ground=hct(bg).tone
    val tone=if(dark) (ground+30).coerceIn(34.0,52.0) else (ground-18).coerceIn(66.0,82.0)
    val hues=listOf(hct(primary).hue,(hct(primary).hue+hct(secondary).hue)/2,hct(secondary).hue)
    hues.forEachIndexed {i,hue->
        val c=hctColor(hue,52.0,tone)
        val x0=w*(-.05f+.36f*i);val bw=w*(.26f+.04f*i);val drop=h*(.5f+.08f*i);val sway=w*(.12f-.07f*i)
        val curtain=Path().apply {
            moveTo(x0,-h*.02f)
            cubicTo(x0+sway,drop*.35f,x0-sway,drop*.7f,x0+sway*.6f,drop)
            lineTo(x0+bw+sway*.6f,drop*.92f)
            cubicTo(x0+bw-sway,drop*.62f,x0+bw+sway,drop*.3f,x0+bw,-h*.02f)
            close()
        }
        drawPath(curtain,Brush.verticalGradient(listOf(c.copy(alpha=0f),c.copy(alpha=if(dark).62f else .42f),c.copy(alpha=0f)),0f,drop))
    }
}

/** Light split by a prism: three slanting bands, each running through the spectrum, fading out. */
private fun DrawScope.drawPrismBeams(bg:Color,dark:Boolean) {
    val w=size.width;val h=size.height
    val tone=if(dark) 40.0 else (hct(bg).tone-14).coerceIn(70.0,84.0)
    val spectrum=listOf(15.0,55.0,95.0,145.0,220.0,285.0).map {hctColor(it,46.0,tone)}
    listOf(Triple(-.1f,.0f,.22f),Triple(.25f,.18f,.16f),Triple(.55f,.46f,.12f)).forEach {(start,top,width)->
        val bw=w*width
        val beam=Path().apply {
            moveTo(w*start,h*top);lineTo(w*start+bw,h*top)
            lineTo(w*start+bw+w*.9f,h*top+h*.9f);lineTo(w*start+w*.9f,h*top+h*.9f);close()
        }
        val a=Offset(w*start,h*top);val b=Offset(w*start+bw,h*top)
        drawPath(beam,Brush.linearGradient(spectrum.map {it.copy(alpha=if(dark).34f else .30f)},a,b,TileMode.Clamp))
        // The beam fades along its way.
        drawPath(beam,Brush.linearGradient(listOf(Color.Transparent,bg.copy(alpha=.9f)),a,Offset(a.x+w*.9f,a.y+h*.9f)))
    }
}

/** A peacock's eye low on the right: rings of teal, gold and sapphire around a dark core, with fine barbs. */
private fun DrawScope.drawPeacockEye(bg:Color,primary:Color,secondary:Color,dark:Boolean) {
    val w=size.width;val h=size.height;val r=minOf(w,h)*.5f
    val ground=hct(bg).tone
    val teal=hctColor(hct(primary).hue,48.0,(ground+30).coerceIn(30.0,50.0))
    val gold=hctColor(hct(secondary).hue,50.0,(ground+40).coerceIn(40.0,60.0))
    val sapphire=hctColor(255.0,50.0,(ground+14).coerceIn(18.0,32.0))
    val green=hctColor(150.0,40.0,(ground+22).coerceIn(24.0,40.0))
    fun eye(c:Offset,s:Float,alpha:Float) {
        // Barbs: fine lines fanning out from the eye.
        val barb=teal.copy(alpha=.10f*alpha)
        for(i in 0 until 48) {
            val a=(i/48f)*2*Math.PI.toFloat()
            drawLine(barb,c+Offset(kotlin.math.cos(a),kotlin.math.sin(a))*(r*s*.55f),c+Offset(kotlin.math.cos(a),kotlin.math.sin(a))*(r*s*1.7f),1.dp.toPx())
        }
        listOf(green to 1f,gold to .74f,teal to .58f,sapphire to .42f,Color.Black to .2f).forEach {(col,k)->
            val rr=r*s*k
            drawOval(Brush.radialGradient(listOf(col.copy(alpha=.75f*alpha),col.copy(alpha=.5f*alpha),col.copy(alpha=0f)),c,rr*1.1f),
                Offset(c.x-rr,c.y-rr*1.25f),androidx.compose.ui.geometry.Size(rr*2,rr*2.5f))
        }
    }
    eye(Offset(w*.82f,h*.74f),1f,1f)
    eye(Offset(w*.06f,h*.1f),.55f,.7f)
}

/** A bright sky over a green hill, a sun glow and a few water bubbles: the optimism of the late 2000s. */
private fun DrawScope.drawAeroSky(bg:Color,primary:Color,secondary:Color) {
    val w=size.width;val h=size.height
    val sky=hctColor(hct(primary).hue,40.0,72.0);val haze=hctColor(hct(primary).hue,18.0,93.0)
    drawRect(Brush.verticalGradient(listOf(sky,haze,bg),0f,h*.8f))
    // The sun, top right.
    val sun=Offset(w*.86f,h*.08f)
    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha=.95f),Color.White.copy(alpha=.35f),Color.Transparent),sun,minOf(w,h)*.45f),minOf(w,h)*.45f,sun)
    // A soft sweep of light.
    val sweep=Path().apply {moveTo(0f,h*.42f);cubicTo(w*.35f,h*.3f,w*.65f,h*.5f,w,h*.36f);lineTo(w,h*.4f);cubicTo(w*.65f,h*.55f,w*.35f,h*.35f,0f,h*.47f);close()}
    drawPath(sweep,Color.White.copy(alpha=.45f))
    // Two green hills.
    val grassLight=hctColor(hct(secondary).hue,52.0,74.0);val grassDeep=hctColor(hct(secondary).hue,56.0,62.0)
    val back=Path().apply {moveTo(0f,h*.86f);cubicTo(w*.3f,h*.76f,w*.6f,h*.8f,w,h*.74f);lineTo(w,h);lineTo(0f,h);close()}
    drawPath(back,Brush.verticalGradient(listOf(grassLight.copy(alpha=.7f),grassDeep.copy(alpha=.7f)),h*.74f,h))
    val front=Path().apply {moveTo(0f,h*.93f);cubicTo(w*.4f,h*.84f,w*.75f,h*.9f,w,h*.86f);lineTo(w,h);lineTo(0f,h);close()}
    drawPath(front,Brush.verticalGradient(listOf(grassLight,grassDeep),h*.84f,h))
    // Bubbles: a clear rim and a small highlight.
    listOf(Triple(.12f,.3f,.05f),Triple(.22f,.22f,.025f),Triple(.78f,.5f,.04f),Triple(.68f,.6f,.02f),Triple(.4f,.66f,.03f)).forEach {(x,y,s)->
        val c=Offset(w*x,h*y);val r=minOf(w,h)*s*1.6f
        drawCircle(Color.White.copy(alpha=.16f),r,c)
        drawCircle(Color.White.copy(alpha=.75f),r,c,style=Stroke(1.dp.toPx()))
        drawCircle(Color.White.copy(alpha=.9f),r*.22f,c+Offset(-r*.38f,-r*.38f))
    }
}

/** Build 135 · the frame metal of an ornate design: its gold (or silver), else the accent. */
fun ornateMetal(primary:Color,secondary:Color):Color {
    fun metal(c:Color):Boolean {val t=hct(c);return (t.hue in 55.0..105.0 && t.chroma>=14) || t.chroma<18}
    return when {metal(primary)->primary;metal(secondary)->secondary;else->primary}
}

/** Gilding: the metal lit top left, darker in the folds and catching the light again. */
fun ornateGilt(metal:Color):Brush=Brush.linearGradient(listOf(lerp(metal,Color.White,.55f),metal,lerp(metal,Color.Black,.32f),lerp(metal,Color.White,.35f),metal))

/** An inner hairline frame in the metal, flourished corners and a small diamond at the top. */
private fun DrawScope.drawOrnateFrame(shape:Shape,ink:LanguageInk,w:Float,h:Float) {
    val metal=ornateMetal(ink.primary,ink.secondary)
    val i=4.5.dp.toPx()
    if(w<=i*6 || h<=i*5) return
    val inner=shape.createOutline(Size(w-2*i,h-2*i),layoutDirection,this)
    translate(i,i) {drawOutline(inner,metal.copy(alpha=if(ink.dark).55f else .6f),style=Stroke(.8.dp.toPx()))}
    if(ink.quiet || w<72.dp.toPx() || h<44.dp.toPx()) return
    val stroke=Stroke(1.dp.toPx(),cap=StrokeCap.Round)
    val l=minOf(11.dp.toPx(),h*.22f);val a=metal.copy(alpha=.85f)
    // A scroll in the top-left corner, mirrored into the other three.
    fun scroll() {
        val o=Offset(i+3.dp.toPx(),i+3.dp.toPx())
        drawPath(Path().apply {
            moveTo(o.x,o.y+l);quadraticTo(o.x,o.y,o.x+l,o.y)
            moveTo(o.x+l*.5f,o.y+l*.5f);quadraticTo(o.x+l*.15f,o.y+l*.85f,o.x+l*.02f,o.y+l*1.25f)
            moveTo(o.x+l*.5f,o.y+l*.5f);quadraticTo(o.x+l*.85f,o.y+l*.15f,o.x+l*1.25f,o.y+l*.02f)
        },a,style=stroke)
        drawCircle(a,1.4.dp.toPx(),Offset(o.x+l*.5f,o.y+l*.5f))
    }
    scroll()
    scale(-1f,1f,Offset(w/2,h/2)) {scroll()}
    scale(1f,-1f,Offset(w/2,h/2)) {scroll()}
    scale(-1f,-1f,Offset(w/2,h/2)) {scroll()}
    if(w>160.dp.toPx()) {
        val d=2.6.dp.toPx();val c=Offset(w/2,i)
        drawPath(Path().apply {moveTo(c.x,c.y-d);lineTo(c.x+d,c.y);lineTo(c.x,c.y+d);lineTo(c.x-d,c.y);close()},metal)
    }
}

/** One faint rosette low on the right: petals, rings and a centre in the frame metal. */
private fun DrawScope.drawMedallion(metal:Color,dark:Boolean) {
    val w=size.width;val h=size.height;val r=minOf(w,h)*.4f;val c=Offset(w*.84f,h*.78f)
    val ink=metal.copy(alpha=if(dark).10f else .09f);val line=Stroke(1.2.dp.toPx())
    for(k in 0 until 16) rotate(k*22.5f,c) {
        drawOval(ink,Offset(c.x-r*.09f,c.y-r*.92f),Size(r*.18f,r*.5f),style=line)
    }
    for(k in 0 until 8) rotate(k*45f+11.25f,c) {
        drawOval(ink,Offset(c.x-r*.06f,c.y-r*.5f),Size(r*.12f,r*.3f),style=line)
    }
    listOf(1f,.62f,.36f).forEach {drawCircle(ink,r*it,c,style=line)}
    drawCircle(ink,r*.08f,c)
}

/** Bauhaus: a red circle, a blue square and a yellow triangle, large and faint. */
private fun DrawScope.drawBauhausShapes(bg:Color,primary:Color,secondary:Color,dark:Boolean) {
    val w=size.width;val h=size.height;val m=minOf(w,h)
    val a=if(dark).16f else .12f
    drawCircle(primary.copy(alpha=a),m*.3f,Offset(w*.86f,h*.16f))
    drawRect(secondary.copy(alpha=a*.9f),Offset(-m*.08f,h*.62f),Size(m*.42f,m*.42f))
    val yellow=hctColor(90.0,70.0,if(dark) 70.0 else 82.0).copy(alpha=a*1.5f)
    drawPath(Path().apply {moveTo(w*.62f,h*.98f);lineTo(w*.92f,h*.98f);lineTo(w*.77f,h*.98f-m*.3f);close()},yellow)
}

/*
 * Build 140 · the scenes behind "Mattglas". Large clear-cut shapes in the design's colours – the frosted panes in front
 * blur them into soft glowing colour, so the blur is what one sees. Their tone stays close to the ground's (HCT), so
 * text lying directly on the backdrop keeps its contrast. [drift] is the pages' position followed by a soft spring:
 * the shapes slide at different depths (parallax), the ribbons sway and the shards turn a little – only while the pages
 * move, never on their own.
 */
internal fun satinColors(bg:Color,primary:Color,secondary:Color,dark:Boolean):List<Color> {
    val ground=hct(bg);val a=hct(primary);val b=hct(secondary)
    // Dark grounds: lit shapes (glowing, not muddy) that light text still reads on; light grounds: soft pastel shapes.
    val tone=if(dark) (ground.tone+30).coerceIn(32.0,43.0) else (ground.tone-14).coerceIn(74.0,88.0)
    fun shape(hue:Double,chroma:Double,lift:Double=0.0)=Color(dev.ambivalenton.openv.color.utilities.Hct.from((hue+360)%360,
        chroma.coerceIn(40.0,if(dark) 80.0 else 64.0),(tone+lift).coerceIn(18.0,92.0)).toInt())
    val mid=((a.hue+b.hue)/2+if(kotlin.math.abs(a.hue-b.hue)>180) 180 else 0)%360
    // The accent, the second colour, the hue between them and two neighbours of the accent: one family, no stray hue.
    return listOf(shape(a.hue,a.chroma*1.15),shape(b.hue,b.chroma*1.1,if(dark) 2.0 else -3.0),shape(mid,(a.chroma+b.chroma)/2),
        shape(a.hue-28,a.chroma,if(dark) -3.0 else 3.0),shape(a.hue-50,a.chroma*.95))
}

private fun DrawScope.drawSatinScene(field:GlassField,bg:Color,primary:Color,secondary:Color,dark:Boolean,drift:Float) {
    val w=size.width;val h=size.height;val u=minOf(w,h)
    val colors=satinColors(bg,primary,secondary,dark)
    // The pages run from left to right; the shapes behind slide the other way, the near ones further.
    fun slide(depth:Float)=-drift*w*.13f*depth
    // A faint wash between the shapes, so the gaps are not flat.
    drawRect(Brush.linearGradient(listOf(lerp(bg,colors[1],.10f),bg,lerp(bg,colors[0],.10f)),Offset.Zero,Offset(w,h)))
    // A little body for every shape: lighter towards the light (top left), its own colour towards the edge.
    fun body(c:Color,center:Offset,r:Float)=Brush.radialGradient(listOf(lerp(c,if(dark) Color.White else Color.White,if(dark) .10f else .22f),c),
        center+Offset(-r*.35f,-r*.4f),r*1.5f)
    when(field) {
        GlassField.ORBS->{
            data class Orb(val x:Float,val y:Float,val r:Float,val depth:Float,val color:Int)
            listOf(Orb(.14f,.13f,.42f,.35f,0),Orb(1.02f,.30f,.38f,.75f,1),Orb(.30f,.55f,.30f,.55f,2),Orb(1.18f,.66f,.36f,.95f,3),
                Orb(.08f,.86f,.40f,.45f,4),Orb(.74f,.96f,.30f,.8f,0)).forEach {o->
                val c=Offset(w*o.x+slide(o.depth),h*o.y+kotlin.math.sin(drift*1.6f+o.x*3f)*u*.025f*o.depth);val r=u*o.r
                drawCircle(body(colors[o.color],c,r),r,c)
            }
        }
        GlassField.RIBBONS->{
            for(i in 0 until 4) {
                val depth=.4f+i*.18f
                val y=h*(.16f+i*.25f);val band=u*(.30f-i*.02f)
                val sway=kotlin.math.sin(drift*1.4f+i*1.1f)*u*.08f
                val x0=slide(depth)-w*.2f;val x1=w*1.6f+slide(depth)
                val path=Path().apply {
                    moveTo(x0,y)
                    cubicTo(x0+(x1-x0)*.3f,y-u*.32f+sway,x0+(x1-x0)*.62f,y+u*.30f-sway,x1,y-u*.05f)
                    lineTo(x1,y-u*.05f+band)
                    cubicTo(x0+(x1-x0)*.62f,y+u*.30f-sway+band*.8f,x0+(x1-x0)*.3f,y-u*.32f+sway+band*1.15f,x0,y+band)
                    close()
                }
                val a=colors[i%colors.size];val b=colors[(i+2)%colors.size]
                // Slightly translucent: where two ribbons cross, their colours mix.
                drawPath(path,Brush.linearGradient(listOf(a,lerp(a,b,.5f),b),Offset(x0,y),Offset(x1,y+band)),alpha=.9f)
            }
        }
        GlassField.SHARDS->{
            data class Shard(val x:Float,val y:Float,val s:Float,val turn:Float,val depth:Float,val color:Int)
            listOf(Shard(.10f,.10f,.58f,18f,.4f,0),Shard(.95f,.32f,.52f,-24f,.75f,1),Shard(.35f,.52f,.40f,38f,.55f,2),
                Shard(1.15f,.70f,.50f,12f,.9f,3),Shard(.05f,.84f,.56f,-30f,.5f,4),Shard(.70f,1.02f,.44f,26f,.8f,0)).forEach {d->
                val c=Offset(w*d.x+slide(d.depth),h*d.y);val side=u*d.s
                rotate(d.turn+drift*7f*d.depth,c) {
                    val rect=Rect(c.x-side/2,c.y-side/2,c.x+side/2,c.y+side/2)
                    drawRoundRect(body(colors[d.color],c,side*.6f),rect.topLeft,rect.size,CornerRadius(side*.16f))
                }
            }
        }
        else->Unit
    }
}

/*
 * Build 141 · the scenes behind "Lichtspuren": long exposures. Where "Mattglas" shows filled shapes, these are made of
 * light – thin bright cores in soft glows – that the frosted panes turn into luminous bands. [drift] (the pages'
 * position, read while drawing) moves them only while the pages are swiped: the trails slide past at different depths,
 * the tunnel lamps run outwards as if driving through it, the beams swing like searchlights.
 */
internal fun trailColors(bg:Color,primary:Color,secondary:Color,dark:Boolean):List<Color> {
    val a=hct(primary);val b=hct(secondary)
    // Lights on a dark ground are bright; on a light ground they are deep and saturated, thin enough to read beside.
    val tone=if(dark) 74.0 else 52.0
    fun light(hue:Double,chroma:Double,lift:Double=0.0)=Color(dev.ambivalenton.openv.color.utilities.Hct.from((hue+360)%360,
        chroma.coerceIn(48.0,90.0),(tone+lift).coerceIn(30.0,92.0)).toInt())
    return listOf(light(a.hue,a.chroma*1.2),light(b.hue,b.chroma*1.2,if(dark) 6.0 else -4.0),light((a.hue+b.hue)/2+if(kotlin.math.abs(a.hue-b.hue)>180) 180.0 else 0.0,
        (a.chroma+b.chroma)/2),light(a.hue-24,a.chroma,if(dark) -8.0 else 4.0))
}

/** One line of light: a wide faint glow, a brighter halo, the coloured core and (on dark grounds) a white-hot centre. */
private fun DrawScope.drawLightLine(path:Path,color:Color,core:Float,dark:Boolean,brush:Brush?=null) {
    val glowAlpha=if(dark) 1f else .7f
    drawPath(path,color.copy(alpha=.07f*glowAlpha),style=Stroke(core*9f,cap=StrokeCap.Round,join=StrokeJoin.Round))
    drawPath(path,color.copy(alpha=.16f*glowAlpha),style=Stroke(core*4.2f,cap=StrokeCap.Round,join=StrokeJoin.Round))
    if(brush!=null) drawPath(path,brush,style=Stroke(core,cap=StrokeCap.Round,join=StrokeJoin.Round))
    else drawPath(path,color.copy(alpha=.95f),style=Stroke(core,cap=StrokeCap.Round,join=StrokeJoin.Round))
    if(dark) drawPath(path,Color.White.copy(alpha=.55f),style=Stroke(core*.34f,cap=StrokeCap.Round,join=StrokeJoin.Round))
}

private fun DrawScope.drawTrailScene(field:GlassField,bg:Color,primary:Color,secondary:Color,dark:Boolean,drift:Float) {
    val w=size.width;val h=size.height;val u=minOf(w,h)
    val colors=trailColors(bg,primary,secondary,dark)
    // A faint sky of the lights' colour, darker (or lighter) towards the edges.
    drawRect(Brush.radialGradient(listOf(lerp(bg,colors[0],if(dark) .10f else .06f),bg),Offset(w*.6f,h*.45f),maxOf(w,h)*.8f))
    when(field) {
        GlassField.TRAILS->{
            // Two bundles of lanes: one sweeping up from the lower left, one gliding down from the upper left.
            data class Bundle(val y0:Float,val y1:Float,val bend:Float,val lanes:Int,val color:Int,val depth:Float)
            listOf(Bundle(.92f,.30f,-.18f,4,0,.9f),Bundle(.18f,.62f,.14f,3,1,.6f),Bundle(.55f,.78f,-.08f,3,2,.4f)).forEach {b->
                val shift=-drift*w*.16f*b.depth
                for(lane in 0 until b.lanes) {
                    val gap=u*.035f*(1f+lane*.15f)
                    val y0=h*b.y0+lane*gap;val y1=h*b.y1+lane*gap*.55f
                    val path=Path().apply {
                        moveTo(-w*.3f+shift,y0)
                        cubicTo(w*.25f+shift,y0+h*b.bend,w*.7f+shift,y1-h*b.bend*.6f,w*1.3f+shift,y1)
                    }
                    val c=colors[(b.color+lane)%colors.size]
                    drawLightLine(path,c,u*(.006f+.002f*(lane%2)),dark,Brush.horizontalGradient(listOf(c.copy(alpha=.15f),c,c.copy(alpha=.85f)),-w*.3f+shift,w*1.3f+shift))
                }
            }
        }
        GlassField.TUNNEL->{
            // Lamps along lines that run out of one point: closer together far away, they race outwards as the pages move.
            val vp=Offset(w*.5f,h*.40f)
            val rays=14
            val reach=maxOf(w,h)*1.25f
            for(i in 0 until rays) {
                val angle=(i.toFloat()/rays)*2f*kotlin.math.PI.toFloat()+.12f
                val dir=Offset(kotlin.math.cos(angle),kotlin.math.sin(angle))
                val c=colors[i%colors.size]
                // A faint guiding line (the tunnel's ribs, or the hall's struts on a light ground).
                drawLine(c.copy(alpha=if(dark) .10f else .16f),vp+dir*(u*.06f),vp+dir*reach,u*.004f)
                val phase=((drift*.9f+i*.137f)%1f+1f)%1f
                for(k in 0 until 9) {
                    val t=((k+phase)/9f)
                    val near=t*t
                    val start=vp+dir*(u*.08f+reach*near)
                    val length=u*(.012f+.09f*near)
                    val lamp=Path().apply {moveTo(start.x,start.y);val e=start+dir*length;lineTo(e.x,e.y)}
                    drawLightLine(lamp,c,u*(.003f+.009f*near),dark)
                }
            }
            // The bright mouth of the tunnel (or the hall's skylight).
            drawCircle(Brush.radialGradient(listOf(colors[1].copy(alpha=if(dark) .35f else .25f),Color.Transparent),vp,u*.32f),u*.32f,vp)
        }
        GlassField.BEAMS->{
            // Cones of light from beyond the edges; they swing a little with the pages.
            data class Beam(val x:Float,val y:Float,val angle:Float,val spread:Float,val length:Float,val color:Int,val depth:Float)
            listOf(Beam(-.05f,1.05f,-58f,16f,1.5f,0,.8f),Beam(1.05f,1.02f,-122f,14f,1.45f,1,.6f),Beam(.5f,-.08f,90f,20f,1.2f,2,.4f),
                Beam(-.08f,.2f,12f,11f,1.3f,3,.9f),Beam(1.08f,.45f,195f,12f,1.25f,0,.5f)).forEach {b->
                val origin=Offset(w*b.x,h*b.y)
                val turn=b.angle+drift*6f*b.depth
                val len=maxOf(w,h)*b.length
                fun point(deg:Float)=origin+Offset(kotlin.math.cos(Math.toRadians(deg.toDouble()).toFloat()),kotlin.math.sin(Math.toRadians(deg.toDouble()).toFloat()))*len
                val left=point(turn-b.spread/2);val right=point(turn+b.spread/2);val tip=point(turn)
                val cone=Path().apply {moveTo(origin.x,origin.y);lineTo(left.x,left.y);lineTo(right.x,right.y);close()}
                val c=colors[b.color]
                drawPath(cone,Brush.linearGradient(listOf(c.copy(alpha=if(dark) .55f else .42f),c.copy(alpha=if(dark) .16f else .12f),Color.Transparent),origin,tip))
                // The bright axis of the beam.
                val axis=Path().apply {moveTo(origin.x,origin.y);lineTo(tip.x,tip.y)}
                drawPath(axis,Brush.linearGradient(listOf(c.copy(alpha=.8f),Color.Transparent),origin,origin+(tip-origin)*.6f),style=Stroke(u*.006f,cap=StrokeCap.Round))
            }
        }
        else->Unit
    }
}

/*
 * Build 142 · the designs' own grounds: nothing but colour and gradients. Every motif the designs used to carry
 * (textures, shapes, scenes, wallpapers) is a choice under "Hintergrund" now (ThemeMotifs.kt). A ground gives each
 * design depth without a picture: a faint light from the top left and the design's colour gathering at the bottom
 * right; glass lies over soft lights in its family's colours (they move a little with the pages), tinted and glowing
 * designs keep their gradients.
 */
internal fun DrawScope.drawThemeGround(theme:AppTheme?,bg:Color,primary:Color,secondary:Color,drift:Float=0f) {
    val w=size.width;val h=size.height
    if(w<=0f || h<=0f) return
    val dark=bg.luminance()<.3f
    drawRect(Brush.linearGradient(listOf(lerp(bg,if(dark) primary else Color.White,if(dark) .045f else .3f),bg,
        lerp(bg,secondary,if(dark) .07f else .06f)),Offset.Zero,Offset(w*.7f,h)))
    if(theme==null) return
    if(theme.language==DesignLanguage.GLASS) {
        val field=theme.glassField
        translate(-drift*w*.04f,0f) {
            when {
                field==GlassField.ORBS || field==GlassField.RIBBONS || field==GlassField.SHARDS->drawSoftLights(satinColors(bg,primary,secondary,dark),if(dark) .75f else .8f)
                field.lit->drawSoftLights(trailColors(bg,primary,secondary,dark),if(dark) .32f else .26f)
                else->drawLights(bg,primary,secondary,dark,1f)
            }
        }
        return
    }
    when(theme.backdrop ?: theme.language.spec.backdrop) {
        LanguageBackdrop.TINT->drawRect(Brush.verticalGradient(listOf(Color.Transparent,lerp(bg,secondary,if(dark).06f else .05f))))
        LanguageBackdrop.GLOW,LanguageBackdrop.AURORA->{
            val r1=maxOf(w,h)*.62f;val c1=Offset(w*.08f,h*.12f)
            drawCircle(Brush.radialGradient(listOf(primary.copy(alpha=if(dark).20f else .16f),Color.Transparent),c1,r1),r1,c1)
            val r2=maxOf(w,h)*.7f;val c2=Offset(w*.98f,h*.78f)
            drawCircle(Brush.radialGradient(listOf(secondary.copy(alpha=if(dark).18f else .15f),Color.Transparent),c2,r2),r2,c2)
        }
        else->Unit
    }
}

/** Four soft lights in [colors] (glass grounds). */
private fun DrawScope.drawSoftLights(colors:List<Color>,strength:Float) {
    val w=size.width;val h=size.height;val m=maxOf(w,h)
    val places=listOf(Offset(w*.05f,h*.1f) to m*.7f,Offset(w*1.02f,h*.42f) to m*.62f,Offset(w*.18f,h*.86f) to m*.66f,Offset(w*.88f,h*1.04f) to m*.5f)
    colors.take(4).zip(places).forEach {(color,place)->
        val (c,r)=place
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha=strength),color.copy(alpha=strength*.42f),Color.Transparent),c,r),r,c)
    }
}
