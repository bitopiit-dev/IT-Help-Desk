// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain

import com.company.ithelpdesk.domain.logic.AppVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppVersionTest {

    private val file = "versionCode=8\r\nversionName=2.1.5\r\n\r\n- Faster ticket list\r\n- Fixed chat photos\r\n"

    @Test fun `parses code, name and notes`() {
        val info = AppVersion.parse(file)!!
        assertEquals(8, info.latestVersionCode)
        assertEquals("2.1.5", info.latestVersionName)
        assertEquals("- Faster ticket list\n- Fixed chat photos", info.notes)
        assertEquals(AppVersion.APK_URL, info.downloadUrl)
    }

    @Test fun `missing notes fall back to the default text`() {
        assertEquals(AppVersion.DEFAULT_NOTES, AppVersion.parse("versionCode=8\nversionName=2.1.5")!!.notes)
    }

    @Test fun `rejects anything that is not a version file`() {
        assertNull(AppVersion.parse("<html>Not Found</html>"))
        assertNull(AppVersion.parse("versionCode=abc\nversionName=2.1.5"))
        assertNull(AppVersion.parse("versionCode=8"))
        assertNull(AppVersion.parse(""))
    }

    @Test fun `prompts only for a newer build, and respects a one-day snooze`() {
        val info = AppVersion.parse(file)!!
        val now = 10L * AppVersion.SNOOZE_MS
        assertFalse(AppVersion.shouldPrompt(info, 8, 0, 0, now))
        assertTrue(AppVersion.shouldPrompt(info, 7, 0, 0, now))
        assertFalse(AppVersion.shouldPrompt(info, 7, 8, now - 1000, now))
        assertTrue(AppVersion.shouldPrompt(info, 7, 8, now - AppVersion.SNOOZE_MS, now))
        assertTrue(AppVersion.shouldPrompt(info, 7, 7, now - 1000, now))
    }
}
