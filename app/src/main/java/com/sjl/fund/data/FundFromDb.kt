package com.sjl.fund.data

import com.sjl.fund.db.repository.FundInfoRepository
import com.sjl.fund.entity.FundInfo

/**
 * TODO
 * @author Kelly
 * @version 1.0.0
 * @filename FundFromDb
 * @time 2021/4/16 11:23
 * @copyright(C) 2021 song
 */
class FundFromDb : FundDataSource {
    override fun listFundCodeList(): MutableList<String>? {
       return FundInfoRepository.listFundCode()
    }

    override fun listFundInfos(): MutableList<FundInfo>? {
        return FundInfoRepository.listFundInfos()
    }

    override fun listFundInfosByType(fundType: Int): MutableList<FundInfo>? {
        return FundInfoRepository.listFundInfosByType(fundType)
    }


    override fun deleteFund(fundCode: String, fundType: Int) {
        FundInfoRepository.delete(fundCode, fundType)
    }

    override fun sortFund(data: MutableList<FundInfo>) {
      /*  data.forEachIndexed{index: Int, fundInfo: FundInfo ->
            fundInfo.sortId = index;
        }*/
        data.forEachIndexed { index, fundInfo ->
            fundInfo.sortId = data.size - 1 - index
        }
        // 排序属于分组内关系，写关联表（不覆盖基金主数据）
        FundInfoRepository.updateFundSort(data)
    }

    override fun insertFund(fundInfo: FundInfo) {
        FundInfoRepository.insert(fundInfo)
    }

    override fun getMaxSortId(): Int {
        return FundInfoRepository.getMaxSortId()
    }

}