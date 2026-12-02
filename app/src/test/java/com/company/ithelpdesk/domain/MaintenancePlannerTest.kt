// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain

import com.company.ithelpdesk.domain.logic.MaintenancePlanner
import com.company.ithelpdesk.domain.logic.MaintenanceState
import com.company.ithelpdesk.domain.logic.WarrantyState
import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.AssetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaintenancePlannerTest {
    private val now = 1_700_000_000_000L
    private val day = MaintenancePlanner.DAY_MS

    @Test
    fun overdueMaintenanceAndExpiredWarrantyAlertFirst() {
        val asset = Asset(
            id = "BGL-PRN-00001",
            tag = "BGL-PRN-00001",
            lastMaintenanceAt = now - 100 * day,
            maintenanceIntervalDays = 90,
            warrantyUntil = now - day,
        )
        val maintenance = MaintenancePlanner.maintenance(asset, now)
        val warranty = MaintenancePlanner.warranty(asset, now)
        assertEquals(MaintenanceState.OVERDUE, maintenance.state)
        assertEquals(WarrantyState.EXPIRED, warranty.state)
        assertEquals(1, MaintenancePlanner.alerts(listOf(asset), now).size)
    }

    @Test
    fun dueSoonAndWarrantyExpiringAreDetected() {
        val asset = Asset(
            id = "BGL-PC-00001",
            tag = "BGL-PC-00001",
            lastMaintenanceAt = now - 80 * day,
            maintenanceIntervalDays = 90,
            warrantyUntil = now + 10 * day,
        )
        assertEquals(MaintenanceState.DUE_SOON, MaintenancePlanner.maintenance(asset, now).state)
        assertEquals(WarrantyState.EXPIRING, MaintenancePlanner.warranty(asset, now).state)
    }

    @Test
    fun markDoneResetsScheduleAndRetiredAssetsDoNotAlert() {
        val asset = Asset(id = "BGL-PC-00002", tag = "BGL-PC-00002", status = AssetStatus.IN_REPAIR)
        val done = MaintenancePlanner.markDone(asset, now)
        assertEquals(now, done.lastMaintenanceAt)
        assertEquals(90, done.maintenanceIntervalDays)
        assertEquals(AssetStatus.ACTIVE, done.status)
        assertTrue(MaintenancePlanner.alerts(listOf(done.copy(status = AssetStatus.RETIRED)), now).isEmpty())
    }
}
