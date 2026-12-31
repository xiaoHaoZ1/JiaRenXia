package io.github.xiaohaoz1.jiarenxia.ui.med

import android.app.TimePickerDialog
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.xiaohaoz1.jiarenxia.data.*
import io.github.xiaohaoz1.jiarenxia.ui.common.openGuardianPage
import io.github.xiaohaoz1.jiarenxia.ui.designsystem.*
import io.github.xiaohaoz1.jiarenxia.ui.mine.*
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/** 选中历史日期时不随跨日跳动，返回今天后恢复跟随。 */
@HiltViewModel
class DiaryViewModel @Inject constructor(
    private val repo: MedDiaryRepository,
    family: FamilyRepository,
    pregnancy: PregnancyRepository
) : ViewModel() {
    /** 进行中的孕期仍由人物档案管理。 */
    val pregnancies = combine(family.observeAllPersons(), pregnancy.observeActive()) { people, active ->
        val ids = active.map { it.personId }.toSet()
        people.filter { it.id in ids && it.livingStatus == io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus.ALIVE }
            .associate { it.id to if (it.isSelf) "我" else it.name }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    private val selected = MutableStateFlow<LocalDate?>(null)
    private val today = flow {
        while (true) {
            emit(LocalDate.now())
            delay(15000)
        }
    }
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val day = combine(selected, today) { date, now -> date?.coerceAtMost(now) ?: now }
        .distinctUntilChanged().flatMapLatest(repo::observe)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val errors = MutableSharedFlow<String>()
    fun select(date: LocalDate) { selected.value = date.takeIf { it < LocalDate.now() } }

    fun change(row: DiaryRow, index: Int, minute: Int?, quick: Boolean) {
        val owner = day.value?.owner ?: return
        viewModelScope.launch {
            if (!repo.change(owner, row, index, minute, quick)) {
                errors.emit("未保存，请核对日期、时间和已有记录")
            }
        }
    }
}

internal typealias WriteEntry = (DiaryRow, Int, Int?, Boolean) -> Unit

/** 工具页与记录页各自持有日期选择，底层共用同一份记录。 */
@Composable
internal fun DiaryScreen(
    onEdit: (String, String) -> Unit, onManage: (String) -> Unit,
    onBack: (() -> Unit)? = null, onDiary: () -> Unit = {},
    onGraph: () -> Unit = {}, onShare: () -> Unit = {},
    vm: DiaryViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    LaunchedEffect(vm) {
        vm.errors.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    val day by vm.day.collectAsStateWithLifecycle()
    val pregnancies = if (onBack == null) vm.pregnancies.collectAsStateWithLifecycle().value else emptyMap()
    day?.let { data ->
        DiaryContent(data, vm::change, vm::select, { onEdit(it, data.owner) },
            { onManage(data.owner) }, onBack, onDiary, onGraph, onShare, pregnancies, onManage)
    }
}

@Composable
internal fun DiaryContent(
    day: DiaryDay, write: WriteEntry = { _, _, _, _ -> }, select: (LocalDate) -> Unit = {},
    edit: (String) -> Unit = {}, manage: () -> Unit = {}, back: (() -> Unit)? = null,
    open: () -> Unit = {}, graph: () -> Unit = {}, share: () -> Unit = {},
    pregnancies: Map<String, String> = emptyMap(), person: (String) -> Unit = {}
) {
    val context = LocalContext.current
    if (back == null) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            PageHeader { PageTitle("工具") }
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (day.rows.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    JrxCard(Modifier.fillMaxWidth()) {
                        Progress(day, "今日用药")
                        day.rows.take(5).forEach { row ->
                            key(row.plan.medId) { MedicineRow(row, write, compact = true) }
                        }
                        TextButton(onClick = open) { Text("查看全部记录  ›") }
                    }
                }
                SettingsGroup("健康与照护") {
                    SettingsNavRow(Icons.Rounded.DateRange, "用药记录", "记一次、补记或查看历史", onClick = open)
                    pregnancies.forEach { (id, name) ->
                        RowDivider()
                        SettingsNavRow(Icons.Rounded.Favorite, "孕期管理 · $name", "在人物档案中查看孕周和产检") {
                            person(id)
                        }
                    }
                    RowDivider()
                    SettingsNavRow(Icons.Rounded.Favorite, "守护家人侠", "独立应用 · 关心长辈安全") {
                        val intent = context.packageManager.getLaunchIntentForPackage("com.jiarenxia.guardian")
                        val opened = intent != null && runCatching { context.startActivity(intent) }.isSuccess
                        if (!opened && !openGuardianPage(context)) {
                            Toast.makeText(context, "请先安装浏览器", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                SettingsGroup("家庭与亲情") {
                    SettingsNavRow(Icons.Rounded.Home, "家庭关系图", onClick = graph)
                    RowDivider()
                    SettingsNavRow(Icons.Rounded.Share, "共享与连接", "碰一碰、婚礼祝词与家人共享", onClick = share)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        return
    }
    SettingsScaffold("用药记录", back) {
        val date = day.date
        val today = LocalDate.now()
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton(onClick = { select(date.minusDays(1)) }) { Text("前一天") }
            TextButton(onClick = {
                android.app.DatePickerDialog(context, { _, year, month, d ->
                    select(LocalDate.of(year, month + 1, d))
                }, date.year, date.monthValue - 1, date.dayOfMonth).apply {
                    datePicker.maxDate = System.currentTimeMillis()
                }.show()
            }) { Text(if (date == today) "今天 · ${date.monthValue}月${date.dayOfMonth}日" else date.toString()) }
            TextButton(enabled = date < today, onClick = { select(date.plusDays(1)) }) { Text("后一天") }
        }
        if (date < today) TextButton(onClick = { select(today) }) { Text("回到今天") }
        if (day.rows.isEmpty()) {
            Text(if (date == today) "今天没有用药计划" else "这一天没有用药计划",
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 16.dp))
            Text("在本人药品中设置每天记录次数，不开提醒也能记。")
        } else {
            Progress(day, "用药进度")
            Text("未记录不代表没吃。点次数可补记、更正或跳过。" + if (date == today) "点药名编辑。" else "",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 12.dp))
            day.rows.forEach { row ->
                key(date, row.plan.medId) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    MedicineRow(row, write, compact = false, edit = { edit(row.plan.medId) })
                }
            }
        }
        if (day.owner.isNotBlank()) {
            Row(Modifier.padding(vertical = 16.dp)) {
                Button(onClick = { edit("") }) { Text("添加药品") }
                TextButton(onClick = manage) { Text("管理我的档案") }
            }
        }
        Spacer(Modifier.navigationBarsPadding().height(16.dp))
    }
}

@Composable
private fun Progress(day: DiaryDay, title: String) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text("已记 ${day.recorded} / ${day.total} 次", color = MaterialTheme.colorScheme.primary)
    }
    LinearProgressIndicator(progress = { day.recorded.toFloat() / day.total.coerceAtLeast(1) },
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
    if (day.skipped > 0) Text("另有 ${day.skipped} 次已跳过", style = MaterialTheme.typography.bodySmall)
}

private fun clockText(minute: Int) = "%02d:%02d".format(minute / 60, minute % 60)

@Composable
private fun MedicineRow(row: DiaryRow, write: WriteEntry, compact: Boolean, edit: () -> Unit = {}) {
    val plan = row.plan
    val context = LocalContext.current
    val today = row.day == LocalDate.now().toEpochDay()
    var target by remember(row) { mutableStateOf<Int?>(null) }
    val next = row.remaining.firstOrNull()
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).then(if (today && !compact) Modifier.clickable(onClick = edit) else Modifier)) {
            Text(plan.name + if (today && !compact) "  ›" else "", style = MaterialTheme.typography.titleMedium)
            val summary = listOfNotNull(plan.dose, if (row.active) "已记 ${row.recorded}/${plan.total} 次" else "计划已结束",
                row.entries.filter { it.minute >= 0 }.maxOfOrNull { it.minute }?.let { "最近 " + clockText(it) })
            Text(summary.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
        if (next != null && today) {
            val label = plan.minutes.getOrNull(next)?.let { clockText(it) }
            FilledTonalButton(onClick = {
                val time = LocalTime.now()
                write(row, next, time.hour * 60 + time.minute, true)
            }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Text(if (label != null) "$label 记一次" else "记一次")
            }
        } else if (compact) {
            TextButton(onClick = { target = row.entries.last().position }) {
                Text(if (row.recorded == row.entries.size) "已记录  ›" else "查看  ›")
            }
        }
    }
    if (!compact) {
        val positions = (row.remaining + row.entries.map { it.position }).sorted()
        positions.forEach { i ->
            val entry = row.entry(i)
            val planned = plan.minutes.getOrNull(i)?.let { " · 计划 " + clockText(it) }.orEmpty()
            val status = when (val m = entry?.minute) {
                null -> "未记录"
                -1 -> "已跳过"
                else -> "已记 " + clockText(m)
            }
            Row(Modifier.fillMaxWidth().clickable { target = i }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("第${i + 1}次$planned", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("$status  ›", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
    target?.let { i ->
        val old = row.entry(i)
        AlertDialog(onDismissRequest = { target = null },
            title = { Text("${plan.name} · 第${i + 1}次") },
            text = {
                Column {
                    TextButton(onClick = {
                        target = null
                        val initial = old?.minute?.takeIf { it >= 0 } ?: plan.minutes.getOrNull(i)
                            ?: (LocalTime.now().toSecondOfDay() / 60)
                        TimePickerDialog(context, { _, h, m -> write(row, i, h * 60 + m, false) },
                            initial / 60, initial % 60, true).show()
                    }) { Text(if (old == null) "补记实际时间" else "修改实际时间") }
                    if (old?.minute != -1) TextButton(onClick = {
                        write(row, i, -1, false)
                        target = null
                    }) { Text("跳过这一次") }
                    if (old != null) TextButton(onClick = {
                        write(row, i, null, false)
                        target = null
                    }) { Text("撤销记录") }
                }
            },
            confirmButton = { TextButton(onClick = { target = null }) { Text("取消") } })
    }
}
