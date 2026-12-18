package com.sjl.fund.widget

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import kotlin.math.max

/**
 * 流式标签单选组：按可用宽度自动换行排列标签，点击互斥选中，选中项高亮。
 * 用于基金分类选择，分组多时不会像横向 RadioGroup 那样把名称挤成竖排。
 *
 * @author Kelly
 * @version 1.0.0
 * @filename FlowTagRadioGroup
 * @time 2026/12/17 16:51
 */
class FlowTagRadioGroup @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ViewGroup(context, attrs, defStyleAttr) {

    /** 标签之间的横向间距 */
    private val hGap = dp(8f)

    /** 行间距 */
    private val vGap = dp(8f)

    /** 标签内边距 */
    private val tagPaddingH = dp(12f)
    private val tagPaddingV = dp(6f)

    private var items: List<Pair<Int, String>> = emptyList()
    private var selectedId: Int = -1
    private var listener: ((Int) -> Unit)? = null
    private val tagViews = mutableListOf<TextView>()

    fun setTags(tags: List<Pair<Int, String>>, selectedId: Int = -1) {
        items = tags
        removeAllViews()
        tagViews.clear()
        this.selectedId = if (tags.any { it.first == selectedId }) {
            selectedId
        } else {
            tags.firstOrNull()?.first ?: -1
        }
        tags.forEach { (id, name) ->
            val tv = TextView(context).apply {
                text = name
                textSize = 14f
                setPadding(tagPaddingH, tagPaddingV, tagPaddingH, tagPaddingV)
                tag = id
                layoutParams = MarginLayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = hGap }
                setOnClickListener {
                    if (this@FlowTagRadioGroup.selectedId != id) {
                        this@FlowTagRadioGroup.selectedId = id
                        refreshStates()
                        listener?.invoke(id)
                    }
                }
            }
            addView(tv)
            tagViews.add(tv)
        }
        refreshStates()
    }

    fun getSelectedId(): Int = selectedId

    fun setSelectedId(id: Int) {
        if (items.any { it.first == id } && selectedId != id) {
            selectedId = id
            refreshStates()
        }
    }

    fun setOnTagSelectedListener(listener: (Int) -> Unit) {
        this.listener = listener
    }

    private fun refreshStates() {
        tagViews.forEach { tv ->
            val isSelected = tv.tag == selectedId
            tv.background = tagBackground(isSelected)
            tv.setTextColor(if (isSelected) Color.WHITE else Color.parseColor("#666666"))
        }
    }

    private fun tagBackground(isSelected: Boolean) = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(4f).toFloat()
        setColor(Color.parseColor(if (isSelected) "#1677FF" else "#F5F5F5"))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthMode = MeasureSpec.getMode(widthMeasureSpec)
        val widthSize = MeasureSpec.getSize(widthMeasureSpec)
        val heightMode = MeasureSpec.getMode(heightMeasureSpec)
        val heightSize = MeasureSpec.getSize(heightMeasureSpec)

        val availableWidth = if (widthMode == MeasureSpec.UNSPECIFIED) {
            Int.MAX_VALUE
        } else {
            widthSize - paddingLeft - paddingRight
        }

        var lineWidth = 0
        var lineHeight = 0
        var maxLineWidth = 0
        var totalHeight = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == View.GONE) continue
            measureChild(child, widthMeasureSpec, heightMeasureSpec)
            val lp = child.layoutParams as MarginLayoutParams
            val childWidth = child.measuredWidth + lp.leftMargin + lp.rightMargin
            val childHeight = child.measuredHeight + lp.topMargin + lp.bottomMargin
            if (lineWidth > 0 && lineWidth + childWidth > availableWidth) {
                maxLineWidth = max(maxLineWidth, lineWidth)
                totalHeight += lineHeight + vGap
                lineWidth = childWidth
                lineHeight = childHeight
            } else {
                lineWidth += childWidth
                lineHeight = max(lineHeight, childHeight)
            }
        }
        maxLineWidth = max(maxLineWidth, lineWidth)
        totalHeight += lineHeight

        val measuredWidth = when (widthMode) {
            MeasureSpec.EXACTLY -> widthSize
            MeasureSpec.AT_MOST -> minOf(paddingLeft + paddingRight + maxLineWidth, widthSize)
            else -> paddingLeft + paddingRight + maxLineWidth
        }
        val measuredHeight = when (heightMode) {
            MeasureSpec.EXACTLY -> heightSize
            MeasureSpec.AT_MOST -> minOf(paddingTop + paddingBottom + totalHeight, heightSize)
            else -> paddingTop + paddingBottom + totalHeight
        }
        setMeasuredDimension(measuredWidth, measuredHeight)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        var x = paddingLeft
        var y = paddingTop
        var lineHeight = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.visibility == View.GONE) continue
            val lp = child.layoutParams as MarginLayoutParams
            val childWidth = child.measuredWidth + lp.leftMargin + lp.rightMargin
            val childHeight = child.measuredHeight + lp.topMargin + lp.bottomMargin
            if (x > paddingLeft && x + childWidth > width - paddingRight) {
                x = paddingLeft
                y += lineHeight + vGap
                lineHeight = 0
            }
            val left = x + lp.leftMargin
            val top = y + lp.topMargin
            child.layout(left, top, left + child.measuredWidth, top + child.measuredHeight)
            x += childWidth
            lineHeight = max(lineHeight, childHeight)
        }
    }

    override fun generateDefaultLayoutParams(): LayoutParams =
        MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT)

    override fun checkLayoutParams(p: LayoutParams?): Boolean = p is MarginLayoutParams

    override fun generateLayoutParams(p: LayoutParams?): LayoutParams = MarginLayoutParams(p)

    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()
}
