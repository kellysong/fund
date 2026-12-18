package com.sjl.fund.mvi

import com.sjl.core.mvvm.BaseViewModel
import com.sjl.core.util.log.LogUtils
import com.sjl.fund.entity.GoldData
import com.sjl.fund.entity.GoldKlineData
import com.sjl.fund.net.GoldRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 用户意图 */
sealed class GoldIntent {
    object LoadData : GoldIntent()
    object Refresh : GoldIntent()
}

/** UI 状态 */
data class GoldUiState(
    val loading: Boolean = false,
    val goldList: List<GoldData> = emptyList(),
    val klineMap: Map<String, GoldKlineData> = emptyMap(),
    val error: String? = null
)

/**
 * 黄金行情页 ViewModel（MVI）
 *
 * @author Kelly
 * @version 1.0.0
 * @filename GoldViewModel
 * @time 2026/12/17 17:08
 */
class GoldViewModel : BaseViewModel() {

    private val _viewState = MutableStateFlow(GoldUiState())
    val viewState: StateFlow<GoldUiState> = _viewState.asStateFlow()

    fun dispatch(intent: GoldIntent) {
        when (intent) {
            is GoldIntent.LoadData, is GoldIntent.Refresh -> loadData()
        }
    }

    private fun loadData() {
        _viewState.value = _viewState.value.copy(loading = true, error = null)
        launchUI({
            val list = GoldRepository.loadGoldList()
            // 并发拉取两个品种的日K，单个失败不影响列表展示
            val klines = coroutineScope {
                list.map { gold ->
                    async { gold.code to GoldRepository.loadKline(gold.code) }
                }.awaitAll().mapNotNull { (code, kline) -> kline?.let { code to it } }.toMap()
            }
            _viewState.value = _viewState.value.copy(
                loading = false,
                goldList = list,
                klineMap = klines,
                error = null
            )
        }, {}, { e ->
            LogUtils.e("加载黄金行情失败", e)
            _viewState.value = _viewState.value.copy(loading = false, error = e.message)
        })
    }
}
