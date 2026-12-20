package io.github.xiaohaoz1.jiarenxia.ui.mine

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.ui.common.openGuardianPage
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import io.github.xiaohaoz1.jiarenxia.ui.backup.BackupExportDialogs
import io.github.xiaohaoz1.jiarenxia.ui.backup.BackupExportStep
import io.github.xiaohaoz1.jiarenxia.ui.backup.CreateBackupDocument
import io.github.xiaohaoz1.jiarenxia.ui.backup.backupFileName
import io.github.xiaohaoz1.jiarenxia.ui.backup.lastBackupSubtitle
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageHeader
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.JrxCard
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageTitleBlock
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PersonAvatar
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.SealMark
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.jrxActionShape
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxStyle
import kotlinx.coroutines.launch

/**
 * 「我的」页（2026-10-09 改版）。
 *
 * 首屏只留三件事：我是谁、资料有没有备份、四类设置的入口，
 * 外加一行动作「检查更新」（不跳子页；联网开关在「帮助与关于」）；
 * 其余开关与详细设置都在二级页（数据管理 / 外观与字号 / 功能管理 / 帮助与关于），
 * 「分享给家人」「碰一碰」这类和家人交换资料的动作搬到了家庭页的「共享与连接」。
 */
@Composable
fun MineScreen(
    onOpenPerson: (String) -> Unit,
    onDataManage: () -> Unit,
    onAppearance: () -> Unit,
    onModules: () -> Unit,
    onAbout: () -> Unit,
    /** 通话记录同步独立原型入口（仅 calllogPrototype 变体显示）。 */
    onCallLogSync: () -> Unit = {},
    /** 重置演示数据完成后回到底部「家庭」标签（非演示版不触发）。 */
    onShowFamily: () -> Unit = {},
    viewModel: MineViewModel = hiltViewModel()
) {
    val st by viewModel.ui.collectAsStateWithLifecycle()
    val demoResetDone by viewModel.demoResetDone.collectAsStateWithLifecycle()
    var showDemoReset by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(demoResetDone) {
        if (demoResetDone) {
            viewModel.onDemoResetDone()
            onShowFamily()
        }
    }

    // 「检查更新」行：与「帮助与关于」的联网开关共用同一个 UpdateViewModel 门控
    val updateVm: UpdateViewModel = hiltViewModel()
    val updateEnabled by updateVm.enabled.collectAsStateWithLifecycle()
    val updateChecking by updateVm.checking.collectAsStateWithLifecycle()
    val updateKnownNew by updateVm.knownNewVersion.collectAsStateWithLifecycle()
    var showUpdateConsent by remember { mutableStateOf(false) }

    // 首屏「备份…」直接发起导出流程：设置密码 → 选保存位置
    val exportLauncher = rememberLauncherForActivityResult(
        CreateBackupDocument()
    ) { uri -> viewModel.backupExport.onTarget(uri, context) }
    val backupStep by viewModel.backupExport.step.collectAsStateWithLifecycle()
    LaunchedEffect(backupStep) {
        if (backupStep == BackupExportStep.PickExportTarget) {
            exportLauncher.launch(backupFileName())
        }
    }
    LaunchedEffect(st.message) {
        st.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.onMessageShown()
        }
    }

    // 「守护家人侠」链接：ACTION_VIEW 交给浏览器；没有能处理的应用时 snackbar 提示
    val snack = remember { SnackbarHostState() }
    val snackScope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
    MineContent(
        self = st.self,
        lastBackupAt = st.lastBackupAt,
        themeMode = st.themeMode,
        themeStyle = st.themeStyle,
        fontScaleFactor = st.fontScaleFactor,
        onOpenPerson = onOpenPerson,
        onBackup = viewModel.backupExport::start,
        onDataManage = onDataManage,
        onAppearance = onAppearance,
        onModules = onModules,
        onAbout = onAbout,
        onCallLogSync = onCallLogSync,
        showCallLogSyncEntry = io.github.xiaohaoz1.jiarenxia.BuildConfig.CALL_LOG_SYNC_PROTOTYPE,
        demoName = viewModel.demoDisplayName,
        onDemoResetRequest = { showDemoReset = true },
        guardianPromoDismissed = st.guardianPromoDismissed,
        onOpenGuardian = {
            if (!openGuardianPage(context)) {
                snackScope.launch {
                    snack.showSnackbar("没有可以打开链接的应用")
                }
            }
        },
        onGuardianPromoDismiss = viewModel::onGuardianPromoDismiss,
        updateSubtitle = when {
            updateChecking -> "正在检查…"
            updateKnownNew != null -> "发现新版本 $updateKnownNew"
            updateEnabled -> "联网检查是否有新版本"
            else -> "开启联网后检查新版本"
        },
        updateBadge = updateKnownNew != null,
        onCheckUpdate = {
            if (updateEnabled) updateVm.checkNow() else showUpdateConsent = true
        }
    )
    SnackbarHost(
        snack,
        Modifier.align(Alignment.BottomCenter).padding(16.dp)
    )
    }

    BackupExportDialogs(
        step = backupStep,
        onSubmitPassword = { viewModel.backupExport.submitPassword(it) },
        onDismiss = viewModel.backupExport::dismiss
    )

    if (showUpdateConsent) {
        UpdateConsentDialog(
            onEnable = { showUpdateConsent = false; updateVm.enableAndCheck() },
            onDownloadPage = updateVm::openDownloadPage,
            onDismiss = { showUpdateConsent = false }
        )
    }
    UpdateDialogs(updateVm)

    // 演示版「重置演示数据」确认框（仅 demoName 非空时入口可见）
    val demoName = viewModel.demoDisplayName
    if (showDemoReset && demoName != null) {
        AlertDialog(
            onDismissRequest = { showDemoReset = false },
            title = { Text("重置演示数据？") },
            text = {
                Text("会清空现在的家人资料和碰一碰记录，恢复成刚装好时的${demoName}家。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showDemoReset = false
                    viewModel.resetDemoData()
                }) { Text("重置") }
            },
            dismissButton = {
                TextButton(onClick = { showDemoReset = false }) { Text("取消") }
            }
        )
    }
}

@Composable
fun MineContent(
    self: Person?,
    lastBackupAt: Long? = null,
    themeMode: ThemeMode = ThemeMode.LIGHT,
    themeStyle: io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle =
        io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle.JIASHU,
    fontScaleFactor: Float = 1.0f,
    onOpenPerson: (String) -> Unit = {},
    onBackup: () -> Unit = {},
    onDataManage: () -> Unit = {},
    onAppearance: () -> Unit = {},
    onModules: () -> Unit = {},
    onAbout: () -> Unit = {},
    /** 通话记录同步入口（仅独立原型变体；默认按 BuildConfig 门控）。 */
    onCallLogSync: () -> Unit = {},
    showCallLogSyncEntry: Boolean =
        io.github.xiaohaoz1.jiarenxia.BuildConfig.CALL_LOG_SYNC_PROTOTYPE,
    /** 演示版「我」的展示名；非 null 时在四个二级入口后加「重置演示数据」行。 */
    demoName: String? = null,
    onDemoResetRequest: () -> Unit = {},
    /** 「守护家人侠」推荐卡：「不再显示」已点过则整卡不渲染（默认显示）。 */
    guardianPromoDismissed: Boolean = false,
    onOpenGuardian: () -> Unit = {},
    onGuardianPromoDismiss: () -> Unit = {},
    /** 「检查更新」行动态副标题（正在检查/发现新版/提示语）。 */
    updateSubtitle: String = "联网检查是否有新版本",
    /** 已知远端有更新：「检查更新」行挂「新版」角标。 */
    updateBadge: Boolean = false,
    onCheckUpdate: () -> Unit = {}
) {
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (jiashu) {
                PageHeader { PageTitleBlock("我的") }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    // 我是谁：56dp 方角头像 + 姓名行（发丝线分隔）
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .then(
                                if (self != null)
                                    Modifier.clickable(role = Role.Button) {
                                        onOpenPerson(self.id)
                                    }
                                else Modifier
                            )
                            .padding(vertical = 16.dp)
                    ) {
                        PersonAvatar(
                            self?.avatarPath, self?.name ?: "我", 56.dp,
                            ring = io.github.xiaohaoz1.jiarenxia.ui.theme
                                .LocalJrxColors.current.seal,
                            shape = RoundedCornerShape(4.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                self?.name ?: "我",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "查看我的资料",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 「守护家人侠」推荐卡：个人资料之后、备份块之前；
                    // 「不再显示」后 guardianPromoDismissed 置位、整卡不渲染
                    if (!guardianPromoDismissed) {
                        GuardianPromoCard(
                            onOpen = onOpenGuardian,
                            onDismiss = onGuardianPromoDismiss,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    // 备份块：主按钮只有一种——墨青实心小方角
                    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
                        Text("备份", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            lastBackupSubtitle(lastBackupAt) +
                                "。资料只存在这台手机里，换手机或误删时要靠备份找回。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                shape = jrxActionShape(),
                                onClick = onBackup
                            ) { Text("备份…") }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "需要设置密码",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 五个入口：发丝线行，无卡片
                    SettingsNavRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "检查更新",
                        subtitle = updateSubtitle,
                        badge = if (updateBadge) "新版" else null,
                        arrow = false,
                        onClick = onCheckUpdate
                    )
                    RowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.Storage,
                        title = "数据管理",
                        subtitle = "备份、恢复与清空",
                        onClick = onDataManage
                    )
                    RowDivider()
                    if (showCallLogSyncEntry) {
                        SettingsNavRow(
                            icon = Icons.Rounded.Sync,
                            title = "通话记录同步",
                            subtitle = "原型：从系统通话记录补记联系",
                            onClick = onCallLogSync
                        )
                        RowDivider()
                    }
                    SettingsNavRow(
                        icon = Icons.Rounded.TextFields,
                        title = "外观与字号",
                        subtitle = appearanceSummary(themeMode, themeStyle, fontScaleFactor),
                        onClick = onAppearance
                    )
                    RowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.GridView,
                        title = "功能介绍与管理",
                        subtitle = "认识各项功能",
                        onClick = onModules
                    )
                    RowDivider()
                    SettingsNavRow(
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        title = "帮助与关于",
                        subtitle = "隐私说明 · 新手引导 · 问题反馈",
                        onClick = onAbout
                    )
                    // 演示版：四个二级入口之后加「重置演示数据」（与入口同行组件）
                    if (demoName != null) {
                        RowDivider()
                        SettingsNavRow(
                            icon = Icons.Rounded.RestartAlt,
                            title = "重置演示数据",
                            subtitle = "恢复成刚装好时的${demoName}家；重拍前两部手机都点一下",
                            arrow = false,
                            onClick = onDemoResetRequest
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // 落款：朱砂「侠」印 + 隐私声明
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = androidx.compose.foundation
                            .layout.Arrangement.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp)
                    ) {
                        SealMark("侠")
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "资料只留在你的手机里",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                }
            } else {
            PageHeader {
                io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageTitle("我的")
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                // 我是谁
                JrxCard(Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                            .then(
                                if (self != null)
                                    Modifier.clickable(role = Role.Button) {
                                        onOpenPerson(self.id)
                                    }
                                else Modifier
                            )
                    ) {
                        PersonAvatar(
                            self?.avatarPath, self?.name ?: "我", 44.dp,
                            ring = io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxColors.current.seal
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                self?.name ?: "我",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "查看我的资料",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // 「守护家人侠」推荐卡：个人资料之后、备份卡之前
                if (!guardianPromoDismissed) {
                    Spacer(Modifier.height(10.dp))
                    GuardianPromoCard(
                        onOpen = onOpenGuardian,
                        onDismiss = onGuardianPromoDismiss
                    )
                }

                // 备份状态：资料只在本机，这是最该被看见的一条
                Spacer(Modifier.height(10.dp))
                JrxCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Folder, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("家庭资料备份", style = MaterialTheme.typography.titleSmall)
                            Text(
                                lastBackupSubtitle(lastBackupAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        // 文案带省略号：点下去还要设密码、选保存位置，不是一键完成
                        OutlinedButton(shape = jrxActionShape(), onClick = onBackup) { Text("备份…") }
                    }
                }

                // 四类设置入口
                SettingsGroup {
                    SettingsNavRow(
                        icon = Icons.Rounded.Storage,
                        title = "数据管理",
                        subtitle = "备份、恢复与清空",
                        onClick = onDataManage
                    )
                    RowDivider()
                    if (showCallLogSyncEntry) {
                        SettingsNavRow(
                            icon = Icons.Rounded.Sync,
                            title = "通话记录同步",
                            subtitle = "原型：从系统通话记录补记联系",
                            onClick = onCallLogSync
                        )
                        RowDivider()
                    }
                    SettingsNavRow(
                        icon = Icons.Rounded.TextFields,
                        title = "外观与字号",
                        value = appearanceSummary(themeMode, themeStyle, fontScaleFactor),
                        onClick = onAppearance
                    )
                    RowDivider()
                    SettingsNavRow(
                        icon = Icons.Rounded.GridView,
                        title = "功能介绍与管理",
                        subtitle = "认识各项功能",
                        onClick = onModules
                    )
                    RowDivider()
                    SettingsNavRow(
                        icon = Icons.AutoMirrored.Rounded.HelpOutline,
                        title = "帮助与关于",
                        subtitle = "隐私说明 · 新手引导 · 问题反馈",
                        onClick = onAbout
                    )
                }

                // 演示版：四个二级入口之后加「重置演示数据」组
                if (demoName != null) {
                    Spacer(Modifier.height(10.dp))
                    SettingsGroup {
                        SettingsNavRow(
                            icon = Icons.Rounded.RestartAlt,
                            title = "重置演示数据",
                            subtitle = "恢复成刚装好时的${demoName}家；重拍前两部手机都点一下",
                            arrow = false,
                            onClick = onDemoResetRequest
                        )
                    }
                }

                // 检查更新：原地动作行（不跳子页，不画「>」），新版角标直接落在它身上
                Spacer(Modifier.height(10.dp))
                JrxCard(Modifier.fillMaxWidth()) {
                    SettingsNavRow(
                        icon = Icons.Rounded.SystemUpdate,
                        title = "检查更新",
                        subtitle = updateSubtitle,
                        badge = if (updateBadge) "新版" else null,
                        arrow = false,
                        onClick = onCheckUpdate
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    "资料只留在你的手机里 · 默认不联网、不上传",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(20.dp))
            }
            }
        }
    }
}

/**
 * 「我的」页「守护家人侠」推荐卡（FAMILY_AFFAIRS 26 第 7 批）：
 * primaryContainer 底色的醒目卡；「去看看」打开官网单品页，
 * 「不再显示」写本机设置后整卡消失（不进备份）。
 */
@Composable
private fun GuardianPromoCard(
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    JrxCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer
    ) {
        Text(
            "给爸妈的手机装上「守护家人侠」",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "锁屏后太久没人用，先大声响铃请 TA 确认；还是没人应答，" +
                "就给紧急联系人群发短信，再按顺序打过去。家人侠的姐妹应用，免费。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Spacer(Modifier.height(10.dp))
        Row {
            FilledTonalButton(onClick = onOpen) { Text("去看看") }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onDismiss) { Text("不再显示") }
        }
    }
}

/** 「外观与字号」行尾摘要，如「家书 · 跟随系统 · 标准」「经典 · 深色 · 字号 115%」。 */
private fun appearanceSummary(
    mode: ThemeMode,
    style: io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle,
    factor: Float
): String {
    val s = when (style) {
        io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle.JIASHU -> "家书"
        io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle.CLASSIC -> "经典"
    }
    val m = when (mode) {
        ThemeMode.LIGHT -> "浅色"
        ThemeMode.DARK -> "深色"
        ThemeMode.SYSTEM -> "跟随系统"
    }
    val l = if (factor == 1.0f) "标准"
        else "字号 " + kotlin.math.round(factor * 100).toInt() + "%"
    return s + " · " + m + " · " + l
}

/** 一张分组卡片（测试工具等老卡片仍在用）。 */
@Composable
internal fun MineCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    JrxCard(Modifier.fillMaxWidth().padding(vertical = 6.dp), content = content)
}

/** 卡片首行：40dp 图标圆 + 标题 + 可选尾部。 */
@Composable
internal fun CardRow(
    icon: ImageVector,
    title: String,
    onClick: (() -> Unit)? = null,
    /** 提供时整行可切换（Switch 语义），标签与尾部开关关联给 TalkBack。 */
    switchValue: Boolean? = null,
    onSwitch: ((Boolean) -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
            .then(
                if (switchValue != null && onSwitch != null)
                    Modifier.toggleable(
                        value = switchValue, role = Role.Switch, onValueChange = onSwitch
                    )
                else if (onClick != null) Modifier.clickable(onClick = onClick)
                else Modifier
            )
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    icon, contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            title, style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        trailing?.invoke()
    }
}
