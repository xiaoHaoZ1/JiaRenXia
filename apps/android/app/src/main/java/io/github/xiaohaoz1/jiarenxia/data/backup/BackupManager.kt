package io.github.xiaohaoz1.jiarenxia.data.backup

import io.github.xiaohaoz1.jiarenxia.data.db.MedPlan
import io.github.xiaohaoz1.jiarenxia.data.db.MedEntry
import io.github.xiaohaoz1.jiarenxia.data.db.MedicationPhotoEntity
import android.content.Context
import android.app.NotificationManager
import io.github.xiaohaoz1.jiarenxia.reminder.MedAlarmScheduler
import io.github.xiaohaoz1.jiarenxia.reminder.PostCallNotifier
import io.github.xiaohaoz1.jiarenxia.reminder.ReminderChannel
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.xiaohaoz1.jiarenxia.BuildConfig
import io.github.xiaohaoz1.jiarenxia.data.db.AppDatabase
import io.github.xiaohaoz1.jiarenxia.data.db.PersonEntity
import io.github.xiaohaoz1.jiarenxia.data.db.clearTables
import io.github.xiaohaoz1.jiarenxia.data.settings.SettingsRepository
import io.github.xiaohaoz1.jiarenxia.data.settings.ThemeMode
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * 加密备份与恢复（DEVELOPMENT_PLAN 6.4）。
 *
 * - 导出：一次读事务取全部表 + 设置 → ZIP → AES/GCM 加密；
 * - inspect：解密 + 解压到内存 + 全量校验（不触碰数据库）；
 * - restore：头像先写临时目录 → 单事务清表并逐行写回 → 事务提交后换头像目录
 *   （先删旧目录再 rename/copy），再应用设置并清掉提醒运行标记。
 *   事务内任何一步失败：数据库回滚、临时目录删除，旧数据原样。
 *   注意：换头像目录发生在数据库提交之后且本身非原子（先删后搬），
 *   此刻进程被杀可能留下“数据已恢复但头像缺失”的中间态；
 *   数据库与文件系统之间无法做到原子一致。
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository
) {

    private val avatarDir get() = File(context.filesDir, "avatars")
    private val tmpDir get() = File(context.filesDir, "avatars_restore_tmp")

    // ---------- 导出 ----------

    /**
     * [iterations] 为 PBKDF2 迭代数：口令备份用默认值；
     * 快速存档的“密钥”是高熵随机数，由 [QuickSnapshotStore] 传最低档。
     */
    suspend fun export(
        output: OutputStream,
        password: CharArray,
        iterations: Int = BackupCrypto.DEFAULT_ITERATIONS
    ): BackupSummary = withContext(Dispatchers.IO) {
            val persons = db.withTransaction {
                snapshotTables()
            }
            val (persons2, phones, rels, dates, prefs, offsets, titles, tasks, taskOffsets,
                contactLogs, contactPlans, personFacts, homeVisits,
                pregnancies, pregnancyBabies, checklists, checklistItems,
                babyCelebrations, medications, medicationTimes,
                medicationPrefs, callQuestions, taskCompletions, medPhotos) = persons
            val avatarMap = persons2.mapNotNull { p ->
                p.avatarPath?.let { rel ->
                    val f = File(context.filesDir, rel)
                    if (f.isFile) f.name to f.readBytes() else null
                }
            }.toMap()

            val zip = BackupJson.writeZip(
                persons = persons2, phones = phones, relationships = rels,
                dates = dates, prefs = prefs.map { pref ->
                    pref to offsets.filter { it.reminderPreferenceId == pref.id }
                },
                customTitles = titles,
                tasks = tasks.map { task ->
                    task to taskOffsets.filter { it.taskId == task.id }
                },
                taskCompletions = taskCompletions,
                contactLogs = contactLogs,
                contactPlans = contactPlans,
                personFacts = personFacts,
                homeVisits = homeVisits,
                pregnancies = pregnancies.map { p ->
                    p to pregnancyBabies.filter { it.pregnancyId == p.id }
                },
                checklists = checklists.map { cl ->
                    cl to checklistItems.filter { it.checklistId == cl.id }
                },
                babyCelebrations = babyCelebrations,
                medications = medications.map { m ->
                    m to medicationTimes.filter { it.medicationId == m.id }
                },
                medicationPrefs = medicationPrefs,
                medPhotos = medPhotos,
                medPlans = persons.medPlans,
                medEntries = persons.medEntries,
                callQuestions = callQuestions,
                settings = BackupSettings(
                    themeMode = settings.themeMode.first(),
                    remindersEnabled = settings.remindersEnabled.first(),
                    fontScale = String.format(
                        java.util.Locale.US, "%.2f",
                        settings.fontScaleFactor.first()),
                    reminderMinuteOfDay = settings.reminderMinuteOfDay.first(),
                    taskReminderMinuteOfDay = settings.taskReminderMinuteOfDay.first(),
                    contactReminderMinuteOfDay =
                        settings.contactReminderMinuteOfDay.first(),
                    taskRemindersEnabled = settings.taskRemindersEnabled.first(),
                    tombRemindersEnabled = settings.tombRemindersEnabled.first(),
                    tombReminderMinuteOfDay = settings.tombReminderMinuteOfDay.first(),
                    tombDays = settings.tombDays.first().map { it.name }.toSet(),
                    tombZhongyuanDay = settings.tombZhongyuanDay.first(),
                    tombExcludedPersonIds = settings.tombExcludedPersonIds.first(),
                    tombIncludedPersonIds = settings.tombIncludedPersonIds.first(),
                    homeVisitHolidayNudge = settings.homeVisitHolidayNudge.first(),
                    medRemindersEnabled = settings.medRemindersEnabled.first(),
                    medReminderMinuteOfDay = settings.medReminderMinuteOfDay.first(),
                    medOnTimeEnabled = settings.medOnTimeEnabled.first()
                ),
                avatars = avatarMap,
                createdAt = System.currentTimeMillis(),
                appVersion = BuildConfig.VERSION_NAME
            )
            output.use { it.write(BackupCrypto.encrypt(zip, password, iterations)) }
            BackupSummary(
                createdAt = null,
                appVersion = BuildConfig.VERSION_NAME,
                persons = persons2.size,
                relationships = rels.size,
                birthdays = dates.count { it.type.isBirthday },
                anniversaries = dates.count { !it.type.isBirthday },
                avatars = avatarMap.size,
                tasks = tasks.size,
                selfName = persons2.firstOrNull { it.isSelf }?.name
            )
        }

    /**
     * 家人共享导出（FAMILY_AFFAIRS 9）：与备份同格式（加密 ZIP），
     * 根对象 purpose="share" + sharedBy=分享者 personId。
     * 只含人物/手机号/关系/生日/提醒偏好/头像；家庭事项、人情往来、
     * 保单是私密数据，一律不进共享文件；人物、手机号、重要日期上的
     * 备注同样一律剔除；不带设置、自定义称呼、激活码。
     *
     * [personIds] 为 null 时分享全部人物（不含“仅本机保留”）；非 null
     * 为部分分享：只保留集合内人物——手机号、重要日期按 personId 过滤，
     * 关系只留两端都在集合内的，提醒偏好只留指向已保留日期的
     * （提前天数随偏好保留），头像只打包已保留人物的。部分分享要求
     * [sharedBy] 在集合内（否则抛 IllegalArgumentException）。
     * 返回的 [BackupSummary] 按过滤后的数据计数。
     */
    suspend fun exportShare(
        output: OutputStream,
        password: CharArray,
        sharedBy: String,
        personIds: Set<String>? = null
    ): BackupSummary = withContext(Dispatchers.IO) {
        if (personIds != null) {
            require(sharedBy in personIds) { "sharedBy 必须在分享人选内" }
        }
        val snap = db.withTransaction { snapshotTables() }
        val allPersons = snap.persons
        val allPhones = snap.phones
        val allRels = snap.relationships
        val allDates = snap.dates
        val allPrefs = snap.prefs
        val allOffsets = snap.offsets
        val keep = personIds
            ?: allPersons.mapTo(HashSet()) { it.id }
        val persons = allPersons.filter { it.id in keep }
            .map { it.copy(note = null) }
        val phones = allPhones.filter { it.personId in keep }
            .map { it.copy(note = null) }
        val rels = allRels.filter {
            it.sourcePersonId in keep && it.targetPersonId in keep
        }
        val dates = allDates.filter { it.personId in keep }
            .map { it.copy(note = null) }
        val keptDateIds = dates.mapTo(HashSet()) { it.id }
        val prefs = allPrefs.filter { it.importantDateId in keptDateIds }
        val keptPrefIds = prefs.mapTo(HashSet()) { it.id }
        val offsets = allOffsets.filter { it.reminderPreferenceId in keptPrefIds }
        val avatarMap = persons.mapNotNull { p ->
            p.avatarPath?.let { rel ->
                val f = File(context.filesDir, rel)
                if (f.isFile) f.name to f.readBytes() else null
            }
        }.toMap()
        val zip = BackupJson.writeZip(
            persons = persons, phones = phones, relationships = rels,
            dates = dates,
            prefs = prefs.map { pref ->
                pref to offsets.filter { it.reminderPreferenceId == pref.id }
            },
            customTitles = emptyList(),
            tasks = emptyList(),
            settings = null,
            avatars = avatarMap,
            createdAt = System.currentTimeMillis(),
            appVersion = BuildConfig.VERSION_NAME,
            purpose = "share",
            sharedBy = sharedBy
        )
        output.use { it.write(BackupCrypto.encrypt(zip, password)) }
        BackupSummary(
            createdAt = null,
            appVersion = BuildConfig.VERSION_NAME,
            persons = persons.size,
            relationships = rels.size,
            birthdays = dates.count { it.type.isBirthday },
            anniversaries = dates.count { !it.type.isBirthday },
            avatars = avatarMap.size,
            tasks = 0,
            selfName = persons.firstOrNull { it.isSelf }?.name
        )
    }

    /** 单事务快照六张表。 */
    private suspend fun snapshotTables() = TableSnapshot(
        persons = db.personDao().getAll(),
        phones = db.phoneNumberDao().getAll(),
        relationships = db.relationshipDao().getAll(),
        // 全部重要日期（生日+忌日+纪念日，schemaVersion 7）
        dates = db.importantDateDao().getAllDates(),
        prefs = db.reminderPreferenceDao().getAll(),
        offsets = db.reminderOffsetDao().getAll(),
        customTitles = db.customTitleDao().getAll(),
        tasks = db.familyTaskDao().getAll(),
        taskOffsets = db.familyTaskOffsetDao().getAll(),
        contactLogs = db.contactLogDao().getAll(),
        contactPlans = db.contactPlanDao().getAll(),
        personFacts = db.personFactDao().getAll(),
        homeVisits = run {
            val plans = db.homeVisitPlanDao().getAll()
            val members = db.homeVisitMemberDao().getAll().groupBy { it.planId }
            plans.map { p ->
                HomeVisitBackup(
                    id = p.id, intervalDays = p.intervalDays,
                    createdAt = p.createdAt, updatedAt = p.updatedAt,
                    memberIds = members[p.id].orEmpty().map { it.personId }
                )
            }
        },
        pregnancies = db.pregnancyDao().getAll(),
        pregnancyBabies = db.pregnancyBabyDao().getAll(),
        checklists = db.checklistDao().getAll(),
        checklistItems = db.checklistItemDao().getAll(),
        babyCelebrations = db.babyCelebrationDao().getAll(),
        medications = db.medicationDao().getAll(),
        medPlans = db.medDiaryDao().plans(),
        medEntries = db.medDiaryDao().entries(),
        medPhotos = db.medicationDao().allPhotos(),
        medicationTimes = db.medicationTimeDao().getAll(),
        medicationPrefs = db.medicationPersonPrefsDao().getAll(),
        callQuestions = db.callQuestionDao().getAll(),
        taskCompletions = db.familyTaskCompletionDao().getAll()
    )

    // ---------- 检查 ----------

    /** 解密 + 解压 + 校验；不改写任何持久数据。 */
    suspend fun inspect(input: InputStream, password: CharArray): Result<RestorePlan> =
        withContext(Dispatchers.IO) {
            // 大小加固：最多读 64MB+1，超限直接报“文件过大”
            val bytes = try {
                readBounded(input)
            } catch (e: BackupCrypto.BackupFailure) {
                return@withContext Result.failure(BackupException(e.error))
            }
            try {
                val plain = BackupCrypto.decrypt(bytes, password)
                return@withContext Result.success(BackupJson.parsePlan(plain))
            } catch (e: BackupCrypto.BackupFailure) {
                if (e.error != BackupError.WrongPasswordOrCorrupted || password.isEmpty()) {
                    return@withContext Result.failure(BackupException(e.error))
                }
            } catch (e: Exception) {
                return@withContext Result.failure(
                    BackupException(BackupError.WrongPasswordOrCorrupted))
            }
            // WrongPasswordOrCorrupted：原样上抛（用户输错密码）
            Result.failure(BackupException(BackupError.WrongPasswordOrCorrupted))
        }

    // ---------- 恢复 ----------

    /**
     * 整库恢复：只接受 purpose="backup" 的 plan。
     * 共享文件（purpose="share"）必须走 importShare 选“我是谁”，
     * 否则分享者带的 is_self 会顶替接收方的“我”。
     */
    suspend fun restore(plan: RestorePlan) = withContext(Dispatchers.IO) {
        // 数据层防线：在触碰任何数据之前先拒绝非备份文件
        require(plan.purpose == "backup") { "not a backup file" }
        // 1. 头像写临时目录
        stageAvatars(plan)
        try {
            // 2. 单事务：清表 → 依依赖顺序写回（含原始 id 与时间戳）
            db.withTransaction {
                db.clearTables()
                insertPlanTables(plan, includePrivate = true, personOf = { it })
                // v12 备份里的协作状态段随功能下线一并忽略
            }
            // 3. 提交后换头像目录
            swapAvatarDir()
        } catch (e: Exception) {
            tmpDir.deleteRecursively()
            throw e
        }
        // 4. 设置（不含上次运行标记 / 通知权限标记）
        plan.settings?.let {
            settings.setThemeMode(it.themeMode)
            settings.setRemindersEnabled(it.remindersEnabled)
            // 字号系数可选且向前兼容：新格式为数值串（"1.15"），
            // 旧备份为档位名（LARGE 等）；缺失或未知一律回退标准
            it.fontScale?.let { v ->
                settings.setFontScaleFactor(
                    v.toFloatOrNull()
                        ?: io.github.xiaohaoz1.jiarenxia.data.settings
                            .legacyFontScaleFactor(v)
                        ?: 1.0f
                )
            }
            // 提醒时间同样可选：缺失或越界保留当前设置
            it.reminderMinuteOfDay?.takeIf { m -> m in 0..1439 }
                ?.let { m -> settings.setReminderMinuteOfDay(m) }
            it.taskReminderMinuteOfDay?.takeIf { m -> m in 0..1439 }
                ?.let { m -> settings.setTaskReminderMinuteOfDay(m) }
            it.contactReminderMinuteOfDay?.takeIf { m -> m in 0..1439 }
                ?.let { m -> settings.setContactReminderMinuteOfDay(m) }
            // 事项开关（v4）：旧备份没有此项时保留当前设置
            it.taskRemindersEnabled?.let { v -> settings.setTaskRemindersEnabled(v) }
            // 上坟提醒（可选键）：缺失保留当前设置；日子枚举名未知的丢弃
            it.tombRemindersEnabled?.let { v -> settings.setTombRemindersEnabled(v) }
            it.tombReminderMinuteOfDay?.takeIf { m -> m in 0..1439 }
                ?.let { m -> settings.setTombReminderMinuteOfDay(m) }
            it.tombDays?.let { names ->
                settings.setTombDays(names.mapNotNull { n ->
                    io.github.xiaohaoz1.jiarenxia.domain.tomb.TombDay.entries
                        .firstOrNull { it.name == n }
                }.toSet())
            }
            it.tombZhongyuanDay?.let { d -> settings.setTombZhongyuanDay(d) }
            it.tombExcludedPersonIds?.let { ids ->
                settings.setTombExcludedPersonIds(ids)
            }
            it.tombIncludedPersonIds?.let { ids ->
                settings.setTombIncludedPersonIds(ids)
            }
            it.homeVisitHolidayNudge?.let { v -> settings.setHomeVisitHolidayNudge(v) }
            // 用药提醒（可选键）：缺失保留当前设置
            it.medRemindersEnabled?.let { v -> settings.setMedRemindersEnabled(v) }
            it.medReminderMinuteOfDay?.takeIf { m -> m in 0..1439 }
                ?.let { m -> settings.setMedReminderMinuteOfDay(m) }
            it.medOnTimeEnabled?.let { v -> settings.setMedOnTimeEnabled(v) }
            // 旧版激活码 licenseCode 字段：会员功能已下线，恢复时忽略
        }
        settings.clearReminderRunState()
        // 5. 撤掉旧通知（提醒调度由数据流自动重建）
        cancelFamilyNotifications()
    }

    /**
     * 家人共享导入（FAMILY_AFFAIRS 9.4）：
     * 与 restore 同事务，但——所选人物 is_self=true（其余全 false）、
     * 自定义称呼不写入（共享文件本来就没有）、设置保持接收方不变。
     * [selfId] 必须是 plan.persons 里存在的 id。
     */
    suspend fun importShare(
        plan: RestorePlan,
        selfId: String,
        /** “同父同母”确认后补上的父母 id（FAMILY_AFFAIRS 9.4 补全父母）。 */
        adoptParentIds: List<String> = emptyList()
    ) =
        withContext(Dispatchers.IO) {
            require(plan.persons.any { it.id == selfId }) { "selfId not in plan" }
            stageAvatars(plan)
            try {
                db.withTransaction {
                    // 共享文件不含联系数据（私密，exportShare 不写），
                    // 但接收方本地的联系记录/计划随清表一并删除
                    db.clearTables()
                    insertPlanTables(
                        plan,
                        includePrivate = false,
                        personOf = {
                            // 接收方选一个“我”；其他人一律非本人
                            it.copy(isSelf = it.id == selfId)
                        }
                    ) {
                        // 补全父母：PARENT 为 source→target（父→子），不重复添加
                        val relIds = plan.relationships.map { it.id }.toSet()
                        adoptParentIds.forEachIndexed { i, pid ->
                            val e = io.github.xiaohaoz1.jiarenxia.data.db
                                .RelationshipEntity(
                                    id = "share-adopt-" + selfId + "-" + i,
                                    sourcePersonId = pid,
                                    targetPersonId = selfId,
                                    type = io.github.xiaohaoz1.jiarenxia.core.model
                                        .RelationshipType.PARENT,
                                    relativeAgeOrder = null,
                                    createdAt = System.currentTimeMillis(),
                                    updatedAt = System.currentTimeMillis()
                                )
                            if (e.id !in relIds &&
                                db.relationshipDao().getBetween(pid, selfId).isEmpty()
                            ) {
                                db.relationshipDao().insert(e)
                            }
                        }
                    }
                }
                swapAvatarDir()
            } catch (e: Exception) {
                tmpDir.deleteRecursively()
                throw e
            }
            settings.clearReminderRunState()
            cancelFamilyNotifications()
        }

    /** 家庭资料变更只清除旧家庭提醒，不能打断本机守护、响铃确认或演练。 */
    internal fun cancelFamilyNotifications() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = ReminderChannel.entries.mapTo(mutableSetOf()) { it.id }
        channels += MedAlarmScheduler.MED_ON_TIME_CHANNEL
        channels += PostCallNotifier.CHANNEL_ID
        channels += PostCallNotifier.LEGACY_CHANNEL_ID
        val active = runCatching { manager.activeNotifications }.getOrNull() ?: return
        active.filter { it.notification.channelId in channels }.forEach {
            runCatching { manager.cancel(it.tag, it.id) }
        }
    }

    // ---------- 恢复/共享导入共用基础操作 ----------

    /** 1. 把 plan 内的头像字节先落到临时目录（不动现有头像）。 */
    private fun stageAvatars(plan: RestorePlan) {
        tmpDir.deleteRecursively()
        if (plan.avatars.isNotEmpty()) {
            tmpDir.mkdirs()
            plan.avatars.forEach { (name, bytes) -> File(tmpDir, name).writeBytes(bytes) }
        }
    }

    /**
     * 3. 数据库提交后换头像目录：先删旧目录，再 rename（失败退 copy+delete）。
     * 非原子：此处失败或进程被杀，数据库已提交但头像可能缺失；
     * 下次恢复时残留的临时目录会被 stageAvatars 先清掉。
     */
    private fun swapAvatarDir() {
        avatarDir.deleteRecursively()
        if (tmpDir.exists()) {
            if (!tmpDir.renameTo(avatarDir)) {
                tmpDir.copyRecursively(avatarDir, overwrite = true)
                tmpDir.deleteRecursively()
            }
        }
    }

    /**
     * 2. 依外键依赖顺序写回 plan 各表；须在清表后的同一事务里调用。
     * [personOf] 变换人物行（共享导入重设 is_self）；
     * [extraRelationships] 在关系写完后插入额外关系（共享导入补全父母）；
     * [includePrivate] 为 false 时不写自定义称呼与私密联系数据（共享导入）。
     */
    private suspend fun insertPlanTables(
        plan: RestorePlan,
        includePrivate: Boolean,
        personOf: (PersonEntity) -> PersonEntity,
        extraRelationships: suspend () -> Unit = {}
    ) {
        plan.persons.forEach { db.personDao().insert(personOf(it)) }
        plan.phones.forEach { db.phoneNumberDao().insert(it) }
        plan.relationships.forEach { db.relationshipDao().insert(it) }
        extraRelationships()
        plan.importantDates.forEach { db.importantDateDao().insert(it) }
        // 自定义称呼须在 persons 之后插入（FK 指向 persons）
        if (includePrivate) {
            plan.customTitles.forEach { db.customTitleDao().upsert(it) }
        }
        // 家庭事项同样依赖 persons；孕期在事项之前（事项可挂 pregnancy_id）
        if (includePrivate) {
            plan.pregnancies.forEach { (preg, babies) ->
                db.pregnancyDao().insertAll(listOf(preg))
                if (babies.isNotEmpty()) db.pregnancyBabyDao().insertAll(babies)
            }
            // 清单依赖 persons + pregnancies（person_id / pregnancy_id 外键）
            plan.checklists.forEach { (cl, items) ->
                db.checklistDao().insertAll(listOf(cl))
                if (items.isNotEmpty()) db.checklistItemDao().insertAll(items)
            }
            // 满月/百天另设日期依赖 persons（person_id 外键）
            if (plan.babyCelebrations.isNotEmpty()) {
                db.babyCelebrationDao().upsertAll(plan.babyCelebrations)
            }
            // 用药依赖 persons；时刻在用药之后、按人开关最后
            if (plan.medications.isNotEmpty()) {
                db.medicationDao().upsertAll(plan.medications.map { it.first })
                plan.medications.forEach { (_, times) ->
                    if (times.isNotEmpty()) db.medicationTimeDao().insertAll(times)
                }
            }
            // 旧备份只从原时刻还原计划，不能推断实际服用情况。
            val planned = plan.medPlans.map { it.medId }.toSet()
            val legacy = plan.medications.mapNotNull { (m, times) ->
                if (m.id in planned || times.isEmpty() || m.stoppedEpochDay != null) null
                else MedPlan(m.id, java.time.LocalDate.MIN.toEpochDay(), m.name, m.dose,
                    m.startEpochDay, m.courseDays?.let { m.startEpochDay + it - 1 },
                    times.size, times.map { it.minuteOfDay }.sorted().joinToString(","))
            }
            db.medDiaryDao().savePlans(plan.medPlans + legacy)
            db.medDiaryDao().saveEntries(plan.medEntries)
            if (plan.medPhotos.isNotEmpty()) db.medicationDao().insertPhotos(plan.medPhotos)
            if (plan.medicationPrefs.isNotEmpty()) {
                db.medicationPersonPrefsDao().upsertAll(plan.medicationPrefs)
            }
            // 「打电话要问的事」（私密：共享/碰一碰/合并不携带）
            if (plan.callQuestions.isNotEmpty()) {
                db.callQuestionDao().upsertAll(plan.callQuestions)
            }
        }
        plan.tasks.forEach { (task, offsets) ->
            db.familyTaskDao().insertAll(listOf(task))
            if (offsets.isNotEmpty()) db.familyTaskOffsetDao().insertAll(offsets)
        }
        // 事项完成历史（v25；私密：分享/碰一碰/合并绝不携带；外键依赖 persons）
        if (includePrivate && plan.taskCompletions.isNotEmpty()) {
            db.familyTaskCompletionDao().insertAllIgnore(plan.taskCompletions)
        }
        // 联系记录与计划（v8；依赖 persons，私密数据共享导入不携带）
        if (includePrivate) {
            plan.contactPlans.forEach { db.contactPlanDao().insertAll(listOf(it)) }
            plan.contactLogs.forEach { db.contactLogDao().insertAll(listOf(it)) }
            if (plan.personFacts.isNotEmpty()) db.personFactDao().insertAll(plan.personFacts)
            // 回家看看：指向不存在人物的成员丢弃（人物已在上方写回）
            val personIds = plan.persons.mapTo(HashSet()) { it.id }
            plan.homeVisits.forEach { h ->
                db.homeVisitPlanDao().insert(
                    io.github.xiaohaoz1.jiarenxia.data.db.HomeVisitPlanEntity(
                        id = h.id, intervalDays = h.intervalDays,
                        createdAt = h.createdAt, updatedAt = h.updatedAt))
                h.memberIds.distinct().filter { it in personIds }.forEach { pid ->
                    db.homeVisitMemberDao().insertAll(
                        listOf(io.github.xiaohaoz1.jiarenxia.data.db
                            .HomeVisitMemberEntity(planId = h.id, personId = pid)))
                }
            }
        }
        plan.prefs.forEach { (pref, offsets) ->
            db.reminderPreferenceDao().insert(pref)
            if (offsets.isNotEmpty()) db.reminderOffsetDao().insertAll(offsets)
        }
    }

    // ---------------- 碰一碰结为夫妻（FAMILY_AFFAIRS 第 10 节） ----------------

    /**
     * 碰一碰资料包：与共享文件相同的备份 JSON 结构（无加密、无头像、
     * 无私密模块、无设置），整体 Deflate 压缩后交给协议层加头分块。
     * [personOrigins] 本机人物 id → 当初收到它时的来源 id（配对映射
     * 反转而来）：对方借此把回环资料认回“本来就是我的人”，重复碰面
     * 不产生重复人物也不重复追问候选。
     * [personIds] 为 null 时包内是全部人物（结为夫妻原行为）；非 null 时
     * 只保留集合内人物——手机号/重要日期按 personId 过滤，关系只留两端
     * 都在集合内的（“互加亲人”的发送方圈选范围）。集合必须包含“我”。
     */
    suspend fun exportTapPayload(
        personOrigins: Map<String, String> = emptyMap(),
        personIds: Set<String>? = null
    ): ByteArray = withContext(Dispatchers.IO) {
        val snap = db.withTransaction { snapshotTables() }
        val allPersons = snap.persons
        val allPhones = snap.phones
        val allRels = snap.relationships
        val allDates = snap.dates
        val keep = personIds ?: allPersons.mapTo(HashSet()) { it.id }
        require(allPersons.firstOrNull { it.isSelf }?.id in keep) {
            "碰一碰资料包必须包含“我”"
        }
        val persons = allPersons.filter { it.id in keep }
        val phones = allPhones.filter { it.personId in keep }
        val rels = allRels.filter {
            it.sourcePersonId in keep && it.targetPersonId in keep
        }
        val dates = allDates.filter { it.personId in keep }
        val origins = personOrigins.filterKeys { it in keep }
        val zip = BackupJson.writeZip(
            persons = persons, phones = phones, relationships = rels,
            dates = dates, prefs = emptyList(), customTitles = emptyList(),
            tasks = emptyList(),
            settings = null, avatars = emptyMap(),
            createdAt = System.currentTimeMillis(),
            appVersion = BuildConfig.VERSION_NAME,
            purpose = "tap",
            sharedBy = persons.firstOrNull { it.isSelf }?.id,
            personOrigins = origins
        )
        deflate(zip)
    }

    /** RestorePlan → 合并用的对方快照（oid 来源标注随包携带）。 */
    fun mergeSnapshotOf(plan: RestorePlan) =
        io.github.xiaohaoz1.jiarenxia.domain.merge.SpouseMerge.Snapshot(
            persons = plan.persons, phones = plan.phones,
            relationships = plan.relationships, dates = plan.importantDates,
            origins = plan.personOrigins
        )

    /** 本机快照（合并输入）。 */
    suspend fun localMergeSnapshot() = withContext(Dispatchers.IO) {
        val snap = db.withTransaction { snapshotTables() }
        io.github.xiaohaoz1.jiarenxia.domain.merge.SpouseMerge.Snapshot(
            persons = snap.component1(), phones = snap.component2(),
            relationships = snap.component3(), dates = snap.component4()
        )
    }

    /**
     * 合并写入（碰一碰 / 共享“和我结为夫妻”共用）：与 importShare 同一事务
     * 风格——实体由 SpouseMerge 已构造好，这里只做插入与提醒标记清理。
     * [inTx] 在“同一事务”内追加写入（碰一碰配对记录与来源人物映射经此
     * 与家庭资料一起提交/回滚，杜绝半截提交）；挂起 DAO 调用在
     * withTransaction 内自动加入当前事务。
     */
    suspend fun importMerge(
        merge: io.github.xiaohaoz1.jiarenxia.domain.merge.SpouseMerge.MergePlan,
        inTx: suspend () -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        db.withTransaction {
            merge.newPersons.forEach { db.personDao().insert(it) }
            merge.newRelationships.forEach { db.relationshipDao().insert(it) }
            merge.newPhones.forEach { db.phoneNumberDao().insert(it) }
            merge.newDates.forEach { db.importantDateDao().insert(it) }
            inTx()
        }
        settings.clearReminderRunState()
    }

    // ---------------- 家人共享合并（FAMILY_AFFAIRS 16.4–16.7） ----------------

    /** RestorePlan → 通用合并引擎的对方一侧（prefs/offsets 展开为扁平列表）。 */
    fun familySideOf(plan: RestorePlan) =
        io.github.xiaohaoz1.jiarenxia.domain.merge.FamilyMerge.Side(
            persons = plan.persons, phones = plan.phones,
            relationships = plan.relationships, dates = plan.importantDates,
            prefs = plan.prefs.map { it.first },
            offsets = plan.prefs.flatMap { it.second }
        )

    /** 本机一侧快照（单读事务取全表，合并引擎输入）。 */
    suspend fun localFamilySide() = withContext(Dispatchers.IO) {
        db.withTransaction {
            io.github.xiaohaoz1.jiarenxia.domain.merge.FamilyMerge.Side(
                persons = db.personDao().getAll(),
                phones = db.phoneNumberDao().getAll(),
                relationships = db.relationshipDao().getAll(),
                dates = db.importantDateDao().getAllDates(),
                prefs = db.reminderPreferenceDao().getAll(),
                offsets = db.reminderOffsetDao().getAll()
            )
        }
    }

    /**
     * 通用合并写入（FAMILY_AFFAIRS 16.5 第 5 条：原子）。
     *
     * 顺序：先把 AvatarAdd 的头像字节以新文件名写入 filesDir/avatars
     * （"<本机人物 id>_<毫秒>_<序号>.jpg"，先 .tmp 再改名；**绝不覆盖或删除
     * 已有文件**）→ 单事务写库：新人物（avatarPath 用新路径）→ 人物字段
     * 改写 → 已认出人物的头像（updateAvatar 仅补空缺）→ 关系 → 手机号 →
     * 新日期 → 日期改写 → 提醒偏好 → 提前天数 → [inTx]。
     * 任何一步异常：删掉本次新写的头像文件，数据库事务回滚，原样抛出。
     * 成功后清提醒运行标记（同 importMerge）。
     */
    suspend fun importFamilyMerge(
        plan: io.github.xiaohaoz1.jiarenxia.domain.merge.FamilyMerge.Plan,
        /** 文件内头像：文件名（avatars/<名> 的名）→ 字节；缺字节的人物跳过。 */
        avatars: Map<String, ByteArray>,
        inTx: suspend () -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val written = ArrayList<File>()
        // 本机人物 id → "avatars/<名>"（新人物在插库时填入；已认出的走 updateAvatar）
        val pathByLocalId = HashMap<String, String>()
        try {
            plan.avatarAdds.forEachIndexed { i, add ->
                val bytes = avatars[add.remoteFileName] ?: return@forEachIndexed
                avatarDir.mkdirs()
                val name = add.localPersonId + "_" +
                    System.currentTimeMillis() + "_" + i + ".jpg"
                val dst = File(avatarDir, name)
                // 先写 .tmp 再改名；任何失败都保证 .tmp 不残留
                val tmp = File(avatarDir, name + ".tmp")
                try {
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(dst)) {
                        tmp.copyTo(dst, overwrite = false)
                    }
                } finally {
                    tmp.delete()
                }
                written += dst
                pathByLocalId[add.localPersonId] = "avatars/" + name
            }
            db.withTransaction {
                plan.newPersons.forEach {
                    db.personDao().insert(
                        it.copy(avatarPath = pathByLocalId[it.id]))
                }
                plan.personUpdates.forEach { db.personDao().update(it) }
                // 已认出且本机没头像的人补头像（只填 avatar_path）
                plan.avatarAdds.filter { !it.isNewPerson }.forEach { add ->
                    pathByLocalId[add.localPersonId]?.let {
                        db.personDao().updateAvatar(
                            add.localPersonId, it, System.currentTimeMillis())
                    }
                }
                plan.newRelationships.forEach {
                    db.relationshipDao().insert(it) }
                plan.newPhones.forEach { db.phoneNumberDao().insert(it) }
                plan.newDates.forEach { db.importantDateDao().insert(it) }
                plan.dateUpdates.forEach { db.importantDateDao().update(it) }
                plan.newPrefs.forEach { db.reminderPreferenceDao().insert(it) }
                if (plan.newOffsets.isNotEmpty()) {
                    db.reminderOffsetDao().insertAll(plan.newOffsets)
                }
                inTx()
            }
        } catch (e: Exception) {
            written.forEach { it.delete() }
            throw e
        }
        settings.clearReminderRunState()
    }

    private fun deflate(b: ByteArray): ByteArray {
        val bos = java.io.ByteArrayOutputStream()
        java.util.zip.DeflaterOutputStream(bos).use { it.write(b) }
        return bos.toByteArray()
    }

    /** Deflate 解压（接收端校验前）。 */
    fun inflatePayload(b: ByteArray): ByteArray =
        java.util.zip.InflaterInputStream(b.inputStream()).readBytes()

    /** 读取上限：超过直接判定为“文件过大”（FAMILY_AFFAIRS 9 接收加固）。 */
    private val maxFileBytes = 64L * 1024 * 1024

    private fun readBounded(input: InputStream): ByteArray {
        val buf = ByteArray(8192)
        val out = java.io.ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxFileBytes) {
                throw BackupCrypto.BackupFailure(BackupError.FileTooLarge)
            }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** 九表快照（供导出；v4 起含家庭事项两表）。 */
    private data class TableSnapshot(
        val persons: List<io.github.xiaohaoz1.jiarenxia.data.db.PersonEntity>,
        val phones: List<io.github.xiaohaoz1.jiarenxia.data.db.PhoneNumberEntity>,
        val relationships: List<io.github.xiaohaoz1.jiarenxia.data.db.RelationshipEntity>,
        val dates: List<io.github.xiaohaoz1.jiarenxia.data.db.ImportantDateEntity>,
        val prefs: List<io.github.xiaohaoz1.jiarenxia.data.db.ReminderPreferenceEntity>,
        val offsets: List<io.github.xiaohaoz1.jiarenxia.data.db.ReminderOffsetEntity>,
        val customTitles: List<io.github.xiaohaoz1.jiarenxia.data.db.CustomTitleEntity>,
        val tasks: List<io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskEntity>,
        val taskOffsets: List<io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskOffsetEntity>,
        val contactLogs: List<io.github.xiaohaoz1.jiarenxia.data.db.ContactLogEntity>,
        val contactPlans: List<io.github.xiaohaoz1.jiarenxia.data.db.ContactPlanEntity>,
        val personFacts: List<io.github.xiaohaoz1.jiarenxia.data.db.PersonFactEntity>,
        val homeVisits: List<HomeVisitBackup>,
        val pregnancies: List<io.github.xiaohaoz1.jiarenxia.data.db
            .PregnancyEntity>,
        val pregnancyBabies: List<io.github.xiaohaoz1.jiarenxia.data.db
            .PregnancyBabyEntity>,
        val checklists: List<io.github.xiaohaoz1.jiarenxia.data.db
            .ChecklistEntity>,
        val checklistItems: List<io.github.xiaohaoz1.jiarenxia.data.db
            .ChecklistItemEntity>,
        val babyCelebrations: List<io.github.xiaohaoz1.jiarenxia.data.db
            .BabyCelebrationEntity>,
        val medications: List<io.github.xiaohaoz1.jiarenxia.data.db
            .MedicationEntity>,
        val medicationTimes: List<io.github.xiaohaoz1.jiarenxia.data.db
            .MedicationTimeEntity>,
        val medicationPrefs: List<io.github.xiaohaoz1.jiarenxia.data.db
            .MedicationPersonPrefsEntity>,
        val callQuestions: List<io.github.xiaohaoz1.jiarenxia.data.db
            .CallQuestionEntity>,
        val taskCompletions: List<io.github.xiaohaoz1.jiarenxia.data.db
            .FamilyTaskCompletionEntity>,
        val medPhotos: List<MedicationPhotoEntity>,
        val medPlans: List<MedPlan>,
        val medEntries: List<MedEntry>
    )
}
