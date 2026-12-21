package io.github.xiaohaoz1.jiarenxia.ui.med

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.xiaohaoz1.jiarenxia.data.db.MedicationPhotoEntity
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 用系统选择器读取图片，重新编码后只保留像素，不保留定位等元数据。 */
private fun readPhoto(resolver: ContentResolver, uri: Uri): ByteArray {
    require(uri.scheme == ContentResolver.SCHEME_CONTENT)
    fun stream() = requireNotNull(resolver.openInputStream(uri))
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    stream().use { BitmapFactory.decodeStream(it, null, opts) }
    require(opts.outWidth > 0 && opts.outHeight > 0)
    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize.coerceAtLeast(1) > 2400) {
        opts.inSampleSize = opts.inSampleSize.coerceAtLeast(1) * 2
    }
    opts.inJustDecodeBounds = false
    val raw = requireNotNull(stream().use { BitmapFactory.decodeStream(it, null, opts) })
    val exif = runCatching { stream().use { ExifInterface(it) } }.getOrNull()
    val matrix = Matrix().apply {
        when (exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            2 -> postScale(-1f, 1f)
            3 -> postRotate(180f)
            4 -> postScale(1f, -1f)
            5 -> { postScale(-1f, 1f); postRotate(270f) }
            6 -> postRotate(90f)
            7 -> { postScale(-1f, 1f); postRotate(90f) }
            8 -> postRotate(270f)
        }
    }
    val bitmap = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    if (bitmap !== raw) raw.recycle()
    try {
        val ratio = minOf(1f, 1600f / maxOf(bitmap.width, bitmap.height))
        val scaled = Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1), true)
        try {
            val out = ByteArrayOutputStream()
            for (quality in listOf(88, 75, 60, 42, 25)) {
                out.reset()
                check(scaled.compress(Bitmap.CompressFormat.JPEG, quality, out))
                if (out.size() <= MedicationPhotoEntity.MAX_BYTES) return out.toByteArray()
            }
            error("图片过大")
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    } finally {
        bitmap.recycle()
    }
}

/** 药品编辑页照片列表。点缩略图查看，移除操作只修改草稿。 */
@Composable
internal fun MedicationPhotos(
    photos: List<ByteArray>,
    enabled: Boolean,
    onChange: (List<ByteArray>) -> Unit,
    onBusy: (Boolean) -> Unit
) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<ByteArray?>(null) }
    val limit = MedicationPhotoEntity.LIMIT
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (uris.size > limit - photos.size) {
            error = "还能添加 ${limit - photos.size} 张照片"
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            busy = true
            onBusy(true)
            error = null
            try {
                val added = withContext(Dispatchers.IO) { uris.map { readPhoto(resolver, it) } }
                onChange(photos + added)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "照片读取失败，请重新选择"
            } finally {
                busy = false
                onBusy(false)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("药品照片（${photos.size}/$limit）", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (photos.size < limit) TextButton(enabled = enabled && !busy, onClick = { picker.launch("image/*") }) {
            Text(if (busy) "正在处理…" else "添加照片")
        }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (photos.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEachIndexed { index, bytes ->
            key(bytes) {
                Box(Modifier.size(76.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled && !busy) { preview = bytes }) {
                    PhotoImage(bytes, index, false)
                }
            }
        }
    }
    preview?.let { selected ->
        Dialog(onDismissRequest = { preview = null }) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(12.dp)) {
                    Box(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                        PhotoImage(selected, photos.indexOf(selected), true)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = { onChange(photos.filterNot { it === selected }); preview = null }) {
                            Text("移除照片", color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = { preview = null }) { Text("关闭") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoImage(bytes: ByteArray, index: Int, full: Boolean) {
    val bitmap by produceState<Bitmap?>(null, bytes, full) {
        value = withContext(Dispatchers.Default) {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth !in 1..1600 || opts.outHeight !in 1..1600) return@withContext null
            opts.inJustDecodeBounds = false
            opts.inSampleSize = if (full) 1 else (maxOf(opts.outWidth, opts.outHeight) / 240).coerceAtLeast(1)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }
    }
    bitmap?.let {
        Image(it.asImageBitmap(), "药品照片 ${index + 1}", Modifier.fillMaxSize(),
            contentScale = if (full) ContentScale.Fit else ContentScale.Crop)
    }
}
