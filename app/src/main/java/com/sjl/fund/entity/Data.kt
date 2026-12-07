package com.sjl.fund.entity

import android.graphics.Bitmap
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * {"fundcode":"001970","name":"泰信鑫选灵活配置混合A","jzrq":"2021-04-09","dwjz":"1.1610","gsz":"1.1406","gszzl":"-1.76","gztime":"2021-04-12 15:00"}
 * @property dwjz String
 * @property fundcode String
 * @property gsz String
 * @property gszzl String
 * @property gztime String
 * @property jzrq String
 * @property name String
 * @constructor
 */
@Entity(tableName = "fund_info")
data class FundInfo(
    //上次净值	日期 jzrq | 确认净值 dwjz | 涨跌幅 jzzzl  --getFundHistoryNetValue (lsjz)
    //今日估值	时间 gztime | 盘中净值 gsz | 涨跌幅 gszzl --getFundInfo (fundgz)
        @PrimaryKey
        val fundcode: String,
        var dwjz: String,   // 最新确认单位净值（来自 lsjz 接口）
        var gsz: String,    // 盘中实时估值（来自 fundgz 接口，交易时段有效）
        var gszzl: String,  // 盘中估值涨跌幅（来自 fundgz 接口）
        var gztime: String,
        var jzrq: String,   // 确认净值日期（来自 lsjz 接口）
        var name: String,
        var sortId: Int,
        /**
         * 0未持有，1持有
         */
        @ColumnInfo(defaultValue = "1")
        var holdFlag: Int,
        @ColumnInfo(defaultValue = "0")
        var holdMoney: Double,
        /**
         * 基金分组ID：0=自选，1=其它（内置），>=2 为自定义分组，对应 fund_group.id
         */
        @ColumnInfo(defaultValue = "0")
        var fundType: Int,
        /**
         * 添加时间戳，用于按添加时间降序排列
         */
        @ColumnInfo(defaultValue = "0")
        var createTime: Long = 0L,

){
    @Ignore  // 将忽略的字段放在类体内
    var operateType: Int = 0
    var jzzzl: String = ""  // 确认净值的日涨跌幅（来自 lsjz 接口）
}

/**
 * 基金与分组的关联关系：一只基金可属于多个分组，一条关系一行；
 * sortId/持仓都是分组内独立的（同一基金在不同分组可有不同的持仓）
 *
 * @author Kelly
 * @version 1.0.0
 * @filename FundGroupRef
 * @time 2026/12/07 16:55
 */
@Entity(
    tableName = "fund_group_ref",
    primaryKeys = ["fundcode", "groupId"],
    indices = [Index("groupId"), Index("fundcode")]
)
data class FundGroupRef(
    val fundcode: String,
    val groupId: Int,
    @ColumnInfo(defaultValue = "0")
    var sortId: Int = 0,
    /** 0未持有，1持有 */
    @ColumnInfo(defaultValue = "1")
    var holdFlag: Int = 1,
    @ColumnInfo(defaultValue = "0")
    var holdMoney: Double = 0.0
)

/**
 * 基金自定义分组：0=自选，1=其它为内置分组，>=2 为用户自定义分组
 *
 * @author Kelly
 * @version 1.0.0
 * @filename FundGroup
 * @time 2026/12/07 15:03
 */
@Entity(tableName = "fund_group")
data class FundGroup(
    /** 分组ID，与 FundInfo.fundType 对应；内置分组固定为 0/1 */
    @PrimaryKey(autoGenerate = false)
    var id: Int = 0,
    /** 分组名称 */
    var name: String = "",
    /** 显示顺序 */
    @ColumnInfo(defaultValue = "0")
    var sortId: Int = 0
)

/**
 * 基金历史净值数据
 * {"FSRQ":"2021-04-09","DWJZ":"1.1610","LJJZ":"1.1610","JZZZL":"-1.76"}
 */
data class FundHistoryNetValue(
    val FSRQ: String,  // 发生日期
    val DWJZ: String,  // 单位净值
    val LJJZ: String,  // 累计净值
    val JZZZL: String  // 净值增长率
)

/**
 * 基金业绩走势数据点
 */
data class FundTrendPoint(
    val date: String,       // 日期 yyyy-MM-dd
    val netValue: Float,    // 单位净值
    val timestamp: Long = 0L // 时间戳（毫秒），用于区间过滤
)

/**
 * 基金持仓信息
 */
data class FundHolding(
    val GPDM: String,      // 股票代码
    val GPJC: String,      // 股票简称
    val JZBL: String,      // 净值占比
    var PCTNVCHG: String = "--",  // 持仓变动（较上期，需额外计算）
    var dailyChange: String = "--",  // 当日涨跌（需要额外获取）
    var marketValue: String = "--"   // 持仓市值
)

/**
 * 基金债券持仓信息（重仓债券）
 */
data class FundBondHolding(
    val ZQDM: String,      // 债券代码
    val ZQMC: String,      // 债券名称
    val JZBL: String,      // 占净值比例
    var PCTNVCHG: String = "--"  // 较上期变动（需对比上一报告期计算）
)

/**
 * 资产配置占比（饼图切片）：股票/债券/现金/其它
 */
data class AssetAllocationSlice(
    val name: String,    // 股票/债券/现金/其它
    val percent: Float   // 占比(%)
)

/**
 * 基金历史业绩（阶段涨跌幅）
 * 数据来自 pingzhongdata.js 中的 syl_* 字段
 */
data class FundPerformance(
    val period: String,     // 时间段文字，如 "近1月"
    val periodKey: String,  // 时间段key，如 "1m"
    val fundReturn: String, // 基金涨跌幅，如 "+5.23%"
    val rank: String = "--" // 同类排名（预留）
)

/**
 * 基金详情数据（整合所有信息）
 */
data class FundDetail(
    val fundInfo: FundInfo,
    val historyNetValues: List<FundHistoryNetValue>,
    val trendPoints: List<FundTrendPoint>,
    val holdings: List<FundHolding>
)

/**
 * 指数行情数据
 * 上证指数: sh000001, 深证成指: sz399001, 创业板指: sz399006, 科创50: sh000688
 */
data class IndexData(
    val name: String,        // 指数名称，如"上证指数"
    val code: String,        // 指数代码
    val price: String,       // 当前点位
    val change: String,      // 涨跌额
    val changePercent: String // 涨跌幅
)

/**
 * 板块主力资金流向数据
 * 数据来源：天天基金/东方财富 push2.eastmoney.com 板块资金流接口
 * @property code 板块代码 (f12)
 * @property name 板块名称 (f14)
 * @property changePercent 涨跌幅(%) (f3)
 * @property mainNetInflow 主力净流入(元) (f164)
 * @property mainNetInflowPercent 主力净占比(%) (f184)
 * @property extraLargeNetInflow 超大单净流入(元) (f66)
 * @property largeNetInflow 大单净流入(元) (f72)
 * @property mediumNetInflow 中单净流入(元) (f78)
 * @property smallNetInflow 小单净流入(元) (f84)
 */
data class UsIndexData(
    val name: String,   // 指数名称
    val price: String,  // 当前点位
    val change: String, // 涨跌额
    val changePercent: String // 涨跌幅%
)

data class UsSectorData(
    val name: String,      // 板块名称
    val leader: String,    // 领涨股
    val changePercent: Double, // 板块涨跌幅%
    val leaderChangePercent: Double, // 领涨股涨幅%
    val stockCount: Int    // 成分股数量
)

data class SectorFlowData(
    val code: String,
    val name: String,
    val changePercent: Double,
    val mainNetInflow: Double,
    val mainNetInflowPercent: Double,
    val extraLargeNetInflow: Double,
    val largeNetInflow: Double,
    val mediumNetInflow: Double,
    val smallNetInflow: Double
)

