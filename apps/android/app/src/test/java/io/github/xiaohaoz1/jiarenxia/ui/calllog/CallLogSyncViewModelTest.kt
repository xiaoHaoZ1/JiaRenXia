package io.github.xiaohaoz1.jiarenxia.ui.calllog

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogApplyOutcome
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogAutoSyncOutcome
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogPreviewOutcome
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSource
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncRepository
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncScheduler
import io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncStore
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallDirection
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncCandidate
import io.github.xiaohaoz1.jiarenxia.domain.calllog.CallLogSyncPreview
import io.github.xiaohaoz1.jiarenxia.domain.calllog.SystemCallRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class CallLogSyncViewModelTest {

    private class TestDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences
        ): Preferences {
            val next = transform(state.value)
            state.value = next
            return next
        }
    }

    private class FakeSource : CallLogSource {
        override suspend fun hasPermission() = true
        override suspend fun readSince(sinceMillis: Long): List<SystemCallRecord> = emptyList()
    }

    private class FakeRepo(
        private val store: CallLogSyncStore,
        var granted: Boolean = false
    ) : CallLogSyncRepository {
        var preview: CallLogSyncPreview = CallLogSyncPreview(
            30, 0, emptyList(), emptyList(), 2, 3, 1, 0
        )
        var applyCalls = 0
        var applyOutcome = CallLogApplyOutcome(1, 2, 3, 1, 0, 123_456L)

        override suspend fun hasPermission(): Boolean = granted
        override suspend fun preview(rangeDays: Int, nowMillis: Long): CallLogPreviewOutcome =
            CallLogPreviewOutcome.Ready(preview)
        override suspend fun applyPreview(preview: CallLogSyncPreview): CallLogApplyOutcome {
            applyCalls++
            store.recordSyncResult(
                applyOutcome.syncedAt,
                io.github.xiaohaoz1.jiarenxia.data.calllog.CallLogSyncCounts(
                    added = applyOutcome.imported,
                    duplicate = applyOutcome.duplicate,
                    unmatched = applyOutcome.unmatched,
                    ambiguous = applyOutcome.ambiguous,
                    ignored = applyOutcome.ignored
                )
            )
            return applyOutcome
        }
        override suspend fun autoSync(): CallLogAutoSyncOutcome = CallLogAutoSyncOutcome.Disabled
    }

    private lateinit var store: CallLogSyncStore
    private lateinit var repo: FakeRepo
    private lateinit var vm: CallLogSyncViewModel
    private lateinit var context: Context

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        context = ApplicationProvider.getApplicationContext()
        store = CallLogSyncStore(TestDataStore())
        repo = FakeRepo(store)
        val scheduler = CallLogSyncScheduler(context, store, FakeSource())
        vm = CallLogSyncViewModel(repo, store, scheduler)
    }

    @After
    fun tearDown() {
        if (::vm.isInitialized) vm.ui.value
        Dispatchers.resetMain()
    }

    @Test
    fun `默认关闭_先说明用途同意后才开启_拒绝权限退回手动记录`() = runTest {
        val initial = vm.ui.value
        assertFalse(initial.enabled)
        assertTrue(initial.autoSync)
        assertEquals(30, initial.rangeDays)

        // 开启 → 只弹用途说明，不直接开、不请求权限
        vm.onEnabledToggle(true)
        assertTrue(vm.ui.value.showPurposeDialog)
        assertFalse(vm.ui.value.enabled)
        assertFalse(store.enabled.first())

        // 用户同意但权限被拒：保持关闭，并明确仍可手动记录
        vm.onPurposeAgreed(permissionAlreadyGranted = false)
        assertFalse(vm.ui.value.showPurposeDialog)
        vm.onPermissionRequestResult(false)
        assertFalse(vm.ui.value.enabled)
        assertFalse(store.enabled.first())
        assertTrue(vm.ui.value.notice!!.contains("手动"))

        // 再次同意并授权：开启
        repo.granted = true
        vm.onEnabledToggle(true)
        vm.onPurposeAgreed(permissionAlreadyGranted = false)
        vm.onPermissionRequestResult(true)
        assertTrue(vm.ui.value.permissionGranted)
        assertTrue(store.enabled.first())
        assertEquals(true, vm.ui.value.enabled)
    }

    @Test
    fun `预览不写入_确认后清除预览并显示完成计数`() = runTest {
        repo.granted = true
        vm.onEnabledToggle(true)
        vm.onPurposeAgreed(permissionAlreadyGranted = true)
        assertTrue(vm.ui.value.enabled)

        val event = CallLogSyncCandidate(
            "k", "mom", "妈妈", 1_700_000_000_000L, CallDirection.INCOMING, 30
        )
        repo.preview = CallLogSyncPreview(
            30, 1_700_000_000_000L, listOf(event), emptyList(), 2, 3, 1, 0
        )
        vm.requestPreview()
        assertNotNull(vm.ui.value.preview)
        assertEquals(0, repo.applyCalls)

        vm.confirmPreview()
        assertEquals(1, repo.applyCalls)
        assertNull(vm.ui.value.preview)
        assertTrue(vm.ui.value.notice!!.contains("新增 1 条"))
        assertTrue(vm.ui.value.notice!!.contains("重复 2 条"))
        assertEquals(123_456L, store.lastSyncAt.first())
        assertTrue(store.firstSyncConfirmed.first())

        // 范围/自动同步开关持久化
        vm.onRangeSelected(7)
        assertEquals(7, store.rangeDays.first())
        vm.onAutoSyncToggle(false)
        assertFalse(store.autoSync.first())
    }

    @Test
    fun `权限被系统收回后暂停并提示仍可手动记录`() = runTest {
        repo.granted = true
        vm.onEnabledToggle(true)
        vm.onPurposeAgreed(permissionAlreadyGranted = true)
        assertTrue(store.enabled.first())
        repo.granted = false
        vm.refreshPermissionAndSchedule()
        assertFalse(store.enabled.first())
        assertFalse(vm.ui.value.permissionGranted)
        assertTrue(vm.ui.value.notice!!.contains("权限已被收回"))
        assertTrue(vm.ui.value.notice!!.contains("手动"))
    }
}
