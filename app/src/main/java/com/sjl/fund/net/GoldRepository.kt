package com.sjl.fund.net

import com.sjl.fund.entity.GoldData
import com.sjl.fund.entity.GoldKlineData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.await
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 黄金行情数据仓库（新浪财经免费接口）
 *
 * @author Kelly
 * @version 1.0.0
 * @filename GoldRepository
 * @time 2026/12/17 17:06
 */
object GoldRepository {

    private const val GOLD_URL =
        "https://hq.sinajs.cn/list=gds_AU9999,hf_XAU"

    /** 展示顺序：国内黄金优先（沪金99），其后国际现货（伦敦金） */
    private val DISPLAY_ORDER = listOf("gds_AU9999", "hf_XAU")

    /**
     * 加载黄金行情列表
     * 返回 GBK 文本，每行：var hq_str_hf_XAU="现值,买价,卖价,均价,最高,最低,时间,昨收,开盘,...,日期,名称";
     * hf_ 与 gds_ 品种字段布局一致：[0]现价 [4]最高 [5]最低 [6]时间 [7]昨收 [8]开盘 [12]日期 [13]名称
     * 涨跌额/涨跌幅按（现价 - 昨收）计算，保留两位小数。
     */
    suspend fun loadGoldList(): List<GoldData> = withContext(Dispatchers.IO) {
        val resp = RetrofitClient.api.getGoldQuotes(GOLD_URL).await()
        // 新浪返回 GBK 编码，按 GBK 解码以获取正确的中文品种名称
        val text = String(resp.source().readByteArray(), charset("GBK"))
        val result = mutableListOf<GoldData>()
        text.lineSequence().forEach { line ->
            val match = Regex("hq_str_(\\w+)=\"(.*?)\"").find(line) ?: return@forEach
            val code = match.groupValues[1]
            val parts = match.groupValues[2].split(",")
            if (parts.size < 14) return@forEach
            val price = parts[0].toDoubleOrNull() ?: return@forEach
            val prevClose = parts[7].toDoubleOrNull() ?: 0.0
            val change = price - prevClose
            val changePercent = if (prevClose != 0.0) change / prevClose * 100 else 0.0
            result.add(
                GoldData(
                    code = code,
                    name = parts[13].ifEmpty { code },
                    price = parts[0],
                    change = format(change, signed = true),
                    changePercent = format(changePercent, signed = true),
                    open = parts[8],
                    prevClose = parts[7],
                    high = parts[4],
                    low = parts[5],
                    time = "${parts[12]} ${parts[6]}"
                )
            )
        }
        // 按展示顺序排序：国内黄金在前
        result.sortedBy { DISPLAY_ORDER.indexOf(it.code).let { idx -> if (idx < 0) Int.MAX_VALUE else idx } }
    }

    private fun format(value: Double, signed: Boolean): String {
        val rounded = BigDecimal(value).setScale(2, RoundingMode.HALF_UP).toPlainString()
        return if (signed && value > 0) "+$rounded" else rounded
    }

    /**
     * 加载日K收盘序列（近 KLINE_DAYS 日），供卡片走势曲线使用。
     * 沪金99走上金所POST接口，伦敦金走新浪日线接口。
     */
    suspend fun loadKline(code: String): GoldKlineData? = withContext(Dispatchers.IO) {
        try {
            when (code) {
                "gds_AU9999" -> loadSgeKline()
                "hf_XAU" -> loadSinaXauKline()
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    private const val KLINE_DAYS = 30

    /** 上金所：{"time":[["date",open,close,high,low],...]} -> 取 date + close */
    private suspend fun loadSgeKline(): GoldKlineData? {
        val resp = RetrofitClient.api.getSgeDailyKline("Au99.99").await()
        val root = JSONObject(resp.string())
        val arr = root.optJSONArray("time") ?: return null
        val pairs = mutableListOf<Pair<String, Float>>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONArray(i) ?: continue
            if (row.length() < 3) continue
            val date = row.optString(0)
            val close = row.optDouble(2).toFloat()
            if (date.isNotEmpty() && close > 0f) pairs.add(date to close)
        }
        return toResult("gds_AU9999", pairs)
    }

    /** 新浪 XAU 日线：var _d=([{date,open,high,low,close,...},...]) */
    private suspend fun loadSinaXauKline(): GoldKlineData? {
        val url = "https://stock2.finance.sina.com.cn/futures/api/jsonp.php/var%20_d=/" +
                "GlobalFuturesService.getGlobalFuturesDailyKLine?symbol=XAU"
        val resp = RetrofitClient.api.getGlobalFuturesDailyKline(url).await()
        val raw = String(resp.source().readByteArray(), charset("GBK"))
        val left = raw.indexOf("(")
        val right = raw.lastIndexOf(")")
        if (left < 0 || right <= left) return null
        val arr = JSONArray(raw.substring(left + 1, right))
        val pairs = mutableListOf<Pair<String, Float>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val date = obj.optString("date")
            val close = obj.optString("close").toFloatOrNull() ?: 0f
            if (date.isNotEmpty() && close > 0f) pairs.add(date to close)
        }
        return toResult("hf_XAU", pairs)
    }

    private fun toResult(code: String, pairs: List<Pair<String, Float>>): GoldKlineData? {
        val tail = pairs.takeLast(KLINE_DAYS)
        if (tail.isEmpty()) return null
        return GoldKlineData(code, tail.map { it.first }, tail.map { it.second })
    }
}
