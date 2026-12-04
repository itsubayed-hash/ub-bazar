package com.ub.bazar.domain

import com.ub.bazar.data.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderPlanTest {
    private val zone = ZoneId.of("Asia/Dhaka")
    private fun at(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val now = at(2, 10) // Wednesday 10:00

    @Test
    fun quick_createsOneEnabledReminder_withTheDelay() {
        val r = ReminderPlan.quick("quick", 30, now)!!
        assertEquals(now + 30 * 60_000L, r.triggerAt)
        assertEquals(ReminderType.QUICK, r.type)
        assertEquals(true, r.enabled)
        assertNull(ReminderPlan.quick("quick", 0, now))
        assertNull(ReminderPlan.quick("quick", -5, now))
    }

    @Test
    fun scheduled_mustBeInTheFuture() {
        assertNull(ReminderPlan.scheduled("a", "x", now - 1, now))
        assertNull(ReminderPlan.scheduled("a", "x", now, now))
        assertNotNull(ReminderPlan.scheduled("a", "x", now + 1, now))
    }

    @Test
    fun recurring_needsADay_andStartsAtTheNextOccurrence() {
        assertNull(ReminderPlan.recurring("r", "", 8, 0, 0, now, zone))
        val r = ReminderPlan.recurring("r", "সকালের বাজার", 8, 0, ReminderTime.ALL_DAYS, now, zone)!!
        assertEquals(at(3, 8), r.triggerAt)
    }

    @Test
    fun futureOneShot_isScheduledAtItsTime() {
        val r = ReminderPlan.scheduled("a", "x", at(5, 9), now)!!
        assertEquals(ReminderDecision.Schedule(at(5, 9)), ReminderPlan.decide(r, now, zone))
    }

    @Test
    fun disabledReminder_isSkipped() {
        val r = ReminderPlan.scheduled("a", "x", at(5, 9), now)!!.copy(enabled = false)
        assertEquals(ReminderDecision.Skip, ReminderPlan.decide(r, now, zone))
    }

    @Test
    fun reminderMissedWhilePhoneWasOff_firesNow_thenIsDropped_whenTooOld() {
        val r = ReminderPlan.scheduled("a", "x", at(2, 11), at(2, 9))!!
        assertEquals(ReminderDecision.FireNow, ReminderPlan.decide(r, at(2, 12), zone))
        assertEquals(ReminderDecision.Skip, ReminderPlan.decide(r, at(3, 12), zone))
    }

    @Test
    fun oneShotAfterFiring_isDisabled_andCannotFireTwice() {
        val r = ReminderPlan.quick("quick", 30, now)!!
        val done = ReminderPlan.afterFired(r, r.triggerAt, zone)
        assertFalse(done.enabled)
        assertEquals(0L, done.triggerAt)
        assertEquals(ReminderDecision.Skip, ReminderPlan.decide(done, r.triggerAt + 1, zone))
    }

    @Test
    fun recurringAfterFiring_movesToTheNextSelectedDay_withoutDuplicates() {
        val mondayWed = ReminderTime.dayBit(DayOfWeek.MONDAY) or ReminderTime.dayBit(DayOfWeek.WEDNESDAY)
        val r = ReminderPlan.recurring("r", "", 8, 0, mondayWed, at(2, 7), zone)!!
        assertEquals(at(2, 8), r.triggerAt) // today, Wednesday
        val fired = ReminderPlan.afterFired(r, at(2, 8), zone)
        assertEquals(at(7, 8), fired.triggerAt) // next Monday
        assertEquals(true, fired.enabled)
        assertEquals(ReminderDecision.Schedule(at(7, 8)), ReminderPlan.decide(fired, at(2, 8, 1), zone))
    }

    @Test
    fun recurring_isNeverTreatedAsMissed_itJustSchedulesTheNextOne() {
        val r = ReminderPlan.recurring("r", "", 8, 0, ReminderTime.ALL_DAYS, at(2, 7), zone)!!
        // The phone was off for two days; the next slot is simply the next 08:00, no burst of old reminders.
        assertEquals(ReminderDecision.Schedule(at(5, 8)), ReminderPlan.decide(r, at(4, 20), zone))
    }

    @Test
    fun cancelling_isDisablingAndSkipping() {
        val r = ReminderPlan.quick("quick", 60, now)!!.copy(enabled = false)
        assertEquals(ReminderDecision.Skip, ReminderPlan.decide(r, now, zone))
    }
}
