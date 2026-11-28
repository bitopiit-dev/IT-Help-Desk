// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.company.ithelpdesk.domain.model.DevicePresence
import com.company.ithelpdesk.domain.repository.DevicePresenceRepository
import com.company.ithelpdesk.ui.components.AppCard
import com.company.ithelpdesk.ui.components.EmptyState
import com.company.ithelpdesk.ui.components.LoadingBox
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltViewModel
class ActiveDevicesViewModel @Inject constructor(
    devices: DevicePresenceRepository,
) : ViewModel() {
    val deviceList: StateFlow<List<DevicePresence>?> = devices.observeDevices()
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Admin view: how many devices/people are using the app, and who was seen last. */
@Composable
fun ActiveDevicesScreen(onBack: () -> Unit, viewModel: ActiveDevicesViewModel = hiltViewModel()) {
    val devices by viewModel.deviceList.collectAsStateWithLifecycle()
    AdminSubPage(title = "Active Devices", onBack = onBack) { padding ->
        val list = devices
        if (list == null) {
            LoadingBox(Modifier.padding(padding))
            return@AdminSubPage
        }
        val now = remember(list) { System.currentTimeMillis() }
        val activeNow = list.count { it.isActiveNow(now) }
        val activeToday = list.count { it.wasActiveToday(now) }
        val totalUsers = list.map { it.uid }.filter { it.isNotBlank() }.distinct().size
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CountCard("Active now", activeNow, Modifier.weight(1f))
                    CountCard("Active today", activeToday, Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CountCard("Total devices", list.size, Modifier.weight(1f))
                    CountCard("Total users", totalUsers, Modifier.weight(1f))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "“Active now” = signed in and seen in the last 10 minutes. Devices appear here after they sign in on the new version.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        "📱",
                        "No devices yet",
                        "Once staff sign in with the new version, their devices will appear here.",
                    )
                }
            } else {
                items(list, key = { it.deviceId }) { device -> DeviceRow(device, now) }
            }
        }
    }
}

@Composable
private fun CountCard(label: String, value: Int, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier, padding = 14.dp) {
        Text(value.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DeviceRow(device: DevicePresence, now: Long) {
    val active = device.isActiveNow(now)
    AppCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(12.dp).clip(CircleShape)
                    .background(if (active) Color(0xFF22C55E) else MaterialTheme.colorScheme.outline),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    device.userName.ifBlank { device.email.ifBlank { "Unknown user" } },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                )
                Text(
                    listOf(device.email, device.department).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    listOf(device.deviceName, device.appVersion.takeIf { it.isNotBlank() }?.let { "v$it" } ?: "")
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    if (active) "Active" else "Last seen",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    lastSeenLabel(device.lastSeenAt, now),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun lastSeenLabel(lastSeenAt: Long, now: Long): String {
    if (lastSeenAt <= 0L) return "—"
    val diffMs = now - lastSeenAt
    return when {
        diffMs < 60_000 -> "Just now"
        diffMs < 60 * 60_000 -> "${diffMs / 60_000} min ago"
        diffMs < 24 * 60 * 60_000 -> "${diffMs / (60 * 60_000)} hr ago"
        else -> DateTimeFormatter.ofPattern("dd MMM, HH:mm")
            .withZone(ZoneId.of("Asia/Dhaka"))
            .format(Instant.ofEpochMilli(lastSeenAt))
    }
}
