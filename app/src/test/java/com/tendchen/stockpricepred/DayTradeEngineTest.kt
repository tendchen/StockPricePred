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
}
