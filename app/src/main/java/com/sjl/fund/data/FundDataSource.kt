package com.sjl.fund.data

import com.sjl.fund.entity.FundInfo

/**
 * TODO
 * @author Kelly
 * @version 1.0.0
 * @filename FundDataSource
 * @time 2021/4/16 11:23
 * @copyright(C) 2021 song
 */

interface FundDataSource {
    /**
     *
     * @return MutableList<String>?
     */
    @Deprecated(message = "停用")
    fun listFundCodeList(): MutableList<String>?

    /**
     *
     * @return MutableList<FundInfo>?
     */
    fun listFundInfos(): MutableList<FundInfo>?
    /**
     * 按分类查询基金列表
     * @param fundType Int 分组ID：0=自选，1=其它（内置），>=2 为自定义分组
     */
    fun listFundInfosByType(fundType: Int): MutableList<FundInfo>?
    /**
     * 只删除指定分组里的那条基金，不影响其它分组的同一基金
     * @param fundCode String
     * @param fundType Int 分组ID
     */
    fun deleteFund(fundCode: String, fundType: Int)

    /**
     *
     * @param data MutableList<FundInfo>
     */
    fun sortFund(data: MutableList<FundInfo>)

    /**
     *
     * @param fundInfo FundInfo
     */
    fun insertFund(fundInfo: FundInfo)

    /**
     *
     * @return Int
     */
    fun getMaxSortId(): Int
}
