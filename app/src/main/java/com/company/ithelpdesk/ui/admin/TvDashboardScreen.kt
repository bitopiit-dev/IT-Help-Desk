// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.admin

import android.app.Activity
import android.view.WindowManager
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.company.ithelpdesk.domain.logic.SlaCalculator
import com.company.ithelpdesk.domain.model.SlaState
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.ui.components.LoadingBox
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TvBackground = Color(0xFF071426)
private val TvPanel = Color(0xFF10233F)
private val TvGold = Color(0xFFD9A441)
private val TvText = Color(0xFFF4F7FB)
private val TvMuted = Color(0xFF9FB2CC)

@Composable
fun TvDashboardScreen(onBack: () -> Unit, viewModel: TvDashboardViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var clock by remember { mutableStateOf("") }

    DisposableEffect(context) {
        val window = (context as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    LaunchedEffect(Unit) {
        val formatter = DateTimeFormatter.ofPattern("EEE dd MMM · HH:mm")
        while (true) {
            clock = LocalDateTime.now(ZoneId.of("Asia/Dhaka")).format(formatter)
            delay(30_000)
        }
    }

    Box(Modifier.fillMaxSize().background(TvBackground).padding(28.dp)) {
        if (ui.loading) {
            LoadingBox()
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("BGL-IT Help", color = TvText, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                        Text("IT Room Live Dashboard · $clock", color = TvGold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = onBack) { Text("Exit TV mode", color = TvText) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TvKpi("Open tickets", ui.open, TvText, Modifier.weight(1f))
                    TvKpi("Critical", ui.critical, Color(0xFFFF6B6B), Modifier.weight(1f))
                    TvKpi("SLA breached", ui.breached, Color(0xFFFF6B6B), Modifier.weight(1f))
                    TvKpi("At risk", ui.atRisk, TvGold, Modifier.weight(1f))
                    TvKpi("In progress", ui.inProgress, Color(0xFF6EE7A8), Modifier.weight(1f))
                    TvKpi("Resolved today", ui.resolvedToday, Color(0xFF6EE7A8), Modifier.weight(1f))
                }

                Text("Needs attention", color = TvText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (ui.focus.isEmpty()) {
                    Text("No open tickets. All clear.", color = TvMuted, fontSize = 20.sp)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(ui.focus, key = { it.id }) { ticket -> TvTicketRow(ticket) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvKpi(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(TvPanel).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value.toString(), color = color, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = TvMuted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TvTicketRow(ticket: Ticket) {
    val now = System.currentTimeMillis()
    val sla = SlaCalculator.evaluate(ticket, now)
    val slaColor = when (sla) {
        SlaState.BREACHED -> Color(0xFFFF6B6B)
        SlaState.AT_RISK -> TvGold
        else -> Color(0xFF6EE7A8)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TvPanel).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${ticket.displayNumber} · ${ticket.title}", color = TvText, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                listOf(ticket.department, ticket.location, ticket.assigneeName ?: "Unassigned")
                    .filter { it.isNotBlank() }.joinToString(" · "),
                color = TvMuted,
                fontSize = 16.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(ticket.priority.label, color = TvText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(sla.label, color = slaColor, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
