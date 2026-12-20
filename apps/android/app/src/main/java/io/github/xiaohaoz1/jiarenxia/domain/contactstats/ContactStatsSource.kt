package io.github.xiaohaoz1.jiarenxia.domain.contactstats

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import kotlinx.coroutines.flow.Flow

/**
 * 联系统计的只读数据观察来源（便于替换测试，并避免 N+1 查询）。
 *
 * 生产实现复用 [io.github.xiaohaoz1.jiarenxia.data.ContactRepository.observeAllLogs] /
 * `observeLogs(personId)`，以及
 * [io.github.xiaohaoz1.jiarenxia.data.FamilyRepository.observeAllPersons] /
 * `observePerson(personId)`：全部家人范围只订阅一次全量日志与人物列表，
 * 指定人物范围只订阅该人的日志与人物信息。
 */
interface ContactStatsSource {
    /** 观察全部联系记录（全部家人范围用）。 */
    fun observeAllLogs(): Flow<List<ContactLog>>

    /** 观察指定人物的联系记录（指定人物范围用）。 */
    fun observeLogs(personId: String): Flow<List<ContactLog>>

    /** 观察全部人物名册（只含人物基础信息，不含关系与生日）。 */
    fun observeAllPersons(): Flow<List<Person>>

    /** 观察单个人物基础信息；人物不存在时发射 null。 */
    fun observePerson(personId: String): Flow<Person?>
}

/**
 * 联系统计使用的时钟、时区与刷新信号来源。
 *
 * 注入当前时刻与 [java.time.ZoneId] 是为了避免计算依赖机器当前时间或默认时区，
 * 方便单元测试固定时间；生产实现需要在跨天、时区/时间变更和 App 重新进入前台时
 * 发出 [refreshSignals] 信号，驱动依赖“今天”的统计（近 30 天、本月、距今天数等）刷新。
 */
interface ContactStatsClock {
    /** 当前时刻（epoch 毫秒）。 */
    fun nowMillis(): Long

    /** 当前时区（用于把时间戳切分成本地自然日/月/年）。 */
    fun zoneId(): java.time.ZoneId

    /**
     * 需要按当前时刻/时区重新计算的非数据事件信号：
     * 本地零点跨天、系统日期/时间/时区变更、App 回到前台等。
     * 订阅方首次收集时应自行生成初始值；不要求此 Flow 先发射。
     */
    fun refreshSignals(): Flow<Unit>
}
