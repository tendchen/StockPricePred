package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayTradeEngineTest {

    private fun sampleDailyBars(base: Double, count: Int = 25, vol: Double = 10_000.0): List<TechnicalPoint> {
        return (1..count).map { idx ->
            val close = base + (idx % 3 - 1) * (base * 0.005)
            TechnicalPoint(
                date = "2026-11-${idx.toString().padStart(2, '0')}",
                close = close,
                ma5 = base,
                ma20 = base,
                volume = vol,
                rsi14 = 55.0,
                isUp = idx % 2 == 0,
                open = close - base * 0.006,
                high = close + base * 0.018,
                low = close - base * 0.014
            )
        }
    }

    private fun quote(price: Double, prevClose: Double, high: Double, low: Double): StockQuote = StockQuote(
        currentPrice = price,
        change = price - prevClose,
        percentChange = ((price - prevClose) / prevClose) * 100.0,
        dayHigh = high,
        dayLow = low,
        afterHoursPrice = null,
        afterHoursChange = null,
        afterHoursPercentChange = null,
        lastUpdated = "10:15",
        chartPoints = emptyList(),
        chartTimestamps = emptyList(),
        chartVolumes = emptyList(),
        previousClose = prevClose.toFloat(),
        backtestProbability = 0f,
        backtestReturn = 0f
    )

    @Test
    fun twTickSize_followsStatutoryTiers() {
        assertEquals(0.01, twTickSize(9.5), 1e-6)
        assertEquals(0.05, twTickSize(25.0), 1e-6)
        assertEquals(0.1, twTickSize(88.0), 1e-6)
        assertEquals(0.5, twTickSize(230.0), 1e-6)
        assertEquals(1.0, twTickSize(850.0), 1e-6)
        assertEquals(5.0, twTickSize(1200.0), 1e-6)
    }

    @Test
    fun estimateCumulativeVolumeFraction_isMonotonicAndMorningWeighted() {
        val m15 = estimateCumulativeVolumeFraction(15, 270)
        val m30 = estimateCumulativeVolumeFraction(30, 270)
        val mid = estimateCumulativeVolumeFraction(135, 270)
        val end = estimateCumulativeVolumeFraction(270, 270)

        assertTrue(m15 > 0.10)
        assertTrue(m30 > m15)
        assertTrue(mid > m30)
        assertEquals(1.0, end, 1e-6)
    }

    @Test
    fun computeDayTradeReport_twBullishBreakoutComputesVwapOrbRvolPocAndRr() {
        val baseTs = 1765846800L // arbitrary epoch
        val points = listOf(
            IntradayPoint(baseTs + 0 * 60, "09:00", 100.0, 100.0, 400.0),
            IntradayPoint(baseTs + 5 * 60, "09:05", 100.5, 100.2, 500.0),
            IntradayPoint(baseTs + 10 * 60, "09:10", 99.8, 100.1, 450.0),
            IntradayPoint(baseTs + 14 * 60, "09:14", 100.6, 100.2, 350.0),
            // Post-ORB breakout
            IntradayPoint(baseTs + 20 * 60, "09:20", 101.0, 100.4, 600.0),
            IntradayPoint(baseTs + 30 * 60, "09:30", 101.5, 100.6, 700.0),
            IntradayPoint(baseTs + 45 * 60, "09:45", 101.3, 100.7, 650.0),
            IntradayPoint(baseTs + 60 * 60, "10:00", 101.4, 100.8, 750.0)
        )
        val detail = StockDetail(
            symbol = "2330.TW",
            isTwMarket = true,
            referencePrice = 100.0,
            openPrice = 100.0,
            dayHigh = 101.8,
            dayLow = 99.8,
            limitUpPrice = 110.0,
            limitDownPrice = 90.0,
            totalVolume = 8500L, // At 60m (~35% vol), est full day ~24,000 vs 10,000 avg -> RVOL > 2.0x
            innerVolume = 3100L,
            outerVolume = 5400L,
            innerPercent = 36.5,
            outerPercent = 63.5,
            avgPrice = 100.8,
            intradayPoints = points,
            orderBook = TwOrderBook(
                bids = listOf(
                    OrderBookLevel(1, 101.3, "101.3", 320L),
                    OrderBookLevel(2, 101.2, "101.2", 500L)
                ),
                asks = listOf(
                    OrderBookLevel(1, 101.5, "101.5", 180L),
                    OrderBookLevel(2, 101.6, "101.6", 200L)
                )
            ),
            priceVolumes = listOf(
                PriceVolumeLevel(100.5, "100.5", 1200L),
                PriceVolumeLevel(101.0, "101.0", 2800L),
                PriceVolumeLevel(101.4, "101.4", 900L)
            ),
            isLoading = false
        )

        val report = computeDayTradeReport(
            symbol = "2330.TW",
            isTwMarket = true,
            quote = quote(price = 101.4, prevClose = 100.0, high = 101.8, low = 99.8),
            detail = detail,
            technicalPoints = sampleDailyBars(base = 100.0, vol = 10_000.0)
        )

        assertNotNull(report)
        assertEquals(DayTradeDirection.LONG_BIAS, report!!.direction)
        assertEquals(VwapStatus.STRONG_ABOVE, report.vwap!!.status)
        assertEquals(OrbStatus.BREAKOUT_UP, report.orb15!!.status)
        assertTrue(report.volume!!.rvol!! >= 1.8)
        assertEquals(101.0, report.keyLevels.pocPrice!!, 1e-6)
        assertNotNull(report.keyLevels.pivotP)
        assertNotNull(report.orderFlow)
        assertTrue(report.orderFlow!!.bidAskRatio!! > 1.5)
        assertEquals(0.5, report.rrPlan!!.tickSize, 1e-6)
        assertTrue(report.rrPlan.breakevenTicks >= 1)
    }

    @Test
    fun computeDayTradeReport_detectsFalseBreakoutLowVolumeAndExhaustedAtr() {
        val baseTs = 1765846800L
        val points = listOf(
            IntradayPoint(baseTs + 0 * 60, "09:00", 50.0, 50.0, 50.0),
            IntradayPoint(baseTs + 10 * 60, "09:10", 50.6, 50.3, 60.0),
            IntradayPoint(baseTs + 14 * 60, "09:14", 49.8, 50.1, 40.0),
            // Spikes above 50.6 then falls back inside ORB range
            IntradayPoint(baseTs + 30 * 60, "09:30", 51.5, 50.6, 80.0),
            IntradayPoint(baseTs + 90 * 60, "10:30", 50.4, 50.5, 70.0)
        )
        val detail = StockDetail(
            symbol = "2317.TW",
            isTwMarket = true,
            referencePrice = 50.0,
            openPrice = 50.0,
            dayHigh = 51.5,
            dayLow = 49.6, // range = 1.9 vs ATR ~1.6 -> >105% exhausted
            totalVolume = 2000L, // At 90m (~44%), est ~4500 vs 10000 avg -> RVOL ~0.45
            avgPrice = 50.5,
            intradayPoints = points,
            isLoading = false
        )

        val report = computeDayTradeReport(
            symbol = "2317.TW",
            isTwMarket = true,
            quote = quote(price = 50.4, prevClose = 50.0, high = 51.5, low = 49.6),
            detail = detail,
            technicalPoints = sampleDailyBars(base = 50.0, vol = 10_000.0)
        )

        assertNotNull(report)
        assertEquals(OrbStatus.FALSE_BREAKOUT_UP, report!!.orb15!!.status)
        assertTrue(report.volume!!.rvol!! < 0.75)
        assertTrue(report.atr!!.exhaustionPct >= 100.0)
        assertTrue(report.warnings.any { it.contains("量能偏低") })
        assertTrue(report.warnings.any { it.contains("假突破") })
    }

    @Test
    fun computeDayTradeReport_usStockComputesPocFromIntradayBarsAndUsCost() {
        val baseTs = 1765895400L
        val points = listOf(
            IntradayPoint(baseTs + 0 * 60, "09:30", 200.0, 200.0, 120_000.0, IntradaySession.REGULAR),
            IntradayPoint(baseTs + 10 * 60, "09:40", 201.0, 200.5, 250_000.0, IntradaySession.REGULAR),
            IntradayPoint(baseTs + 20 * 60, "09:50", 201.0, 200.7, 300_000.0, IntradaySession.REGULAR),
            IntradayPoint(baseTs + 40 * 60, "10:10", 202.2, 201.1, 180_000.0, IntradaySession.REGULAR)
        )
        val detail = StockDetail(
            symbol = "NVDA",
            isTwMarket = false,
            referencePrice = 199.0,
            openPrice = 200.0,
            dayHigh = 202.5,
            dayLow = 199.8,
            totalVolume = 1_500_000L,
            avgPrice = 201.1,
            intradayPoints = points,
            isLoading = false
        )

        val report = computeDayTradeReport(
            symbol = "NVDA",
            isTwMarket = false,
            quote = quote(price = 202.2, prevClose = 199.0, high = 202.5, low = 199.8),
            detail = detail,
            technicalPoints = sampleDailyBars(base = 199.0, vol = 5_000_000.0)
        )

        assertNotNull(report)
        assertFalse(report!!.isTwMarket)
        assertEquals(0.01, report.rrPlan!!.tickSize, 1e-6)
        assertEquals(201.0, report.keyLevels.pocPrice!!, 0.51)
        assertEquals(390, report.volume!!.sessionTotalMinutes)
        assertNotNull(report.keyLevels.pivotR1)
    }

    @Test
    fun parseTwDayTradingFinMind_parsesOfficialDayTradeRatioAndSkipsZeroVolume() {
        val repo = StockRepository()
        val json = """
            {
              "status": 200,
              "msg": "success",
              "data": [
                {"stock_id":"8069","date":"2026-12-14","BuyAfterSale":"","Volume":3000000,"BuyAmount":400000000,"SellAmount":401000000},
                {"stock_id":"8069","date":"2026-12-15","BuyAfterSale":"Y","Volume":4500000,"BuyAmount":598000000,"SellAmount":599000000},
                {"stock_id":"8069","date":"2026-12-16","BuyAfterSale":"","Volume":0,"BuyAmount":0,"SellAmount":0}
              ]
            }
        """.trimIndent()
        val instByDate = mapOf(
            "2026-12-15" to InstitutionalDayRecord(
                date = "2026-12-15",
                displayDate = "2026/12/15",
                foreignBuyLots = 0, foreignSellLots = 0, foreignNetLots = 0,
                trustBuyLots = 0, trustSellLots = 0, trustNetLots = 0,
                dealerBuyLots = 0, dealerSellLots = 0, dealerNetLots = 0,
                totalBuyLots = 0, totalSellLots = 0, totalNetLots = 0,
                volumeLots = 10_000L
            ),
            "2026-12-14" to InstitutionalDayRecord(
                date = "2026-12-14",
                displayDate = "2026/12/14",
                foreignBuyLots = 0, foreignSellLots = 0, foreignNetLots = 0,
                trustBuyLots = 0, trustSellLots = 0, trustNetLots = 0,
                dealerBuyLots = 0, dealerSellLots = 0, dealerNetLots = 0,
                totalBuyLots = 0, totalSellLots = 0, totalNetLots = 0,
                volumeLots = 10_000L
            )
        )

        val records = repo.parseTwDayTradingFinMind(json, instByDate)
        assertEquals(2, records.size)
        assertEquals("2026-12-15", records[0].date)
        assertEquals(4500L, records[0].dayTradeLots)
        assertEquals(45.0, records[0].dayTradeRatioPercent!!, 0.01)
        assertTrue(records[0].shortSellSuspended)
        assertEquals(30.0, records[1].dayTradeRatioPercent!!, 0.01)
        assertFalse(records[1].shortSellSuspended)
    }

    @Test
    fun parseTwBrokerTrades_detectsDataDrivenNextDayFlippersAndBuildsSummary() {
        val repo = StockRepository()
        // 5 trading days: "快沖分點" buys D1->sells D2, buys D3->sells D4, and buys big on D5 (latest)
        // "長線投信" buys steadily every day and never flips
        val json = """
            {
              "list": [
                {
                  "date": "2026-12-15T00:00:00+08:00",
                  "totalDifferenceVolK": 800,
                  "buyerRankList": [
                    {"name": "快沖分點", "buyVolK": 600, "sellVolK": 50},
                    {"name": "長線分點", "buyVolK": 500, "sellVolK": 10}
                  ],
                  "sellerRankList": [
                    {"name": "一般賣方", "buyVolK": 10, "sellVolK": 300}
                  ]
                },
                {
                  "date": "2026-12-14T00:00:00+08:00",
                  "totalDifferenceVolK": -200,
                  "buyerRankList": [{"name": "長線分點", "buyVolK": 400, "sellVolK": 0}],
                  "sellerRankList": [{"name": "快沖分點", "buyVolK": 20, "sellVolK": 520}]
                },
                {
                  "date": "2026-12-11T00:00:00+08:00",
                  "totalDifferenceVolK": 500,
                  "buyerRankList": [
                    {"name": "快沖分點", "buyVolK": 550, "sellVolK": 30},
                    {"name": "長線分點", "buyVolK": 300, "sellVolK": 0}
                  ],
                  "sellerRankList": []
                },
                {
                  "date": "2026-12-10T00:00:00+08:00",
                  "totalDifferenceVolK": -100,
                  "buyerRankList": [{"name": "長線分點", "buyVolK": 250, "sellVolK": 0}],
                  "sellerRankList": [{"name": "快沖分點", "buyVolK": 10, "sellVolK": 480}]
                },
                {
                  "date": "2026-12-09T00:00:00+08:00",
                  "totalDifferenceVolK": 400,
                  "buyerRankList": [
                    {"name": "快沖分點", "buyVolK": 500, "sellVolK": 20},
                    {"name": "長線分點", "buyVolK": 200, "sellVolK": 0}
                  ],
                  "sellerRankList": []
                }
              ]
            }
        """.trimIndent()
        val instByDate = mapOf(
            "2026-12-15" to InstitutionalDayRecord(
                date = "2026-12-15",
                displayDate = "2026/12/15",
                foreignBuyLots = 0, foreignSellLots = 0, foreignNetLots = 0,
                trustBuyLots = 0, trustSellLots = 0, trustNetLots = 0,
                dealerBuyLots = 0, dealerSellLots = 0, dealerNetLots = 0,
                totalBuyLots = 0, totalSellLots = 0, totalNetLots = 0,
                volumeLots = 10_000L
            )
        )

        val parsed = repo.parseTwBrokerTrades(json, instByDate)
        val flipperBroker = parsed.topBrokers.first { it.brokerName == "快沖分點" }
        val steadyBroker = parsed.topBrokers.first { it.brokerName == "長線分點" }

        assertTrue(flipperBroker.isDetectedShortFlipper)
        assertEquals(2, flipperBroker.nextDayFlipCount)
        assertEquals(2, flipperBroker.buyAppearances)
        assertFalse(steadyBroker.isDetectedShortFlipper)
        assertEquals(0, steadyBroker.nextDayFlipCount)

        val summary = parsed.overnightFlipperSummary
        assertNotNull(summary)
        assertEquals(FlipperRiskLevel.HIGH, summary!!.riskLevel)
        assertEquals(1, summary.flipperBuyers.size)
        assertEquals(550L, summary.totalFlipperBuyLots)
        assertEquals(5.5, summary.totalFlipperVolumeSharePct, 0.01)
    }

    @Test
    fun computeDayTradeReport_integratesOfficialDayTradeRatioAndFlipperWarnings() {
        val dailyBars = sampleDailyBars(base = 100.0, vol = 10_000.0)
        val lastBarDate = dailyBars.last().date
        val afterHours = AfterHoursData(
            symbol = "2330.TW",
            dayTradeDays = listOf(
                // Null ratio triggers technicalPoints volume fallback: 5500 / 10000 = 55%
                DayTradeRatioRecord(
                    date = lastBarDate,
                    displayDate = lastBarDate.replace("-", "/"),
                    dayTradeLots = 5500L,
                    totalVolumeLots = null,
                    dayTradeRatioPercent = null,
                    shortSellSuspended = true
                )
            ),
            overnightFlipperSummary = OvernightFlipperSummary(
                latestDate = lastBarDate.replace("-", "/"),
                analyzedDays = 20,
                flipperBuyers = listOf(
                    BrokerFlipperMatch("快沖分點", 600L, 6.0, 3, 4)
                ),
                totalFlipperBuyLots = 600L,
                totalFlipperVolumeSharePct = 6.0,
                riskLevel = FlipperRiskLevel.HIGH,
                summary = "統計近 20 日分點進出，有 1 家高頻隔日沖分點淨買超 600 張。"
            ),
            isLoading = false
        )

        val report = computeDayTradeReport(
            symbol = "2330.TW",
            isTwMarket = true,
            quote = quote(price = 101.0, prevClose = 100.0, high = 101.5, low = 99.8),
            detail = StockDetail(symbol = "2330.TW", isTwMarket = true, avgPrice = 100.5, isLoading = false),
            technicalPoints = dailyBars,
            afterHoursData = afterHours
        )

        assertNotNull(report)
        val chip = report!!.twChipContext
        assertNotNull(chip)
        assertEquals(55.0, chip!!.latestRatioPercent!!, 0.1)
        assertTrue(chip.shortSellSuspended)
        assertTrue(report.warnings.any { it.contains("暫停先賣後買") })
        assertTrue(report.warnings.any { it.contains("官方當沖比達 55.00%") })
        assertTrue(report.warnings.any { it.contains("高頻隔日沖分點") })

        val aiPrompt = buildAiDiagnosisPrompt(
            symbol = "2330.TW",
            displayName = "台積電",
            isTwMarket = true,
            quote = quote(price = 101.0, prevClose = 100.0, high = 101.5, low = 99.8),
            signalReport = null,
            technicalData = TechnicalData("2330.TW", true, dailyBars, isLoading = false),
            fundamentalData = null,
            afterHoursData = afterHours,
            analystData = null,
            newsData = null,
            holdingPosition = null
        )
        assertTrue(aiPrompt.contains("官方當沖比"))
        assertTrue(aiPrompt.contains("暫停先賣後買"))
        assertTrue(aiPrompt.contains("隔日沖分點統計"))
    }
}
