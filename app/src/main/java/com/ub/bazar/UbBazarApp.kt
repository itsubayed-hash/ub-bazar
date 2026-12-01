package com.ub.bazar

import android.app.Application
import com.ub.bazar.data.AppDatabase
import com.ub.bazar.data.ShoppingRepository

class UbBazarApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.build(this) }
    val repository: ShoppingRepository by lazy { ShoppingRepository(database.shoppingDao()) }
}
