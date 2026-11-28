// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk

import com.company.ithelpdesk.domain.model.AssetHistory
import com.company.ithelpdesk.domain.model.AssetTags
import com.company.ithelpdesk.domain.model.Ticket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssetTagsTest {

    @Test
    fun normalizeUppercasesAndReplacesSpaces() {
        assertEquals("BGL-PC-00125", AssetTags.normalize(" bgl pc 00125 "))
    }

    @Test
    fun qrPrefixIsRemoved() {
        assertEquals("BGL-PC-00125", AssetTags.fromQr("BGLASSET:bgl-pc-00125"))
        assertEquals("BGL-PC-00125", AssetTags.fromQr("BGL-PC-00125"))
    }

    @Test
    fun validityRejectsShortAndUnsafeTags() {
        assertTrue(AssetTags.isValid("BGL-PC-00125"))
        assertFalse(AssetTags.isValid("AB"))
        assertFalse(AssetTags.isValid("BGL/PC"))
        assertFalse(AssetTags.isValid(""))
    }

    @Test
    fun repeatFaultCountsLast90Days() {
        val now = 1_800_000_000_000L
        val day = 24L * 60 * 60 * 1000
        val tickets = listOf(
            ticket("1", now - day),
            ticket("2", now - 30 * day),
            ticket("3", now - 89 * day),
            ticket("4", now - 120 * day),
        )
        assertEquals(3, AssetHistory.recentCount(tickets, now))
        assertTrue(AssetHistory.isRepeatFault(tickets, now))
        assertFalse(AssetHistory.isRepeatFault(tickets.take(2), now))
    }

    private fun ticket(id: String, createdAt: Long) = Ticket(
        id = id,
        title = "Problem",
        description = "Details",
        category = "Hardware",
        requesterId = "u1",
        requesterName = "User",
        createdAt = createdAt,
    )
}
