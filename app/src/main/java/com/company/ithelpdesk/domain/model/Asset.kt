// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain.model

enum class AssetStatus(val label: String) {
    ACTIVE("Active"),
    IN_REPAIR("In repair"),
    RETIRED("Retired"),
    ;

    companion object {
        fun from(value: String?): AssetStatus = entries.firstOrNull { it.name == value } ?: ACTIVE
    }
}

data class Asset(
    val id: String = "",
    val tag: String = "",
    val name: String = "",
    val type: String = "Other",
    val department: String = "",
    val location: String = "",
    val assignedUserName: String = "",
    val serialNumber: String = "",
    val warrantyUntil: Long? = null,
    val lastMaintenanceAt: Long? = null,
    val maintenanceIntervalDays: Int? = null,
    val status: AssetStatus = AssetStatus.ACTIVE,
    val notes: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long? = null,
    val createdBy: String = "",
    val updatedBy: String = "",
) {
    val displayName: String get() = name.ifBlank { tag }

    companion object {
        val TYPES = listOf("Desktop", "Laptop", "Printer", "Monitor", "Network device", "UPS", "Other")
    }
}

/** Asset tags are document IDs, so they are stored in one canonical form. */
object AssetTags {
    private val VALID = Regex("[A-Z0-9][A-Z0-9._-]{2,59}")

    fun normalize(raw: String): String =
        raw.trim().uppercase().replace(Regex("\\s+"), "-")

    fun isValid(raw: String): Boolean = VALID.matches(normalize(raw))

    fun fromQr(raw: String): String {
        val value = raw.trim()
        val tag = if (value.startsWith("BGLASSET:", ignoreCase = true)) value.substringAfter(':') else value
        return normalize(tag)
    }
}

object AssetHistory {
    const val REPEAT_WINDOW_MS: Long = 90L * 24 * 60 * 60 * 1000
    const val REPEAT_THRESHOLD: Int = 3

    fun recentCount(tickets: List<Ticket>, now: Long): Int =
        tickets.count { it.createdAt >= now - REPEAT_WINDOW_MS }

    fun isRepeatFault(tickets: List<Ticket>, now: Long): Boolean =
        recentCount(tickets, now) >= REPEAT_THRESHOLD
}
