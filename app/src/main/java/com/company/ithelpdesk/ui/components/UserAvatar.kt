// © 2026 Khondaker Arifur Rahman. All Rights Reserved.
// BGL-IT Help — see COPYRIGHT.md. Unauthorized copying, modification or redistribution is prohibited.

package com.company.ithelpdesk.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.company.ithelpdesk.util.ImageCompressor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Loads a profile photo's JPEG bytes. Provided once in AppRoot. */
fun interface AvatarLoaderFn {
    suspend fun load(uid: String, version: Long): ByteArray?
}

val LocalAvatarLoader = compositionLocalOf<AvatarLoaderFn> { AvatarLoaderFn { _, _ -> null } }

/**
 * Profile photo if the person has one, otherwise their initials on a gradient.
 * [photoVersion]: the profile's photoVersion when known (0 = no photo), or -1 when unknown.
 */
@Composable
fun UserAvatar(
    uid: String,
    initials: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    photoVersion: Long = -1L,
    ring: Color? = null,
) {
    val loader = LocalAvatarLoader.current
    val bytes by produceState<ByteArray?>(null, uid, photoVersion) {
        value = runCatching { loader.load(uid, photoVersion) }.getOrNull()
    }
    val ringed = if (ring != null) modifier.border(2.dp, ring, CircleShape) else modifier
    Box(ringed.size(size).clip(CircleShape)) {
        if (bytes != null) {
            AsyncImage(
                model = bytes,
                contentDescription = "Profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Avatar(initials, size = size)
        }
    }
}

/** Full, clear profile-photo view shown when a profile photo is tapped. */
@Composable
fun ProfilePhotoDialog(
    uid: String,
    initials: String,
    name: String,
    photoVersion: Long,
    onDismiss: () -> Unit,
    onChangePhoto: (() -> Unit)? = null,
    onRemovePhoto: (() -> Unit)? = null,
) {
    val loader = LocalAvatarLoader.current
    val bytes by produceState<ByteArray?>(null, uid, photoVersion) {
        value = runCatching { loader.load(uid, photoVersion) }.getOrNull()
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = Color(0xFF07111F)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close photo", tint = Color.White)
                    }
                }
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color(0xFF111827)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bytes != null) {
                        AsyncImage(
                            model = bytes,
                            contentDescription = "Full profile photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (photoVersion > 0) {
                        CircularProgressIndicator(color = Color.White)
                    } else {
                        Avatar(initials, size = 180.dp)
                    }
                }
                if (onChangePhoto != null || onRemovePhoto != null) {
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (onChangePhoto != null) {
                            Button(onClick = onChangePhoto, modifier = Modifier.weight(1f)) { Text("Change photo") }
                        }
                        if (onRemovePhoto != null && photoVersion > 0) {
                            OutlinedButton(onClick = onRemovePhoto, modifier = Modifier.weight(1f)) { Text("Remove", color = Color.White) }
                        }
                    }
                }
            }
        }
    }
}

/** Lets the user position and zoom the square crop before the profile photo is saved. */
@Composable
fun ProfilePhotoCropDialog(
    uri: Uri,
    onDismiss: () -> Unit,
    onCropped: (ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoom by remember(uri) { mutableFloatStateOf(1f) }
    var panX by remember(uri) { mutableFloatStateOf(0f) }
    var panY by remember(uri) { mutableFloatStateOf(0f) }
    var previewSize by remember { mutableStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        Surface(shape = RoundedCornerShape(28.dp), color = Color(0xFF07111F)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Crop photo", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Text(
                    "Drag to position, pinch or slide to zoom",
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color(0xFF111827))
                        .onSizeChanged { previewSize = it.width.coerceAtLeast(1) }
                        .pointerInput(uri) {
                            detectTransformGestures { _, pan, gestureZoom, _ ->
                                zoom = (zoom * gestureZoom).coerceIn(1f, 3f)
                                val limit = previewSize / 2f
                                panX = (panX + pan.x).coerceIn(-limit, limit)
                                panY = (panY + pan.y).coerceIn(-limit, limit)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Photo to crop",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().graphicsLayer(
                            scaleX = zoom,
                            scaleY = zoom,
                            translationX = panX,
                            translationY = panY,
                        ),
                    )
                    Box(Modifier.fillMaxSize().border(2.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(22.dp)))
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Zoom", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = zoom,
                        onValueChange = { zoom = it },
                        valueRange = 1f..3f,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    TextButton(onClick = { zoom = 1f; panX = 0f; panY = 0f }, enabled = !busy) { Text("Reset") }
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, enabled = !busy, modifier = Modifier.weight(1f)) {
                        Text("Cancel", color = Color.White)
                    }
                    Button(
                        onClick = {
                            busy = true
                            val limit = previewSize / 2f
                            val offsetX = if (limit > 0) (-panX / limit).coerceIn(-1f, 1f) else 0f
                            val offsetY = if (limit > 0) (-panY / limit).coerceIn(-1f, 1f) else 0f
                            scope.launch {
                                val bytes = runCatching {
                                    withContext(Dispatchers.Default) {
                                        ImageCompressor.cropAvatar(context, uri, zoom, offsetX, offsetY)
                                    }
                                }.getOrNull()
                                busy = false
                                if (bytes != null) onCropped(bytes) else onDismiss()
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        else Text("Use photo")
                    }
                }
            }
        }
    }
}
