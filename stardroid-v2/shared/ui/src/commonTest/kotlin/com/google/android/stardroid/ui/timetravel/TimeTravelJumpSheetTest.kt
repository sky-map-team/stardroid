/*
 * Copyright (c) 2026 Penterakt LLC.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.google.android.stardroid.ui.timetravel

import com.google.android.stardroid.time.TimeTravelEvent
import com.google.android.stardroid.time.TimeTravelEventType
import com.google.android.stardroid.time.TimeTravelEvents
import com.google.android.stardroid.ui.resources.Res
import com.google.android.stardroid.ui.resources.time_travel_apollo_11
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class TimeTravelJumpSheetTest {
    private val wallNow = Instant.parse("2026-12-19T12:00:00Z")

    @Test
    fun eventsGroupAsTonightComingUpAndFromThePast() {
        val groups = jumpGroups(TimeTravelEvents.ALL, wallNow).associate { it.first to it.second }

        assertEquals(
            listOf(
                TimeTravelEventType.NOW,
                TimeTravelEventType.NEXT_SUNSET,
                TimeTravelEventType.NEXT_SUNRISE,
            ),
            groups.getValue(JumpGroup.TONIGHT).map { it.type },
        )
        assertEquals(
            listOf(
                TimeTravelEventType.NEXT_FULL_MOON,
                TimeTravelEventType.NEXT_NEW_MOON,
                TimeTravelEventType.NEXT_LUNAR_ECLIPSE,
                TimeTravelEventType.NEXT_SOLAR_ECLIPSE,
                TimeTravelEventType.NEXT_MAJOR_SHOWER_PEAK,
            ),
            groups.getValue(JumpGroup.COMING_UP).map { it.type },
        )
        assertEquals(4, groups.getValue(JumpGroup.PAST).size)
        assertEquals(
            setOf(TimeTravelEventType.FIXED),
            groups.getValue(JumpGroup.PAST).map { it.type }.toSet(),
        )
    }

    @Test
    fun aFixedEventStillAheadIsComingUp() {
        val ahead =
            TimeTravelEvent(
                Res.string.time_travel_apollo_11,
                TimeTravelEventType.FIXED,
                wallNow + 30.days,
            )
        assertEquals(JumpGroup.COMING_UP, jumpGroup(ahead, wallNow))
    }

    @Test
    fun emptyGroupsAreLeftOut() {
        val only = TimeTravelEvents.ALL.filter { it.type == TimeTravelEventType.NOW }
        assertEquals(listOf(JumpGroup.TONIGHT), jumpGroups(only, wallNow).map { it.first })
    }

    @Test
    fun timeAwayIsMinutesThenHoursThenDays() {
        assertEquals(TimeAway.Minutes(1), timeAway(10.seconds))
        assertEquals(TimeAway.Minutes(42), timeAway(42.minutes))
        assertEquals(TimeAway.Hours(1), timeAway(1.hours))
        assertEquals(TimeAway.Hours(3), timeAway(2.hours + 40.minutes))
        assertEquals(TimeAway.Hours(47), timeAway(47.hours))
        assertEquals(TimeAway.Days(2), timeAway(48.hours))
        assertEquals(TimeAway.Days(30), timeAway(29.days + 13.hours))
    }

    @Test
    fun tonightSortsSoonestFirstWithNowOnTopAndUnresolvedLast() {
        val tonight = TimeTravelEvents.ALL.filter { jumpGroup(it, wallNow) == JumpGroup.TONIGHT }
        val times =
            mapOf(
                TimeTravelEventType.NOW to wallNow + 5.days,
                TimeTravelEventType.NEXT_SUNSET to wallNow + 23.hours,
                TimeTravelEventType.NEXT_SUNRISE to wallNow + 15.hours,
            )
        assertEquals(
            listOf(
                TimeTravelEventType.NOW,
                TimeTravelEventType.NEXT_SUNRISE,
                TimeTravelEventType.NEXT_SUNSET,
            ),
            inTimeOrder(tonight) { times[it.type] }.map { it.type },
        )
        assertEquals(
            listOf(
                TimeTravelEventType.NOW,
                TimeTravelEventType.NEXT_SUNSET,
                TimeTravelEventType.NEXT_SUNRISE,
            ),
            inTimeOrder(tonight) {
                if (it.type == TimeTravelEventType.NEXT_SUNRISE) null else times[it.type]
            }.map { it.type },
        )
    }
}
