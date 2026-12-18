package com.sjl.fund.mvi

import android.text.TextUtils
import androidx.lifecycle.viewModelScope
import com.sjl.core.mvvm.BaseViewModel
import com.sjl.core.util.log.LogUtils
import com.sjl.fund.data.FundDataSource
import com.sjl.fund.data.FundFromDb
import com.sjl.fund.data.FundFromSp
import com.sjl.fund.entity.FundInfo
import com.sjl.fund.entity.IndexData
import com.sjl.fund.db.repository.FundInfoRepository
import com.sjl.fund.net.ApiRepository
import com.sjl.fund.net.IndexRepository
import com.sjl.fund.net.RetrofitClient
import org.json.JSONObject
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import retrofit2.HttpException
import retrofit2.await

/**
 * 主页ViewModel - 支持双Tab和指数行情
 * @author Kelly
 * @version 2.0.0
 */
class FundListViewModel2 : BaseViewModel(), FundDataSource {

    private val _viewState = MutableSharedFlow<FundListUiState>()
    val viewState: SharedFlow<FundListUiState>
        get() = _viewState

    /**
     * 接收事件
     */
    private val userIntent = MutableSharedFlow<FundListIntent>()

    // 当前选中分组ID（0=自选、1=其它为内置，>=2 为自定义分组）
    var currentFundType = 0

    init {
        viewModelScope.launch {
            userIntent.collect {
                when (it) {
                    is FundListIntent.RefreshData -> refreshData()
                    is FundListIntent.SortData -> sortData(it.data)
                    is FundListIntent.DeleteFund -> deleteFund(it.fundCode, it.fundType)
                    is FundListIntent.Update -> update(it.fundInfo)
                    is FundListIntent.MoveFund -> {
                        deleteFund(it.fundCode, it.oldFundType)
                        insertFund(it.newFundInfo)
                        _viewState.emit(FundListUiState.LoadSuccess(it.newFundInfo, it.newFundInfo.fundType))
                    }
                    is FundListIntent.SaveFundCode -> saveFundCode(
                        it.fundCode,
                        it.holdFlag,
                        it.fundMoney,
                        it.fundType,
                        it.operateType,
                        it.name
                    )
                    is FundListIntent.LoadIndexData -> loadIndexData()
                    is FundListIntent.LoadPageFunds -> loadPageFunds(it.funds)
                    is FundListIntent.LoadMore -> loadMore()
                    is FundListIntent.SwitchTab -> {
                        currentFundType = it.fundType
                    }
                    else -> {}
                }
            }
        }
    }


    /**
     * 分发用户事件
     * @param viewAction
     */
    fun dispatch(viewAction: FundListIntent) {
        try {
            viewModelScope.launch {
                userIntent.emit(viewAction)
            }
        } catch (e: Exception) {
        }
    }


    val dataSourceType = 0
    val fundDataSource: FundDataSource by lazy {

        when (dataSourceType) {
            0 -> FundFromDb()
            1 -> FundFromSp()
            else -> {
                throw IllegalArgumentException("非法数据源")
            }
        }
    }


    companion object {
        const val PAGE_SIZE = 20
    }

    /** 当前分页页码（从 0 开始）；刷新/切分组时重置 */
    private var currentPage = 0

    /** 从数据库分页加载首页（LIMIT/OFFSET），不再一次性读全表 */
    private fun loadDatas() {
        LogUtils.i("开始加载数据（数据库分页）")

        launchUI({
            currentPage = 0
            val firstPage = FundInfoRepository.listFundInfosByTypePaged(
                currentFundType, PAGE_SIZE, currentPage * PAGE_SIZE
            ) ?: mutableListOf()
            val total = FundInfoRepository.countFundInfosByType(currentFundType)
            LogUtils.i("首页基金：${firstPage.size} / 总数：$total")
            _viewState.emit(FundListUiState.InitSuccess(firstPage))
            // 实时净值只刷新本页
            if (firstPage.isNotEmpty()) loadPageFundsInternal(firstPage)
        }, {
            _viewState.emit(FundListUiState.LoadFinish(200))
        }, { e ->
            _viewState.emit(FundListUiState.LoadError(e))
        })
    }

    /** 上拉加载下一页（数据库分页） */
    private fun loadMore() {
        launchUI({
            currentPage++
            val page = FundInfoRepository.listFundInfosByTypePaged(
                currentFundType, PAGE_SIZE, currentPage * PAGE_SIZE
            ) ?: mutableListOf()
            val total = FundInfoRepository.countFundInfosByType(currentFundType)
            val hasMore = (currentPage + 1) * PAGE_SIZE < total
            LogUtils.i("加载更多：第 $currentPage 页 ${page.size} 条 / 总数：$total")
            _viewState.emit(FundListUiState.LoadMoreSuccess(page, hasMore))
            if (page.isNotEmpty()) loadPageFundsInternal(page)
        }, {}, { e ->
            LogUtils.e("加载更多失败", e)
            _viewState.emit(FundListUiState.LoadMoreError)
        })
    }

    /**
     * 只刷新指定页的基金实时净值（分页加载 / 首屏可见页），避免一次性请求全部基金浪费流量
     */
    private fun loadPageFunds(funds: List<FundInfo>) {
        launchUI({
            loadPageFundsInternal(funds)
        }, {}, { e ->
            LogUtils.e("分页加载基金净值失败", e)
        })
    }

    /** 在已有协程上下文中逐只请求实时净值 */
    private suspend fun loadPageFundsInternal(funds: List<FundInfo>) {
        for (value in funds) {
            requestServer(
                value.fundcode, value.sortId, value.holdFlag, value.holdMoney,
                value.fundType, value.createTime, value.operateType
            )
        }
    }

    /**
     * 加载指数行情数据
     */
    private fun loadIndexData() {
        launchUI({
            val indexList = IndexRepository.loadIndexQuotes()
            _viewState.emit(FundListUiState.IndexDataLoaded(indexList))
        }, {}, { e ->
            LogUtils.e("加载指数数据失败", e)
        })
    }

    private suspend fun requestServer(
        fundCode: String,
        sortId: Int,
        holdFlag: Int,
        fundMoney: Double,
        fundType: Int,
        createTime: Long = 0L,
        operateType: Int,
        name: String = ""
    ) {
        // 名称取主表已有记录；持仓是分组内独立的，直接用本次传入的值写进该分组关联行
        val existing = FundInfoRepository.getAnyFundInfo(fundCode)
        val finalCreateTime = if (existing != null && existing.createTime > 0L) existing.createTime else createTime

        ApiRepository.getFundInfoV2(fundCode)
        .map {
            // 新浪返回为 GBK 编码，按 GBK 解码以获取正确的中文基金名称（数字字段为 ASCII，不受影响）
            val json = String(it.source().readByteArray(), charset("GBK"))
            LogUtils.i("string:${json}")
                // 基金名称：添加时优先用搜索返回的名称，否则取数据库已有记录
                val fundName = name.ifEmpty { existing?.name ?: "" }
                val fundInfo = FundInfo(
                    fundcode = fundCode,
                    name = fundName,
                    dwjz = "", gsz = "", gszzl = "", gztime = "", jzrq = "",
                    sortId = 0, holdFlag = 1, holdMoney = 0.0, fundType = 0
                )
                // 用新浪盘中估值填充
                // 盘中估值（新浪）
                ApiRepository.applySinaFundInfo(json, fundInfo)
                // 确认净值 + 昨日涨跌幅（东方财富 lsjz，对应"上次净值"区）
                correctNetValueByLsjz(fundCode, fundInfo)
                fundInfo
            }.catch { e ->
                // 异常处理
                LogUtils.e("s:${fundCode},请求异常", e)
                if (e is HttpException && e.code() == 404) {
                    deleteFund(fundCode, fundType)
                }
            }.collect {
                it.sortId = sortId
                it.holdFlag = holdFlag
                it.holdMoney = fundMoney
                it.fundType = fundType
                it.createTime = finalCreateTime
                it.operateType = operateType
                _viewState.emit(FundListUiState.LoadSuccess(it, fundType))
                insertFund(it)
            }


    }

    /**
     * 用官方历史净值接口 lsjz 的最新一条修正 FundInfo 的确认净值字段。
     * fundgz 的 dwjz 常滞后一天、gsz 为盘中估值，与支付宝单位净值对不上；
     * lsjz 已验证与支付宝一致。不再覆盖 gsz/gszzl（盘中估值保留 fundgz 原始值）。
     */
    private suspend fun correctNetValueByLsjz(fundCode: String, fundInfo: FundInfo) {
        try {
            val resp = RetrofitClient.api.getFundHistoryNetValue(
                fundCode = fundCode, pageSize = 1
            ).await()
            val root = JSONObject(resp.string())
            val data = root.optJSONObject("Data") ?: return
            val lsjz = data.optJSONArray("LSJZList") ?: return
            if (lsjz.length() == 0) return
            val obj = lsjz.getJSONObject(0)
            val dwjz = obj.optString("DWJZ", "")
            val jzzzl = obj.optString("JZZZL", "")
            val fsrq = obj.optString("FSRQ", "")
            if (dwjz.isNotEmpty()) {
                fundInfo.dwjz = dwjz     // 确认净值
                fundInfo.jzrq = fsrq     // 确认净值日期
                fundInfo.jzzzl = jzzzl   // 确认净值日涨跌幅
                // gsz/gszzl/gztime 保持 fundgz 盘中估值，不再覆盖
            }
        } catch (e: Exception) {
            LogUtils.e("s:$fundCode,lsjz修正净值失败，沿用fundgz数据", e)
        }
    }


    override fun listFundCodeList(): MutableList<String>? {
        val listFundCode = fundDataSource.listFundCodeList()
        return listFundCode
    }

    override fun listFundInfos(): MutableList<FundInfo>? {
        return fundDataSource.listFundInfos()
    }

    override fun listFundInfosByType(fundType: Int): MutableList<FundInfo>? {
        return fundDataSource.listFundInfosByType(fundType)
    }


    @Synchronized
    override fun deleteFund(fundCode: String, fundType: Int) {
        if (TextUtils.isEmpty(fundCode)) {
            return
        }
        fundDataSource.deleteFund(fundCode, fundType)

    }

    override fun sortFund(data: MutableList<FundInfo>) {
        fundDataSource.sortFund(data)
    }

    override fun insertFund(fundInfo: FundInfo) {
        fundDataSource.insertFund(fundInfo)
    }

    override fun getMaxSortId(): Int {
        return fundDataSource.getMaxSortId() + 1
    }


    fun saveFundCode(fundCode: String, holdFlag: Int, fundMoney: Double, fundType: Int, operateType: Int, name: String = "") {
        if (TextUtils.isEmpty(fundCode)) {
            return
        }
        launchUI({
            val newSortId = getMaxSortId()
            requestServer(fundCode, newSortId, holdFlag, fundMoney, fundType, System.currentTimeMillis(), operateType, name)
        })
    }

    fun refreshData() {
        LogUtils.i("定时执行")
        loadDatas()
    }

    fun sortData(data: MutableList<FundInfo>) {
        fundDataSource.sortFund(data)
    }


    fun update(fundInfo: FundInfo) {
        insertFund(fundInfo)
        launchUI({
            _viewState.emit(FundListUiState.LoadSuccess(fundInfo, fundInfo.fundType))
        })


    }


}

sealed class FundListIntent {
    object RefreshData : FundListIntent()
    object LoadIndexData : FundListIntent()
    /** 只刷新指定页基金的实时净值（分页加载） */
    data class LoadPageFunds(val funds: List<FundInfo>) : FundListIntent()
    /** 上拉加载下一页（数据库分页） */
    object LoadMore : FundListIntent()
    data class SwitchTab(val fundType: Int) : FundListIntent()
    data class SortData(val data: MutableList<FundInfo>) : FundListIntent()
    data class DeleteFund(val fundCode: String, val fundType: Int = 0) : FundListIntent()
    data class Update(val fundInfo: FundInfo) : FundListIntent()
    /** 移动分组：删除原分组记录，再把基金写入新分组 */
    data class MoveFund(val fundCode: String, val oldFundType: Int, val newFundInfo: FundInfo) : FundListIntent()
    data class SaveFundCode(val fundCode: String, val holdFlag: Int, val fundMoney: Double, val fundType: Int = 0, val operateType: Int = 0, val name: String = "") :
        FundListIntent()
}


sealed class FundListUiState {

    data class InitSuccess(val resData: MutableList<FundInfo>?) : FundListUiState()
    /** 数据库分页加载的下一页数据；hasMore 表示是否还有更多 */
    data class LoadMoreSuccess(val resData: MutableList<FundInfo>, val hasMore: Boolean) : FundListUiState()
    object LoadMoreError : FundListUiState()
    data class LoadError(val error: Throwable) : FundListUiState()
    data class LoadFinish(val code: Int) : FundListUiState()
    data class LoadSuccess(val resData: FundInfo, val fundType: Int = 0) : FundListUiState()
    data class IndexDataLoaded(val indexList: List<IndexData>) : FundListUiState()

}
