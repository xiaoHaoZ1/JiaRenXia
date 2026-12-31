package io.github.xiaohaoz1.jiarenxia.data

import androidx.room.withTransaction
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.data.db.*
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.*

/** 一种药在指定日期的各次记录。跳过与已记分开计数。 */
data class DiaryRow(val plan: MedPlan, val day: Long, val entries: List<MedEntry>, val active: Boolean) {
    val recorded get() = entries.count { it.minute >= 0 }
    val remaining get() = if (active) (0 until plan.total).filter { entry(it) == null } else emptyList()
    fun entry(index: Int) = entries.firstOrNull { it.position == index }
}

/** 可从工具页、记录页和桌面共同读取的当日汇总。 */
data class DiaryDay(val owner: String, val date: LocalDate, val rows: List<DiaryRow>) {
    val recorded get() = rows.sumOf { it.recorded }
    val skipped get() = rows.sumOf { it.entries.size - it.recorded }
    val total get() = rows.sumOf { it.entries.size + it.remaining.size }
}

/** 同一事务内核对身份、日期、计划和原记录，防止重复点击或过期桌面操作覆盖新内容。 */
class MedDiaryRepository @Inject constructor(private val db: AppDatabase) {
    private val dao get() = db.medDiaryDao()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun observe(date: LocalDate): Flow<DiaryDay> = db.personDao().observeSelf().flatMapLatest { self ->
        if (self == null || self.livingStatus != LivingStatus.ALIVE) {
            return@flatMapLatest flowOf(DiaryDay("", date, emptyList()))
        }
        val day = date.toEpochDay()
        combine(dao.observePlans(self.id, day), dao.observeDay(day),
            db.medicationDao().observeForPerson(self.id)) { plans, entries, meds ->
            val byId = meds.associateBy { it.id }
            val grouped = entries.groupBy { it.medId }
            DiaryDay(self.id, date, plans.mapNotNull { plan ->
                val med = byId[plan.medId] ?: return@mapNotNull null
                val marks = grouped[plan.medId].orEmpty().sortedBy { it.position }
                val active = plan.total > 0 && day >= plan.start && day <= (plan.end ?: Long.MAX_VALUE)
                    && day < (med.stoppedEpochDay ?: Long.MAX_VALUE)
                if (active || marks.isNotEmpty()) DiaryRow(plan, day, marks, active) else null
            })
        }
    }

    /** null 撤销，-1 跳过，其余为实际服用分钟。快捷记录同一分钟不能连续提交。 */
    suspend fun change(owner: String, row: DiaryRow, index: Int, minute: Int?, quick: Boolean): Boolean =
        db.withTransaction {
            val now = LocalDateTime.now()
            val date = LocalDate.ofEpochDay(row.day)
            if (date > now.toLocalDate() || index !in 0..3) return@withTransaction false
            val current = observe(date).first()
            if (owner != current.owner || row !in current.rows) return@withTransaction false
            val old = row.entry(index)
            if (minute == null) {
                dao.remove(old ?: return@withTransaction false)
            } else {
                if (old == null && index !in row.remaining) return@withTransaction false
                if (minute !in -1..1439 || (date == now.toLocalDate() &&
                        minute > now.hour * 60 + now.minute)) return@withTransaction false
                if (quick && (date != now.toLocalDate() || old != null ||
                        row.entries.any { it.minute == minute })) return@withTransaction false
                dao.saveEntries(listOf(MedEntry(row.plan.medId, row.day, index, minute)))
            }
            true
        }
}
