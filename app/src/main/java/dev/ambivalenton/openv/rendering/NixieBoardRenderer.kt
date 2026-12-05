// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import kotlin.math.*

data class NixieClockLayout(val tubes:List<RectF>,val colonX:Float)
fun nixieClockLayout(left:Float,top:Float,width:Float,height:Float):NixieClockLayout {
    val gap=maxOf(1f,height*.055f);val colon=maxOf(3f,height*.18f)
    val cell=((width-2*gap-colon)/4).coerceAtLeast(1f)
    val starts=listOf(left,left+cell+gap,left+2*cell+gap+colon,left+3*cell+2*gap+colon)
    return NixieClockLayout(starts.map {RectF(it,top,it+cell,top+height)},left+2*cell+gap+colon/2)
}

/** Four cathodes, one measured digit per tube. The colon never consumes a digit cell.
 * Text and glow are clipped to their tube; narrow widgets retain one clear information baseline. */
fun drawNixieDepartureRow(canvas:Canvas,row:Departure,left:Float,top:Float,width:Float,height:Float,
    colors:BoardColors,fontScale:Float,compact:Boolean,customTypeface:Typeface?=null) {
    val ink=colors.foreground.toInt();val accent=colors.accent.toInt()
    fun alpha(c:Int,a:Int)=(c and 0xffffff) or (a.coerceIn(0,255) shl 24)
    val clockWidth=minOf(maxOf(68f,height*1.8f),width*.36f)
    val tubeHeight=(height-6).coerceIn(8f,48f*fontScale.coerceIn(1f,2f))
    val geometry=nixieClockLayout(left,top+(height-tubeHeight)/2,clockWidth,tubeHeight)
    val digits=clockTime(row.time).filter {it.isDigit()}.takeLast(4).padStart(4,'0')
    // Build 160: real tubes (glass, mesh, stacked cathodes, neon glow) and two neon lamps as the colon.
    geometry.tubes.forEachIndexed {i,r-> drawNixieTube(canvas,r,digits[i],ink,!row.delay.cancelled)}
    val centre=top+height/2
    drawNeonColon(canvas,geometry.colonX,centre,tubeHeight,if(row.delay.cancelled) alpha(ink,120) else ink)
    val x=left+clockWidth+8f;val available=(left+width-x).coerceAtLeast(1f)
    fun label(value:String,cy:Float,size:Float,color:Int,maxHeight:Float,bold:Boolean) {
        val p=TextPaint(Paint.ANTI_ALIAS_FLAG).apply {this.color=color;textSize=size;typeface=Typeface.create(customTypeface?:Typeface.create("sans-serif-condensed",Typeface.NORMAL),if(bold) Typeface.BOLD else Typeface.NORMAL)}
        val fh=p.fontMetrics.descent-p.fontMetrics.ascent
        if(fh>maxHeight) p.textSize*=maxHeight/fh
        val fitted=TextUtils.ellipsize(value,p,available,TextUtils.TruncateAt.END).toString()
        canvas.save();canvas.clipRect(x,top,left+width,top+height)
        canvas.drawText(fitted,x,cy-(p.fontMetrics.ascent+p.fontMetrics.descent)/2,p);canvas.restore()
    }
    val status=if(row.delay.cancelled) tr("Fällt aus") else row.delay.minutes?.takeIf {it>0}?.let {"+$it"}.orEmpty()
    // Operational status precedes the ellipsized destination, including in small widgets.
    if(compact) label(listOf(row.lineName,status,row.destination).filter {it.isNotBlank()}.joinToString(" · "),centre,11*fontScale,accent,height-3,true)
    else {
        // Build 161: the destination is the larger of the two lines (it was 10 sp beside 12 sp, hard to read on a phone).
        label(listOf(row.lineName,status).filter {it.isNotBlank()}.joinToString(" · "),top+height*.29f,11.5f*fontScale,accent,height*.38f,true)
        label(row.destination,top+height*.71f,13.5f*fontScale,ink,height*.46f,false)
    }
}
