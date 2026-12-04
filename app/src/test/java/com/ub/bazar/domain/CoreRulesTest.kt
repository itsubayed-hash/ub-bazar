package com.ub.bazar.domain

import com.ub.bazar.data.RequestStatus
import com.ub.bazar.data.SessionStatus
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.data.ShoppingRequestEntity
import com.ub.bazar.data.ShoppingSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class CoreRulesTest {

    private val dhaka = ZoneId.of("Asia/Dhaka")

    private fun item(
        id: String = "i", name: String = "আলু", qty: Long = 1000, est: Long = 3000,
        actual: Long? = null, purchased: Boolean = false, requestId: String? = null
    ) = ShoppingItemEntity(id, "s1", name, "সবজি", qty, Units.KG, est, actual, purchased, 1, 1, requestId)

    private val session = ShoppingSessionEntity("s1", "বাজার", 10_000, SessionStatus.ACTIVE, 1, 1)

    // ---- validation ----

    @Test
    fun names_areCleaned_andLengthLimited() {
        assertEquals("আলু ভর্তা", Validation.cleanName("  আলু   ভর্তা "))
        assertFalse(Validation.isValidName("   "))
        assertFalse(Validation.isValidName("a".repeat(Limits.MAX_NAME + 1)))
        assertTrue(Validation.isValidName("a".repeat(Limits.MAX_NAME)))
    }

    @Test
    fun quantityAndPrice_rejectNegativeZeroAndHuge() {
        assertFalse(Validation.isValidQuantity(0))
        assertFalse(Validation.isValidQuantity(-1))
        assertFalse(Validation.isValidQuantity(null))
        assertFalse(Validation.isValidQuantity(Limits.MAX_QUANTITY_MILLI + 1))
        assertTrue(Validation.isValidQuantity(1))
        assertTrue(Validation.isValidPrice(0))
        assertFalse(Validation.isValidPrice(-1))
        assertFalse(Validation.isValidPrice(Limits.MAX_PRICE_POISHA + 1))
    }

    @Test
    fun maximumValues_doNotOverflowTheLineTotal() {
        val total = Money.lineTotal(Limits.MAX_PRICE_POISHA, Limits.MAX_QUANTITY_MILLI)
        assertEquals(100_000_000_000_000L, total)
    }

    @Test
    fun messages_mustHaveTextAndStayShort() {
        assertFalse(Validation.isValidMessage("  "))
        assertTrue(Validation.isValidMessage("বাজার থেকে ২ কেজি আলু নিয়ে এসো।"))
        assertFalse(Validation.isValidMessage("x".repeat(Limits.MAX_MESSAGE + 1)))
    }

    // ---- tap gate (duplicate taps) ----

    @Test
    fun tapGate_blocksRapidRepeats_andAllowsLaterTaps() {
        val gate = TapGate(600)
        assertTrue(gate.allow("fav-1", 1000))
        assertFalse(gate.allow("fav-1", 1300))
        assertTrue(gate.allow("fav-2", 1300))
        assertTrue(gate.allow("fav-1", 1700))
    }

    // ---- history ----

    @Test
    fun history_snapshotMatchesTotals() {
        val items = listOf(
            item("a", qty = 2000, est = 3000, actual = 3500, purchased = true),
            item("b", name = "পেঁয়াজ", est = 6000)
        )
        val h = HistoryBuilder.build(session, items, 999)
        assertEquals(12_000L, h.estimatedPoisha)
        assertEquals(7_000L, h.spentPoisha)
        assertEquals(2, h.totalItems)
        assertEquals(1, h.purchasedItems)
        assertEquals(10_000L, h.budgetPoisha)
        assertEquals(999L, h.completedAt)
    }

    @Test
    fun priceHistory_onlyKeepsRealPurchasedPrices() {
        val items = listOf(
            item("a", actual = 3500, purchased = true),
            item("b", name = "পেঁয়াজ", purchased = true),            // provisional, no real price
            item("c", name = "রসুন", actual = 9000, purchased = false), // not bought
            item("d", name = "আদা", actual = 0, purchased = true)       // zero is not a price
        )
        val records = HistoryBuilder.priceRecords(session, items, 5)
        assertEquals(1, records.size)
        assertEquals("আলু", records[0].name)
        assertEquals(3500L, records[0].unitPricePoisha)
    }

    @Test
    fun copyingAnOldList_createsFreshUnboughtItems_andSkipsDuplicates() {
        val old = listOf(
            item("a", actual = 3500, est = 3000, purchased = true, requestId = "req1"),
            item("b", name = "পেঁয়াজ", est = 6000)
        )
        var n = 0
        val copy = HistoryBuilder.copyItems(old, "new", setOf("পেঁয়াজ"), { "n" + n++ }, 77)
        assertEquals(1, copy.size)
        val c = copy[0]
        assertEquals("new", c.sessionId)
        assertEquals("n0", c.id)
        assertFalse(c.purchased)
        assertEquals(3500L, c.estUnitPricePoisha) // last real price becomes the new estimate
        assertNull(c.actualUnitPricePoisha)
        assertNull(c.requestId)
        // The originals are untouched.
        assertTrue(old[0].purchased)
        assertEquals("s1", old[0].sessionId)
        assertEquals(3000L, old[0].estUnitPricePoisha)
    }

    // ---- reminders ----

    @Test
    fun quickReminder_isNowPlusDelay() {
        assertEquals(1_000_000L + 30 * 60_000L, ReminderTime.quickTrigger(1_000_000L, 30))
        assertTrue(ReminderTime.isValidDelay(1))
        assertFalse(ReminderTime.isValidDelay(0))
        assertFalse(ReminderTime.isValidDelay(ReminderTime.MAX_DELAY_MINUTES + 1))
    }

    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, dhaka).toInstant().toEpochMilli()

    @Test
    fun daily_picksLaterToday_orTomorrow() {
        val now = at(2026, 12, 2, 10, 0) // Wednesday
        assertEquals(at(2026, 12, 2, 11, 0), ReminderTime.nextOccurrence(now, dhaka, 11, 0, ReminderTime.ALL_DAYS))
        assertEquals(at(2026, 12, 3, 9, 0), ReminderTime.nextOccurrence(now, dhaka, 9, 0, ReminderTime.ALL_DAYS))
    }

    @Test
    fun exactlyNow_movesToNextDay() {
        val now = at(2026, 12, 2, 10, 0)
        assertEquals(at(2026, 12, 3, 10, 0), ReminderTime.nextOccurrence(now, dhaka, 10, 0, ReminderTime.ALL_DAYS))
    }

    @Test
    fun selectedWeekdays_areRespected() {
        val now = at(2026, 12, 2, 10, 0) // Wednesday
        val mondayOnly = ReminderTime.dayBit(DayOfWeek.MONDAY)
        assertEquals(at(2026, 12, 7, 8, 0), ReminderTime.nextOccurrence(now, dhaka, 8, 0, mondayOnly))
        val wedFri = ReminderTime.dayBit(DayOfWeek.WEDNESDAY) or ReminderTime.dayBit(DayOfWeek.FRIDAY)
        assertEquals(at(2026, 12, 4, 8, 0), ReminderTime.nextOccurrence(now, dhaka, 8, 0, wedFri))
        assertEquals(at(2026, 12, 2, 18, 30), ReminderTime.nextOccurrence(now, dhaka, 18, 30, wedFri))
    }

    @Test
    fun sameWeekdayAlreadyPassed_waitsAWeek() {
        val now = at(2026, 12, 2, 10, 0)
        assertEquals(at(2026, 12, 9, 8, 0), ReminderTime.nextOccurrence(now, dhaka, 8, 0, ReminderTime.dayBit(DayOfWeek.WEDNESDAY)))
    }

    @Test
    fun noDaysOrBadTime_givesNoTrigger() {
        val now = at(2026, 12, 2, 10, 0)
        assertNull(ReminderTime.nextOccurrence(now, dhaka, 8, 0, 0))
        assertNull(ReminderTime.nextOccurrence(now, dhaka, 24, 0, ReminderTime.ALL_DAYS))
        assertNull(ReminderTime.nextOccurrence(now, dhaka, 8, 60, ReminderTime.ALL_DAYS))
    }

    // ---- invite codes ----

    @Test
    fun inviteCodes_useOnlyUnambiguousCharacters() {
        for (bad in "01OIL") assertFalse(InviteCodes.ALPHABET.contains(bad))
        assertEquals(InviteCodes.ALPHABET.length, InviteCodes.ALPHABET.toSet().size)
    }

    @Test
    fun inviteCodes_generateValidCodes() {
        var n = 0
        val code = InviteCodes.generate { bound -> (n++ * 7) % bound }
        assertEquals(8, code.length)
        assertTrue(InviteCodes.isValid(code))
        val random = java.util.Random(42)
        repeat(200) { assertTrue(InviteCodes.isValid(InviteCodes.generate { random.nextInt(it) })) }
    }

    @Test
    fun inviteCodes_normalizeUserInput() {
        assertEquals("ABCD2345", InviteCodes.normalize(" abcd-2345 "))
        assertTrue(InviteCodes.isValid(InviteCodes.normalize("abcd-2345")))
        assertFalse(InviteCodes.isValid("ABCD234"))
        assertFalse(InviteCodes.isValid("ABCD234O"))
        assertEquals("ABCD-2345", InviteCodes.display("ABCD2345"))
    }

    // ---- shopping requests ----

    private fun request(status: String = RequestStatus.REQUESTED, name: String = "আলু", qty: Long = 2000) =
        ShoppingRequestEntity("r1", "g1", "dad", "বাবা", name, qty, Units.KG, "ফেরার সময়", status, 1, 1)

    @Test
    fun addingARequest_createsAnItemLinkedToTheRequest() {
        val out = RequestRules.addToList(request(), emptyList(), "s1", "সবজি", "new-item", 50)
        val added = (out as AddOutcome.Added).item
        assertEquals("আলু", added.name)
        assertEquals(2000L, added.quantityMilli)
        assertEquals("r1", added.requestId)
        assertFalse(added.purchased)
        assertEquals("s1", added.sessionId)
    }

    @Test
    fun processingTheSameRequestTwice_neverAddsTwo() {
        val first = RequestRules.addToList(request(), emptyList(), "s1", "সবজি", "x1", 1) as AddOutcome.Added
        val second = RequestRules.addToList(request(), listOf(first.item), "s1", "সবজি", "x2", 2)
        assertEquals(AddOutcome.AlreadyAdded("x1"), second)
    }

    @Test
    fun requestAlreadyBought_isRejected() {
        val out = RequestRules.addToList(request(RequestStatus.PURCHASED), emptyList(), "s1", "সবজি", "x", 1)
        assertEquals(AddOutcome.Rejected(AddOutcome.Reason.ALREADY_PURCHASED), out)
    }

    @Test
    fun invalidRequests_areRejected() {
        assertEquals(
            AddOutcome.Rejected(AddOutcome.Reason.INVALID_NAME),
            RequestRules.addToList(request(name = "  "), emptyList(), "s1", "সবজি", "x", 1)
        )
        assertEquals(
            AddOutcome.Rejected(AddOutcome.Reason.INVALID_QUANTITY),
            RequestRules.addToList(request(qty = 0), emptyList(), "s1", "সবজি", "x", 1)
        )
    }

    @Test
    fun previouslyAddedRequest_canBeAddedToANewList_whenItIsNotThereAnymore() {
        val out = RequestRules.addToList(request(RequestStatus.ADDED), emptyList(), "s2", "সবজি", "x", 1)
        assertTrue(out is AddOutcome.Added)
    }

    @Test
    fun statusTransitions_followTheAllowedFlow() {
        assertTrue(RequestRules.canTransition(RequestStatus.REQUESTED, RequestStatus.ADDED))
        assertTrue(RequestRules.canTransition(RequestStatus.ADDED, RequestStatus.PURCHASED))
        assertTrue(RequestRules.canTransition(RequestStatus.REQUESTED, RequestStatus.UNAVAILABLE))
        assertTrue(RequestRules.canTransition(RequestStatus.UNAVAILABLE, RequestStatus.ADDED))
        assertFalse(RequestRules.canTransition(RequestStatus.REQUESTED, RequestStatus.PURCHASED))
        assertFalse(RequestRules.canTransition(RequestStatus.PURCHASED, RequestStatus.ADDED))
        assertFalse(RequestRules.canTransition(RequestStatus.PURCHASED, RequestStatus.UNAVAILABLE))
        assertNotEquals(RequestRules.rank(RequestStatus.REQUESTED), RequestRules.rank(RequestStatus.PURCHASED))
    }
}
