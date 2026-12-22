package io.github.xiaohaoz1.jiarenxia.ui.reminder

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageHeader
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageTitle
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.TopTextAction
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxStyle

/**
 * 家事页顶部：标题与操作同排，更多菜单固定在最右侧。
 *
 * 2026-10-20 起人情/保障分段退出（A6），家事页只显示提醒内容：
 * 「提醒」按钮进提醒设置，“更多 → 导出表格”只导出家事提醒。
 * 2026-11-08 起铃铛改为图标+文字（新用户不认得纯图标）。
 * 「家书」把「新建」收到右上（图标加文字），经典保持右下悬浮按钮。
 * 独立成件以便截图测试直接渲染。
 */
@Composable
internal fun AffairsHeader(
    onExport: () -> Unit,
    /** 铃铛：三类提醒的开关与时刻（2026-10-09 从「我的」搬来）。 */
    onReminderSettings: () -> Unit = {},
    /** 更多 → 联系统计。 */
    onContactStats: () -> Unit = {},
    onReview: (String) -> Unit = {},
    careEnabled: Boolean = true,
    onToggleCare: () -> Unit = {},
    /** 「家书」右上「新建」（打开事项模板选择）；经典仍走 FAB，不传。 */
    onNewTask: (() -> Unit)? = null,
    onRecordMessage: (() -> Unit)? = null
) {
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    PageHeader(contentPadding = PaddingValues(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // 小屏或特大字号优先保留标题与触控面积，图标仍有无障碍名称。
            val compact = maxWidth < (190 + 115 * LocalDensity.current.fontScale).dp
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                PageTitle("家事", secondary = true)
                Spacer(Modifier.weight(1f))
                if (compact) {
                    IconButton(onClick = onReminderSettings) {
                        Icon(Icons.Rounded.NotificationsNone, "提醒")
                    }
                    if (jiashu && onNewTask != null) IconButton(onClick = onNewTask) {
                        Icon(Icons.Rounded.Add, "新建")
                    }
                } else {
                    TopTextAction(Icons.Rounded.NotificationsNone, "提醒", onReminderSettings)
                    if (jiashu && onNewTask != null) TopTextAction(Icons.Rounded.Add, "新建", onNewTask)
                }
                AffairsOptions(onExport, onRecordMessage, onContactStats, onReview, careEnabled, onToggleCare)
            }
        }
    }
}

/** 两套界面共用「更多」菜单。 */
@Composable
private fun AffairsOptions(
    onExport: () -> Unit,
    onRecordMessage: (() -> Unit)?,
    onContactStats: () -> Unit,
    onReview: (String) -> Unit,
    careEnabled: Boolean,
    onToggleCare: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "更多")
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            if (onRecordMessage != null) {
                DropdownMenuItem(
                    text = { Text("粘贴消息记家事") },
                    onClick = { menuOpen = false; onRecordMessage() }
                )
            }
            DropdownMenuItem(
                text = { Text("联系统计") },
                onClick = { menuOpen = false; onContactStats() }
            )
            DropdownMenuItem(
                text = { Text("月度回顾") },
                onClick = { menuOpen = false; onReview("month") }
            )
            DropdownMenuItem(
                text = { Text("年度回顾") },
                onClick = { menuOpen = false; onReview("year") }
            )
            DropdownMenuItem(
                text = { Text(if (careEnabled) "关闭主动关怀" else "开启主动关怀") },
                onClick = { menuOpen = false; onToggleCare() }
            )
            DropdownMenuItem(
                text = { Text("导出表格") },
                onClick = { menuOpen = false; onExport() }
            )
        }
    }
}
