package com.ub.bazar

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ub.bazar.data.AddResult
import com.ub.bazar.data.AppDatabase
import com.ub.bazar.data.BackupRepository
import com.ub.bazar.data.HistoryRepository
import com.ub.bazar.data.SettingsRepository
import com.ub.bazar.data.ShoppingRepository
import com.ub.bazar.domain.MigrationSql
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseWorkflowTest {
    private lateinit var db: AppDatabase
    private lateinit var shopping: ShoppingRepository

    @Before
    fun open() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        shopping = ShoppingRepository(db)
    }

    @After
    fun close() = db.close()

    @Test
    fun addItem_rejectsDuplicates_andInvalidInput() = runBlocking {
        assertEquals(AddResult.Added, shopping.addProduct("আলু", "সবজি", 2000, "কেজি", 3000))
        assertTrue(shopping.addProduct(" আলু ", "সবজি", 1000, "কেজি", 0) is AddResult.Duplicate)
        assertEquals(AddResult.Invalid, shopping.addProduct("", "সবজি", 1000, "কেজি", 0))
        assertEquals(AddResult.Invalid, shopping.addProduct("ডাল", "সবজি", 0, "কেজি", 0))
        assertEquals(1, shopping.observeActive().first().items.size)
    }

    @Test
    fun finishShopping_savesHistory_startsNewList_andIsSafeToRepeat() = runBlocking {
        shopping.addProduct("আলু", "সবজি", 2000, "কেজি", 3000)
        shopping.addProduct("ডাল", "চাল ও মুদি", 1000, "কেজি", 12000)
        val active = shopping.observeActive().first()
        shopping.setPurchased(active.items.first { it.name == "আলু" }.id, true)

        shopping.completeActiveSession(active.session.id, "নোট")
        shopping.completeActiveSession(active.session.id, "নোট") // second tap must change nothing

        val rows = HistoryRepository(db).observeRows().first()
        assertEquals(1, rows.size)
        assertEquals(2, rows[0].history.totalItems)
        assertEquals(1, rows[0].history.purchasedItems)
        assertEquals("নোট", rows[0].note)
        val fresh = shopping.observeActive().first()
        assertTrue(fresh.items.isEmpty())
        assertTrue(fresh.session.id != active.session.id)
    }

    @Test
    fun copyingAnOldList_neverChangesTheOriginal() = runBlocking {
        shopping.addProduct("আলু", "সবজি", 2000, "কেজি", 3000)
        val first = shopping.observeActive().first()
        shopping.setPurchased(first.items[0].id, true)
        shopping.completeActiveSession(first.session.id)

        assertEquals(1, shopping.copyFromSession(first.session.id))
        assertEquals(0, shopping.copyFromSession(first.session.id)) // already on the list

        val copy = shopping.observeActive().first().items
        assertEquals(1, copy.size)
        assertEquals(false, copy[0].purchased)
        val original = HistoryRepository(db).observeItems(first.session.id).first()
        assertEquals(1, original.size)
        assertEquals(true, original[0].purchased)
    }

    @Test
    fun deletingASession_removesItsItems() = runBlocking {
        shopping.addProduct("আলু", "সবজি", 1000, "কেজি", 0)
        val a = shopping.observeActive().first()
        shopping.completeActiveSession(a.session.id)
        db.openHelper.writableDatabase.execSQL("DELETE FROM shopping_sessions WHERE id = ?", arrayOf(a.session.id))
        assertEquals(0, HistoryRepository(db).observeItems(a.session.id).first().size)
        assertEquals(0, HistoryRepository(db).observeRows().first().size)
    }

    @Test
    fun backup_roundTrip_restoresEverything_andRejectsBadFiles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val backup = BackupRepository(db, SettingsRepository(context))
        shopping.addProduct("আলু", "সবজি", 2000, "কেজি", 3000)
        val a = shopping.observeActive().first()
        shopping.setPurchased(a.items[0].id, true)
        shopping.completeActiveSession(a.session.id)
        val text = backup.export()

        backup.wipePersonal()
        assertEquals(0, HistoryRepository(db).observeRows().first().size)

        val data = backup.validate(text)
        backup.restore(data)
        assertEquals(1, HistoryRepository(db).observeRows().first().size)

        var failed = false
        try { backup.validate("{\"not\":\"a backup\"}") } catch (e: com.ub.bazar.domain.BackupException) { failed = true }
        assertTrue(failed)
        assertEquals(1, HistoryRepository(db).observeRows().first().size) // untouched by the bad file
    }

    @Test
    fun newDatabase_hasTheBuiltInCatalog_afterSeeding() {
        for (s in MigrationSql.SEED_ON_CREATE) db.openHelper.writableDatabase.execSQL(s)
        val c = db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM product_catalog")
        c.moveToFirst()
        assertEquals(79, c.getInt(0))
        c.close()
    }
}
