package io.github.xiaohaoz1.jiarenxia.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private const val GUARDIAN_PACKAGE = "com.jiarenxia.guardian"
const val GUARDIAN_PAGE_URL = "https://jiarenxia.com/shouhuxia"

/** 从安装页或系统设置返回时重新检查启动入口。 */
@Composable
internal fun guardianAvailable(): Boolean {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val available = remember(context) { mutableStateOf(false) }
    DisposableEffect(context, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                available.value = context.packageManager.getLaunchIntentForPackage(GUARDIAN_PACKAGE) != null
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return available.value
}

/** 只打开用户点击的目标。若应用刚被卸载，不自动跳转浏览器。 */
internal fun openGuardian(context: Context, installed: Boolean): Boolean {
    return try {
        val intent = if (installed) {
            context.packageManager.getLaunchIntentForPackage(GUARDIAN_PACKAGE) ?: return false
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(GUARDIAN_PAGE_URL))
        }
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
