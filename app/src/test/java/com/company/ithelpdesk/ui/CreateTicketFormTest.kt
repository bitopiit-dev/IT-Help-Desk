// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui

import com.company.ithelpdesk.domain.model.Category
import com.company.ithelpdesk.ui.user.CreateTicketForm
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CreateTicketFormTest {
    @Test fun `empty form is invalid with messages for required fields`() {
        val f = CreateTicketForm()
        assertFalse(f.isValid)
        assertNotNull(f.titleError)
        assertNull(f.descriptionError)
        assertNotNull(f.categoryError)
    }

    @Test fun `filled form is valid`() {
        val f = CreateTicketForm(
            title = "Outlook keeps crashing",
            description = "Crashes every time I open the calendar",
            category = Category.DEFAULTS.first { it.name == "Email" },
        )
        assertTrue(f.isValid)
    }

    @Test fun `blank description is accepted when title and category are set`() {
        val f = CreateTicketForm(title = "Printer problem", description = "", category = Category.DEFAULTS.first())
        assertTrue(f.isValid)
    }
}
