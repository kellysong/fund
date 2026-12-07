package com.sjl.fund.db.dao

import androidx.room.*
import com.sjl.fund.entity.FundGroup

/**
 * fund_group 表的数据访问：分组的增删改查与排序
 *
 * @author Kelly
 * @version 1.0.0
 * @filename FundGroupDao
 * @time 2026/12/07 17:10
 */
@Dao
interface FundGroupDao {
    @Query("SELECT * FROM fund_group order by sortId asc, id asc")
    fun listFundGroups(): MutableList<FundGroup>?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertGroup(data: FundGroup)

    @Query("UPDATE fund_group SET name = :name WHERE id = :id")
    fun renameGroup(id: Int, name: String)

    @Query("DELETE FROM fund_group WHERE id = :id")
    fun deleteGroup(id: Int)

    @Query("SELECT max(id) FROM fund_group")
    fun getMaxGroupId(): Int

    @Query("UPDATE fund_group SET sortId = :sortId WHERE id = :id")
    fun updateGroupSort(id: Int, sortId: Int)
}
