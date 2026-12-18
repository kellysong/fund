package com.sjl.fund.widget

import android.graphics.Color
import android.view.View
import android.widget.TextView
import androidx.viewpager2.widget.ViewPager2
import com.airbnb.lottie.LottieAnimationView
import com.sjl.fund.R

/**
 * 底部导航辅助类：宿主 Activity 的 view_bottom_tab 布局，
 * 负责 Lottie 图标选中动画与 ViewPager2 双向联动。
 * Lottie 动画关键帧：0=灰色（未选中），15~30=蓝色（选中），45=回到灰。
 *
 * @author Kelly
 * @version 2.0.0
 * @filename BottomTabHelper
 * @time 2026/12/17 17:12
 */
object BottomTabHelper {

    const val TAB_FUND = 0
    const val TAB_GOLD = 1
    const val TAB_US = 2

    private val SELECTED = Color.parseColor("#1677FF")
    private val NORMAL = Color.parseColor("#999999")

    /** 选中态 Lottie 停留帧（蓝色区间 15~30） */
    private const val SELECTED_FRAME = 18

    private val TAB_VIEWS = listOf(
        Triple(R.id.tab_fund, R.id.lottie_tab_fund, R.id.tv_tab_fund),
        Triple(R.id.tab_gold, R.id.lottie_tab_gold, R.id.tv_tab_gold),
        Triple(R.id.tab_us, R.id.lottie_tab_us, R.id.tv_tab_us)
    )

    /** 绑定宿主视图与 ViewPager2：tab 点击切页、翻页同步 tab 选中态 */
    fun bind(root: View, viewPager: ViewPager2) {
        // 记录已应用的 tab，避免点击切页时动画被 onPageSelected 重复播放
        var lastPosition = viewPager.currentItem

        TAB_VIEWS.forEachIndexed { index, (tabId, _, _) ->
            root.findViewById<View>(tabId).setOnClickListener {
                if (index != lastPosition) {
                    // 页面已不再跳转 Activity，动画无需等待页面滑动完成，点击即刻播放
                    applyState(root, index, animate = true)
                    lastPosition = index
                    viewPager.setCurrentItem(index, true)
                }
            }
        }

        applyState(root, lastPosition, animate = false)

        viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                // 点击切页已即时播放动画，这里跳过，避免同一目标播放两次（闪两次）
                if (position == lastPosition) return
                // 手势滑动切页：同步选中态并播放动画
                applyState(root, position, animate = true)
                lastPosition = position
            }
        })
    }

    private fun applyState(root: View, current: Int, animate: Boolean) {
        TAB_VIEWS.forEachIndexed { index, (_, lottieId, tvId) ->
            setTabState(root, lottieId, tvId, index == current, animate)
        }
    }

    private fun setTabState(root: View, lottieId: Int, tvId: Int, selected: Boolean, animate: Boolean) {
        val lottie = root.findViewById<LottieAnimationView>(lottieId)
        val tv = root.findViewById<TextView>(tvId)
        tv.setTextColor(if (selected) SELECTED else NORMAL)

        if (selected) {
            if (animate) {
                lottie.setMinFrame(0)
                lottie.setMaxFrame(SELECTED_FRAME)
                lottie.progress = 0f
                lottie.playAnimation()
            } else {
                lottie.cancelAnimation()
                lottie.frame = SELECTED_FRAME
            }
        } else {
            lottie.cancelAnimation()
            lottie.frame = 0
        }
    }
}
