package com.sjl.fund.entity

/**
 * 黄金行情数据
 * 数据来源：新浪财经 hq.sinajs.cn（hf_XAU 伦敦金 / hf_GC 纽约黄金 / gds_AUTD 黄金延期 / gds_AU9999 沪金99）
 *
 * @author Kelly
 * @version 1.0.0
 * @filename GoldData
 * @time 2026/12/17 17:05
 */
data class GoldData(
    val code: String,          // 新浪代码，如 hf_XAU
    val name: String,          // 品种名称，如"伦敦金（现货黄金）"
    val price: String,         // 当前价
    val change: String,        // 涨跌额（现价 - 昨收）
    val changePercent: String, // 涨跌幅%
    val open: String,          // 今开
    val prevClose: String,     // 昨收
    val high: String,          // 最高
    val low: String,           // 最低
    val time: String           // 更新时间（时间 + 日期）
)
