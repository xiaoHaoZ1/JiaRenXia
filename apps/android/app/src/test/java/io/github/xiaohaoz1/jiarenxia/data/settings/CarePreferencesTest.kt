package io.github.xiaohaoz1.jiarenxia.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 本机 DataStore 中的主动关怀偏好：全局开关、逐人不提醒、逐人暂缓与清理。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CarePreferencesTest {

    private lateinit var store: DataStore<Preferences>
    private lateinit var repo: SettingsRepositoryImpl
    private lateinit var file: File

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        file = File(context.filesDir, "care_prefs_test_" + System.nanoTime() + ".preferences_pb")
        store = PreferenceDataStoreFactory.create(produceFile = { file })
        repo = SettingsRepositoryImpl(store)
    }

    @After
    fun tearDown() { file.delete() }

    @Test
    fun 三态偏好持久化与清理() = runBlocking {
        // 默认：主动关怀开启，无排除，无暂缓
        assertTrue(repo.careEnabled.first())
        assertTrue(repo.careExcludedPersonIds.first().isEmpty())
        assertTrue(repo.careDeferredUntil.first().isEmpty())

        repo.setCareEnabled(false)
        repo.setCareExcluded("mom", true)
        repo.setCareExcluded("dad", true)
        repo.setCareExcluded("dad", false)
        repo.deferCare("mom", 100L)
        repo.deferCare("dad", 200L)

        assertFalse(repo.careEnabled.first())
        assertEquals(setOf("mom"), repo.careExcludedPersonIds.first())
        assertEquals(mapOf("mom" to 100L, "dad" to 200L), repo.careDeferredUntil.first())

        // 清理无效人物偏好（删除人物/导入后名册变化）
        repo.pruneCarePreferences(setOf("dad"))
        assertTrue(repo.careExcludedPersonIds.first().isEmpty())
        assertEquals(mapOf("dad" to 200L), repo.careDeferredUntil.first())

        // 清理单个人物的全部偏好
        repo.setCareExcluded("dad", true)
        repo.clearCarePreferences("dad")
        assertTrue(repo.careExcludedPersonIds.first().isEmpty())
        assertTrue(repo.careDeferredUntil.first().isEmpty())

        // 清空全部数据（设置清空）一并清掉
        repo.setCareEnabled(false)
        repo.setCareExcluded("mom", true)
        repo.deferCare("mom", 300L)
        repo.clear()
        assertTrue(repo.careEnabled.first())
        assertTrue(repo.careExcludedPersonIds.first().isEmpty())
        assertTrue(repo.careDeferredUntil.first().isEmpty())
    }
}
