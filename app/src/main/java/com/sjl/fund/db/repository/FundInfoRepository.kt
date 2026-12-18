package com.sjl.fund.db.repository

import com.sjl.fund.db.FundDb
import com.sjl.fund.entity.FundGroupRef
import com.sjl.fund.entity.FundInfo

/**
 * fund_info 表仓储：基金主数据读写、按分组查询；跨表组合操作委托 FundGroupRefRepository
 *
 * @author Kelly
 * @version 1.0.0
 * @filename FundInfoRepository
 * @time 2026/12/07 17:10
 */
object FundInfoRepository {
    private val dao = FundDb.getInstance().fundInfoDao

    /** 写基金主数据 + 写分组关联；持仓写进关联表（每个分组各自一份） */
    fun insert(data: FundInfo?) {
        data ?: return
        dao.insert(data)
        FundGroupRefRepository.insert(toRef(data))
    }

    fun insertList(data: MutableList<FundInfo>?) {
        data ?: return
        dao.insertList(data)
        data.forEach { FundGroupRefRepository.insert(toRef(it)) }
    }

    /** 编辑持仓：只写当前分组关联行，不影响其它分组 */
    fun updateHold(data: FundInfo) {
        FundGroupRefRepository.updateHold(data.fundcode, data.fundType, data.holdFlag, data.holdMoney)
    }

    /** 基金在当前分组内重新排序：只写关联表的 sortId */
    fun updateFundSort(data: MutableList<FundInfo>) {
        data.forEach { FundGroupRefRepository.updateSort(it.fundcode, it.fundType, it.sortId) }
    }

    private fun toRef(data: FundInfo) =
        FundGroupRef(data.fundcode, data.fundType, data.sortId, data.holdFlag, data.holdMoney)

    fun listFundInfos(): MutableList<FundInfo>? = dao.listFundInfos()

    fun listFundInfosByType(fundType: Int): MutableList<FundInfo>? = dao.listFundInfosByType(fundType)

    /** 按分组分页查询（数据库 LIMIT/OFFSET） */
    fun listFundInfosByTypePaged(fundType: Int, limit: Int, offset: Int): MutableList<FundInfo>? =
        dao.listFundInfosByTypePaged(fundType, limit, offset)

    /** 统计分组基金总数 */
    fun countFundInfosByType(fundType: Int): Int = dao.countFundInfosByType(fundType)

    fun listFundCode(): MutableList<String>? = dao.listFundCode()

    /** 只删当前分组的关联，不动主表 */
    fun delete(fundcode: String, fundType: Int) = FundGroupRefRepository.delete(fundcode, fundType)

    fun getMaxSortId(): Int = FundGroupRefRepository.getMaxSortId()

    fun getFundInfo(fundcode: String, fundType: Int): FundInfo? = dao.getFundInfo(fundcode, fundType)

    /** 仅取名称用：任取一条即可 */
    fun getAnyFundInfo(fundcode: String): FundInfo? = dao.getAnyFundInfo(fundcode)
}
