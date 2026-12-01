// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.user

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.company.ithelpdesk.domain.logic.SmartTriage
import com.company.ithelpdesk.domain.logic.TriageSuggestion
import com.company.ithelpdesk.domain.model.Priority

@Composable
fun SmartTriageCard(
    suggestion: TriageSuggestion?,
    currentCategoryName: String?,
    currentSubCategory: String,
    currentPriority: Priority,
    onApply: (TriageSuggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = suggestion != null,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        val s = suggestion ?: return@AnimatedVisibility
        val scheme = MaterialTheme.colorScheme
        val categoryMatches = currentCategoryName != null && SmartTriage.matchesCategory(currentCategoryName, s)
        val differs = !categoryMatches || currentPriority != s.priority ||
            (s.subCategory.isNotBlank() && !s.subCategory.equals(currentSubCategory, ignoreCase = true))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(scheme.primaryContainer.copy(alpha = 0.55f))
                .border(1.dp, scheme.primary.copy(alpha = 0.35f), MaterialTheme.shapes.large)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Smart triage", style = MaterialTheme.typography.titleSmall, color = scheme.onPrimaryContainer, modifier = Modifier.weight(1f))
                Text("${s.confidence}%", style = MaterialTheme.typography.labelMedium, color = scheme.primary, fontWeight = FontWeight.Bold)
            }
            Text(
                "Suggested: ${listOf(s.categoryName, s.subCategory).filter { it.isNotBlank() }.joinToString(" › ")} · ${s.priority.label}",
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onPrimaryContainer,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "${s.team} · ${s.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onPrimaryContainer.copy(alpha = 0.82f),
            )
            if (differs) {
                Button(onClick = { onApply(s) }, shape = CircleShape) { Text("Use suggestion") }
            } else {
                Text("This matches your current selection.", style = MaterialTheme.typography.bodySmall, color = scheme.primary)
            }
        }
    }
}
