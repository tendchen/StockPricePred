package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortfolioEngineTest {

    private fun fakeQuote(price: Double, prevClose: Double): StockQuote = StockQuote(
        currentPrice = price,
        change = price - prevClose,
        percentChange = if (prevClose > 0.0) ((price - prevClose) / prevClose) * 100.0 else 0.0,
        dayHigh = price,
        dayLow = price,
        afterHoursPrice = null,
        afterHoursChange = null,
        afterHoursPercentChange = null,
        afterHoursTime = null,
        lastUpdated = "12:00",
        chartPoints = emptyList(),
        chartTimestamps = emptyList(),
        chartVolumes = emptyList(),
        previousClose = prevClose.toFloat(),
        backtestProbability = 0.5f,
        backtestReturn = 0f,
        hasBacktestData = false
    )

    @Test
    fun movingWeightedAverage_multipleBuysAndPartialSell_computesExactCostAndPnl() {
        val txs = listOf(
            // Buy 10 @ 100 -> cost 1000, avg 100
            TradeTransaction("1", "US", "NVDA", TradeType.BUY, "2026-12-01", 100.0, 10.0, fee = 0.0, createdAtEpochSec = 1),
            // Buy 10 @ 120 -> cost 2200, shares 20, avg 110
            TradeTransaction("2", "US", "NVDA", TradeType.BUY, "2026-12-05", 120.0, 10.0, fee = 0.0, createdAtEpochSec = 2),
            // Sell 5 @ 140 -> realized = (140 - 110) * 5 = +150; remaining 15 shares @ avg 110 (cost 1650)
            TradeTransaction("3", "US", "NVDA", TradeType.SELL, "2026-12-10", 140.0, 5.0, fee = 0.0, createdAtEpochSec = 3)
        )

        // Live price 130, prevClose 125
        val summary = calculatePortfolioSummary(
            market = "US",
            transactions = txs,
            quotes = mapOf("NVDA" to fakeQuote(price = 130.0, prevClose = 125.0)),
            todayDate = "2026-12-15"
        )

        val pos = summary.positionsBySymbol["NVDA"]
        assertNotNull(pos)
        pos!!
        assertEquals(15.0, pos.holdingShares, 1e-6)
        assertEquals(110.0, pos.averageCost, 1e-6)
        assertEquals(1650.0, pos.investedCost, 1e-6)
        assertEquals(2200.0, pos.totalBoughtCost, 1e-6)
        assertEquals(1950.0, pos.marketValue, 1e-6) // 15 * 130
        assertEquals(300.0, pos.unrealizedPnl, 1e-6) // 1950 - 1650
        assertEquals((300.0 / 1650.0) * 100.0, pos.unrealizedReturnPct, 1e-4)
        assertEquals(150.0, pos.realizedPnl, 1e-6)
        assertEquals(450.0, pos.cumulativePnl, 1e-6) // 300 + 150
        assertEquals((450.0 / 2200.0) * 100.0, pos.cumulativeReturnPct, 1e-4)
        assertEquals(75.0, pos.dailyPnl, 1e-6) // 15 * (130 - 125)
        assertEquals((75.0 / (15.0 * 125.0)) * 100.0, pos.dailyReturnPct, 1e-4)
        assertEquals(100.0, pos.weightPct, 1e-4)
        assertTrue(summary.allQuotesLoaded)
    }

    @Test
    fun dailyPnl_handlesSameDayBuySameDaySellAndDayTradeAccurately() {
        val today = "2026-12-15"
        val txs = listOf(
            // Case 1: Bought TODAY @ 100, current price 102, prevClose 95 -> dailyPnl = +20 (not +70!)
            TradeTransaction("b1", "US", "AAPL", TradeType.BUY, today, 100.0, 10.0, fee = 0.0, createdAtEpochSec = 1),
            // Case 2: Held 10 from before today (prevClose 100), sold all 10 TODAY @ 105 (now price 103) -> dailyPnl = +50
            TradeTransaction("b2", "US", "MSFT", TradeType.BUY, "2026-12-01", 90.0, 10.0, fee = 0.0, createdAtEpochSec = 2),
            TradeTransaction("s2", "US", "MSFT", TradeType.SELL, today, 105.0, 10.0, fee = 0.0, createdAtEpochSec = 3),
            // Case 3: Day-trade TODAY: buy 10 @ 50, sell 10 @ 54, fee 1 each -> dailyPnl = +38
            TradeTransaction("b3", "US", "MU", TradeType.BUY, today, 50.0, 10.0, fee = 1.0, createdAtEpochSec = 4),
            TradeTransaction("s3", "US", "MU", TradeType.SELL, today, 54.0, 10.0, fee = 1.0, createdAtEpochSec = 5)
        )

        val summary = calculatePortfolioSummary(
            market = "US",
            transactions = txs,
            quotes = mapOf(
                "AAPL" to fakeQuote(price = 102.0, prevClose = 95.0),
                "MSFT" to fakeQuote(price = 103.0, prevClose = 100.0),
                "MU" to fakeQuote(price = 52.0, prevClose = 49.0)
            ),
            todayDate = today
        )

        assertEquals(20.0, summary.positionsBySymbol["AAPL"]!!.dailyPnl, 1e-6)
        assertEquals(50.0, summary.positionsBySymbol["MSFT"]!!.dailyPnl, 1e-6)
        assertEquals(38.0, summary.positionsBySymbol["MU"]!!.dailyPnl, 1e-6)
        assertEquals(108.0, summary.totalDailyPnl, 1e-6)

        // Open vs Closed split
        assertEquals(1, summary.openPositions.size)
        assertEquals("AAPL", summary.openPositions.first().symbol)
        assertEquals(2, summary.closedPositions.size)
        assertEquals(150.0 + 38.0, summary.totalRealizedPnl, 1e-6)
    }

    @Test
    fun multiStockPortfolio_separatesMarketsAndAggregatesTotalAssetsAndWeights() {
        val txs = listOf(
            // TW 2330: 1000 shares @ 900 (+fee 1280) -> cost 901,280; live 1000, prevClose 980
            TradeTransaction("t1", "TW", "2330", TradeType.BUY, "2026-11-10", 900.0, 1000.0, fee = 1280.0),
            // TW 2317: 2000 shares @ 200 -> cost 400,000; live 250, prevClose 255
            TradeTransaction("t2", "TW", "2317.TW", TradeType.BUY, "2026-11-15", 200.0, 2000.0, fee = 0.0),
            // US NVDA (must NOT leak into TW totals!)
            TradeTransaction("u1", "US", "NVDA", TradeType.BUY, "2026-11-15", 120.0, 10.0)
        )

        val twSummary = calculatePortfolioSummary(
            market = "TW",
            transactions = txs,
            quotes = mapOf(
                "2330.TW" to fakeQuote(price = 1000.0, prevClose = 980.0),
                "2317.TW" to fakeQuote(price = 250.0, prevClose = 255.0)
            ),
            todayDate = "2026-12-15"
        )

        assertEquals(2, twSummary.openPositions.size)
        assertEquals(1_301_280.0, twSummary.totalInvestedCost, 1e-4)
        assertEquals(1_500_000.0, twSummary.totalMarketValue, 1e-4) // 1,000,000 + 500,000
        assertEquals(198_720.0, twSummary.totalCumulativePnl, 1e-4)
        assertEquals((198_720.0 / 1_301_280.0) * 100.0, twSummary.totalCumulativeReturnPct, 1e-4)
        // Daily: 2330 (+20*1000 = +20,000) + 2317 (-5*2000 = -10,000) = +10,000
        assertEquals(10_000.0, twSummary.totalDailyPnl, 1e-4)
        // Weights: 2330 = 66.67%, 2317 = 33.33%
        assertEquals("2330.TW", twSummary.openPositions[0].symbol)
        assertEquals(66.6667, twSummary.openPositions[0].weightPct, 0.01)
        assertEquals(33.3333, twSummary.openPositions[1].weightPct, 0.01)

        // Missing live quote fallback keeps marketValue == investedCost and marks allQuotesLoaded = false
        val loadingSummary = calculatePortfolioSummary(
            market = "US",
            transactions = txs,
            quotes = emptyMap(),
            todayDate = "2026-12-15"
        )
        assertFalse(loadingSummary.allQuotesLoaded)
        assertEquals(1200.0, loadingSummary.totalMarketValue, 1e-6)
        assertEquals(0.0, loadingSummary.totalDailyPnl, 1e-6)
    }

    @Test
    fun validationFormattingAndJsonRoundTrip_workReliably() {
        assertTrue(isValidTradeDate("2024-02-29"))
        assertFalse(isValidTradeDate("2026-02-29"))
        assertFalse(isValidTradeDate("2026-13-01"))
        assertFalse(isValidTradeDate("2026/12/15"))

        assertEquals("2330.TW", normalizePortfolioSymbol("2330", "TW"))
        assertEquals("6488.TWO", normalizePortfolioSymbol(" 6488.two ", "TW"))
        assertEquals("NVDA", normalizePortfolioSymbol(" nvda ", "US"))

        assertEquals("+NT$12,500", formatPortfolioCurrency(12500.0, isTwMarket = true, signed = true))
        assertEquals("-NT$3,200", formatPortfolioCurrency(-3200.0, isTwMarket = true, signed = true))
        assertEquals("+$1,234.56", formatPortfolioCurrency(1234.56, isTwMarket = false, signed = true))
        assertEquals("-$98.50", formatPortfolioCurrency(-98.5, isTwMarket = false, signed = true))
        assertEquals("1,000", formatPortfolioShares(1000.0))
        assertEquals("12.25", formatPortfolioShares(12.25))
        assertEquals("+7.66%", formatPortfolioSignedPercent(7.66))
        assertEquals("0.00%", formatPortfolioSignedPercent(0.0))

        val original = listOf(
            TradeTransaction("tx_1", "TW", "2330.TW", TradeType.BUY, "2026-12-01", 980.0, 1000.0, 1396.0, "長期核心", 100L),
            TradeTransaction("tx_2", "US", "NVDA", TradeType.SELL, "2026-12-10", 142.5, 5.5, 0.0, "", 200L)
        )
        val encoded = serializeTradeTransactions(original)
        val decoded = deserializeTradeTransactions(encoded)
        assertEquals(original, decoded)
        assertTrue(deserializeTradeTransactions("invalid-json").isEmpty())
    }
}
