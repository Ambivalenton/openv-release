// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.material3.MaterialTheme
import dev.ambivalenton.openv.data.model.FootprintStyle
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.components.FOOTPRINT_LENGTH_PX
import dev.ambivalenton.openv.ui.components.FootstepGeometry
import dev.ambivalenton.openv.ui.components.footprintShapesPath
import dev.ambivalenton.openv.ui.components.calmDurationMillis
import dev.ambivalenton.openv.ui.theme.appCorner
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import kotlinx.coroutines.delay
import kotlin.math.*

/*
 * Build 147 · every settings category has a small picture of its own on its tile: switches for the modes, building blocks
 * for the builder, overlapping colours for the design, a pin for the favourites, a ride along a route, footprints, …
 * Each picture draws itself in once when the page opens (staggered from tile to tile) and then moves slowly in a calm
 * loop; with "Ruhemodus" or "Stromsparen" it stands still in its finished pose. The pictures are decorative only:
 * TalkBack reads the tile's title and description, as before.
 */

/** The slow loop each picture runs in, in milliseconds. */
private fun SettingsPage.loopMillis()=when(this) {
    SettingsPage.DESIGN->9_000
    SettingsPage.TRAVEL,SettingsPage.WALKING->4_800
    SettingsPage.FAVORITES,SettingsPage.INFO->3_600
    else->5_200
}

/** The rounded badge with the category's picture; [index] staggers the drawing-in from tile to tile. */
/** The launcher logo currently chosen, provided by the settings screen so the app-logo tile shows it (Build 155). */
internal val LocalCurrentAppLogo=staticCompositionLocalOf<dev.ambivalenton.openv.data.model.AppLogo?> {null}

@Composable internal fun SettingsGlyph(page:SettingsPage,modifier:Modifier=Modifier,index:Int=0,badge:Dp=56.dp) {
    val colors=MaterialTheme.colorScheme
    val still=LocalAppSettings.current.reduceMotion
    val footprint=LocalAppSettings.current.footprints.style
    val intro=remember(page) {Animatable(if(still) 1f else 0f)}
    LaunchedEffect(page,still) {
        if(still) {intro.snapTo(1f);return@LaunchedEffect}
        delay(70L*index)
        intro.animateTo(1f,spring(dampingRatio=.62f,stiffness=170f))
    }
    val loop:State<Float> = if(still) remember {mutableFloatStateOf(.3f)} else rememberInfiniteTransition("settings-glyph-${page.name}")
        .animateFloat(0f,1f,infiniteRepeatable(tween(calmDurationMillis(page.loopMillis()),easing=LinearEasing)),"settings-glyph-loop")
    val measurer=rememberTextMeasurer()
    val shape=appCorner(18.dp)
    val ground=Brush.linearGradient(listOf(colors.primaryContainer,lerp(colors.primaryContainer,colors.tertiaryContainer,.55f)))
    Box(modifier.size(badge).clip(shape).background(ground).testTag("settings-glyph-${page.name}")) {
        if(page==SettingsPage.APP_LOGO) {CurrentLogoGlyph(badge,intro,loop);return@Box}
        Canvas(Modifier.matchParentSize()) {
            val ink=GlyphInk(colors.primary,colors.tertiary,colors.onPrimaryContainer,colors.primaryContainer)
            val t=intro.value;val p=loop.value
            inset(size.minDimension*.12f) {
                when(page) {
                    SettingsPage.MODES->modesGlyph(ink,t,p)
                    SettingsPage.MODES_MORE->slidersGlyph(ink,t,p)
                    SettingsPage.BUILDER->builderGlyph(ink,t,p)
                    SettingsPage.DESIGN->paletteGlyph(ink,t,p)
                    SettingsPage.TYPOGRAPHY->typeGlyph(ink,t,p,measurer)
                    SettingsPage.FAVORITES->favouriteGlyph(ink,t,p)
                    SettingsPage.TRAVEL->routeGlyph(ink,t,p)
                    SettingsPage.SEARCH->searchGlyph(ink,t,p)
                    SettingsPage.SEARCH_PRIORITY->orderGlyph(ink,t,p)
                    SettingsPage.WALKING->walkGlyph(ink,t,p,footprint)
                    SettingsPage.SERVICES->servicesGlyph(ink,t,p)
                    SettingsPage.JOURNEY->journeyGlyph(ink,t,p)
                    SettingsPage.DEPARTURES->boardGlyph(ink,t,p)
                    else->infoGlyph(ink,t,p)
                }
            }
        }
    }
}

private class GlyphInk(val main:Color,val second:Color,val ink:Color,val ground:Color) {
    val soft get()=ink.copy(alpha=.28f)
}

private fun Float.ease()=FastOutSlowInEasing.transform(coerceIn(0f,1f))
/** 0 → 1 between [from] and [to] of the loop, eased. */
private fun window(p:Float,from:Float,to:Float)=((p-from)/(to-from)).ease()
/** A soft wave 0 … 1 … 0 over the loop, shifted by [shift]. */
private fun wave(p:Float,shift:Float=0f)=.5f-.5f*cos(2f*PI.toFloat()*(p+shift))
/** The intro reaches element [i] of [n] a little later than the one before. */
private fun stagger(t:Float,i:Int,n:Int)=((t*(1f+.45f*(n-1))-.45f*i)).coerceIn(0f,1.2f)

private fun DrawScope.u(x:Float,y:Float)=Offset(x*size.width,y*size.height)
private val DrawScope.line get()=size.minDimension*.075f

/** Three switches, flipping one after the other. */
private fun DrawScope.modesGlyph(ink:GlyphInk,t:Float,p:Float) {
    for(i in 0..2) {
        val a=stagger(t,i,3);if(a<=0f) continue
        val y=.2f+.3f*i;val h=.2f
        val on=(window(p,.1f+.2f*i,.22f+.2f*i)-window(p,.6f+.1f*i,.72f+.1f*i)).coerceIn(0f,1f).let {if(i==1) 1f-it else it}
        val left=.08f+(1f-a.coerceAtMost(1f))*.2f
        val track=Rect(u(left,y-h/2),u(left+.84f,y+h/2))
        drawRoundRect(lerp(ink.soft,ink.main,on).copy(alpha=a.coerceAtMost(1f)),track.topLeft,track.size,CornerRadius(track.height/2))
        val r=track.height*.38f
        val x=lerp(track.left+track.height/2,track.right-track.height/2,on)
        drawCircle(Color.White.copy(alpha=a.coerceAtMost(1f)),r*a.coerceAtMost(1.1f),Offset(x,track.center.y))
    }
}

/** Three sliders whose knobs drift to new values. */
private fun DrawScope.slidersGlyph(ink:GlyphInk,t:Float,p:Float) {
    for(i in 0..2) {
        val a=stagger(t,i,3).coerceAtMost(1f);if(a<=0f) continue
        val y=size.height*(.18f+.32f*i)
        drawLine(ink.soft,Offset(0f,y),Offset(size.width*a,y),line*.8f,StrokeCap.Round)
        val v=.2f+.6f*wave(p,i*.31f)
        drawLine(ink.main,Offset(0f,y),Offset(size.width*v*a,y),line,StrokeCap.Round)
        drawCircle(ink.ink,line*1.25f*a,Offset(size.width*v*a,y))
    }
}

/** Four blocks; the accent block lifts and swaps place with its neighbour. */
private fun DrawScope.builderGlyph(ink:GlyphInk,t:Float,p:Float) {
    val gap=.1f;val cell=(1f-gap)/2
    fun at(c:Int,r:Int)=Offset(c*(cell+gap),r*(cell+gap))
    val swap=window(p,.15f,.4f)-window(p,.62f,.87f)
    val corner=CornerRadius(size.minDimension*.08f)
    listOf(at(1,0),at(0,1),at(1,1)).forEachIndexed {i,cellAt->
        val a=stagger(t,i+1,4).coerceAtMost(1f);if(a<=0f) return@forEachIndexed
        val pos=if(i==0) lerpOffset(cellAt,at(0,0),swap) else cellAt
        val s=cell*a
        drawRoundRect(ink.soft,u(pos.x+(cell-s)/2,pos.y+(cell-s)/2),Size(size.width*s,size.height*s),corner)
    }
    val a=stagger(t,0,4).coerceAtMost(1f)
    val lifted=sin(PI.toFloat()*abs(swap).coerceIn(0f,1f)).let {if(swap in .01f..0.99f) it else 0f}
    val pos=lerpOffset(at(0,0),at(1,0),swap)
    val s=cell*a*(1f+.12f*lifted)
    val tl=u(pos.x+(cell-s)/2,pos.y+(cell-s)/2-.04f*lifted)
    drawRoundRect(Color.Black.copy(alpha=.18f*lifted),tl+Offset(0f,size.height*.05f),Size(size.width*s,size.height*s),corner)
    drawRoundRect(ink.main,tl,Size(size.width*s,size.height*s),corner)
}
private fun lerpOffset(a:Offset,b:Offset,f:Float)=Offset(a.x+(b.x-a.x)*f,a.y+(b.y-a.y)*f)

/** Three colours that overlap and slowly turn around each other. */
private fun DrawScope.paletteGlyph(ink:GlyphInk,t:Float,p:Float) {
    val c=center;val orbit=size.minDimension*.17f*t.coerceAtMost(1.1f)
    val r=size.minDimension*.27f*t.coerceAtMost(1.05f)
    val turn=2f*PI.toFloat()*p
    listOf(ink.main,ink.second,lerp(ink.main,ink.ink,.45f)).forEachIndexed {i,color->
        val a=turn+i*2f*PI.toFloat()/3-PI.toFloat()/2
        drawCircle(color.copy(alpha=.82f),r,c+Offset(cos(a)*orbit,sin(a)*orbit),blendMode=BlendMode.SrcOver)
    }
    drawCircle(Color.White.copy(alpha=.55f*t.coerceAtMost(1f)),r*.16f,c+Offset(-r*.12f,-r*.12f))
}

/** "Aa": the small letter grows to the size it reads best at, and back. */
private fun DrawScope.typeGlyph(ink:GlyphInk,t:Float,p:Float,measurer:androidx.compose.ui.text.TextMeasurer) {
    val big=measurer.measure("A",TextStyle(fontSize=30.sp,fontWeight=FontWeight.Bold))
    val small=measurer.measure("a",TextStyle(fontSize=30.sp,fontWeight=FontWeight.Medium))
    val fit=size.height/big.size.height*1.05f
    val baseline=size.height*.92f
    val a=t.coerceAtMost(1f)
    scale(fit*t.coerceAtMost(1.08f),Offset(size.width*.3f,baseline)) {
        drawText(big,ink.main,Offset(size.width*.3f-big.size.width/2f,baseline-big.lastBaseline))
    }
    val grow=.58f+.24f*wave(p)
    scale(fit*grow*a,Offset(size.width*.76f,baseline)) {
        drawText(small,ink.ink,Offset(size.width*.76f-small.size.width/2f,baseline-small.lastBaseline))
    }
}

/**
 * Build 155: the app-logo tile shows the logo actually chosen (the launcher's own picture), rounded like an app symbol;
 * it grows in once and then a soft light glides across it now and then.
 */
@Composable private fun androidx.compose.foundation.layout.BoxScope.CurrentLogoGlyph(badge:Dp,intro:Animatable<Float,AnimationVector1D>,loop:State<Float>) {
    val context=androidx.compose.ui.platform.LocalContext.current
    val logo=LocalCurrentAppLogo.current ?: remember(context) {dev.ambivalenton.openv.launcher.LauncherIconManager(context).current()}
    val side=badge*.76f
    val symbol=androidx.compose.foundation.shape.RoundedCornerShape(28)
    Box(Modifier.align(androidx.compose.ui.Alignment.Center).size(side)
        .graphicsLayer {val s=intro.value.coerceIn(0f,1.06f);scaleX=s;scaleY=s;alpha=intro.value.coerceIn(0f,1f)}
        .shadow(3.dp,symbol,clip=false).clip(symbol).testTag("settings-glyph-logo-${logo.name}")) {
        NativeAppLogoImage(logo,side.value.roundToInt(),null,Modifier.matchParentSize())
        // The glint: a white core with a faint rim in the design's colour, so it also shows on a white logo.
        val rim=MaterialTheme.colorScheme.primary
        Canvas(Modifier.matchParentSize()) {
            val s=size.minDimension
            val x=-s+(s*3f)*window(loop.value,.05f,.45f)
            drawRect(Brush.linearGradient(listOf(Color.Transparent,rim.copy(alpha=.24f),Color.White.copy(alpha=.6f),rim.copy(alpha=.24f),Color.Transparent),
                Offset(x,0f),Offset(x+s*.7f,s*.7f)))
        }
    }
}

/** A pin with a star that drops in and then hops gently. */
private fun DrawScope.favouriteGlyph(ink:GlyphInk,t:Float,p:Float) {
    val hop=abs(sin(PI.toFloat()*window(p,.55f,.95f)))
    val drop=(1f-t.coerceIn(0f,1.2f))*size.height*.5f
    val w=size.width*.62f;val h=size.height*.78f
    val tip=Offset(center.x,size.height*.9f-drop-hop*size.height*.1f)
    val head=Offset(tip.x,tip.y-h+w/2)
    drawOval(Color.Black.copy(alpha=.22f*t.coerceAtMost(1f)*(1f-.5f*hop)),u(.5f-.18f*(1f-.4f*hop),.92f),Size(size.width*.36f*(1f-.4f*hop),size.height*.07f))
    val pin=Path().apply {
        moveTo(tip.x,tip.y)
        cubicTo(tip.x-w*.18f,tip.y-h*.25f,head.x-w/2,head.y+w*.35f,head.x-w/2,head.y)
        arcTo(Rect(head,w/2),180f,180f,false)
        cubicTo(head.x+w/2,head.y+w*.35f,tip.x+w*.18f,tip.y-h*.25f,tip.x,tip.y);close()
    }
    drawPath(pin,ink.main)
    val star=Path();val r=w*.24f
    for(k in 0 until 10) {
        val rr=if(k%2==0) r else r*.45f;val a=-PI.toFloat()/2+k*PI.toFloat()/5+.4f*hop
        val q=head+Offset(cos(a)*rr,sin(a)*rr);if(k==0) star.moveTo(q.x,q.y) else star.lineTo(q.x,q.y)
    }
    star.close();drawPath(star,Color.White)
}

/** A route with a start and a destination; a vehicle rides along it and leaves the line drawn behind. */
private fun DrawScope.routeGlyph(ink:GlyphInk,t:Float,p:Float) {
    val a=u(.1f,.85f);val b=u(.9f,.15f)
    val path=Path().apply {moveTo(a.x,a.y);cubicTo(size.width*.75f,size.height*.95f,size.width*.25f,size.height*.05f,b.x,b.y)}
    val measure=PathMeasure().apply {setPath(path,false)}
    val drawn=Path();measure.getSegment(0f,measure.length*t.coerceIn(0f,1f),drawn,true)
    drawPath(drawn,ink.soft,style=Stroke(line,cap=StrokeCap.Round,pathEffect=PathEffect.dashPathEffect(floatArrayOf(line*.1f,line*1.8f))))
    val ride=window(p,.08f,.8f)*t.coerceAtMost(1f)
    val done=Path();measure.getSegment(0f,measure.length*ride,done,true)
    drawPath(done,ink.main,style=Stroke(line*1.2f,cap=StrokeCap.Round))
    val at=measure.getPosition(measure.length*ride)
    drawCircle(ink.ground,line*1.5f,a);drawCircle(ink.ink,line*1.5f,a,style=Stroke(line*.8f))
    drawCircle(ink.second,line*1.7f*t.coerceAtMost(1f),b)
    drawCircle(Color.White,line*.6f*t.coerceAtMost(1f),b)
    if(t>.3f) {drawCircle(ink.main,line*1.55f,at);drawCircle(Color.White,line*.65f,at)}
}

/** A lens that glides over three journey bars and lights up the one it reaches. */
private fun DrawScope.searchGlyph(ink:GlyphInk,t:Float,p:Float) {
    val bars=listOf(.55f,.85f,.7f)
    val lensX=.22f+.56f*wave(p)
    bars.forEachIndexed {i,h->
        val a=stagger(t,i,3).coerceAtMost(1f);if(a<=0f) return@forEachIndexed
        val x=.16f+.34f*i;val near=(1f-abs(lensX-x)/.3f).coerceIn(0f,1f)
        val height=h*a*.8f
        drawRoundRect(lerp(ink.soft,ink.main,near),u(x-.08f,.92f-height),Size(size.width*.16f,size.height*height),CornerRadius(size.width*.08f))
    }
    val a=t.coerceAtMost(1f);val c=u(lensX,.38f);val r=size.minDimension*.2f*a
    drawCircle(Color.White.copy(alpha=.35f*a),r,c)
    drawCircle(ink.ink,r,c,style=Stroke(line))
    drawLine(ink.ink,c+Offset(r*.72f,r*.72f),c+Offset(r*1.5f,r*1.5f),line*1.3f,StrokeCap.Round)
}

/** Three result rows; the accent row climbs to the top and the others move down. */
private fun DrawScope.orderGlyph(ink:GlyphInk,t:Float,p:Float) {
    val m=window(p,.15f,.45f)-window(p,.65f,.95f)
    fun slot(s:Float)=.17f+.33f*s
    listOf(slot(0f+m) to ink.soft,slot(1f+m) to ink.soft,slot(2f-2f*m) to ink.main).forEachIndexed {i,(y,color)->
        val a=stagger(t,i,3).coerceAtMost(1f);if(a<=0f) return@forEachIndexed
        val h=size.height*.2f
        drawCircle(if(i==2) ink.main else ink.ink.copy(alpha=.5f),h*.38f*a,u(.1f,y))
        drawRoundRect(color,Offset(size.width*.26f,size.height*y-h/2),Size(size.width*.74f*a,h),CornerRadius(h/2))
    }
}

/** Footprints in the person's chosen shape that come one after another, then fade. */
private fun DrawScope.walkGlyph(ink:GlyphInk,t:Float,p:Float,style:FootprintStyle) {
    // Build 155: four prints of the chosen shape walk straight up, left and right in turn, each upright and a little apart;
    // one after another they appear and the oldest fades, so the trail calmly moves on.
    val n=4;val scale=size.height*.29f/FOOTPRINT_LENGTH_PX
    val stride=size.height*.64f/(n-1)
    for(i in 0 until n) {
        val left=i%2==0
        val born=.06f+.16f*i
        val shown=(window(p,born,born+.12f)-window(p,.78f+.04f*i,.9f+.03f*i)).coerceIn(0f,1f)
        val alpha=stagger(t,i,n).coerceAtMost(1f)*(.25f+.75f*shown)
        if(alpha<=0f) continue
        val x=size.width*(if(left) .36f else .64f)
        val y=size.height*.82f-stride*i
        drawPath(footprintShapesPath(listOf(FootstepGeometry(x,y,PI.toFloat(),scale,left)),style),ink.main.copy(alpha=alpha))
    }
}

/** A server whose lights blink in turn, with a signal above it. */
private fun DrawScope.servicesGlyph(ink:GlyphInk,t:Float,p:Float) {
    val corner=CornerRadius(size.minDimension*.07f)
    for(i in 0..2) {
        val a=stagger(t,i,3).coerceAtMost(1f);if(a<=0f) continue
        val y=.42f+.2f*i
        drawRoundRect(ink.soft,u(.08f,y),Size(size.width*.84f*a,size.height*.15f),corner)
        val lit=(window(p,.12f+.25f*i,.2f+.25f*i)-window(p,.3f+.25f*i,.4f+.25f*i)).coerceIn(0f,1f)
        drawCircle(lerp(ink.ink.copy(alpha=.4f),ink.second,lit),size.height*.045f*a,u(.2f,y+.075f))
        drawLine(ink.ink.copy(alpha=.4f*a),u(.36f,y+.075f),u(.36f+.42f*a,y+.075f),line*.7f,StrokeCap.Round)
    }
    val a=t.coerceAtMost(1f)
    for(k in 0..1) {
        val pulse=wave(p,k*.25f)
        drawArc(ink.main.copy(alpha=a*(.4f+.6f*pulse)),200f,140f,false,u(.5f-.16f-.14f*k,.24f-.1f-.08f*k),
            Size(size.width*(.32f+.28f*k),size.height*(.2f+.16f*k)),style=Stroke(line,cap=StrokeCap.Round))
    }
    drawCircle(ink.main,line*a,u(.5f,.22f))
}

/** Build 170 · a pinned journey card: the ride moves along its line, the floating bubble bobs beside it. */
private fun DrawScope.journeyGlyph(ink:GlyphInk,t:Float,p:Float) {
    val a=t.coerceAtMost(1f)
    val card=Rect(u(.02f,.3f),u(.78f,.92f))
    drawRoundRect(ink.soft,card.topLeft,Size(card.width*a,card.height),CornerRadius(size.minDimension*.1f))
    val y=card.center.y+size.height*.06f;val from=card.left+card.width*.16f;val to=card.left+card.width*.84f
    drawLine(ink.ink.copy(alpha=.35f*a),Offset(from,y),Offset(from+(to-from)*a,y),line,StrokeCap.Round)
    val ride=window(p,.05f,.85f)*a
    drawLine(ink.main,Offset(from,y),Offset(from+(to-from)*ride,y),line*1.2f,StrokeCap.Round)
    drawCircle(ink.main,line*1.4f*a,Offset(from+(to-from)*ride,y));drawCircle(Color.White,line*.55f*a,Offset(from+(to-from)*ride,y))
    drawLine(ink.ink.copy(alpha=.55f*a),Offset(from,card.top+card.height*.26f),Offset(from+(to-from)*.55f*a,card.top+card.height*.26f),line*.8f,StrokeCap.Round)
    val bob=wave(p)*size.height*.05f;val c=u(.8f,.2f)+Offset(0f,-bob)
    val r=size.minDimension*.15f*stagger(t,1,2).coerceIn(0f,1f)
    drawCircle(ink.second,r,c);drawCircle(Color.White,r*.38f,c)
}

/** Build 170 · a departure board whose top row turns over to the next departure, row after row in calm turns. */
private fun DrawScope.boardGlyph(ink:GlyphInk,t:Float,p:Float) {
    val a=t.coerceAtMost(1f)
    val board=Rect(u(.0f,.12f),u(1f,.88f))
    drawRoundRect(ink.ink.copy(alpha=.82f),board.topLeft,Size(board.width,board.height*a),CornerRadius(size.minDimension*.1f))
    for(i in 0..2) {
        val shown=stagger(t,i,3).coerceAtMost(1f);if(shown<=0f) continue
        val y=board.top+board.height*(.24f+.26f*i)
        // The row flips once per loop, one after another: it folds to a line and opens again.
        val flip=(window(p,.1f+.22f*i,.2f+.22f*i)-window(p,.2f+.22f*i,.3f+.22f*i)).coerceIn(0f,1f)
        val h=size.height*.075f*(1f-flip*.85f)
        val color=if(i==0) ink.second else ink.ground.copy(alpha=.85f)
        drawRoundRect(color,Offset(board.left+board.width*.1f,y-h),Size(board.width*.16f*shown,h*2),CornerRadius(h))
        drawRoundRect(ink.ground.copy(alpha=.6f),Offset(board.left+board.width*.32f,y-h*.6f),Size(board.width*.4f*shown,h*1.2f),CornerRadius(h))
        drawRoundRect(color,Offset(board.left+board.width*.78f,y-h),Size(board.width*.12f*shown,h*2),CornerRadius(h))
    }
}

/** An "i" in a ring; its dot hops and a ring of light spreads. */
private fun DrawScope.infoGlyph(ink:GlyphInk,t:Float,p:Float) {
    val a=t.coerceAtMost(1f);val r=size.minDimension*.46f*t.coerceAtMost(1.05f)
    val spread=window(p,.0f,.6f)
    drawCircle(ink.main.copy(alpha=.35f*(1f-spread)*a),r*(1f+.12f*spread),center,style=Stroke(line*.8f))
    drawCircle(ink.main,r,center)
    val hop=abs(sin(PI.toFloat()*window(p,.55f,.85f)))
    drawCircle(Color.White,r*.13f*a,center+Offset(0f,-r*.42f-hop*r*.18f))
    drawLine(Color.White,center+Offset(0f,-r*.08f),center+Offset(0f,r*.5f*a),r*.2f,StrokeCap.Round)
}
