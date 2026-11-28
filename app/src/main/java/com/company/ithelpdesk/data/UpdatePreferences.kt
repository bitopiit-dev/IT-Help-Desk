// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Remembers when the person tapped "Later" on the update prompt, and whether we already checked this run. */
@Singleton
class UpdatePreferences @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("bgl_update_prefs", Context.MODE_PRIVATE)

    /** Set once per app process, so switching screens or accounts does not check again. */
    @Volatile var checkedThisRun: Boolean = false

    val snoozedVersionCode: Int get() = prefs.getInt("snoozed_code", 0)
    val snoozedAt: Long get() = prefs.getLong("snoozed_at", 0L)

    fun snooze(versionCode: Int, now: Long) {
        prefs.edit().putInt("snoozed_code", versionCode).putLong("snoozed_at", now).apply()
    }
}
