// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain.logic

import com.company.ithelpdesk.domain.model.Priority
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.domain.model.UserProfile

/** A local, explainable triage suggestion. It never sends ticket text to an outside AI service. */
data class TriageSuggestion(
    val categoryName: String,
    val subCategory: String,
    val priority: Priority,
    val confidence: Int,
    val reason: String,
    val tags: List<String>,
    val team: String,
    val firstChecks: List<String>,
)

object SmartTriage {

    private data class Rule(
        val canonical: String,
        val aliases: Set<String>,
        val keywords: Map<String, Int>,
        val subCategories: List<Pair<String, Set<String>>>,
        val team: String,
        val firstChecks: List<String>,
    )

    private val rules = listOf(
        Rule(
            canonical = "Network",
            aliases = setOf("network", "wi-fi", "wifi", "internet", "lan"),
            keywords = mapOf(
                "internet" to 5, "internet nai" to 7, "no internet" to 7, "wifi" to 5, "wi-fi" to 5,
                "network" to 5, "lan" to 4, "vpn" to 5, "disconnect" to 4, "dropping" to 4,
                "slow internet" to 5, "internet slow" to 5, "net nai" to 7, "connection" to 3,
            ),
            subCategories = listOf(
                "Wi-Fi" to setOf("wifi", "wi-fi", "wireless", "dropping", "disconnect"),
                "Internet slow" to setOf("slow internet", "internet slow", "slow", "buffering", "lag"),
                "VPN" to setOf("vpn", "remote", "forticlient", "anyconnect"),
                "LAN / Cable" to setOf("lan", "cable", "ethernet", "port"),
            ),
            team = "Network support",
            firstChecks = listOf("Check if nearby users have the same network problem.", "Restart Wi-Fi/LAN connection and note the exact error."),
        ),
        Rule(
            canonical = "ERP",
            aliases = setOf("erp", "mis", "production system"),
            keywords = mapOf(
                "erp" to 7, "erp login" to 8, "cannot log in to erp" to 8, "erp report" to 6,
                "data correction" to 5, "production entry" to 4, "mis report" to 5,
            ),
            subCategories = listOf(
                "Login" to setOf("login", "log in", "cannot log", "password"),
                "Report" to setOf("report", "mis", "summary"),
                "Data correction" to setOf("data correction", "wrong data", "correction", "entry wrong"),
            ),
            team = "ERP support",
            firstChecks = listOf("Confirm the ERP username and exact error message.", "Check if the same login works on another PC."),
        ),
        Rule(
            canonical = "Printer",
            aliases = setOf("printer", "print", "scanner"),
            keywords = mapOf(
                "printer" to 6, "printing" to 5, "not printing" to 7, "print hocche na" to 7,
                "paper jam" to 7, "jam" to 5, "toner" to 5, "scanner" to 5, "scan" to 4,
            ),
            subCategories = listOf(
                "Not printing" to setOf("not printing", "print hocche na", "offline", "queue"),
                "Paper jam" to setOf("paper jam", "jam", "stuck paper"),
                "Toner / Ink" to setOf("toner", "ink", "cartridge", "fade"),
                "Scanner" to setOf("scanner", "scan"),
            ),
            team = "Printer support",
            firstChecks = listOf("Check printer power, paper, error light and selected printer.", "Clear stuck print jobs and try one test page."),
        ),
        Rule(
            canonical = "Email",
            aliases = setOf("email", "mail", "outlook"),
            keywords = mapOf(
                "email" to 6, "outlook" to 6, "mail" to 4, "cannot send" to 6, "cannot receive" to 6,
                "inbox" to 4, "outbox" to 5, "mailbox full" to 7, "spam" to 4, "phishing" to 6,
            ),
            subCategories = listOf(
                "Cannot send / receive" to setOf("cannot send", "cannot receive", "send", "receive", "outbox", "inbox"),
                "Outlook" to setOf("outlook", "pst", "profile"),
                "Mailbox full" to setOf("mailbox full", "quota", "storage full"),
                "Spam / Phishing" to setOf("spam", "phishing", "suspicious"),
            ),
            team = "Email support",
            firstChecks = listOf("Check internet and Outlook offline status.", "Look for a large stuck message in Outbox."),
        ),
        Rule(
            canonical = "Access / Password",
            aliases = setOf("access", "password", "account", "login"),
            keywords = mapOf(
                "password" to 6, "password vule" to 8, "vule gechi" to 7, "forgot password" to 8,
                "account locked" to 8, "locked" to 5, "login problem" to 5, "access" to 4,
                "shared drive" to 5, "permission" to 5,
            ),
            subCategories = listOf(
                "Password reset" to setOf("password", "forgot", "vule", "reset"),
                "Account locked" to setOf("locked", "lock", "disabled"),
                "New access" to setOf("new access", "access lagbe", "permission"),
                "Shared drive" to setOf("shared drive", "drive", "folder access"),
            ),
            team = "Access support",
            firstChecks = listOf("Check Caps Lock and keyboard language.", "Do not share the password in the ticket; IT will verify identity."),
        ),
        Rule(
            canonical = "Hardware",
            aliases = setOf("hardware", "pc", "laptop", "desktop", "monitor", "keyboard", "mouse"),
            keywords = mapOf(
                "pc slow" to 7, "computer slow" to 7, "laptop" to 4, "desktop" to 4, "monitor" to 6,
                "keyboard" to 6, "mouse" to 6, "no display" to 7, "black screen" to 6, "hang" to 4,
                "not turning on" to 7, "power" to 3, "ups" to 4,
            ),
            subCategories = listOf(
                "Laptop / Desktop" to setOf("pc", "laptop", "desktop", "slow", "hang", "power"),
                "Monitor" to setOf("monitor", "display", "screen", "no signal"),
                "Keyboard / Mouse" to setOf("keyboard", "mouse", "typing", "cursor", "click"),
                "Phone" to setOf("phone", "lan phone", "handset"),
            ),
            team = "Hardware support",
            firstChecks = listOf("Restart the device once and note any beep/error.", "Check power and cable connections before IT visits."),
        ),
        Rule(
            canonical = "Software",
            aliases = setOf("software", "application", "app", "windows", "office"),
            keywords = mapOf(
                "software" to 5, "install" to 5, "installation" to 5, "crash" to 5, "error" to 4,
                "not responding" to 6, "license" to 5, "update" to 4, "windows" to 4, "office" to 4,
                "excel" to 4, "word" to 4,
            ),
            subCategories = listOf(
                "Installation" to setOf("install", "installation", "setup"),
                "Crash / Error" to setOf("crash", "error", "not responding", "freeze"),
                "License" to setOf("license", "activation", "expired"),
                "Update" to setOf("update", "upgrade", "patch"),
            ),
            team = "Software support",
            firstChecks = listOf("Save work, reopen the app and capture the error text/photo.", "Restart the PC if updates are pending."),
        ),
        Rule(
            canonical = "Item Request",
            aliases = setOf("item request", "request", "new item", "procurement"),
            keywords = mapOf(
                "new mouse" to 7, "new keyboard" to 7, "need mouse" to 6, "need keyboard" to 6,
                "lagbe" to 3, "new pc" to 6, "new laptop" to 6, "ram lagbe" to 6, "ssd lagbe" to 6,
                "request" to 3, "replacement" to 4,
            ),
            subCategories = listOf(
                "Mouse" to setOf("mouse"),
                "Keyboard" to setOf("keyboard"),
                "Monitor" to setOf("monitor"),
                "PC" to setOf("pc", "desktop"),
                "Laptop" to setOf("laptop"),
                "RAM" to setOf("ram"),
                "SSD" to setOf("ssd"),
                "Other" to setOf("request", "lagbe", "need"),
            ),
            team = "IT procurement",
            firstChecks = listOf("Mention quantity, department and whether it replaces a broken item."),
        ),
    )

    private val criticalWords = listOf(
        "production stopped", "line stopped", "factory stopped", "server down", "all users", "everyone affected",
        "cannot work at all", "kaj bondho", "line bondho", "production bondho", "emergency", "urgent urgent",
    )
    private val highWords = listOf(
        "cannot work", "blocking", "not working", "kaj kore na", "cholche na", "hocche na", "nai",
        "cannot log", "login problem", "internet nai", "erp login", "down", "stopped", "urgent",
    )
    private val lowWords = listOf("whenever", "not urgent", "new request", "lagbe", "need new", "replacement")

    fun analyze(
        title: String,
        description: String,
        selectedCategory: String?,
        subCategory: String?,
        assetType: String,
        categoryNames: List<String>,
    ): TriageSuggestion? {
        val text = normalize("$title $description ${subCategory.orEmpty()} $assetType")
        val selected = normalize(selectedCategory.orEmpty())
        if (text.isBlank() && selected.isBlank()) return null

        val scored = rules.map { rule ->
            val hits = rule.keywords.filterKeys { containsPhrase(text, it) }
            var score = hits.values.sum()
            if (selected.isNotBlank() && rule.aliases.any { selected.contains(it) || it.contains(selected) }) score += 4
            if (assetType.isNotBlank() && rule.aliases.any { normalize(assetType).contains(it) }) score += 3
            Triple(rule, score, hits.keys.toList())
        }.sortedByDescending { it.second }

        val best = scored.firstOrNull() ?: return null
        if (best.second <= 0 && selected.isBlank()) return null
        val rule = best.first
        val secondScore = scored.getOrNull(1)?.second ?: 0
        val margin = (best.second - secondScore).coerceAtLeast(0)
        val confidence = (52 + best.second * 3 + margin * 3).coerceIn(45, 96)
        val categoryName = categoryNames.firstOrNull { matchesCategory(it, rule) } ?: rule.canonical
        val sub = rule.subCategories.firstOrNull { (_, keys) -> keys.any { containsPhrase(text, it) } }?.first
            ?: subCategory.orEmpty()
        val priority = priorityFor(text, rule)
        val tags = best.third.sortedByDescending { rule.keywords[it] ?: 0 }.take(4)
        val reason = when {
            tags.isNotEmpty() -> "Matched: ${tags.joinToString(", ")}"
            selected.isNotBlank() -> "Based on selected category and asset details"
            else -> "Based on ticket wording"
        }
        return TriageSuggestion(
            categoryName = categoryName,
            subCategory = sub,
            priority = priority,
            confidence = confidence,
            reason = reason,
            tags = tags,
            team = rule.team,
            firstChecks = rule.firstChecks,
        )
    }

    fun matchesCategory(categoryName: String, suggestion: TriageSuggestion): Boolean {
        val rule = rules.firstOrNull { it.canonical == suggestion.categoryName || it.team == suggestion.team } ?: return categoryName == suggestion.categoryName
        return matchesCategory(categoryName, rule)
    }

    fun suggestedAssignee(ticket: Ticket, admins: List<UserProfile>, openTickets: List<Ticket>): UserProfile? {
        if (admins.isEmpty()) return null
        val category = ticket.triageCategory.ifBlank { ticket.category }
        return admins.minWithOrNull(
            compareBy<UserProfile> { admin ->
                val mine = openTickets.filter { it.assigneeId == admin.uid && it.id != ticket.id }
                val sameCategory = mine.count { it.category.equals(category, ignoreCase = true) || it.triageCategory.equals(category, ignoreCase = true) }
                val critical = mine.count { it.priority == Priority.CRITICAL }
                val skillBonus = if (admin.extraFields.values.any { value ->
                        normalize(value).contains(normalize(category)) || normalize(value).contains(normalize(ticket.triageTeam))
                    }) 3 else 0
                mine.size * 4 + critical * 3 - sameCategory * 2 - skillBonus
            }.thenBy { it.name.lowercase() },
        )
    }

    private fun matchesCategory(categoryName: String, rule: Rule): Boolean {
        val name = normalize(categoryName)
        return name == normalize(rule.canonical) || rule.aliases.any { name.contains(it) || it.contains(name) }
    }

    private fun priorityFor(text: String, rule: Rule): Priority = when {
        criticalWords.any { containsPhrase(text, it) } -> Priority.CRITICAL
        rule.canonical == "Item Request" && lowWords.any { containsPhrase(text, it) } -> Priority.LOW
        highWords.any { containsPhrase(text, it) } -> Priority.HIGH
        rule.canonical in setOf("Network", "ERP") -> Priority.HIGH
        rule.canonical == "Item Request" -> Priority.LOW
        else -> Priority.MEDIUM
    }

    private fun normalize(value: String): String = value.lowercase().replace(Regex("[^a-z0-9\\s/-]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun containsPhrase(text: String, phrase: String): Boolean {
        val p = normalize(phrase)
        if (p.isBlank()) return false
        if (p.contains(' ') || p.contains('-') || p.contains('/')) return text.contains(p)
        var from = 0
        while (true) {
            val i = text.indexOf(p, from)
            if (i < 0) return false
            val before = if (i == 0) ' ' else text[i - 1]
            val afterIdx = i + p.length
            val after = if (afterIdx >= text.length) ' ' else text[afterIdx]
            if (!before.isLetterOrDigit() && !after.isLetterOrDigit()) return true
            from = i + 1
        }
    }
}
