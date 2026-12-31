package io.github.xiaohaoz1.jiarenxia.ui.family

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModel
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModelData
import io.github.xiaohaoz1.jiarenxia.domain.FamilyTitle
import io.github.xiaohaoz1.jiarenxia.domain.PersonOverview
import io.github.xiaohaoz1.jiarenxia.domain.lunar.BirthdayMath
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarFormat
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DoubleRule
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.EmptyState
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.JrxCard
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageHeader
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageTitle
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PersonAvatar
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.SealMark
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.TopTextAction
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.ringColorOf
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxColors
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxStyle
import kotlinx.coroutines.launch

/**
 * 家庭页：标题页头（搜索/添加）+ 分组名单。
 * 关系图与共享统一从工具页进入，首页只展示家人资料和拨号入口。
 */
@Composable
fun FamilyScreen(
    onOpenPerson: (String) -> Unit,
    onAddFamily: () -> Unit,
    onSearch: () -> Unit,
    /** 常用家人管理页入口。 */
    onManageFavorites: () -> Unit = {},
    onGuardian: () -> Unit = {},
    viewModel: FamilyViewModel = hiltViewModel()
) {
    val st by viewModel.ui.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val guardStore = io.github.xiaohaoz1.jiarenxia.guardian.sys.ServiceLocator.store
    val guardConfig by guardStore.configFlow.collectAsStateWithLifecycle()
    val pass by androidx.compose.runtime.remember(guardStore) {
        guardStore.stateFlow.map { it.qualifiedPass to it.lastDrillResult }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    var guardIssue by remember { mutableStateOf<String?>(null) }
    androidx.lifecycle.compose.LifecycleResumeEffect(guardConfig, pass) {
        guardIssue = if (guardConfig.enabled) {
            io.github.xiaohaoz1.jiarenxia.guardian.sys.Permissions.anomalyReasons(context).firstOrNull()
        } else null
        onPauseOrDispose { }
    }
    val scope = rememberCoroutineScope()
    val message by viewModel.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeMessage()
        }
    }
    // 拨号前「打给…之前」待确认（该人有要问的事时先弹框）
    var preCall by remember {
        mutableStateOf<io.github.xiaohaoz1.jiarenxia.ui.common
            .PreCallRequest?>(null)
    }
    // 打完电话回来的“联系上了吗”提示（10 分钟窗口；含要问的事划掉区）
    io.github.xiaohaoz1.jiarenxia.ui.common.PostCallPromptEffect(
        viewModel.postCall, viewModel::logCallContact)

    FamilyContent(
        st = st,
        onOpenPerson = onOpenPerson,
        onAddFamily = onAddFamily,
        onSearch = onSearch,
        onToggleGroup = viewModel::setGroupExpanded,
        onSetFavorite = viewModel::setFavorite,
        onShowAllCore = viewModel::showAllCore,
        onManageFavorites = onManageFavorites,
        guardIssue = guardIssue,
        onGuardian = onGuardian,
        lunar = viewModel.lunar,
        onDial = { number ->
            try {
                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "未找到拨号应用", Toast.LENGTH_SHORT).show()
            }
        },
        onPersonDial = { person, label, number ->
            scope.launch {
                val req = io.github.xiaohaoz1.jiarenxia.ui.common
                    .preCallRequest(
                        questionsFor = viewModel::callQuestionsFor,
                        personId = person.id, label = label
                    ) { once ->
                        viewModel.onDialMade(person, label, once)
                        try {
                            context.startActivity(Intent(Intent.ACTION_DIAL,
                                Uri.parse("tel:" + number)))
                        } catch (e: ActivityNotFoundException) {
                            Toast.makeText(context, "未找到拨号应用",
                                Toast.LENGTH_SHORT).show()
                        }
                    }
                if (req != null) preCall = req
            }
        }
    )

    // 拨号前「打给…之前」：有要问的事时先确认再拨
    preCall?.let { req ->
        io.github.xiaohaoz1.jiarenxia.ui.common.PreCallQuestionsDialog(
            request = req, onDismiss = { preCall = null })
    }
}

/**
 * 家庭页无状态主体。问候语与日期都来自 state，测试可注入固定时间。
 */
@Composable
fun FamilyContent(
    st: FamilyUiState,
    lunar: io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar,
    onOpenPerson: (String) -> Unit,
    onAddFamily: () -> Unit,
    onSearch: () -> Unit,
    onDial: (String) -> Unit,
    /** 拨给家人（人、称谓/姓名、号码）：拨前记待提示，回来弹“联系上了吗”。 */
    onPersonDial: (Person, String, String) -> Unit = { _, _, n -> onDial(n) },
    /** 展开/折叠某个首页分组（分组键见 FamilyHomeModel）。 */
    onToggleGroup: (String, Boolean) -> Unit = { _, _ -> },
    /** 设为/取消常用家人（personId, favorite）。 */
    onSetFavorite: (String, Boolean) -> Unit = { _, _ -> },
    /** 30 人以上家庭点击「查看全部至亲」。 */
    onShowAllCore: () -> Unit = {},
    /** 进入常用家人管理页。 */
    onManageFavorites: () -> Unit = {},
    guardIssue: String? = null,
    onGuardian: () -> Unit = {},
) {
    val ov = st.overview
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    val largeFont = LocalDensity.current.fontScale > 1.15f
    // ViewModel 已在后台线程算好 home；截图/测试直接构造状态时按同一纯逻辑补算一次
    val home = remember(
        st.overview, st.favoriteIds, st.groupExpandedOverrides, st.coreShowAll, st.home
    ) {
        st.home ?: st.overview?.let {
            FamilyHomeModel.build(it, st.favoriteIds, st.groupExpandedOverrides, st.coreShowAll)
        }
    }

    // 独立底色/内容色：脱离 MainShell 渲染（截图、预览）时也不失真
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. 页头（固定，不随列表滚动）
            if (jiashu) {
                // 「家书」：原版查找/添加 + 可点击的带边界封面卡片（「X家」与家字印 + 摘要）+ 双线
                Column(
                    Modifier.fillMaxWidth()
                        .background(LocalJrxColors.current.pageHeaderBackground)
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TopTextAction(Icons.Rounded.Search, "查找", onSearch)
                        TopTextAction(Icons.Rounded.PersonAdd, "添加", onAddFamily)
                    }
                    FamilyCoverCard(
                        Modifier.padding(
                            start = 20.dp, end = 20.dp, top = 2.dp, bottom = 12.dp
                        )
                    ) {
                        Column(
                            Modifier.align(Alignment.CenterStart)
                                .padding(horizontal = 18.dp, vertical = 12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PageTitle(FamilyTitle.of(ov?.self?.person?.name))
                                Spacer(Modifier.width(10.dp))
                                SealMark("家", size = 30.dp,
                                    modifier = Modifier.offset(y = 3.dp))
                            }
                            home?.let {
                                Text(
                                    jiashuFamilySummary(st, it),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        }
                    }
                    DoubleRule(Modifier.padding(horizontal = 24.dp))
                    Spacer(Modifier.height(14.dp))
                }
            } else {
                // 「经典」：标题 + 摘要 + 右上文字动作（与家书共享同一信息架构）
                PageHeader {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TopTextAction(Icons.Rounded.Search, "查找", onSearch)
                            TopTextAction(Icons.Rounded.PersonAdd, "添加", onAddFamily)
                        }
                        PageTitle("家庭")
                        if (home != null) {
                            Text(
                                familySummaryBase(home),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }

            val member: @Composable (PersonOverview, Boolean) -> Unit = { person, pinned ->
                val id = person.person.id
                DirectoryRow(
                    person, st, lunar, pinned, jiashu,
                    onClick = { onOpenPerson(id) },
                    onPin = { onSetFavorite(id, !pinned) },
                    onPhone = { number ->
                        onPersonDial(person.person, person.displayTitle.ifBlank { person.person.name }, number)
                    }
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("family_home_list")
            ) {
                if (ov == null) return@LazyColumn

                // 2. 本机守护只展示异常，保持独立入口。
                guardIssue?.let { issue ->
                    item(key = "guard_issue") {
                        TextButton(onClick = onGuardian, modifier = Modifier.fillMaxWidth()) {
                            Text("本机守护需要检查 · $issue  ›", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                if (ov.byId.size == 1) {
                    item(key = "empty") {
                        EmptyState(
                            title = "从父母开始，记录你的家人",
                            message = "家人侠会帮你记住他们的生日、电话和称呼",
                            actionLabel = "添加家人",
                            onAction = onAddFamily
                        )
                    }
                    return@LazyColumn
                }
                val h = home ?: return@LazyColumn

                // 4. 常用家人（置顶后才显示）
                if (h.favorites.isNotEmpty()) {
                    val favExpanded = h.isExpanded(FamilyHomeModel.KEY_FAVORITES)
                    item(key = "header:" + FamilyHomeModel.KEY_FAVORITES) {
                        GroupHeader(
                            title = "常用家人",
                            countLabel = "${h.favorites.size} 位",
                            expanded = favExpanded,
                            onToggle = {
                                onToggleGroup(
                                    FamilyHomeModel.KEY_FAVORITES, !favExpanded)
                            },
                            actionLabel = "管理",
                            onAction = onManageFavorites,
                            modifier = Modifier.padding(horizontal = if (jiashu) 24.dp else 16.dp)
                        )
                    }
                    if (favExpanded) {
                        items(h.favorites, key = { "person:" + it.person.id }) { member(it, true) }
                    }
                }

                // 5. 至亲（核心家人）
                if (h.core.isNotEmpty()) {
                    val coreExpanded = h.isExpanded(FamilyHomeModel.KEY_CORE)
                    item(key = "header:" + FamilyHomeModel.KEY_CORE) {
                        GroupHeader(
                            title = "至亲",
                            countLabel = "${h.coreTotal} 位",
                            expanded = coreExpanded,
                            onToggle = { onToggleGroup(FamilyHomeModel.KEY_CORE, !coreExpanded) },
                            modifier = Modifier.padding(horizontal = if (jiashu) 24.dp else 16.dp)
                        )
                    }
                    if (coreExpanded && h.visibleCore.isNotEmpty()) {
                        if (largeFont) {
                            items(h.visibleCore, key = { "person:" + it.person.id }) { member(it, false) }
                        } else {
                            item(key = "core_card") {
                                val horizontal = if (jiashu) 24.dp else 16.dp
                                JrxCard(
                                    Modifier.fillMaxWidth().padding(
                                        start = horizontal, end = horizontal, top = 2.dp, bottom = 4.dp
                                    )
                                ) {
                                    h.visibleCore.chunked(2).forEachIndexed { rowIndex, pair ->
                                        if (rowIndex > 0) {
                                            HorizontalDivider(
                                                color = MaterialTheme.colorScheme.outlineVariant
                                            )
                                        }
                                        Row(
                                            Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                                        ) {
                                            pair.forEachIndexed { index, person ->
                                                if (index > 0) {
                                                    Box(
                                                        Modifier.width(1.dp).fillMaxHeight()
                                                            .background(
                                                                MaterialTheme.colorScheme.outlineVariant
                                                            )
                                                    )
                                                }
                                                val id = person.person.id
                                                CoreMemberCell(
                                                    o = person,
                                                    st = st,
                                                    lunar = lunar,
                                                    jiashu = jiashu,
                                                    onOpenPerson = { onOpenPerson(id) },
                                                    onPin = { onSetFavorite(id, true) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                        if (h.canShowAllCore) item(key = "core:showAll") {
                            ShowAllCoreRow(jiashu, h.coreTotal, onShowAllCore)
                        }
                    }
                }

                // 6. 其他家人分组（沿用 FamilyGrouping，全部支持折叠）
                h.otherGroups.forEach { group ->
                    val expanded = h.isExpanded(group.key)
                    item(key = "header:" + group.key) {
                        GroupHeader(
                            title = group.title,
                            countLabel = "${group.members.size} 位",
                            expanded = expanded,
                            onToggle = { onToggleGroup(group.key, !expanded) },
                            modifier = Modifier.padding(horizontal = if (jiashu) 24.dp else 16.dp)
                        )
                    }
                    if (expanded) {
                        items(group.members, key = { "person:" + it.person.id }) { member(it, false) }
                    }
                }

                // 没有置顶时也保留可发现的常用家人管理入口（不靠长按）
                if (h.favorites.isEmpty() && h.livingNonSelfCount > 0) {
                    item(key = "manage_entry") {
                        ManageFavoritesEntry(jiashu = jiashu, onClick = onManageFavorites)
                    }
                }

                // 7. 故去的家人（默认收起，统一放在底部）
                if (h.deceasedTotal > 0) {
                    val decExpanded = h.isExpanded(FamilyHomeModel.KEY_DECEASED)
                    item(key = "header:" + FamilyHomeModel.KEY_DECEASED) {
                        GroupHeader(
                            title = "故去的家人",
                            countLabel = "${h.deceasedTotal} 位",
                            expanded = decExpanded,
                            onToggle = {
                                onToggleGroup(FamilyHomeModel.KEY_DECEASED, !decExpanded)
                            },
                            modifier = Modifier.padding(horizontal = if (jiashu) 24.dp else 16.dp),
                            deceased = true
                        )
                    }
                    if (decExpanded) {
                        h.deceasedGroups.forEach { group ->
                            val groupExpanded = h.isExpanded(group.key)
                            item(key = "header:" + group.key) {
                                GroupHeader(
                                    title = group.title,
                                    countLabel = "${group.members.size} 位",
                                    expanded = groupExpanded,
                                    onToggle = { onToggleGroup(group.key, !groupExpanded) },
                                    modifier = Modifier.padding(
                                        horizontal = if (jiashu) 24.dp else 16.dp),
                                    deceased = true,
                                    nested = true
                                )
                            }
                            if (groupExpanded) {
                                items(group.members, key = { "deceased:" + it.person.id }) { member(it, false) }
                            }
                        }
                    }
                }

                // 底部留白
                item(key = "bottom_space") {
                    Spacer(Modifier.navigationBarsPadding().height(24.dp))
                }
            }
        }
    }

}

/** 家庭人数摘要：有已故家人时写「共 N 位家人 · 健在 M 位」，否则只写「N 位家人」。 */
private fun familySummaryBase(home: FamilyHomeModelData): String {
    val c = home.counts
    return if (c.deceased > 0) "共 ${c.total} 位家人 · 健在 ${c.alive} 位"
    else "${c.total} 位家人"
}

/** 「家书」摘要：人数摘要；在世者覆盖 ≥3 代时再写「N 代同堂」。 */
private fun jiashuFamilySummary(st: FamilyUiState, home: FamilyHomeModelData): String {
    val base = familySummaryBase(home)
    return if (st.generationCount >= 3) "$base · ${st.generationCount}代同堂"
    else base
}

/**
 * 可折叠分组标题：标题 + 人数 + 箭头（轻量旋转动画），整行可点击；
 * 可选右侧动作（「常用家人」的「管理」）。已故分组使用更克制的次要字色。
 */
@Composable
private fun GroupHeader(
    title: String,
    countLabel: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    deceased: Boolean = false,
    nested: Boolean = false
) {
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        label = "familyGroupArrow"
    )
    val titleColor = if (deceased) MaterialTheme.colorScheme.onSurfaceVariant
    else MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier.fillMaxWidth()
            .padding(top = if (nested) 4.dp else 16.dp, bottom = if (nested) 0.dp else 4.dp)
            .background(
                if (nested) Color.Transparent
                else if (deceased) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.primary.copy(alpha = if (jiashu) 0.09f else 0.075f),
                RoundedCornerShape(if (jiashu) 4.dp else 12.dp)
            )
            .padding(horizontal = 12.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) {
                    stateDescription = if (expanded) "已展开" else "已折叠"
                }
                .clickable(onClick = onToggle)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title, style = if (nested) MaterialTheme.typography.labelLarge
                        else MaterialTheme.typography.titleMedium,
                    color = titleColor, fontWeight = if (nested) FontWeight.Medium else FontWeight.Bold,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Text(countLabel, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = if (deceased) MaterialTheme.colorScheme.outline
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).rotate(rotation)
            )
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** 大家庭至亲预览后的「查看全部至亲（N）」行。 */
@Composable
private fun ShowAllCoreRow(
    jiashu: Boolean,
    total: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val horizontal = if (jiashu) 24.dp else 16.dp
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .clickable(onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = horizontal, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "查看全部至亲（$total）",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.weight(1f))
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        if (jiashu) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

/** 没有置顶时的常用家人管理入口：不依赖长按也能发现并进入管理页。 */
@Composable
private fun ManageFavoritesEntry(jiashu: Boolean, onClick: () -> Unit) {
    if (jiashu) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .clickable(onClick = onClick)
                    .padding(horizontal = 24.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Star, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "管理常用家人",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "置顶常联系的家人，首页优先显示",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 1.dp)
                    )
                }
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(
                Modifier.padding(horizontal = 24.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    } else {
        JrxCard(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            io.github.xiaohaoz1.jiarenxia.ui.mine.SettingsNavRow(
                icon = Icons.Rounded.Star,
                title = "管理常用家人",
                subtitle = "置顶常联系的家人，首页优先显示",
                onClick = onClick
            )
        }
    }
}

/** 长按家人行出现的常用家人操作菜单。 */
@Composable
private fun FavoriteToggleMenu(
    expanded: Boolean,
    pinned: Boolean,
    onDismiss: () -> Unit,
    onToggle: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(if (pinned) "取消常用" else "设为常用家人") },
            onClick = {
                onDismiss()
                onToggle()
            }
        )
    }
}

/** 名单副文案：已故、孕周/宝宝月龄优先，其次最近一次生日日期；只记称呼时补「待补充」。 */
private fun memberStatusText(
    o: PersonOverview,
    st: FamilyUiState,
    lunar: LunarCalendar
): String? {
    if (o.person.livingStatus == LivingStatus.DECEASED) return "已故"
    val id = o.person.id
    val age = st.pregnancyByPerson[id]?.let {
        io.github.xiaohaoz1.jiarenxia.domain.pregnancy.PregnancyMath.familyShortText(it.dueDate, st.today)
    } ?: BirthdayMath.resolveBirthDate(o.birthdays, lunar).date?.let {
        io.github.xiaohaoz1.jiarenxia.domain.baby.BabyMath.ageText(it, st.today)
    }
    if (age != null) return age
    val next = o.birthdays.mapNotNull { b ->
        BirthdayMath.nextOccurrence(b, st.today, lunar)?.let { b to it }
    }.minByOrNull { it.second }
    val birthday = next?.let { (b, date) ->
        LunarFormat.lunarShort(b) ?: "${date.monthValue}月${date.dayOfMonth}日"
    }
    return when {
        birthday != null && o.titleOnly -> "$birthday · 待补充"
        birthday != null -> birthday
        o.titleOnly -> "待补充"
        else -> null
    }
}

private fun memberAvatarShape(jiashu: Boolean) =
    if (jiashu) RoundedCornerShape(4.dp) else CircleShape

/** 至亲两列卡片中的单格：头像 + 姓名/称谓 + 生日等资料小字。 */
@Composable
private fun CoreMemberCell(
    o: PersonOverview,
    st: FamilyUiState,
    lunar: LunarCalendar,
    jiashu: Boolean,
    onOpenPerson: () -> Unit,
    onPin: () -> Unit,
    modifier: Modifier = Modifier
) {
    val deceased = o.person.livingStatus == LivingStatus.DECEASED
    val jrx = LocalJrxColors.current
    val status = memberStatusText(o, st, lunar)
    var menu by remember { mutableStateOf(false) }
    Box(modifier.fillMaxHeight().heightIn(min = 72.dp)) {
        Row(
            modifier = Modifier.fillMaxSize()
                .then(
                    if (deceased) Modifier.clickable(onClick = onOpenPerson)
                    else Modifier.combinedClickable(
                        onClick = onOpenPerson, onLongClick = { menu = true }
                    )
                )
                .semantics(mergeDescendants = true) {}
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PersonAvatar(
                o.person.avatarPath, o.person.name, 34.dp,
                ring = ringColorOf(o, st.overview?.byId.orEmpty()),
                deceased = deceased,
                shape = memberAvatarShape(jiashu)
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        o.person.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (deceased) jrx.deceased else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (o.displayTitle.isNotBlank() && o.displayTitle != o.person.name) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            o.displayTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (status != null) {
                    Text(
                        status,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (deceased) jrx.deceased else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (!deceased) FavoriteToggleMenu(menu, false, { menu = false }, onPin)
    }
}

/** 两种主题共用名单：头像 + 姓名/称谓 + 资料小字，保留拨号与长按常用。 */
@Composable
private fun DirectoryRow(
    o: PersonOverview,
    st: FamilyUiState,
    lunar: LunarCalendar,
    pinned: Boolean,
    jiashu: Boolean,
    onClick: () -> Unit,
    onPin: () -> Unit,
    onPhone: (String) -> Unit
) {
    val deceased = o.person.livingStatus == LivingStatus.DECEASED
    val id = o.person.id
    val number = st.defaultNumbers[id]?.takeIf { !deceased && it.isNotBlank() }
    val status = memberStatusText(o, st, lunar)
    val jrx = LocalJrxColors.current
    var menu by remember { mutableStateOf(false) }
    val inset = if (jiashu) 24.dp else 16.dp
    Column(Modifier.fillMaxWidth().padding(horizontal = inset)) {
        Box {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp)
                    .then(if (deceased) Modifier.clickable(onClick = onClick)
                        else Modifier.combinedClickable(onClick = onClick, onLongClick = { menu = true }))
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PersonAvatar(
                    o.person.avatarPath, o.person.name, 40.dp,
                    ring = ringColorOf(o, st.overview?.byId.orEmpty()),
                    deceased = deceased,
                    shape = memberAvatarShape(jiashu)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            o.person.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (deceased) jrx.deceased else MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (o.displayTitle.isNotBlank() && o.displayTitle != o.person.name) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                o.displayTitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (status != null) {
                        Text(
                            status,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (deceased) jrx.deceased
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                }
                if (number != null) {
                    IconButton(onClick = { onPhone(number) }) {
                        Icon(Icons.Rounded.Call, contentDescription = "打给" + o.person.name,
                            tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }
            }
            if (!deceased) FavoriteToggleMenu(menu, pinned, { menu = false }, onPin)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }
}
