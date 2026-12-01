// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain.logic

import com.company.ithelpdesk.domain.model.Priority
import com.company.ithelpdesk.domain.model.SlaState
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.domain.model.TicketStatus
import kotlin.math.roundToInt

enum class SlaRiskLevel(val label: String) {
    LOW("Low"),
    WATCH("Watch"),
    HIGH("High"),
    CRITICAL("Critical"),
    BREACHED("Breached"),
}

data class SlaRisk(
    val score: Int,
    val level: SlaRiskLevel,
    val reason: String,
    val action: String,
    val remainingMs: Long?,
    val escalationLevel: Int,
)

/**
 * Local SLA breach forecast. It combines elapsed SLA time with assignment, priority,
 * response, reopen and workload signals so admins can escalate before the deadline.
 */
object SlaRiskPredictor {

    fun predict(ticket: Ticket, now: Long, assigneeOpenCount: Int = 0): SlaRisk {
        val remaining = SlaCalculator.remainingMs(ticket, now)
        if (!ticket.status.isOpen || ticket.slaResolveDueAt == null) {
            return SlaRisk(0, SlaRiskLevel.LOW, "No active SLA clock", "No action needed", remaining, 0)
        }

        val state = SlaCalculator.evaluate(ticket, now)
        if (state == SlaState.BREACHED) {
            return SlaRisk(
                score = 100,
                level = SlaRiskLevel.BREACHED,
                reason = "SLA deadline already passed",
                action = "Escalate now and update the requester",
                remainingMs = remaining,
                escalationLevel = 3,
            )
        }

        val factors = mutableListOf<String>()
        val resolveFraction = fraction(ticket.createdAt, ticket.slaResolveDueAt + SlaCalculator.pausedMs(ticket, now), now)
        val responseFraction = if (ticket.firstResponseAt == null && ticket.slaResponseDueAt != null) {
            fraction(ticket.createdAt, ticket.slaResponseDueAt, now)
        } else {
            0.0
        }
        val worstFraction = maxOf(resolveFraction, responseFraction)
        var score = (worstFraction.coerceIn(0.0, 1.0) * 68).roundToInt()
        if (worstFraction >= 0.75) factors += "75%+ of SLA time used"
        else if (worstFraction >= 0.5) factors += "half of SLA time used"

        when (ticket.priority) {
            Priority.CRITICAL -> { score += 18; factors += "critical priority" }
            Priority.HIGH -> { score += 11; factors += "high priority" }
            Priority.MEDIUM -> score += 5
            Priority.LOW -> Unit
        }
        if (ticket.assigneeId == null) { score += 12; factors += "unassigned" }
        if (ticket.status == TicketStatus.NEW) { score += 7; factors += "not started" }
        if (ticket.status == TicketStatus.REOPENED) { score += 10; factors += "reopened ticket" }
        if (ticket.firstResponseAt == null && responseFraction >= 0.75) {
            score += 14
            factors += "first response is late-risk"
        } else if (ticket.firstResponseAt == null && responseFraction >= 0.5) {
            score += 7
            factors += "waiting for first response"
        }
        if (ticket.reopenCount > 0) {
            score += (ticket.reopenCount * 4).coerceAtMost(10)
            factors += "reopened ${ticket.reopenCount} time(s)"
        }
        val triagePriority = ticket.triagePriority
        if (triagePriority != null && triagePriority.rank > ticket.priority.rank) {
            score += 6
            factors += "AI triage suggests ${triagePriority.label.lowercase()} priority"
        }
        when {
            assigneeOpenCount >= 8 -> { score += 12; factors += "assignee has $assigneeOpenCount open tickets" }
            assigneeOpenCount >= 5 -> { score += 8; factors += "assignee workload is high" }
            assigneeOpenCount >= 3 -> score += 4
        }
        when {
            remaining != null && remaining <= 30 * 60_000L -> { score += 14; factors += "under 30 minutes left" }
            remaining != null && remaining <= 2 * 60 * 60_000L -> { score += 8; factors += "under 2 hours left" }
        }
        if (ticket.status.isOnHold) {
            score -= 8
            factors += "SLA clock is paused on hold"
        }

        score = score.coerceIn(0, 99)
        val level = when {
            score >= 85 -> SlaRiskLevel.CRITICAL
            score >= 65 -> SlaRiskLevel.HIGH
            score >= 40 -> SlaRiskLevel.WATCH
            else -> SlaRiskLevel.LOW
        }
        val action = when (level) {
            SlaRiskLevel.CRITICAL -> "Escalate now: assign, reassign or start work immediately"
            SlaRiskLevel.HIGH -> "Start work now or reassign before it breaches"
            SlaRiskLevel.WATCH -> "Respond soon and keep an eye on the deadline"
            else -> "On track"
        }
        val escalation = when (level) {
            SlaRiskLevel.CRITICAL -> 3
            SlaRiskLevel.HIGH -> 2
            SlaRiskLevel.WATCH -> 1
            else -> 0
        }
        return SlaRisk(
            score = score,
            level = level,
            reason = factors.distinct().take(3).joinToString("; ").ifBlank { "SLA time is still comfortable" },
            action = action,
            remainingMs = remaining,
            escalationLevel = escalation,
        )
    }

    private fun fraction(start: Long, due: Long, now: Long): Double {
        val total = (due - start).coerceAtLeast(1)
        return (now - start).toDouble() / total
    }
}
