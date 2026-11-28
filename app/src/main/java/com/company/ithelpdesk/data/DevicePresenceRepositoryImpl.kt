// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.data

import android.content.Context
import android.os.Build
import com.company.ithelpdesk.BuildConfig
import com.company.ithelpdesk.domain.model.DevicePresence
import com.company.ithelpdesk.domain.model.UserProfile
import com.company.ithelpdesk.domain.repository.DevicePresenceRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DevicePresenceRepositoryImpl @Inject constructor(
    firestore: FirebaseFirestore,
    @ApplicationContext context: Context,
) : DevicePresenceRepository {
    private val devices = firestore.collection("devices")
    private val prefs = context.getSharedPreferences("bgl_device_prefs", Context.MODE_PRIVATE)

    private val deviceId: String
        get() {
            val existing = prefs.getString("device_id", null)
            if (!existing.isNullOrBlank()) return existing
            val created = UUID.randomUUID().toString()
            prefs.edit().putString("device_id", created).apply()
            return created
        }

    override suspend fun markActive(profile: UserProfile) {
        val now = System.currentTimeMillis()
        devices.document(deviceId).set(
            mapOf(
                "uid" to profile.uid,
                "userName" to profile.name.take(80),
                "email" to profile.email,
                "department" to profile.department.take(80),
                "deviceName" to "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80),
                "appVersion" to BuildConfig.VERSION_NAME,
                "isSignedIn" to true,
                "lastSeenAt" to now.toTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
    }

    override suspend fun markSignedOut(uid: String) {
        devices.document(deviceId).set(
            mapOf(
                "uid" to uid,
                "isSignedIn" to false,
                "lastSeenAt" to System.currentTimeMillis().toTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
    }

    override fun observeDevices(): Flow<List<DevicePresence>> =
        devices.orderBy("lastSeenAt", Query.Direction.DESCENDING).limit(500).asFlow()
            .map { snap -> snap.documents.mapNotNull { it.toDevicePresence() } }
}
