package com.sjl.fund.mvi.fragment

import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.sjl.core.mvvm.BaseViewModelFragment
import com.sjl.fund.R
import com.sjl.fund.adapter.GoldListAdapter
import com.sjl.fund.mvi.GoldIntent
import com.sjl.fund.mvi.GoldViewModel
import kotlinx.android.synthetic.main.gold_activity.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 黄金行情页（MVI，作为底部导航 tab 之一）
 *
 * @author Kelly
 * @version 1.0.0
 * @filename GoldFragment
 * @time 2026/12/17 17:14
 */
class GoldFragment : BaseViewModelFragment<GoldViewModel>() {

    override fun getLayoutId(): Int = R.layout.gold_activity

    private var adapter: GoldListAdapter? = null

    override fun initView() {
        swipeRefreshLayout.setColorSchemeColors(resources.getColor(R.color.colorPrimary))
        recycleView.layoutManager = LinearLayoutManager(requireContext())
        adapter = GoldListAdapter()
        recycleView.adapter = adapter
    }

    override fun initListener() {
        swipeRefreshLayout.setOnRefreshListener {
            viewModel.dispatch(GoldIntent.Refresh)
        }
    }

    override fun initData() {
        viewModel.dispatch(GoldIntent.LoadData)
    }

    override fun startObserve() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.viewState.collect { state ->
                // loading 态只收起/保持刷新控件，不重设列表，避免动画在刷新开始与完成时各播一次
                if (state.loading) {
                    if (!swipeRefreshLayout.isRefreshing) swipeRefreshLayout.isRefreshing = true
                    return@collect
                }
                if (swipeRefreshLayout.isRefreshing) {
                    swipeRefreshLayout.isRefreshing = false
                }
                if (state.goldList.isNotEmpty()) {
                    // 列表与曲线一次性设置，只触发一次刷新
                    adapter?.setData(state.goldList.toMutableList(), state.klineMap)
                }
            }
        }
    }

    override fun onFirstUserVisible() {}

    override fun onUserVisible() {}

    override fun onUserInvisible() {}
}
