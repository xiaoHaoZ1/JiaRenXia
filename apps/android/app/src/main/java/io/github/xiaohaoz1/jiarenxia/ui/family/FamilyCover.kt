package io.github.xiaohaoz1.jiarenxia.ui.family

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.xiaohaoz1.jiarenxia.R
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DialogTitle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 家庭页顶部封面：默认用内置湖畔合影，也可以换成自己的全家福。
 * 封面卡片有清楚的照片边界，整张图片可点击更换。
 * 照片降采样、按 EXIF 转正后写入 noBackupFilesDir，只保存在本机，
 * 不随备份、共享或家人共享导出。
 */
@Composable
internal fun FamilyCoverCard(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val context = LocalContext.current
    val file = remember { File(context.noBackupFilesDir, "family-cover.jpg") }
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    var custom by remember { mutableStateOf(file.exists()) }
    val photo by produceState<Bitmap?>(initialValue = null, version) {
        value = withContext(Dispatchers.IO) {
            if (file.exists()) {
                runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull()
            } else null
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    fun read(options: BitmapFactory.Options) =
                        context.contentResolver.openInputStream(uri)?.use {
                            BitmapFactory.decodeStream(it, null, options)
                        }
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    read(opts)
                    opts.inJustDecodeBounds = false
                    opts.inSampleSize = 1
                    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 1800) {
                        opts.inSampleSize *= 2
                    }
                    val decoded = requireNotNull(read(opts))
                    // 手机相机通常以 EXIF 记录转向，重新压缩前先还原显示方向。
                    val orientation = context.contentResolver.openInputStream(uri)?.use {
                        ExifInterface(it).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
                        )
                    } ?: ExifInterface.ORIENTATION_NORMAL
                    val transform = Matrix().apply {
                        when (orientation) {
                            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                            ExifInterface.ORIENTATION_TRANSPOSE -> {
                                setRotate(90f); postScale(-1f, 1f)
                            }
                            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                            ExifInterface.ORIENTATION_TRANSVERSE -> {
                                setRotate(270f); postScale(-1f, 1f)
                            }
                            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
                        }
                    }
                    val bitmap = Bitmap.createBitmap(
                        decoded, 0, 0, decoded.width, decoded.height, transform, true
                    )
                    val tmp = File.createTempFile("cover", ".tmp", file.parentFile)
                    try {
                        tmp.outputStream().use {
                            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it))
                        }
                        check(tmp.renameTo(file))
                    } finally {
                        tmp.delete()
                    }
                }.isSuccess
            }
            if (ok) {
                custom = true
                version++
            } else {
                Toast.makeText(context, "无法读取照片，请换一张", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val bg = LocalJrxColors.current.pageHeaderBackground
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.fillMaxWidth().heightIn(min = 136.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(
                role = Role.Button,
                onClickLabel = "更换家庭背景",
                onClick = { menu = true }
            )
            .semantics { contentDescription = "更换家庭背景" }
    ) {
        val image = photo
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Image(
                painter = painterResource(R.drawable.family_lake),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop
            )
        }
        // 左侧纸色渐变只负责让「X家」和摘要清晰，照片右侧与四边保持完整可见。
        Box(
            Modifier.matchParentSize().background(
                Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to bg.copy(alpha = 0.90f),
                        0.34f to bg.copy(alpha = 0.72f),
                        0.62f to bg.copy(alpha = 0.20f),
                        1f to bg.copy(alpha = 0.04f)
                    )
                )
            )
        )
        content()
    }
    if (menu) {
        AlertDialog(
            onDismissRequest = { menu = false },
            title = { DialogTitle("家庭背景") },
            text = {
                Text("选一张全家福作为家庭页的背景。照片只保存在本机，不随备份或共享导出。")
            },
            confirmButton = {
                TextButton(onClick = { menu = false; picker.launch("image/*") }) {
                    Text("选择照片")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    menu = false
                    if (custom) {
                        file.delete()
                        custom = false
                        version++
                    }
                }) { Text(if (custom) "恢复默认" else "取消") }
            }
        )
    }
}
