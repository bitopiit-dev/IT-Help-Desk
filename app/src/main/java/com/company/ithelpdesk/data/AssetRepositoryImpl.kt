// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.data

import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.AssetTags
import com.company.ithelpdesk.domain.model.UserProfile
import com.company.ithelpdesk.domain.repository.AssetRepository
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AssetRepositoryImpl @Inject constructor(
    private val db: FirebaseFirestore,
) : AssetRepository {

    private val assets get() = db.collection("assets")

    override fun observeAssets(): Flow<List<Asset>> =
        assets.asFlow().map { snap ->
            snap.documents.mapNotNull { it.toAsset() }.sortedBy { it.tag.lowercase() }
        }

    override suspend fun getByTag(tag: String): Asset? {
        val id = AssetTags.normalize(tag)
        if (!AssetTags.isValid(id)) return null
        return runCatching { assets.document(id).get().await().toAsset() }.getOrNull()
    }

    override suspend fun save(asset: Asset, actor: UserProfile) {
        val id = AssetTags.normalize(asset.tag)
        require(AssetTags.isValid(id)) { "Asset tag must be 3-60 letters, numbers, dots, dashes or underscores." }
        val existing = runCatching { assets.document(id).get().await().toAsset() }.getOrNull()
        val toSave = asset.copy(
            id = id,
            tag = id,
            name = asset.name.trim(),
            department = asset.department.trim(),
            location = asset.location.trim(),
            assignedUserName = asset.assignedUserName.trim(),
            serialNumber = asset.serialNumber.trim(),
            notes = asset.notes.trim(),
            createdAt = existing?.createdAt ?: 0L,
            createdBy = existing?.createdBy?.ifBlank { actor.uid } ?: actor.uid,
            updatedBy = actor.uid,
        )
        assets.document(id).set(toSave.toMap()).await()
    }

    override suspend fun importAssets(assets: List<Asset>, actor: UserProfile): Int {
        var imported = 0
        assets.forEach { asset ->
            save(asset, actor)
            imported++
        }
        return imported
    }
}
