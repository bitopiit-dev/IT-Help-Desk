// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.domain.logic

import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.AssetStatus
import com.company.ithelpdesk.domain.model.AssetTags
import java.time.LocalDate
import java.time.ZoneId

data class AssetCsvResult(
    val assets: List<Asset>,
    val errors: List<String>,
)

/** Parses the asset starter-kit CSV. Header names are case-insensitive and may be in any order. */
object AssetCsv {
    const val MAX_ROWS = 500

    fun parse(text: String): AssetCsvResult {
        val rows = parseRows(text.removePrefix("\uFEFF")).filter { row -> row.any { it.isNotBlank() } }
        if (rows.isEmpty()) return AssetCsvResult(emptyList(), listOf("CSV file is empty."))
        val header = rows.first().map { it.trim().lowercase() }
        val tagIndex = header.indexOf("tag")
        if (tagIndex < 0) return AssetCsvResult(emptyList(), listOf("CSV header must include a tag column."))

        fun cell(row: List<String>, name: String): String {
            val i = header.indexOf(name)
            return if (i >= 0 && i < row.size) row[i].trim() else ""
        }

        val assets = mutableListOf<Asset>()
        val errors = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        rows.drop(1).take(MAX_ROWS).forEachIndexed { index, row ->
            val line = index + 2
            val tag = AssetTags.normalize(cell(row, "tag"))
            if (!AssetTags.isValid(tag)) {
                errors += "Line $line: invalid asset tag"
                return@forEachIndexed
            }
            if (!seen.add(tag)) {
                errors += "Line $line: duplicate tag $tag"
                return@forEachIndexed
            }
            val warrantyText = cell(row, "warrantyuntil")
            val warranty = if (warrantyText.isBlank()) null else runCatching {
                LocalDate.parse(warrantyText).atStartOfDay(ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli()
            }.getOrNull()
            if (warrantyText.isNotBlank() && warranty == null) {
                errors += "Line $line: warrantyUntil must be YYYY-MM-DD"
                return@forEachIndexed
            }
            val maintenanceText = cell(row, "lastmaintenanceat")
            val lastMaintenance = if (maintenanceText.isBlank()) null else runCatching {
                LocalDate.parse(maintenanceText).atStartOfDay(ZoneId.of("Asia/Dhaka")).toInstant().toEpochMilli()
            }.getOrNull()
            if (maintenanceText.isNotBlank() && lastMaintenance == null) {
                errors += "Line $line: lastMaintenanceAt must be YYYY-MM-DD"
                return@forEachIndexed
            }
            val intervalText = cell(row, "maintenanceintervaldays")
            val interval = if (intervalText.isBlank()) null else intervalText.toIntOrNull()
            if (intervalText.isNotBlank() && (interval == null || interval !in 1..3650)) {
                errors += "Line $line: maintenanceIntervalDays must be 1-3650"
                return@forEachIndexed
            }
            val statusText = cell(row, "status").uppercase().replace(' ', '_')
            val status = AssetStatus.entries.firstOrNull { it.name == statusText || it.label.equals(cell(row, "status"), true) }
                ?: AssetStatus.ACTIVE
            assets += Asset(
                id = tag,
                tag = tag,
                name = cell(row, "name").take(80),
                type = cell(row, "type").ifBlank { "Other" }.take(40),
                department = cell(row, "department").take(80),
                location = cell(row, "location").take(120),
                assignedUserName = cell(row, "assignedusername").take(80),
                serialNumber = cell(row, "serialnumber").take(80),
                warrantyUntil = warranty,
                lastMaintenanceAt = lastMaintenance,
                maintenanceIntervalDays = interval,
                status = status,
                notes = cell(row, "notes").take(500),
            )
        }
        if (rows.size - 1 > MAX_ROWS) errors += "Only the first $MAX_ROWS rows were imported."
        return AssetCsvResult(assets, errors)
    }

    fun toCsv(assets: List<Asset>): String {
        val zone = ZoneId.of("Asia/Dhaka")
        fun esc(value: String): String =
            if (value.any { it == ',' || it == '"' || it == '\n' }) "\"" + value.replace("\"", "\"\"") + "\"" else value
        return buildString {
            appendLine("tag,name,type,department,location,assignedUserName,serialNumber,warrantyUntil,lastMaintenanceAt,maintenanceIntervalDays,status,notes")
            assets.sortedBy { it.tag }.forEach { asset ->
                val warranty = asset.warrantyUntil?.let {
                    java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString()
                } ?: ""
                val lastMaintenance = asset.lastMaintenanceAt?.let {
                    java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString()
                } ?: ""
                appendLine(
                    listOf(
                        asset.tag, asset.name, asset.type, asset.department, asset.location,
                        asset.assignedUserName, asset.serialNumber, warranty, lastMaintenance,
                        asset.maintenanceIntervalDays?.toString() ?: "", asset.status.name, asset.notes,
                    ).joinToString(",") { esc(it) },
                )
            }
        }
    }

    private fun parseRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        var field = StringBuilder()
        var quoted = false
        var i = 0
        fun endField() {
            row += field.toString()
            field = StringBuilder()
        }
        fun endRow() {
            endField()
            rows += row
            row = mutableListOf()
        }
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }
                c == '"' -> quoted = !quoted
                !quoted && c == ',' -> endField()
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++
                    endRow()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }
}
