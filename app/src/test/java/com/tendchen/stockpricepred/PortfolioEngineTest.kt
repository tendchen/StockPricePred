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
            todayDate = "2026-12-15",
            costMethod = PortfolioCostMethod.WEIGHTED_AVERAGE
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

    @Test
    fun netBreakevenCost_nvdaPartialSell_computes160Point165AndMatchesCumulativePnl() {
        val txs = listOf(
            TradeTransaction("b1", "US", "NVDA", TradeType.BUY, "2026-10-01", 173.0, 23.0, createdAtEpochSec = 1),
            TradeTransaction("b2", "US", "NVDA", TradeType.BUY, "2026-11-01", 126.8, 36.0, createdAtEpochSec = 2),
            TradeTransaction("s1", "US", "NVDA", TradeType.SELL, "2026-12-01", 135.0, 36.0, createdAtEpochSec = 3)
        )
        val quotes = mapOf("NVDA" to fakeQuote(price = 155.0, prevClose = 150.0))

        // Default mode is NET_BREAKEVEN
        val netSummary = calculatePortfolioSummary(
            market = "US",
            transactions = txs,
            quotes = quotes,
            todayDate = "2026-12-18"
        )
        val waSummary = calculatePortfolioSummary(
            market = "US",
            transactions = txs,
            quotes = quotes,
            todayDate = "2026-12-18",
            costMethod = PortfolioCostMethod.WEIGHTED_AVERAGE
        )

        val netPos = netSummary.positionsBySymbol["NVDA"]!!
        val waPos = waSummary.positionsBySymbol["NVDA"]!!

        assertEquals(PortfolioCostMethod.NET_BREAKEVEN, netSummary.costMethod)
        assertEquals(23.0, netPos.holdingShares, 1e-6)
        // (23*173 + 36*126.8 - 36*135) / 23 = 3683.8 / 23 = 160.165217...
        assertEquals(3683.8 / 23.0, netPos.averageCost, 1e-4)
        assertEquals(3683.8, netPos.investedCost, 1e-4)
        assertEquals(8543.8 / 59.0, netPos.bookAverageCost, 1e-4)
        assertEquals(8543.8 / 59.0, waPos.averageCost, 1e-4)

        // Realized PnL from selling 36 @ 135 against book avg 144.810169...
        val expectedRealized = (135.0 - 8543.8 / 59.0) * 36.0
        assertEquals(expectedRealized, netPos.realizedPnl, 1e-4)
        assertEquals(expectedRealized, waPos.realizedPnl, 1e-4)
        assertEquals(expectedRealized, netSummary.totalRealizedPnl, 1e-4)

        val sellOutcome = netSummary.sellOutcomesByTxId["s1"]
        assertNotNull(sellOutcome)
        assertEquals(expectedRealized, sellOutcome!!.realizedPnl, 1e-4)
        assertEquals(8543.8 / 59.0, sellOutcome.avgCostAtSell, 1e-4)

        // Cumulative PnL MUST be identical across both modes (zero double counting!): 23*155 - 3683.8 = -118.80
        assertEquals(-118.8, netPos.unrealizedPnl, 1e-4)
        assertEquals(-118.8, netPos.cumulativePnl, 1e-4)
        assertEquals(-118.8, waPos.cumulativePnl, 1e-4)
        assertEquals(-118.8, netSummary.totalCumulativePnl, 1e-4)
        assertEquals(-118.8, waSummary.totalCumulativePnl, 1e-4)
    }

    @Test
    fun netBreakevenCost_resetsAfterFullExitAndHandlesZeroCostHoldings() {
        val txs = listOf(
            // Cycle 1 (fully closed): Buy 10 @ 100, Sell 10 @ 150 -> realized +500
            TradeTransaction("c1b", "US", "AAPL", TradeType.BUY, "2026-01-01", 100.0, 10.0, createdAtEpochSec = 1),
            TradeTransaction("c1s", "US", "AAPL", TradeType.SELL, "2026-02-01", 150.0, 10.0, createdAtEpochSec = 2),
            // Cycle 2 (fresh open position): Buy 10 @ 200 -> cycle resets to 200, NOT 150!
            TradeTransaction("c2b", "US", "AAPL", TradeType.BUY, "2026-03-01", 200.0, 10.0, createdAtEpochSec = 3),
            // Zero-cost / house-money holding: Buy 10 @ 100 (1000), Sell 6 @ 200 (1200) -> 4 shares, netCost = -200, avg = -50
            TradeTransaction("z1", "US", "MSFT", TradeType.BUY, "2026-01-01", 100.0, 10.0, createdAtEpochSec = 4),
            TradeTransaction("z2", "US", "MSFT", TradeType.SELL, "2026-02-01", 200.0, 6.0, createdAtEpochSec = 5)
        )
        val summary = calculatePortfolioSummary(
            market = "US",
            transactions = txs,
            quotes = mapOf(
                "AAPL" to fakeQuote(price = 210.0, prevClose = 205.0),
                "MSFT" to fakeQuote(price = 220.0, prevClose = 215.0)
            ),
            todayDate = "2026-12-18",
            costMethod = PortfolioCostMethod.NET_BREAKEVEN
        )

        val aapl = summary.positionsBySymbol["AAPL"]!!
        assertEquals(200.0, aapl.averageCost, 1e-6)
        assertEquals(500.0, aapl.realizedPnl, 1e-6)
        assertEquals(100.0, aapl.unrealizedPnl, 1e-6)
        assertEquals(600.0, aapl.cumulativePnl, 1e-6)

        val msft = summary.positionsBySymbol["MSFT"]!!
        assertEquals(4.0, msft.holdingShares, 1e-6)
        assertEquals(-50.0, msft.averageCost, 1e-6)
        assertEquals(-200.0, msft.investedCost, 1e-6)
        assertEquals(1080.0, msft.unrealizedPnl, 1e-6) // 4*220 - (-200) = 1080
        assertEquals(1080.0, msft.cumulativePnl, 1e-6) // bookUnrealized(480) + realized(600) = 1080
        assertTrue(msft.unrealizedReturnPct > 0.0)
        assertEquals("-$50.00", formatPortfolioCostPrice(msft.averageCost, isTwMarket = false))
    }

    @Test
    fun computePortfolioValueHistory_replaysMultiSymbolTradesAndMatchesLiveSummary() {
        val txs = listOf(
            // Day 1: Buy 10 NVDA @ 100
            TradeTransaction("t1", "US", "NVDA", TradeType.BUY, "2026-12-01", 100.0, 10.0, createdAtEpochSec = 1),
            // Day 3: Buy 5 AAPL @ 200 & Sell 4 NVDA @ 120 (realized +80)
            TradeTransaction("t2", "US", "AAPL", TradeType.BUY, "2026-12-03", 200.0, 5.0, createdAtEpochSec = 2),
            TradeTransaction("t3", "US", "NVDA", TradeType.SELL, "2026-12-03", 120.0, 4.0, createdAtEpochSec = 3)
        )
        val priceHistory = mapOf(
            "NVDA" to listOf(
                "2026-12-01" to 105.0,
                "2026-12-02" to 110.0,
                "2026-12-03" to 120.0,
                "2026-12-04" to 125.0
            ),
            "AAPL" to listOf(
                "2026-12-01" to 198.0,
                // Intentionally omit 2026-12-02 to verify carry-forward
                "2026-12-03" to 204.0,
                "2026-12-04" to 210.0
            )
        )
        val liveQuotes = mapOf(
            "NVDA" to fakeQuote(price = 130.0, prevClose = 125.0),
            "AAPL" to fakeQuote(price = 220.0, prevClose = 210.0)
        )

        val netSeries = computePortfolioValueHistory(
            market = "US",
            transactions = txs,
            priceHistoryBySymbol = priceHistory,
            quotes = liveQuotes,
            todayDate = "2026-12-05",
            costMethod = PortfolioCostMethod.NET_BREAKEVEN
        )
        val waSeries = computePortfolioValueHistory(
            market = "US",
            transactions = txs,
            priceHistoryBySymbol = priceHistory,
            quotes = liveQuotes,
            todayDate = "2026-12-05",
            costMethod = PortfolioCostMethod.WEIGHTED_AVERAGE
        )

        assertEquals(listOf("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05"), netSeries.map { it.date })
        // Day 1: 10 NVDA @ close 105 = 1050, cost 1000
        assertEquals(1050.0, netSeries[0].marketValue, 1e-4)
        assertEquals(1000.0, netSeries[0].investedCost, 1e-4)
        // Day 3: 6 NVDA @ 120 (720) + 5 AAPL @ 204 (1020) = 1740; net cost = (1000-480) + 1000 = 1520; WA cost = 600 + 1000 = 1600
        assertEquals(1740.0, netSeries[2].marketValue, 1e-4)
        assertEquals(1520.0, netSeries[2].investedCost, 1e-4)
        assertEquals(1600.0, waSeries[2].investedCost, 1e-4)
        // Today (2026-12-05): uses live quotes 6*130 + 5*220 = 1880, matching calculatePortfolioSummary!
        val summary = calculatePortfolioSummary(
            market = "US",
            transactions = txs,
            quotes = liveQuotes,
            todayDate = "2026-12-05",
            costMethod = PortfolioCostMethod.NET_BREAKEVEN
        )
        val last = netSeries.last()
        assertEquals(summary.totalMarketValue, last.marketValue, 1e-4)
        assertEquals(summary.totalInvestedCost, last.investedCost, 1e-4)
        assertEquals(summary.totalCumulativePnl, last.cumulativePnl, 1e-4)

        // Range filtering & compact currency formatting
        val manyPoints = (1..300).map { i ->
            PortfolioValuePoint("2026-01-${i.toString().padStart(2, '0')}", 1000.0 + i, 1000.0, i.toDouble(), 0.0, i.toDouble(), i / 10.0)
        }
        assertEquals(22, filterPortfolioValuePointsByRange(manyPoints, PortfolioChartRange.ONE_MONTH).size)
        assertEquals(130, filterPortfolioValuePointsByRange(manyPoints, PortfolioChartRange.SIX_MONTHS).size)
        assertEquals(252, filterPortfolioValuePointsByRange(manyPoints, PortfolioChartRange.ONE_YEAR).size)
        assertEquals(300, filterPortfolioValuePointsByRange(manyPoints, PortfolioChartRange.ALL).size)
        assertEquals("125萬", formatPortfolioCompactCurrency(1_250_000.0, isTwMarket = true))
        assertEquals("$12.5K", formatPortfolioCompactCurrency(12_500.0, isTwMarket = false))
    }

    @Test
    fun computePortfolioIntradayValueHistory_supportsOneDayAndFiveDaysWithTimestamps() {
        val txs = listOf(
            TradeTransaction("b1", "US", "NVDA", TradeType.BUY, "2026-12-20", 100.0, 10.0, createdAtEpochSec = 1),
            TradeTransaction("b2", "US", "AAPL", TradeType.BUY, "2026-12-24", 200.0, 5.0, createdAtEpochSec = 2)
        )
        val intradayMap = mapOf(
            "NVDA" to PortfolioIntradaySeries(
                previousClose = 108.0,
                bars = listOf(
                    PortfolioIntradayBar(1798036200L, "2026-12-23", "09:30", 110.0),
                    PortfolioIntradayBar(1798059600L, "2026-12-23", "16:00", 112.0),
                    PortfolioIntradayBar(1798122600L, "2026-12-24", "09:30", 115.0),
                    PortfolioIntradayBar(1798135200L, "2026-12-24", "13:00", 120.0)
                )
            ),
            "AAPL" to PortfolioIntradaySeries(
                previousClose = 198.0,
                bars = listOf(
                    PortfolioIntradayBar(1798036200L, "2026-12-23", "09:30", 199.0),
                    PortfolioIntradayBar(1798122600L, "2026-12-24", "09:30", 202.0),
                    PortfolioIntradayBar(1798135200L, "2026-12-24", "13:00", 210.0)
                )
            )
        )
        val quotes = mapOf(
            "NVDA" to fakeQuote(price = 120.0, prevClose = 112.0),
            "AAPL" to fakeQuote(price = 210.0, prevClose = 199.0)
        )

        // 1D: restricts to latest trading date (2026-12-24) with HH:mm timestamps
        val oneDay = computePortfolioIntradayValueHistory(
            market = "US",
            transactions = txs,
            intradayBySymbol = intradayMap,
            quotes = quotes,
            todayDate = "2026-12-24",
            isOneDay = true
        )
        assertEquals(2, oneDay.size)
        assertEquals("2026-12-24 09:30", oneDay[0].displayTime)
        assertEquals("09:30", oneDay[0].axisLabel)
        // 10*115 + 5*202 = 2160
        assertEquals(2160.0, oneDay[0].marketValue, 1e-4)
        assertEquals("2026-12-24 13:00", oneDay[1].displayTime)
        // 10*120 + 5*210 = 2250 (matches live quotes so no duplicate live point appended)
        assertEquals(2250.0, oneDay[1].marketValue, 1e-4)

        // 5D: replays transactions across days — AAPL only counted on 12/24 after buy date!
        val fiveDays = computePortfolioIntradayValueHistory(
            market = "US",
            transactions = txs,
            intradayBySymbol = intradayMap,
            quotes = quotes,
            todayDate = "2026-12-24",
            isOneDay = false
        )
        assertEquals(4, fiveDays.size)
        // 12/23 09:30: only 10 NVDA @ 110 = 1100
        assertEquals("2026-12-23 09:30", fiveDays[0].displayTime)
        assertEquals(1100.0, fiveDays[0].marketValue, 1e-4)
        assertEquals(1000.0, fiveDays[0].investedCost, 1e-4)
        // 12/24 13:00: 10 NVDA @ 120 + 5 AAPL @ 210 = 2250, cost = 2000
        assertEquals("2026-12-24 13:00", fiveDays[3].displayTime)
        assertEquals(2250.0, fiveDays[3].marketValue, 1e-4)
        assertEquals(2000.0, fiveDays[3].investedCost, 1e-4)
    }
}
