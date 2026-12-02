// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk

import com.company.ithelpdesk.domain.logic.AssetCsv
import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.AssetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssetCsvTest {

    @Test
    fun parsesTemplateRowsWithQuotedCommas() {
        val csv = """
            tag,name,type,department,location,assignedUserName,serialNumber,warrantyUntil,status,notes
            bgl-pc-00001,Accounts PC 01,Desktop,Accounts,"SFB 7, Floor 2",,SN-1,2027-06-30,ACTIVE,Main PC
            BGL-PRN-00001,Accounts Printer,Printer,Accounts,"SFB 7, Floor 2",,SN-2,,IN_REPAIR,
        """.trimIndent()
        val result = AssetCsv.parse(csv)
        assertEquals(2, result.assets.size)
        assertTrue(result.errors.isEmpty())
        assertEquals("BGL-PC-00001", result.assets[0].tag)
        assertEquals("SFB 7, Floor 2", result.assets[0].location)
        assertEquals(AssetStatus.IN_REPAIR, result.assets[1].status)
    }

    @Test
    fun skipsInvalidDuplicateAndBadWarrantyRows() {
        val csv = """
            tag,name,warrantyUntil
            BGL-PC-00001,PC 1,2027-01-01
            BGL-PC-00001,Duplicate,
            BAD TAG!,Bad,
            BGL-PC-00002,PC 2,30-06-2027
        """.trimIndent()
        val result = AssetCsv.parse(csv)
        assertEquals(1, result.assets.size)
        assertEquals(3, result.errors.size)
    }

    @Test
    fun exportRoundTripsThroughImport() {
        val assets = listOf(
            Asset(
                id = "BGL-PC-00001", tag = "BGL-PC-00001", name = "Accounts PC 01", type = "Desktop",
                department = "Accounts", location = "SFB 7, Floor 2", notes = "Main \"PC\"",
                maintenanceIntervalDays = 90,
            ),
        )
        val result = AssetCsv.parse(AssetCsv.toCsv(assets))
        assertEquals(1, result.assets.size)
        assertEquals("SFB 7, Floor 2", result.assets[0].location)
        assertEquals("Main \"PC\"", result.assets[0].notes)
        assertEquals(90, result.assets[0].maintenanceIntervalDays)
    }

    @Test
    fun missingTagHeaderFails() {
        val result = AssetCsv.parse("name,type\nPC 1,Desktop")
        assertTrue(result.assets.isEmpty())
        assertEquals(1, result.errors.size)
    }
}
