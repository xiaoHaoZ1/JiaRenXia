package io.github.xiaohaoz1.jiarenxia.ui.designsystem

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.xiaohaoz1.jiarenxia.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 家庭封面只保存在本机，不参与名册分享。 */
@Composable
internal fun FamilyCover(editable: Boolean, content: @Composable (()->Unit) -> Unit) {
    val context = LocalContext.current
    val file = remember { File(context.noBackupFilesDir, "family-cover.jpg") }
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    val photo by produceState<android.graphics.Bitmap?>(null, version) {
        value = withContext(Dispatchers.IO) {
            if (file.exists()) BitmapFactory.decodeFile(file.path) else null
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    fun read(options: BitmapFactory.Options) = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    }
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    read(opts)
                    opts.inJustDecodeBounds = false
                    opts.inSampleSize = 1
                    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 1800) opts.inSampleSize *= 2
                    val decoded = requireNotNull(read(opts))
                    // 手机相机通常以 EXIF 记录转向，重新压缩前先还原显示方向。
                    val orientation = context.contentResolver.openInputStream(uri)?.use {
                        android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)
                    }
                    val transform = android.graphics.Matrix().apply {
                        when (orientation) {
                            2 -> setScale(-1f, 1f)
                            3 -> setRotate(180f)
                            4 -> setScale(1f, -1f)
                            5 -> { setRotate(90f); postScale(-1f, 1f) }
                            6 -> setRotate(90f)
                            7 -> { setRotate(270f); postScale(-1f, 1f) }
                            8 -> setRotate(270f)
                        }
                    }
                    val bitmap = android.graphics.Bitmap.createBitmap(
                        decoded, 0, 0, decoded.width, decoded.height, transform, true
                    )
                    val tmp = File.createTempFile("cover", ".tmp", file.parentFile)
                    try {
                        tmp.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it)) }
                        check(tmp.renameTo(file))
                    } finally {
                        tmp.delete()
                    }
                }.isSuccess
            }
            if (ok) version++ else Toast.makeText(context, "无法读取照片，请换一张", Toast.LENGTH_SHORT).show()
        }
    }
    val bg = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxWidth().background(bg)) {
        val layer = if (editable) Modifier.matchParentSize() else Modifier.fillMaxWidth().height(154.dp)
        val image = photo
        if (image == null) Image(painterResource(R.drawable.family_lake), null, layer, contentScale = ContentScale.Crop)
        else Image(image.asImageBitmap(), null, layer, contentScale = ContentScale.Crop)
        if (editable) Box(layer.background(Brush.horizontalGradient(listOf(bg.copy(alpha = .96f), bg.copy(alpha = .68f), bg.copy(alpha = .12f)))))
        Box(layer.background(Brush.verticalGradient(listOf(bg.copy(alpha = .94f), bg.copy(alpha = .08f), bg))))
        Box(Modifier.statusBarsPadding()) { content { menu = true } }
    }
    if (menu) AlertDialog(
        onDismissRequest = { menu = false },
        title = { Text("家庭封面") },
        text = { Text("建议选择横向照片。封面仅保存在本机，不随备份或共享导出。") },
        confirmButton = { TextButton(onClick = { menu = false; picker.launch("image/*") }) { Text("选择照片") } },
        dismissButton = { TextButton(onClick = { menu = false; file.delete(); version++ }) { Text("恢复默认") } }
    )
}
