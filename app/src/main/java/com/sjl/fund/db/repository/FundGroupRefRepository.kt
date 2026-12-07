package com.sjl.fund.db.repository

import com.sjl.fund.db.FundDb
import com.sjl.fund.entity.FundGroupRef

/**
 * fund_group_ref 表仓储：基金-分组关联的增删、组内排序、分组删除时的关系迁移
 *
 * @author Kelly
 * @version 1.0.0
 * @filename FundGroupRefRepository
 * @time 2026/12/07 17:10
 */
object FundGroupRefRepository {
    private val dao = FundDb.getInstance().fundGroupRefDao

    fun insert(ref: FundGroupRef) = dao.insertRef(ref)

    fun delete(fundcode: String, groupId: Int) = dao.deleteRef(fundcode, groupId)

    fun updateSort(fundcode: String, groupId: Int, sortId: Int) =
        dao.updateRefSort(fundcode, groupId, sortId)

    fun updateHold(fundcode: String, groupId: Int, holdFlag: Int, holdMoney: Double) =
        dao.updateRefHold(fundcode, groupId, holdFlag, holdMoney)

    fun listByGroup(groupId: Int): MutableList<FundGroupRef>? = dao.listRefsByGroup(groupId)

    fun getMaxSortId(): Int = dao.getMaxSortId()

    fun countFundsByGroup(groupId: Int): Int = dao.countFundsByGroup(groupId)

    fun moveFundsToGroup(sourceId: Int, targetId: Int) =
        dao.moveFundsToGroup(sourceId, targetId)

    /** 删除分组时，若目标分组已有同代码基金，先删掉目标里的重复项 */
    fun removeDuplicateInTarget(sourceId: Int, targetId: Int) =
        dao.removeDuplicateFundsInTarget(sourceId, targetId)
}
