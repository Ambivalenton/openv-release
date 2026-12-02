// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import dev.ambivalenton.openv.localization.tr

/*
 * Build 154 · one place that knows about changed platforms. A change counts only when the operator sends both the
 * current and the timetable platform and they differ (TripSegment.plannedDeparturePlatform / plannedArrivalPlatform);
 * a missing platform is never read as "unchanged" or "changed". The bar chart, the route timeline, the pinned card,
 * the notifications and TalkBack all phrase it from here, so the same change reads the same everywhere.
 */

enum class PlatformCall { DEPARTURE, ARRIVAL }

/** Ride [segmentIndex] now leaves ([PlatformCall.DEPARTURE]) or arrives at [now] instead of [before]. */
data class PlatformChange(val segmentIndex: Int, val call: PlatformCall, val now: String, val before: String, val lineType: LineType) {
    /** "Gleis 5" – the platform to go to, with the right word for train, tram or bus. */
    val shownNow: String get() = platformName(now, lineType) ?: now
    /** "3" – the former platform, without repeating the word. */
    val shownBefore: String get() = platformValue(before)
    /** "jetzt Gleis 5 statt 3" */
    val text: String get() = tr("jetzt %1\$s statt %2\$s", shownNow, shownBefore)
    /** "Gleiswechsel bei der Abfahrt: jetzt Gleis 5 statt 3" (TalkBack, notices, notifications). */
    val sentence: String get() = if (call == PlatformCall.DEPARTURE) tr("Gleiswechsel bei der Abfahrt: %1\$s", text)
        else tr("Gleiswechsel bei der Ankunft: %1\$s", text)
}

/** The bare value of a platform: "Gleis 3" → "3", "Bussteig B" → "B". */
fun platformValue(raw: String): String {
    val prefix = Regex("(?i)^(?:(?:[us][ -]?bahn)\\s+)?(?:gleis|steig|bussteig|bahnsteig|platform)\\b\\s*[:.]?\\s*")
    var value = raw.trim()
    repeat(3) { value = value.replaceFirst(prefix, "").trim() }
    return value.ifEmpty { raw.trim() }
}

private fun differs(now: String?, before: String?): Boolean =
    !now.isNullOrBlank() && !before.isNullOrBlank() && !platformValue(now).equals(platformValue(before), ignoreCase = true)

fun TripSegment.departurePlatformChange(index: Int): PlatformChange? =
    if (!isWalk && differs(departurePlatform, plannedDeparturePlatform))
        PlatformChange(index, PlatformCall.DEPARTURE, departurePlatform!!.trim(), plannedDeparturePlatform!!.trim(), lineType) else null

fun TripSegment.arrivalPlatformChange(index: Int): PlatformChange? =
    if (!isWalk && differs(arrivalPlatform, plannedArrivalPlatform))
        PlatformChange(index, PlatformCall.ARRIVAL, arrivalPlatform!!.trim(), plannedArrivalPlatform!!.trim(), lineType) else null

/** Every changed platform of [this] trip, in travel order (departure before arrival of each ride). */
fun Trip.platformChanges(): List<PlatformChange> = segments.flatMapIndexed { index, leg ->
    listOfNotNull(leg.departurePlatformChange(index), leg.arrivalPlatformChange(index))
}

/** Rides whose bar gets the platform-change mark, with the spoken label. */
fun platformChangeMarks(trip: Trip): Map<Int, String> =
    trip.platformChanges().groupBy { it.segmentIndex }.mapValues { (_, changes) -> changes.joinToString(", ") { it.sentence } }

/** The bar's marks: recognised notices and changed platforms together, each label once. */
fun journeyWarningMarks(trip: Trip, hits: List<NoticeHit>): Map<Int, String> {
    val notices = noticeMarks(hits); val platforms = platformChangeMarks(trip)
    return (notices.keys + platforms.keys).associateWith { index ->
        listOfNotNull(platforms[index], notices[index]).joinToString(", ")
    }
}
