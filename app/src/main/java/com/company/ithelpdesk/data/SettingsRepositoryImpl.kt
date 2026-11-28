// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.data

import com.company.ithelpdesk.domain.logic.AppVersion
import com.company.ithelpdesk.domain.model.AppUpdateInfo
import com.company.ithelpdesk.domain.model.Category
import com.company.ithelpdesk.domain.model.Department
import com.company.ithelpdesk.domain.model.SlaSettings
import com.company.ithelpdesk.domain.repository.SettingsRepository
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val db: FirebaseFirestore,
) : SettingsRepository {

    private val slaDoc get() = db.collection("settings").document("sla")
    private val categories get() = db.collection("categories")
    private val departments get() = db.collection("departments")

    override fun observeSla(): Flow<SlaSettings> = slaDoc.asFlow().map { it.toSlaSettings() }

    override suspend fun saveSla(settings: SlaSettings) {
        slaDoc.set(settings.toMap()).await()
    }

    override fun observeCategories(): Flow<List<Category>> =
        categories.asFlow().map { s -> s.documents.map { it.toCategory() }.sortedBy { it.name.lowercase() } }

    override suspend fun saveCategory(category: Category) {
        val ref = if (category.id.isBlank()) categories.document() else categories.document(category.id)
        ref.set(category.toMap()).await()
    }

    override suspend fun deleteCategory(id: String) {
        categories.document(id).delete().await()
    }

    override suspend fun addDefaultCategories() {
        val batch = db.batch()
        Category.DEFAULTS.forEach { batch.set(categories.document(it.id), it.toMap()) }
        batch.commit().await()
    }

    override fun observeDepartments(): Flow<List<Department>> =
        departments.asFlow().map { s -> s.documents.map { it.toDepartment() }.sortedBy { it.name.lowercase() } }

    override suspend fun saveDepartment(name: String) {
        departments.document().set(mapOf("name" to name.trim())).await()
    }

    override suspend fun deleteDepartment(id: String) {
        departments.document(id).delete().await()
    }

    private val appVersionDoc get() = db.collection("settings").document("version")

    /**
     * The newest release, read from GitHub (written automatically by every release), so nobody has to
     * edit anything after tagging. The `settings/version` document is only a fallback for when GitHub
     * cannot be reached; whichever says the higher version wins.
     */
    override suspend fun getAppUpdateInfo(): AppUpdateInfo {
        val fromGitHub = fetchLatestRelease()
        val fromFirestore = runCatching { appVersionDoc.get().await() }.getOrNull()
            ?.takeIf { it.exists() }
            ?.let { snap ->
                AppUpdateInfo(
                    latestVersionCode = snap.getLong("versionCode")?.toInt() ?: 0,
                    latestVersionName = snap.getString("versionName") ?: "",
                    downloadUrl = snap.getString("downloadUrl") ?: AppVersion.APK_URL,
                    notes = snap.getString("notes") ?: AppVersion.DEFAULT_NOTES,
                )
            }
        val best = listOfNotNull(fromGitHub, fromFirestore).maxByOrNull { it.latestVersionCode }
        if (best == null) {
            throw IllegalStateException("Could not reach the update server. Check your internet connection.")
        }
        return best
    }

    private suspend fun fetchLatestRelease(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(AppVersion.VERSION_URL).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 8_000
                conn.readTimeout = 8_000
                conn.instanceFollowRedirects = true
                conn.setRequestProperty("Cache-Control", "no-cache")
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
                val text = conn.inputStream.bufferedReader().use { it.readText().take(8_000) }
                AppVersion.parse(text)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    override suspend fun publishAppUpdate(info: AppUpdateInfo) {
        appVersionDoc.set(
            mapOf(
                "versionCode" to info.latestVersionCode,
                "versionName" to info.latestVersionName,
                "downloadUrl" to info.downloadUrl,
                "notes" to info.notes,
            ),
        ).await()
    }
}
