// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import android.graphics.Paint
import android.graphics.Path as NativePath
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.ColorUtils
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.color.utilities.Hct
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.appCorner
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*
import kotlin.random.Random

/** Coordinates of the actual pressed FAB, across both hosted and native windows. */
@Stable class PaletteMorphOrigin { var screenBounds:Rect? by mutableStateOf(null) }
/** Retain the paint hue, selecting the closest darker/lighter HCT tone that meets text contrast. */
internal fun paletteLabelColor(color:Int):Int {
    val opaque=color or 0xff000000.toInt();val source=Hct.fromInt(opaque)
    return (1..99).map{Hct.from(source.hue,source.chroma,it.toDouble()).toInt()}
        .filter{ColorUtils.calculateContrast(it,opaque)>=4.5}
        .minByOrNull{abs(Hct.fromInt(it).tone-source.tone)}
        ?:if(ColorUtils.calculateContrast(-1,opaque)>=4.5)-1 else 0xff000000.toInt()
}
private fun interpolate(a:Float,b:Float,t:Float)=a+(b-a)*t
private fun interpolate(a:Rect,b:Rect,t:Float)=Rect(interpolate(a.left,b.left,t),interpolate(a.top,b.top,t),interpolate(a.right,b.right,t),interpolate(a.bottom,b.bottom,t))
@Composable internal fun MixingPaletteOverlay(title:String,fields:List<PaletteField>,values:Map<String,Long>,origin:PaletteMorphOrigin?,
    onEdit:(String)->Unit,onReset:()->Unit,onDismiss:()->Unit,closeRequested:Boolean=false,
    /** Build 139: the "Überall" well – these colours for the other designs too (absent: no such well). */
    onSpread:(()->Unit)?=null) {
    // Build 108: the palette springs out of the button – its width a little ahead of its height, so it
    // swells like a drop – and settles with a soft overshoot; the wells pop in one after another.
    // Closing gathers the wells first and draws the palette back without bouncing.
    val spreadWell=onSpread!=null
    val count=fields.size+1+(if(spreadWell)1 else 0)
    val grow=remember{Animatable(0f)};val rise=remember{Animatable(0f)}
    val pops=remember(count){List(count){Animatable(0f)}}
    var closing by remember{mutableStateOf(false)}
    val finish by rememberUpdatedState(onDismiss)
    val calm=LocalAppSettings.current.reduceMotion||!ValueAnimator.areAnimatorsEnabled()
    LaunchedEffect(closeRequested){if(closeRequested)closing=true}
    LaunchedEffect(closing,calm){
        if(!closing){
            launch{grow.animateTo(1f,if(calm)snap()else spring(PALETTE_GROW_DAMPING,PALETTE_GROW_STIFFNESS))}
            launch{rise.animateTo(1f,if(calm)snap()else spring(PALETTE_RISE_DAMPING,PALETTE_RISE_STIFFNESS))}
            pops.forEachIndexed{i,pop->launch{if(!calm)delay(PALETTE_WELL_DELAY+i*PALETTE_WELL_STAGGER);pop.animateTo(1f,if(calm)snap()else spring(PALETTE_WELL_DAMPING,PALETTE_WELL_STIFFNESS))}}
        }else{
            coroutineScope{
                pops.asReversed().forEachIndexed{i,pop->launch{if(!calm)delay(i*12L);pop.animateTo(0f,if(calm)snap()else spring(1f,1100f,.01f))}}
                launch{if(!calm)delay(50);grow.animateTo(0f,if(calm)snap()else spring(1f,PALETTE_CLOSE_STIFFNESS,.004f))}
                launch{if(!calm)delay(50);rise.animateTo(0f,if(calm)snap()else spring(1f,PALETTE_CLOSE_STIFFNESS*.85f,.004f))}
            }
            finish()
        }
    }
    val requestClose={closing=true}
    AppDialog(requestClose,DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false),onTabDismiss={finish()},behindNavigation=true,drawScrim=false){
        ReleaseDialogWindowOnDispose(ownsScrim=true)
        val view=LocalView.current;val density=LocalDensity.current;val scheme=MaterialTheme.colorScheme
        var screenOffset by remember{mutableStateOf(Offset.Zero)}
        val seed=remember(fields.map{it.key}){Random.nextInt()}
        val labelColors=remember(values){values.mapValues{paletteLabelColor(it.value.toInt())}}
        val defaults=remember(fields){fields.map{it.default.toInt()}.distinct().let{if(it.size==1)it+it else it}}
        val swirl=remember(defaults){paletteSwirl(defaults)}
        val resetLabel=tr("Farben zurücksetzen")
        val spreadLabel=tr("Überall")
        val spreadDescription=tr("Diese Farben überall verwenden")
        // Build 139: the "Überall" well shimmers in the palette's own colours, ringed by small rays.
        val spreadColors=remember(values){values.values.map{it.toInt()}.distinct().ifEmpty{listOf(defaults.first())}}
        val spreadInk=remember(spreadColors){paletteLabelColor(spreadColors.maxByOrNull{Hct.fromInt(it).chroma}?:spreadColors.first())}
        // Build 140: the "Überall" jewel turns its colours slowly and breathes a soft halo (still in calm mode).
        val motion=rememberInfiniteTransition(label="palette-spread")
        val shimmer=if(calm||!spreadWell)remember{mutableFloatStateOf(0f)}else motion.animateFloat(0f,360f,infiniteRepeatable(tween(calmDurationMillis(14_000),easing=LinearEasing)),label="spread-turn")
        val breath=if(calm||!spreadWell)remember{mutableFloatStateOf(.5f)}else motion.animateFloat(0f,1f,infiniteRepeatable(tween(calmDurationMillis(2_600),easing=FastOutSlowInEasing),RepeatMode.Reverse),label="spread-breath")
        val tapScope=rememberCoroutineScope()
        val type=MaterialTheme.typography.labelMedium
        val face=LocalFontFamilyResolver.current.resolve(type.fontFamily,type.fontWeight?:FontWeight.Medium,FontStyle.Normal,FontSynthesis.All).value as Typeface
        val labelSize=with(density){type.fontSize.toPx()}
        BoxWithConstraints(Modifier.fillMaxSize().testTag("design-palette-dialog").onGloballyPositioned{coordinates->
            val screen=IntArray(2);val window=IntArray(2);view.getLocationOnScreen(screen);view.getLocationInWindow(window)
            screenOffset=coordinates.boundsInWindow().topLeft+Offset((screen[0]-window[0]).toFloat(),(screen[1]-window[1]).toFloat())
        }.semantics{paneTitle=title;stateDescription=if(closing)tr("Palette wird geschlossen")else tr("Mischpalette");dismiss{requestClose();true}}){
            val totalW=with(density){maxWidth.toPx()};val totalH=with(density){maxHeight.toPx()}
            val clearance=with(density){LocalNavigationClearance.current.toPx()}
            val start=origin?.screenBounds?.translate(-screenOffset.x,-screenOffset.y)?:Rect(totalW-80*density.density,totalH-clearance-76*density.density,totalW-24*density.density,totalH-clearance-20*density.density)
            val placement=mixingPalettePlacement(totalW,totalH,start,fields.size,clearance,density.density)
            val target=placement.bounds;val w=target.width;val h=target.height;val wide=placement.wide
            val spots=remember(count,seed,wide){mixingPaletteLayout(fields.size,spreadWell,seed,wide)}
            // Build 140: one label size and one distance from the rim for every well.
            val labelGap=4.5f*density.density
            val labelText=remember(w,spots,labelSize){minOf(labelSize,spots.take(fields.size).minOfOrNull{it.radius*w*.27f}?:labelSize)}
            val px=grow.value.coerceAtLeast(0f);val py=rise.value.coerceAtLeast(0f)
            val p=((px+py)/2f).coerceIn(0f,1f);val q=mixingPaletteHole(count,wide)
            val width=interpolate(start.width,w,px);val height=interpolate(start.height,h,py)
            // The palette grows out of the button's corner: its grip reaches the button early, so the
            // swelling body (and its overshoot) never runs past the screen edge.
            val lead=(p/.35f).coerceIn(0f,1f).let{it*it*(3-2*it)}
            val pivot=Offset(interpolate(.5f,q.x,lead),interpolate(.5f,q.y,lead))
            val edge=4*density.density
            val loose=Rect(placement.anchor.x-pivot.x*width,placement.anchor.y-pivot.y*height,placement.anchor.x+(1-pivot.x)*width,placement.anchor.y+(1-pivot.y)*height)
            val current=loose.translate(min(0f,totalW-edge-loose.right)+max(0f,edge-loose.left),min(0f,totalH-edge-loose.bottom)+max(0f,edge-loose.top))
            val alpha=((p-.30f)/.55f).coerceIn(0f,1f);val active=p>=.96f&&!closing
            val holeRadius=mixingPaletteHoleRadius(w,h,density.density)
            val region=remember(w,h,wide,count,holeRadius){android.graphics.Region().apply{
                setPath(mixingPalettePath(w,h,1f,wide,count,holeRadius),android.graphics.Region(0,0,ceil(w).toInt(),ceil(h).toInt()))
            }}
            Canvas(Modifier.fillMaxSize().pointerInput(target,region,closing){detectTapGestures{point->
                if(!closing&&!region.contains((point.x-target.left).toInt(),(point.y-target.top).toInt()))requestClose()
            }}){
                drawRect(Color.Black.copy(alpha=.38f*p))
                drawIntoCanvas{canvas->
                    val native=canvas.nativeCanvas;val saved=native.save()
                    native.translate(current.left,current.top);native.scale(current.width/w,current.height/h)
                    val path=mixingPalettePath(w,h,p,wide,count,holeRadius)
                    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
                    paint.color=lerp(scheme.primaryContainer,scheme.surfaceContainerHigh,p).copy(alpha=1f).toArgb()
                    paint.setShadowLayer(14*density.density,0f,6*density.density,0x44000000);native.drawPath(path,paint);paint.clearShadowLayer()
                    native.save();native.clipPath(path)
                    paint.shader=android.graphics.LinearGradient(0f,0f,w,h,intArrayOf(
                        lerp(scheme.primaryContainer,scheme.surfaceContainerHigh,.40f).copy(alpha=1f).toArgb(),
                        scheme.surfaceContainerHigh.copy(alpha=1f).toArgb(),
                        lerp(scheme.surfaceContainerHigh,scheme.secondaryContainer,.30f).copy(alpha=1f).toArgb()),null,android.graphics.Shader.TileMode.CLAMP)
                    paint.alpha=(255*p).roundToInt();native.drawPath(path,paint);paint.alpha=255;paint.shader=null;native.restore()
                    paint.color=scheme.outlineVariant.copy(alpha=.8f*p).toArgb();paint.style=Paint.Style.STROKE;paint.strokeWidth=density.density;native.drawPath(path,paint);paint.style=Paint.Style.FILL
                    if(alpha>0f)spots.forEachIndexed{index,spot->
                        val pop=pops[index].value
                        if(pop<=.002f)return@forEachIndexed
                        val center=Offset(spot.x*w,spot.y*h);val radius=spot.radius*w
                        val wellSaved=native.save();native.scale(pop,pop,center.x,center.y)
                        val alpha=alpha*pop.coerceIn(0f,1f)
                        val reset=index==fields.size
                        val spread=index==fields.size+1
                        if(spread){
                            drawSpreadWell(native,paint,center,radius,spreadColors,alpha,density.density,shimmer.value,breath.value)
                            drawPaletteWellLabel(native,paint,spreadLabel,center,radius,spreadInk,alpha,face,labelText,labelGap,halo=true)
                            native.restoreToCount(wellSaved);return@forEachIndexed
                        }
                        val color=if(reset)defaults.first()else values.getValue(fields[index].key).toInt()
                        paint.color=Color(color).copy(alpha=alpha).toArgb()
                        if(reset){paint.shader=android.graphics.BitmapShader(swirl,android.graphics.Shader.TileMode.CLAMP,android.graphics.Shader.TileMode.CLAMP).apply{
                            setLocalMatrix(android.graphics.Matrix().apply{setScale(radius*2/swirl.width,radius*2/swirl.height);postTranslate(center.x-radius,center.y-radius)})
                        };paint.alpha=(255*alpha).roundToInt()}
                        paint.setShadowLayer(3*density.density,0f,2*density.density,0x44000000);native.drawCircle(center.x,center.y,radius,paint);paint.clearShadowLayer();paint.shader=null;paint.alpha=255
                        val textColor=if(reset)paletteLabelColor(defaults.first())else labelColors.getValue(fields[index].key)
                        paint.style=Paint.Style.STROKE;paint.strokeWidth=density.density;paint.color=Color(textColor).copy(alpha=.2f*alpha).toArgb();native.drawCircle(center.x,center.y,radius-.5f*density.density,paint);paint.style=Paint.Style.FILL
                        drawPaletteWellLabel(native,paint,if(reset)resetLabel else fields[index].title,center,radius,textColor,alpha,face,labelText,labelGap,halo=reset,twoLines=reset)
                        native.restoreToCount(wellSaved)
                    }
                    native.restoreToCount(saved)
                }
            }
            if(p<.45f)Box(Modifier.offset{IntOffset((placement.anchor.x-12*density.density).roundToInt(),(placement.anchor.y-12*density.density).roundToInt())}
                .size(24.dp).graphicsLayer{this.alpha=(1-p/.45f).coerceIn(0f,1f)},contentAlignment=Alignment.Center){AppIcon(R.drawable.ic_palette,null,tint=scheme.onPrimaryContainer)}
            spots.forEachIndexed{index,spot->
                val radius=spot.radius*w;val reset=index==fields.size;val spread=index==fields.size+1
                Box(Modifier.offset{IntOffset((target.left+spot.x*w-radius).roundToInt(),(target.top+spot.y*h-radius).roundToInt())}
                    .size(with(density){(radius*2).toDp()}).testTag(if(spread)"palette-spread" else if(reset)"palette-reset"else "palette-field-${fields[index].key}")
                    .clickable(enabled=active,role=Role.Button,interactionSource=remember{MutableInteractionSource()},indication=null){
                        // Build 140: every well gives a little springy press before it acts.
                        if(!calm)tapScope.launch{val pop=pops[index];pop.animateTo(.86f,spring(1f,1600f));pop.animateTo(1f,spring(.36f,520f))}
                        if(spread)onSpread?.invoke() else if(reset)onReset()else onEdit(fields[index].key)}
                    .semantics{contentDescription=if(spread)spreadDescription else if(reset)resetLabel else fields[index].title})
            }
            if(alpha>0f){
                IconButton(requestClose,Modifier.offset{IntOffset((placement.anchor.x-24*density.density).roundToInt(),(placement.anchor.y-24*density.density).roundToInt())}
                    .size(48.dp).graphicsLayer{this.alpha=alpha;scaleX=current.width/w;scaleY=current.height/h}.testTag("palette-close"),enabled=!closing){AppIcon(R.drawable.ic_close,tr("Palette schließen"),tint=scheme.onSurface)}
            }
        }
    }
}

internal const val PALETTE_GROW_DAMPING=.6f
internal const val PALETTE_GROW_STIFFNESS=320f
internal const val PALETTE_RISE_DAMPING=.66f
internal const val PALETTE_RISE_STIFFNESS=230f
internal const val PALETTE_WELL_DAMPING=.55f
internal const val PALETTE_WELL_STIFFNESS=540f
internal const val PALETTE_WELL_DELAY=130L
internal const val PALETTE_WELL_STAGGER=36L
internal const val PALETTE_CLOSE_STIFFNESS=620f

/**
 * Build 140 · a well's name along the upper rim, the tops of its capitals always [gap] inside the rim; [twoLines]
 * puts a second word along the lower rim (its descenders [gap] inside). All wells share [size]; only a name too long
 * for its arc is set smaller there, and keeps the same distance. [halo]: a thin contrasting outline for multicolour wells.
 */
private fun drawPaletteWellLabel(canvas:android.graphics.Canvas,paint:Paint,title:String,center:Offset,radius:Float,color:Int,alpha:Float,
    face:Typeface,size:Float,gap:Float,halo:Boolean=false,twoLines:Boolean=false){
    paint.typeface=face
    val words=title.split(' ')
    val lines=if(twoLines&&words.size>1)listOf(words.first(),words.drop(1).joinToString(" "))else listOf(title)
    val haloColor=if(ColorUtils.calculateLuminance(color)>.4)0xff17202b.toInt()else 0xfff5f8fc.toInt()
    val bounds=android.graphics.Rect()
    lines.forEachIndexed{i,line->
        val top=i==0
        paint.textSize=size
        fun metrics():Float{paint.getTextBounds("HÄ",0,2,bounds);return if(top)bounds.height().toFloat()*.86f else paint.fontMetrics.descent}
        var arcRadius=radius-gap-metrics()
        val sweep=136f
        var length=arcRadius*sweep*PI.toFloat()/180
        val measured=paint.measureText(line)
        if(measured>length*.92f){paint.textSize*=length*.92f/measured;arcRadius=radius-gap-metrics();length=arcRadius*sweep*PI.toFloat()/180}
        val arc=NativePath().apply{addArc(RectF(center.x-arcRadius,center.y-arcRadius,center.x+arcRadius,center.y+arcRadius),
            if(top)270f-sweep/2 else 90f+sweep/2,if(top)sweep else -sweep)}
        val offset=(length-paint.measureText(line))/2
        if(halo){paint.style=Paint.Style.STROKE;paint.strokeWidth=maxOf(1.5f,paint.textSize*.16f);paint.strokeJoin=Paint.Join.ROUND
            paint.color=Color(haloColor).copy(alpha=.8f*alpha).toArgb();canvas.drawTextOnPath(line,arc,offset,0f,paint);paint.style=Paint.Style.FILL}
        paint.color=Color(color).copy(alpha=alpha).toArgb();canvas.drawTextOnPath(line,arc,offset,0f,paint)
    }
}

/**
 * Build 140 · the "Überall" jewel: larger than the colour wells, a slowly turning shimmer through the palette's own
 * colours ([turn] degrees), a soft halo that breathes ([breath] 0..1), a glossy highlight, a bright rim and a sparkle
 * in its middle – unmistakably something else than a colour (one tone) or the reset swirl (stirred defaults).
 */
private fun drawSpreadWell(canvas:android.graphics.Canvas,paint:Paint,center:Offset,radius:Float,colors:List<Int>,alpha:Float,density:Float,
    turn:Float,breath:Float) {
    val vivid=colors.maxByOrNull{Hct.fromInt(it).chroma}?:colors.first()
    // The halo.
    val glow=radius*(1.28f+.10f*breath)
    paint.shader=android.graphics.RadialGradient(center.x,center.y,glow,intArrayOf(Color(vivid).copy(alpha=(.42f+.18f*breath)*alpha).toArgb(),
        Color(vivid).copy(alpha=0f).toArgb()),floatArrayOf(radius/glow*.92f,1f),android.graphics.Shader.TileMode.CLAMP)
    canvas.drawCircle(center.x,center.y,glow,paint)
    // The turning shimmer, every colour twice around the circle for a jewel-like play.
    val ring=(colors+colors+colors.first()).toIntArray()
    paint.shader=android.graphics.SweepGradient(center.x,center.y,ring,null).apply{setLocalMatrix(android.graphics.Matrix().apply{setRotate(turn,center.x,center.y)})}
    paint.alpha=(255*alpha).roundToInt()
    paint.setShadowLayer(4*density,0f,2.5f*density,0x55000000);canvas.drawCircle(center.x,center.y,radius,paint);paint.clearShadowLayer()
    // Depth: darker towards the rim, glossy towards the upper left.
    paint.shader=android.graphics.RadialGradient(center.x,center.y,radius,intArrayOf(0x00000000,0x00000000,Color.Black.copy(alpha=.22f*alpha).toArgb()),
        floatArrayOf(0f,.62f,1f),android.graphics.Shader.TileMode.CLAMP)
    canvas.drawCircle(center.x,center.y,radius,paint)
    paint.shader=android.graphics.RadialGradient(center.x-radius*.32f,center.y-radius*.38f,radius*.95f,
        intArrayOf(Color.White.copy(alpha=.62f*alpha).toArgb(),Color.White.copy(alpha=0f).toArgb()),null,android.graphics.Shader.TileMode.CLAMP)
    canvas.drawCircle(center.x,center.y,radius,paint)
    paint.shader=null;paint.alpha=255
    paint.style=Paint.Style.STROKE
    paint.color=Color.White.copy(alpha=.95f*alpha).toArgb();paint.strokeWidth=2.6f*density;canvas.drawCircle(center.x,center.y,radius-1.3f*density,paint)
    paint.color=Color.Black.copy(alpha=.16f*alpha).toArgb();paint.strokeWidth=density;canvas.drawCircle(center.x,center.y,radius-3.4f*density,paint)
    paint.style=Paint.Style.FILL
    // The sparkle: a four-pointed star with a small companion, a little below the middle (the name runs above).
    fun star(cx:Float,cy:Float,r:Float){
        val p=NativePath();val w=r*.28f
        p.moveTo(cx,cy-r);p.quadTo(cx+w*.35f,cy-w*.35f,cx+r,cy);p.quadTo(cx+w*.35f,cy+w*.35f,cx,cy+r);p.quadTo(cx-w*.35f,cy+w*.35f,cx-r,cy);p.quadTo(cx-w*.35f,cy-w*.35f,cx,cy-r);p.close()
        canvas.drawPath(p,paint)
    }
    val s=radius*(.30f+.04f*breath)
    paint.color=Color.White.copy(alpha=alpha).toArgb()
    paint.setShadowLayer(3*density,0f,1*density,0x66000000)
    star(center.x,center.y+radius*.16f,s)
    star(center.x+radius*.30f,center.y-radius*.08f,s*.42f)
    paint.clearShadowLayer()
}
