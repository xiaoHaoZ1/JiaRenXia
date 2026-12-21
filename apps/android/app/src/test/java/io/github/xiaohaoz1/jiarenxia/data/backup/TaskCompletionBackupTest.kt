package io.github.xiaohaoz1.jiarenxia.data.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.core.model.TaskKind
import io.github.xiaohaoz1.jiarenxia.core.model.TaskRepeat
import io.github.xiaohaoz1.jiarenxia.data.FakeSettingsRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyTaskRepositoryImpl
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.TaskDraft
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.annotation.ConscryptMode

/**
 * 事项完成历史的备份兼容：新备份往返、恢复幂等、旧备份补最近一次、
 * 分享/碰一碰隔离、快速存档往返。
 */
@ConscryptMode(ConscryptMode.Mode.OFF)
class TaskCompletionBackupTest : RepoTestBase() {

    private lateinit var ctx: Context
    private lateinit var backup: BackupManager
    private val pw = "备份密码123456".toCharArray()

    @Before
    fun setUpBackup() {
        ctx = ApplicationProvider.getApplicationContext()
        backup = BackupManager(ctx, db, FakeSettingsRepository())
    }

    private fun tasksRepo() = FamilyTaskRepositoryImpl(
        db = db,
        ids = object : io.github.xiaohaoz1.jiarenxia.data.IdGenerator {
            private var n = 0
            override fun newId() = "bk-" + (++n)
        },
        clock = object : io.github.xiaohaoz1.jiarenxia.data.TimeSource {
            override fun now() = now
        }
    )

    private suspend fun seedCompletion(): Pair<String, String> {
        val me = repo.createSelf(PersonDraft("我", Gender.MALE))
            .let { (it as io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success).value }
        val mom = repo.createRelative(
            PersonDraft("妈妈", Gender.FEMALE), me, RelationRole.MOTHER
        ).let { (it as io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success).value }
        val repo = tasksRepo()
        val tid = repo.save(
            TaskDraft(
                personId = mom, kind = TaskKind.CHECKUP, title = "妈妈的体检",
                anchorDate = LocalDate.of(2025, 10, 20), repeat = TaskRepeat.YEARLY,
                amountFen = 12800, offsets = setOf(7, 1)
            )
        ).let { (it as io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success).value }
        repo.markDone(tid, LocalDate.of(2025, 10, 25), expectedPeriodIndex = 0)
            .let { assertTrue(it is io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success) }
        repo.markDone(tid, LocalDate.of(2026, 10, 20), expectedPeriodIndex = 1)
            .let { assertTrue(it is io.github.xiaohaoz1.jiarenxia.data.FamilyResult.Success) }
        return me to mom
    }

    @Test
    fun `新备份往返保留全部完成历史且重复恢复幂等`() = runTest {
        seedCompletion()
        val before = db.familyTaskCompletionDao().getAll()
        assertEquals(2, before.size)

        val out = ByteArrayOutputStream()
        backup.export(out, pw)
        val plan = backup.inspect(ByteArrayInputStream(out.toByteArray()), pw).getOrThrow()
        assertEquals(2, plan.taskCompletions.size)

        repo.clearAllData()
        assertEquals(0, db.familyTaskCompletionDao().count())
        backup.restore(plan)
        val after = db.familyTaskCompletionDao().getAll()
        assertEquals(
            before.map { it.id to (it.periodIndex to it.completedEpochDay) }.toSet(),
            after.map { it.id to (it.periodIndex to it.completedEpochDay) }.toSet()
        )
        assertEquals(
            before.map { it.title to it.amountFen }.toSet(),
            after.map { it.title to it.amountFen }.toSet()
        )
        // 同一计划恢复两次：不重复创建
        backup.restore(plan)
        assertEquals(2, db.familyTaskCompletionDao().count())
    }

    @Test
    fun `旧备份缺taskCompletions时只补最近一次且不重复`() = runTest {
        val old = legacyZip()
        val plan = BackupJson.parsePlan(old)
        assertEquals(2, plan.taskCompletions.size)
        val repeating = plan.taskCompletions.single { it.taskId == "t1" }
        assertTrue(repeating.legacy)
        assertNull(repeating.scheduledEpochDay)
        assertNull(repeating.periodIndex)
        assertEquals(19900L, repeating.completedEpochDay)
        assertEquals("体检", repeating.title)
        val once = plan.taskCompletions.single { it.taskId == "t2" }
        assertTrue(once.legacy)
        assertEquals(20000L, once.scheduledEpochDay)
        assertEquals(0, once.periodIndex)
        assertEquals(20010L, once.completedEpochDay)
        // 重复应用同一旧备份计划：幂等，不叠加历史
        backup.restore(plan)
        assertEquals(2, db.familyTaskCompletionDao().count())
        backup.restore(plan)
        assertEquals(2, db.familyTaskCompletionDao().count())
        // 旧备份字段与人物完整保留
        assertEquals(1, db.personDao().getAll().size)
        assertEquals("体检", db.familyTaskDao().get("t1")!!.title)
    }

    @Test
    fun `分享与碰一碰不携带私密完成历史`() = runTest {
        seedCompletion()
        val shared = ByteArrayOutputStream()
        val me = db.personDao().getSelf()!!.id
        backup.exportShare(shared, pw, sharedBy = me)
        val sharePlan = BackupJson.parsePlan(BackupCrypto.decrypt(shared.toByteArray(), pw))
        assertTrue(sharePlan.taskCompletions.isEmpty())
        assertFalse(zipJson(BackupCrypto.decrypt(shared.toByteArray(), pw))
            .toString().contains("taskCompletions"))

        val tap = backup.exportTapPayload()
        val tapZip = backup.inflatePayload(tap)
        assertFalse(zipJson(tapZip).contains("taskCompletions"))
        val tapPlan = BackupJson.parsePlan(tapZip)
        assertTrue(tapPlan.taskCompletions.isEmpty())
    }

    @Test
    fun `快速存档支持完成历史`() = runTest {
        seedCompletion()
        val store = QuickSnapshotStore(ctx, db, backup)
        try {
            val snap = store.save().getOrThrow()
            repo.clearAllData()
            assertEquals(0, db.familyTaskCompletionDao().count())
            val r = store.restore(snap.id)
            assertTrue(r is QuickSnapshotStore.RestoreResult.Ok)
            assertEquals(2, db.familyTaskCompletionDao().count())
            assertEquals(setOf("妈妈的体检"),
                db.familyTaskCompletionDao().getAll().map { it.title }.toSet())
        } finally {
            File(ctx.filesDir, "quick_snapshots").deleteRecursively()
        }
    }

    private fun legacyZip(): ByteArray {
        val json = JSONObject()
            .put("format", "jiarenxia-backup")
            .put("formatVersion", 1)
            .put("schemaVersion", 11)
            .put("createdAt", 1L)
            .put("appVersion", "2.6.0")
            .put("purpose", "backup")
            .put("persons", JSONArray().put(JSONObject().apply {
                put("id", "p1"); put("name", "妈妈"); put("gender", "FEMALE")
                put("livingStatus", "ALIVE"); put("isSelf", false)
                put("createdAt", 1L); put("updatedAt", 1L)
            }))
            .put("phones", JSONArray())
            .put("relationships", JSONArray())
            .put("importantDates", JSONArray())
            .put("reminderPreferences", JSONArray())
            .put("customTitles", JSONArray())
            .put("familyTasks", JSONArray().apply {
                put(JSONObject().apply {
                    put("id", "t1"); put("personId", "p1"); put("kind", "CHECKUP")
                    put("title", "体检"); put("anchorEpochDay", 20500L)
                    put("repeat", "YEARLY"); put("periodIndex", 2)
                    put("lastDoneEpochDay", 19900L); put("done", false)
                    put("enabled", true); put("offsets", JSONArray().put(0))
                    put("createdAt", 1L); put("updatedAt", 2L)
                })
                put(JSONObject().apply {
                    put("id", "t2"); put("personId", JSONObject.NULL)
                    put("kind", "ID_EXPIRY"); put("title", "换证件")
                    put("anchorEpochDay", 20000L)
                    put("repeat", "NONE"); put("periodIndex", 0)
                    put("lastDoneEpochDay", 20010L); put("done", true)
                    put("enabled", true); put("offsets", JSONArray().put(0))
                    put("createdAt", 1L); put("updatedAt", 2L)
                })
            })
            .put("contactLogs", JSONArray())
            .put("contactPlans", JSONArray())
            .put("personFacts", JSONArray())
            .put("homeVisits", JSONArray())
            .put("pregnancies", JSONArray())
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("backup.json"))
            z.write(json.toString().toByteArray(Charsets.UTF_8))
            z.closeEntry()
        }
        return out.toByteArray()
    }

    /** 解出 ZIP 包里的 backup.json 文本（检查私密键是否写出）。 */
    private fun zipJson(zip: ByteArray): String {
        ZipInputStream(ByteArrayInputStream(zip)).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (e.name == "backup.json") return z.readBytes().toString(Charsets.UTF_8)
                e = z.nextEntry
            }
        }
        return ""
    }
}
