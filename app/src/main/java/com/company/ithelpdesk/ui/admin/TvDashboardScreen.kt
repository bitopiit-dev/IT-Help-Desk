// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.admin

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.company.ithelpdesk.domain.logic.SlaCalculator
import com.company.ithelpdesk.domain.logic.SlaRiskPredictor
import com.company.ithelpdesk.domain.model.SlaState
import com.company.ithelpdesk.domain.model.Ticket
import com.company.ithelpdesk.ui.components.LoadingBox
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TvBackground = Color(0xFF071426)
private val TvPanel = Color(0xFF14294D)
private val TvBackgroundBrush = Brush.verticalGradient(
    listOf(Color(0xFF071426), Color(0xFF0B2450), Color(0xFF123B63), Color(0xFF0A1B38)),
)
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

    Box(Modifier.fillMaxSize().background(TvBackgroundBrush)) {
        AnimatedTvBackground()
        Box(Modifier.fillMaxSize().padding(start = 28.dp, top = 28.dp, end = 28.dp, bottom = 58.dp)) {
        if (ui.loading) {
            LoadingBox()
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("BGL-IT Help", color = TvText, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LiveDot()
                            Spacer(Modifier.width(8.dp))
                            Text("LIVE · IT Room Dashboard · $clock", color = TvGold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(onClick = onBack) { Text("Exit TV mode", color = TvText) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TvKpi("Open tickets", ui.open, listOf(Color(0xFF2563EB), Color(0xFF06B6D4)), Modifier.weight(1f))
                    TvKpi("Critical", ui.critical, listOf(Color(0xFFEF4444), Color(0xFFF97316)), Modifier.weight(1f))
                    TvKpi("SLA breached", ui.breached, listOf(Color(0xFFDC2626), Color(0xFF9333EA)), Modifier.weight(1f))
                    TvKpi("Risk forecast", ui.highRisk, listOf(Color(0xFFF59E0B), Color(0xFFFACC15)), Modifier.weight(1f))
                    TvKpi("In progress", ui.inProgress, listOf(Color(0xFF059669), Color(0xFF22C55E)), Modifier.weight(1f))
                    TvKpi("Resolved today", ui.resolvedToday, listOf(Color(0xFF0EA5E9), Color(0xFF6366F1)), Modifier.weight(1f))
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
        AnimatedSignature(
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 28.dp, bottom = 18.dp),
        )
    }
}

@Composable
private fun AnimatedSignature(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "signature")
    val progress by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Restart), label = "shimmer")
    val pulse by transition.animateFloat(0.82f, 1f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "pulse")
    val startX = -320f + progress * 640f
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFFB8860B).copy(alpha = pulse),
            TvGold.copy(alpha = pulse),
            Color(0xFFFFF3C4).copy(alpha = pulse),
            TvGold.copy(alpha = pulse),
            Color(0xFFB8860B).copy(alpha = pulse),
        ),
        start = Offset(startX, 0f),
        end = Offset(startX + 320f, 0f),
    )
    Text(
        "@2026 K/Arifur Rahman",
        style = TextStyle(brush = brush, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold),
        modifier = modifier,
    )
}

@Composable
private fun AnimatedTvBackground() {
    val transition = rememberInfiniteTransition(label = "tvBackground")
    val drift by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(9000), RepeatMode.Reverse), label = "drift")
    val driftSlow by transition.animateFloat(1f, 0f, infiniteRepeatable(tween(14000), RepeatMode.Reverse), label = "driftSlow")
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .offset(x = (-80 + drift * 120).dp, y = (-60 + driftSlow * 80).dp)
                .size(420.dp)
                .clip(RoundedCornerShape(210.dp))
                .background(Color(0xFF06B6D4).copy(alpha = 0.20f)),
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = (60 - driftSlow * 120).dp, y = (-80 + drift * 90).dp)
                .size(460.dp)
                .clip(RoundedCornerShape(230.dp))
                .background(Color(0xFFD9A441).copy(alpha = 0.16f)),
        )
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-40 + driftSlow * 90).dp, y = (70 - drift * 70).dp)
                .size(380.dp)
                .clip(RoundedCornerShape(190.dp))
                .background(Color(0xFF7C3AED).copy(alpha = 0.18f)),
        )
    }
}

@Composable
private fun LiveDot() {
    val transition = rememberInfiniteTransition(label = "live")
    val alpha by transition.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "liveAlpha")
    Box(
        Modifier
            .width(14.dp)
            .height(14.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xFF22C55E).copy(alpha = alpha)),
    )
}

@Composable
private fun TvKpi(label: String, value: Int, colors: List<Color>, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(colors)).padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value.toString(), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = Color.White.copy(alpha = 0.88f), fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TvTicketRow(ticket: Ticket) {
    val now = System.currentTimeMillis()
    val sla = SlaCalculator.evaluate(ticket, now)
    val risk = SlaRiskPredictor.predict(ticket, now)
    val slaColor = when (sla) {
        SlaState.BREACHED -> Color(0xFFFF6B6B)
        SlaState.AT_RISK -> TvGold
        else -> Color(0xFF6EE7A8)
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(TvPanel).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(8.dp)
                .height(56.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(slaColor),
        )
        Spacer(Modifier.width(14.dp))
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
            if (risk.score >= 40) Text("Risk ${risk.score}%", color = TvGold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}
