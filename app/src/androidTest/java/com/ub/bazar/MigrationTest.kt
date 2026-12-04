package com.ub.bazar

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ub.bazar.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Builds a real version-1 database file by hand, then opens it with the current app code. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val name = "migration-test.db"
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun createV1() {
        context.deleteDatabase(name)
        val v1 = context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null)
        v1.execSQL("CREATE TABLE shopping_sessions (id TEXT NOT NULL, title TEXT NOT NULL, budgetPoisha INTEGER NOT NULL, status TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, completedAt INTEGER, PRIMARY KEY(id))")
        v1.execSQL("CREATE INDEX index_shopping_sessions_status ON shopping_sessions (status)")
        v1.execSQL("CREATE TABLE shopping_items (id TEXT NOT NULL, sessionId TEXT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, quantityMilli INTEGER NOT NULL, unit TEXT NOT NULL, estUnitPricePoisha INTEGER NOT NULL, actualUnitPricePoisha INTEGER, purchased INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(sessionId) REFERENCES shopping_sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        v1.execSQL("CREATE INDEX index_shopping_items_sessionId ON shopping_items (sessionId)")
        v1.execSQL("INSERT INTO shopping_sessions VALUES ('old1','আজকের বাজার',10000,'COMPLETED',1,2,3)")
        v1.execSQL("INSERT INTO shopping_sessions VALUES ('act','আজকের বাজার',0,'ACTIVE',4,4,NULL)")
        v1.execSQL("INSERT INTO shopping_items VALUES ('a','old1','আলু','সবজি',2000,'কেজি',3000,3500,1,1,1)")
        v1.execSQL("INSERT INTO shopping_items VALUES ('b','old1','পেঁয়াজ','সবজি',1000,'কেজি',6000,NULL,0,1,1)")
        v1.execSQL("INSERT INTO shopping_items VALUES ('c','act','ডাল','চাল ও মুদি',1000,'কেজি',12000,NULL,0,5,5)")
        v1.version = 1
        v1.close()
    }

    @After
    fun cleanup() { context.deleteDatabase(name) }

    @Test
    fun version1Data_survives_andHistoryIsBackfilled() = runBlocking {
        val db = AppDatabase.build(context, name)
        try {
            val items = db.shoppingDao().getItems("old1")
            assertEquals(2, items.size)
            val active = db.shoppingDao().getActiveSession()
            assertEquals("act", active?.id)
            assertEquals(1, db.shoppingDao().getItems("act").size)

            val history = db.historyDao().observeRows().first()
            assertEquals(1, history.size)
            assertEquals("old1", history[0].history.sessionId)
            assertEquals(7000L, history[0].history.spentPoisha) // 2 kg x 35.00
            assertEquals(2, history[0].history.totalItems)
            assertEquals(1, history[0].history.purchasedItems)
        } finally {
            db.close()
        }
    }
}
