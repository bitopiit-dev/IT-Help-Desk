// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain

import com.company.ithelpdesk.domain.logic.SmartTriage
import com.company.ithelpdesk.domain.model.Category
import com.company.ithelpdesk.domain.model.Priority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartTriageTest {

    private val categories = Category.DEFAULTS.map { it.name }

    private fun analyze(title: String, description: String = "") =
        SmartTriage.analyze(title, description, selectedCategory = null, subCategory = "", assetType = "", categoryNames = categories)

    @Test fun `bangla internet problem suggests network high priority`() {
        val s = analyze("Internet nai", "Office e internet cholche na")
        assertNotNull(s)
        assertEquals("Network", s!!.categoryName)
        assertEquals(Priority.HIGH, s.priority)
        assertTrue(s.confidence >= 70)
    }

    @Test fun `erp login suggests erp login`() {
        val s = analyze("ERP login problem", "Cannot log in to ERP")
        assertEquals("ERP", s!!.categoryName)
        assertEquals("Login", s.subCategory)
        assertEquals(Priority.HIGH, s.priority)
    }

    @Test fun `password forgotten suggests access reset`() {
        val s = analyze("Password vule gechi")
        assertEquals("Access / Password", s!!.categoryName)
        assertEquals("Password reset", s.subCategory)
        assertEquals(Priority.MEDIUM, s.priority)
    }

    @Test fun `production stopped becomes critical`() {
        val s = analyze("Production stopped", "ERP entry cannot work, line stopped")
        assertEquals(Priority.CRITICAL, s!!.priority)
    }

    @Test fun `new mouse is a low priority item request`() {
        val s = analyze("New mouse lagbe", "Replacement for broken mouse")
        assertEquals("Item Request", s!!.categoryName)
        assertEquals("Mouse", s.subCategory)
        assertEquals(Priority.LOW, s.priority)
    }

    @Test fun `blank ticket has no suggestion`() {
        assertNull(analyze("", ""))
    }

    @Test fun `suggested assignee prefers least loaded admin`() {
        val newTicket = ticket { copy(id = "new", category = "Network", triageCategory = "Network", triageTeam = "Network support") }
        val open = listOf(
            ticket(assigneeId = tech.uid) { copy(id = "a") },
            ticket(assigneeId = tech.uid) { copy(id = "b") },
            ticket(assigneeId = tech.uid) { copy(id = "c") },
        )
        val suggested = SmartTriage.suggestedAssignee(newTicket, listOf(tech, admin), open)
        assertEquals(admin.uid, suggested!!.uid)
    }
}
