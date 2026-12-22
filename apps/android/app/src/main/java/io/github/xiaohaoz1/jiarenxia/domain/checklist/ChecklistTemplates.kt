package io.github.xiaohaoz1.jiarenxia.domain.checklist

object ChecklistTemplates {
    // ---------- 出生后要办的事（POSTNATAL，第 3 批） ----------
    //
    // 出处（最后核验 2026-11-11）：
    // - 《户口登记条例》第七条（国家卫生健康委员会法规页
    //   https://www.nhc.gov.cn/wjw/flfg/202505/4ff7613b24f542d48f98fa5b540fd7f2.shtml ）
    // - 《疫苗管理法》第四十七条（中国人大网
    //   http://www.npc.gov.cn/npc/c2/c30834/201907/t20190702_299244.html ）
    // - 国发〔2024〕3 号把新生儿出生列为第一批“高效办成一件事”
    //   （https://www.gov.cn/zhengce/zhengceku/202401/content_6926256.htm ）
    // - 国家政务服务平台“高效办成一件事”重点事项服务专区
    //   https://gjzwfw.www.gov.cn/col/col1460/index.html

    /** 出生后要办的事清单标题（recordBirth 写入 checklists.title）。 */
    const val POSTNATAL_TITLE = "出生后要办的事"

    /** 宝宝条目的组名（每个宝宝一份，person_id = 宝宝）。 */
    const val POSTNATAL_GROUP_BABY = "宝宝"

    /** 孕妈条目的组名（每张清单一份，person_id = 孕妈）。 */
    const val POSTNATAL_GROUP_MOM = "妈妈"

    /** 「打开国家政务服务平台」打开的专区链接。 */
    const val POSTNATAL_PLATFORM_URL =
        "https://gjzwfw.www.gov.cn/col/col1460/index.html"

    /** 每个宝宝一份的条目（5 条，组 "宝宝"）。 */
    val POSTNATAL_BABY_ITEMS: List<TemplateItem> = listOf(
        TemplateItem(POSTNATAL_GROUP_BABY, "出生医学证明", "向分娩的医院或助产机构申领"),
        TemplateItem(
            POSTNATAL_GROUP_BABY, "申报出生登记（落户）",
            "《户口登记条例》第七条：婴儿出生后一个月以内申报出生登记"),
        TemplateItem(
            POSTNATAL_GROUP_BABY, "预防接种证",
            "《疫苗管理法》第四十七条：出生后一个月内到接种单位或出生医院办理"),
        TemplateItem(
            POSTNATAL_GROUP_BABY, "新生儿医保参保",
            "参保时间和缴费以当地医保部门通知为准"),
        TemplateItem(
            POSTNATAL_GROUP_BABY, "疫苗接种",
            "按接种单位的安排给这一条定下次接种日期")
    )

    /** 孕妈一份的条目（2 条，组 "妈妈"；仅新建清单时生成一次）。 */
    val POSTNATAL_MOM_ITEMS: List<TemplateItem> = listOf(
        TemplateItem(POSTNATAL_GROUP_MOM, "产后复查", "按医院安排的时间复查"),
        TemplateItem(
            POSTNATAL_GROUP_MOM, "生育津贴申领",
            "申领条件和时间以当地医保部门规定为准")
    )

    /** 模板条目：组名 + 标题 + 备注。 */
    data class TemplateItem(
        val groupName: String,
        val title: String,
        val note: String? = null
    )


    /** 模板中的组名（addItem 的合法分组集合；POSTNATAL 按“宝宝/妈妈”两组）。 */
    fun groupsOf(kind: io.github.xiaohaoz1.jiarenxia.core.model.ChecklistKind): List<String> =
        when (kind) {
            io.github.xiaohaoz1.jiarenxia.core.model.ChecklistKind.BIRTH_BAG -> listOf("证件资料", "妈妈用品", "宝宝用品")
            io.github.xiaohaoz1.jiarenxia.core.model.ChecklistKind.POSTNATAL ->
                listOf(POSTNATAL_GROUP_BABY, POSTNATAL_GROUP_MOM)
        }
}
