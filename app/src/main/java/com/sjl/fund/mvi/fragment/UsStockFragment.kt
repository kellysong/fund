package com.sjl.fund.mvi.fragment

import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.sjl.core.mvvm.BaseViewModelFragment
import com.sjl.fund.R
import com.sjl.fund.adapter.UsIndexAdapter
import com.sjl.fund.adapter.UsSectorAdapter
import com.sjl.fund.mvi.UsStockIntent
import com.sjl.fund.mvi.UsStockViewModel
import com.sjl.fund.util.PageLoading
import kotlinx.android.synthetic.main.us_stock_activity.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 美股行情页面（指数 + 板块涨跌，作为底部导航 tab 之一）
 * 采用 MVI 模式，参考 FundListFragment / SectorFlowActivity
 * @author Kelly
 * @version 1.0.0
 */
class UsStockFragment : BaseViewModelFragment<UsStockViewModel>() {

    override fun getLayoutId(): Int = R.layout.us_stock_activity

    private var indexAdapter: UsIndexAdapter? = null
    private var sectorAdapter: UsSectorAdapter? = null

    // 页面加载 loading（统一封装，复用 PageLoading）
    private val pageLoading by lazy { PageLoading(requireActivity()) }

    override fun initView() {
        // 刷新
        iv_refresh.setOnClickListener {
            viewModel.dispatch(UsStockIntent.Refresh)
        }

        // 板块排序（点击图标切换升降序，仅本地重排）
        iv_sort.setOnClickListener {
            viewModel.sectorAscending = !viewModel.sectorAscending
            viewModel.dispatch(UsStockIntent.SortSector)
        }

        // 指数横向列表
        rv_index.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        indexAdapter = UsIndexAdapter()
        rv_index.adapter = indexAdapter

        // 板块列表
        rv_sector.layoutManager = LinearLayoutManager(requireContext())
        sectorAdapter = UsSectorAdapter()
        rv_sector.adapter = sectorAdapter
    }

    override fun initListener() {
    }

    override fun initData() {
        viewModel.dispatch(UsStockIntent.LoadData)
    }

    override fun startObserve() {
        // 推迟到 RESUMED（窗口首帧可绘制）后订阅，避免首屏 loading 在首帧绘制前被消费/收起而不可见
        viewLifecycleOwner.lifecycleScope.launchWhenResumed {
            viewModel.viewState.collect { state ->
                if (state.loading) {
                    pageLoading.show()
                    return@collect
                }
                pageLoading.hide()
                indexAdapter?.setNewInstance(state.indexes)
                sectorAdapter?.setNewInstance(state.sectors)
            }
        }
    }

    override fun onFirstUserVisible() {}

    override fun onUserVisible() {}

    override fun onUserInvisible() {}
}
