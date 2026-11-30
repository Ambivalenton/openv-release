// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.*
import kotlin.random.Random

internal data class PaletteSpot(val x:Float,val y:Float,val radius:Float)
internal data class MixingPalettePlacement(val bounds:Rect,val anchor:Offset,val wide:Boolean)
internal fun mixingPaletteHole(count:Int,wide:Boolean=false)=Offset(if(wide).93f else .90f,if(wide).86f else .91f)

/*
 * Build 140 · the wells fill the whole palette in a gentle honeycomb – however many colours a design has (the timeline
 * has nine line colours) – and the two special wells, "Farben zurücksetzen" and the larger "Überall", have a row of
 * their own along the lower edge (portrait) or a column at the side (landscape), clear of the thumb hole. All colour
 * wells share one size, so their labels can share one size and one distance from the rim.
 */
private data class PaletteGrid(val cols:Int,val rows:Int)
private fun paletteGrid(fields:Int,wide:Boolean):PaletteGrid {
    val n=fields.coerceAtLeast(1)
    val cols=if(wide) when{n<=3->n;n<=8->(n+1)/2;else->(n+2)/3} else when{n<=2->n;n<=4->2;n<=9->3;else->4}
    return PaletteGrid(cols,(n+cols-1)/cols)
}
private const val FIELD_TOP=.09f
private const val FIELD_BOTTOM=.67f
private const val WIDE_FIELD_RIGHT=.75f

/** Height / width of the palette for [fields] colour wells: the honeycomb cells come out nearly round. */
internal fun mixingPaletteAspect(fields:Int,wide:Boolean=false):Float {
    val grid=paletteGrid(fields,wide)
    return if(wide) (.62f+.05f*(grid.rows-1)).coerceIn(.58f,.74f)
        else (grid.rows*(.78f/grid.cols)/(FIELD_BOTTOM-FIELD_TOP)*.92f).coerceIn(1.12f,1.55f)
}

/**
 * Spots in palette units (x and the radius as parts of the width, y as part of the height): first the [fields] colour
 * wells in their order, then the reset well, then – with [spread] – the "Überall" well.
 */
internal fun mixingPaletteLayout(fields:Int,spread:Boolean,seed:Int,wide:Boolean=false):List<PaletteSpot> {
    val aspect=mixingPaletteAspect(fields,wide)
    val grid=paletteGrid(fields,wide)
    val random=Random(seed)
    fun jitter()=(random.nextFloat()*2-1)*.005f
    val spots=mutableListOf<PaletteSpot>()
    if(!wide) {
        val cellW=.78f/grid.cols
        val cellH=(FIELD_BOTTOM-FIELD_TOP)*aspect/grid.rows
        val radius=(minOf(cellW,cellH)*.43f).coerceAtMost(.17f)
        for(i in 0 until fields) {
            val row=i/grid.cols;val inRow=minOf(grid.cols,fields-row*grid.cols);val col=i%grid.cols
            // A full row of an odd number sits a little to the side: the honeycomb.
            val shift=if(inRow==grid.cols && grid.rows>1 && row%2==1) cellW*.12f else if(inRow==grid.cols && grid.rows>1) -cellW*.06f else 0f
            val x=.5f-inRow*cellW/2+cellW*(col+.5f)+shift+jitter()
            val y=FIELD_TOP+(FIELD_BOTTOM-FIELD_TOP)*(row+.5f)/grid.rows+jitter()
            spots+=PaletteSpot(x,y,radius)
        }
        val special=(radius*1.02f).coerceIn(.11f,.125f)
        spots+=PaletteSpot(.30f,.80f,special)
        if(spread) spots+=PaletteSpot(.63f,.80f,(special*1.16f).coerceAtMost(.145f))
    } else {
        val cellW=(WIDE_FIELD_RIGHT-.06f)/grid.cols
        val cellH=.72f*aspect/grid.rows
        val radius=(minOf(cellW,cellH)*.42f).coerceAtMost(.12f)
        for(i in 0 until fields) {
            val row=i/grid.cols;val inRow=minOf(grid.cols,fields-row*grid.cols);val col=i%grid.cols
            val x=.06f+(WIDE_FIELD_RIGHT-.06f)/2-inRow*cellW/2+cellW*(col+.5f)+jitter()
            val y=.14f+.72f*(row+.5f)/grid.rows+jitter()
            spots+=PaletteSpot(x,y,radius)
        }
        val special=radius.coerceIn(.07f,.085f)
        if(spread) spots+=PaletteSpot(.865f,.27f,(special*1.16f).coerceAtMost(.10f))
        spots.add(fields,PaletteSpot(.865f,if(spread).64f else .40f,special))
    }
    return spots
}

/** The grip, rather than the centre of the overlay, is anchored to the actual FAB. */
internal fun mixingPalettePlacement(width:Float,height:Float,fab:Rect,count:Int,clearance:Float,density:Float):MixingPalettePlacement{
    val wide=width>height;val hole=mixingPaletteHole(count,wide);val aspect=mixingPaletteAspect(count,wide)
    val anchor=fab.center
    val safe=Rect(12*density,54*density,width-12*density,height-clearance-8*density)
    val maxWidth=minOf((anchor.x-safe.left)/hole.x,(safe.right-anchor.x)/(1-hole.x),
        (anchor.y-safe.top)/hole.y/aspect,(safe.bottom-anchor.y)/(1-hole.y)/aspect,width-24*density)
    val w=maxWidth.coerceAtLeast(1f);val h=w*aspect
    val left=anchor.x-hole.x*w;val top=anchor.y-hole.y*h
    return MixingPalettePlacement(Rect(left,top,left+w,top+h),anchor,wide)
}
internal fun mixingPaletteHoleRadius(w:Float,h:Float,density:Float)=minOf(22*density,w*.07f,h*.10f)

/** Smooth cubic silhouette and an actual transparent grip; both animate from the FAB. */
internal fun mixingPalettePath(width:Float,height:Float,progress:Float,wide:Boolean,count:Int,holeRadius:Float=mixingPaletteHoleRadius(width,height,1f)):Path{
    val end=listOf(Offset(.58f,.005f),Offset(.85f,.035f),Offset(.98f,.20f),Offset(1f,.45f),Offset(.998f,.72f),Offset(.985f,.90f),Offset(.90f,.985f),Offset(.64f,1f),Offset(.32f,.97f),Offset(.10f,.86f),Offset(.005f,.65f),Offset(.005f,.39f),Offset(.09f,.15f),Offset(.31f,.025f))
    val points=end.map{e->
        val angle=atan2(e.y-.5f,e.x-.5f)
        val sx=cos(angle).let{sign(it)*abs(it).pow(.63f)}*.5f+.5f
        val sy=sin(angle).let{sign(it)*abs(it).pow(.63f)}*.5f+.5f
        Offset((sx+(e.x-sx)*progress)*width,(sy+(e.y-sy)*progress)*height)
    }
    val path=Path()
    points.forEachIndexed{i,p->val before=points[(i+points.size-1)%points.size];val next=points[(i+1)%points.size];val after=points[(i+2)%points.size]
        if(i==0)path.moveTo(p.x,p.y)
        path.cubicTo(p.x+(next.x-before.x)/6,p.y+(next.y-before.y)/6,next.x-(after.x-p.x)/6,next.y-(after.y-p.y)/6,next.x,next.y)
    };path.close()
    val q=mixingPaletteHole(count,wide);val hole=Offset(.5f+(q.x-.5f)*progress,.5f+(q.y-.5f)*progress)
    path.fillType=Path.FillType.EVEN_ODD
    path.addCircle(hole.x*width,hole.y*height,holeRadius*((progress-.5f)/.5f).coerceIn(0f,1f),Path.Direction.CW)
    return path
}
