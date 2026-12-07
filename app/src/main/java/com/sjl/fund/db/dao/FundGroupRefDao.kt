package com.sjl.fund.db.dao

import androidx.room.*
import com.sjl.fund.entity.FundGroupRef

/**
 * fund_group_ref 表的数据访问：基金与分组的关联、组内排序、分组删除时的关系迁移
 *
 * @author Kelly
 * @version 1.0.0
 * @filename FundGroupRefDao
 * @time 2026/12/07 17:10
 */
@Dao
interface FundGroupRefDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertRef(ref: FundGroupRef)

    @Query("DELETE FROM fund_group_ref WHERE fundcode = :fundcode AND groupId = :groupId")
    fun deleteRef(fundcode: String, groupId: Int)

    @Query("UPDATE fund_group_ref SET sortId = :sortId WHERE fundcode = :fundcode AND groupId = :groupId")
    fun updateRefSort(fundcode: String, groupId: Int, sortId: Int)

    @Query("UPDATE fund_group_ref SET holdFlag = :holdFlag, holdMoney = :holdMoney WHERE fundcode = :fundcode AND groupId = :groupId")
    fun updateRefHold(fundcode: String, groupId: Int, holdFlag: Int, holdMoney: Double)

    @Query("SELECT * FROM fund_group_ref WHERE groupId = :groupId order by sortId asc")
    fun listRefsByGroup(groupId: Int): MutableList<FundGroupRef>?

    @Query("SELECT max(sortId) FROM fund_group_ref")
    fun getMaxSortId(): Int

    @Query("SELECT count(*) FROM fund_group_ref WHERE groupId = :id")
    fun countFundsByGroup(id: Int): Int

    @Query("UPDATE fund_group_ref SET groupId = :targetId WHERE groupId = :sourceId")
    fun moveFundsToGroup(sourceId: Int, targetId: Int)

    /** 删除分组时，若目标分组已有同代码基金，先删掉目标里的重复项，避免复合主键冲突 */
    @Query("DELETE FROM fund_group_ref WHERE groupId = :targetId AND fundcode IN (SELECT fundcode FROM fund_group_ref WHERE groupId = :sourceId)")
    fun removeDuplicateFundsInTarget(sourceId: Int, targetId: Int)
}
