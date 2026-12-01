// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.user

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.company.ithelpdesk.domain.logic.SelfHelp
import com.company.ithelpdesk.domain.logic.SmartTriage
import com.company.ithelpdesk.domain.logic.TicketIntelligence
import com.company.ithelpdesk.domain.model.Category
import com.company.ithelpdesk.domain.model.ContactMethod
import com.company.ithelpdesk.domain.model.Priority
import com.company.ithelpdesk.ui.components.DropdownField
import com.company.ithelpdesk.ui.components.GradientButton
import com.company.ithelpdesk.ui.components.categoryEmoji
import com.company.ithelpdesk.ui.theme.LocalBrand
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.io.File

private val priorityEmoji = mapOf(
    Priority.LOW to "🐢",
    Priority.MEDIUM to "🙂",
    Priority.HIGH to "😬",
    Priority.CRITICAL to "🚨",
)

private data class QuickProblem(
    val label: String,
    val categoryName: String,
    val subCategory: String,
    val title: String,
    val priority: Priority,
)

private val quickProblems = listOf(
    QuickProblem("PC slow", "Hardware", "Laptop / Desktop", "PC is very slow", Priority.MEDIUM),
    QuickProblem("Printer problem", "Printer", "Not printing", "Printer not printing", Priority.MEDIUM),
    QuickProblem("Internet nai", "Network", "Internet slow", "Internet is not working", Priority.HIGH),
    QuickProblem("ERP login problem", "ERP", "Login", "Cannot log in to ERP", Priority.HIGH),
    QuickProblem("Password vule gechi", "Access / Password", "Password reset", "Password reset needed", Priority.MEDIUM),
    QuickProblem("Email problem", "Email", "Cannot send / receive", "Email not working", Priority.MEDIUM),
)

private val priorityHint = mapOf(
    Priority.LOW to "Whenever you get a chance",
    Priority.MEDIUM to "Annoying, but I can still work",
    Priority.HIGH to "Blocking a big part of my work",
    Priority.CRITICAL to "Can't work at all / many people affected",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewTicketScreen(onBack: () -> Unit, onCreated: (String) -> Unit, viewModel: CreateTicketViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val myTickets by viewModel.myTickets.collectAsStateWithLifecycle()
    val event by viewModel.event.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val brand = LocalBrand.current
    var pendingCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var createdTicketId by rememberSaveable { mutableStateOf<String?>(null) }
    var createdQueued by rememberSaveable { mutableStateOf(false) }

    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(CreateTicketViewModel.MAX_PHOTOS),
    ) { uris -> viewModel.addPhotos(uris) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) viewModel.addPhotos(listOf(uri))
    }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                viewModel.update {
                    copy(
                        title = title.ifBlank { spoken.take(120) },
                        description = (if (description.isBlank()) spoken else "$description\n$spoken").take(4000),
                    )
                }
            }
        }
    }

    LaunchedEffect(event) {
        when (val e = event) {
            is CreateTicketEvent.Created -> {
                viewModel.consumeEvent()
                createdTicketId = e.ticketId
                createdQueued = e.queued
            }
            null -> Unit
        }
    }
    LaunchedEffect(form.error) { form.error?.let { snackbar.showSnackbar(it) } }
    LaunchedEffect(form.assetTag) { viewModel.lookupAsset() }

    createdTicketId?.let { ticketId ->
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(ticketId) { shown = true }
        val checkScale by animateFloatAsState(if (shown) 1f else 0.5f, spring(dampingRatio = 0.55f), label = "successScale")
        AlertDialog(
            onDismissRequest = { onCreated(ticketId) },
            title = { Text("Ticket sent to IT") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .size(72.dp)
                            .graphicsLayer(scaleX = checkScale, scaleY = checkScale)
                            .clip(CircleShape)
                            .background(brand.accentBrush),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("✓", color = Color.White, fontSize = 38.sp)
                    }
                    Text(
                        if (createdQueued) "Saved on your phone. It will send automatically when internet is back."
                        else "IT has received your ticket. You can track it from My tickets.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { onCreated(ticketId) }) { Text("View ticket") } },
            dismissButton = { TextButton(onClick = onBack) { Text("Done") } },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New ticket") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Quick problem", style = MaterialTheme.typography.titleMedium)
            Text(
                "Tap one and the form fills itself. You can change anything after.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickProblems.forEach { problem ->
                    FilterChip(
                        selected = form.title == problem.title,
                        onClick = {
                            val category = categories.firstOrNull { it.name.equals(problem.categoryName, ignoreCase = true) }
                            viewModel.update {
                                copy(
                                    category = category ?: this.category,
                                    subCategory = if (category != null) problem.subCategory else this.subCategory,
                                    title = problem.title,
                                    priority = problem.priority,
                                )
                            }
                        },
                        label = { Text(problem.label) },
                        shape = CircleShape,
                    )
                }
            }

            Text("1 · What kind of problem?", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { c ->
                    val selected = form.category?.name == c.name
                    Column(
                        Modifier
                            .width(88.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(if (selected) brand.accentBrush else androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh))
                            .clickable { viewModel.update { copy(category = c, subCategory = "") } }
                            .padding(vertical = 12.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(c.emoji.ifBlank { categoryEmoji(c.name) }, fontSize = 24.sp)
                        Text(c.name, style = MaterialTheme.typography.labelSmall, maxLines = 2,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            if (form.showErrors && form.categoryError != null) {
                Text(form.categoryError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            val subs = form.category?.subCategories.orEmpty()
            if (subs.isNotEmpty()) {
                DropdownField("Narrow it down (optional)", subs, form.subCategory.ifBlank { null }, { it },
                    { s -> viewModel.update { copy(subCategory = s) } }, Modifier.fillMaxWidth())
            }

            val isItemRequest = form.category?.id == Category.ITEM_REQUEST_ID ||
                form.category?.name.orEmpty().contains("request", ignoreCase = true)
            Text(
                if (isItemRequest) "2 · What do you need?" else "2 · Tell us what happened",
                style = MaterialTheme.typography.titleMedium,
            )
            OutlinedTextField(
                value = form.title,
                onValueChange = { v -> viewModel.update { copy(title = v.take(120)) } },
                label = { Text("Short title") },
                placeholder = { Text(if (isItemRequest) "e.g. New mouse for my desk" else "e.g. Wi-Fi keeps dropping") },
                isError = form.showErrors && form.titleError != null,
                supportingText = if (form.showErrors) form.titleError?.let { { Text(it) } } else null,
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = form.description,
                onValueChange = { v -> viewModel.update { copy(description = v.take(4000)) } },
                label = { Text("Details (optional)") },
                placeholder = {
                    Text(if (isItemRequest) "Why is it needed? Replacing a broken one? How many?" else "What were you doing? Any error message?")
                },
                isError = form.showErrors && form.descriptionError != null,
                supportingText = if (form.showErrors) form.descriptionError?.let { { Text(it) } } else null,
                minLines = 4,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "bn-BD")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Problem ta bolun")
                    }
                    try {
                        speech.launch(intent)
                    } catch (e: ActivityNotFoundException) {
                        Toast.makeText(context, "Voice input is not available on this phone", Toast.LENGTH_LONG).show()
                    }
                },
                shape = CircleShape,
            ) {
                Icon(Icons.Outlined.Mic, null)
                Spacer(Modifier.width(6.dp))
                Text("Voice e bolun")
            }

            val triage = remember(form.category?.name, form.subCategory, form.title, form.description, form.asset?.type, categories) {
                SmartTriage.analyze(
                    title = form.title,
                    description = form.description,
                    selectedCategory = form.category?.name,
                    subCategory = form.subCategory,
                    assetType = form.asset?.type.orEmpty(),
                    categoryNames = categories.map { it.name },
                )
            }
            SmartTriageCard(
                suggestion = triage,
                currentCategoryName = form.category?.name,
                currentSubCategory = form.subCategory,
                currentPriority = form.priority,
                onApply = { s ->
                    val category = categories.firstOrNull { SmartTriage.matchesCategory(it.name, s) }
                    viewModel.update {
                        copy(
                            category = category ?: this.category,
                            subCategory = if (category != null && s.subCategory in category.subCategories) s.subCategory else this.subCategory,
                            priority = s.priority,
                        )
                    }
                },
            )

            val quickFixes = remember(form.category?.name, form.subCategory, form.title, form.description, isItemRequest) {
                if (isItemRequest) emptyList()
                else SelfHelp.suggest(form.category?.name, form.subCategory, form.title + " " + form.description)
            }
            QuickFixCard(quickFixes, onFixed = onBack)

            val duplicates = remember(form.title, form.description, form.category?.name, form.subCategory, form.asset, form.assetTag, myTickets) {
                TicketIntelligence.duplicates(
                    title = form.title,
                    description = form.description,
                    category = form.category?.name,
                    subCategory = form.subCategory,
                    assetId = form.asset?.id.orEmpty(),
                    assetTag = form.asset?.tag ?: form.assetTag,
                    department = form.asset?.department.orEmpty(),
                    location = form.asset?.location.orEmpty(),
                    tickets = myTickets,
                )
            }
            DuplicateWarningCard(duplicates)

            val solutions = remember(form.title, form.description, form.category?.name, form.subCategory, form.asset, form.assetTag, myTickets) {
                TicketIntelligence.solutions(
                    title = form.title,
                    description = form.description,
                    category = form.category?.name,
                    subCategory = form.subCategory,
                    assetId = form.asset?.id.orEmpty(),
                    assetTag = form.asset?.tag ?: form.assetTag,
                    department = form.asset?.department.orEmpty(),
                    location = form.asset?.location.orEmpty(),
                    tickets = myTickets,
                )
            }
            SolutionMemoryCard(solutions)

            Text("3 · How urgent?", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Priority.entries.forEach { p ->
                    val selected = form.priority == p
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                MaterialTheme.shapes.medium,
                            )
                            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else Color.Transparent)
                            .clickable { viewModel.update { copy(priority = p) } }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(priorityEmoji.getValue(p), fontSize = 22.sp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(p.label, style = MaterialTheme.typography.titleSmall)
                            Text(priorityHint.getValue(p), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Text("4 · Photos (optional)", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                form.photos.forEach { uri ->
                    Box(Modifier.size(84.dp)) {
                        AsyncImage(uri, contentDescription = "Selected photo", contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)))
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f)).clickable { viewModel.removePhoto(uri) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Default.Close, "Remove photo", tint = Color.White, modifier = Modifier.size(14.dp)) }
                    }
                }
            }
            if (form.photos.size < CreateTicketViewModel.MAX_PHOTOS) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val uri = newCameraUri(context)
                        pendingCameraUri = uri
                        camera.launch(uri)
                    }, shape = CircleShape) {
                        Icon(Icons.Outlined.PhotoCamera, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Camera")
                    }
                    OutlinedButton(onClick = {
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, shape = CircleShape) {
                        Icon(Icons.Outlined.PhotoLibrary, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Gallery")
                    }
                }
            }

            Text("5 · Extras", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = form.assetTag,
                onValueChange = { v -> viewModel.setAssetTag(v) },
                label = { Text("Asset tag (optional)") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                trailingIcon = {
                    IconButton(onClick = {
                        GmsBarcodeScanning.getClient(context).startScan()
                            .addOnSuccessListener { code -> code.rawValue?.let { v -> viewModel.setAssetTag(v, fromScan = true) } }
                    }) { Icon(Icons.Outlined.QrCodeScanner, "Scan barcode") }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            form.asset?.let { asset ->
                Text(
                    listOf("🏷️ ${asset.displayName}", asset.type, asset.department, asset.location)
                        .filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text("How should IT reach you?", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ContactMethod.entries.forEach { m ->
                    FilterChip(selected = form.contactMethod == m, onClick = { viewModel.update { copy(contactMethod = m) } },
                        label = { Text(m.label) }, shape = CircleShape)
                }
            }

            Spacer(Modifier.height(4.dp))
            GradientButton(
                text = form.progress ?: "Send to IT",
                onClick = viewModel::submit,
                loading = form.submitting && form.progress == null,
                enabled = !form.submitting,
                icon = Icons.AutoMirrored.Filled.Send,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Your phone model and Android version are attached automatically to help IT.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.navigationBarsPadding().padding(bottom = 16.dp),
            )
        }
    }
}

private fun newCameraUri(context: Context): Uri {
    val dir = File(context.cacheDir, "camera").apply { mkdirs() }
    val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
