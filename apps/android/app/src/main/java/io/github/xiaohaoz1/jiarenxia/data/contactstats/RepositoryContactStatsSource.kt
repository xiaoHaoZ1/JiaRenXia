package io.github.xiaohaoz1.jiarenxia.data.contactstats

import io.github.xiaohaoz1.jiarenxia.core.model.ContactLog
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.data.ContactRepository
import io.github.xiaohaoz1.jiarenxia.data.FamilyRepository
import io.github.xiaohaoz1.jiarenxia.domain.contactstats.ContactStatsSource
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

/**
 * [ContactStatsSource] 的仓库实现。
 *
 * - 日志复用 [ContactRepository.observeAllLogs] / [ContactRepository.observeLogs]；
 * - 人物复用 [FamilyRepository.observeAllPersons] / [FamilyRepository.observePerson]
 *   （单表观察，按需只查全部人物或单个人物，不加载关系/生日）。
 */
@Singleton
class RepositoryContactStatsSource @Inject constructor(
    private val contactRepository: ContactRepository,
    private val familyRepository: FamilyRepository
) : ContactStatsSource {

    override fun observeAllLogs(): Flow<List<ContactLog>> =
        contactRepository.observeAllLogs()

    override fun observeLogs(personId: String): Flow<List<ContactLog>> =
        contactRepository.observeLogs(personId)

    override fun observeAllPersons(): Flow<List<Person>> =
        familyRepository.observeAllPersons()

    override fun observePerson(personId: String): Flow<Person?> =
        familyRepository.observePerson(personId)
}
