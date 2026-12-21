package io.github.xiaohaoz1.jiarenxia.data.settings

import android.content.Context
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

/** 家庭首页本机显示偏好（常用家人顺序、折叠覆盖、查看全部至亲）的 DataStore 持久化。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FamilyHomeSettingsTest {

    private lateinit var store: androidx.datastore.core.DataStore<Preferences>
    private lateinit var repo: SettingsRepositoryImpl
    private lateinit var file: File

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        file = File(context.filesDir, "family_home_test_" + System.nanoTime() + ".preferences_pb")
        store = PreferenceDataStoreFactory.create(produceFile = { file })
        repo = SettingsRepositoryImpl(store)
    }

    @After
    fun tearDown() { file.delete() }

    @Test
    fun 默认无置顶无折叠覆盖() = runBlocking {
        assertTrue(repo.familyFavoriteIds.first().isEmpty())
        assertTrue(repo.familyGroupExpandedOverrides.first().isEmpty())
        assertFalse(repo.familyCoreShowAll.first())
    }

    @Test
    fun 常用家人顺序持久化并支持添加移除移动() = runBlocking {
        repo.addFamilyFavorite("a")
        repo.addFamilyFavorite("b")
        repo.addFamilyFavorite("c")
        assertEquals(listOf("a", "b", "c"), repo.familyFavoriteIds.first())
        // 重复添加移到末尾
        repo.addFamilyFavorite("a")
        assertEquals(listOf("b", "c", "a"), repo.familyFavoriteIds.first())
        repo.moveFamilyFavorite("a", -1)
        assertEquals(listOf("b", "a", "c"), repo.familyFavoriteIds.first())
        repo.moveFamilyFavorite("b", -1) // 越界保持不动
        assertEquals(listOf("b", "a", "c"), repo.familyFavoriteIds.first())
        repo.moveFamilyFavorite("b", 1)
        assertEquals(listOf("a", "b", "c"), repo.familyFavoriteIds.first())
        repo.removeFamilyFavorite("b")
        assertEquals(listOf("a", "c"), repo.familyFavoriteIds.first())
        repo.removeFamilyFavorite("不存在")
        assertEquals(listOf("a", "c"), repo.familyFavoriteIds.first())
        // 重新订阅仍是落库后的顺序
        assertEquals(listOf("a", "c"), repo.familyFavoriteIds.first())
    }

    @Test
    fun 折叠覆盖按分组覆盖并持久化() = runBlocking {
        repo.setFamilyGroupExpanded("core", false)
        repo.setFamilyGroupExpanded("other:PATERNAL", true)
        repo.setFamilyGroupExpanded("deceased", true)
        assertEquals(
            mapOf("core" to false, "other:PATERNAL" to true, "deceased" to true),
            repo.familyGroupExpandedOverrides.first()
        )
        // 同键再次设置会覆盖旧值
        repo.setFamilyGroupExpanded("core", true)
        assertEquals(
            mapOf("core" to true, "other:PATERNAL" to true, "deceased" to true),
            repo.familyGroupExpandedOverrides.first()
        )
    }

    @Test
    fun 查看全部至亲持久化并在清空时重置() = runBlocking {
        repo.setFamilyCoreShowAll(true)
        assertTrue(repo.familyCoreShowAll.first())
        repo.addFamilyFavorite("p1")
        repo.setFamilyGroupExpanded("core", false)
        repo.clear()
        assertTrue(repo.familyFavoriteIds.first().isEmpty())
        assertTrue(repo.familyGroupExpandedOverrides.first().isEmpty())
        assertFalse(repo.familyCoreShowAll.first())
    }

    @Test
    fun 编码解码对空白重复和坏条目稳健() {
        assertEquals(listOf("a", "b"), decodeFamilyFavoriteIds(" a \n\nb\na "))
        assertEquals(emptyList<String>(), decodeFamilyFavoriteIds(null))
        assertEquals(
            mapOf("core" to false, "other:PATERNAL" to true),
            decodeFamilyGroupExpandedOverrides(
                setOf("core=0", "other:PATERNAL=1", "坏条目", "=1", "x=2")
            )
        )
        assertEquals(
            setOf("core=1", "x=0"),
            encodeFamilyGroupExpandedOverrides(mapOf("core" to true, "x" to false))
        )
    }
}
