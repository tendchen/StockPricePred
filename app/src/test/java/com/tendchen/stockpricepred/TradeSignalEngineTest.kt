package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TradeSignalEngineTest {

    private fun buildSamplePoints(
        closes: List<Double>,
        rsiLast: Double = 50.0,
        kPrev: Double = 50.0,
        dPrev: Double = 50.0,
        kLast: Double = 50.0,
        dLast: Double = 50.0,
        ma5Override: Double? = null,
        ma20Override: Double? = null,
        volumeLast: Double = 1000.0
    ): List<TechnicalPoint> {
        return closes.mapIndexed { idx, close ->
            val prevClose = if (idx > 0) closes[idx - 1] else close
            val isLast = idx == closes.lastIndex
            val isPrev = idx == closes.lastIndex - 1
            val ma5 = if (isLast && ma5Override != null) ma5Override
            else if (idx >= 4) closes.subList(idx - 4, idx + 1).average() else null
            val ma20 = if (isLast && ma20Override != null) ma20Override
            else if (idx >= 19) closes.subList(idx - 19, idx + 1).average() else null
            TechnicalPoint(
                date = "2026-11-${(idx + 1).toString().padStart(2, '0')}",
                close = close,
                ma5 = ma5,
                ma20 = ma20,
                volume = if (isLast) volumeLast else 1000.0,
                rsi14 = if (isLast) rsiLast else 50.0,
                isUp = close >= prevClose,
                open = prevClose,
                high = maxOf(close, prevClose) * 1.01,
                low = minOf(close, prevClose) * 0.99,
                k9 = when {
                    isLast -> kLast
                    isPrev -> kPrev
                    else -> 50.0
                },
                d9 = when {
                    isLast -> dLast
                    isPrev -> dPrev
                    else -> 50.0
                }
            )
        }
    }

    private fun buildSrSummary(
        currentPrice: Double,
        s1Center: Double,
        r1Center: Double,
        r2Center: Double,
        atr14: Double = 2.0
    ): SupportResistanceSummary {
        val s1 = SupportResistanceZone(
            code = "S1",
            isResistance = false,
            center = s1Center,
            low = s1Center - 1.0,
            high = s1Center + 1.0,
            distancePct = (s1Center - currentPrice) / currentPrice * 100.0,
            strength = SrStrength.STRONG,
            score = 8.0,
            touches = 3,
            reasons = listOf("前波低點")
        )
        val r1 = SupportResistanceZone(
            code = "R1",
            isResistance = true,
            center = r1Center,
            low = r1Center - 1.0,
            high = r1Center + 1.0,
            distancePct = (r1Center - currentPrice) / currentPrice * 100.0,
            strength = SrStrength.STRONG,
            score = 8.0,
            touches = 3,
            reasons = listOf("前波高點")
        )
        val r2 = SupportResistanceZone(
            code = "R2",
            isResistance = true,
            center = r2Center,
            low = r2Center - 1.0,
            high = r2Center + 1.0,
            distancePct = (r2Center - currentPrice) / currentPrice * 100.0,
            strength = SrStrength.MEDIUM,
            score = 5.0,
            touches = 2,
            reasons = listOf("長線壓力")
        )
        val shortH = SupportResistanceHorizon(
            timeframe = SrTimeframe.SHORT,
            currentPrice = currentPrice,
            atr14 = atr14,
            resistances = listOf(r1, r2),
            supports = listOf(s1)
        )
        val mediumH = shortH.copy(timeframe = SrTimeframe.MEDIUM)
        val longH = shortH.copy(timeframe = SrTimeframe.LONG)
        return SupportResistanceSummary(currentPrice, shortH, mediumH, longH)
    }

    private fun sampleQuote(
        price: Double,
        prob: Float = 68f,
        expRet: Float = 4.5f,
        samples: Int = 25,
        confidence: BacktestConfidence = BacktestConfidence.HIGH
    ): StockQuote = StockQuote(
        currentPrice = price,
        change = 1.0,
        percentChange = 1.0,
        dayHigh = price + 1.0,
        dayLow = price - 1.0,
        afterHoursPrice = null,
        afterHoursChange = null,
        afterHoursPercentChange = null,
        lastUpdated = "13:30",
        chartPoints = emptyList(),
        chartTimestamps = emptyList(),
        chartVolumes = emptyList(),
        previousClose = (price - 1.0).toFloat(),
        backtestProbability = prob,
        backtestReturn = expRet,
        hasBacktestData = samples > 0,
        backtestSampleCount = samples,
        backtestPayoffRatio = 1.8f,
        backtestConfidence = confidence
    )

    @Test
    fun computeTradeSignalReport_bullishNearSupport_returnsStrongBuyWithValidPricePlan() {
        val closes = List(25) { 95.0 + it * 0.25 } // rising gently to ~101.0
        val points = buildSamplePoints(
            closes = closes,
            rsiLast = 36.0,
            kPrev = 28.0,
            dPrev = 32.0,
            kLast = 36.0,
            dLast = 33.0, // low-mid golden cross
            ma5Override = 100.5,
            ma20Override = 99.0,
            volumeLast = 1600.0
        )
        val sr = buildSrSummary(
            currentPrice = 101.0,
            s1Center = 100.0,
            r1Center = 114.0,
            r2Center = 122.0,
            atr14 = 2.0
        )
        val afterHours = AfterHoursData(
            symbol = "2330.TW",
            institutionalDays = List(5) { idx ->
                InstitutionalDayRecord(
                    date = "2026-12-${10 + idx}",
                    displayDate = "12/${10 + idx}",
                    foreignBuyLots = 1000, foreignSellLots = 200, foreignNetLots = 800,
                    trustBuyLots = 200, trustSellLots = 50, trustNetLots = 150,
                    dealerBuyLots = 100, dealerSellLots = 50, dealerNetLots = 50,
                    totalBuyLots = 1300, totalSellLots = 300, totalNetLots = 1000
                )
            },
            mainForceDays = listOf(MainForceDayRecord("2026-12-14", "12/14", 500)),
            mainForce20DaySum = 4500L,
            isLoading = false
        )

        val report = computeTradeSignalReport(
            symbol = "2330.TW",
            isTwMarket = true,
            quote = sampleQuote(101.0),
            technicalPoints = points,
            srSummary = sr,
            afterHoursData = afterHours,
            holdingPosition = null,
            horizon = TradeSignalHorizon.SHORT
        )

        assertNotNull(report)
        assertEquals(TradeActionStance.STRONG_BUY, report!!.stance)
        assertTrue("Expected score >= 72, got ${report.compositeScore}", report.compositeScore >= 72)
        assertTrue(report.pricePlan.inBuyZone)
        assertTrue(report.pricePlan.stopLoss < report.pricePlan.buyZoneLow)
        assertTrue(report.pricePlan.target1 > report.pricePlan.currentPrice)
        assertTrue(report.pricePlan.target2 > report.pricePlan.target1)
        assertNotNull(report.pricePlan.currentRiskReward)
        assertTrue(report.pricePlan.currentRiskReward!! >= 1.5)
        assertEquals("空手：可分批試單", report.holdingAdvice.tag)
    }

    @Test
    fun computeTradeSignalReport_overboughtNearResistance_returnsReduceOrSellAndTakeProfitForHolding() {
        val closes = List(25) { 100.0 + it * 1.2 } // extended rally to ~128.8
        val points = buildSamplePoints(
            closes = closes,
            rsiLast = 82.0,
            kPrev = 84.0,
            dPrev = 80.0,
            kLast = 76.0,
            dLast = 79.0, // high-level death cross
            ma5Override = 131.0,
            ma20Override = 114.0,
            volumeLast = 1700.0
        )
        val sr = buildSrSummary(
            currentPrice = 129.0,
            s1Center = 112.0,
            r1Center = 130.0,
            r2Center = 136.0,
            atr14 = 2.5
        )
        val holding = StockPositionSummary(
            symbol = "2330.TW",
            market = "TW",
            holdingShares = 1000.0,
            averageCost = 105.0,
            investedCost = 105_000.0,
            totalBoughtCost = 105_000.0,
            totalSoldProceeds = 0.0,
            currentPrice = 129.0,
            previousClose = 128.0,
            hasLiveQuote = true,
            marketValue = 129_000.0,
            unrealizedPnl = 24_000.0,
            unrealizedReturnPct = 22.86,
            realizedPnl = 0.0,
            cumulativePnl = 24_000.0,
            cumulativeReturnPct = 22.86,
            dailyPnl = 1_000.0,
            dailyReturnPct = 0.78,
            transactionCount = 1,
            weightPct = 40.0
        )

        val report = computeTradeSignalReport(
            symbol = "2330.TW",
            isTwMarket = true,
            quote = sampleQuote(129.0, prob = 36f, expRet = -2.5f),
            technicalPoints = points,
            srSummary = sr,
            holdingPosition = holding,
            horizon = TradeSignalHorizon.SHORT
        )

        assertNotNull(report)
        assertTrue(
            "Expected REDUCE_ZONE or SELL_CAUTION, got ${report!!.stance} (score=${report.compositeScore})",
            report.stance == TradeActionStance.REDUCE_ZONE || report.stance == TradeActionStance.SELL_CAUTION
        )
        assertTrue(report.pricePlan.inSellZone)
        assertEquals("持股：分批停利", report.holdingAdvice.tag)
        assertEquals(HoldingAdviceSeverity.WARNING, report.holdingAdvice.severity)
        assertNotNull(report.holdingAdvice.trailingStopPrice)
        assertTrue(report.holdingAdvice.trailingStopPrice!! > holding.averageCost)
        assertTrue(report.holdingAdvice.detail.contains("集中度"))
    }

    @Test
    fun computeTradeSignalReport_deepLossHoldingInWeakTrend_flagsDangerStopLossAdvice() {
        val closes = List(25) { 120.0 - it * 1.1 } // falling to ~93.6
        val points = buildSamplePoints(
            closes = closes,
            rsiLast = 48.0,
            kPrev = 55.0,
            dPrev = 50.0,
            kLast = 44.0,
            dLast = 49.0,
            ma5Override = 96.0,
            ma20Override = 104.0
        )
        val sr = buildSrSummary(
            currentPrice = 93.0,
            s1Center = 91.0,
            r1Center = 98.0,
            r2Center = 105.0,
            atr14 = 2.0
        )
        val losingHolding = StockPositionSummary(
            symbol = "NVDA",
            market = "US",
            holdingShares = 10.0,
            averageCost = 115.0,
            investedCost = 1150.0,
            totalBoughtCost = 1150.0,
            totalSoldProceeds = 0.0,
            currentPrice = 93.0,
            previousClose = 94.0,
            hasLiveQuote = true,
            marketValue = 930.0,
            unrealizedPnl = -220.0,
            unrealizedReturnPct = -19.13,
            realizedPnl = 0.0,
            cumulativePnl = -220.0,
            cumulativeReturnPct = -19.13,
            dailyPnl = -10.0,
            dailyReturnPct = -1.06,
            transactionCount = 1,
            weightPct = 20.0
        )
        val analyst = AnalystInsightsData(
            symbol = "NVDA",
            targetSummary = AnalystTargetSummary(
                currentPrice = 93.0,
                targetLow = 85.0,
                targetMean = 120.0,
                targetMedian = 118.0,
                targetHigh = 150.0,
                numberOfAnalysts = 30,
                recommendationMean = 1.8,
                recommendationKey = "buy"
            ),
            isLoading = false
        )

        val report = computeTradeSignalReport(
            symbol = "NVDA",
            isTwMarket = false,
            quote = sampleQuote(93.0, prob = 42f, expRet = -1.5f),
            technicalPoints = points,
            srSummary = sr,
            analystData = analyst,
            holdingPosition = losingHolding,
            horizon = TradeSignalHorizon.MEDIUM
        )

        assertNotNull(report)
        assertEquals("持股：控險／停損評估", report!!.holdingAdvice.tag)
        assertEquals(HoldingAdviceSeverity.DANGER, report.holdingAdvice.severity)
        val analystFactor = report.factors.firstOrNull { it.key == "analyst" }
        assertNotNull(analystFactor)
        assertTrue(analystFactor!!.isAvailable)
        assertTrue(analystFactor.score > 60)
    }

    @Test
    fun computeTradeSignalReport_bullishVolumeBreakoutWithHighBias_isNotMislabeledBearishReduce() {
        // Simulates MP-like volume breakout: prior decline/base -> sharp 2-day surge above MA5 & MA20
        val closes = List(22) { 36.0 - (it % 4) * 0.4 } + listOf(35.8, 40.8, 43.8)
        val points = buildSamplePoints(
            closes = closes,
            rsiLast = 58.0,
            kPrev = 65.0,
            dPrev = 55.0,
            kLast = 88.0,
            dLast = 72.0, // strong rising KD (NOT death cross)
            ma5Override = 38.2,
            ma20Override = 36.8,
            volumeLast = 2300.0 // 2.3x volume breakout
        )
        val sr = buildSrSummary(
            currentPrice = 43.8,
            s1Center = 35.5,
            r1Center = 46.0,
            r2Center = 49.0,
            atr14 = 1.8
        )

        val report = computeTradeSignalReport(
            symbol = "MP",
            isTwMarket = false,
            quote = sampleQuote(43.8, prob = 50f, expRet = 0.5f, samples = 0),
            technicalPoints = points,
            srSummary = sr,
            holdingPosition = null,
            horizon = TradeSignalHorizon.SHORT
        )

        assertNotNull(report)
        val trendFactor = report!!.factors.first { it.key == "trend" }
        assertTrue("Expected bullish trend score >= 65 on volume breakout, got ${trendFactor.score}", trendFactor.score >= 65)
        assertTrue(
            "Bullish volume breakout should not be mislabeled REDUCE_ZONE/SELL_CAUTION, got ${report.stance}",
            report.stance != TradeActionStance.REDUCE_ZONE && report.stance != TradeActionStance.SELL_CAUTION
        )
    }

    @Test
    fun computeTradeSignalReport_returnsNullWhenInsufficientData() {
        val report = computeTradeSignalReport(
            symbol = "2330.TW",
            isTwMarket = true,
            quote = null,
            technicalPoints = emptyList(),
            srSummary = null
        )
        assertNull(report)
    }
}
