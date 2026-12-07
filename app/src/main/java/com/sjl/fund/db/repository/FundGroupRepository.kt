package com.sjl.fund.db.repository

import com.sjl.fund.db.FundDb
import com.sjl.fund.entity.FundGroup

/**
 * fund_group 表仓储：分组增删改查、排序；删除分组时委托 FundGroupRefRepository 迁移关系
 *
 * @author Kelly
 * @version 1.0.0
 * @filename FundGroupRepository
 * @time 2026/12/07 17:10
 */
object FundGroupRepository {
    private val dao = FundDb.getInstance().fundGroupDao

    /** 首次使用（新装或旧库升级）补种内置分组：0=自选、1=其它 */
    fun listFundGroups(): MutableList<FundGroup> {
        val list = dao.listFundGroups() ?: mutableListOf()
        if (list.isEmpty()) {
            dao.insertGroup(FundGroup(0, "自选", 0))
            dao.insertGroup(FundGroup(1, "其它", 1))
            return dao.listFundGroups() ?: mutableListOf()
        }
        return list
    }

    /** 新增自定义分组，ID 从内置分组之后递增 */
    fun addFundGroup(name: String): FundGroup {
        val id = dao.getMaxGroupId() + 1
        val group = FundGroup(id, name, id)
        dao.insertGroup(group)
        return group
    }

    fun renameFundGroup(id: Int, name: String) = dao.renameGroup(id, name)

    /** 分组内基金数量，由关联表统计 */
    fun countFundsByGroup(groupId: Int): Int = FundGroupRefRepository.countFundsByGroup(groupId)

    /** 删除分组：先把组内基金关系迁到目标分组（去重），再删分组本身 */
    fun deleteFundGroup(id: Int, targetId: Int) {
        FundGroupRefRepository.removeDuplicateInTarget(id, targetId)
        FundGroupRefRepository.moveFundsToGroup(id, targetId)
        dao.deleteGroup(id)
    }

    /** 拖动排序后保存新的 group sortId */
    fun saveGroupOrder(groups: List<FundGroup>) {
        groups.forEachIndexed { index, group -> dao.updateGroupSort(group.id, index) }
    }
}
