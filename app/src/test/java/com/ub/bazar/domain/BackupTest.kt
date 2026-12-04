package com.ub.bazar.domain

import com.ub.bazar.data.CatalogProductEntity
import com.ub.bazar.data.FavoriteEntity
import com.ub.bazar.data.PriceHistoryEntity
import com.ub.bazar.data.ReminderEntity
import com.ub.bazar.data.ReminderType
import com.ub.bazar.data.SessionStatus
import com.ub.bazar.data.ShoppingHistoryEntity
import com.ub.bazar.data.ShoppingItemEntity
import com.ub.bazar.data.ShoppingSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.ZoneId

class BackupTest {

    private fun sample(): BackupData {
        val s1 = ShoppingSessionEntity("s1", "আজকের বাজার", 50_000, SessionStatus.COMPLETED, 1, 2, 3, "ভালো \"দাম\"\nনতুন লাইন")
        val s2 = ShoppingSessionEntity("s2", "আজকের বাজার", 0, SessionStatus.ACTIVE, 4, 4)
        return BackupData(
            createdAt = 99,
            sessions = listOf(s1, s2),
            items = listOf(
                ShoppingItemEntity("i1", "s1", "আলু", "সবজি", 2000, Units.KG, 3000, 3500, true, 1, 2),
                ShoppingItemEntity("i2", "s2", "Paracetamol", "Medicine", 1000, Units.PACKET, 0, null, false, 5, 5)
            ),
            history = listOf(ShoppingHistoryEntity("s1", 3, 50_000, 6000, 7000, 1, 1)),
            catalog = listOf(CatalogProductEntity("c1", "আলু", "সবজি", 1000, Units.KG, 0, Season.YEAR, false, 0, 0)),
            favorites = listOf(FavoriteEntity("f1", "আলু", "সবজি", 2000, Units.KG, 3000, 1)),
            prices = listOf(PriceHistoryEntity(0, "আলু", Units.KG, 3500, 3, "s1")),
            reminders = listOf(ReminderEntity("quick", ReminderType.QUICK, "", 0, 0, 0, 0, 30, false, 1)),
            settings = mapOf("poyaGrams" to "250", "customUnits" to "গোছা|আঁটি")
        )
    }

    private fun expectFailure(code: BackupException.Code, text: String) {
        try {
            BackupCodec.decode(text)
            fail("Expected $code")
        } catch (e: BackupException) {
            assertEquals(code, e.code)
        }
    }

    private fun mutate(replace: (String) -> String): String = replace(BackupCodec.encode(sample()))

    @Test
    fun roundTrip_restoresEverythingExactly_includingBanglaAndEscapes() {
        val original = sample()
        val back = BackupCodec.decode(BackupCodec.encode(original))
        assertEquals(original.sessions, back.sessions)
        assertEquals(original.items, back.items)
        assertEquals(original.history, back.history)
        assertEquals(original.catalog, back.catalog)
        assertEquals(original.favorites, back.favorites)
        assertEquals(original.prices, back.prices)
        assertEquals(original.reminders, back.reminders)
        assertEquals(original.settings, back.settings)
    }

    @Test
    fun emptyBackup_isValid() {
        val empty = BackupData(1, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyMap())
        assertEquals(emptyList<ShoppingItemEntity>(), BackupCodec.decode(BackupCodec.encode(empty)).items)
    }

    @Test
    fun garbage_isRejected() {
        expectFailure(BackupException.Code.NOT_JSON, "hello")
        expectFailure(BackupException.Code.NOT_JSON, "")
        expectFailure(BackupException.Code.NOT_JSON, "[1,2,3]")
        expectFailure(BackupException.Code.NOT_JSON, "{\"app\":")
    }

    @Test
    fun otherAppsFiles_areRejected() {
        expectFailure(BackupException.Code.NOT_UB_BAZAR, "{\"app\":\"Other\",\"version\":1}")
        expectFailure(BackupException.Code.NOT_UB_BAZAR, "{}")
    }

    @Test
    fun newerVersion_isRejected_withoutTouchingData() {
        expectFailure(BackupException.Code.NEWER_VERSION, "{\"app\":\"UBBazar\",\"version\":99}")
    }

    @Test
    fun oversizedFile_isRejected() {
        expectFailure(BackupException.Code.TOO_LARGE, "x".repeat(BackupCodec.MAX_FILE_CHARS + 1))
    }

    @Test
    fun negativeOrHugePrices_areRejected() {
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"estUnitPricePoisha\":3000", "\"estUnitPricePoisha\":-5") })
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"estUnitPricePoisha\":3000", "\"estUnitPricePoisha\":99999999999999") })
    }

    @Test
    fun zeroOrNegativeQuantity_isRejected() {
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"quantityMilli\":2000", "\"quantityMilli\":0") })
    }

    @Test
    fun itemsPointingToMissingLists_areRejected() {
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"sessionId\":\"s1\",\"name\"", "\"sessionId\":\"zzz\",\"name\"") })
    }

    @Test
    fun duplicateIds_areRejected() {
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"id\":\"i2\"", "\"id\":\"i1\"") })
    }

    @Test
    fun twoActiveLists_areRejected() {
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"status\":\"COMPLETED\"", "\"status\":\"ACTIVE\"") })
    }

    @Test
    fun unknownStatusOrReminderType_isRejected() {
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"status\":\"COMPLETED\"", "\"status\":\"WHATEVER\"") })
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"type\":\"QUICK\"", "\"type\":\"NOPE\"") })
    }

    @Test
    fun wrongFieldTypes_areRejected() {
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"purchased\":true", "\"purchased\":\"yes\"") })
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"sessions\":[", "\"sessions\":{\"a\":1},\"x\":[") })
    }

    @Test
    fun badReminderTimes_areRejected() {
        expectFailure(BackupException.Code.INVALID_DATA, mutate { it.replace("\"hour\":0", "\"hour\":30") })
    }

    // ---- JSON ----

    @Test
    fun json_handlesEscapesUnicodeAndNesting() {
        val value = mapOf("a" to listOf(1L, 2.5, true, null, "x\"y\\z\n\t"), "b" to mapOf("c" to "আলু"))
        assertEquals(value, Json.parse(Json.stringify(value)))
        assertEquals("é", Json.parse("\"\\u00e9\""))
    }

    @Test
    fun json_rejectsBrokenInput() {
        for (bad in listOf("{", "[1,]", "{\"a\":1,}", "{\"a\" 1}", "tru", "\"abc", "01x", "{\"a\":1}{", "[\"\\q\"]", "{\"a\":1,\"a\":2}")) {
            try {
                Json.parse(bad)
                fail("should reject: $bad")
            } catch (e: Json.JsonException) {
                // expected
            }
        }
    }

    @Test
    fun json_limitsNestingDepth() {
        try {
            Json.parse("[".repeat(500) + "]".repeat(500))
            fail("deep nesting must be rejected")
        } catch (e: Json.JsonException) {
            // expected
        }
    }

    // ---- CSV ----

    @Test
    fun csv_quotesSpecialCharacters_andNeutralisesFormulas() {
        assertEquals("plain", CsvExport.cell("plain"))
        assertEquals("\"a,b\"", CsvExport.cell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", CsvExport.cell("say \"hi\""))
        assertEquals("'=SUM(A1)", CsvExport.cell("=SUM(A1)"))
        assertEquals("'@cmd", CsvExport.cell("@cmd"))
    }

    @Test
    fun csv_historyRows_useWholeNumbersAndRealTotals() {
        val session = ShoppingSessionEntity("s1", "t", 0, SessionStatus.COMPLETED, 1, 1, 1_700_000_000_000)
        val items = listOf(
            ShoppingItemEntity("i1", "s1", "আলু", "সবজি", 2000, Units.KG, 3000, 3500, true, 1, 1),
            ShoppingItemEntity("i2", "s1", "ডাল, মসুর", "চাল ও মুদি", 1000, Units.KG, 12000, null, false, 1, 1)
        )
        val csv = CsvExport.history(listOf(session to items), ZoneId.of("Asia/Dhaka"))
        val lines = csv.trimEnd().split("\r\n")
        assertEquals(3, lines.size)
        assertTrue(lines[1].endsWith(",2,কেজি,30,35,yes,70"))
        assertTrue(lines[2].contains("\"ডাল, মসুর\""))
        assertTrue(lines[2].endsWith(",1,কেজি,120,,no,120"))
        assertFalse(lines[0].contains("৳"))
    }
}
