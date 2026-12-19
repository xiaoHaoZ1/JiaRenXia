package io.github.xiaohaoz1.jiarenxia.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * 当前有效应用内字号系数（已按长辈模式下限处理）。
 * Dialog 在独立窗口用对话框自己的 LocalDensity 重新起组合，外层 LocalDensity 传不进去；
 * 自定义 CompositionLocal 会随父组合传入，供 [AppDialogFontScale] 在弹窗内重新套用。
 */
val LocalAppFontFactor = compositionLocalOf { 1f }

/**
 * 让 AlertDialog / Dialog 内容跟随 App 内字号：弹窗窗口的 LocalDensity.fontScale 是系统字号，
 * 乘上 [LocalAppFontFactor] 后与主界面同口径（上限 2.0）。
 */
@Composable
fun AppDialogFontScale(content: @Composable () -> Unit) {
    val factor = LocalAppFontFactor.current
    val base = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(
            base.density,
            (base.fontScale * factor).coerceAtMost(2.0f)
        ),
        content = content
    )
}
