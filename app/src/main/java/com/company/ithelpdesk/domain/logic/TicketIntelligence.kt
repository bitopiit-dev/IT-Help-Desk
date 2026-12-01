// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain.logic

import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.AssetHistory
import com.company.ithelpdesk.domain.model.AssetStatus
import com.company.ithelpdesk.domain.model.Priority
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.domain.model.TicketStatus

data class SimilarTicket(
    val ticket: Ticket,
    val score: Int,
    val reason: String,
)

data class SolutionSuggestion(
    val ticket: Ticket,
    val score: Int,
    val solution: String,
)

data class AssetHealth(
    val score: Int,
    val label: String,
    val reason: String,
    val action: String,
)

/**
 * Local, explainable ticket intelligence: duplicate detection, solution memory and asset health.
 * It uses only ticket/asset data already in the app, so it works without an external AI service.
 */
object TicketIntelligence {

    private val stopWords = setOf(
        "the", "a", "an", "is", "are", "not", "no", "to", "of", "in", "on", "for", "and", "or",
        "problem", "issue", "please", "help", "kore", "koren", "hocche", "hoi", "na", "nai",
        "amar", "amader", "ekta", "ta", "te", "e", "theke", "korey", "dao", "din",
    )

    fun duplicates(
        title: String,
        description: String,
        category: String?,
        subCategory: String,
        assetId: String,
        assetTag: String,
        department: String,
        location: String,
        tickets: List<Ticket>,
        excludeId: String = "",
    ): List<SimilarTicket> = tickets
        .filter { it.status.isOpen && it.id != excludeId }
        .map { ticket ->
            val score = score(title, description, category, subCategory, assetId, assetTag, department, location, ticket)
            SimilarTicket(ticket, score.first, score.second)
        }
        .filter { it.score >= 45 }
        .sortedWith(compareByDescending<SimilarTicket> { it.score }.thenByDescending { it.ticket.createdAt })
        .take(3)

    fun duplicatesForTicket(ticket: Ticket, tickets: List<Ticket>): List<SimilarTicket> = duplicates(
        title = ticket.title,
        description = ticket.description,
        category = ticket.category,
        subCategory = ticket.subCategory,
        assetId = ticket.assetId,
        assetTag = ticket.assetTag,
        department = ticket.department,
        location = ticket.location,
        tickets = tickets,
        excludeId = ticket.id,
    )

    fun solutions(
        title: String,
        description: String,
        category: String?,
        subCategory: String,
        assetId: String,
        assetTag: String,
        department: String,
        location: String,
        tickets: List<Ticket>,
        excludeId: String = "",
    ): List<SolutionSuggestion> = tickets
        .filter { !it.status.isOpen && it.status != TicketStatus.CANCELLED && it.id != excludeId && it.resolution != null }
        .map { ticket ->
            val score = score(title, description, category, subCategory, assetId, assetTag, department, location, ticket)
            val resolution = ticket.resolution!!
            val solution = listOf(resolution.actionTaken, resolution.rootCause, resolution.partsUsed)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            SolutionSuggestion(ticket, score.first, solution)
        }
        .filter { it.score >= 35 && it.solution.isNotBlank() }
        .sortedWith(compareByDescending<SolutionSuggestion> { it.score }.thenByDescending { it.ticket.resolvedAt ?: it.ticket.createdAt })
        .take(3)

    fun solutionsForTicket(ticket: Ticket, tickets: List<Ticket>): List<SolutionSuggestion> = solutions(
        title = ticket.title,
        description = ticket.description,
        category = ticket.category,
        subCategory = ticket.subCategory,
        assetId = ticket.assetId,
        assetTag = ticket.assetTag,
        department = ticket.department,
        location = ticket.location,
        tickets = tickets,
        excludeId = ticket.id,
    )

    fun assetHealth(asset: Asset, tickets: List<Ticket>, now: Long): AssetHealth {
        if (asset.status == AssetStatus.RETIRED) {
            return AssetHealth(0, "Retired", "Asset is retired", "Keep it out of active support")
        }
        val open = tickets.filter { it.status.isOpen }
        val recent = AssetHistory.recentCount(tickets, now)
        val criticalOpen = open.count { it.priority == Priority.CRITICAL }
        val reopened = tickets.count { it.reopenCount > 0 }
        var score = 100
        val reasons = mutableListOf<String>()
        if (open.isNotEmpty()) {
            score -= minOf(32, open.size * 8)
            reasons += "${open.size} open ticket${if (open.size == 1) "" else "s"}"
        }
        if (recent > 0) {
            score -= minOf(28, recent * 7)
            reasons += "$recent tickets in 90 days"
        }
        if (criticalOpen > 0) {
            score -= criticalOpen * 10
            reasons += "$criticalOpen critical open"
        }
        if (reopened > 0) {
            score -= minOf(15, reopened * 5)
            reasons += "$reopened reopened"
        }
        if (asset.status == AssetStatus.IN_REPAIR) {
            score -= 25
            reasons += "marked in repair"
        }
        if (asset.warrantyUntil != null && asset.warrantyUntil < now) {
            score -= 8
            reasons += "warranty expired"
        }
        val finalScore = score.coerceIn(0, 100)
        val label = when {
            finalScore >= 85 -> "Excellent"
            finalScore >= 70 -> "Good"
            finalScore >= 50 -> "Watch"
            else -> "Poor"
        }
        val action = when {
            finalScore >= 85 -> "No action needed"
            finalScore >= 70 -> "Monitor normally"
            finalScore >= 50 -> "Plan preventive check"
            else -> "Inspect, repair or replace soon"
        }
        return AssetHealth(
            score = finalScore,
            label = label,
            reason = reasons.ifEmpty { listOf("No recent faults") }.joinToString("; "),
            action = action,
        )
    }

    private fun score(
        title: String,
        description: String,
        category: String?,
        subCategory: String,
        assetId: String,
        assetTag: String,
        department: String,
        location: String,
        ticket: Ticket,
    ): Pair<Int, String> {
        val queryTokens = tokens("$title $description")
        val ticketTokens = tokens("${ticket.title} ${ticket.description} ${ticket.category} ${ticket.subCategory} ${ticket.triageTags.joinToString(" ")}")
        val union = queryTokens union ticketTokens
        val overlap = if (union.isEmpty()) 0 else ((queryTokens intersect ticketTokens).size * 55) / union.size
        var score = overlap
        val reasons = mutableListOf<String>()
        if (overlap >= 20) reasons += "similar wording"
        if (!category.isNullOrBlank() && category.equals(ticket.category, ignoreCase = true)) {
            score += 15
            reasons += "same category"
        }
        if (subCategory.isNotBlank() && subCategory.equals(ticket.subCategory, ignoreCase = true)) {
            score += 10
            reasons += "same sub-category"
        }
        val sameAsset = (assetId.isNotBlank() && assetId == ticket.assetId) ||
            (assetTag.isNotBlank() && assetTag.equals(ticket.assetTag, ignoreCase = true))
        if (sameAsset) {
            score += 25
            reasons += "same asset"
        }
        if (department.isNotBlank() && department.equals(ticket.department, ignoreCase = true)) {
            score += 5
            reasons += "same department"
        }
        if (location.isNotBlank() && location.equals(ticket.location, ignoreCase = true)) {
            score += 5
            reasons += "same location"
        }
        return score.coerceIn(0, 100) to reasons.ifEmpty { listOf("related ticket") }.joinToString("; ")
    }

    private fun tokens(text: String): Set<String> = text.lowercase()
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .map { it.trim() }
        .filter { it.length >= 3 && it !in stopWords }
        .toSet()
}
