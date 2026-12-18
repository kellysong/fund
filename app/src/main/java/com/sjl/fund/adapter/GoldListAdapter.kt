package com.sjl.fund.adapter

import android.graphics.Color
import com.chad.library.adapter.base.BaseQuickAdapter
import com.chad.library.adapter.base.viewholder.BaseViewHolder
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet
import com.sjl.fund.R
import com.sjl.fund.entity.GoldData
import com.sjl.fund.entity.GoldKlineData

/**
 * 黄金行情列表适配器（含近30日收盘走势曲线）
 *
 * @author Kelly
 * @version 1.0.0
 * @filename GoldListAdapter
 * @time 2026/12/17 17:09
 */
class GoldListAdapter : BaseQuickAdapter<GoldData, BaseViewHolder>(R.layout.item_gold_card) {

    private var klineMap: Map<String, GoldKlineData> = emptyMap()

    /** 一次性设置列表与曲线数据，只触发一次刷新，避免曲线动画播放两次 */
    fun setData(list: MutableList<GoldData>, map: Map<String, GoldKlineData>) {
        klineMap = map
        setNewInstance(list)
    }

    override fun convert(holder: BaseViewHolder, item: GoldData) {
        holder.setText(R.id.tv_gold_name, item.name)
        holder.setText(R.id.tv_gold_code, item.code)
        holder.setText(R.id.tv_gold_price, item.price)
        holder.setText(R.id.tv_gold_change, "${item.change}  ${item.changePercent}%")
        holder.setText(R.id.tv_gold_detail, "今开 ${item.open}  昨收 ${item.prevClose}  最高 ${item.high}  最低 ${item.low}")
        holder.setText(R.id.tv_gold_time, item.time)

        val changeView = holder.getView<android.widget.TextView>(R.id.tv_gold_change)
        val changeValue = item.changePercent.replace("+", "").toFloatOrNull() ?: 0f
        val color = when {
            changeValue > 0 -> "#E54545"
            changeValue < 0 -> "#2EAC69"
            else -> "#999999"
        }
        changeView.setTextColor(Color.parseColor(color))

        bindChart(holder.getView(R.id.chart_gold), klineMap[item.code], changeValue >= 0)
    }

    private fun bindChart(chart: LineChart, kline: GoldKlineData?, isUp: Boolean) {
        if (kline == null || kline.closes.isEmpty()) {
            chart.visibility = android.view.View.GONE
            return
        }
        chart.visibility = android.view.View.VISIBLE
        val dates = kline.dates
        val entries = kline.closes.mapIndexed { idx, value -> Entry(idx.toFloat(), value) }
        val lineColor = Color.parseColor(if (isUp) "#E54545" else "#2EAC69")

        chart.apply {
            description.isEnabled = false
            setTouchEnabled(false)
            setDragEnabled(false)
            setScaleEnabled(false)
            setPinchZoom(false)
            isHighlightPerTapEnabled = false
            legend.isEnabled = false
            setExtraOffsets(2f, 6f, 2f, 2f)
            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                setDrawGridLines(false)
                setLabelCount(4, true)
                textColor = Color.parseColor("#AAAAAA")
                textSize = 9f
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        val idx = value.toInt()
                        return if (idx in dates.indices) dates[idx].substring(5) else ""
                    }
                }
            }
            axisLeft.apply {
                setDrawGridLines(true)
                gridColor = Color.parseColor("#F0F0F0")
                textColor = Color.parseColor("#AAAAAA")
                textSize = 9f
                setLabelCount(3, true)
                setDrawAxisLine(false)
            }
            axisRight.isEnabled = false
        }

        // 渐变填充：曲线附近较浓，向下渐隐到透明，层次更明显
        val topAlpha = 110
        val bottomAlpha = 0
        val gradient = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.argb(topAlpha, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor)),
                Color.argb(bottomAlpha, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor))
            )
        )

        val dataSet = LineDataSet(entries, "收盘").apply {
            color = lineColor
            setDrawCircles(false)
            lineWidth = 1.8f
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawFilled(true)
            fillDrawable = gradient
            setDrawValues(false)
        }
        chart.data = LineData(listOf<ILineDataSet>(dataSet))
        // 从左到右绘制动画，曲线加载更顺滑
        chart.animateX(100)
        chart.invalidate()
    }
}
