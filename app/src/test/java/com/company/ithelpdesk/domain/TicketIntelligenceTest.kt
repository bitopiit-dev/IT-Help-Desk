// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain

import com.company.ithelpdesk.domain.logic.TicketIntelligence
import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.Priority
import com.company.ithelpdesk.domain.model.Resolution
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.domain.model.TicketStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TicketIntelligenceTest {
    private fun ticket(
        id: String,
        title: String,
        description: String,
        status: TicketStatus = TicketStatus.IN_PROGRESS,
        assetId: String = "BGL-PRN-00001",
        resolution: Resolution? = null,
        priority: Priority = Priority.MEDIUM,
        createdAt: Long = 1_000L,
        reopenCount: Int = 0,
    ) = Ticket(
        id = id,
        title = title,
        description = description,
        category = "Printer",
        subCategory = "Not printing",
        priority = priority,
        status = status,
        requesterId = "u1",
        requesterName = "User",
        department = "Production",
        location = "SFB 7",
        assetId = assetId,
        assetTag = assetId,
        createdAt = createdAt,
        resolvedAt = if (status.isOpen) null else createdAt + 1_000L,
        resolution = resolution,
        reopenCount = reopenCount,
    )

    @Test fun `duplicate detector finds similar open ticket`() {
        val existing = ticket("t1", "Printer not printing", "Printer paper jam and not printing")
        val duplicates = TicketIntelligence.duplicates(
            title = "Printer not printing",
            description = "Printer paper jam again",
            category = "Printer",
            subCategory = "Not printing",
            assetId = "BGL-PRN-00001",
            assetTag = "BGL-PRN-00001",
            department = "Production",
            location = "SFB 7",
            tickets = listOf(existing),
        )
        assertEquals(1, duplicates.size)
        assertTrue(duplicates.first().score >= 45)
    }

    @Test fun `solution memory returns past fix`() {
        val fixed = ticket(
            id = "t2",
            title = "Printer not printing",
            description = "Printer paper jam",
            status = TicketStatus.RESOLVED,
            resolution = Resolution("Paper jam", "Cleared jam and restarted printer", "Printer"),
        )
        val solutions = TicketIntelligence.solutions(
            title = "Printer not printing",
            description = "Printer paper jam again",
            category = "Printer",
            subCategory = "Not printing",
            assetId = "BGL-PRN-00001",
            assetTag = "BGL-PRN-00001",
            department = "Production",
            location = "SFB 7",
            tickets = listOf(fixed),
        )
        assertEquals(1, solutions.size)
        assertTrue(solutions.first().solution.contains("Cleared jam"))
    }

    @Test fun `asset health drops with repeat critical faults`() {
        val now = 100L * 24 * 60 * 60 * 1000
        val tickets = listOf(
            ticket("a", "Printer down", "Printer down", priority = Priority.CRITICAL, createdAt = now - 1_000L, reopenCount = 1),
            ticket("b", "Printer jam", "Printer jam", createdAt = now - 2_000L),
            ticket("c", "Printer offline", "Printer offline", createdAt = now - 3_000L),
        )
        val health = TicketIntelligence.assetHealth(Asset(id = "BGL-PRN-00001", tag = "BGL-PRN-00001"), tickets, now)
        assertTrue(health.score < 70)
        assertTrue(health.reason.contains("open"))
    }
}
