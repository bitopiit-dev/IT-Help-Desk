// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain.logic

import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.AssetStatus

enum class MaintenanceState { OVERDUE, DUE_SOON, OK, NOT_SCHEDULED, RETIRED }

data class MaintenanceStatus(
    val state: MaintenanceState,
    val nextDueAt: Long?,
    val daysRemaining: Long?,
    val label: String,
    val action: String,
)

enum class WarrantyState { EXPIRED, EXPIRING, OK, NONE, RETIRED }

data class WarrantyStatus(
    val state: WarrantyState,
    val daysRemaining: Long?,
    val label: String,
)

data class MaintenanceAlert(
    val asset: Asset,
    val maintenance: MaintenanceStatus,
    val warranty: WarrantyStatus,
    val severity: Int,
)

/** Local preventive-maintenance and warranty planning. No outside service is used. */
object MaintenancePlanner {
    const val DAY_MS: Long = 24L * 60 * 60 * 1000
    const val DUE_SOON_DAYS: Long = 14
    const val WARRANTY_SOON_DAYS: Long = 30

    fun maintenance(asset: Asset, now: Long): MaintenanceStatus {
        if (asset.status == AssetStatus.RETIRED) {
            return MaintenanceStatus(MaintenanceState.RETIRED, null, null, "Retired", "No maintenance needed.")
        }
        val last = asset.lastMaintenanceAt
        val interval = asset.maintenanceIntervalDays
        if (last == null || interval == null || interval <= 0) {
            return MaintenanceStatus(
                MaintenanceState.NOT_SCHEDULED,
                null,
                null,
                "Maintenance not scheduled",
                "Set last maintenance date and interval days.",
            )
        }
        val nextDue = last + interval.toLong() * DAY_MS
        val days = daysRemaining(nextDue, now)
        return when {
            days < 0 -> MaintenanceStatus(
                MaintenanceState.OVERDUE,
                nextDue,
                days,
                "Maintenance overdue by ${-days} day${plural(-days)}",
                "Service this asset now, then mark maintenance done.",
            )
            days <= DUE_SOON_DAYS -> MaintenanceStatus(
                MaintenanceState.DUE_SOON,
                nextDue,
                days,
                if (days == 0L) "Maintenance due today" else "Maintenance due in $days day${plural(days)}",
                "Plan the service before the due date.",
            )
            else -> MaintenanceStatus(
                MaintenanceState.OK,
                nextDue,
                days,
                "Maintenance OK · due in $days days",
                "No action needed yet.",
            )
        }
    }

    fun warranty(asset: Asset, now: Long): WarrantyStatus {
        if (asset.status == AssetStatus.RETIRED) return WarrantyStatus(WarrantyState.RETIRED, null, "Retired")
        val until = asset.warrantyUntil ?: return WarrantyStatus(WarrantyState.NONE, null, "No warranty date")
        val days = daysRemaining(until, now)
        return when {
            days < 0 -> WarrantyStatus(WarrantyState.EXPIRED, days, "Warranty expired ${-days} day${plural(-days)} ago")
            days <= WARRANTY_SOON_DAYS -> WarrantyStatus(
                WarrantyState.EXPIRING,
                days,
                if (days == 0L) "Warranty expires today" else "Warranty expires in $days day${plural(days)}",
            )
            else -> WarrantyStatus(WarrantyState.OK, days, "Warranty OK · $days days left")
        }
    }

    fun alerts(assets: List<Asset>, now: Long): List<MaintenanceAlert> =
        assets.mapNotNull { asset ->
            val maintenance = maintenance(asset, now)
            val warranty = warranty(asset, now)
            val severity = severity(maintenance, warranty)
            if (severity <= 0) null else MaintenanceAlert(asset, maintenance, warranty, severity)
        }.sortedWith(
            compareByDescending<MaintenanceAlert> { it.severity }
                .thenBy { it.maintenance.nextDueAt ?: Long.MAX_VALUE }
                .thenBy { it.asset.tag },
        )

    fun markDone(asset: Asset, now: Long): Asset =
        asset.copy(
            lastMaintenanceAt = now,
            maintenanceIntervalDays = asset.maintenanceIntervalDays?.takeIf { it > 0 } ?: 90,
            status = if (asset.status == AssetStatus.RETIRED) asset.status else AssetStatus.ACTIVE,
        )

    private fun severity(maintenance: MaintenanceStatus, warranty: WarrantyStatus): Int {
        var score = 0
        when (maintenance.state) {
            MaintenanceState.OVERDUE -> score = maxOf(score, 100)
            MaintenanceState.DUE_SOON -> score = maxOf(score, 70)
            else -> Unit
        }
        when (warranty.state) {
            WarrantyState.EXPIRED -> score = maxOf(score, 80)
            WarrantyState.EXPIRING -> score = maxOf(score, 60)
            else -> Unit
        }
        return score
    }

    private fun daysRemaining(target: Long, now: Long): Long =
        Math.floorDiv(target - now, DAY_MS)

    private fun plural(days: Long): String = if (days == 1L) "" else "s"
}
