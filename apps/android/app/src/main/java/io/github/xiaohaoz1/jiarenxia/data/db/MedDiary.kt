package io.github.xiaohaoz1.jiarenxia.data.db

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** 每次改计划只覆盖当日版本。零次表示不再安排，旧日期仍可回看。 */
@Entity(tableName = "med_plans", primaryKeys = ["medId", "since"],
    foreignKeys = [ForeignKey(entity = MedicationEntity::class, parentColumns = ["id"],
        childColumns = ["medId"], onDelete = ForeignKey.CASCADE)])
data class MedPlan(
    val medId: String, val since: Long, val name: String, val dose: String?,
    val start: Long, val end: Long?, val total: Int, val times: String
) {
    val minutes: List<Int> get() = times.split(',').mapNotNull { it.toIntOrNull() }.sorted()
}

/** 同一天每个计划序号最多记一次。minute 为实际时间，-1 表示主动跳过。 */
@Entity(tableName = "med_entries", primaryKeys = ["medId", "day", "position"],
    foreignKeys = [ForeignKey(entity = MedicationEntity::class, parentColumns = ["id"],
        childColumns = ["medId"], onDelete = ForeignKey.CASCADE)])
data class MedEntry(val medId: String, val day: Long, val position: Int, val minute: Int)

/** 计划和记录随药品一起删除，不随停用删除。 */
@Dao
interface MedDiaryDao {
    @Query("SELECT * FROM med_plans WHERE medId=:id ORDER BY since DESC LIMIT 1")
    suspend fun latest(id: String): MedPlan?
    @Query("SELECT * FROM med_plans")
    suspend fun plans(): List<MedPlan>
    @Query("SELECT * FROM med_entries")
    suspend fun entries(): List<MedEntry>
    @Query("SELECT * FROM med_entries WHERE day=:day")
    suspend fun entriesOn(day: Long): List<MedEntry>
    @Query("SELECT * FROM med_entries WHERE day=:day")
    fun observeDay(day: Long): Flow<List<MedEntry>>
    @Query("SELECT p.* FROM med_plans p JOIN medications m ON m.id=p.medId WHERE m.person_id=:owner AND p.since=(SELECT max(since) FROM med_plans WHERE medId=p.medId AND since<=:day) ORDER BY m.created_at, p.medId")
    fun observePlans(owner: String, day: Long): Flow<List<MedPlan>>
    @Upsert suspend fun savePlans(rows: List<MedPlan>)
    @Upsert suspend fun saveEntries(rows: List<MedEntry>)
    @Delete suspend fun remove(row: MedEntry)
}

/** v27：旧数据只按已配置的时刻建计划，绝不回填服用记录。 */
val MIGRATION_26_27 = object : Migration(26, 27) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""CREATE TABLE med_plans (medId TEXT NOT NULL, since INTEGER NOT NULL,
            name TEXT NOT NULL, dose TEXT, start INTEGER NOT NULL, end INTEGER,
            total INTEGER NOT NULL, times TEXT NOT NULL, PRIMARY KEY(medId,since),
            FOREIGN KEY(medId) REFERENCES medications(id) ON DELETE CASCADE)""")
        db.execSQL("""CREATE TABLE med_entries (medId TEXT NOT NULL, day INTEGER NOT NULL,
            position INTEGER NOT NULL, minute INTEGER NOT NULL, PRIMARY KEY(medId,day,position),
            FOREIGN KEY(medId) REFERENCES medications(id) ON DELETE CASCADE)""")
        db.execSQL("""INSERT INTO med_plans
            SELECT m.id, -365243219162, m.name, m.dose, m.start_epoch_day,
              m.start_epoch_day + m.course_days - 1, count(*), group_concat(t.minute_of_day)
            FROM medications m JOIN (SELECT * FROM medication_times ORDER BY minute_of_day) t
            ON m.id=t.medication_id WHERE m.stopped_epoch_day IS NULL AND m.usage!='AS_NEEDED'
            GROUP BY m.id""")
    }
}
