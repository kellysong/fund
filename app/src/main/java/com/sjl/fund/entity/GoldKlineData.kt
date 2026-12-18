package com.sjl.fund.entity

/**
 * 黄金日K数据（用于走势曲线）
 *
 * @author Kelly
 * @version 1.0.0
 * @filename GoldKlineData
 * @time 2026/12/17 17:40
 */
data class GoldKlineData(
    val code: String,           // 品种代码，如 gds_AU9999 / hf_XAU
    val dates: List<String>,    // 日期 yyyy-MM-dd
    val closes: List<Float>     // 收盘价
)
