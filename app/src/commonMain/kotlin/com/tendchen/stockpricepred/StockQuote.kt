package com.tendchen.stockpricepred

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
    val companyName: String? = null
)
