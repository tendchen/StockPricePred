package com.tendchen.stockpricepred

enum class BacktestConfidence {
    NONE,
    LOW,
    MEDIUM,
    HIGH
}

data class StockQuote(
    val currentPrice: Double,
    val change: Double,
    val percentChange: Double,
    val dayHigh: Double?,
    val dayLow: Double?,
    val afterHoursPrice: Double?,
    val afterHoursChange: Double?,
    val afterHoursPercentChange: Double?,
    val afterHoursTime: String? = null,
    val lastUpdated: String,
    val chartPoints: List<Float>,
    val chartTimestamps: List<Long>,
    val chartVolumes: List<Float>,
    val previousClose: Float,
    val backtestProbability: Float,
    val backtestReturn: Float,
    val hasBacktestData: Boolean = true,
    val companyName: String? = null,
    val backtestSampleCount: Int = 0,
    val backtestPayoffRatio: Float? = null,
    val backtestMaxDrawdown: Float? = null,
    val backtestConfidence: BacktestConfidence = BacktestConfidence.NONE
)

enum class TaiexDisplayMode(val code: Int, val shortLabel: String) {
    HIDDEN(0, "隱藏"),
    TEXT(1, "精簡"),
    CARD(2, "名片");

    companion object {
        fun fromCode(code: Int): TaiexDisplayMode = entries.firstOrNull { it.code == code } ?: CARD
    }
}
