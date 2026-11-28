// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain.model

/** One installed app copy that has signed in at least once on a device. */
data class DevicePresence(
    val deviceId: String,
    val uid: String,
    val userName: String = "",
    val email: String = "",
    val department: String = "",
    val deviceName: String = "",
    val appVersion: String = "",
    val isSignedIn: Boolean = false,
    val lastSeenAt: Long = 0L,
) {
    fun isActiveNow(now: Long): Boolean = isSignedIn && now - lastSeenAt <= ACTIVE_NOW_MS
    fun wasActiveToday(now: Long): Boolean = now - lastSeenAt <= DAY_MS

    companion object {
        const val ACTIVE_NOW_MS = 10 * 60 * 1000L
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
