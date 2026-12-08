// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Times in the comparison chart. Vehicle times are chips welded to their bar or text inside a long bar.
 * Build 175: a walk is a liquid time frame as long as the walk (at least one clock high); where it meets
 * a bar, the bar's time is written into the frame at exactly the place its chip had.
 */
class Build73ChartClockTest {
    private val a = Location("A", "a", 51.0, 7.0)
    private val b = a.copy(name = "B", id = "b", longitude = 7.01)
    private val t = 1_800_000_000_000L
    private val minute = 60_000L
    private val scale = 3.4f
    private fun leg(id: String, start: Long, minutes: Int, type: LineType) =
        TripSegment(id, a, b, start, start + minutes * minute, type, if (type == LineType.WALK) "Fußweg" else "RE3")
    private fun route(walkBefore: Int, ride: Int = 16, walkAfter: Int = walkBefore): Trip {
        val rideStart = t + walkBefore * minute
        return Trip("r", listOfNotNull(
            leg("lead", t, walkBefore, LineType.WALK).takeIf { walkBefore > 0 },
            leg("ride", rideStart, ride, LineType.REGIONAL),
            leg("tail", rideStart + ride * minute, walkAfter, LineType.WALK).takeIf { walkAfter > 0 },
        ), "test", t)
    }
    private fun offset(trip: Trip, time: Long, s: Float = scale) = ((time - trip.startTime) / 60_000.0 * s).toFloat()

    @Test fun aShortBarWithoutWalksCarriesWeldedChips() {
        for (font in listOf(.85f, 1f, 1.6f, 2f)) {
            val trip = route(0, ride = 12)
            val ride = trip.segments.single()
            val labels = timelineClockLabels(trip, scale, font)
            val height = timelineClockHeight(font)
            val departure = labels.single { it.key == "ride-start-0" }
            val arrival = labels.single { it.key == "ride-end-0" }
            assertEquals(TimelineClockPlacement.ABOVE_BAR, departure.placement)
            assertEquals(TimelineClockPlacement.BELOW_BAR, arrival.placement)
            assertEquals("departure chip ends at the bar top", offset(trip, ride.startTime), departure.topDp + height, .001f)
            assertEquals("arrival chip starts at the bar bottom", offset(trip, ride.endTime), arrival.topDp, .001f)
            assertTrue(timelineWalkFrames(trip, scale, font).isEmpty())
        }
    }

    @Test fun aWalkWeldedToAShortBarHoldsItsTimeWhereTheChipWas() {
        for (font in listOf(.85f, 1f, 1.6f, 2f)) {
            val trip = route(20, ride = 12)
            val ride = trip.segments[1]
            val layout = timelineColumnLayout(trip, scale, font)
            val height = timelineClockHeight(font)
            val departure = layout.labels.single { it.key == "ride-start-1" }
            val arrival = layout.labels.single { it.key == "ride-end-1" }
            assertEquals(TimelineClockPlacement.WALK_BOTTOM, departure.placement)
            assertEquals(TimelineClockPlacement.WALK_TOP, arrival.placement)
            assertEquals(0, departure.walkIndex); assertEquals(2, arrival.walkIndex)
            assertEquals("departure at the bar top", offset(trip, ride.startTime), departure.topDp + height, .001f)
            assertEquals("arrival at the bar bottom", offset(trip, ride.endTime), arrival.topDp, .001f)
            val (lead, tail) = layout.frames
            assertEquals(1, lead.barBelow); assertNull(lead.barAbove)
            assertEquals(1, tail.barAbove); assertNull(tail.barBelow)
            assertEquals("the lead frame ends at the bar", offset(trip, ride.startTime), lead.bottomDp, .001f)
            assertEquals("the tail frame starts at the bar", offset(trip, ride.endTime), tail.topDp, .001f)
            // 20 minutes are 68 dp: room for two clocks up to 160 % type, at 200 % only the vehicle time remains.
            val twoFit = 68f >= height * 2 + 2f
            assertEquals(twoFit, layout.labels.any { it.key == "walk-start" })
            assertEquals(twoFit, layout.labels.any { it.key == "walk-end" })
            if (twoFit) {
                assertEquals(TimelineClockPlacement.WALK_TOP, layout.labels.single { it.key == "walk-start" }.placement)
                assertEquals(lead.topDp, layout.labels.single { it.key == "walk-start" }.topDp, .001f)
                assertEquals(tail.bottomDp - height, layout.labels.single { it.key == "walk-end" }.topDp, .001f)
            }
        }
    }

    @Test fun longBarsCarryBothTimesInsideAndTheirWalksStayFramesWithoutThem() {
        for (font in listOf(.85f, 1f, 1.6f)) {
            val trip = route(20, ride = 30)
            val ride = trip.segments[1]
            val height = timelineClockHeight(font)
            val labels = timelineClockLabels(trip, scale, font)
            val departure = labels.single { it.key == "ride-start-1" }
            val arrival = labels.single { it.key == "ride-end-1" }
            assertEquals(TimelineClockPlacement.INSIDE, departure.placement)
            assertEquals(TimelineClockPlacement.INSIDE, arrival.placement)
            assertTrue(departure.insideVehicle && arrival.insideVehicle)
            assertEquals("top row inside the bar", offset(trip, ride.startTime) + 2f, departure.topDp, .001f)
            assertEquals("bottom row inside the bar", offset(trip, ride.endTime) - height, arrival.topDp, .001f)
            assertTrue(labels.none { it.placement == TimelineClockPlacement.ABOVE_BAR || it.placement == TimelineClockPlacement.BELOW_BAR })
            // The walks keep their own times in their frames.
            assertEquals(setOf("walk-start", "walk-end"), labels.filter { it.placement.inWalk }.map { it.key }.toSet())
        }
        // At 200 % type the same bar is too short for two rows and a name: its departure moves into the walk frame.
        val big = timelineClockLabels(route(20, ride = 30), scale, 2f)
        assertEquals(TimelineClockPlacement.WALK_BOTTOM, big.single { it.key == "ride-start-1" }.placement)
        // A short walk before a long bar is one clock high and ends at the bar, without a time of its own.
        val short = route(2, ride = 30)
        val ride = short.segments[1]
        val frame = timelineWalkFrames(short, scale, 1f).single { it.segmentIndex == 0 }
        assertEquals(offset(short, ride.startTime), frame.bottomDp, .001f)
        assertEquals(frame.bottomDp - timelineClockHeight(1f), frame.topDp, .001f)
        assertEquals(ride.startTime, frame.topTime)
        assertTrue(timelineClockLabels(short, scale, 1f).none { it.walking })
    }

    @Test fun walksAreAsLongAsTheirTimeButAtLeastOneClock() {
        for (s in listOf(1.2f, 2.6f, scale, 6f)) for (minutes in listOf(2, 7, 15, 30)) {
            val trip = route(minutes, ride = 12)
            val frame = timelineWalkFrames(trip, s, 1f).first()
            assertEquals("scale $s, $minutes min", maxOf(minutes * s, timelineClockHeight(1f)), frame.bottomDp - frame.topDp, .001f)
        }
        // The column's lead is set by its highest element: here the walk frame reaching above the trip start.
        val trip = route(2)
        val extent = timelineColumnExtent(trip, scale, 1f)
        assertEquals(timelineClockHeight(1f) - 2 * scale, extent.lead, .001f)
    }

    @Test fun aTransferWalkCoversItsWalkNotTheWaitingTime() {
        val first = leg("one", t, 20, LineType.REGIONAL)
        val walk = leg("walk", first.endTime, 2, LineType.WALK)
        val second = leg("two", walk.endTime + 18 * minute, 20, LineType.SUBURBAN)
        val trip = Trip("transfer", listOf(first, walk, second), "test", t)
        val frame = timelineWalkFrames(trip, scale, 1f).single()
        // Welded to the first bar, one clock high; the 18 minutes of waiting stay empty.
        assertEquals(0, frame.barAbove); assertNull(frame.barBelow)
        assertEquals(offset(trip, first.endTime), frame.topDp, .001f)
        assertEquals(frame.topDp + timelineClockHeight(1f), frame.bottomDp, .001f)
        assertTrue(frame.bottomDp < offset(trip, second.startTime))
        // A walk that ends right at the next bar is welded to both.
        val tight = Trip("tight", listOf(first, walk, second.copy(startTime = walk.endTime + minute, endTime = walk.endTime + 21 * minute)), "test", t)
        val welded = timelineWalkFrames(tight, scale, 1f).single()
        assertEquals(0, welded.barAbove); assertEquals(2, welded.barBelow)
        // Long bars carry their times inside, nothing is drawn between them but the frame.
        val inside = timelineClockLabels(tight, scale, 1f)
        assertTrue(inside.all { it.placement == TimelineClockPlacement.INSIDE })
    }

    @Test fun betweenTwoShortBarsTheFrameShowsBothTimesOnlyWithRoomAndPrefersTheDeparture() {
        fun transfer(walkMinutes: Int): Trip {
            val first = leg("one", t, 6, LineType.BUS)
            val walk = leg("walk", first.endTime, walkMinutes, LineType.WALK)
            return Trip("x$walkMinutes", listOf(first, walk, leg("two", walk.endTime, 6, LineType.TRAM)), "test", t)
        }
        val roomy = timelineClockLabels(transfer(14), scale, 1f).filter { it.placement.inWalk }
        assertEquals(setOf("ride-end-0", "ride-start-2"), roomy.map { it.key }.toSet())
        val tight = timelineClockLabels(transfer(8), scale, 1f).filter { it.placement.inWalk }
        assertEquals(listOf("ride-start-2"), tight.map { it.key })
        assertEquals(TimelineClockPlacement.WALK_BOTTOM, tight.single().placement)
        // Squeezed below one clock: the frame stays (under the bars), the times are left out.
        assertTrue(timelineClockLabels(transfer(3), scale, 1f).none { it.placement.inWalk })
        assertEquals(1, timelineWalkFrames(transfer(3), scale, 1f).size)
    }

    @Test fun timesNeverCollideAndFrameTimesStayInsideTheirFrame() {
        for (font in listOf(1f, 1.6f, 2f)) for (walk in 1..30) for (ride in listOf(4, 12, 30)) {
            val trip = route(walk, ride = ride)
            val layout = timelineColumnLayout(trip, scale, font)
            val height = timelineClockHeight(font)
            val boxes = layout.labels.map { it.topDp to it.topDp + height }
            for (i in boxes.indices) for (j in i + 1 until boxes.size)
                assertTrue("$walk/$ride: ${layout.labels[i].key} and ${layout.labels[j].key}",
                    boxes[i].second <= boxes[j].first + .01f || boxes[j].second <= boxes[i].first + .01f)
            for (label in layout.labels.filter { it.placement.inWalk }) {
                val frame = layout.frames.single { it.segmentIndex == label.walkIndex }
                assertTrue(label.topDp >= frame.topDp - .01f && label.topDp + height <= frame.bottomDp + .01f)
            }
            for (label in layout.labels.filter { !it.placement.inWalk && !it.insideVehicle }) for (frame in layout.frames)
                assertTrue("chip outside every frame", label.topDp + height <= frame.topDp + .01f || label.topDp >= frame.bottomDp - .01f)
        }
        assertEquals(2, timelineClockLabels(route(20), scale, 1f).count { it.walking })
        assertEquals(0, timelineClockLabels(route(3), scale, 1f).count { it.walking })
    }
}
