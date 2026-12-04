package com.ub.bazar.family

import android.content.Context

/** "family" flavor: Firebase. Works only if the owner added their own app/google-services.json (see docs/SETUP.md). */
object BackendFactory {
    fun create(context: Context): FamilyBackend = FirebaseBackend(context.applicationContext)
}
