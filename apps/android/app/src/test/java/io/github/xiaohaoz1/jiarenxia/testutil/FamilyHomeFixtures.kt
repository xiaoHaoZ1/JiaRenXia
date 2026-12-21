package io.github.xiaohaoz1.jiarenxia.testutil

import io.github.xiaohaoz1.jiarenxia.core.kinship.FamilyGraph
import io.github.xiaohaoz1.jiarenxia.core.kinship.KinshipEngine
import io.github.xiaohaoz1.jiarenxia.core.model.BirthdayValue
import io.github.xiaohaoz1.jiarenxia.core.model.Gender
import io.github.xiaohaoz1.jiarenxia.core.model.LivingStatus
import io.github.xiaohaoz1.jiarenxia.core.model.PartialDate
import io.github.xiaohaoz1.jiarenxia.core.model.Person
import io.github.xiaohaoz1.jiarenxia.core.model.Relationship
import io.github.xiaohaoz1.jiarenxia.core.model.RelationshipType
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOrdering
import io.github.xiaohaoz1.jiarenxia.domain.FamilyOverview
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareActionType
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareItem
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareKind
import io.github.xiaohaoz1.jiarenxia.domain.HomeCareTone
import io.github.xiaohaoz1.jiarenxia.domain.PersonOverview
import io.github.xiaohaoz1.jiarenxia.domain.lunar.TableLunarCalendar
import io.github.xiaohaoz1.jiarenxia.ui.family.FamilyUiState
import java.time.LocalDate

/**
 * 家庭首页验收用合成家庭（不含任何真实用户资料）。
 * 5 人、55 人、200 人、500 人、全员已故、仅自己、长姓名复杂称谓均由确定性的
 * 合成关系树 + 真实 KinshipEngine 生成，供截图、交互与性能测试共用。
 */
internal object FamilyHomeFixtures {

    val today: LocalDate = LocalDate.of(2026, 10, 2)
    val lunar = TableLunarCalendar()

    // ---------- 组合家庭生成器 ----------

    private class Builder {
        val persons = mutableListOf<Person>()
        val rels = mutableListOf<Relationship>()
        val birthdays = mutableMapOf<String, PartialDate>()
        val birthdayValues = mutableMapOf<String, List<BirthdayValue>>()
        private var seq = 0
        private var relSeq = 0

        private val surnames = listOf("林", "周", "苏", "陈", "吴", "郑", "王", "李", "张", "刘", "赵", "黄")
        private val chars = listOf(
            "建", "国", "秀", "兰", "志", "强", "丽", "华", "明", "伟", "芳", "敏",
            "静", "军", "平", "红", "杰", "娟", "涛", "霞", "磊", "娜", "超", "艳",
            "勇", "梅", "刚", "玲", "辉", "婷", "文", "博", "思", "远", "子", "涵"
        )

        fun add(
            name: String? = null,
            gender: Gender,
            self: Boolean = false,
            birthday: PartialDate? = null
        ): String {
            val id = if (self) "me" else "p" + (++seq)
            val generated = surnames[(seq * 7 + 3) % surnames.size] +
                chars[(seq * 11) % chars.size] + chars[(seq * 17 + 5) % chars.size]
            persons += Person(
                id = id,
                name = name ?: generated,
                gender = gender,
                isSelf = self
            )
            if (birthday != null) {
                birthdays[id] = birthday
                birthdayValues[id] = listOf(BirthdayValue(birthday))
            }
            return id
        }

        fun relativeCount(): Int = persons.count { !it.isSelf }

        private fun rel(
            source: String,
            target: String,
            type: RelationshipType
        ) {
            rels += Relationship("r" + (++relSeq), source, target, type, null)
        }

        fun parent(parentId: String, childId: String) =
            rel(parentId, childId, RelationshipType.PARENT)

        fun spouse(a: String, b: String) = rel(a, b, RelationshipType.SPOUSE)

        fun sibling(a: String, b: String) = rel(a, b, RelationshipType.SIBLING)

        fun graph(decideDeceased: (Person) -> Boolean): FamilyGraph {
            val finalPersons = persons.map {
                if (!it.isSelf && decideDeceased(it)) {
                    it.copy(livingStatus = LivingStatus.DECEASED)
                } else it
            }
            return FamilyGraph(finalPersons, rels, birthdays, birthdayValues)
        }
    }

    /** 5 位家人（另加“我”）：父母、配偶、一儿一女，全部健在。 */
    fun fivePersonOverview(): FamilyOverview = smallGraph().let(::overviewOf)

    private fun smallGraph(): FamilyGraph {
        val b = Builder()
        val me = b.add("林安", Gender.MALE, self = true, birthday = PartialDate(1990, 5, 12))
        val dad = b.add("林建国", Gender.MALE, birthday = PartialDate(1962, 3, 1))
        val mom = b.add("周秀兰", Gender.FEMALE, birthday = PartialDate(1964, 10, 2))
        val wife = b.add("苏晴", Gender.FEMALE, birthday = PartialDate(1992, 8, 20))
        val son = b.add("林小安", Gender.MALE, birthday = PartialDate(2018, 6, 1))
        val daughter = b.add("林小晴", Gender.FEMALE, birthday = PartialDate(2020, 3, 15))
        b.parent(dad, me)
        b.parent(mom, me)
        b.spouse(me, wife)
        b.parent(me, son)
        b.parent(wife, son)
        b.parent(me, daughter)
        b.parent(wife, daughter)
        return b.graph { false }
    }

    fun longNamesOverview(): FamilyOverview {
        val base = fivePersonOverview()
        val rename = mapOf(
            "me" to ("欧阳明远" to null),
            "p1" to ("欧阳建国·长姓名测试" to null),
            "p2" to ("周秀兰·长姓名测试" to "母亲大人（长称谓）"),
            "p3" to ("苏晴·长姓名测试" to "妻子（领证纪念日）"),
            "p4" to ("林小安·长姓名测试一号" to "长子（幼儿园大班）"),
            "p5" to ("林小晴·长姓名测试二号" to "次女（刚满月）")
        )
        fun edit(o: PersonOverview): PersonOverview {
            val pair = rename[o.person.id] ?: return o
            return o.copy(
                person = o.person.copy(name = pair.first),
                customTitle = pair.second
            )
        }
        val byId = base.byId.mapValues { edit(it.value) }
        return base.copy(
            self = byId.getValue(base.self.person.id),
            byId = byId,
            core = base.core.map { edit(it) },
            others = base.others.map { edit(it) }
        )
    }

    /** 20 位家人（不含“我”）：落在 11～30 人默认策略区间。 */
    fun medium20Overview(): FamilyOverview = syntheticOverview(targetRelatives = 20)

    /** 55 位家人（不含“我”）。 */
    fun large55Overview(): FamilyOverview = syntheticOverview(targetRelatives = 55)

    /** 200 位家人（不含“我”）。 */
    fun large200Overview(): FamilyOverview = syntheticOverview(targetRelatives = 200)

    /** 500 位家人（不含“我”），用于性能与懒加载验证。 */
    fun large500Overview(): FamilyOverview = syntheticOverview(targetRelatives = 500)

    /** 所有家人均已故（“我”仍健在，3 位已故家人分别落在至亲与父系亲属）。 */
    fun allDeceasedOverview(): FamilyOverview {
        val b = Builder()
        val me = b.add("林安", Gender.MALE, self = true)
        val dad = b.add("林建国", Gender.MALE)
        val mom = b.add("周秀兰", Gender.FEMALE)
        val uncle = b.add("林建春", Gender.MALE)
        b.parent(dad, me)
        b.parent(mom, me)
        b.sibling(dad, uncle)
        val graph = b.graph { true }
        return overviewOf(graph)
    }

    /** 只有“我”的空家庭。 */
    fun emptyOverview(): FamilyOverview {
        val b = Builder()
        b.add("林安", Gender.MALE, self = true)
        return overviewOf(b.graph { false })
    }

    fun state(
        overview: FamilyOverview,
        favoriteIds: List<String> = emptyList(),
        expandedOverrides: Map<String, Boolean> = emptyMap(),
        coreShowAll: Boolean = false,
        contactOverdue: Map<String, Int> = emptyMap(),
        generationCount: Int = if (overview.byId.size <= 7) 3 else 4,
        careItems: List<HomeCareItem> = emptyList()
    ): FamilyUiState = FamilyUiState(
        overview = overview,
        defaultNumbers = mapOf("me" to "13800138000", "p2" to "13912345678"),
        today = today,
        contactOverdue = contactOverdue,
        generationCount = generationCount,
        favoriteIds = favoriteIds,
        groupExpandedOverrides = expandedOverrides,
        coreShowAll = coreShowAll,
        careItems = careItems
    )

    /**
     * 家庭首页「近期关怀」合成条目（5 人小家庭 id：p1 父亲、p2 母亲、p3 妻子）：
     * 覆盖生日、联系、用药、事项、纪念日 5 类；默认展示前 3 条，展开另 2 条。
     */
    fun careItems(): List<HomeCareItem> = listOf(
        HomeCareItem(
            id = "birthday:p2", kind = HomeCareKind.BIRTHDAY, priority = 1,
            personId = "p2", personLabel = "母亲",
            title = "今天是母亲的生日。", emphasis = "今天",
            emphasisTone = HomeCareTone.SEAL,
            subtitle = "周秀兰 · 10月2日 · 62 岁",
            actionLabel = "打个电话", actionType = HomeCareActionType.DIAL,
            actionTarget = "p2",
            rowType = HomeCareActionType.OPEN_PERSON, rowTarget = "p2"
        ),
        HomeCareItem(
            id = "contact:p1", kind = HomeCareKind.CONTACT, priority = 2,
            personId = "p1", personLabel = "父亲",
            title = "父亲 18 天没联系了。", emphasis = "18 天",
            emphasisTone = HomeCareTone.PRIMARY,
            subtitle = "上次联系 9月14日 · 每两周",
            actionLabel = "记一次", actionType = HomeCareActionType.LOG_CONTACT,
            actionTarget = "p1",
            rowType = HomeCareActionType.OPEN_PERSON, rowTarget = "p1"
        ),
        HomeCareItem(
            id = "med:p1", kind = HomeCareKind.MEDICATION, priority = 3,
            personId = "p1", personLabel = "父亲",
            title = "父亲今天 12:30 的药。", emphasis = "12:30",
            emphasisTone = HomeCareTone.PRIMARY,
            subtitle = "苯磺酸氨氯地平 1 片 · 饭后",
            actionLabel = "查看", actionType = HomeCareActionType.OPEN_PERSON,
            actionTarget = "p1",
            rowType = HomeCareActionType.OPEN_PERSON, rowTarget = "p1"
        ),
        HomeCareItem(
            id = "task:t1", kind = HomeCareKind.TASK, priority = 4,
            personId = null, personLabel = "全家",
            title = "养老金资格认证，逾期 2 天。", emphasis = "逾期 2 天",
            emphasisTone = HomeCareTone.SEAL,
            subtitle = "全家 · 每年",
            actionLabel = "去办", actionType = HomeCareActionType.OPEN_TASK,
            actionTarget = "t1",
            rowType = HomeCareActionType.OPEN_TASK, rowTarget = "t1"
        ),
        HomeCareItem(
            id = "anniversary:p3", kind = HomeCareKind.ANNIVERSARY, priority = 5,
            personId = "p3", personLabel = "妻子",
            title = "结婚 4 周年，还有 6 天。", emphasis = "6 天",
            emphasisTone = HomeCareTone.TERTIARY,
            subtitle = "和苏晴 · 10月8日",
            actionLabel = "看看", actionType = HomeCareActionType.OPEN_PERSON,
            actionTarget = "p3",
            rowType = HomeCareActionType.OPEN_PERSON, rowTarget = "p3"
        )
    )

    // ---------- 合成大树 ----------

    private fun syntheticOverview(targetRelatives: Int): FamilyOverview {
        val b = Builder()
        val me = b.add("林安", Gender.MALE, self = true, birthday = PartialDate(1990, 5, 12))
        val dad = b.add("林建国", Gender.MALE, birthday = PartialDate(1962, 3, 1))
        val mom = b.add("周秀兰", Gender.FEMALE, birthday = PartialDate(1964, 10, 2))
        val gpfd = b.add("林福生", Gender.MALE, birthday = PartialDate(1935, 6, 8))
        val gpmd = b.add("李桂英", Gender.FEMALE, birthday = PartialDate(1938, 8, 15))
        val mgf = b.add("周德福", Gender.MALE, birthday = PartialDate(1936, 2, 20))
        val mgm = b.add("赵淑珍", Gender.FEMALE, birthday = PartialDate(1939, 11, 9))
        val wife = b.add("苏晴", Gender.FEMALE, birthday = PartialDate(1992, 8, 20))
        val fil = b.add("苏国强", Gender.MALE, birthday = PartialDate(1965, 1, 12))
        val mil = b.add("陈美华", Gender.FEMALE, birthday = PartialDate(1967, 9, 18))
        val son = b.add("林小安", Gender.MALE, birthday = PartialDate(2018, 6, 1))
        val daughter = b.add("林小晴", Gender.FEMALE, birthday = PartialDate(2020, 3, 15))
        b.parent(dad, me)
        b.parent(mom, me)
        b.parent(gpfd, dad)
        b.parent(gpmd, dad)
        b.parent(mgf, mom)
        b.parent(mgm, mom)
        b.spouse(me, wife)
        b.parent(fil, wife)
        b.parent(mil, wife)
        b.parent(me, son)
        b.parent(wife, son)
        b.parent(me, daughter)
        b.parent(wife, daughter)

        val essential = setOf(me, dad, mom, wife, fil, mil, son, daughter)
        var branch = 0
        while (b.relativeCount() < targetRelatives) {
            // 轮流向父系、母系、本人兄弟姐妹、配偶兄弟姐妹、子侄辈扩展
            val mode = branch % 5
            val gender = if (branch % 2 == 0) Gender.MALE else Gender.FEMALE
            if (b.relativeCount() >= targetRelatives) break
            val person = b.add(gender = gender, birthday = syntheticBirthday(b.relativeCount()))
            when (mode) {
                0 -> b.sibling(dad, person)
                1 -> b.sibling(mom, person)
                2 -> b.sibling(me, person)
                3 -> b.sibling(wife, person)
                else -> b.parent(son, person)
            }
            // 配偶
            if (b.relativeCount() < targetRelatives) {
                val sp = b.add(
                    gender = if (gender == Gender.MALE) Gender.FEMALE else Gender.MALE,
                    birthday = syntheticBirthday(b.relativeCount())
                )
                b.spouse(person, sp)
                // 2 个子女，外加 1 位子女的配偶，让 55/200 家庭有真实的旁系层次
                repeat(2) {
                    if (b.relativeCount() >= targetRelatives) return@repeat
                    val childGender = if (b.relativeCount() % 2 == 0) Gender.MALE else Gender.FEMALE
                    val child = b.add(
                        gender = childGender,
                        birthday = syntheticBirthday(b.relativeCount())
                    )
                    b.parent(person, child)
                    b.parent(sp, child)
                    if (b.relativeCount() < targetRelatives) {
                        val csp = b.add(
                            gender = if (childGender == Gender.MALE) Gender.FEMALE else Gender.MALE,
                            birthday = syntheticBirthday(b.relativeCount())
                        )
                        b.spouse(child, csp)
                    }
                }
            }
            branch++
        }

        val graph = b.graph { person ->
            person.id !in essential && (person.id == gpfd || person.id == mgm ||
                person.id.lastOrNull()?.digitToIntOrNull()?.let { it % 6 == 0 } == true)
        }
        return overviewOf(graph)
    }

    private fun syntheticBirthday(index: Int): PartialDate =
        PartialDate(1940 + (index % 60), 1 + (index % 12), 1 + ((index * 3) % 27))

    // ---------- 与 ObserveFamilyOverview.build 相同的组装 ----------

    fun overviewOf(graph: FamilyGraph): FamilyOverview {
        val engine = KinshipEngine()
        val self = graph.persons.first { it.isSelf }
        val results = engine.resolveAll(graph, self.id)
        val byId = graph.persons.associate { person ->
            person.id to PersonOverview(
                person = person,
                result = results.getValue(person.id),
                birthdays = graph.birthdayValues[person.id]
                    ?: graph.birthdays[person.id]?.let { listOf(BirthdayValue(it)) }
                        .orEmpty(),
                solarBirthday = graph.birthdays[person.id]
            )
        }
        val rest = byId.values.filter { it.person.id != self.id }
        return FamilyOverview(
            self = byId.getValue(self.id),
            graph = graph,
            byId = byId,
            core = FamilyOrdering.core(rest.filter { it.result.coreGroup != null }, byId),
            others = FamilyOrdering.others(rest.filter { it.result.coreGroup == null })
        )
    }
}
