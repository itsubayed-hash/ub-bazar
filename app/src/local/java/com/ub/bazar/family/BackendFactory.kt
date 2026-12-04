package com.ub.bazar.family

import android.content.Context

/** "local" flavor: no cloud code, no account, no keys. */
object BackendFactory {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): FamilyBackend = UnavailableBackend
}
