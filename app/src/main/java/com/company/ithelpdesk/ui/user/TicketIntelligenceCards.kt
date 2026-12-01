// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.user

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.ithelpdesk.domain.logic.SimilarTicket
import com.company.ithelpdesk.domain.logic.SolutionSuggestion

@Composable
fun DuplicateWarningCard(duplicates: List<SimilarTicket>, modifier: Modifier = Modifier) {
    if (duplicates.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(scheme.errorContainer.copy(alpha = 0.55f))
            .border(1.dp, scheme.error.copy(alpha = 0.35f), MaterialTheme.shapes.large)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = null, tint = scheme.error, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Possible duplicate", style = MaterialTheme.typography.titleSmall, color = scheme.onErrorContainer)
        }
        Text(
            "A similar open ticket already exists. If it is the same problem, reply there instead of creating another ticket.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onErrorContainer.copy(alpha = 0.85f),
        )
        duplicates.take(2).forEach { item ->
            Text(
                "${item.ticket.displayNumber} · ${item.ticket.title} · ${item.score}% · ${item.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onErrorContainer,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun SolutionMemoryCard(solutions: List<SolutionSuggestion>, modifier: Modifier = Modifier) {
    if (solutions.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(scheme.secondaryContainer.copy(alpha = 0.55f))
            .border(1.dp, scheme.secondary.copy(alpha = 0.35f), MaterialTheme.shapes.large)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.History, contentDescription = null, tint = scheme.secondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Solution memory", style = MaterialTheme.typography.titleSmall, color = scheme.onSecondaryContainer)
        }
        solutions.take(2).forEach { item ->
            Text(
                "${item.ticket.displayNumber} · ${item.score}% match",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSecondaryContainer,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                item.solution,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSecondaryContainer.copy(alpha = 0.85f),
            )
        }
    }
}
