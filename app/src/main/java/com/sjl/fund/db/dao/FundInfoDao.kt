package com.sjl.fund.db.dao

import androidx.room.*
import com.sjl.fund.entity.FundInfo

/**
 * fund_info 表的数据访问：基金主数据，以及通过关联表 JOIN 出的带分组信息视图
 *
 * @author Kelly
 * @version 1.0.0
 * @filename FundInfoDao
 * @time 2021/4/15 17:55
 * @copyright(C) 2021 song
 */
@Dao
interface FundInfoDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(data: FundInfo?)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertList(data: MutableList<FundInfo>?)

    @Query("SELECT * FROM fund_info WHERE fundcode = :fundcode LIMIT 1")
    fun getAnyFundInfo(fundcode: String?): FundInfo?

    @Query("SELECT * FROM fund_info order by createTime desc, sortId asc")
    fun listFundInfos(): MutableList<FundInfo>?

    @Query("SELECT DISTINCT fundcode FROM fund_info order by sortId desc,createTime desc")
    fun listFundCode(): MutableList<String>?

    /**
     * 按分组查基金：JOIN 关联表拿到 groupId/sortId/持仓，映射回 FundInfo 同名字段，
     * 这样上层不用感知关联表，且持仓是分组内独立的。
     */
    @Query("SELECT f.fundcode, f.dwjz, f.gsz, f.gszzl, f.gztime, f.jzrq, f.name, " +
            "r.sortId, r.holdFlag, r.holdMoney, r.groupId AS fundType, f.createTime, f.jzzzl " +
            "FROM fund_info f INNER JOIN fund_group_ref r ON f.fundcode = r.fundcode " +
            "WHERE r.groupId = :fundType order by r.sortId desc, f.createTime desc")
    fun listFundInfosByType(fundType: Int): MutableList<FundInfo>?

    /**
     * 按分组分页查询基金（数据库层面 LIMIT/OFFSET，避免一次性读全表）
     */
    @Query("SELECT f.fundcode, f.dwjz, f.gsz, f.gszzl, f.gztime, f.jzrq, f.name, " +
            "r.sortId, r.holdFlag, r.holdMoney, r.groupId AS fundType, f.createTime, f.jzzzl " +
            "FROM fund_info f INNER JOIN fund_group_ref r ON f.fundcode = r.fundcode " +
            "WHERE r.groupId = :fundType order by r.sortId desc, f.createTime desc " +
            "LIMIT :limit OFFSET :offset")
    fun listFundInfosByTypePaged(fundType: Int, limit: Int, offset: Int): MutableList<FundInfo>?

    /** 统计指定分组的基金总数，用于判断是否还有下一页 */
    @Query("SELECT COUNT(*) FROM fund_info f INNER JOIN fund_group_ref r ON f.fundcode = r.fundcode " +
            "WHERE r.groupId = :fundType")
    fun countFundInfosByType(fundType: Int): Int

    @Query("SELECT f.fundcode, f.dwjz, f.gsz, f.gszzl, f.gztime, f.jzrq, f.name, " +
            "r.sortId, r.holdFlag, r.holdMoney, r.groupId AS fundType, f.createTime, f.jzzzl " +
            "FROM fund_info f INNER JOIN fund_group_ref r ON f.fundcode = r.fundcode " +
            "WHERE f.fundcode = :fundcode AND r.groupId = :fundType")
    fun getFundInfo(fundcode: String?, fundType: Int): FundInfo?
}
