package io.github.xiaohaoz1.jiarenxia.data.calllog

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** 上次同步计数（新增/重复/未匹配/歧义/忽略）。 */
data class CallLogSyncCounts(
    val added: Int = 0,
    val duplicate: Int = 0,
    val unmatched: Int = 0,
    val ambiguous: Int = 0,
    val ignored: Int = 0
)

/**
 * 原型同步设置（本机 DataStore，默认关闭；不进备份、不进共享/碰一碰）。
 * 与正式功能设置隔离在独立 key 前缀下。
 */
@Singleton
class CallLogSyncStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private val keyEnabled = booleanPreferencesKey("calllog_sync_enabled")
    private val keyAuto = booleanPreferencesKey("calllog_sync_auto")
    private val keyRange = intPreferencesKey("calllog_sync_range_days")
    private val keyLastSyncAt = longPreferencesKey("calllog_sync_last_at")
    private val keyLastAdded = intPreferencesKey("calllog_sync_last_added")
    private val keyLastDuplicate = intPreferencesKey("calllog_sync_last_duplicate")
    private val keyLastUnmatched = intPreferencesKey("calllog_sync_last_unmatched")
    private val keyLastAmbiguous = intPreferencesKey("calllog_sync_last_ambiguous")
    private val keyLastIgnored = intPreferencesKey("calllog_sync_last_ignored")
    private val keyFirstConfirmed = booleanPreferencesKey("calllog_sync_first_confirmed")

    val enabled: Flow<Boolean> =
        dataStore.data.map { it[keyEnabled] ?: false }.distinctUntilChanged()

    val autoSync: Flow<Boolean> =
        dataStore.data.map { it[keyAuto] ?: true }.distinctUntilChanged()

    val rangeDays: Flow<Int> =
        dataStore.data.map { normalizeRange(it[keyRange] ?: DEFAULT_RANGE) }
            .distinctUntilChanged()

    val lastSyncAt: Flow<Long?> =
        dataStore.data.map { it[keyLastSyncAt] }.distinctUntilChanged()

    val firstSyncConfirmed: Flow<Boolean> =
        dataStore.data.map { it[keyFirstConfirmed] ?: false }.distinctUntilChanged()

    val lastCounts: Flow<CallLogSyncCounts?> = dataStore.data.map { p ->
        if (p[keyLastSyncAt] == null) null
        else CallLogSyncCounts(
            added = p[keyLastAdded] ?: 0,
            duplicate = p[keyLastDuplicate] ?: 0,
            unmatched = p[keyLastUnmatched] ?: 0,
            ambiguous = p[keyLastAmbiguous] ?: 0,
            ignored = p[keyLastIgnored] ?: 0
        )
    }.distinctUntilChanged()

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[keyEnabled] = enabled }
    }

    suspend fun setAutoSync(enabled: Boolean) {
        dataStore.edit { it[keyAuto] = enabled }
    }

    suspend fun setRangeDays(days: Int) {
        dataStore.edit { it[keyRange] = normalizeRange(days) }
    }

    suspend fun recordSyncResult(atMillis: Long, counts: CallLogSyncCounts) {
        dataStore.edit {
            it[keyLastSyncAt] = atMillis
            it[keyLastAdded] = counts.added
            it[keyLastDuplicate] = counts.duplicate
            it[keyLastUnmatched] = counts.unmatched
            it[keyLastAmbiguous] = counts.ambiguous
            it[keyLastIgnored] = counts.ignored
            it[keyFirstConfirmed] = true
        }
    }

    companion object {
        val RANGES = listOf(7, 30, 90)
        const val DEFAULT_RANGE = 30

        fun normalizeRange(days: Int): Int =
            if (days in RANGES) days else DEFAULT_RANGE
    }
}
