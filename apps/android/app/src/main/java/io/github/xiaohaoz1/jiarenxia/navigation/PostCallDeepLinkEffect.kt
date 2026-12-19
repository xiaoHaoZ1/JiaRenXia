package io.github.xiaohaoz1.jiarenxia.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import io.github.xiaohaoz1.jiarenxia.data.ContactPrompt

/**
 * 「打完电话记一笔」通知正文深链：等导航真正落到目标人物详情页才 rearm，
 * 再清掉 MainActivity 里的待处理请求。
 *
 * 顺序不能反：pending 变化会让本 effect 的 key 变化并取消当前协程；
 * 若先清请求再 rearm，rearm 在查库重建「只问一次」时会挂起并被取消，
 * 详情页就收不到强制待提示而不弹窗。
 */
@Composable
internal fun PostCallDeepLinkEffect(
    pending: ContactPrompt?,
    currentRoute: String?,
    currentPersonId: String?,
    personExists: suspend (String) -> Boolean,
    rearm: suspend (ContactPrompt) -> Unit,
    onConsumed: () -> Unit
) {
    LaunchedEffect(pending, currentRoute, currentPersonId) {
        val p = pending ?: return@LaunchedEffect
        val route = currentRoute ?: return@LaunchedEffect
        if (route == Routes.LAUNCH || route == Routes.WELCOME ||
            route == Routes.INTRO ||
            route.startsWith("onboarding")) return@LaunchedEffect
        if (!personExists(p.personId)) {
            onConsumed()
            return@LaunchedEffect
        }
        if (route != Routes.PERSON || currentPersonId != p.personId)
            return@LaunchedEffect
        rearm(p)
        onConsumed()
    }
}
