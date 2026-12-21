package io.github.xiaohaoz1.jiarenxia.ui.contactstats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.ContactMethod
import io.github.xiaohaoz1.jiarenxia.data.ContactIntervals
import io.github.xiaohaoz1.jiarenxia.domain.PersonPickItem
import io.github.xiaohaoz1.jiarenxia.ui.common.AppDialogFontScale
import io.github.xiaohaoz1.jiarenxia.ui.common.PersonPickerDialog
import io.github.xiaohaoz1.jiarenxia.ui.contact.ContactLogEditorDialog
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DialogTitle
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DoubleRule
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.JrxCard
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageHeader
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PageTitle
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.PersonAvatar
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.SectionHeader
import io.github.xiaohaoz1.jiarenxia.ui.person.SectionTitle
import io.github.xiaohaoz1.jiarenxia.ui.theme.JrxStyle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxStyle
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * 联系统计页：家事 → 更多 → 联系统计，或人物详情「查看统计 ›」进入。
 * 同一页面支持全部家人与单人两种模式，默认全部家人。
 */
@Composable
fun ContactStatsScreen(
    onBack: () -> Unit,
    viewModel: ContactStatsViewModel = hiltViewModel()
) {
    val st by viewModel.ui.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.undoNoticeFlow.collect { notice ->
            val res = snackbarHostState.showSnackbar(
                message = "已删除这条联系记录",
                actionLabel = "撤销",
                duration = SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed) {
                viewModel.undoDeleteLog(notice.deletedId)
            } else {
                viewModel.discardDeletedLog(notice.deletedId)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        ContactStatsContent(
            st = st,
            today = LocalDate.now(),
            onBack = onBack,
            onSelectPerson = viewModel::selectPerson,
            onSelectRange = viewModel::selectRange,
            onSelectSort = viewModel::selectSort,
            onLogContact = viewModel::logContact,
            onLogContactAt = viewModel::logContactAt,
            onUpdateLog = viewModel::updateLog,
            onDeleteLog = viewModel::deleteLog
        )
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
        )
    }
}

/** 联系统计页无状态主体（Roborazzi 截图直接注入合成数据）。 */
@Composable
fun ContactStatsContent(
    st: ContactStatsUiState,
    today: LocalDate,
    onBack: () -> Unit,
    onSelectPerson: (String?) -> Unit = {},
    onSelectRange: (ContactStatsRange) -> Unit = {},
    onSelectSort: (ContactStatsSort) -> Unit = {},
    onLogContact: (String, ContactMethod, String?) -> Unit = { _, _, _ -> },
    onLogContactAt: (String, Long, ContactMethod, String?) -> Unit = { pid, _, m, n ->
        onLogContact(pid, m, n)
    },
    onUpdateLog: (String, Long, ContactMethod, String?) -> Unit = { _, _, _, _ -> },
    onDeleteLog: (String) -> Unit = {}
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showPersonPicker by rememberSaveable { mutableStateOf(false) }
    var showLogPersonPicker by rememberSaveable { mutableStateOf(false) }
    var logDialogFor by rememberSaveable { mutableStateOf<String?>(null) }
    var editingLogId by rememberSaveable { mutableStateOf<String?>(null) }
    val editingLog = editingLogId?.let { id -> st.records.firstOrNull { it.id == id } }

    val pickItems = remember(st.people) {
        st.people.map { p ->
            val title = p.title?.takeIf { it.isNotBlank() }
            PersonPickItem(
                personId = p.personId,
                name = p.name,
                label = p.name + if (title != null) "（" + title + "）" else "",
                overview = p.overview
            )
        }
    }

    fun selectPersonAndTop(personId: String?) {
        onSelectPerson(personId)
        showPersonPicker = false
        scope.launch { listState.scrollToItem(0) }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(Modifier.fillMaxSize()) {
            ContactStatsHeader(onBack = onBack)
            if (st.loading) {
                Box(
                    Modifier.fillMaxSize().navigationBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    item(key = "filters") {
                        ContactStatsFilters(
                            st = st,
                            onOpenPersonPicker = { showPersonPicker = true },
                            onSelectRange = onSelectRange
                        )
                    }
                    item(key = "overview") {
                        OverviewCard(st = st, today = today)
                        if (st.overview.contactCount > 0) {
                            val who = st.selectedPerson?.displayLabel ?: "${st.overview.contactPeopleCount} 位家人"
                            val prefix = if (st.range == ContactStatsRange.ALL) "" else st.range.label + "，"
                            val total = if (st.range == ContactStatsRange.ALL) "累计" else ""
                            Text(
                                "${prefix}你和$who ${total}联系了 ${st.overview.contactCount} 次。",
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    val hasAnyHistory = if (st.isSingle) {
                        st.records.isNotEmpty()
                    } else {
                        st.people.any { it.lastContactMillis != null }
                    }
                    if (st.overview.contactCount == 0) {
                        item(key = "empty_hint") {
                            EmptyOrRangeHint(
                                st = st,
                                hasAnyHistory = hasAnyHistory,
                                onLogClick = {
                                    if (st.isSingle) {
                                        logDialogFor = st.selectedPersonId
                                    } else {
                                        showLogPersonPicker = true
                                    }
                                }
                            )
                        }
                    }
                    item(key = "trend") {
                        TrendCard(points = st.trend)
                    }
                    item(key = "methods") {
                        MethodsCard(methods = st.methods, total = st.overview.contactCount)
                    }
                    if (st.isSingle) {
                        item(key = "records_header") {
                            SectionHeader(
                                title = "全部联系记录",
                                countLabel = "共 " + st.records.size + " 条",
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        if (st.records.isNotEmpty()) {
                            items(st.records, key = { "contact-" + it.id }) { log ->
                                ContactRecordCard(
                                    log = log,
                                    onClick = { editingLogId = log.id }
                                )
                            }
                        } else {
                            item(key = "records_empty") {
                                JrxCard(
                                    Modifier.fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        "还没有联系记录，记下第一次联系后会显示在这里。",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        item(key = "family_header") {
                            SectionHeader(
                                title = "家人联系情况",
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        item(key = "family_sort") {
                            SortChips(
                                selected = st.sort,
                                onSelect = onSelectSort
                            )
                        }
                        item(key = "family_rows") {
                            if (st.familyRows.isEmpty()) {
                                GentleNoteCard("还没有可以统计的家人。")
                            } else {
                                FamilyRowsCard(
                                    rows = st.familyRows,
                                    today = today,
                                    onSelectPerson = { selectPersonAndTop(it) }
                                )
                            }
                        }
                        item(key = "long_header") {
                            SectionHeader(
                                title = "很久没联系了",
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        item(key = "long_rows") {
                            if (st.longTimeNoContact.isEmpty()) {
                                GentleNoteCard("暂时没有超过联系周期的家人。")
                            } else {
                                LongTimeNoContactCard(
                                    rows = st.longTimeNoContact,
                                    today = today,
                                    onSelectPerson = { selectPersonAndTop(it) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPersonPicker) {
        PersonPickerDialog(
            title = "选择人物",
            items = pickItems,
            selectedId = st.selectedPersonId,
            onPick = { item ->
                showPersonPicker = false
                selectPersonAndTop(item.personId)
            },
            onDismiss = { showPersonPicker = false },
            leadingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .selectable(
                            selected = st.selectedPersonId == null,
                            onClick = { selectPersonAndTop(null) }
                        )
                        .padding(vertical = 8.dp)
                ) {
                    Icon(
                        if (st.selectedPersonId == null) Icons.Rounded.CheckCircle
                        else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (st.selectedPersonId == null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("全部家人", style = MaterialTheme.typography.bodyLarge)
                }
            }
        )
    }

    if (showLogPersonPicker) {
        PersonPickerDialog(
            title = "记一次联系",
            items = pickItems.filter { it.overview?.person?.livingStatus != LivingStatus.DECEASED },
            selectedId = null,
            onPick = { item ->
                showLogPersonPicker = false
                logDialogFor = item.personId
            },
            onDismiss = { showLogPersonPicker = false }
        )
    }

    logDialogFor?.let { pid ->
        val person = st.people.firstOrNull { it.personId == pid }
            ?: st.selectedPerson?.takeIf { it.personId == pid }
        ContactLogEditorDialog(
            personLabel = person?.displayLabel ?: "家人",
            onSave = { at, method, note ->
                onLogContactAt(pid, at, method, note)
                logDialogFor = null
            },
            onDismiss = { logDialogFor = null }
        )
    }

    editingLog?.let { log ->
        val person = st.people.firstOrNull { it.personId == log.personId }
            ?: st.selectedPerson?.takeIf { it.personId == log.personId }
        ContactLogEditorDialog(
            personLabel = person?.displayLabel ?: "家人",
            initialLog = log,
            onSave = { at, method, note ->
                onUpdateLog(log.id, at, method, note)
                editingLogId = null
            },
            onDelete = {
                onDeleteLog(log.id)
                editingLogId = null
            },
            onDismiss = { editingLogId = null }
        )
    }
}

@Composable
private fun ContactStatsHeader(onBack: () -> Unit) {
    val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
    PageHeader(
        contentPadding = PaddingValues(
            start = 4.dp,
            end = 16.dp,
            top = 4.dp,
            bottom = if (jiashu) 12.dp else 4.dp
        )
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回"
                    )
                }
                if (jiashu) {
                    PageTitle("联系统计", secondary = true)
                } else {
                    Text(
                        "联系统计",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                }
            }
            if (jiashu) {
                Spacer(Modifier.height(6.dp))
                Box(Modifier.padding(horizontal = 16.dp)) { DoubleRule() }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContactStatsFilters(
    st: ContactStatsUiState,
    onOpenPersonPicker: () -> Unit,
    onSelectRange: (ContactStatsRange) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        val selectedLabel = st.selectedPerson?.displayLabel
            ?: if (st.selectedPersonId == null) "全部家人" else "已选人物"
        Surface(
            onClick = onOpenPersonPicker,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
                .semantics { contentDescription = "筛选人物：" + selectedLabel }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "人物",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    selectedLabel,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ContactStatsRange.entries.forEach { range ->
                FilterChip(
                    selected = st.range == range,
                    onClick = { onSelectRange(range) },
                    label = { Text(range.label) }
                )
            }
        }
    }
}

@Composable
private fun OverviewCard(st: ContactStatsUiState, today: LocalDate) {
    JrxCard(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        val overview = st.overview
        if (st.isSingle) {
            val selected = st.selectedPerson
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverviewCell(
                    label = "联系次数",
                    value = overview.contactCount.toString() + " 次",
                    modifier = Modifier.weight(1f)
                )
                OverviewDivider()
                OverviewCell(
                    label = "联系天数",
                    value = overview.contactDaysCount.toString() + " 天",
                    modifier = Modifier.weight(1f)
                )
                OverviewDivider()
                val lastText = selected?.lastContactMillis?.let {
                    relativeContactDay(it, today)
                } ?: "还没有"
                OverviewCell(
                    label = "最近联系",
                    value = lastText,
                    note = selected?.lastContactMethod?.label,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverviewCell(
                    label = "联系次数",
                    value = overview.contactCount.toString() + " 次",
                    modifier = Modifier.weight(1f)
                )
                OverviewDivider()
                OverviewCell(
                    label = "联系家人数",
                    value = overview.contactPeopleCount.toString() + " 人",
                    modifier = Modifier.weight(1f)
                )
                OverviewDivider()
                OverviewCell(
                    label = "联系天数",
                    value = overview.contactDaysCount.toString() + " 天",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun OverviewCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    note: String? = null
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 3
        )
        if (!note.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun OverviewDivider() {
    Box(
        Modifier.padding(horizontal = 2.dp).width(1.dp).height(40.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun EmptyOrRangeHint(
    st: ContactStatsUiState,
    hasAnyHistory: Boolean,
    onLogClick: () -> Unit
) {
    val title: String
    val message: String
    val showAction: Boolean
    if (st.isSingle) {
        val label = st.selectedPerson?.displayLabel ?: "这位家人"
        if (st.selectedPerson?.overview?.person?.livingStatus == LivingStatus.DECEASED) {
            title = "这个范围内还没有联系记录"
            message = "可以换个时间范围查看以往的记录。"
            showAction = false
        } else if (!hasAnyHistory) {
            title = "还没有联系记录"
            message = "记下和" + label + "的第一次联系，这里会慢慢出现你们的往来。"
            showAction = true
        } else {
            title = "这个范围内还没有联系记录"
            message = "可以换个时间范围看看，或者记下一次联系。"
            showAction = true
        }
    } else if (!hasAnyHistory) {
        title = "还没有联系记录"
        message = "记下第一次联系，这里会慢慢出现你和家人的往来。"
        showAction = true
    } else {
        title = "这个范围内还没有联系记录"
        message = "可以换个时间范围看看，或者从下面选一位家人记一次联系。"
        showAction = true
    }
    JrxCard(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (showAction && (st.isSingle || st.people.any { it.overview?.person?.livingStatus != LivingStatus.DECEASED })) {
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = onLogClick) { Text("记一次联系") }
            }
        }
    }
}

@Composable
private fun TrendCard(points: List<ContactMonthPoint>) {
    JrxCard(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        SectionTitle("联系趋势")
        Text(
            "最近六个月，每月联系次数（不随上方筛选范围变化）",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (points.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                contactTrendRangeText(points) + " · 按自然月统计",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Spacer(Modifier.height(10.dp))
        TrendBarChart(points)
    }
}

@Composable
private fun TrendBarChart(points: List<ContactMonthPoint>) {
    if (points.isEmpty()) {
        Text(
            "暂无趋势数据",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val maxCount = points.maxOfOrNull { it.count } ?: 0
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val chartHeight = if (maxCount <= 0) {
        64.dp + ((scale - 1f) * 26f).dp
    } else {
        140.dp + ((scale - 1f) * 32f).dp
    }
    val maxBarHeight = 110.dp
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().height(chartHeight),
            verticalAlignment = Alignment.Bottom
        ) {
            points.forEach { p ->
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        p.count.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (p.count == 0) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.Center,
                        maxLines = 2
                    )
                    Spacer(Modifier.height(4.dp))
                    val barHeight: Dp = if (maxCount <= 0 || p.count <= 0) {
                        0.dp
                    } else {
                        val raw = maxBarHeight * (p.count.toFloat() / maxCount.toFloat())
                        if (raw < 4.dp) 4.dp else raw
                    }
                    Box(
                        Modifier
                            .width(24.dp)
                            .height(barHeight)
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            points.forEach { p ->
                Text(
                    contactMonthLabel(p),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun MethodsCard(methods: List<ContactMethodStat>, total: Int) {
    JrxCard(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        SectionTitle("联系方式")
        if (methods.isEmpty()) {
            Text(
                "还没有联系方式统计",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            methods.forEachIndexed { index, item ->
                if (index > 0) Spacer(Modifier.height(12.dp))
                MethodStatRow(item = item, total = total)
            }
        }
    }
}

@Composable
private fun MethodStatRow(item: ContactMethodStat, total: Int) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                item.method.label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
                maxLines = 2
            )
            Spacer(Modifier.width(8.dp))
            Text(
                item.count.toString() + " 次",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Spacer(Modifier.width(8.dp))
            Text(
                contactPercent(item.count, total).toString() + "%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(44.dp),
                textAlign = TextAlign.End,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(6.dp))
        val fraction = when {
            total <= 0 || item.count <= 0 -> 0f
            else -> (item.count.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
        Box(
            Modifier.fillMaxWidth().height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (fraction > 0f) {
                Box(
                    Modifier.fillMaxWidth(fraction).fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SortChips(
    selected: ContactStatsSort,
    onSelect: (ContactStatsSort) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(
            "排序",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ContactStatsSort.entries.forEach { sort ->
                FilterChip(
                    selected = selected == sort,
                    onClick = { onSelect(sort) },
                    label = { Text(sort.label) }
                )
            }
        }
    }
}

@Composable
private fun FamilyRowsCard(
    rows: List<ContactPersonStats>,
    today: LocalDate,
    onSelectPerson: (String) -> Unit
) {
    JrxCard(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            FamilyRow(
                row = row,
                today = today,
                jiashu = jiashu,
                onClick = { onSelectPerson(row.personId) }
            )
        }
    }
}

@Composable
private fun FamilyRow(
    row: ContactPersonStats,
    today: LocalDate,
    jiashu: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PersonAvatar(
            row.avatarPath,
            row.name,
            40.dp,
            shape = if (jiashu) RoundedCornerShape(4.dp) else CircleShape
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                row.displayLabel,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (row.lastContactMillis != null) {
                    "最近联系：" + relativeContactDay(row.lastContactMillis, today)
                } else {
                    "还没有联系记录"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            row.contactCount.toString() + " 次",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            maxLines = 2
        )
    }
}

@Composable
private fun LongTimeNoContactCard(
    rows: List<ContactPersonStats>,
    today: LocalDate,
    onSelectPerson: (String) -> Unit
) {
    JrxCard(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        val jiashu = LocalJrxStyle.current == JrxStyle.JIASHU
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            LongTimeRow(
                row = row,
                today = today,
                jiashu = jiashu,
                onClick = { onSelectPerson(row.personId) }
            )
        }
    }
}

@Composable
private fun LongTimeRow(
    row: ContactPersonStats,
    today: LocalDate,
    jiashu: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PersonAvatar(
            row.avatarPath,
            row.name,
            40.dp,
            shape = if (jiashu) RoundedCornerShape(4.dp) else CircleShape
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                row.displayLabel,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            val period = row.planIntervalDays?.let { ContactIntervals.label(it) }
            val overdue = row.overdueDays
            val subtitle = buildString {
                if (row.lastContactMillis != null) {
                    append("最近联系：")
                    append(relativeContactDay(row.lastContactMillis, today))
                } else {
                    append("还没有联系记录")
                }
                if (period != null) {
                    append(" · 联系周期：")
                    append(period)
                }
                if (overdue != null && overdue >= 0) {
                    append(" · 已超过 ")
                    append(overdue)
                    append(" 天")
                }
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                // 刻意不使用 error/红色，避免制造心理压力
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContactRecordCard(
    log: ContactLog,
    onClick: () -> Unit
) {
    JrxCard(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    fullContactDate(log.atMillis) + " · " + log.method.label,
                    style = MaterialTheme.typography.bodyLarge
                )
                val note = log.note
                if (!note.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = "编辑这条联系记录",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GentleNoteCard(text: String) {
    JrxCard(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 记一次联系 / 编辑已有记录统一使用 ui.contact.ContactLogEditorDialog。 */
