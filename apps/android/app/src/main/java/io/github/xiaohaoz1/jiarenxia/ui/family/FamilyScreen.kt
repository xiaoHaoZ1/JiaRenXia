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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModel
import io.github.xiaohaoz1.jiarenxia.domain.FamilyHomeModelData
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOrdering
import io.github.xiaohaoz1.jiarenxia.domain.FamilyTitle
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareActionType
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareDigest
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareItem
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareTone
import io.github.xiaohaoz1.jiarenxia.domain.PersonOverview
import io.github.xiaohaoz1.jiarenxia.domain.lunar.BirthdayMath
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarFormat
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.ChipTone
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.EmptyState
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.JrxCard
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageHeader
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageTitle
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageTitleBlock
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PersonAvatar
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.SealMark
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.TitleChip
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.TopTextAction
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.ringColorOf
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxColors
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxStyle
import java.time.LocalDate
import kotlinx.coroutines.launch

/** 在世且生日在 0..days 天内时返回天数（双生日取最近的一次），否则 null。 */
private fun daysUntil(
    o: PersonOverview, today: LocalDate, days: Int,
    lunar: LunarCalendar
): Int? {
    if (o.person.livingStatus != LivingStatus.ALIVE) return null
    val d = o.birthdays.mapNotNull { BirthdayMath.daysUntil(it, today, lunar) }
        .minOrNull() ?: return null
    return if (d in 0..days) d else null
}

/**
 * 家庭页：标题页头（搜索/添加）+ 顶部并排双入口（关系图 / 共享与连接）+
 * 近期关怀（有内容才显示，默认 3 条、展开最多 6 条）+ 家人名单。
 */
@Composable
fun FamilyScreen(
    onOpenPerson: (String) -> Unit,
    onAddFamily: () -> Unit,
    onSearch: () -> Unit,
    onOpenGraph: () -> Unit,
    /** 「共享与连接」：分享家庭档案、接收家人分享、碰一碰（2026-10-09 从「我的」搬来）。 */
    onShareConnect: () -> Unit = {},
    /** 常用家人管理页入口。 */
    onManageFavorites: () -> Unit = {},
    /** 近期关怀 · 事项：打开事项编辑页。 */
    onOpenTask: (String) -> Unit = {},
    /** 近期关怀 · 全部家事：切到家事 Tab。 */
    onOpenAffairs: () -> Unit = {},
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
        onOpenGraph = onOpenGraph,
        onShareConnect = onShareConnect,
        onToggleGroup = viewModel::setGroupExpanded,
        onSetFavorite = viewModel::setFavorite,
        onShowAllCore = viewModel::showAllCore,
        onManageFavorites = onManageFavorites,
        onOpenTask = onOpenTask,
        onOpenAffairs = onOpenAffairs,
        guardIssue = guardIssue,
        onGuardian = onGuardian,
        onLogContact = viewModel::logContact,
        onLogHomeVisit = viewModel::logHomeVisit,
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
    onOpenGraph: () -> Unit,
    onDial: (String) -> Unit,
    /** 拨给家人（人、称谓/姓名、号码）：拨前记待提示，回来弹“联系上了吗”。 */
    onPersonDial: (Person, String, String) -> Unit = { _, _, n -> onDial(n) },
    /** 「共享与连接」入口。 */
    onShareConnect: () -> Unit = {},
    /** 展开/折叠某个首页分组（分组键见 FamilyHomeModel）。 */
    onToggleGroup: (String, Boolean) -> Unit = { _, _ -> },
    /** 设为/取消常用家人（personId, favorite）。 */
    onSetFavorite: (String, Boolean) -> Unit = { _, _ -> },
    /** 30 人以上家庭点击「查看全部至亲」。 */
    onShowAllCore: () -> Unit = {},
    /** 进入常用家人管理页。 */
    onManageFavorites: () -> Unit = {},
    /** 近期关怀 → 事项编辑。 */
    onOpenTask: (String) -> Unit = {},
    /** 近期关怀 → 全部家事。 */
    onOpenAffairs: () -> Unit = {},
    guardIssue: String? = null,
    onGuardian: () -> Unit = {},
    /** 近期关怀「记一次联系」保存。 */
    onLogContact: (String, Long, ContactMethod, String?) -> Unit = { _, _, _, _ -> },
    /** 近期关怀「回家看看 · 记一次」。 */
    onLogHomeVisit: (String) -> Unit = {}
) {
    val ov = st.overview
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    // ViewModel 已在后台线程算好 home；截图/测试直接构造状态时按同一纯逻辑补算一次
    val home = remember(
        st.overview, st.favoriteIds, st.groupExpandedOverrides, st.coreShowAll, st.home
    ) {
        st.home ?: st.overview?.let {
            FamilyHomeModel.build(it, st.favoriteIds, st.groupExpandedOverrides, st.coreShowAll)
        }
    }
    var careExpanded by rememberSaveable { mutableStateOf(false) }
    // 记一次联系：pid → 显示称谓（统一联系记录编辑面板）
    var contactLogTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    // 独立底色/内容色：脱离 MainShell 渲染（截图、预览）时也不失真
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. 页头（固定，不随列表滚动）
            if (jiashu) {
                // 「家书」：右上查找/添加（图标加文字）+「X家」与家字印 + 摘要 + 双线
                PageHeader(
                    contentPadding = PaddingValues(
                        start = 24.dp, end = 12.dp, top = 0.dp, bottom = 14.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TopTextAction(Icons.Rounded.Search, "查找", onSearch)
                            TopTextAction(Icons.Rounded.PersonAdd, "添加", onAddFamily)
                        }
                        PageTitleBlock(
                            title = FamilyTitle.of(ov?.self?.person?.name),
                            summary = home?.let { jiashuFamilySummary(st, it) },
                            titleTrailing = {
                                SealMark("家", size = 30.dp,
                                    modifier = Modifier.offset(y = 3.dp))
                            }
                        )
                    }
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

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("family_home_list")
            ) {
                if (ov == null) return@LazyColumn

                // 2. 顶部并排双入口：家庭关系图 / 共享与连接（等宽等高、同层级）
                if (ov.byId.size > 1) item(key = "quick_links") {
                    HomeQuickLinks(
                        jiashu = jiashu,
                        onOpenGraph = onOpenGraph,
                        onShareConnect = onShareConnect
                    )
                }

                guardIssue?.let { issue ->
                    item(key = "guard_issue") {
                        TextButton(onClick = onGuardian, modifier = Modifier.fillMaxWidth()) {
                            Text("本机守护需要检查 · $issue  ›", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                // 3. 近期关怀：有内容才显示（含分隔线），默认 3 条、展开最多 6 条
                if (st.careItems.isNotEmpty()) {
                    item(key = "care_section") {
                        HomeCareSection(
                            items = st.careItems,
                            jiashu = jiashu,
                            expanded = careExpanded,
                            onToggleExpand = { careExpanded = !careExpanded },
                            onOpenAffairs = onOpenAffairs,
                            onRow = { item ->
                                performCareAction(
                                    item = item,
                                    type = item.rowType,
                                    target = item.rowTarget,
                                    st = st,
                                    onPersonDial = onPersonDial,
                                    onOpenPerson = onOpenPerson,
                                    onOpenTask = onOpenTask,
                                    onLogHomeVisit = onLogHomeVisit,
                                    setContactLogTarget = { contactLogTarget = it }
                                )
                            },
                            onAction = { item ->
                                performCareAction(
                                    item = item,
                                    type = item.actionType,
                                    target = item.actionTarget,
                                    st = st,
                                    onPersonDial = onPersonDial,
                                    onOpenPerson = onOpenPerson,
                                    onOpenTask = onOpenTask,
                                    onLogHomeVisit = onLogHomeVisit,
                                    setContactLogTarget = { contactLogTarget = it }
                                )
                            }
                        )
                    }
                }

                // 仅自己时：空状态（保留本人的关怀）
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
                        if (jiashu) {
                            items(h.favorites, key = { "person:" + it.person.id }) { o ->
                                JiashuKinRow(
                                    o = o,
                                    contactDays = st.contactOverdue[o.person.id],
                                    pregnancy = st.pregnancyByPerson[o.person.id],
                                    today = st.today,
                                    lunar = lunar,
                                    onClick = { onOpenPerson(o.person.id) },
                                    pinned = true,
                                    onLongClick = { onSetFavorite(o.person.id, false) }
                                )
                            }
                        } else {
                            item(key = "favorites_card") {
                                ClassicMemberGridCard(
                                    members = h.favorites,
                                    ov = ov,
                                    st = st,
                                    lunar = lunar,
                                    pinned = true,
                                    onOpenPerson = onOpenPerson,
                                    onSetFavorite = onSetFavorite
                                )
                            }
                        }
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
                    if (coreExpanded) {
                        if (jiashu) {
                            items(h.visibleCore, key = { "person:" + it.person.id }) { o ->
                                JiashuKinRow(
                                    o = o,
                                    contactDays = st.contactOverdue[o.person.id],
                                    pregnancy = st.pregnancyByPerson[o.person.id],
                                    today = st.today,
                                    lunar = lunar,
                                    onClick = { onOpenPerson(o.person.id) },
                                    onLongClick = { onSetFavorite(o.person.id, true) }
                                )
                            }
                            if (h.canShowAllCore) {
                                item(key = "core:showAll") {
                                    ShowAllCoreRow(
                                        jiashu = true,
                                        total = h.coreTotal,
                                        onClick = onShowAllCore
                                    )
                                }
                            }
                        } else {
                            item(key = "core_card") {
                                ClassicCoreCard(
                                    members = h.visibleCore,
                                    ov = ov,
                                    st = st,
                                    lunar = lunar,
                                    onOpenPerson = onOpenPerson,
                                    onSetFavorite = onSetFavorite
                                )
                            }
                            if (h.canShowAllCore) {
                                item(key = "core:showAll") {
                                    ShowAllCoreRow(
                                        jiashu = false,
                                        total = h.coreTotal,
                                        onClick = onShowAllCore
                                    )
                                }
                            }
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
                        if (jiashu) {
                            items(group.members, key = { "person:" + it.person.id }) { o ->
                                JiashuKinRow(
                                    o = o,
                                    contactDays = st.contactOverdue[o.person.id],
                                    pregnancy = st.pregnancyByPerson[o.person.id],
                                    today = st.today,
                                    lunar = lunar,
                                    onClick = { onOpenPerson(o.person.id) },
                                    onLongClick = { onSetFavorite(o.person.id, true) }
                                )
                            }
                        } else {
                            items(group.members, key = { "person:" + it.person.id }) { o ->
                                MemberRow(
                                    o = o,
                                    onClick = { onOpenPerson(o.person.id) },
                                    onLongClick = { onSetFavorite(o.person.id, true) },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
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
                                    deceased = true
                                )
                            }
                            if (groupExpanded) {
                                if (jiashu) {
                                    items(
                                        group.members,
                                        key = { "deceased:" + it.person.id }
                                    ) { o ->
                                        JiashuKinRow(
                                            o = o,
                                            contactDays = st.contactOverdue[o.person.id],
                                            pregnancy = st.pregnancyByPerson[o.person.id],
                                            today = st.today,
                                            lunar = lunar,
                                            onClick = { onOpenPerson(o.person.id) },
                                            showDeceasedStatus = false
                                        )
                                    }
                                } else {
                                    items(
                                        group.members,
                                        key = { "deceased:" + it.person.id }
                                    ) { o ->
                                        MemberRow(
                                            o = o,
                                            onClick = { onOpenPerson(o.person.id) },
                                            modifier = Modifier.padding(horizontal = 16.dp)
                                        )
                                    }
                                }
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

    // 记一次联系面板：与人物详情、家事页共用同一套联系记录编辑组件
    contactLogTarget?.let { (pid, label) ->
        io.github.xiaohaoz1.jiarenxia.ui.contact.ContactLogEditorDialog(
            personLabel = label,
            onSave = { at, method, note ->
                onLogContact(pid, at, method, note)
                contactLogTarget = null
            },
            onDismiss = { contactLogTarget = null }
        )
    }
}

/** 近期关怀动作分派（只读现有回调，不在这里写业务规则）。 */
private fun performCareAction(
    item: HomeCareItem,
    type: HomeCareActionType,
    target: String?,
    st: FamilyUiState,
    onPersonDial: (Person, String, String) -> Unit,
    onOpenPerson: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onLogHomeVisit: (String) -> Unit,
    setContactLogTarget: (Pair<String, String>) -> Unit
) {
    when (type) {
        HomeCareActionType.DIAL -> {
            val pid = target ?: item.personId ?: return
            val person = st.overview?.byId?.get(pid)?.person ?: return
            val number = st.defaultNumbers[pid] ?: return
            onPersonDial(person, item.personLabel.ifBlank { person.name }, number)
        }
        HomeCareActionType.LOG_CONTACT -> {
            val pid = target ?: item.personId ?: return
            setContactLogTarget(pid to item.personLabel.ifBlank { "家人" })
        }
        HomeCareActionType.OPEN_PERSON -> {
            val pid = target ?: item.personId ?: return
            onOpenPerson(pid)
        }
        HomeCareActionType.OPEN_TASK -> {
            target?.let(onOpenTask)
        }
        HomeCareActionType.LOG_HOME_VISIT -> {
            target?.let(onLogHomeVisit)
        }
        HomeCareActionType.NONE -> Unit
    }
}

/** 顶部并排双入口：家庭关系图 / 共享与连接（等宽等高、线性图标 + 文字、无副标题）。 */
@Composable
private fun HomeQuickLinks(
    jiashu: Boolean,
    onOpenGraph: () -> Unit,
    onShareConnect: () -> Unit
) {
    if (jiashu) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically
            ) {
                JiashuQuickCell(
                    label = "家庭关系图",
                    icon = Icons.Outlined.AccountTree,
                    onClick = onOpenGraph,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
                Box(
                    Modifier.width(1.dp).fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                JiashuQuickCell(
                    label = "共享与连接",
                    icon = Icons.Outlined.Hub,
                    onClick = onShareConnect,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ClassicQuickTile(
                label = "家庭关系图",
                icon = Icons.Outlined.AccountTree,
                onClick = onOpenGraph,
                modifier = Modifier.weight(1f)
            )
            ClassicQuickTile(
                label = "共享与连接",
                icon = Icons.Outlined.Hub,
                onClick = onShareConnect,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun JiashuQuickCell(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {}
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ClassicQuickTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = androidx.compose.foundation.BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** 近期关怀区块：标题 + 全部家事入口 + 最多 3/6 条 + 展开/收起。 */
@Composable
private fun HomeCareSection(
    items: List<HomeCareItem>,
    jiashu: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenAffairs: () -> Unit,
    onRow: (HomeCareItem) -> Unit,
    onAction: (HomeCareItem) -> Unit
) {
    val horizontal = if (jiashu) 24.dp else 16.dp
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(start = horizontal, end = horizontal - 4.dp, top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                "近期关怀",
                style = if (jiashu) MaterialTheme.typography.titleLarge
                else MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = onOpenAffairs,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                modifier = Modifier.heightIn(min = 36.dp)
            ) {
                Text(
                    "全部家事 ›",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        val visible = if (expanded) items.take(HomeCareDigest.MAX_VISIBLE)
        else items.take(HomeCareDigest.DEFAULT_VISIBLE)
        if (jiashu) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                CareItemsColumn(
                    visible = visible,
                    itemsSize = items.size,
                    expanded = expanded,
                    jiashu = true,
                    onToggleExpand = onToggleExpand,
                    onRow = onRow,
                    onAction = onAction
                )
            }
        } else {
            JrxCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                CareItemsColumn(
                    visible = visible,
                    itemsSize = items.size,
                    expanded = expanded,
                    jiashu = false,
                    onToggleExpand = onToggleExpand,
                    onRow = onRow,
                    onAction = onAction
                )
            }
        }
    }
}

@Composable
private fun CareItemsColumn(
    visible: List<HomeCareItem>,
    itemsSize: Int,
    expanded: Boolean,
    jiashu: Boolean,
    onToggleExpand: () -> Unit,
    onRow: (HomeCareItem) -> Unit,
    onAction: (HomeCareItem) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        visible.forEachIndexed { index, item ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            HomeCareRow(
                item = item,
                jiashu = jiashu,
                lead = index == 0,
                onRow = { onRow(item) },
                onAction = { onAction(item) }
            )
        }
        if (itemsSize > HomeCareDigest.DEFAULT_VISIBLE) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clickable(role = Role.Button, onClick = onToggleExpand),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    if (expanded) "收起"
                    else "展开另外 ${itemsSize - HomeCareDigest.DEFAULT_VISIBLE} 项",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun HomeCareRow(
    item: HomeCareItem,
    jiashu: Boolean,
    lead: Boolean,
    onRow: () -> Unit,
    onAction: () -> Unit
) {
    val rowClickable = item.rowType != HomeCareActionType.NONE
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        val titleStyle = if (jiashu) {
            MaterialTheme.typography.bodyLarge.copy(
                fontSize = if (lead) 17.sp else 15.5.sp,
                lineHeight = if (lead) 25.sp else 22.sp,
                fontWeight = if (lead) FontWeight.Bold else FontWeight.Medium
            )
        } else {
            MaterialTheme.typography.bodyMedium.copy(
                fontSize = if (lead) 15.5.sp else 14.5.sp,
                lineHeight = if (lead) 23.sp else 21.sp,
                fontWeight = if (lead) FontWeight.SemiBold else FontWeight.Medium
            )
        }
        Column(
            modifier = Modifier.weight(1f)
                .then(
                    if (rowClickable) {
                        Modifier.clickable(role = Role.Button, onClick = onRow)
                    } else Modifier
                )
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = careTitleText(item),
                style = titleStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
            item.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (!item.actionLabel.isNullOrBlank() &&
            item.actionType != HomeCareActionType.NONE
        ) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(start = 8.dp, end = 0.dp),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Text(
                    item.actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = if (jiashu) TextDecoration.Underline
                    else TextDecoration.None,
                    maxLines = 1
                )
            }
        }
    }
}

/** 主句富文本：强调片段粗体 + 语义色（数字/时间/逾期天数），其余保持正文色。 */
@Composable
private fun careTitleText(item: HomeCareItem): AnnotatedString {
    val color = when (item.emphasisTone) {
        HomeCareTone.SEAL -> LocalJrxColors.current.seal
        HomeCareTone.PRIMARY -> MaterialTheme.colorScheme.primary
        HomeCareTone.TERTIARY -> MaterialTheme.colorScheme.tertiary
        HomeCareTone.NONE -> Color.Unspecified
    }
    val emphasis = item.emphasis
    return remember(item.title, emphasis, color) {
        buildAnnotatedString {
            val index = if (emphasis != null) item.title.indexOf(emphasis) else -1
            if (emphasis != null && index >= 0) {
                append(item.title.substring(0, index))
                withStyle(
                    SpanStyle(
                        color = color,
                        fontWeight = FontWeight.Bold,
                        fontSize = 1.08.em
                    )
                ) { append(emphasis) }
                append(item.title.substring(index + emphasis.length))
            } else {
                append(item.title)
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
    deceased: Boolean = false
) {
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        label = "familyGroupArrow"
    )
    val titleColor = if (deceased) MaterialTheme.colorScheme.onSurfaceVariant
    else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier.fillMaxWidth()
            .padding(top = 12.dp, bottom = 2.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).fillMaxHeight()
                .semantics(mergeDescendants = true) {
                    stateDescription = if (expanded) "已展开" else "已折叠"
                }
                .clickable(onClick = onToggle)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (jiashu) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = titleColor,
                    modifier = Modifier.semantics { heading() },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    countLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    softWrap = false
                )
            } else {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                    modifier = Modifier.semantics { heading() },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    countLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(Modifier.weight(1f))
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

/** 经典风格的家庭成员两列格卡片（核心家人/常用家人共用，保留较紧凑的经典视觉）。 */
@Composable
private fun ClassicGridCard(
    rows: List<List<PersonOverview>>,
    ov: io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview,
    st: FamilyUiState,
    lunar: LunarCalendar,
    pinned: Boolean,
    onOpenPerson: (String) -> Unit,
    onSetFavorite: (String, Boolean) -> Unit
) {
    JrxCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        rows.forEachIndexed { rowIndex, pair ->
            if (rowIndex > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Row(Modifier.height(IntrinsicSize.Min)) {
                pair.forEachIndexed { i, o ->
                    if (i > 0) {
                        Box(
                            Modifier.width(1.dp).fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                    CoreMemberCell(
                        o = o,
                        ring = ringColorOf(o, ov.byId),
                        today = st.today,
                        lunar = lunar,
                        contactDays = st.contactOverdue[o.person.id],
                        pregnancy = st.pregnancyByPerson[o.person.id],
                        onClick = { onOpenPerson(o.person.id) },
                        pinned = pinned,
                        onLongClick = {
                            onSetFavorite(o.person.id, !pinned)
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ClassicCoreCard(
    members: List<PersonOverview>,
    ov: io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview,
    st: FamilyUiState,
    lunar: LunarCalendar,
    onOpenPerson: (String) -> Unit,
    onSetFavorite: (String, Boolean) -> Unit
) {
    ClassicGridCard(
        rows = FamilyOrdering.coreRows(members),
        ov = ov, st = st, lunar = lunar, pinned = false,
        onOpenPerson = onOpenPerson, onSetFavorite = onSetFavorite
    )
}

@Composable
private fun ClassicMemberGridCard(
    members: List<PersonOverview>,
    ov: io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview,
    st: FamilyUiState,
    lunar: LunarCalendar,
    pinned: Boolean,
    onOpenPerson: (String) -> Unit,
    onSetFavorite: (String, Boolean) -> Unit
) {
    ClassicGridCard(
        rows = members.chunked(2),
        ov = ov, st = st, lunar = lunar, pinned = pinned,
        onOpenPerson = onOpenPerson, onSetFavorite = onSetFavorite
    )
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

/**
 * 核心家人紧凑行（两列之一）：32dp 头像 + 姓名/称谓 + 一条状态小字，
 * 内容块在半格内水平居中；行高由较宽一侧决定时纵向也居中。
 * 状态优先级：已故 > 今天生日 > 30 天内生日 > 孕周 > 联系逾期 > 生日日期；无生日则不显示。
 * 经典主题里 primary 与 seal 同色（生日红），孕周状态改用 tertiary 与生日区分。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CoreMemberCell(
    o: PersonOverview,
    ring: Color?,
    today: LocalDate,
    lunar: LunarCalendar,
    contactDays: Int?,
    pregnancy: io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = { menuOpen = true }
        )
    } else Modifier.clickable(onClick = onClick)
    val jrx = LocalJrxColors.current
    val deceased = o.person.livingStatus == LivingStatus.DECEASED
    val days = daysUntil(o, today, 30, lunar)
    // 最近一次生日：农历生日保留原文（“农历八月十五”），阳历亮公历日期
    val nextBirthday = o.birthdays.mapNotNull { b ->
        BirthdayMath.nextOccurrence(b, today, lunar)?.let { b to it }
    }.minByOrNull { it.second }
    val status: Pair<String, Color>? = run {
        // 未满一岁：最低优先级的“生日日期”换成宝宝月龄（同色 onSurfaceVariant）
        val babyAge = if (!deceased)
            BirthdayMath.resolveBirthDate(o.birthdays, lunar).date
                ?.let {
                    io.github.xiaohaoz1.jiarenxia.domain.baby.BabyMath
                        .ageText(it, today)
                }
        else null
        when {
            deceased -> "已故" to jrx.deceased
            days == 0 -> "今天" to jrx.seal
            days != null -> (days.toString() + " 天后") to jrx.seal
            // 孕周状态（在世且有进行中孕期；已故分支已先行返回；
            // 经典主题 primary=seal 生日红，孕周用 tertiary 区分）
            pregnancy != null ->
                io.github.xiaohaoz1.jiarenxia.domain.pregnancy.PregnancyMath
                    .familyShortText(pregnancy.dueDate, today) to
                    MaterialTheme.colorScheme.tertiary
            contactDays != null -> (contactDays.toString() + " 天未联系") to jrx.warning
            babyAge != null -> babyAge to MaterialTheme.colorScheme.onSurfaceVariant
            nextBirthday != null -> nextBirthday.let { (b, d) ->
                (LunarFormat.lunarShort(b)
                    ?: (d.monthValue.toString() + "月" + d.dayOfMonth + "日")) to
                    MaterialTheme.colorScheme.onSurfaceVariant
            }
            else -> null
        }
    }
    Box(modifier.heightIn(min = 56.dp).fillMaxHeight()) {
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight()
                .semantics(mergeDescendants = true) {}
                .then(clickModifier)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            PersonAvatar(
                o.person.avatarPath, o.person.name, 32.dp,
                ring = ring, deceased = deceased
            )
            Spacer(Modifier.width(10.dp))
            // fill=false：文字列宽随内容收缩，过长时才吃满格宽走省略号
            Column(Modifier.weight(1f, fill = false)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        o.person.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        o.displayTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (status != null) {
                    Text(
                        status.first,
                        style = MaterialTheme.typography.labelSmall,
                        color = status.second,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (onLongClick != null) {
            FavoriteToggleMenu(
                expanded = menuOpen,
                pinned = pinned,
                onDismiss = { menuOpen = false },
                onToggle = onLongClick
            )
        }
    }
}

/** 其他家人行：头像 + 姓名 + 灰色称谓 + 箭头；只记称呼的标注“待补充”。 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MemberRow(
    o: PersonOverview,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    var menuOpen by remember { mutableStateOf(false) }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = { menuOpen = true }
        )
    } else Modifier.clickable(onClick = onClick)
    Box(modifier) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .then(clickModifier).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PersonAvatar(
                o.person.avatarPath, o.person.name, 44.dp,
                deceased = o.person.livingStatus == LivingStatus.DECEASED
            )
            Spacer(Modifier.width(12.dp))
            Text(
                o.person.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                o.displayTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // 只记称呼：标注关系待补充（称呼不参与血缘推导）
            if (o.titleOnly) {
                Spacer(Modifier.width(6.dp))
                Text(
                    "待补充",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onLongClick != null) {
            FavoriteToggleMenu(
                expanded = menuOpen,
                pinned = pinned,
                onDismiss = { menuOpen = false },
                onToggle = onLongClick
            )
        }
    }
}

/**
 * 「家书」家人行：姓名 17sp/500 + 称谓细框 + 右侧状态，行间发丝线、不放头像。
 * 状态优先级：已故 → 今天 → N 天后 → 孕周 → N 天未联系 → 生日日期；
 * 生日相关朱砂粗体，未联系墨青粗体，孕周主色，已故整行淡色。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun JiashuKinRow(
    o: PersonOverview,
    contactDays: Int?,
    pregnancy: io.github.xiaohaoz1.jiarenxia.core.model.Pregnancy? = null,
    today: LocalDate,
    lunar: LunarCalendar,
    onClick: () -> Unit,
    pinned: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    /** 在「故去的家人」分组里不再逐行重复“已故”状态。 */
    showDeceasedStatus: Boolean = true
) {
    var menuOpen by remember { mutableStateOf(false) }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = { menuOpen = true }
        )
    } else Modifier.clickable(onClick = onClick)
    val jrx = LocalJrxColors.current
    val deceased = o.person.livingStatus == LivingStatus.DECEASED
    val days = daysUntil(o, today, 30, lunar)
    val nextBirthday = o.birthdays.mapNotNull { b ->
        BirthdayMath.nextOccurrence(b, today, lunar)?.let { b to it }
    }.minByOrNull { it.second }
    val status: Pair<String, Color>? = run {
        // 未满一岁：最低优先级的“生日日期”换成宝宝月龄（同色 onSurfaceVariant）
        val babyAge = if (!deceased)
            BirthdayMath.resolveBirthDate(o.birthdays, lunar).date
                ?.let {
                    io.github.xiaohaoz1.jiarenxia.domain.baby.BabyMath
                        .ageText(it, today)
                }
        else null
        when {
            deceased -> if (showDeceasedStatus) "已故" to jrx.deceased else null
            days == 0 -> "今天" to jrx.seal
            days != null -> (days.toString() + " 天后") to jrx.seal
            // 孕周状态（在世且有进行中孕期；已故分支已先行返回）
            pregnancy != null ->
                io.github.xiaohaoz1.jiarenxia.domain.pregnancy.PregnancyMath
                    .familyShortText(pregnancy.dueDate, today) to
                    MaterialTheme.colorScheme.primary
            contactDays != null -> (contactDays.toString() + " 天未联系") to
                MaterialTheme.colorScheme.primary
            babyAge != null -> babyAge to MaterialTheme.colorScheme.onSurfaceVariant
            nextBirthday != null -> nextBirthday.let { (b, d) ->
                (LunarFormat.lunarShort(b)
                    ?: (d.monthValue.toString() + "月" + d.dayOfMonth + "日")) to
                    MaterialTheme.colorScheme.onSurfaceVariant
            }
            else -> null
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Box {
            Row(
                Modifier.fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .then(clickModifier)
                    .padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    o.person.name,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (deceased) jrx.deceased
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (o.displayTitle.isNotEmpty()) {
                    Spacer(Modifier.width(10.dp))
                    TitleChip(
                        o.displayTitle,
                        tone = if (deceased) ChipTone.MUTED else ChipTone.CORE
                    )
                }
                if (o.titleOnly) {
                    Spacer(Modifier.width(6.dp))
                    TitleChip("待补充", tone = ChipTone.MUTED)
                }
                Spacer(Modifier.weight(1f))
                if (status != null) {
                    Text(
                        status.first,
                        fontSize = 13.sp,
                        fontWeight = if (days != null || (contactDays != null && !deceased)) {
                            FontWeight.Bold
                        } else FontWeight.Normal,
                        color = status.second,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            if (onLongClick != null) {
                FavoriteToggleMenu(
                    expanded = menuOpen,
                    pinned = pinned,
                    onDismiss = { menuOpen = false },
                    onToggle = onLongClick
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
