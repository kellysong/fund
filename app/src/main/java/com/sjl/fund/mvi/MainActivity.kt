package com.sjl.fund.mvi

import android.view.View
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.sjl.core.mvvm.BaseActivity
import com.sjl.fund.R
import com.sjl.fund.mvi.fragment.FundListFragment
import com.sjl.fund.mvi.fragment.GoldFragment
import com.sjl.fund.mvi.fragment.UsStockFragment
import com.sjl.fund.widget.BottomTabHelper

/**
 * 主页容器：底部导航（Lottie）+ ViewPager2 + 三个 Tab Fragment。
 * tab 点击与左右滑动均通过 BottomTabHelper 双向联动，页面切换不再启动新 Activity。
 *
 * @author Kelly
 * @version 1.0.0
 * @filename MainActivity
 * @time 2026/12/17 18:22
 */
class MainActivity : BaseActivity() {

    override fun getLayoutId(): Int = R.layout.activity_main

    override fun initView() {
        val viewPager = findViewById<ViewPager2>(R.id.view_pager)
        viewPager.adapter = MainPagerAdapter(this)
        BottomTabHelper.bind(findViewById<View>(R.id.bottom_tab_bar), viewPager)
    }

    override fun initListener() {}

    override fun initData() {}

    /** 三个底部 Tab：基金 / 黄金 / 美股 */
    private class MainPagerAdapter(activity: FragmentActivity) : FragmentStateAdapter(activity) {
        override fun getItemCount(): Int = 3

        override fun createFragment(position: Int) = when (position) {
            BottomTabHelper.TAB_GOLD -> GoldFragment()
            BottomTabHelper.TAB_US -> UsStockFragment()
            else -> FundListFragment()
        }
    }
}
