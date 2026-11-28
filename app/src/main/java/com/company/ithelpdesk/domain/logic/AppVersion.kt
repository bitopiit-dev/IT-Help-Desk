// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain.logic

import com.company.ithelpdesk.domain.model.AppUpdateInfo

/**
 * Every GitHub release carries a small `version.txt` next to the APK (written by release.yml):
 *
 *     versionCode=8
 *     versionName=2.1.5
 *
 *     - Notes from CHANGELOG.md, one per line…
 *
 * The app reads it from releases/latest/download/version.txt. That URL is served by GitHub's
 * download CDN, so it has no API rate limit even when every phone in the office shares one IP.
 */
object AppVersion {
    const val REPO_URL = "https://github.com/bitopiit-dev/IT-Help-Desk"
    const val VERSION_URL = "$REPO_URL/releases/latest/download/version.txt"
    const val APK_URL = "$REPO_URL/releases/latest/download/BGL-IT_Help.apk"
    const val DEFAULT_NOTES = "Bug fixes and performance improvements."

    /** Returns null when the text is not a valid version file. */
    fun parse(text: String): AppUpdateInfo? {
        val lines = text.replace("\r", "").lines()
        val blank = lines.indexOfFirst { it.isBlank() }.let { if (it < 0) lines.size else it }
        val header = lines.take(blank).mapNotNull { line ->
            val i = line.indexOf('=')
            if (i <= 0) null else line.substring(0, i).trim() to line.substring(i + 1).trim()
        }.toMap()
        val code = header["versionCode"]?.toIntOrNull()?.takeIf { it > 0 } ?: return null
        val name = header["versionName"]?.takeIf { it.isNotBlank() } ?: return null
        val notes = lines.drop(blank + 1).joinToString("\n").trim().take(1500)
        return AppUpdateInfo(
            latestVersionCode = code,
            latestVersionName = name,
            downloadUrl = APK_URL,
            notes = notes.ifBlank { DEFAULT_NOTES },
        )
    }

    fun isNewer(latest: AppUpdateInfo, currentVersionCode: Int): Boolean = latest.latestVersionCode > currentVersionCode

    /** "Later" hides the prompt for a day, unless an even newer version comes out. */
    const val SNOOZE_MS: Long = 24L * 60 * 60 * 1000

    fun shouldPrompt(
        latest: AppUpdateInfo,
        currentVersionCode: Int,
        snoozedVersionCode: Int,
        snoozedAt: Long,
        now: Long,
    ): Boolean {
        if (!isNewer(latest, currentVersionCode)) return false
        if (latest.latestVersionCode > snoozedVersionCode) return true
        return now - snoozedAt >= SNOOZE_MS
    }
}
