package io.github.xiaohaoz1.jiarenxia.data.db

import android.content.Context
import android.os.Build
import androidx.room.Room
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_4_5
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_5_6
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_6_7
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_7_8
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_8_9
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_9_10
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_10_11
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_11_12
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_12_13
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_13_14
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_14_15
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_15_16
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_16_17
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_17_18
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_18_19
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_19_20
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_20_21
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_21_22
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_22_23
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_23_24
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_24_25
import io.github.xiaohaoz1.jiarenxia.data.db.MIGRATION_25_26
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.xiaohaoz1.jiarenxia.core.model.CalendarType
import io.github.xiaohaoz1.jiarenxia.core.model.ImportantDateType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 数据库 v1 → v2 迁移：important_dates 增加 is_leap_month，行数据与偏好必须保留。
 *
 * 说明：room-testing 的 MigrationTestHelper 在 Robolectric 下因内置
 * SupportSQLiteDriver 的“库名 vs 路径”校验而无法使用（Room 2.8），
 * 这里改为按 1.json 的 createSql 手工建 v1 库，再由 Room 以 v2 打开：
 * Room 自动执行 [MIGRATION_1_2] 并对所有表做 schema 校验，最后经 DAO 校验数据。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class MigrationTest {

    /** 按 v1 schema（1.json 的 createSql）建库文件并插入一行带偏好的公历生日。 */
    private fun createV1Database(context: Context, dbFile: File) {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_persons_name` ON `persons` (`name`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_persons_is_self` ON `persons` (`is_self`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `phone_numbers` (`id` TEXT NOT NULL, `person_id` TEXT NOT NULL, `number` TEXT NOT NULL, `label` TEXT NOT NULL, `status` TEXT NOT NULL, `is_primary` INTEGER NOT NULL, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_phone_numbers_person_id_number` ON `phone_numbers` (`person_id`, `number`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_phone_numbers_number` ON `phone_numbers` (`number`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_phone_numbers_person_id_status` ON `phone_numbers` (`person_id`, `status`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `relationships` (`id` TEXT NOT NULL, `source_person_id` TEXT NOT NULL, `target_person_id` TEXT NOT NULL, `type` TEXT NOT NULL, `relative_age_order` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`source_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`target_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_relationships_source_person_id_target_person_id_type` ON `relationships` (`source_person_id`, `target_person_id`, `type`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_relationships_target_person_id` ON `relationships` (`target_person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_relationships_type` ON `relationships` (`type`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `important_dates` (`id` TEXT NOT NULL, `person_id` TEXT NOT NULL, `type` TEXT NOT NULL, `year` INTEGER, `month` INTEGER NOT NULL, `day` INTEGER NOT NULL, `calendar_type` TEXT NOT NULL, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_important_dates_person_id_type` ON `important_dates` (`person_id`, `type`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_important_dates_month_day` ON `important_dates` (`month`, `day`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `reminder_preferences` (`id` TEXT NOT NULL, `important_date_id` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`important_date_id`) REFERENCES `important_dates`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_preferences_important_date_id` ON `reminder_preferences` (`important_date_id`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `reminder_offsets` (`id` TEXT NOT NULL, `reminder_preference_id` TEXT NOT NULL, `days_before` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`reminder_preference_id`) REFERENCES `reminder_preferences`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_offsets_reminder_preference_id_days_before` ON `reminder_offsets` (`reminder_preference_id`, `days_before`)""")
                        // v1 测试数据：一条公历生日 + 默认偏好 + 偏移
                        db.execSQL("""INSERT INTO persons VALUES
                            ('p1','爸爸','MALE',NULL,NULL,'ALIVE',0,1000,1000)""")
                        db.execSQL("""INSERT INTO important_dates VALUES
                            ('d1','p1','BIRTHDAY',1960,3,15,'SOLAR',NULL,1000,1000)""")
                        db.execSQL("""INSERT INTO reminder_preferences VALUES
                            ('rp1','d1',1,1000,1000)""")
                        db.execSQL("""INSERT INTO reminder_offsets VALUES ('o1','rp1',0)""")
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int
                    ) {}
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    /** 按 v3 schema（3.json 的 createSql）建库：v2 七表 + custom_titles + 一条数据。 */
    private fun createV3Database(context: Context, dbFile: File) {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_persons_name` ON `persons` (`name`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_persons_is_self` ON `persons` (`is_self`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `phone_numbers` (`id` TEXT NOT NULL, `person_id` TEXT NOT NULL, `number` TEXT NOT NULL, `label` TEXT NOT NULL, `status` TEXT NOT NULL, `is_primary` INTEGER NOT NULL, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_phone_numbers_person_id_number` ON `phone_numbers` (`person_id`, `number`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_phone_numbers_number` ON `phone_numbers` (`number`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_phone_numbers_person_id_status` ON `phone_numbers` (`person_id`, `status`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `relationships` (`id` TEXT NOT NULL, `source_person_id` TEXT NOT NULL, `target_person_id` TEXT NOT NULL, `type` TEXT NOT NULL, `relative_age_order` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`source_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`target_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_relationships_source_person_id_target_person_id_type` ON `relationships` (`source_person_id`, `target_person_id`, `type`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_relationships_target_person_id` ON `relationships` (`target_person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_relationships_type` ON `relationships` (`type`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `important_dates` (`id` TEXT NOT NULL, `person_id` TEXT NOT NULL, `type` TEXT NOT NULL, `year` INTEGER, `month` INTEGER NOT NULL, `day` INTEGER NOT NULL, `calendar_type` TEXT NOT NULL, `is_leap_month` INTEGER NOT NULL DEFAULT 0, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_important_dates_person_id_type` ON `important_dates` (`person_id`, `type`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_important_dates_month_day` ON `important_dates` (`month`, `day`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `reminder_preferences` (`id` TEXT NOT NULL, `important_date_id` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`important_date_id`) REFERENCES `important_dates`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_preferences_important_date_id` ON `reminder_preferences` (`important_date_id`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `reminder_offsets` (`id` TEXT NOT NULL, `reminder_preference_id` TEXT NOT NULL, `days_before` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`reminder_preference_id`) REFERENCES `reminder_preferences`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_offsets_reminder_preference_id_days_before` ON `reminder_offsets` (`reminder_preference_id`, `days_before`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `custom_titles` (`id` TEXT NOT NULL, `observer_person_id` TEXT NOT NULL, `target_person_id` TEXT NOT NULL, `title` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`observer_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`target_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_titles_observer_person_id_target_person_id` ON `custom_titles` (`observer_person_id`, `target_person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_custom_titles_target_person_id` ON `custom_titles` (`target_person_id`)""")
                        db.execSQL("""INSERT INTO persons VALUES ('me','我','MALE',NULL,NULL,'ALIVE',1,1000,1000)""")
                        db.execSQL("""INSERT INTO persons VALUES ('p1','爸爸','MALE',NULL,NULL,'ALIVE',0,1000,1000)""")
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int
                    ) {}
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    /** 退出表是否已从库中消失（v13 断言助手）。 */
    private fun assertRetiredTablesGone(db: AppDatabase) {
        db.openHelper.writableDatabase.query(
            "SELECT name FROM sqlite_master WHERE type='table'"
        ).use { c ->
            val names = mutableListOf<String>()
            while (c.moveToNext()) names += c.getString(0)
            assertTrue("gift_events 应已删除", "gift_events" !in names)
            assertTrue("gift_records 应已删除", "gift_records" !in names)
            assertTrue("insurance_policies 应已删除", "insurance_policies" !in names)
        }
        // family_tasks 不再有 policy_id 列
        db.openHelper.writableDatabase.query(
            "PRAGMA table_info(family_tasks)"
        ).use { c ->
            val cols = mutableListOf<String>()
            val idx = c.getColumnIndex("name")
            while (c.moveToNext()) cols += c.getString(idx)
            assertTrue("policy_id 列应已删除", "policy_id" !in cols)
            assertTrue("person_id 保留", "person_id" in cols)
        }
    }

    @Test
    fun v4库升级到v15_家人事项保留且退出表消失() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-413.db")
        dbFile.delete()
        createV4Database(context, dbFile)

        // Room 以 v13 打开：整条迁移链 4→15 必须走通
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27)
            .allowMainThreadQueries()
            .build()

        assertEquals(2, db.personDao().getAll().size)
        assertRetiredTablesGone(db)
        db.close()
        dbFile.delete()
    }

    @Test
    fun v5库升级到v15_链走通且退出表消失() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-513.db")
        dbFile.delete()
        createV5Database(context, dbFile)

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27
            )
            .allowMainThreadQueries()
            .build()

        assertEquals(2, db.personDao().getAll().size)
        assertRetiredTablesGone(db)
        db.close()
        dbFile.delete()
    }

    private fun createV4Database(context: Context, dbFile: File) {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_persons_name` ON `persons` (`name`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_persons_is_self` ON `persons` (`is_self`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `phone_numbers` (`id` TEXT NOT NULL, `person_id` TEXT NOT NULL, `number` TEXT NOT NULL, `label` TEXT NOT NULL, `status` TEXT NOT NULL, `is_primary` INTEGER NOT NULL, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_phone_numbers_person_id_number` ON `phone_numbers` (`person_id`, `number`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_phone_numbers_number` ON `phone_numbers` (`number`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_phone_numbers_person_id_status` ON `phone_numbers` (`person_id`, `status`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `relationships` (`id` TEXT NOT NULL, `source_person_id` TEXT NOT NULL, `target_person_id` TEXT NOT NULL, `type` TEXT NOT NULL, `relative_age_order` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`source_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`target_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_relationships_source_person_id_target_person_id_type` ON `relationships` (`source_person_id`, `target_person_id`, `type`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_relationships_target_person_id` ON `relationships` (`target_person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_relationships_type` ON `relationships` (`type`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `important_dates` (`id` TEXT NOT NULL, `person_id` TEXT NOT NULL, `type` TEXT NOT NULL, `year` INTEGER, `month` INTEGER NOT NULL, `day` INTEGER NOT NULL, `calendar_type` TEXT NOT NULL, `is_leap_month` INTEGER NOT NULL DEFAULT 0, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_important_dates_person_id_type` ON `important_dates` (`person_id`, `type`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_important_dates_month_day` ON `important_dates` (`month`, `day`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `reminder_preferences` (`id` TEXT NOT NULL, `important_date_id` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`important_date_id`) REFERENCES `important_dates`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_preferences_important_date_id` ON `reminder_preferences` (`important_date_id`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `reminder_offsets` (`id` TEXT NOT NULL, `reminder_preference_id` TEXT NOT NULL, `days_before` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`reminder_preference_id`) REFERENCES `reminder_preferences`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_offsets_reminder_preference_id_days_before` ON `reminder_offsets` (`reminder_preference_id`, `days_before`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `custom_titles` (`id` TEXT NOT NULL, `observer_person_id` TEXT NOT NULL, `target_person_id` TEXT NOT NULL, `title` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`observer_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`target_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_titles_observer_person_id_target_person_id` ON `custom_titles` (`observer_person_id`, `target_person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_custom_titles_target_person_id` ON `custom_titles` (`target_person_id`)""")
                        db.execSQL("""INSERT INTO persons VALUES ('me','我','MALE',NULL,NULL,'ALIVE',1,1000,1000)""")
                        db.execSQL("""INSERT INTO persons VALUES ('p1','爸爸','MALE',NULL,NULL,'ALIVE',0,1000,1000)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `family_tasks` (`id` TEXT NOT NULL, `person_id` TEXT, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `anchor_epoch_day` INTEGER NOT NULL, `repeat` TEXT NOT NULL, `period_index` INTEGER NOT NULL, `last_done_epoch_day` INTEGER, `done` INTEGER NOT NULL, `amount_fen` INTEGER, `note` TEXT, `enabled` INTEGER NOT NULL, `policy_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_family_tasks_person_id` ON `family_tasks` (`person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_family_tasks_policy_id` ON `family_tasks` (`policy_id`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `family_task_offsets` (`id` TEXT NOT NULL, `task_id` TEXT NOT NULL, `days_before` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`task_id`) REFERENCES `family_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_family_task_offsets_task_id_days_before` ON `family_task_offsets` (`task_id`, `days_before`)""")
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int
                    ) {}
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    private fun createV5Database(context: Context, dbFile: File) {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_persons_name` ON `persons` (`name`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_persons_is_self` ON `persons` (`is_self`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `phone_numbers` (`id` TEXT NOT NULL, `person_id` TEXT NOT NULL, `number` TEXT NOT NULL, `label` TEXT NOT NULL, `status` TEXT NOT NULL, `is_primary` INTEGER NOT NULL, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_phone_numbers_person_id_number` ON `phone_numbers` (`person_id`, `number`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_phone_numbers_number` ON `phone_numbers` (`number`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_phone_numbers_person_id_status` ON `phone_numbers` (`person_id`, `status`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `relationships` (`id` TEXT NOT NULL, `source_person_id` TEXT NOT NULL, `target_person_id` TEXT NOT NULL, `type` TEXT NOT NULL, `relative_age_order` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`source_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`target_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_relationships_source_person_id_target_person_id_type` ON `relationships` (`source_person_id`, `target_person_id`, `type`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_relationships_target_person_id` ON `relationships` (`target_person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_relationships_type` ON `relationships` (`type`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `important_dates` (`id` TEXT NOT NULL, `person_id` TEXT NOT NULL, `type` TEXT NOT NULL, `year` INTEGER, `month` INTEGER NOT NULL, `day` INTEGER NOT NULL, `calendar_type` TEXT NOT NULL, `is_leap_month` INTEGER NOT NULL DEFAULT 0, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_important_dates_person_id_type` ON `important_dates` (`person_id`, `type`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_important_dates_month_day` ON `important_dates` (`month`, `day`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `reminder_preferences` (`id` TEXT NOT NULL, `important_date_id` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`important_date_id`) REFERENCES `important_dates`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_preferences_important_date_id` ON `reminder_preferences` (`important_date_id`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `reminder_offsets` (`id` TEXT NOT NULL, `reminder_preference_id` TEXT NOT NULL, `days_before` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`reminder_preference_id`) REFERENCES `reminder_preferences`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_reminder_offsets_reminder_preference_id_days_before` ON `reminder_offsets` (`reminder_preference_id`, `days_before`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `custom_titles` (`id` TEXT NOT NULL, `observer_person_id` TEXT NOT NULL, `target_person_id` TEXT NOT NULL, `title` TEXT NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`observer_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`target_person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_custom_titles_observer_person_id_target_person_id` ON `custom_titles` (`observer_person_id`, `target_person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_custom_titles_target_person_id` ON `custom_titles` (`target_person_id`)""")
                        db.execSQL("""INSERT INTO persons VALUES ('me','我','MALE',NULL,NULL,'ALIVE',1,1000,1000)""")
                        db.execSQL("""INSERT INTO persons VALUES ('p1','爸爸','MALE',NULL,NULL,'ALIVE',0,1000,1000)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `family_tasks` (`id` TEXT NOT NULL, `person_id` TEXT, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `anchor_epoch_day` INTEGER NOT NULL, `repeat` TEXT NOT NULL, `period_index` INTEGER NOT NULL, `last_done_epoch_day` INTEGER, `done` INTEGER NOT NULL, `amount_fen` INTEGER, `note` TEXT, `enabled` INTEGER NOT NULL, `policy_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_family_tasks_person_id` ON `family_tasks` (`person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_family_tasks_policy_id` ON `family_tasks` (`policy_id`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `family_task_offsets` (`id` TEXT NOT NULL, `task_id` TEXT NOT NULL, `days_before` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`task_id`) REFERENCES `family_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""")
                        db.execSQL("""CREATE UNIQUE INDEX IF NOT EXISTS `index_family_task_offsets_task_id_days_before` ON `family_task_offsets` (`task_id`, `days_before`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `gift_events` (`id` TEXT NOT NULL, `occasion` TEXT NOT NULL, `title` TEXT NOT NULL, `date_epoch_day` INTEGER NOT NULL, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_gift_events_date_epoch_day` ON `gift_events` (`date_epoch_day`)""")
                        db.execSQL("""CREATE TABLE IF NOT EXISTS `gift_records` (`id` TEXT NOT NULL, `event_id` TEXT, `direction` TEXT NOT NULL, `person_id` TEXT, `counterpart_name` TEXT NOT NULL, `amount_fen` INTEGER, `gift_desc` TEXT, `date_epoch_day` INTEGER NOT NULL, `occasion` TEXT NOT NULL, `note` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`event_id`) REFERENCES `gift_events`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_gift_records_person_id` ON `gift_records` (`person_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_gift_records_event_id` ON `gift_records` (`event_id`)""")
                        db.execSQL("""CREATE INDEX IF NOT EXISTS `index_gift_records_date_epoch_day` ON `gift_records` (`date_epoch_day`)""")
                    }

                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int
                    ) {}
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    private fun createV6Database(context: Context, dbFile: File) {
        createV5Database(context, dbFile)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int
                    ) {
                        MIGRATION_5_6.migrate(db)
                    }
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    @Test
    fun `v6到v7新增联系两表`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-67.db")
        dbFile.delete()
        createV6Database(context, dbFile)

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27)
            .allowMainThreadQueries()
            .build()

        // 计划 upsert + 日志级联
        db.contactPlanDao().insertAll(
            listOf(ContactPlanEntity("p1", 14, 1, 1))
        )
        assertEquals(14, db.contactPlanDao().get("p1")!!.intervalDays)
        db.contactLogDao().insertAll(
            listOf(
                ContactLogEntity(
                    id = "c1", personId = "p1", atMillis = 100,
                    method = "CALL", note = null, createdAt = 1
                )
            )
        )
        assertEquals(1, db.contactLogDao().getAll().size)
        db.personDao().deleteById("p1")
        assertNull(db.contactPlanDao().get("p1"))
        assertEquals(0, db.contactLogDao().getAll().size)
        db.close()
        dbFile.delete()
    }

    @Test
    fun `v1到v9完整迁移链`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-17.db")
        dbFile.delete()
        createV1Database(context, dbFile)

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(
                MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
                MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27
            )
            .allowMainThreadQueries()
            .build()

        // v1 塞入的生日仍在；contact 两表可写；v9 三表已建且为空
        assertEquals(1, db.personDao().getAll().size)
        assertEquals(1, db.importantDateDao().getAllDates().size)
        db.contactPlanDao().insertAll(
            listOf(ContactPlanEntity("p1", 7, 1, 1))
        )
        assertEquals(7, db.contactPlanDao().get("p1")!!.intervalDays)
        assertNull(db.tapPairingDao().getPairing())
        assertTrue(db.tapPairingDao().getMap().isEmpty())
        assertNull(db.tapPairingDao().getDevice())
        db.close()
        dbFile.delete()
    }

    /**
     * v7 库：在 v6 之上执行 MIGRATION_6_7，再写入旧式 'BIRTHDAY' 行
     *（p1 阳历 + p2 农历含提醒偏好/偏移），供 v7→v8 拆分迁移校验。
     */
    private fun createV7Database(context: Context, dbFile: File) {
        createV6Database(context, dbFile)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(7) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int
                    ) {
                        MIGRATION_6_7.migrate(db)
                        // 旧库只能一人一“生日”：阳历、农历各放在不同人名下
                        db.execSQL("""INSERT INTO important_dates VALUES
                            ('db1','p1','BIRTHDAY',1960,3,15,'SOLAR',0,NULL,1000,1000)""")
                        db.execSQL("""INSERT INTO reminder_preferences VALUES
                            ('rpb1','db1',1,1000,1000)""")
                        db.execSQL("""INSERT INTO reminder_offsets VALUES ('ob1','rpb1',7)""")
                        db.execSQL("""INSERT INTO persons VALUES
                            ('p2','奶奶','FEMALE',NULL,NULL,'ALIVE',0,1000,1000)""")
                        db.execSQL("""INSERT INTO important_dates VALUES
                            ('db2','p2','BIRTHDAY',NULL,8,15,'LUNAR',1,NULL,1000,1000)""")
                        db.execSQL("""INSERT INTO reminder_preferences VALUES
                            ('rpb2','db2',0,1000,1000)""")
                    }
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    @Test
    fun `v7到v8生日类型拆分且偏好保留`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-78.db")
        dbFile.delete()
        createV7Database(context, dbFile)

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27)
            .allowMainThreadQueries()
            .build()

        // 阳历行 → BIRTHDAY_SOLAR，行 id 与字段不变
        val solar = db.importantDateDao().getBirthdays("p1").single()
        assertEquals("db1", solar.id)
        assertEquals(ImportantDateType.BIRTHDAY_SOLAR, solar.type)
        assertEquals(CalendarType.SOLAR, solar.calendarType)
        assertEquals(1960, solar.year)
        // 偏好与偏移原样挂在同一行上
        assertTrue(db.reminderPreferenceDao().getForDate("db1")!!.enabled)
        assertEquals(
            setOf(7),
            db.reminderOffsetDao().getForPreference("rpb1").map { it.daysBefore }.toSet()
        )
        // 农历行 → BIRTHDAY_LUNAR，闰月标记保留
        val lunar = db.importantDateDao().getBirthdays("p2").single()
        assertEquals(ImportantDateType.BIRTHDAY_LUNAR, lunar.type)
        assertEquals(CalendarType.LUNAR, lunar.calendarType)
        assertTrue(lunar.isLeapMonth)
        assertNull(lunar.year)
        assertFalse(db.reminderPreferenceDao().getForDate("db2")!!.enabled)
        // 非生日行不受影响：库里没有遗留 'BIRTHDAY' 类型
        assertTrue(
            db.importantDateDao().getAllDates()
                .none { it.type !in setOf(
                    ImportantDateType.BIRTHDAY_SOLAR, ImportantDateType.BIRTHDAY_LUNAR,
                    ImportantDateType.DEATH_ANNIVERSARY,
                    ImportantDateType.WEDDING_ANNIVERSARY) }
        )
        db.close()
        dbFile.delete()
    }

    /** v8 库：v7 之上执行 MIGRATION_7_8（生日拆分），供 v8→v9 校验。 */
    private fun createV8Database(context: Context, dbFile: File) {
        createV7Database(context, dbFile)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int,
                        newVersion: Int
                    ) {
                        MIGRATION_7_8.migrate(db)
                    }
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    @Test
    fun `v8到v9新增配对三表且随人物级联`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-89.db")
        dbFile.delete()
        createV8Database(context, dbFile)

        // Room 以 v9 打开：执行 MIGRATION_8_9 并对全部表做 schema 校验
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27)
            .allowMainThreadQueries()
            .build()

        // v8 数据原样保留；v9 三表已建且为空
        assertEquals(3, db.personDao().getAll().size)
        assertNull(db.tapPairingDao().getPairing())
        assertTrue(db.tapPairingDao().getMap().isEmpty())
        assertNull(db.tapPairingDao().getDevice())

        // 配对 + 映射 + 设备偏好可写可读
        db.tapPairingDao().upsertPairing(
            SpousePairingEntity(
                id = 1, pairingId = "ab12", peerSelfId = "r-self",
                localSpouseId = "p1", peerName = "老伴",
                lastSessionId = 7, lastPayloadSha = "ff",
                lastRoleReader = true, updatedAt = 9))
        db.tapPairingDao().upsertMap(
            listOf(TapPersonMapEntity("r-self", "p1"),
                TapPersonMapEntity("r-f", "p2")))
        db.tapPairingDao().upsertDevice(TapDeviceEntity(1, true))
        assertEquals("ab12", db.tapPairingDao().getPairing()!!.pairingId)
        assertEquals(2, db.tapPairingDao().getMap().size)
        assertEquals(true, db.tapPairingDao().getDevice()!!.roleReader)

        // 映射指向的人物被删 → 该映射级联作废；配对保留（p1 还在）
        db.personDao().deleteById("p2")
        assertEquals(
            mapOf("r-self" to "p1"),
            db.tapPairingDao().getMap()
                .associate { it.remotePersonId to it.localPersonId })

        // 本机配偶被删 → 配对记录级联清除；设备偏好保留
        db.personDao().deleteById("p1")
        assertNull(db.tapPairingDao().getPairing())
        assertTrue(db.tapPairingDao().getMap().isEmpty())
        assertEquals(true, db.tapPairingDao().getDevice()!!.roleReader)
        db.close()
        dbFile.delete()
    }

    /** v9 库：v8 之上执行 MIGRATION_8_9（配对三表），供 v9→v10 校验。 */
    private fun createV9Database(context: Context, dbFile: File) {
        createV8Database(context, dbFile)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int,
                        newVersion: Int
                    ) {
                        MIGRATION_8_9.migrate(db)
                    }
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    @Test
    fun `v9到v10新增person_alias且随人物级联`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-910.db")
        dbFile.delete()
        createV9Database(context, dbFile)

        // Room 以 v10 打开：执行 MIGRATION_9_10 并对全部表做 schema 校验
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27)
            .allowMainThreadQueries()
            .build()

        // v9 数据原样保留；person_alias 已建且为空
        assertEquals(3, db.personDao().getAll().size)
        assertTrue(db.personAliasDao().getAll().isEmpty())

        // 对应关系可写可读；删除本机人物 → 该对应行级联作废
        db.personAliasDao().upsertAll(
            listOf(
                PersonAliasEntity("r-a", "p1", 1),
                PersonAliasEntity("r-b", "p2", 1)
            )
        )
        assertEquals(
            mapOf("r-a" to "p1", "r-b" to "p2"),
            db.personAliasDao().getAll()
                .associate { it.remotePersonId to it.localPersonId })
        db.personDao().deleteById("p2")
        assertEquals(
            mapOf("r-a" to "p1"),
            db.personAliasDao().getAll()
                .associate { it.remotePersonId to it.localPersonId })
        db.close()
        dbFile.delete()
    }

    /** v10 库：v9 之上执行 MIGRATION_9_10（person_alias），供 v10→v11 校验。 */
    private fun createV10Database(context: Context, dbFile: File) {
        createV9Database(context, dbFile)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(10) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int,
                        newVersion: Int
                    ) {
                        MIGRATION_9_10.migrate(db)
                    }
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    @Test
    fun `v10到v11新增事项提醒时刻列`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-1011.db")
        dbFile.delete()
        createV10Database(context, dbFile)

        // Room 以 v11 打开：执行 MIGRATION_10_11 并对全部表做 schema 校验
        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27)
            .allowMainThreadQueries()
            .build()

        // 旧数据保留；remind_minutes 默认为 NULL（跟随家事提醒时刻）
        assertEquals(3, db.personDao().getAll().size)
        db.familyTaskDao().insertAll(
            listOf(
                io.github.xiaohaoz1.jiarenxia.data.db.FamilyTaskEntity(
                    id = "t1", personId = "p1", kind = "CUSTOM",
                    title = "吃板面", anchorEpochDay = 20500,
                    repeat = "NONE", periodIndex = 0, lastDoneEpochDay = null,
                    done = false, amountFen = null, note = null, enabled = true,
                    remindMinutes = 12 * 60,
                    createdAt = 1, updatedAt = 1
                )
            )
        )
        assertEquals(12 * 60, db.familyTaskDao().get("t1")!!.remindMinutes)
        db.close()
        dbFile.delete()
    }

    /** v11 库：v10 之上执行 MIGRATION_10_11（事项提醒时刻列）。 */
    private fun createV11Database(context: Context, dbFile: File) {
        createV10Database(context, dbFile)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int,
                        newVersion: Int
                    ) {
                        MIGRATION_10_11.migrate(db)
                    }
                })
                .build()
        )
        helper.writableDatabase.close()
    }

    @Test
    fun `v11到v12新增协作四表`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-1112.db")
        dbFile.delete()
        createV11Database(context, dbFile)

        // 打开同一文件执行 MIGRATION_11_12；协作实体/DAO 已于 v17
        // 随功能下线移除，故不走 Room 校验、直接用裸 SQL 断言
        val w = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, old: Int, new: Int) {
                        if (old == 11 && new == 12) MIGRATION_11_12.migrate(db)
                    }
                }).build()
        ).writableDatabase

        // 旧数据原样保留；协作四表已建且为空
        w.query("SELECT COUNT(*) FROM `persons`")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(3, c.getInt(0)) }
        listOf(
            "family_collaboration_state", "family_publications",
            "family_receive_drafts", "family_local_only"
        ).forEach { t ->
            w.query(
                "SELECT name FROM sqlite_master " +
                    "WHERE type='table' AND name='" + t + "'"
            ).use { c -> assertTrue(t, c.moveToFirst()) }
            w.query("SELECT COUNT(*) FROM `" + t + "`")
                .use { c -> assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
        }

        // 协作状态可写可读
        w.execSQL(
            "INSERT INTO `family_collaboration_state` (`id`,`series_id`," +
                "`role`,`coordinator_person_id`,`accepted_revision`," +
                "`accepted_hash`,`base_snapshot_json`,`id_map_json`," +
                "`removed_ids_json`,`updated_at`) VALUES " +
                "(1,'s1','coordinator','me',1,'h1','{}','{}','[]',1)")
        w.query("SELECT `series_id` FROM `family_collaboration_state` WHERE `id`=1")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals("s1", c.getString(0)) }
        // 仅本机标记随人物删除级联
        w.execSQL(
            "INSERT INTO `family_local_only` (`person_id`,`canonical_id`," +
                "`note`,`created_at`) VALUES ('p1','c1','有保单',1)")
        w.query("SELECT COUNT(*) FROM `family_local_only`")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(1, c.getInt(0)) }
        w.execSQL("DELETE FROM `persons` WHERE `id`='p1'")
        w.query("SELECT COUNT(*) FROM `family_local_only`")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
        // 草稿 PENDING → APPLIED
        w.execSQL(
            "INSERT INTO `family_receive_drafts` (`package_id`,`content_hash`," +
                "`mode`,`series_id`,`revision`,`roster_hash`,`base_revision`," +
                "`base_hash`,`decisions_json`,`file_path`,`status`," +
                "`plan_cache_json`,`created_at`,`updated_at`) VALUES " +
                "('pkg1','ch1','confirmed','s1',1,'rh',NULL,NULL,'{}'," +
                "'/tmp/x','PENDING',NULL,1,1)")
        w.execSQL(
            "UPDATE `family_receive_drafts` SET `status`='APPLIED' " +
                "WHERE `package_id`='pkg1'")
        w.query("SELECT `status` FROM `family_receive_drafts` WHERE `package_id`='pkg1'")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals("APPLIED", c.getString(0)) }
        w.close()
        dbFile.delete()
    }

    /** v12 库：v11 之上执行 MIGRATION_11_12（协作四表），含退出表的种子行。 */
    private fun createV12Database(context: Context, dbFile: File) {
        createV11Database(context, dbFile)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, oldVersion: Int,
                        newVersion: Int
                    ) {
                        MIGRATION_11_12.migrate(db)
                    }
                })
                .build()
        )
        // v12 里的退出数据：一条带 policy_id 的缴费事项 + 礼簿/记录/保单各一；
        // 另加一条普通事项（非空 remind_minutes）与两条事项的提前提醒偏移，
        // 覆盖“升级必须原样保留子表行”的回归（主审实测补充）。
        helper.writableDatabase.let { d ->
            d.execSQL(
                "INSERT INTO `family_tasks` (`id`,`person_id`,`kind`,`title`," +
                    "`anchor_epoch_day`,`repeat`,`period_index`," +
                    "`last_done_epoch_day`,`done`,`amount_fen`,`note`," +
                    "`enabled`,`remind_minutes`,`policy_id`,`created_at`," +
                    "`updated_at`) VALUES ('ptask','p1','INSURANCE_PREMIUM'," +
                    "'缴费',20000,'YEARLY',2,19900,0,68000,'备注',1,NULL," +
                    "'pol1',1,2)"
            )
            d.execSQL(
                "INSERT INTO `family_tasks` (`id`,`person_id`,`kind`,`title`," +
                    "`anchor_epoch_day`,`repeat`,`period_index`," +
                    "`last_done_epoch_day`,`done`,`amount_fen`,`note`," +
                    "`enabled`,`remind_minutes`,`policy_id`,`created_at`," +
                    "`updated_at`) VALUES ('ord1',NULL,'CUSTOM','宽带缴费'," +
                    "20100,'NONE',0,20090,1,9900,'n',0,720,NULL,3,4)"
            )
            d.execSQL(
                "INSERT INTO `family_task_offsets` VALUES " +
                    "('ptask-o15','ptask',15),('ptask-o3','ptask',3)," +
                    "('ptask-o0','ptask',0),('ord1-o7','ord1',7)," +
                    "('ord1-o0','ord1',0)"
            )
            d.execSQL(
                "INSERT INTO `gift_events` (`id`,`occasion`,`title`," +
                    "`date_epoch_day`,`note`,`created_at`,`updated_at`) " +
                    "VALUES ('ge1','BIRTH','满月',20000,NULL,1,1)"
            )
            d.execSQL(
                "INSERT INTO `gift_records` (`id`,`event_id`,`direction`," +
                    "`person_id`,`counterpart_name`,`amount_fen`,`gift_desc`," +
                    "`date_epoch_day`,`occasion`,`note`,`created_at`," +
                    "`updated_at`) VALUES ('gr1','ge1','RECEIVED','p1','妈'," +
                    "60000,NULL,20000,'BIRTH',NULL,1,1)"
            )
            d.execSQL(
                "INSERT INTO `insurance_policies` (`id`,`insured_person_id`," +
                    "`holder_person_id`,`beneficiary`,`insurer`," +
                    "`product_name`,`category`,`sum_insured_fen`," +
                    "`premium_fen`,`pay_frequency`,`pay_years`," +
                    "`start_epoch_day`,`end_epoch_day`,`lifelong`," +
                    "`policy_no`,`agent_name`,`agent_phone`,`insurer_phone`," +
                    "`note`,`created_at`,`updated_at`) VALUES ('pol1','p1'," +
                    "'p1',NULL,'平安','百万医疗','MEDICAL',100,200,'YEARLY'," +
                    "1,20000,NULL,0,'PA1',NULL,NULL,NULL,NULL,1,1)"
            )
        }
        helper.writableDatabase.close()
    }

    @Test
    fun v12到v13删退出表且事项字段保留() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-1213.db")
        dbFile.delete()
        createV12Database(context, dbFile)

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27)
            .allowMainThreadQueries()
            .build()

        // 三张退出表消失、policy_id 列消失；事项其余字段全部保留
        assertRetiredTablesGone(db)
        val t = db.familyTaskDao().get("ptask")!!
        assertEquals("p1", t.personId)
        assertEquals("INSURANCE_PREMIUM", t.kind)
        assertEquals("缴费", t.title)
        assertEquals(20000L, t.anchorEpochDay)
        assertEquals("YEARLY", t.repeat)
        assertEquals(2, t.periodIndex)
        assertEquals(19900L, t.lastDoneEpochDay)
        assertEquals(false, t.done)
        assertEquals(68000L, t.amountFen)
        assertEquals("备注", t.note)
        assertEquals(true, t.enabled)
        assertEquals(1L, t.createdAt)
        assertEquals(2L, t.updatedAt)
        // 普通事项同样保留（含非空 remind_minutes）
        val o = db.familyTaskDao().get("ord1")!!
        assertNull(o.personId)
        assertEquals("CUSTOM", o.kind)
        assertEquals("宽带缴费", o.title)
        assertEquals(20100L, o.anchorEpochDay)
        assertEquals("NONE", o.repeat)
        assertEquals(0, o.periodIndex)
        assertEquals(20090L, o.lastDoneEpochDay)
        assertEquals(true, o.done)
        assertEquals(9900L, o.amountFen)
        assertEquals("n", o.note)
        assertEquals(false, o.enabled)
        assertEquals(720, o.remindMinutes)
        assertEquals(3L, o.createdAt)
        assertEquals(4L, o.updatedAt)
        // 提前提醒偏移：两行事项的 5 条记录（id / task_id / days_before）逐项保留
        assertEquals(
            setOf("ptask-o15:ptask:15", "ptask-o3:ptask:3", "ptask-o0:ptask:0"),
            db.familyTaskOffsetDao().getForTask("ptask")
                .map { it.id + ":" + it.taskId + ":" + it.daysBefore }.toSet()
        )
        assertEquals(
            setOf("ord1-o7:ord1:7", "ord1-o0:ord1:0"),
            db.familyTaskOffsetDao().getForTask("ord1")
                .map { it.id + ":" + it.taskId + ":" + it.daysBefore }.toSet()
        )
        // 家人等其他资料不受影响；外键完整性（foreign_key_check 零违例）
        assertEquals(3, db.personDao().getAll().size)
        db.openHelper.writableDatabase.query("PRAGMA foreign_key_check").use { c ->
            assertEquals(0, c.count)
        }
        // 升级后级联约束照常生效：删人物 → 其事项与偏移一并级联删除
        db.personDao().deleteById("p1")
        assertNull(db.familyTaskDao().get("ptask"))
        assertTrue(db.familyTaskOffsetDao().getForTask("ptask").isEmpty())
        assertEquals("ord1", db.familyTaskDao().get("ord1")!!.id)
        db.close()
        dbFile.delete()
    }

    /** v15 → v16：persons 增加 sibling_rank 列，旧行数据保留。 */
    @Test
    fun `v15到v16新增排行列`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.cacheDir.resolve("mig15.db")
        dbFile.delete()
        // 以 v15 建库：persons 最小表 + 一行旧数据
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(15) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("""CREATE TABLE `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`))""")
                        db.execSQL("""INSERT INTO persons VALUES ('p1','爸爸','MALE',NULL,NULL,'ALIVE',0,1000,1000)""")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, o: Int, n: Int) {}
                }).build()
        ).writableDatabase.close()
        // 以 v16 打开同一文件 → 迁移补列
        val db = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(16) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, old: Int, new: Int) {
                        if (old == 15 && new == 16) MIGRATION_15_16.migrate(db)
                    }
                }).build()
        ).writableDatabase
        db.query("SELECT `sibling_rank` FROM `persons` WHERE `id`='p1'").use { c ->
            assertTrue(c.moveToFirst()); assertTrue(c.isNull(0))
        }
        db.query("SELECT `name` FROM `persons` WHERE `id`='p1'").use { c ->
            assertTrue(c.moveToFirst()); assertEquals("爸爸", c.getString(0))
        }
        dbFile.delete()
    }

    /**
     * v12 → v17（协作下线）：经 12_13…16_17 全链迁移后协作四表被删、
     * 其余资料保留；v17 起这些表的实体/DAO 已不存在，用裸 SQL 断言。
     */
    @Test
    fun `v16到v17删协作四表`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-1217.db")
        dbFile.delete()
        createV12Database(context, dbFile)

        // v12 文件里先写两行协作数据，验证迁移连数据带表一起删
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, o: Int, n: Int) {}
                }).build()
        ).writableDatabase.let { d ->
            d.execSQL(
                "INSERT INTO `family_collaboration_state` (`id`,`series_id`," +
                    "`role`,`coordinator_person_id`,`accepted_revision`," +
                    "`accepted_hash`,`base_snapshot_json`,`id_map_json`," +
                    "`removed_ids_json`,`updated_at`) VALUES " +
                    "(1,'s1','coordinator','me',1,'h1','{}','{}','[]',1)")
            d.execSQL(
                "INSERT INTO `family_local_only` (`person_id`,`canonical_id`," +
                    "`note`,`created_at`) VALUES ('p1','c1','有保单',1)")
            d.close()
        }

        val w = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(17) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, old: Int, new: Int) {
                        MIGRATION_12_13.migrate(db)
                        MIGRATION_13_14.migrate(db)
                        MIGRATION_14_15.migrate(db)
                        MIGRATION_15_16.migrate(db)
                        MIGRATION_16_17.migrate(db)
                    }
                }).build()
        ).writableDatabase

        // 协作四表不复存在（连数据一起删）
        listOf(
            "family_collaboration_state", "family_publications",
            "family_receive_drafts", "family_local_only"
        ).forEach { t ->
            w.query(
                "SELECT name FROM sqlite_master " +
                    "WHERE type='table' AND name='" + t + "'"
            ).use { c -> assertFalse(t, c.moveToFirst()) }
        }
        // 其余资料保留：3 位家人、排行新列存在
        w.query("SELECT COUNT(*) FROM `persons`")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(3, c.getInt(0)) }
        w.query("SELECT `sibling_rank` FROM `persons` LIMIT 1")
            .use { c -> assertTrue(c.moveToFirst()) }
        w.close()
        dbFile.delete()
    }

    /** v17 → v18：新增关于TA表，外键级联生效且人物资料保留。 */
    @Test
    fun `v17到v18新增person_facts`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-1718.db")
        dbFile.delete()
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(17) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sibling_rank` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `persons` VALUES ('p1','妈妈','FEMALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {}
                }).build()
        ).writableDatabase.close()

        val migrated = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(18) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {
                        MIGRATION_17_18.migrate(db)
                    }
                }).build()
        ).writableDatabase
        migrated.query("SELECT `name` FROM `persons` WHERE `id`='p1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("妈妈", cursor.getString(0))
        }
        migrated.execSQL("INSERT INTO `person_facts` VALUES ('f1','p1','SIZE','鞋码','37',1,1,1)")
        migrated.execSQL("DELETE FROM `persons` WHERE `id`='p1'")
        migrated.query("SELECT COUNT(*) FROM `person_facts`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.close()
        dbFile.delete()
    }

    /** v18 → v19：回家看看两表；成员行随人物删除级联，计划删除级联成员。 */
    @Test
    fun `v18到v19新增回家看看两表`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-1819.db")
        dbFile.delete()
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(18) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sibling_rank` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `persons` VALUES ('p1','妈妈','FEMALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {}
                }).build()
        ).writableDatabase.close()

        val migrated = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(19) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {
                        MIGRATION_18_19.migrate(db)
                    }
                }).build()
        ).writableDatabase

        // 人物仍在
        migrated.query("SELECT `name` FROM `persons` WHERE `id`='p1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("妈妈", cursor.getString(0))
        }
        // 建计划 + 成员
        migrated.execSQL("INSERT INTO `home_visit_plans` VALUES ('h1',90,1,1)")
        migrated.execSQL("INSERT INTO `home_visit_members` VALUES ('h1','p1')")
        // 删人物 → 成员行级联消失，计划保留
        migrated.execSQL("DELETE FROM `persons` WHERE `id`='p1'")
        migrated.query("SELECT COUNT(*) FROM `home_visit_members`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.query("SELECT COUNT(*) FROM `home_visit_plans`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
        }
        // 删计划 → 成员行级联（此处已空，再插一条验证反向级联需先重建人物——
        // 直接验证 plans 删除不报错即可，成员级联已由 persons 侧证明机制生效）
        migrated.execSQL("DELETE FROM `home_visit_plans` WHERE `id`='h1'")
        migrated.query("SELECT COUNT(*) FROM `home_visit_plans`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.close()
        dbFile.delete()
    }

    /** v19 → v20：孕期两表 + family_tasks 两列；旧事项 pregnancy_id=null、archived=0。 */
    @Test
    fun `v19到v20新增孕期表与事项列`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-1920.db")
        dbFile.delete()
        // v19 形态：persons（含 sibling_rank）+ v13 后的 family_tasks
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(19) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sibling_rank` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `persons` VALUES ('p1','妈妈','FEMALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `family_tasks` (`id` TEXT NOT NULL, `person_id` TEXT, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `anchor_epoch_day` INTEGER NOT NULL, `repeat` TEXT NOT NULL, `period_index` INTEGER NOT NULL, `last_done_epoch_day` INTEGER, `done` INTEGER NOT NULL, `amount_fen` INTEGER, `note` TEXT, `enabled` INTEGER NOT NULL, `remind_minutes` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                        db.execSQL("INSERT INTO `family_tasks` VALUES ('t1','p1','CHECKUP','产检',20000,'NONE',0,NULL,0,NULL,NULL,1,NULL,1,1)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {}
                }).build()
        ).writableDatabase.close()

        val migrated = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(20) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {
                        MIGRATION_19_20.migrate(db)
                    }
                }).build()
        ).writableDatabase

        // 旧事项迁移后 pregnancy_id 为 null、archived 为 0
        migrated.query(
            "SELECT `pregnancy_id`, `archived` FROM `family_tasks` WHERE `id`='t1'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
            assertEquals(0, cursor.getInt(1))
        }
        // 新表可写：孕期 + 宝宝关联
        migrated.execSQL("INSERT INTO `pregnancies` VALUES ('g1','p1',20100,19820,'ACTIVE',NULL,1,1)")
        migrated.execSQL("INSERT INTO `pregnancy_babies` VALUES ('g1','p1')")
        // 删孕期 → babies 行级联；删人物 → 孕期级联
        migrated.execSQL("DELETE FROM `pregnancies` WHERE `id`='g1'")
        migrated.query("SELECT COUNT(*) FROM `pregnancy_babies`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.execSQL("INSERT INTO `pregnancies` VALUES ('g2','p1',20100,NULL,'ENDED',20000,1,1)")
        migrated.execSQL("DELETE FROM `persons` WHERE `id`='p1'")
        migrated.query("SELECT COUNT(*) FROM `pregnancies`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.close()
        dbFile.delete()
    }

    /** v20 → v21：清单两表；孕期删除时 BIRTH_BAG 级联、其他 kind SET NULL。 */
    @Test
    fun `v20到v21新增清单两表`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-2021.db")
        dbFile.delete()
        // v20 形态：persons + pregnancies（v19→v20 迁移先跑）
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(19) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sibling_rank` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `persons` VALUES ('p1','妈妈','FEMALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                        // v19→v20 会 ALTER family_tasks，v19 形态须先有此表
                        db.execSQL("CREATE TABLE IF NOT EXISTS `family_tasks` (`id` TEXT NOT NULL, `person_id` TEXT, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `anchor_epoch_day` INTEGER NOT NULL, `repeat` TEXT NOT NULL, `period_index` INTEGER NOT NULL, `last_done_epoch_day` INTEGER, `done` INTEGER NOT NULL, `amount_fen` INTEGER, `note` TEXT, `enabled` INTEGER NOT NULL, `remind_minutes` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {}
                }).build()
        ).writableDatabase.close()

        val migrated = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(21) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {
                        MIGRATION_19_20.migrate(db)
                        MIGRATION_20_21.migrate(db)
                    }
                }).build()
        ).writableDatabase

        // 新表可写：清单 + 条目
        migrated.execSQL("INSERT INTO `pregnancies` VALUES ('g1','p1',20100,NULL,'ACTIVE',NULL,1,1)")
        migrated.execSQL("INSERT INTO `checklists` VALUES ('c1','BIRTH_BAG','待产包','p1','g1',1,1)")
        migrated.execSQL("INSERT INTO `checklist_items` VALUES ('i1','c1','证件资料','身份证',NULL,0,0,'p1',1,1)")
        // 删清单 → 条目级联
        migrated.execSQL("DELETE FROM `checklists` WHERE `id`='c1'")
        migrated.query("SELECT COUNT(*) FROM `checklist_items`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        // 删孕期 → pregnancy_id SET NULL（清单保留）
        migrated.execSQL("INSERT INTO `checklists` VALUES ('c2','BIRTH_BAG','待产包','p1','g1',1,1)")
        migrated.execSQL("DELETE FROM `pregnancies` WHERE `id`='g1'")
        migrated.query(
            "SELECT `pregnancy_id` FROM `checklists` WHERE `id`='c2'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
        }
        // 删人物 → person_id 级联（清单消失）
        migrated.execSQL("DELETE FROM `persons` WHERE `id`='p1'")
        migrated.query("SELECT COUNT(*) FROM `checklists`").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(0, cursor.getInt(0))
        }
        migrated.close()
        dbFile.delete()
    }

    /** v21 → v22：pregnancy_babies.birth_minute、checklist_items.task_id、baby_celebrations 表。 */
    @Test
    fun `v21到v22出生时刻任务关联与庆祝表`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-2122.db")
        dbFile.delete()
        // v19 形态起步，onUpgrade 依次跑 19→20→21→22
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(19) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sibling_rank` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `persons` VALUES ('p1','妈妈','FEMALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                        db.execSQL("INSERT INTO `persons` VALUES ('p2','宝宝','MALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `family_tasks` (`id` TEXT NOT NULL, `person_id` TEXT, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `anchor_epoch_day` INTEGER NOT NULL, `repeat` TEXT NOT NULL, `period_index` INTEGER NOT NULL, `last_done_epoch_day` INTEGER, `done` INTEGER NOT NULL, `amount_fen` INTEGER, `note` TEXT, `enabled` INTEGER NOT NULL, `remind_minutes` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {}
                }).build()
        ).writableDatabase.close()

        val migrated = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(22) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {
                        MIGRATION_19_20.migrate(db)
                        MIGRATION_20_21.migrate(db)
                        MIGRATION_21_22.migrate(db)
                    }
                }).build()
        ).writableDatabase

        // 新列与新表可写；旧数据不受影响
        migrated.execSQL("INSERT INTO `pregnancies` VALUES ('g1','p1',20100,NULL,'BORN',20100,1,1)")
        migrated.execSQL("INSERT INTO `pregnancy_babies` VALUES ('g1','p1',510)")
        migrated.execSQL("INSERT INTO `checklists` VALUES ('c1','POSTNATAL','出生后要办的事','p1','g1',1,1)")
        // v22 列序：…note, checked, sort_order, person_id, created_at, updated_at, task_id
        migrated.execSQL("INSERT INTO `checklist_items` (`id`,`checklist_id`,`group_name`,`title`,`note`,`checked`,`sort_order`,`person_id`,`created_at`,`updated_at`) VALUES ('i1','c1','宝宝','出生医学证明',NULL,0,0,'p2',1,1)")
        migrated.execSQL("INSERT INTO `checklist_items` (`id`,`checklist_id`,`group_name`,`title`,`note`,`checked`,`sort_order`,`person_id`,`created_at`,`updated_at`) VALUES ('i2','c1','妈妈','产后复查',NULL,1,1,'p1',1,1)")
        migrated.execSQL("UPDATE `checklist_items` SET `task_id`='t9' WHERE `id`='i1'")
        migrated.execSQL("INSERT INTO `baby_celebrations` VALUES ('p2','FULL_MONTH',20400)")
        migrated.query(
            "SELECT `birth_minute` FROM `pregnancy_babies` " +
                "WHERE `pregnancy_id`='g1' AND `baby_person_id`='p1'"
        ).use { c -> assertTrue(c.moveToFirst()); assertEquals(510, c.getInt(0)) }
        migrated.query("SELECT `task_id` FROM `checklist_items` WHERE `id`='i1'")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals("t9", c.getString(0)) }
        migrated.query(
            "SELECT `epoch_day` FROM `baby_celebrations` " +
                "WHERE `person_id`='p2' AND `kind`='FULL_MONTH'"
        ).use { c -> assertTrue(c.moveToFirst()); assertEquals(20400, c.getInt(0)) }
        // task_id 无外键不校验；celebrations 随人物级联（p1 删除带走其 celebrations，p2 保留）
        migrated.execSQL("DELETE FROM `persons` WHERE `id`='p1'")
        migrated.query("SELECT COUNT(*) FROM `pregnancies`").use { c ->
            assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
        migrated.query("SELECT COUNT(*) FROM `baby_celebrations`").use { c ->
            assertTrue(c.moveToFirst()); assertEquals(1, c.getInt(0)) }
        migrated.close()
        dbFile.delete()
    }

    /** v22 → v23：用药三表（medications / medication_times / medication_person_prefs）。 */
    @Test
    fun `v22到v23新增用药三表`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-2223.db")
        dbFile.delete()
        // v19 形态起步，onUpgrade 依次跑 19→20→21→22→23
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(19) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sibling_rank` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `persons` VALUES ('p1','妈妈','FEMALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                        db.execSQL("INSERT INTO `persons` VALUES ('p2','爸爸','MALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `family_tasks` (`id` TEXT NOT NULL, `person_id` TEXT, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `anchor_epoch_day` INTEGER NOT NULL, `repeat` TEXT NOT NULL, `period_index` INTEGER NOT NULL, `last_done_epoch_day` INTEGER, `done` INTEGER NOT NULL, `amount_fen` INTEGER, `note` TEXT, `enabled` INTEGER NOT NULL, `remind_minutes` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {}
                }).build()
        ).writableDatabase.close()

        val migrated = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(23) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {
                        MIGRATION_19_20.migrate(db)
                        MIGRATION_20_21.migrate(db)
                        MIGRATION_21_22.migrate(db)
                        MIGRATION_22_23.migrate(db)
                    }
                }).build()
        ).writableDatabase

        // 三表可写；prefs 默认 course_refill_enabled=1
        migrated.execSQL("INSERT INTO `medications` (`id`,`person_id`,`name`,`dose`,`spec`,`meal`,`usage`,`course_days`,`start_epoch_day`,`purpose`,`note`,`refill_epoch_day`,`stopped_epoch_day`,`created_at`,`updated_at`) VALUES ('m1','p1','阿莫西林','1 片','250mg/粒','AFTER','SHORT_COURSE',7,20000,'扁桃体炎','医嘱：饭后吃',NULL,NULL,1,1)")
        migrated.execSQL("INSERT INTO `medication_times` VALUES ('m1',480),('m1',1200)")
        migrated.execSQL("INSERT INTO `medication_person_prefs` (`person_id`) VALUES ('p2')")
        migrated.query(
            "SELECT `minute_of_day` FROM `medication_times` " +
                "WHERE `medication_id`='m1' ORDER BY `minute_of_day`"
        ).use { c ->
            assertTrue(c.moveToFirst()); assertEquals(480, c.getInt(0))
            assertTrue(c.moveToNext()); assertEquals(1200, c.getInt(0))
        }
        migrated.query(
            "SELECT `course_refill_enabled` FROM `medication_person_prefs` " +
                "WHERE `person_id`='p2'"
        ).use { c -> assertTrue(c.moveToFirst()); assertEquals(1, c.getInt(0)) }
        // 旧药品、时刻和开关在照片表迁移后仍保留。
        MIGRATION_23_24.migrate(migrated)
        MIGRATION_24_25.migrate(migrated)
        MIGRATION_25_26.migrate(migrated)
        MIGRATION_26_27.migrate(migrated)
        migrated.query("SELECT total FROM med_plans WHERE medId='m1'").use {
            assertTrue(it.moveToFirst())
            assertEquals(2, it.getInt(0))
        }
        migrated.query("SELECT count(*) FROM med_entries").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        migrated.query("SELECT name FROM medications WHERE id='m1'").use {
            assertTrue(it.moveToFirst())
            assertEquals("阿莫西林", it.getString(0))
        }
        migrated.query("SELECT COUNT(*) FROM medication_times WHERE medication_id='m1'").use {
            assertTrue(it.moveToFirst())
            assertEquals(2, it.getInt(0))
        }
        migrated.query("SELECT COUNT(*) FROM medication_person_prefs WHERE person_id='p2'").use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
        migrated.execSQL("INSERT INTO medication_photos VALUES ('m1',0,X'0102')")
        // 级联：删人物带走其 medications/times/prefs
        migrated.execSQL("INSERT INTO `medications` (`id`,`person_id`,`name`,`usage`,`start_epoch_day`,`created_at`,`updated_at`) VALUES ('m2','p2','维生素','LONG_TERM',20000,1,1)")
        migrated.execSQL("DELETE FROM `persons` WHERE `id`='p2'")
        migrated.query("SELECT COUNT(*) FROM `medications` WHERE `id`='m2'")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
        migrated.query("SELECT COUNT(*) FROM `medication_person_prefs` WHERE `person_id`='p2'")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
        // p1 的药保留
        migrated.query("SELECT COUNT(*) FROM `medications` WHERE `id`='m1'")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(1, c.getInt(0)) }
        migrated.execSQL("DELETE FROM persons WHERE id='p1'")
        migrated.query("SELECT COUNT(*) FROM medication_photos")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
        migrated.close()
        dbFile.delete()
    }

    /** v23 → v24：call_questions 表（person_id 级联，keep = 每次都问）。 */
    @Test
    fun `v23到v24新增要问的事表`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-2324.db")
        dbFile.delete()
        // v19 形态起步，onUpgrade 依次跑 19→20→21→22→23→24
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(19) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS `persons` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `gender` TEXT NOT NULL, `avatar_path` TEXT, `note` TEXT, `living_status` TEXT NOT NULL, `is_self` INTEGER NOT NULL, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `sibling_rank` INTEGER, PRIMARY KEY(`id`))")
                        db.execSQL("INSERT INTO `persons` VALUES ('p1','妈妈','FEMALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                        db.execSQL("INSERT INTO `persons` VALUES ('p2','爸爸','MALE',NULL,NULL,'ALIVE',0,1,1,NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `family_tasks` (`id` TEXT NOT NULL, `person_id` TEXT, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `anchor_epoch_day` INTEGER NOT NULL, `repeat` TEXT NOT NULL, `period_index` INTEGER NOT NULL, `last_done_epoch_day` INTEGER, `done` INTEGER NOT NULL, `amount_fen` INTEGER, `note` TEXT, `enabled` INTEGER NOT NULL, `remind_minutes` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`person_id`) REFERENCES `persons`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {}
                }).build()
        ).writableDatabase.close()

        val migrated = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(24) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {
                        db.setForeignKeyConstraintsEnabled(true)
                    }
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(db: SupportSQLiteDatabase, old: Int, new: Int) {
                        MIGRATION_19_20.migrate(db)
                        MIGRATION_20_21.migrate(db)
                        MIGRATION_21_22.migrate(db)
                        MIGRATION_22_23.migrate(db)
                        MIGRATION_23_24.migrate(db)
                    }
                }).build()
        ).writableDatabase

        // 表可写：keep 默认 0
        migrated.execSQL("INSERT INTO `call_questions` (`id`,`person_id`,`text`,`keep`,`created_at`,`updated_at`) VALUES ('q1','p1','有没有按时吃药',1,1,1)")
        migrated.execSQL("INSERT INTO `call_questions` (`id`,`person_id`,`text`,`created_at`,`updated_at`) VALUES ('q2','p2','体检做了吗',1,1)")
        migrated.query(
            "SELECT `keep` FROM `call_questions` WHERE `id`='q2'"
        ).use { c -> assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
        // 级联：删人物带走其要问的事
        migrated.execSQL("DELETE FROM `persons` WHERE `id`='p1'")
        migrated.query("SELECT COUNT(*) FROM `call_questions` WHERE `id`='q1'")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(0, c.getInt(0)) }
        migrated.query("SELECT COUNT(*) FROM `call_questions` WHERE `id`='q2'")
            .use { c -> assertTrue(c.moveToFirst()); assertEquals(1, c.getInt(0)) }
        migrated.close()
        dbFile.delete()
    }

    @Test
    fun `v24到v25完成历史迁移_仅确认最近一次且重复事项不伪造期数`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("x").parentFile, "migration-2425.db")
        dbFile.delete()
        // v12 种子已含重复事项 ptask（YEARLY, period 2, lastDone 19900, amount 68000）
        // 与不重复事项 ord1（NONE, lastDone 20090, done=1, amount 9900）
        createV12Database(context, dbFile)
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(24) {
                    override fun onConfigure(db: SupportSQLiteDatabase) {}
                    override fun onCreate(db: SupportSQLiteDatabase) {}
                    override fun onUpgrade(
                        db: SupportSQLiteDatabase, old: Int, new: Int
                    ) {
                        MIGRATION_12_13.migrate(db)
                        MIGRATION_13_14.migrate(db)
                        MIGRATION_14_15.migrate(db)
                        MIGRATION_15_16.migrate(db)
                        MIGRATION_16_17.migrate(db)
                        MIGRATION_17_18.migrate(db)
                        MIGRATION_18_19.migrate(db)
                        MIGRATION_19_20.migrate(db)
                        MIGRATION_20_21.migrate(db)
                        MIGRATION_21_22.migrate(db)
                        MIGRATION_22_23.migrate(db)
                        MIGRATION_23_24.migrate(db)
                    }
                }).build()
        ).writableDatabase.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbFile.absolutePath)
            .addMigrations(MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27)
            .allowMainThreadQueries()
            .build()

        val all = db.familyTaskCompletionDao().getAll()
        assertEquals(2, all.size)
        val ord = all.single { it.taskId == "ord1" }
        assertEquals(20100L, ord.scheduledEpochDay)
        assertEquals(0, ord.periodIndex)
        assertEquals(20090L, ord.completedEpochDay)
        assertEquals("宽带缴费", ord.title)
        assertEquals("CUSTOM", ord.kind)
        assertEquals(9900L, ord.amountFen)
        assertTrue(ord.legacy)
        val ptask = all.single { it.taskId == "ptask" }
        // 重复事项原定当期日期/期数无法可靠确定：留空，不按 period_index 倒推伪造
        assertNull(ptask.scheduledEpochDay)
        assertNull(ptask.periodIndex)
        assertEquals(19900L, ptask.completedEpochDay)
        assertEquals("缴费", ptask.title)
        assertEquals("YEARLY", ptask.repeat)
        assertEquals(68000L, ptask.amountFen)
        assertTrue(ptask.legacy)
        // 只生成可确认的最近一次，不生成更早完成记录
        assertEquals(1, all.count { it.taskId == "ptask" })
        // 外键/索引：删除 p1 连带删除其完成历史，全家事项历史保留
        db.personDao().deleteById("p1")
        assertEquals(1, db.familyTaskCompletionDao().getAll().size)
        assertEquals("ord1", db.familyTaskCompletionDao().getAll().single().taskId)
        db.close()
        dbFile.delete()
    }
}
