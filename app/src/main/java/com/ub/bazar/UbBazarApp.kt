package com.ub.bazar

import android.app.Application
import android.content.Context
import com.ub.bazar.data.AppDatabase
import com.ub.bazar.data.BackupRepository
import com.ub.bazar.data.CatalogRepository
import com.ub.bazar.data.HistoryRepository
import com.ub.bazar.data.ReminderRepository
import com.ub.bazar.data.SettingsRepository
import com.ub.bazar.data.ShoppingRepository
import com.ub.bazar.family.BackendFactory
import com.ub.bazar.family.FamilyRepository
import com.ub.bazar.reminders.Notifications
import com.ub.bazar.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Hand-written dependency container; one instance for the whole process. */
class AppContainer(context: Context) {
    private val app = context.applicationContext
    val database: AppDatabase by lazy { AppDatabase.build(app) }
    val settings: SettingsRepository by lazy { SettingsRepository(app) }
    val shopping: ShoppingRepository by lazy { ShoppingRepository(database) }
    val catalog: CatalogRepository by lazy { CatalogRepository(database) }
    val history: HistoryRepository by lazy { HistoryRepository(database) }
    val reminders: ReminderRepository by lazy { ReminderRepository(database) }
    val backup: BackupRepository by lazy { BackupRepository(database, settings) }
    val scheduler: ReminderScheduler by lazy { ReminderScheduler(app, reminders) }
    val family: FamilyRepository by lazy { FamilyRepository(database, settings, shopping, BackendFactory.create(app)) }
}

class UbBazarApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        appScope.launch { container.scheduler.syncAll() }
    }
}
