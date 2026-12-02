// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.admin

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.company.ithelpdesk.domain.logic.AssetCsv
import com.company.ithelpdesk.domain.logic.MaintenancePlanner
import com.company.ithelpdesk.domain.logic.MaintenanceState
import com.company.ithelpdesk.domain.logic.TicketIntelligence
import com.company.ithelpdesk.domain.logic.WarrantyState
import com.company.ithelpdesk.domain.model.Asset
import com.company.ithelpdesk.domain.model.AssetHistory
import com.company.ithelpdesk.domain.model.AssetStatus
import com.company.ithelpdesk.domain.model.AssetTags
import com.company.ithelpdesk.ui.components.AppCard
import com.company.ithelpdesk.ui.components.EmptyState
import com.company.ithelpdesk.ui.components.LoadingBox
import com.company.ithelpdesk.util.formatDate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun AssetsScreen(onBack: () -> Unit, onOpenTicket: (String) -> Unit, viewModel: AssetViewModel = hiltViewModel()) {
    val assets by viewModel.assetList.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var query by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf<AssetStatus?>(null) }
    var editing by remember { mutableStateOf<Asset?>(null) }
    var selected by remember { mutableStateOf<Asset?>(null) }
    val context = LocalContext.current
    val csvSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                    writer.write(AssetCsv.toCsv(viewModel.assetList.value.orEmpty()))
                }
            }
        }
    }
    val csvPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            }.getOrNull()
            if (text.isNullOrBlank()) {
                viewModel.importCsv("")
            } else {
                viewModel.importCsv(text)
            }
        }
    }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    AdminSubPage(
        "Assets",
        onBack,
        snackbar,
        fab = { FloatingActionButton(onClick = { editing = Asset() }) { Icon(Icons.Default.Add, "Add asset") } },
    ) { padding ->
        val list = assets
        when {
            list == null -> LoadingBox(Modifier.padding(padding))
            else -> {
                val filtered = list.filter { asset ->
                    (statusFilter == null || asset.status == statusFilter) &&
                        (query.isBlank() || listOf(asset.tag, asset.name, asset.type, asset.department, asset.location)
                            .any { it.contains(query.trim(), ignoreCase = true) })
                }
                val maintenanceAlerts = remember(list) { MaintenancePlanner.alerts(list, System.currentTimeMillis()) }
                LazyColumn(
                    Modifier.padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        OutlinedTextField(
                            query,
                            { query = it.take(60) },
                            label = { Text("Search tag, name, department") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { csvPicker.launch(arrayOf("text/csv", "text/plain", "application/vnd.ms-excel")) },
                                modifier = Modifier.weight(1f),
                            ) { Text("Import CSV") }
                            OutlinedButton(
                                onClick = { csvSaver.launch("bgl-assets.csv") },
                                modifier = Modifier.weight(1f),
                            ) { Text("Export CSV") }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("All") })
                            AssetStatus.entries.forEach { status ->
                                FilterChip(
                                    selected = statusFilter == status,
                                    onClick = { statusFilter = status },
                                    label = { Text(status.label) },
                                )
                            }
                        }
                    }
                    if (maintenanceAlerts.isNotEmpty()) {
                        item {
                            val overdue = maintenanceAlerts.count { it.maintenance.state == MaintenanceState.OVERDUE }
                            val dueSoon = maintenanceAlerts.count { it.maintenance.state == MaintenanceState.DUE_SOON }
                            val warrantyAlerts = maintenanceAlerts.count {
                                it.warranty.state == WarrantyState.EXPIRED || it.warranty.state == WarrantyState.EXPIRING
                            }
                            AppCard(padding = 12.dp) {
                                Text("🛠️ Maintenance alerts (${maintenanceAlerts.size})", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Overdue $overdue · Due soon $dueSoon · Warranty $warrantyAlerts",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                maintenanceAlerts.take(5).forEach { alert ->
                                    Text(
                                        "${alert.asset.displayName}: ${alert.maintenance.label} · ${alert.warranty.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (filtered.isEmpty()) {
                        item {
                            EmptyState(
                                "🏷️",
                                "No assets yet",
                                "Add printers, PCs and network devices so QR scans can fill ticket details automatically.",
                            )
                        }
                    }
                    items(filtered, key = { it.id }) { asset ->
                        AppCard(onClick = { selected = asset }, padding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(asset.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        listOf(asset.tag, asset.type, asset.department, asset.location)
                                            .filter { it.isNotBlank() }.joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        asset.status.label + if (asset.warrantyUntil != null) " · Warranty ${formatDate(asset.warrantyUntil)}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val maintenance = MaintenancePlanner.maintenance(asset, System.currentTimeMillis())
                                    val warranty = MaintenancePlanner.warranty(asset, System.currentTimeMillis())
                                    if (maintenance.state != MaintenanceState.NOT_SCHEDULED && maintenance.state != MaintenanceState.RETIRED) {
                                        Text(
                                            "🛠️ ${maintenance.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (maintenance.state == MaintenanceState.OK) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.error
                                            },
                                        )
                                    }
                                    if (warranty.state == WarrantyState.EXPIRED || warranty.state == WarrantyState.EXPIRING) {
                                        Text(
                                            "⚠️ ${warranty.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                IconButton(onClick = { editing = asset }) { Icon(Icons.Outlined.Edit, "Edit ${asset.tag}") }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    editing?.let { asset ->
        AssetDialog(asset, onDismiss = { editing = null }) {
            viewModel.save(it)
            editing = null
        }
    }

    selected?.let { asset ->
        AssetDetailDialog(
            asset = asset,
            viewModel = viewModel,
            onDismiss = { selected = null },
            onEdit = {
                selected = null
                editing = asset
            },
            onOpenTicket = {
                selected = null
                onOpenTicket(it)
            },
        )
    }
}

@Composable
private fun AssetDetailDialog(
    asset: Asset,
    viewModel: AssetViewModel,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onOpenTicket: (String) -> Unit,
) {
    val history by remember(asset.id) { viewModel.history(asset) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val now = System.currentTimeMillis()
    val repeat = AssetHistory.isRepeatFault(history, now)
    val health = TicketIntelligence.assetHealth(asset, history, now)
    val maintenance = MaintenancePlanner.maintenance(asset, now)
    val warranty = MaintenancePlanner.warranty(asset, now)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(asset.displayName) },
        text = {
            Column(
                Modifier.height(440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    listOf(asset.tag, asset.type, asset.status.label).joinToString(" · "),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    listOf(asset.department, asset.location, asset.assignedUserName)
                        .filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No department/location set" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (asset.serialNumber.isNotBlank()) Text("Serial: ${asset.serialNumber}", style = MaterialTheme.typography.bodySmall)
                if (asset.warrantyUntil != null) Text("Warranty until: ${formatDate(asset.warrantyUntil)}", style = MaterialTheme.typography.bodySmall)
                if (asset.notes.isNotBlank()) Text(asset.notes, style = MaterialTheme.typography.bodySmall)
                Text("Asset health: ${health.score}% · ${health.label}", style = MaterialTheme.typography.titleSmall)
                Text(health.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(health.action, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Text("Preventive maintenance", style = MaterialTheme.typography.titleSmall)
                Text(maintenance.label, style = MaterialTheme.typography.bodySmall)
                if (asset.lastMaintenanceAt != null) {
                    Text("Last maintenance: ${formatDate(asset.lastMaintenanceAt)}", style = MaterialTheme.typography.bodySmall)
                }
                if (asset.maintenanceIntervalDays != null) {
                    Text("Interval: every ${asset.maintenanceIntervalDays} days", style = MaterialTheme.typography.bodySmall)
                }
                if (maintenance.nextDueAt != null) {
                    Text("Next due: ${formatDate(maintenance.nextDueAt)}", style = MaterialTheme.typography.bodySmall)
                }
                Text(maintenance.action, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                Text(warranty.label, style = MaterialTheme.typography.bodySmall)
                if (asset.status != AssetStatus.RETIRED) {
                    OutlinedButton(
                        onClick = {
                            viewModel.markMaintenanceDone(asset)
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Mark maintenance done") }
                }
                Text(
                    if (repeat) "⚠️ Repeat fault: ${AssetHistory.recentCount(history, now)} tickets in 90 days"
                    else "Ticket history (${history.size})",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (history.isEmpty()) {
                    Text("No tickets for this asset yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    history.take(20).forEach { ticket ->
                        AppCard(onClick = { onOpenTicket(ticket.id) }, padding = 10.dp) {
                            Text("${ticket.displayNumber} · ${ticket.title}", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${ticket.status.label} · ${formatDate(ticket.createdAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onEdit) { Text("Edit") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun AssetDialog(initial: Asset, onDismiss: () -> Unit, onSave: (Asset) -> Unit) {
    val zone = ZoneId.of("Asia/Dhaka")
    var tag by rememberSaveable { mutableStateOf(initial.tag) }
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var type by rememberSaveable { mutableStateOf(initial.type) }
    var department by rememberSaveable { mutableStateOf(initial.department) }
    var location by rememberSaveable { mutableStateOf(initial.location) }
    var assignedUserName by rememberSaveable { mutableStateOf(initial.assignedUserName) }
    var serialNumber by rememberSaveable { mutableStateOf(initial.serialNumber) }
    var warranty by rememberSaveable {
        mutableStateOf(initial.warrantyUntil?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString() } ?: "")
    }
    var lastMaintenance by rememberSaveable {
        mutableStateOf(initial.lastMaintenanceAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toString() } ?: "")
    }
    var maintenanceInterval by rememberSaveable { mutableStateOf(initial.maintenanceIntervalDays?.toString() ?: "") }
    var status by rememberSaveable { mutableStateOf(initial.status) }
    var notes by rememberSaveable { mutableStateOf(initial.notes) }
    val normalizedTag = AssetTags.normalize(tag)
    val warrantyMs = if (warranty.isBlank()) null else runCatching {
        LocalDate.parse(warranty.trim()).atStartOfDay(zone).toInstant().toEpochMilli()
    }.getOrNull()
    val warrantyValid = warranty.isBlank() || warrantyMs != null
    val lastMaintenanceMs = if (lastMaintenance.isBlank()) null else runCatching {
        LocalDate.parse(lastMaintenance.trim()).atStartOfDay(zone).toInstant().toEpochMilli()
    }.getOrNull()
    val lastMaintenanceValid = lastMaintenance.isBlank() || lastMaintenanceMs != null
    val maintenanceIntervalDays = if (maintenanceInterval.isBlank()) null else maintenanceInterval.trim().toIntOrNull()
    val maintenanceIntervalValid = maintenanceInterval.isBlank() ||
        (maintenanceIntervalDays != null && maintenanceIntervalDays in 1..3650)
    val canSave = AssetTags.isValid(normalizedTag) && warrantyValid && lastMaintenanceValid && maintenanceIntervalValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "New asset" else "Edit asset") },
        text = {
            Column(
                Modifier.height(480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    tag,
                    { tag = it.take(60) },
                    label = { Text("Asset tag / QR value") },
                    singleLine = true,
                    enabled = initial.id.isBlank(),
                    isError = tag.isNotBlank() && !AssetTags.isValid(normalizedTag),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(name, { name = it.take(80) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Asset.TYPES.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t) })
                    }
                }
                OutlinedTextField(department, { department = it.take(80) }, label = { Text("Department") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(location, { location = it.take(120) }, label = { Text("Location / floor / line") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(assignedUserName, { assignedUserName = it.take(80) }, label = { Text("Assigned user (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(serialNumber, { serialNumber = it.take(80) }, label = { Text("Serial number (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    warranty,
                    { warranty = it.take(10) },
                    label = { Text("Warranty until (YYYY-MM-DD)") },
                    singleLine = true,
                    isError = !warrantyValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    lastMaintenance,
                    { lastMaintenance = it.take(10) },
                    label = { Text("Last maintenance (YYYY-MM-DD)") },
                    singleLine = true,
                    isError = !lastMaintenanceValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    maintenanceInterval,
                    { maintenanceInterval = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Maintenance interval days (e.g. 90)") },
                    singleLine = true,
                    isError = !maintenanceIntervalValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssetStatus.entries.forEach { s ->
                        FilterChip(selected = status == s, onClick = { status = s }, label = { Text(s.label) })
                    }
                }
                OutlinedTextField(notes, { notes = it.take(500) }, label = { Text("Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                onSave(
                    initial.copy(
                        id = normalizedTag,
                        tag = normalizedTag,
                        name = name.trim(),
                        type = type,
                        department = department.trim(),
                        location = location.trim(),
                        assignedUserName = assignedUserName.trim(),
                        serialNumber = serialNumber.trim(),
                        warrantyUntil = warrantyMs,
                        lastMaintenanceAt = lastMaintenanceMs,
                        maintenanceIntervalDays = maintenanceIntervalDays,
                        status = status,
                        notes = notes.trim(),
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
