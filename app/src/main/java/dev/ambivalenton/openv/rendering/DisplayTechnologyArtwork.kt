// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import dev.ambivalenton.openv.data.model.BoardDisplayTechnology
import kotlin.math.*

/*
 * Physical display technologies of the adaptive departure board. Every cell of a dot display
 * becomes a diode, a flip disc or a plasma cell, lit or unlit – like a real module. The text
 * comes from the hand-set [MatrixFont]. Masks are cached and bounded; nothing animates or downloads.
 */

/** Lit cells of [text] on a module of [rows] rows (the 9-row matrix font, centred), at most [cols] columns. */
private class DotMask(val cols:Int,val rows:Int,val lit:BooleanArray,val used:Int)

private object DotMasks {
    private val cache=object:LruCache<String,DotMask>(256) {}
    @Synchronized fun get(text:String,cols:Int,rows:Int):DotMask {
        val key="$text|$cols|$rows"
        cache.get(key)?.let {return it}
        // The hand-set matrix font instead of a scaled-down typeface (which turned to noise).
        val shown=MatrixFont.fit(text,cols)
        val (width,bits)=MatrixFont.mask(shown)
        val pad=((rows-MatrixFont.ROWS)/2).coerceAtLeast(0)
        val lit=BooleanArray(cols*rows)
        for(row in 0 until MatrixFont.ROWS) for(col in 0 until min(width,cols)) {
            val r=row+pad;if(r<rows && bits[row*width+col]) lit[r*cols+col]=true
        }
        return DotMask(cols,rows,lit,if(shown.isEmpty()) 0 else min(width,cols)).also {cache.put(key,it)}
    }
}

/** True for technologies whose text is built from dots. */
internal val BoardDisplayTechnology.dotText get()=this in setOf(BoardDisplayTechnology.LED_MATRIX,
    BoardDisplayTechnology.FLIP_DOT,BoardDisplayTechnology.PLASMA,BoardDisplayTechnology.SEGMENT_LED)

/**
 * Text as a dot module between x and x+[width], vertically centred on [cy], fitted into [height].
 * [size] is the nominal text size the module replaces; the dot pitch follows from it (7 dots of cap
 * height). Lit LEDs have a soft halo, a coloured lens and a bright core; unlit LEDs are
 * dark lenses with a faint rim; flip discs show their painted face and the shadow of the pivot;
 * plasma cells glow square with a thin dark grid.
 */
internal fun drawDotText(c:Canvas,technology:BoardDisplayTechnology,value:String,x:Float,cy:Float,width:Float,size:Float,height:Float,
    color:Int,face:Typeface,center:Boolean) {
    val rows=dotRows(technology)
    val pitch=dotPitch(size,height,rows)
    val cols=floor(width/pitch).toInt().coerceIn(1,360)
    val mask=DotMasks.get(value,cols,rows)
    val shownCols=if(center)mask.used else cols
    val left=if(center)x+(width-mask.used*pitch)/2f else x
    val top=cy-rows*pitch/2f
    // Build 159: the field as the transition knows it (only while the app records a board).
    if(BoardCellRecorder.recording) BoardCellRecorder.record(c,BoardCellKind.DOTS,left,top,left+shownCols*pitch,top+rows*pitch,pitch=pitch,technology=technology)
    drawDotField(c,technology,left,top,shownCols,rows,pitch,color) {row,col->mask.lit[row*mask.cols+col]}
}

/** Rows of the dot module of [technology]. */
internal fun dotRows(technology:BoardDisplayTechnology)=if(technology==BoardDisplayTechnology.PLASMA) 11 else MatrixFont.ROWS
internal fun dotPitch(size:Float,height:Float,rows:Int)=min(size*1.18f/MatrixFont.CAP,height/rows).coerceAtLeast(.9f)

/** Build 160 · width of [value] as drawn by [drawDotText] (for right-aligned fields such as times). */
internal fun dotTextWidth(technology:BoardDisplayTechnology,value:String,size:Float,height:Float):Float {
    val pitch=dotPitch(size,height,dotRows(technology))
    return MatrixFont.width(value)*pitch
}

/**
 * Build 160 · a line field the way a dot display shows it: a block of lit cells in [color] with the text left dark
 * (inverse), as modern full-colour LED and plasma boards print line numbers.
 */
internal fun drawDotBadge(c:Canvas,technology:BoardDisplayTechnology,value:String,left:Float,top:Float,right:Float,bottom:Float,
    pitch:Float,color:Int) {
    val rows=floor((bottom-top)/pitch).toInt().coerceIn(1,40)
    val cols=floor((right-left)/pitch).toInt().coerceIn(1,120)
    val textRows=min(rows,dotRows(technology))
    val mask=DotMasks.get(value,(cols-2).coerceAtLeast(1),textRows)
    val dx=((cols-mask.used)/2).coerceAtLeast(0);val dy=((rows-textRows)/2).coerceAtLeast(0)
    val x0=left+((right-left)-cols*pitch)/2f;val y0=top+((bottom-top)-rows*pitch)/2f
    if(BoardCellRecorder.recording) BoardCellRecorder.record(c,BoardCellKind.DOTS,x0,y0,x0+cols*pitch,y0+rows*pitch,pitch=pitch,technology=technology)
    drawDotField(c,technology,x0,y0,cols,rows,pitch,color) {row,col->
        val r=row-dy;val k=col-dx
        // The block's rounded corners stay dark, like a real module.
        val corner=(row==0||row==rows-1)&&(col==0||col==cols-1)
        !corner && !(r in 0 until textRows && k in 0 until mask.cols && mask.lit[r*mask.cols+k])
    }
}

/**
 * The cells of a dot module: every cell is drawn lit or unlit as its hardware looks. Lit LEDs have a soft halo, a
 * coloured lens and a bright core; unlit LEDs are dark lenses with a faint rim; flip discs show their painted face and
 * the shadow of the pivot; plasma cells glow square with a thin dark grid; VFD dots are small rounded squares that
 * bloom behind the filter; lamps are bulbs in a reflector, glowing warm when lit and clear glass when not.
 */
internal fun drawDotField(c:Canvas,technology:BoardDisplayTechnology,left:Float,top:Float,cols:Int,rows:Int,pitch:Float,color:Int,
    lit:(Int,Int)->Boolean) {
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    when(technology) {
        BoardDisplayTechnology.FLIP_DOT->{
            val back=0xff1d1f1b.toInt()
            for(row in 0 until rows) for(col in 0 until cols) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch;val r=pitch*.44f
                // Socket, then the disc: painted face (lit) or black back, each with its pivot shadow.
                p.color=0xff0c0d0b.toInt();c.drawCircle(cx,y,r*1.06f,p)
                val on=lit(row,col)
                p.color=if(on)color else back;c.drawCircle(cx,y,r,p)
                p.color=ColorUtils.setAlphaComponent(Color.BLACK,if(on)60 else 40);c.drawRect(cx-r,y-pitch*.04f,cx+r,y+pitch*.04f,p)
                if(on){p.color=ColorUtils.setAlphaComponent(Color.WHITE,80);c.drawCircle(cx-r*.32f,y-r*.34f,r*.26f,p)}
            }
        }
        BoardDisplayTechnology.PLASMA->{
            p.color=ColorUtils.setAlphaComponent(color,12)
            for(row in 0 until rows) for(col in 0 until cols) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                c.drawRect(cx-pitch*.42f,y-pitch*.42f,cx+pitch*.42f,y+pitch*.42f,p)
            }
            p.color=ColorUtils.setAlphaComponent(color,90);p.maskFilter=BlurMaskFilter(pitch*.9f,BlurMaskFilter.Blur.NORMAL)
            for(row in 0 until rows) for(col in 0 until cols) if(lit(row,col)) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                c.drawRect(cx-pitch*.5f,y-pitch*.5f,cx+pitch*.5f,y+pitch*.5f,p)
            }
            p.maskFilter=null
            val core=ColorUtils.blendARGB(color,Color.WHITE,.25f)
            for(row in 0 until rows) for(col in 0 until cols) if(lit(row,col)) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                p.color=color;c.drawRect(cx-pitch*.42f,y-pitch*.42f,cx+pitch*.42f,y+pitch*.42f,p)
                p.color=core;c.drawRect(cx-pitch*.24f,y-pitch*.24f,cx+pitch*.24f,y+pitch*.24f,p)
            }
        }
        BoardDisplayTechnology.VFD->{
            // Unlit anodes are barely there; lit ones bloom through the filter glass.
            p.color=ColorUtils.setAlphaComponent(color,16)
            val half=pitch*.34f;val round=pitch*.12f
            for(row in 0 until rows) for(col in 0 until cols) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                c.drawRoundRect(cx-half,y-half,cx+half,y+half,round,round,p)
            }
            p.color=ColorUtils.setAlphaComponent(color,135);p.maskFilter=BlurMaskFilter(pitch*1.05f,BlurMaskFilter.Blur.NORMAL)
            for(row in 0 until rows) for(col in 0 until cols) if(lit(row,col)) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                c.drawRect(cx-half,y-half,cx+half,y+half,p)
            }
            p.maskFilter=null
            val core=ColorUtils.blendARGB(color,Color.WHITE,.42f)
            for(row in 0 until rows) for(col in 0 until cols) if(lit(row,col)) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                p.color=color;c.drawRoundRect(cx-half,y-half,cx+half,y+half,round,round,p)
                p.color=core;c.drawRoundRect(cx-half*.5f,y-half*.5f,cx+half*.5f,y+half*.5f,round,round,p)
            }
        }
        BoardDisplayTechnology.LAMP->{
            // Reflector rings first, then the bulbs: clear glass when off, a warm halo and a hot filament when on.
            val ring=0xff2a2420.toInt();val glass=ColorUtils.blendARGB(0xff3a332c.toInt(),color,.12f)
            for(row in 0 until rows) for(col in 0 until cols) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                p.color=ring;c.drawCircle(cx,y,pitch*.47f,p)
                p.color=0xff15110e.toInt();c.drawCircle(cx,y,pitch*.40f,p)
                if(!lit(row,col)){p.color=glass;c.drawCircle(cx,y,pitch*.27f,p)
                    p.color=ColorUtils.setAlphaComponent(Color.WHITE,34);c.drawCircle(cx-pitch*.08f,y-pitch*.09f,pitch*.08f,p)}
            }
            p.color=ColorUtils.setAlphaComponent(color,150);p.maskFilter=BlurMaskFilter(pitch*.8f,BlurMaskFilter.Blur.NORMAL)
            for(row in 0 until rows) for(col in 0 until cols) if(lit(row,col))
                c.drawCircle(left+(col+.5f)*pitch,top+(row+.5f)*pitch,pitch*.5f,p)
            p.maskFilter=null
            val hot=ColorUtils.blendARGB(color,0xfffff7e6.toInt(),.7f)
            for(row in 0 until rows) for(col in 0 until cols) if(lit(row,col)) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                p.color=color;c.drawCircle(cx,y,pitch*.33f,p)
                p.color=hot;c.drawCircle(cx,y,pitch*.18f,p)
            }
        }
        else->{
            // Unlit lenses across the whole field the text may use: the module reads as hardware.
            val dark=ColorUtils.blendARGB(color,Color.BLACK,.86f)
            for(row in 0 until rows) for(col in 0 until cols) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                p.color=dark;c.drawCircle(cx,y,pitch*.36f,p)
                p.color=ColorUtils.setAlphaComponent(Color.WHITE,10);c.drawCircle(cx-pitch*.1f,y-pitch*.1f,pitch*.12f,p)
            }
            // Halo of the lit LEDs in one blurred pass, then lens and core.
            p.color=ColorUtils.setAlphaComponent(color,110);p.maskFilter=BlurMaskFilter(pitch*.75f,BlurMaskFilter.Blur.NORMAL)
            for(row in 0 until rows) for(col in 0 until cols) if(lit(row,col))
                c.drawCircle(left+(col+.5f)*pitch,top+(row+.5f)*pitch,pitch*.5f,p)
            p.maskFilter=null
            val core=ColorUtils.blendARGB(color,Color.WHITE,.45f)
            for(row in 0 until rows) for(col in 0 until cols) if(lit(row,col)) {
                val cx=left+(col+.5f)*pitch;val y=top+(row+.5f)*pitch
                p.color=color;c.drawCircle(cx,y,pitch*.38f,p)
                p.color=core;c.drawCircle(cx-pitch*.05f,y-pitch*.05f,pitch*.17f,p)
            }
        }
    }
}

/**
 * Split-flap text: one module per character. Like a real Solari module – a charcoal flap
 * with rounded corners in a black frame, the upper half catching the light and the lower half in
 * shade, a dark gap at the fold with the two hinge pins, and white condensed type whose lower half
 * sits a touch darker on the lower flap. The cell keeps the original width rule, so layouts stay.
 */
internal fun drawFlapText(c:Canvas,value:String,x:Float,cy:Float,width:Float,size:Float,height:Float,color:Int,background:Int,face:Typeface,bold:Boolean) {
    val upper=value.uppercase()
    // A field that is a little too narrow (a time, a line) gets slightly smaller modules before anything is cut.
    val h=min(size*1.32f,height).let {full->if(upper.isNotEmpty() && upper.length*full*.66f>width) max(full*.72f,width/(upper.length*.66f)) else full}
    val cell=h*.66f
    val count=floor(width/cell+.01f).toInt().coerceIn(1,80)
    val text=upper.let {if(it.length>count) it.take((count-1).coerceAtLeast(1))+"…" else it}
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    val tp=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface=Typeface.create(face,if(bold)Typeface.BOLD else Typeface.NORMAL);this.color=color;textAlign=Paint.Align.CENTER
        textSize=h*.74f
    }
    val base=ColorUtils.blendARGB(background,Color.WHITE,.10f)
    val upperTop=ColorUtils.blendARGB(base,Color.WHITE,.07f);val upperBottom=base
    val lowerTop=ColorUtils.blendARGB(base,Color.BLACK,.18f);val lowerBottom=ColorUtils.blendARGB(base,Color.BLACK,.08f)
    val top=cy-h/2f;val gap=max(.6f,h*.035f);val r=h*.09f
    val baseline=cy-(tp.fontMetrics.ascent+tp.fontMetrics.descent)/2f
    text.forEachIndexed {i,ch->
        val l=x+i*cell+.45f;val rgt=x+(i+1)*cell-.45f
        // Frame shadow below the module.
        p.shader=null;p.color=ColorUtils.setAlphaComponent(Color.BLACK,110);c.drawRoundRect(l,top+gap*.8f,rgt,top+h+gap*.8f,r,r,p)
        // Upper and lower flap with their own light.
        c.save();c.clipRect(l,top,rgt,cy)
        p.shader=LinearGradient(0f,top,0f,cy,upperTop,upperBottom,Shader.TileMode.CLAMP);c.drawRoundRect(l,top,rgt,top+h,r,r,p);c.restore()
        c.save();c.clipRect(l,cy,rgt,top+h)
        p.shader=LinearGradient(0f,cy,0f,top+h,lowerTop,lowerBottom,Shader.TileMode.CLAMP);c.drawRoundRect(l,top,rgt,top+h,r,r,p);c.restore()
        p.shader=null
        if(!ch.isWhitespace()) {
            val fit=min(1f,(cell*.86f)/tp.measureText(ch.toString()).coerceAtLeast(1f))
            tp.textScaleX=fit
            c.save();c.clipRect(l,top,rgt,cy);tp.color=color;c.drawText(ch.toString(),(l+rgt)/2f,baseline,tp);c.restore()
            c.save();c.clipRect(l,cy,rgt,top+h);tp.color=ColorUtils.blendARGB(color,Color.BLACK,.14f);c.drawText(ch.toString(),(l+rgt)/2f,baseline,tp);c.restore()
            tp.textScaleX=1f
        }
        // The fold: a dark gap, a thin highlight on the lower flap's edge, and the hinge pins.
        p.color=ColorUtils.blendARGB(background,Color.BLACK,.55f);c.drawRect(l,cy-gap/2f,rgt,cy+gap/2f,p)
        p.color=ColorUtils.setAlphaComponent(Color.WHITE,22);c.drawRect(l+r*.5f,cy+gap/2f,rgt-r*.5f,cy+gap/2f+max(.35f,gap*.35f),p)
        p.color=ColorUtils.blendARGB(background,Color.WHITE,.30f)
        c.drawRect(l-.2f,cy-gap*.9f,l+gap*.9f,cy+gap*.9f,p);c.drawRect(rgt-gap*.9f,cy-gap*.9f,rgt+.2f,cy+gap*.9f,p)
        if(BoardCellRecorder.recording) BoardCellRecorder.record(c,BoardCellKind.FLAP,l,top,rgt,top+h,hinge=cy,glyph=ch,technology=BoardDisplayTechnology.SPLIT_FLAP)
    }
}

/** Nixie tubes for a clock time: dark glass, the unlit digit stack and one glowing numeral. */
internal fun drawNixieTime(c:Canvas,value:String,x:Float,cy:Float,height:Float,color:Int) {
    val tube=height*.62f;val gap=height*.08f
    var xx=x;val top=cy-height/2f
    value.forEach {ch->
        if(ch==':') { drawNeonColon(c,xx+gap,cy,height,color);xx+=gap*2;return@forEach }
        drawNixieTube(c,RectF(xx,top,xx+tube,top+height),ch,color)
        xx+=tube+gap
    }
}

/** Two small neon lamps between hours and minutes. */
internal fun drawNeonColon(c:Canvas,x:Float,cy:Float,height:Float,color:Int) {
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    p.color=ColorUtils.setAlphaComponent(color,150);p.maskFilter=BlurMaskFilter(max(.5f,height*.06f),BlurMaskFilter.Blur.NORMAL)
    c.drawCircle(x,cy-height*.12f,height*.05f,p);c.drawCircle(x,cy+height*.12f,height*.05f,p)
    p.maskFilter=null;p.color=ColorUtils.blendARGB(color,Color.WHITE,.35f)
    c.drawCircle(x,cy-height*.12f,height*.026f,p);c.drawCircle(x,cy+height*.12f,height*.026f,p)
}

/**
 * Build 160 · one real nixie tube in [r]: a smoky glass cylinder with a domed top on a black socket, the anode mesh in
 * front, the stacked cathode wires behind, and the numeral [ch] glowing through the neon ([lit] false: a dim glow, as a
 * cancelled time). Recorded as a tube cell for the transition.
 */
internal fun drawNixieTube(c:Canvas,r:RectF,ch:Char,color:Int,lit:Boolean=true) {
    val height=r.height();val tube=r.width();val l=r.left;val right=r.right;val top=r.top;val cx=r.centerX()
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    val tp=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface=Typeface.create(Typeface.SERIF,Typeface.NORMAL);textAlign=Paint.Align.CENTER
        textSize=min(height*.64f,tube*1.05f)
        style=Paint.Style.STROKE;strokeWidth=max(.7f,textSize*.066f);strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND
    }
    val glassBottom=top+height*.88f
    val glass=Path().apply {
        addRoundRect(RectF(l,top,right,glassBottom),floatArrayOf(tube*.5f,tube*.5f,tube*.5f,tube*.5f,tube*.1f,tube*.1f,tube*.1f,tube*.1f),Path.Direction.CW)
    }
    // Socket.
    p.shader=LinearGradient(0f,glassBottom-height*.02f,0f,top+height,0xff1c1814.toInt(),0xff050403.toInt(),Shader.TileMode.CLAMP)
    c.drawRoundRect(l-tube*.04f,glassBottom-height*.03f,right+tube*.04f,top+height,tube*.08f,tube*.08f,p);p.shader=null
    // Inside of the tube.
    p.shader=RadialGradient(cx,r.centerY(),tube*.8f,intArrayOf(ColorUtils.blendARGB(0xff120b07.toInt(),color,if(lit).10f else .03f),0xff0a0705.toInt()),
        null,Shader.TileMode.CLAMP)
    c.drawPath(glass,p);p.shader=null
    c.save();c.clipPath(glass)
    val baseline=top+height*.44f-(tp.fontMetrics.ascent+tp.fontMetrics.descent)/2f
    // The stacked cathodes, unlit: thin grey wires one behind the other.
    tp.color=ColorUtils.setAlphaComponent(0xff9a8a78.toInt(),34)
    for(d in charArrayOf('0','8','3','6'))c.drawText(d.toString(),cx,baseline,tp)
    if(ch!=' ') {
        // The lit numeral: neon glow, the orange discharge and its hotter core.
        val w0=tp.strokeWidth
        tp.color=ColorUtils.setAlphaComponent(color,if(lit)170 else 60);tp.maskFilter=BlurMaskFilter(max(.5f,height*.09f),BlurMaskFilter.Blur.NORMAL)
        tp.strokeWidth=w0*2.2f;c.drawText(ch.toString(),cx,baseline,tp)
        tp.maskFilter=null;tp.strokeWidth=w0;tp.color=if(lit)color else ColorUtils.blendARGB(0xff3a2c22.toInt(),color,.45f)
        c.drawText(ch.toString(),cx,baseline,tp)
        if(lit){tp.strokeWidth=w0*.42f;tp.color=ColorUtils.blendARGB(color,0xfffff1d6.toInt(),.55f);c.drawText(ch.toString(),cx,baseline,tp)}
        tp.strokeWidth=w0
    }
    // The anode mesh in front: a fine honeycomb of diagonal wires.
    p.color=ColorUtils.setAlphaComponent(0xff201a14.toInt(),85);p.strokeWidth=max(.25f,height*.008f);p.style=Paint.Style.STROKE
    val step=max(1.4f,tube*.11f)
    var k=-height;while(k<tube+height){c.drawLine(l+k,top,l+k+height*.6f,glassBottom,p);c.drawLine(l+k+height*.6f,top,l+k,glassBottom,p);k+=step}
    p.style=Paint.Style.FILL
    c.restore()
    // The glass: reflections on the cylinder and its outline.
    p.shader=LinearGradient(l,0f,right,0f,intArrayOf(0x00ffffff,0x30ffffff,0x06ffffff,0x00ffffff,0x14ffffff,0x00ffffff),
        floatArrayOf(0f,.14f,.3f,.62f,.84f,1f),Shader.TileMode.CLAMP)
    c.drawPath(glass,p);p.shader=null
    p.style=Paint.Style.STROKE;p.strokeWidth=max(.4f,height*.012f);p.color=0x38ffe8d0
    c.drawPath(glass,p);p.style=Paint.Style.FILL
    if(BoardCellRecorder.recording) BoardCellRecorder.record(c,BoardCellKind.TUBE,r.left,r.top,r.right,r.bottom,technology=BoardDisplayTechnology.NIXIE)
}

/** Width the nixie row needs for [value] at [height]. */
internal fun nixieWidth(value:String,height:Float)=value.sumOf {if(it==':')(height*.16f).toDouble() else (height*.70f).toDouble()}.toFloat()

/** Static glass/paper materials of the build 81 technologies; false = not one of them. */
internal fun drawTechnologyGlass(c:Canvas,technology:BoardDisplayTechnology,w:Float,h:Float,bg:Int,signal:Int):Boolean {
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    when(technology) {
        BoardDisplayTechnology.LED_MATRIX,BoardDisplayTechnology.FLIP_DOT->{
            p.shader=LinearGradient(0f,0f,0f,h,ColorUtils.blendARGB(bg,Color.WHITE,.03f),ColorUtils.blendARGB(bg,Color.BLACK,.25f),Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,w,h,p)
        }
        BoardDisplayTechnology.SPLIT_FLAP->{
            p.color=bg;c.drawRect(0f,0f,w,h,p)
        }
        BoardDisplayTechnology.SEGMENT_LED->{
            p.shader=LinearGradient(0f,0f,w*.3f,h,ColorUtils.blendARGB(bg,signal,.06f),bg,Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,w,h,p)
        }
        BoardDisplayTechnology.E_INK->{
            p.shader=LinearGradient(0f,0f,w,h,ColorUtils.blendARGB(bg,Color.WHITE,.25f),ColorUtils.blendARGB(bg,Color.BLACK,.05f),Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,w,h,p);p.shader=null
            // Fixed paper grain: a deterministic sprinkle, bounded.
            p.color=0x0f000000
            var i=0;while(i<900){val gx=((i*7919)%997)/997f*w;val gy=((i*104729)%991)/991f*h;c.drawRect(gx,gy,gx+.6f,gy+.6f,p);i++}
        }
        BoardDisplayTechnology.NIXIE->{
            p.shader=RadialGradient(w*.5f,h*.45f,max(w,h)*.7f,intArrayOf(ColorUtils.blendARGB(bg,signal,.08f),bg,Color.BLACK),
                floatArrayOf(0f,.6f,1f),Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,w,h,p)
        }
        BoardDisplayTechnology.PLASMA->{
            p.shader=LinearGradient(0f,0f,0f,h,ColorUtils.blendARGB(bg,signal,.07f),bg,Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,w,h,p);p.shader=null
            p.color=0x10000000;var y=1f;while(y<h){c.drawRect(0f,y,w,y+.5f,p);y+=2f}
        }
        else->return false
    }
    p.shader=null
    return true
}
