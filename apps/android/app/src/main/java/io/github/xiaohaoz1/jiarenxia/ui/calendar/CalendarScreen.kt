package io.github.xiaohaoz1.jiarenxia.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.PregnantWoman
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.xiaohaoz1.jiarenxia.core.model.TaskCompletion
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarCategory
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarEvent
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarEventKind
import io.github.xiaohaoz1.jiarenxia.domain.calendar.CalendarFilter
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarFormat
import io.github.xiaohaoz1.jiarenxia.domain.lunar.LunarCalendar
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.DialogTitle
import io.github.xiaohaoz1.jiarenxia.ui.theme.LocalJrxColors
import io.github.xiaohaoz1.jiarenxia.reminder.TaskTemplates
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 家事页的视图切换：[时间线] / [日历]。
 * 沿用家书的文字 + 朱砂下划线语言；经典风格同样用竖线/底色区分。
 */
@Composable
fun AffairsViewSwitch(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val jrx = LocalJrxColors.current
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf("timeline" to "时间线", "calendar" to "日历").forEach { (key, label) ->
            val active = selected == key
            Column(
                modifier = Modifier
                    .clickable(role = Role.Tab) { onSelect(key) }
                    .padding(horizontal = 22.dp, vertical = 8.dp)
                    .semantics {
                        contentDescription = if (key == "timeline") "时间线视图"
                        else "日历视图"
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    label,
                    fontSize = 15.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.onBackground
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier.width(26.dp).height(2.dp)
                        .background(if (active) jrx.seal else Color.Transparent)
                )
            }
        }
    }
}

/** 家庭日历入口组件（连接 Hilt ViewModel 与弹框/导航）。 */
@Composable
fun CalendarRoute(
    onOpenPerson: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onNewTaskAt: (LocalDate) -> Unit,
    onOpenTombSettings: () -> Unit = {},
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val st by viewModel.ui.collectAsStateWithLifecycle()
    CalendarContent(
        st = st,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onToday = viewModel::goToday,
        onSelectDate = viewModel::selectDate,
        onSelectMonth = viewModel::selectMonth,
        onFilter = viewModel::setFilter,
        onPersonFilter = viewModel::setPersonFilter,
        onShowContactHistory = viewModel::setShowContactHistory,
        onClearFilters = viewModel::clearFilters,
        onOpenPerson = onOpenPerson,
        onOpenTask = onOpenTask,
        onNewTaskAt = onNewTaskAt,
        onOpenTombSettings = onOpenTombSettings
    )
}

/**
 * 家庭日历主界面（纯展示、可独立测试与截图）。
 * 日期只过滤当月已计算事件；切月才触发 ViewModel 的按月聚合。
 */
@Composable
fun CalendarContent(
    st: CalendarUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onToday: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSelectMonth: (Int, Int) -> Unit,
    onFilter: (CalendarFilter) -> Unit,
    onPersonFilter: (String?) -> Unit,
    onShowContactHistory: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onOpenPerson: (String) -> Unit = {},
    onOpenTask: (String) -> Unit = {},
    onNewTaskAt: (LocalDate) -> Unit = {},
    onOpenTombSettings: () -> Unit = {},
    lunar: LunarCalendar = remember { io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar() }
) {
    var yearMonthPickerOpen by rememberSaveable { mutableStateOf(false) }
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var snapshot by remember { mutableStateOf<TaskCompletion?>(null) }

    if (yearMonthPickerOpen) {
        CalendarYearMonthPickerDialog(
            current = st.month,
            onPick = { year, month ->
                yearMonthPickerOpen = false
                onSelectMonth(year, month)
            },
            onDismiss = { yearMonthPickerOpen = false }
        )
    }
    if (filterOpen) {
        CalendarFilterDialog(
            filter = st.filter,
            personFilter = st.personFilter,
            showContactHistory = st.showContactHistory,
            persons = st.persons,
            onFilter = onFilter,
            onPersonFilter = onPersonFilter,
            onShowContactHistory = onShowContactHistory,
            onClear = onClearFilters,
            onDismiss = { filterOpen = false }
        )
    }
    snapshot?.let { c ->
        CompletionSnapshotDialog(completion = c, onDismiss = { snapshot = null })
    }

    val density = LocalDensity.current
    val compact = density.fontScale > 1.22f
    val cellHeight = if (compact) 64.dp else 52.dp
    val month = st.calendarMonth
    val leading = month?.month?.atDay(1)?.dayOfWeek?.value?.minus(1) ?: st.month.atDay(1).dayOfWeek.value.minus(1)
    val daysInMonth = st.month.lengthOfMonth()
    val weeks = ((leading + daysInMonth + 6) / 7).coerceAtLeast(4)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        // 月份标题与切月/今天/筛选
        item(key = "calendar-header") {
            Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onPreviousMonth) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "上个月")
                    }
                    Row(
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                            .clickable { yearMonthPickerOpen = true }
                            .semantics { contentDescription = "选择年月" }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${st.month.year}年${st.month.monthValue}月",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Icon(
                            Icons.Rounded.ArrowDropDown, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = onNextMonth) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "下个月")
                    }
                    TextButton(
                        onClick = onToday,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) { Text("今天", fontWeight = FontWeight.Medium) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val activeFilter = st.filter != CalendarFilter.ALL || st.personFilter != null
                    TextButton(
                        onClick = { filterOpen = true },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Rounded.FilterList, contentDescription = null,
                            modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (activeFilter) "筛选 · " + filterSummary(st) else "筛选",
                            fontSize = 13.sp
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    val count = month?.let { m ->
                        (1..daysInMonth).sumOf { d -> m.eventsOn(st.month.atDay(d)).size }
                    } ?: 0
                    Text(
                        "本月 $count 项",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                WeekdayHeader()
            }
        }

        // 月历网格：左右滑动切月
        item(key = "calendar-grid") {
            val jrx = LocalJrxColors.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .pointerInput(st.month) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onHorizontalDrag = { _, dragAmount -> total += dragAmount },
                            onDragEnd = {
                                if (total < -60f) onNextMonth()
                                else if (total > 60f) onPreviousMonth()
                            }
                        )
                    }
            ) {
                var day = 1
                for (week in 0 until weeks) {
                    Row(Modifier.fillMaxWidth()) {
                        for (col in 0..6) {
                            val index = week * 7 + col
                            if (index < leading || day > daysInMonth) {
                                Spacer(Modifier.weight(1f).height(cellHeight))
                            } else {
                                val date = st.month.atDay(day)
                                Box(Modifier.weight(1f).height(cellHeight)) {
                                    CalendarDayCell(
                                        date = date,
                                        selected = date == st.selectedDate,
                                        today = date == st.today,
                                        dots = month?.dotCategories(date).orEmpty(),
                                        lunar = lunar,
                                        compact = compact,
                                        onClick = { onSelectDate(date) }
                                    )
                                }
                                day++
                            }
                        }
                    }
                }
            }
        }

        // 选中日期标题 + 农历
        item(key = "selected-header") {
            val sel = st.selectedDate
            val lunarText = remember(sel) {
                val ld = lunar.fromSolar(sel)
                "农历" + LunarFormat.monthName(ld.month, ld.leap) + LunarFormat.dayName(ld.day)
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${sel.monthValue}月${sel.dayOfMonth}日  ${weekdayFull(sel)}",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Text(
                    lunarText,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        val events = st.selectedEvents
        val activeFilter = st.filter != CalendarFilter.ALL || st.personFilter != null
        if (!st.loading && events.isEmpty()) {
            item(key = "calendar-empty") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (activeFilter) "当前筛选下这一天没有安排" else "这一天没有安排",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (activeFilter) "可以清除筛选查看全部，或者把家里要办的事记在这天。"
                        else "日子空着也很好，想把家里要办的事记在这天也可以。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                    if (activeFilter) {
                        TextButton(onClick = onClearFilters) { Text("清除筛选") }
                    }
                    Button(onClick = { onNewTaskAt(st.selectedDate) }) {
                        Icon(Icons.Rounded.Add, contentDescription = null,
                            modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("新建事项")
                    }
                }
            }
        } else {
            items(events, key = { it.id }) { ev ->
                CalendarEventRow(
                    event = ev,
                    onOpenPerson = onOpenPerson,
                    onOpenTask = onOpenTask,
                    onOpenTombSettings = onOpenTombSettings,
                    onShowSnapshot = { snapshot = it }
                )
            }
        }
    }
}

@Composable
private fun WeekdayHeader() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        listOf("日", "一", "二", "三", "四", "五", "六").forEach { w ->
            Text(
                w,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CalendarDayCell(
    date: LocalDate,
    selected: Boolean,
    today: Boolean,
    dots: List<CalendarCategory>,
    lunar: LunarCalendar,
    compact: Boolean,
    onClick: () -> Unit
) {
    val jrx = LocalJrxColors.current
    val shape = RoundedCornerShape(6.dp)
    val density = LocalDensity.current
    // 大字号下日期圈随字号放大，避免两位数字被圆环/格子裁切
    val ringSize = if (compact) maxOf(34.dp, with(density) { 22.sp.toDp() }) else 26.dp
    val lunarDay = remember(date) {
        val ld = lunar.fromSolar(date)
        if (ld.day == 1) LunarFormat.monthName(ld.month, ld.leap)
        else LunarFormat.dayName(ld.day)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(2.dp)
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .then(
                if (selected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape)
                else Modifier
            )
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = "${date.monthValue}月${date.dayOfMonth}日" +
                    (if (today) " 今天" else "") +
                    (if (dots.isNotEmpty()) " ${dots.size} 类事项" else "")
            }
            .padding(top = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(ringSize)
                .then(
                    if (today) Modifier.border(1.5.dp, jrx.seal, CircleShape)
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                date.dayOfMonth.toString(),
                fontSize = if (compact) 13.sp else 14.sp,
                fontWeight = if (today || selected) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    today -> jrx.seal
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
        if (!compact) {
            Text(
                lunarDay,
                fontSize = 8.5.sp,
                lineHeight = 10.sp,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
        Spacer(Modifier.height(2.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            dots.take(3).forEach { cat ->
                Box(
                    Modifier.size(4.dp).clip(CircleShape)
                        .background(categoryColor(cat))
                )
            }
        }
    }
}

@Composable
fun categoryColor(cat: CalendarCategory): Color {
    val jrx = LocalJrxColors.current
    return when (cat) {
        CalendarCategory.BIRTHDAY_ANNIVERSARY -> jrx.seal
        CalendarCategory.FAMILY_TASK -> MaterialTheme.colorScheme.primary
        CalendarCategory.CONTACT_HOME -> MaterialTheme.colorScheme.tertiary
        CalendarCategory.HEALTH_MED -> jrx.success
        CalendarCategory.OTHER -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
private fun CalendarEventRow(
    event: CalendarEvent,
    onOpenPerson: (String) -> Unit,
    onOpenTask: (String) -> Unit,
    onOpenTombSettings: () -> Unit,
    onShowSnapshot: (TaskCompletion) -> Unit
) {
    val clickable = event.taskId != null || event.personId != null ||
        event.kind == CalendarEventKind.TOMB
    val onClick = {
        when {
            event.taskId != null -> {
                val c = event.completion
                if (event.taskExists) onOpenTask(event.taskId)
                else if (c != null) onShowSnapshot(c)
            }
            event.personId != null -> onOpenPerson(event.personId)
            event.kind == CalendarEventKind.TOMB -> onOpenTombSettings()
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            eventIcon(event.kind),
            contentDescription = null,
            tint = categoryColor(event.category),
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                event.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground
            )
            event.subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (event.isHistory) {
            Text(
                "记录",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun eventIcon(kind: CalendarEventKind): ImageVector = when (kind) {
    CalendarEventKind.BIRTHDAY -> Icons.Rounded.Cake
    CalendarEventKind.COUPLE_ANNIVERSARY -> Icons.Rounded.Favorite
    CalendarEventKind.DEATH_ANNIVERSARY, CalendarEventKind.TOMB -> Icons.Rounded.LocalFlorist
    CalendarEventKind.BABY_CELEBRATION -> Icons.Rounded.Cake
    CalendarEventKind.TASK_DONE -> Icons.Rounded.CheckCircle
    CalendarEventKind.TASK_TODO, CalendarEventKind.TASK_OVERDUE -> Icons.Rounded.EventNote
    CalendarEventKind.CONTACT_DUE, CalendarEventKind.CONTACT_HISTORY -> Icons.Rounded.Call
    CalendarEventKind.HOME_DUE -> Icons.Rounded.Home
    CalendarEventKind.MED_START, CalendarEventKind.MED_STOP,
    CalendarEventKind.MED_REFILL, CalendarEventKind.MED_COURSE_END -> Icons.Rounded.Medication
    CalendarEventKind.PREGNANCY_DUE, CalendarEventKind.PREGNANCY_END,
    CalendarEventKind.BIRTH -> Icons.Rounded.PregnantWoman
}

private fun weekdayFull(d: LocalDate): String = "星期" + listOf(
    "一", "二", "三", "四", "五", "六", "日"
)[d.dayOfWeek.value - 1]

private fun filterSummary(st: CalendarUiState): String {
    val parts = mutableListOf<String>()
    if (st.filter != CalendarFilter.ALL) parts += st.filter.label
    st.personFilter?.let { id ->
        parts += st.persons.firstOrNull { it.id == id }?.label ?: "指定家人"
    }
    return parts.joinToString(" · ")
}

// ---------- 年月选择器 ----------

@Composable
fun CalendarYearMonthPickerDialog(
    current: YearMonth,
    onPick: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("选择年月") },
        text = {
            CalendarYearMonthPickerBody(current, onPick)
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

/** 年月选择器正文（弹框与截图共用）。 */
@Composable
fun CalendarYearMonthPickerBody(
    current: YearMonth,
    onPick: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var year by rememberSaveable(current) { mutableIntStateOf(current.year) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = { year -= 1 }) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一年")
            }
            Text("${year}年", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = { year += 1 }) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "下一年")
            }
        }
        Spacer(Modifier.height(8.dp))
        for (row in 0..3) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0..2) {
                    val m = row * 3 + col + 1
                    val selected = year == current.year && m == current.monthValue
                    Box(
                        modifier = Modifier.weight(1f).padding(4.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else Color.Transparent
                            )
                            .clickable { onPick(year, m) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${m}月",
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

// ---------- 筛选 ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarFilterDialog(
    filter: CalendarFilter,
    personFilter: String?,
    showContactHistory: Boolean,
    persons: List<CalendarPersonOption>,
    onFilter: (CalendarFilter) -> Unit,
    onPersonFilter: (String?) -> Unit,
    onShowContactHistory: (Boolean) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("筛选日历") },
        text = {
            CalendarFilterBody(
                filter = filter,
                personFilter = personFilter,
                showContactHistory = showContactHistory,
                persons = persons,
                onFilter = onFilter,
                onPersonFilter = onPersonFilter,
                onShowContactHistory = onShowContactHistory,
                onClear = onClear
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        }
    )
}

/** 筛选弹框正文（弹框与截图共用）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarFilterBody(
    filter: CalendarFilter,
    personFilter: String?,
    showContactHistory: Boolean,
    persons: List<CalendarPersonOption>,
    onFilter: (CalendarFilter) -> Unit,
    onPersonFilter: (String?) -> Unit,
    onShowContactHistory: (Boolean) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text("显示类别", style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CalendarFilter.entries.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { onFilter(f) },
                    label = { Text(f.label, fontSize = 13.sp) }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("指定家人（可选）", style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = personFilter == null,
                onClick = { onPersonFilter(null) },
                label = { Text("全部家人", fontSize = 13.sp) }
            )
            persons.forEach { p ->
                FilterChip(
                    selected = personFilter == p.id,
                    onClick = { onPersonFilter(p.id) },
                    label = { Text(p.label, fontSize = 13.sp) }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("显示历史联系记录", style = MaterialTheme.typography.titleSmall)
                Text(
                    "关闭后日历不再显示过去的联系记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = showContactHistory, onCheckedChange = onShowContactHistory)
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onClear) { Text("清除全部筛选") }
    }
}

// ---------- 已删除事项的历史快照 ----------

@Composable
fun CompletionSnapshotDialog(
    completion: TaskCompletion,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("完成记录") },
        text = {
            CompletionSnapshotBody(completion)
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

/** 历史快照正文：事项已删除时查看，不崩溃。 */
@Composable
fun CompletionSnapshotBody(
    completion: TaskCompletion,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Text(completion.title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        SnapshotRow("实际办结", completion.completedDate.format(DateTimeFormatter.ofPattern("yyyy年M月d日")))
        SnapshotRow(
            "原定日期",
            completion.scheduledDate?.format(DateTimeFormatter.ofPattern("yyyy年M月d日"))
                ?: "未记录"
        )
        if (completion.repeat != TaskRepeat.NONE) {
            val period = completion.periodIndex
            SnapshotRow(
                "重复事项",
                (if (completion.repeat == TaskRepeat.YEARLY) "每年" else "每月") +
                    if (period != null) " · 第 ${period + 1} 期"
                    else " · 期数未记录"
            )
        }
        completion.amountFen?.let { fen ->
            SnapshotRow(
                "金额",
                if (fen % 100 == 0L) (fen / 100).toString() + " 元"
                else String.format(Locale.CHINA, "%.2f 元", fen / 100.0)
            )
        }
        SnapshotRow("事项类型", TaskTemplates.of(completion.kind).displayName)
        if (completion.legacy) {
            Spacer(Modifier.height(8.dp))
            Text(
                "这是旧版本保留的最近一次办结记录，较早的完成次数未保存；重复事项当时的原定日期与期数可能未记录，不做推算伪造。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "事项模板现在已不存在，以上为完成当时的快照。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SnapshotRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, modifier = Modifier.width(88.dp), fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
