// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain

import com.company.ithelpdesk.domain.logic.SlaRiskLevel
import com.company.ithelpdesk.domain.logic.SlaRiskPredictor
import com.company.ithelpdesk.domain.model.Priority
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.domain.model.TicketStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlaRiskPredictorTest {
    private val hour = 60 * 60_000L

    private fun ticket(
        priority: Priority = Priority.MEDIUM,
        status: TicketStatus = TicketStatus.IN_PROGRESS,
        assigneeId: String? = "admin1",
        firstResponseAt: Long? = 10 * 60_000L,
        reopenCount: Int = 0,
        triagePriority: Priority? = null,
    ) = Ticket(
        id = "t1",
        title = "Network down",
        description = "Internet not working",
        category = "Network",
        priority = priority,
        status = status,
        requesterId = "u1",
        requesterName = "User",
        assigneeId = assigneeId,
        createdAt = 0,
        firstResponseAt = firstResponseAt,
        slaResponseDueAt = hour,
        slaResolveDueAt = 8 * hour,
        reopenCount = reopenCount,
        triagePriority = triagePriority,
    )

    @Test fun `early assigned ticket is low risk`() {
        val risk = SlaRiskPredictor.predict(ticket(), hour)
        assertEquals(SlaRiskLevel.LOW, risk.level)
        assertTrue(risk.score < 40)
    }

    @Test fun `late unassigned critical ticket is critical risk`() {
        val risk = SlaRiskPredictor.predict(
            ticket(priority = Priority.CRITICAL, status = TicketStatus.NEW, assigneeId = null),
            7 * hour,
        )
        assertTrue(risk.score >= 85)
        assertEquals(SlaRiskLevel.CRITICAL, risk.level)
        assertEquals(3, risk.escalationLevel)
    }

    @Test fun `breached ticket scores 100`() {
        val risk = SlaRiskPredictor.predict(ticket(), 9 * hour)
        assertEquals(100, risk.score)
        assertEquals(SlaRiskLevel.BREACHED, risk.level)
    }

    @Test fun `workload and reopen signals raise risk`() {
        val calm = SlaRiskPredictor.predict(ticket(), 4 * hour, assigneeOpenCount = 1)
        val loaded = SlaRiskPredictor.predict(
            ticket(reopenCount = 2, triagePriority = Priority.CRITICAL),
            4 * hour,
            assigneeOpenCount = 9,
        )
        assertTrue(loaded.score > calm.score)
    }

    @Test fun `closed ticket has no active risk`() {
        val risk = SlaRiskPredictor.predict(ticket(status = TicketStatus.CLOSED), 4 * hour)
        assertEquals(0, risk.score)
        assertEquals(SlaRiskLevel.LOW, risk.level)
    }
}
