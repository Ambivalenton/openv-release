// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import dev.ambivalenton.openv.data.model.Trip
import dev.ambivalenton.openv.data.model.TripSegment

/** Walks up to and including this duration never show a time of their own: the vehicle time next to
 * them is the one that matters. Display only: the walk keeps its full duration in every reachability
 * and transfer calculation. */
const val SHORT_WALK_LABEL_MILLIS=3*60_000L

fun TripSegment.isShortWalkForLabels()=isWalk && endTime-startTime<=SHORT_WALK_LABEL_MILLIS

/**
 * How a time of the comparison chart is drawn.
 *
 * [ABOVE_BAR] and [BELOW_BAR] are chips welded to the edge of a short bar (departure above, arrival
 * below). [INSIDE] is frameless text at the top or bottom inside a bar that has room for both times and
 * its line name ([timelineBarHoldsClocks]). [WALK_TOP] and [WALK_BOTTOM] are times written into a walk's
 * liquid frame ([TimelineWalkFrame]): at its top the start of walking or the arrival it continues, at its
 * bottom the departure it leads to or the arrival at the destination.
 */
enum class TimelineClockPlacement { ABOVE_BAR,BELOW_BAR,INSIDE,WALK_TOP,WALK_BOTTOM;
    /** Written into a walk frame instead of a chip of its own. */
    val inWalk get()=this==WALK_TOP || this==WALK_BOTTOM
}

/** One time of a column. Positions are relative to the trip start; [topDp] is the top of a box of
 * [timelineClockHeight]. [segmentIndex] is the segment the time belongs to (its colours), [walking] marks
 * the start or end of a walk without a vehicle, [walkIndex] the walk whose frame holds the time. */
data class TimelineClockLabel(val key:String,val segmentIndex:Int,val time:Long,val topDp:Float,
    val walking:Boolean=false,val insideVehicle:Boolean=false,
    val placement:TimelineClockPlacement=TimelineClockPlacement.INSIDE,val walkIndex:Int?=null)

/**
 * A walk in the comparison chart (build 175): a time frame that follows the walk on the time axis
 * instead of a line of footprints or a wave. A free edge can grow to make the frame at least one clock high.
 * An edge that meets a bar (within one clock height) is welded to it: it starts at the bar
 * edge, and in filled bar styles it continues underneath the bar. [barAbove] and [barBelow] are the
 * welded bars.
 */
data class TimelineWalkFrame(val segmentIndex:Int,val topDp:Float,val bottomDp:Float,
    val barAbove:Int?=null,val barBelow:Int?=null)

internal data class TimelineAxisSpan(val top: Float, val bottom: Float) {
    val height get() = bottom - top
}

/**
 * Give a short walk room for a clock by growing its free edge(s). The attachment strengths can also
 * be fractional while an edge joins or leaves a ride. All distances must use the same units.
 */
internal fun fitTimelineWalk(
    top: Float,
    bottom: Float,
    minHeight: Float,
    attachTop: Float,
    attachBottom: Float,
): TimelineAxisSpan {
    val minimum = minHeight * (1f - minOf(attachTop, attachBottom))
    val extra = (minimum - (bottom - top)).coerceAtLeast(0f)
    val growthAbove = extra * (1f + attachBottom - attachTop) / 2f
    return TimelineAxisSpan(top - growthAbove, bottom + (extra - growthAbove))
}

/** Everything a column shows besides its bars. */
data class TimelineColumnLayout(val labels:List<TimelineClockLabel>,val frames:List<TimelineWalkFrame>)

/** Box height of one clock in dp; the chip with its padding fits exactly into it at 100 %. */
fun timelineClockHeight(fontScale:Float)=20f*fontScale

/** A bar this long holds its departure and arrival time inside (top and bottom) and keeps
 * the line name in between; shorter bars show the times as chips outside. */
fun timelineBarHoldsClocks(heightDp:Float,fontScale:Float)=heightDp>=timelineClockHeight(fontScale)*3

fun timelineClockLabels(trip:Trip,minuteDp:Float,fontScale:Float):List<TimelineClockLabel> =
    timelineColumnLayout(trip,minuteDp,fontScale).labels

fun timelineWalkFrames(trip:Trip,minuteDp:Float,fontScale:Float):List<TimelineWalkFrame> =
    timelineColumnLayout(trip,minuteDp,fontScale).frames

/**
 * Times and walk frames of one column at [minuteDp] dp per minute.
 *
 * Vehicle times take precedence: a long bar carries both inside; a short bar gets chips, unless a walk
 * frame is welded to that edge, which then holds the time. A frame shows two times only when it is at
 * least two clocks high; otherwise the vehicle time wins (between two vehicle times the departure, the
 * next thing to catch). Where nothing fits, the time is left out as before rather than overlapping.
 */
fun timelineColumnLayout(trip:Trip,minuteDp:Float,fontScale:Float):TimelineColumnLayout {
    val segments=trip.segments
    if(segments.isEmpty()) return TimelineColumnLayout(emptyList(),emptyList())
    val height=timelineClockHeight(fontScale)
    fun offset(time:Long)=((time-trip.startTime)/60_000.0*minuteDp).toFloat()
    val inside=BooleanArray(segments.size) {i ->
        !segments[i].isWalk && timelineBarHoldsClocks(offset(segments[i].endTime)-offset(segments[i].startTime),fontScale)
    }
    fun vehicleAt(i:Int)=i.takeIf {segments.getOrNull(it)?.isWalk==false}
    val frames=mutableListOf<TimelineWalkFrame>()
    val walkLabels=mutableListOf<TimelineClockLabel>()
    /** Vehicle edges a frame is welded to: their time belongs to the frame, shown there or left out. */
    val weldedStarts=mutableSetOf<Int>();val weldedEnds=mutableSetOf<Int>()
    segments.forEachIndexed {index,walk ->
        if(!walk.isWalk) return@forEachIndexed
        val above=vehicleAt(index-1);val below=vehicleAt(index+1)
        val weldTop=above!=null && offset(walk.startTime)-offset(segments[above].endTime)<height
        val weldBottom=below!=null && offset(segments[below].startTime)-offset(walk.endTime)<height
        val topTime=if(weldTop) segments[above!!].endTime else walk.startTime
        val bottomTime=if(weldBottom) segments[below!!].startTime else walk.endTime
        val anchorTop = offset(topTime)
        val anchorBottom = offset(bottomTime)
        val (top, bottom) = fitTimelineWalk(anchorTop, anchorBottom, height,
            if (weldTop) 1f else 0f, if (weldBottom) 1f else 0f)
        // A frame between welded bars can grow under them. Only the gap is free for its times.
        val room=if(weldTop && weldBottom) anchorBottom-anchorTop else bottom-top
        if(weldTop) weldedEnds+=above!!
        if(weldBottom) weldedStarts+=below!!
        frames+=TimelineWalkFrame(index,top,bottom,above.takeIf {weldTop},below.takeIf {weldBottom})
        val upper=when {
            weldTop && !inside[above!!] -> TimelineClockLabel("ride-end-$above",above,segments[above].endTime,top,
                placement=TimelineClockPlacement.WALK_TOP,walkIndex=index)
            index==0 && !walk.isShortWalkForLabels() -> TimelineClockLabel("walk-start",index,walk.startTime,top,walking=true,
                placement=TimelineClockPlacement.WALK_TOP,walkIndex=index)
            else -> null
        }
        val lower=when {
            weldBottom && !inside[below!!] -> TimelineClockLabel("ride-start-$below",below,segments[below].startTime,bottom-height,
                placement=TimelineClockPlacement.WALK_BOTTOM,walkIndex=index)
            index==segments.lastIndex && !walk.isShortWalkForLabels() -> TimelineClockLabel("walk-end",index,walk.endTime,bottom-height,
                walking=true,placement=TimelineClockPlacement.WALK_BOTTOM,walkIndex=index)
            else -> null
        }
        // A small tolerance: a frame grown to exactly one clock height must not lose its time to rounding.
        when {
            upper!=null && lower!=null && room>=height*2+2f-.01f -> {walkLabels+=upper;walkLabels+=lower}
            room<height-.01f -> Unit
            upper!=null && lower!=null -> walkLabels+=if(upper.walking && !lower.walking) lower
                else if(lower.walking && !upper.walking) upper else if(upper.walking) upper else lower
            else -> listOfNotNull(upper,lower).forEach {walkLabels+=it}
        }
    }
    fun free(top:Float)=frames.none {top<it.bottomDp-.01f && top+height>it.topDp+.01f}
    val vehicles=buildList {
        segments.forEachIndexed {index,segment ->
            if(segment.isWalk) return@forEachIndexed
            val y=offset(segment.startTime);val end=offset(segment.endTime)
            if(inside[index]) {
                add(TimelineClockLabel("ride-start-$index",index,segment.startTime,y+2f,insideVehicle=true))
                add(TimelineClockLabel("ride-end-$index",index,segment.endTime,end-height,insideVehicle=true))
                return@forEachIndexed
            }
            // A direct transfer without a walk: both chips need room, or neither is shown.
            val previous=vehicleAt(index-1);val next=vehicleAt(index+1)
            if(index !in weldedStarts && (previous==null || y-offset(segments[previous].endTime)>=height*2) && free(y-height))
                add(TimelineClockLabel("ride-start-$index",index,segment.startTime,y-height,placement=TimelineClockPlacement.ABOVE_BAR))
            if(index !in weldedEnds && (next==null || offset(segments[next].startTime)-end>=height*2) && free(end))
                add(TimelineClockLabel("ride-end-$index",index,segment.endTime,end,placement=TimelineClockPlacement.BELOW_BAR))
        }
    }
    return TimelineColumnLayout(vehicles+walkLabels,frames)
}
