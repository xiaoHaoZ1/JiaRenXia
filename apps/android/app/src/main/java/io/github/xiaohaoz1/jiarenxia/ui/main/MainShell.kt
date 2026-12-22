package io.github.xiaohaoz1.jiarenxia.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.rounded.Security
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaohaoz1.jiarenxia.guardian.sys.ServiceLocator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.xiaohaoz1.jiarenxia.ui.family.FamilyScreen
import io.github.xiaohaoz1.jiarenxia.ui.mine.MineScreen
import io.github.xiaohaoz1.jiarenxia.ui.reminder.ReminderScreen
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxStyle

/**
 * 主界面外壳：底部导航 3 个标签——家庭 / 家事 / 我的。
 * 守护开启后按需显示第四栏。
 */
private data class MainTab(
    val route: String,
    val label: String,
    /** 两套底栏共用的图标。 */
    val icon: ImageVector
)

private fun tabs(showGuardian: Boolean) = listOfNotNull(
    MainTab(route = "family", label = "家庭", icon = Icons.Rounded.Home),
    MainTab(route = "reminder", label = "家事", icon = Icons.Rounded.EventNote),
    if (showGuardian) MainTab("guardian", "守护", Icons.Rounded.Security) else null,
    MainTab(route = "mine", label = "我的", icon = Icons.Rounded.Person)
)

/**
 * 底部导航栏：按主题风格分流——「家书」图标和松绿色选中态，经典 Material 图标栏。
 * 抽出供截图测试直接渲染。
 */
@Composable
internal fun MainBottomBar(currentRoute: String?, showGuardian: Boolean = false, onSelect: (String) -> Unit) {
    if (LocalJrxStyle.current == JrxStyle.JIASHU) JiashuBottomBar(currentRoute, showGuardian, onSelect)
    else ClassicBottomBar(currentRoute, showGuardian, onSelect)
}

/** 经典底栏：Material NavigationBar，图标 + 文字 + 胶囊指示器。 */
@Composable
private fun ClassicBottomBar(currentRoute: String?, showGuardian: Boolean = false, onSelect: (String) -> Unit) {
    NavigationBar {
        tabs(showGuardian).forEach { tab ->
            NavigationBarItem(
                selected = currentRoute == tab.route,
                onClick = { onSelect(tab.route) },
                icon = { Icon(tab.icon, contentDescription = tab.label) },
                label = { Text(tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                )
            )
        }
    }
}

/**
 * 「家书」底栏等宽排列，选中项使用主题主色和粗体文字。
 * 自己处理系统导航栏留白。
 */
@Composable
private fun JiashuBottomBar(currentRoute: String?, showGuardian: Boolean = false, onSelect: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().selectableGroup()) {
                tabs(showGuardian).forEach { tab ->
                    val selected = currentRoute == tab.route
                    Column(
                        modifier = Modifier.weight(1f)
                            .heightIn(min = 56.dp)
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                onClick = { onSelect(tab.route) }
                            )
                            .padding(top = 12.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(23.dp))
                        Spacer(Modifier.height(4.dp))
                        Text(tab.label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold
                            else FontWeight.Normal, color = color)
                    }
                }
            }
        }
    }
}

@Composable
fun MainShell(
    onOpenPerson: (String) -> Unit,
    onAddFamily: () -> Unit,
    onSearch: () -> Unit,
    onOpenGraph: () -> Unit,
    /** 打开事项编辑：taskId 空 = 新建；kind/personId/date 为新建预填（date 为 epochDay）。 */
    onOpenTaskEdit: (String?, String?, String?, Long?) -> Unit = { _, _, _, _ -> },
    /** 家事页手动粘贴的消息，与外部转发走同一份确认表单。 */
    onRecordMessage: (String) -> Unit = {},
    /** 外部请求切换底部标签（“查看全部”→ 家事）。 */
    tabRequests: kotlinx.coroutines.flow.MutableStateFlow<String?>? = null,
    /** 我的页的四个二级入口（2026-10-09 界面改版）。 */
    onDataManage: () -> Unit = {},
    onAppearance: () -> Unit = {},
    onModules: () -> Unit = {},
    onAbout: () -> Unit = {},
    /** 家庭页「共享与连接」：分享、接收、碰一碰。 */
    onShareConnect: () -> Unit = {},
    /** 家庭页「常用家人管理」入口。 */
    onManageFavorites: () -> Unit = {},
    /** 家事页顶栏铃铛：四类提醒的开关与时刻。 */
    onReminderSettings: () -> Unit = {},
    /** 家事页 更多 → 联系统计。 */
    onContactStats: () -> Unit = {},
    onReview: (String) -> Unit = {},
    onRecent: (String) -> Unit = {},
    /** 家事页上坟节日行：跳上坟提醒设置页。 */
    onOpenTombSettings: () -> Unit = {},
    /** 家事页回家看看行：跳回家看看设置页。 */
    onOpenHomeSettings: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {}
) {
    val navController = rememberNavController()
    val selectTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }
    // 消费标签切换请求（详情页“查看全部”跳家事页）
    LaunchedEffect(tabRequests) {
        tabRequests?.collect { route ->
            if (route != null) {
                navController.navigate(route) { launchSingleTop = true }
                tabRequests.value = null
            }
        }
    }
    Scaffold(
        // material3 1.4 起 contentWindowInsets 默认含状态栏/导航栏全量；
        // 顶部留白由各页 PageHeader 自己负责，这里只保留水平向
        // （横屏刘海），底部由 NavigationBar 自身处理
        contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal),
        bottomBar = {
            val backStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = backStackEntry?.destination?.route
            val guard by ServiceLocator.store.configFlow.collectAsStateWithLifecycle()
            val guardState by ServiceLocator.store.stateFlow.collectAsStateWithLifecycle()
            val show by GuardianNavigation.visible.collectAsStateWithLifecycle()
            MainBottomBar(currentRoute, currentRoute == "guardian" || (show && (guard.enabled || guardState.drill.active))) { route -> selectTab(route) }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "family",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("family") {
                FamilyScreen(
                    onOpenPerson = onOpenPerson,
                    onAddFamily = onAddFamily,
                    onSearch = onSearch,
                    onOpenGraph = onOpenGraph,
                    onShareConnect = onShareConnect,
                    onManageFavorites = onManageFavorites,
                    onGuardian = { selectTab("guardian") },
                )
            }
            composable("reminder") {
                ReminderScreen(
                    onOpenPerson = onOpenPerson,
                    onOpenTask = { onOpenTaskEdit(it, null, null, null) },
                    onNewTask = { onOpenTaskEdit(null, it, null, null) },
                    onNewTaskOnDate = { kind, date ->
                        onOpenTaskEdit(null, kind, null, date.toEpochDay())
                    },
                    onRecordMessage = onRecordMessage,
                    onReminderSettings = onReminderSettings,
                    onContactStats = onContactStats,
                    onReview = onReview,
                    onRecent = onRecent,
                    onOpenTombSettings = onOpenTombSettings,
                    onOpenHomeSettings = onOpenHomeSettings
                )
            }
            composable("guardian") { LocalGuardianScreen(onOpenAppSettings) }
            composable("mine") {
                MineScreen(
                    onOpenGuardian = { selectTab("guardian") },
                    onOpenPerson = onOpenPerson,
                    onDataManage = onDataManage,
                    onAppearance = onAppearance,
                    onModules = onModules,
                    onAbout = onAbout,
                    // 演示版重置完成后回到「家庭」标签（与底部导航同一返回栈）
                    onShowFamily = {
                        if (!navController.popBackStack("family", inclusive = false)) {
                            navController.navigate("family") {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        }
    }
}
