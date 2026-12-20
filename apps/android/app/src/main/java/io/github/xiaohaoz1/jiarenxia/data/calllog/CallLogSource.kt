package io.github.xiaohaoz1.jiarenxia.data.calllog

import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.provider.CallLog
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.xiaohaoz1.jiarenxia.BuildConfig
import io.github.xiaohaoz1.jiarenxia.domain.calllog.SystemCallRecord
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 系统通话记录数据源抽象：测试用假数据源，不触碰真实通话记录。 */
interface CallLogSource {
    suspend fun hasPermission(): Boolean

    /** 读取 [sinceMillis] 之后的通话记录（仅 _ID/NUMBER/DATE/DURATION/TYPE，不读联系人/内容）。 */
    suspend fun readSince(sinceMillis: Long): List<SystemCallRecord>
}

/**
 * 仅原型变体可用的系统 CallLog 数据源。
 * - 非原型变体（正式/测试/演示）即使被调用也直接返回空，不访问系统 CallLog；
 * - 无权限直接返回空；查询失败不打印号码/通话数据；
 * - 只查询通话记录表本身，不读取短信、通讯内容或录音。
 */
@Singleton
class AndroidCallLogSource @Inject constructor(
    @ApplicationContext private val context: Context
) : CallLogSource {

    override suspend fun hasPermission(): Boolean {
        if (!BuildConfig.CALL_LOG_SYNC_PROTOTYPE) return false
        return ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
    }

    override suspend fun readSince(sinceMillis: Long): List<SystemCallRecord> =
        withContext(Dispatchers.IO) {
            if (!BuildConfig.CALL_LOG_SYNC_PROTOTYPE) return@withContext emptyList()
            if (!hasPermission()) return@withContext emptyList()
            val projection = arrayOf(
                CallLog.Calls._ID,
                CallLog.Calls.NUMBER,
                CallLog.Calls.DATE,
                CallLog.Calls.DURATION,
                CallLog.Calls.TYPE
            )
            val out = ArrayList<SystemCallRecord>()
            val cursor: Cursor? = try {
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    projection,
                    CallLog.Calls.DATE + " >= ?",
                    arrayOf(sinceMillis.toString()),
                    CallLog.Calls.DATE + " ASC"
                )
            } catch (_: SecurityException) {
                null
            }
            cursor?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numberIdx = c.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val dateIdx = c.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durationIdx = c.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                val typeIdx = c.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                while (c.moveToNext()) {
                    out += SystemCallRecord(
                        systemId = c.getLong(idIdx),
                        number = if (c.isNull(numberIdx)) null else c.getString(numberIdx),
                        dateMillis = c.getLong(dateIdx),
                        durationSeconds = c.getLong(durationIdx),
                        rawType = c.getInt(typeIdx)
                    )
                }
            }
            out
        }
}
