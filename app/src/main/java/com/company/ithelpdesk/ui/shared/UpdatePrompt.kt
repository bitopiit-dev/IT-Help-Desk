// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.shared

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.company.ithelpdesk.BuildConfig
import com.company.ithelpdesk.data.UpdatePreferences
import com.company.ithelpdesk.domain.logic.AppVersion
import com.company.ithelpdesk.domain.model.AppUpdateInfo
import com.company.ithelpdesk.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Checks for a newer release once per app start and offers it, without the person having to look. */
@HiltViewModel
class UpdatePromptViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val prefs: UpdatePreferences,
) : ViewModel() {

    private val _available = MutableStateFlow<AppUpdateInfo?>(null)
    val available: StateFlow<AppUpdateInfo?> = _available.asStateFlow()

    init {
        if (!prefs.checkedThisRun) {
            prefs.checkedThisRun = true
            viewModelScope.launch {
                // Silent: if the phone is offline we simply try again next time the app starts.
                val info = runCatching { settings.getAppUpdateInfo() }.getOrNull() ?: return@launch
                val show = AppVersion.shouldPrompt(
                    latest = info,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    snoozedVersionCode = prefs.snoozedVersionCode,
                    snoozedAt = prefs.snoozedAt,
                    now = System.currentTimeMillis(),
                )
                if (show) _available.value = info
            }
        }
    }

    fun later() {
        _available.value?.let { prefs.snooze(it.latestVersionCode, System.currentTimeMillis()) }
        _available.value = null
    }

    fun opened() {
        _available.value = null
    }
}

@Composable
fun UpdatePrompt(viewModel: UpdatePromptViewModel = hiltViewModel()) {
    val info by viewModel.available.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val update = info ?: return
    AlertDialog(
        onDismissRequest = viewModel::later,
        title = { Text("🎉 New update available") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "BGL-IT Help ${update.latestVersionName} is ready. You have ${BuildConfig.VERSION_NAME}.",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    update.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                )
                Text(
                    "Tap Update now, open the downloaded file and choose Install. Your tickets and sign-in stay as they are.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                viewModel.opened()
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.downloadUrl))) }
            }) { Text("🚀 Update now") }
        },
        dismissButton = { TextButton(onClick = viewModel::later) { Text("Later") } },
    )
}
