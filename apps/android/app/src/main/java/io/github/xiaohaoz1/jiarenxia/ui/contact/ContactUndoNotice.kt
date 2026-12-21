package io.github.xiaohaoz1.jiarenxia.ui.contact

/** 联系记录删除后交给页面的撤销提示（不包含任何可丢失的原始数据本身）。 */
data class ContactUndoNotice(
    val deletedId: String,
    val personLabel: String
)
