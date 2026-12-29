@file:OptIn(ExperimentalMaterial3Api::class)

package io.loupe.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.loupe.internal.LoupeCore
import io.loupe.internal.Files
import io.loupe.internal.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Small preview of a screenshot or the first frame of a video, decoded off the main thread. */
@Composable
internal fun Thumbnail(file: File, modifier: Modifier = Modifier) {
    val bmp by produceState<ImageBitmap?>(null, file.absolutePath, file.lastModified()) {
        value = withContext(Dispatchers.IO) { thumbnail(file)?.asImageBitmap() }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it, contentDescription = file.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (file.extension == "mp4") Icon(
            Icons.Default.PlayArrow, contentDescription = "Video", tint = Color.White,
            modifier = Modifier.size(36.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(4.dp),
        )
    }
}

private fun thumbnail(file: File): Bitmap? = runCatching {
    if (file.extension == "mp4") {
        MediaMetadataRetriever().run {
            try { setDataSource(file.absolutePath); getFrameAtTime(0) } finally { release() }
        }?.let { Bitmap.createScaledBitmap(it, 240, (240f * it.height / it.width).toInt(), true) }
    } else {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        opts.inSampleSize = (opts.outWidth / 300).coerceAtLeast(1)
        opts.inJustDecodeBounds = false
        BitmapFactory.decodeFile(file.absolutePath, opts)
    }
}.getOrNull()

@Composable
internal fun CapturesScreen(core: LoupeCore, a: Actions) {
    val files by core.captures.items.collectAsState()
    val recording by core.recording.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    LoupeScreen(
        title = "Screenshots & recordings",
        subtitle = "${files.size} saved in the app's private storage",
        onBack = a.back,
        actions = { IconButton(onClick = { confirm = true }, enabled = files.isNotEmpty()) { Icon(Icons.Default.Delete, contentDescription = "Delete all") } },
        bottomBar = {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = a.screenshot, modifier = Modifier.weight(1f)) { Text("Take screenshot") }
                OutlinedButton(onClick = a.record, modifier = Modifier.weight(1f)) { Text(if (recording) "Stop recording" else "Record screen") }
            }
        },
    ) { pad ->
        if (files.isEmpty()) {
            Column(Modifier.padding(pad)) { EmptyState("Nothing captured yet", "Long-press the Loupe bubble on any screen to take a screenshot.") }
        } else {
            LazyVerticalGrid(GridCells.Adaptive(110.dp), contentPadding = pad, modifier = Modifier.padding(horizontal = 8.dp)) {
                items(files, key = { it.absolutePath }) { f ->
                    Column(Modifier.padding(4.dp).clickableRow { a.navigate(Route.CaptureView(f.absolutePath)) }) {
                        Thumbnail(f, Modifier.fillMaxWidth().aspectRatio(0.56f).clip(RoundedCornerShape(8.dp)))
                        Text(Format.time(f.lastModified()).take(8), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete all ${files.size} captures?") },
        confirmButton = { TextButton(onClick = { core.captures.clear(); confirm = false }) { Text("Delete", color = Red) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

@Composable
internal fun CaptureViewScreen(core: LoupeCore, a: Actions, path: String) {
    val file = File(path)
    val context = LocalContext.current
    val isVideo = file.extension == "mp4"
    LoupeScreen(
        title = if (isVideo) "Recording" else "Screenshot",
        subtitle = if (file.exists()) "${Format.dateTime(file.lastModified())} · ${Format.bytes(file.length())}" else "Deleted",
        onBack = a.back,
        actions = {
            if (!isVideo) IconButton(onClick = { a.navigate(Route.Annotate(path)) }) { Icon(Icons.Default.Edit, contentDescription = "Draw on it") }
            IconButton(onClick = { Files.share(context, listOf(file), file.name) }) { Icon(Icons.Default.Share, contentDescription = "Share") }
            IconButton(onClick = { core.captures.delete(file); a.back() }) { Icon(Icons.Default.Delete, contentDescription = "Delete") }
        },
        bottomBar = {
            Button(onClick = { a.navigate(Route.BugReport(attach = path)) }, modifier = Modifier.fillMaxWidth().padding(12.dp).height(52.dp)) {
                Text("Report a bug with this")
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            if (!file.exists()) Text("File not found", color = Color.White)
            else if (isVideo) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.fromFile(file))
                            setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                            setOnPreparedListener { it.isLooping = true; start() }
                            setOnErrorListener { _, _, _ -> core.toast("This device cannot play the video here. Use Share to open it elsewhere."); true }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val bmp by produceState<ImageBitmap?>(null, path) { value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() } }
                bmp?.let { Image(it, contentDescription = "Screenshot", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
            }
        }
    }
}

/** Pen colours are drawn into the picture, so they are the same in dark mode. */
private val PenColors = listOf(
    "Red" to Color(0xFFDC2626), "Yellow" to Color(0xFFFACC15), "Green" to Color(0xFF22C55E), "Black" to Color.Black, "White" to Color.White,
)

private class Stroke2(val color: Color, val points: List<Offset>)

/** Draw on a screenshot (circle the bug!). Points are kept in bitmap pixels so saving is exact. */
@Composable
internal fun AnnotateScreen(core: LoupeCore, a: Actions, path: String) {
    val bmp by produceState<Bitmap?>(null, path) { value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) } }
    val strokes = remember { mutableStateListOf<Stroke2>() }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var color by remember { mutableStateOf(PenColors.first().second) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun save(then: () -> Unit) {
        val b = bmp ?: return
        saving = true
        scope.launch {
            val saved = runCatching { withContext(Dispatchers.IO) {
                if (strokes.isNotEmpty()) {
                    val out = b.copy(Bitmap.Config.ARGB_8888, true)
                    val c = android.graphics.Canvas(out)
                    strokes.forEach { s ->
                        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            this.color = s.color.toArgb(); style = android.graphics.Paint.Style.STROKE
                            strokeWidth = out.width / 90f; strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND
                        }
                        val path2 = android.graphics.Path()
                        s.points.forEachIndexed { i, pt -> if (i == 0) path2.moveTo(pt.x, pt.y) else path2.lineTo(pt.x, pt.y) }
                        c.drawPath(path2, p)
                    }
                    FileOutputStream(path).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            } }
            core.captures.refresh()
            saving = false
            saved.onSuccess { then() }.onFailure { core.toast("Could not save the drawing: ${it.message}") }
        }
    }

    LoupeScreen(
        title = "Mark the problem",
        subtitle = "Draw with your finger",
        onBack = a.back,
        actions = {
            TextButton(onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }, enabled = strokes.isNotEmpty()) { Text("Undo") }
            TextButton(onClick = { save { a.back() } }, enabled = !saving) { Text("Save") }
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                    Text("Colour")
                    PenColors.forEach { (name, c) ->
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(c)
                                .border(if (c == color) 3.dp else 1.dp, if (c == color) MaterialTheme.colorScheme.primary else Gray, CircleShape)
                                .semantics { contentDescription = name; selected = c == color }
                                .clickableRow { color = c },
                        )
                    }
                }
                Button(onClick = {
                    save {
                        a.back()
                        a.navigate(Route.BugReport(attach = path))
                    }
                }, enabled = !saving && bmp != null, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Save and report a bug") }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(Color.DarkGray).onSizeChanged { box = it }, contentAlignment = Alignment.Center) {
            val b = bmp ?: return@Box
            val scale = minOf(box.width / b.width.toFloat(), box.height / b.height.toFloat()).takeIf { it > 0 } ?: 1f
            val ox = (box.width - b.width * scale) / 2
            val oy = (box.height - b.height * scale) / 2
            val img = remember(b) { b.asImageBitmap() }
            Image(img, contentDescription = "Screenshot", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Canvas(
                Modifier.fillMaxSize().pointerInput(scale, ox, oy, color) {
                    detectDragGestures(
                        onDragStart = { o -> current = listOf(Offset((o.x - ox) / scale, (o.y - oy) / scale)) },
                        onDrag = { change, _ -> current = current + Offset((change.position.x - ox) / scale, (change.position.y - oy) / scale) },
                        onDragEnd = { if (current.size > 1) strokes.add(Stroke2(color, current)); current = emptyList() },
                        onDragCancel = { current = emptyList() },
                    )
                },
            ) {
                fun draw(points: List<Offset>, c: Color) {
                    if (points.size < 2) return
                    val p = Path()
                    points.forEachIndexed { i, pt -> val x = pt.x * scale + ox; val y = pt.y * scale + oy; if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
                    drawPath(p, c, style = Stroke(width = b.width / 90f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                strokes.forEach { draw(it.points, it.color) }
                draw(current, color)
            }
        }
    }
}
