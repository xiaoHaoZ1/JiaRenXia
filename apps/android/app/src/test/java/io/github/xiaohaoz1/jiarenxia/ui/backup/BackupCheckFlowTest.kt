package io.github.xiaohaoz1.jiarenxia.ui.backup

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.PartialDate
import io.github.xiaohaoz1.jiarenxia.core.model.PersonBirthdays
import io.github.xiaohaoz1.jiarenxia.core.model.RelationRole
import io.github.xiaohaoz1.jiarenxia.data.FakeSettingsRepository
import io.github.xiaohaoz1.jiarenxia.data.PersonDraft
import io.github.xiaohaoz1.jiarenxia.data.RepoTestBase
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupCrypto
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupJson
import io.github.xiaohaoz1.jiarenxia.data.backup.BackupManager
import io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskEntity
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.annotation.ConscryptMode

/**
 * 「检查备份文件」流程（BackupCheckFlow）：复用 BackupManager.inspect，
 * 用合成家庭备份验证成功、共享文件、密码错误/损坏、取消与前后数据库一致。
 * ConscryptMode.OFF 同 BackupManagerTest。
 */
@ConscryptMode(ConscryptMode.Mode.OFF)
@OptIn(ExperimentalCoroutinesApi::class)
class BackupCheckFlowTest : RepoTestBase() {

    private lateinit var ctx: Context
    private lateinit var settings: FakeSettingsRepository
    private lateinit var backup: BackupManager
    private lateinit var flow: BackupCheckFlow

    @Before
    fun setUpFlow() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ctx = ApplicationProvider.getApplicationContext()
        settings = FakeSettingsRepository()
        backup = BackupManager(ctx, db, settings)
        flow = BackupCheckFlow(
            scope = CoroutineScope(Dispatchers.Main),
            backup = backup
        )
    }

    @After
    fun tearDownFlow() = Dispatchers.resetMain()

    private companion object {
        const val PASSWORD = "合成密码123456"
    }

    /** 合成家庭：我 + 爸 + 妈 + 一个事项（不是任何真实用户数据）。 */
    private suspend fun seedFamily(prefix: String): String {
        val selfId = repo.createSelf(
            PersonDraft(
                name = prefix + "我",
                gender = Gender.MALE,
                birthdays = PersonBirthdays(
                    solar = BirthdayValue(PartialDate(1990, 5, 12))
                )
            )
        ).ok()
        repo.createRelative(
            PersonDraft(
                name = prefix + "爸",
                gender = Gender.MALE,
                birthdays = PersonBirthdays(
                    solar = BirthdayValue(PartialDate(1965, 3, 1))
                )
            ),
            selfId, RelationRole.FATHER
        ).ok()
        repo.createRelative(
            PersonDraft(prefix + "妈", Gender.FEMALE),
            selfId, RelationRole.MOTHER
        ).ok()
        db.familyTaskDao().insertAll(
            listOf(
                FamilyTaskEntity(
                    id = prefix + "-task", personId = selfId, kind = "CUSTOM",
                    title = prefix + "合成事项", anchorEpochDay = 20000,
                    repeat = "NONE", periodIndex = 0, lastDoneEpochDay = null,
                    done = false, amountFen = null, note = null, enabled = true,
                    createdAt = 1, updatedAt = 2
                )
            )
        )
        db.familyTaskOffsetDao().insertAll(
            listOf(
                io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskOffsetEntity(
                    prefix + "-task-offset", prefix + "-task", 0
                )
            )
        )
        return selfId
    }

    private suspend fun exportBackup(name: String): File {
        val file = File(ctx.cacheDir, name)
        FileOutputStream(file).use {
            backup.export(it, PASSWORD.toCharArray())
        }
        return file
    }

    private suspend fun exportShare(name: String, sharedBy: String): File {
        val file = File(ctx.cacheDir, name)
        FileOutputStream(file).use {
            backup.exportShare(it, PASSWORD.toCharArray(), sharedBy = sharedBy)
        }
        return file
    }

    /** 等检查协程离开 Working（PBKDF2 与解密在 IO 上）。 */
    private fun waitDone(): BackupCheckStep {
        val deadline = System.currentTimeMillis() + 15_000
        while (flow.step.value is BackupCheckStep.Working &&
            System.currentTimeMillis() < deadline
        ) Thread.sleep(50)
        return flow.step.value
    }

    /** 全库逐表快照（含所有 Room 表），排序后可直接比对。 */
    private fun dbDump(): Map<String, List<String>> {
        val raw = db.openHelper.readableDatabase
        val tables = mutableListOf<String>()
        raw.query(
            "SELECT name FROM sqlite_master WHERE type='table' " +
                "AND name NOT LIKE 'sqlite_%' ORDER BY name"
        ).use { c ->
            while (c.moveToNext()) tables += c.getString(0)
        }
        return tables.associateWith { table ->
            val rows = mutableListOf<String>()
            raw.query("SELECT * FROM \"$table\"").use { c ->
                val columns = c.columnNames
                while (c.moveToNext()) {
                    rows += columns.indices.joinToString("|") { i ->
                        columns[i] + "=" + (if (c.isNull(i)) "NULL" else c.getString(i))
                    }
                }
            }
            rows.sorted()
        }
    }

    /** 关键设置快照：检查流程不得写设置。 */
    private suspend fun settingsSnapshot(): List<Any?> = listOf(
        settings.lastBackupAt.first(),
        settings.runState,
        settings.themeMode.first(),
        settings.remindersEnabled.first(),
        settings.taskRemindersEnabled.first(),
        settings.contactRemindersEnabled.first(),
        settings.fontScaleFactor.first(),
        settings.reminderMinuteOfDay.first(),
        settings.tombDays.first()
    )

    @Test
    fun 检查成功_显示摘要且不改动当前数据() = runTest {
        seedFamily("备份")
        val src = exportBackup("check_ok.jrxb")

        // 检查前把本机换成另一套合成家庭：验证检查不会恢复或覆盖现有数据
        repo.clearAllData()
        seedFamily("本机")
        settings.runState = 7L to setOf("keep")
        val dbBefore = dbDump()
        val settingsBefore = settingsSnapshot()

        flow.onSource(Uri.fromFile(src))
        assertEquals(BackupCheckStep.AskPassword, flow.step.value)
        val callerArr = PASSWORD.toCharArray()
        flow.submitPassword(callerArr, ctx)
        callerArr.fill(' ')   // 复现对话框提交后清空自己持有的数组

        val step = waitDone()
        assertTrue("期望 Passed，实际 $step", step is BackupCheckStep.Passed)
        val summary = (step as BackupCheckStep.Passed).summary
        assertNotNull("有效备份应带导出时间", summary.createdAt)
        assertEquals(3, summary.persons)
        assertEquals(2, summary.relationships)
        assertEquals(2, summary.birthdays)
        assertEquals(1, summary.tasks)
        assertEquals("备份我", summary.selfName)

        val text = backupCheckSummaryText(summary)
        assertTrue(text, "备份日期：" in text)
        assertTrue(text, formatBackupDate(summary.createdAt!!) in text)
        assertTrue(text, "可恢复 3 位家人" in text)
        assertTrue(text, "2 条关系" in text)
        assertTrue(text, "1 个事项" in text)
        assertTrue(text, "当前资料没有被修改" in text)

        assertEquals("检查前后数据库必须完全一致", dbBefore, dbDump())
        assertEquals("检查前后设置必须完全一致", settingsBefore, settingsSnapshot())
        assertTrue(
            "本机应仍是检查前的“本机”家庭",
            db.personDao().getAll().all { it.name.startsWith("本机") }
        )
        flow.dismiss()
        assertEquals(BackupCheckStep.Idle, flow.step.value)
    }

    @Test
    fun 密码错误_明确提示且不改动数据() = runTest {
        seedFamily("备份")
        val src = exportBackup("check_wrong_pw.jrxb")
        repo.clearAllData()
        seedFamily("本机")
        val before = dbDump()

        flow.onSource(Uri.fromFile(src))
        flow.submitPassword("wrong-password".toCharArray(), ctx)
        val step = waitDone()
        assertTrue("期望 Failed，实际 $step", step is BackupCheckStep.Failed)
        assertEquals("密码错误或文件已损坏", (step as BackupCheckStep.Failed).message)
        assertEquals(before, dbDump())
    }

    @Test
    fun 文件损坏_明确提示且不改动数据() = runTest {
        seedFamily("备份")
        val src = exportBackup("check_corrupt.jrxb")
        val bytes = src.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0xFF).toByte()
        src.writeBytes(bytes)
        repo.clearAllData()
        seedFamily("本机")
        val before = dbDump()

        flow.onSource(Uri.fromFile(src))
        flow.submitPassword(PASSWORD.toCharArray(), ctx)
        val step = waitDone()
        assertTrue("期望 Failed，实际 $step", step is BackupCheckStep.Failed)
        assertEquals("密码错误或文件已损坏", (step as BackupCheckStep.Failed).message)
        assertEquals(before, dbDump())
    }

    @Test
    fun 不是家人侠备份_明确提示且不改动数据() = runTest {
        seedFamily("本机")
        val src = File(ctx.cacheDir, "check_not_backup.jrxb")
        src.writeText("这不是备份文件")
        val before = dbDump()

        flow.onSource(Uri.fromFile(src))
        flow.submitPassword(PASSWORD.toCharArray(), ctx)
        val step = waitDone()
        assertTrue("期望 Failed，实际 $step", step is BackupCheckStep.Failed)
        assertEquals("这不是家人侠的备份文件", (step as BackupCheckStep.Failed).message)
        assertEquals(before, dbDump())
    }

    @Test
    fun 共享文件_提示共享用途且不改动数据() = runTest {
        val selfId = seedFamily("分享")
        val src = exportShare("check_share.jrxb", sharedBy = selfId)
        repo.clearAllData()
        seedFamily("本机")
        settings.runState = 7L to setOf("keep")
        val dbBefore = dbDump()
        val settingsBefore = settingsSnapshot()

        flow.onSource(Uri.fromFile(src))
        flow.submitPassword(PASSWORD.toCharArray(), ctx)
        val step = waitDone()
        assertTrue("期望 SharedFile，实际 $step", step is BackupCheckStep.SharedFile)
        val summary = (step as BackupCheckStep.SharedFile).summary
        assertEquals(3, summary.persons)
        val text = backupCheckSharedText(summary)
        assertTrue(text, "不是自己的个人备份" in text)
        assertTrue(text, "共享与连接" in text)
        assertTrue(text, "当前资料没有被修改" in text)
        assertEquals(dbBefore, dbDump())
        assertEquals(settingsBefore, settingsSnapshot())
    }

    @Test
    fun 未知用途文件_提示无法识别且不改动数据() = runTest {
        seedFamily("本机")
        val src = File(ctx.cacheDir, "check_future.jrxb")
        val zip = BackupJson.writeZip(
            persons = emptyList(), phones = emptyList(),
            relationships = emptyList(), dates = emptyList(),
            prefs = emptyList(), customTitles = emptyList(),
            settings = null, avatars = emptyMap(),
            createdAt = 1L, appVersion = "test",
            purpose = "future"
        )
        src.writeBytes(BackupCrypto.encrypt(zip, PASSWORD.toCharArray()))
        val before = dbDump()

        flow.onSource(Uri.fromFile(src))
        flow.submitPassword(PASSWORD.toCharArray(), ctx)
        val step = waitDone()
        assertTrue("期望 Failed，实际 $step", step is BackupCheckStep.Failed)
        assertTrue(
            (step as BackupCheckStep.Failed).message,
            "无法识别这个文件" in step.message
        )
        assertEquals(before, dbDump())
    }

    @Test
    fun 取消选择与取消输入密码_静默复位不留待检查文件() = runTest {
        seedFamily("本机")
        val src = exportBackup("check_cancel.jrxb")
        val before = dbDump()

        // 文件选择器取消
        flow.onSource(null)
        assertEquals(BackupCheckStep.Idle, flow.step.value)

        // 选好文件后取消密码对话框
        flow.onSource(Uri.fromFile(src))
        assertEquals(BackupCheckStep.AskPassword, flow.step.value)
        flow.dismiss()
        assertEquals(BackupCheckStep.Idle, flow.step.value)

        // 取消后迟到的提交不再生效（没有残留文件/密码）
        flow.submitPassword(PASSWORD.toCharArray(), ctx)
        assertEquals(BackupCheckStep.Idle, flow.step.value)
        assertEquals(before, dbDump())
    }

    @Test
    fun 无法读取所选文件_提示读取失败且不改动数据() = runTest {
        seedFamily("本机")
        val before = dbDump()
        flow.onSource(Uri.parse("content://jrx.invalid.test/missing.jrxb"))
        flow.submitPassword(PASSWORD.toCharArray(), ctx)
        val step = waitDone()
        assertTrue("期望 Failed，实际 $step", step is BackupCheckStep.Failed)
        assertEquals("无法读取备份文件", (step as BackupCheckStep.Failed).message)
        assertEquals(before, dbDump())
    }

    /** 选完文件后文件消失/无法打开：应与密码错误、内容无效区分开。 */
    @Test
    fun 文件无法打开_提示读取失败而非内容无效() = runTest {
        seedFamily("备份")
        val src = exportBackup("check_vanished.jrxb")
        repo.clearAllData()
        seedFamily("本机")
        val before = dbDump()

        flow.onSource(Uri.fromFile(src))
        assertTrue(src.delete())
        flow.submitPassword(PASSWORD.toCharArray(), ctx)
        val step = waitDone()
        assertTrue("期望 Failed，实际 $step", step is BackupCheckStep.Failed)
        assertEquals("无法读取备份文件", (step as BackupCheckStep.Failed).message)
        assertEquals(before, dbDump())
    }

    /** 打开文件在 IO 线程执行（不在测试主线程），读取与校验成功仍不改数据。 */
    @Test
    fun 打开文件在IO线程_不在主线程打开() = runTest {
        seedFamily("备份")
        val src = exportBackup("check_io.jrxb")
        repo.clearAllData()
        seedFamily("本机")
        val before = dbDump()

        IoCheckProvider.file = src
        IoCheckProvider.openedThread = null
        Robolectric.buildContentProvider(IoCheckProvider::class.java)
            .create("jrx.test.checkdocs")
        val mainThread = Thread.currentThread().name

        flow.onSource(Uri.parse("content://jrx.test.checkdocs/check_io.jrxb"))
        flow.submitPassword(PASSWORD.toCharArray(), ctx)
        val step = waitDone()
        assertTrue("期望 Passed，实际 $step", step is BackupCheckStep.Passed)
        val openedThread = IoCheckProvider.openedThread
        assertTrue("未调用 openInputStream", openedThread != null)
        assertTrue(
            "打开文件不应在主线程执行（实际 $openedThread）",
            openedThread != mainThread
        )
        assertEquals(before, dbDump())
    }
}

/** 记录打开线程的假 DocumentsProvider，用真实文件字节走 inspect。 */
private class IoCheckProvider : ContentProvider() {
    companion object {
        @JvmStatic var file: File? = null
        @JvmStatic var openedThread: String? = null
    }

    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        openedThread = Thread.currentThread().name
        val f = file ?: return null
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(
        uri: Uri, selection: String?, selectionArgs: Array<out String>?
    ): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0
}
