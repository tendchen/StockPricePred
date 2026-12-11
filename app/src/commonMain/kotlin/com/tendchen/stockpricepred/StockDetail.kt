package com.tendchen.stockpricepred

import androidx.compose.runtime.Composable

@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

data class TradeTick(
    val time: String,
    val price: Double,
    val volume: Double,
    val isLots: Boolean
)

data class OrderBookLevel(
    val level: Int,
    val price: Double?,
    val priceLabel: String,
    val volume: Long
)

data class TwOrderBook(
    val bids: List<OrderBookLevel>,
    val asks: List<OrderBookLevel>
)

data class StockDetail(
    val symbol: String,
    val isTwMarket: Boolean,
    val referencePrice: Double? = null,
    val recentTrades: List<TradeTick> = emptyList(),
    val orderBook: TwOrderBook? = null,
    val lastUpdated: String = "",
    val isLoading: Boolean = true,
    val errorMessage: String? = null
)
