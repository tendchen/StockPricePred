package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Strategy1BacktestTest {
    private val repository = StockRepository()

    @Test
    fun strategy1_weeklyMa_filtersByUptrendAndDowntrendSlope() {
        // Construct a V-shaped / wave price series so price 100 is crossed both during an uptrend
        // (followed by higher prices -> win) and during a downtrend (followed by lower prices -> loss).
        // Using M = 5 (< 20 -> 5MA weekly).
        //
        // Indices 0..9: rising 91..100 (at i=9: close=100, 5MA rising -> slope > 0; future i=14: close=115 -> WIN)
        // Indices 10..15: rising 103,106,109,112,115,115
        // Indices 16..26: falling 112,109,106,103,100,97,94,91,88,85,82
        //   at i=20: close=100, 5MA falling -> slope < 0; future i=25: close=85 -> LOSS
        val baseCloses = listOf(
            91.0, 92.0, 93.0, 94.0, 95.0, 96.0, 97.0, 98.0, 99.0, 100.0,
            103.0, 106.0, 109.0, 112.0, 115.0, 115.0,
            112.0, 109.0, 106.0, 103.0, 100.0, 97.0, 94.0, 91.0, 88.0, 85.0, 82.0
        )

        // Case A: End in an uptrend (5MA slope >= 0) -> should only match the uptrend crossing (100% win)
        val uptrendCloses = baseCloses + listOf(88.0, 92.0, 95.0, 98.0, 100.0)
        val upHighs = uptrendCloses.map { it + 0.5 }
        val upLows = uptrendCloses.map { it - 0.5 }

        val upResult = repository.calculateRangeBacktest(
            currentPrice = 100.0,
            highs = upHighs,
            lows = upLows,
            closes = uptrendCloses,
            historyDays = 60,
            forecastDays = 5
        )
        assertTrue(upResult.hasData)
        assertEquals(1.0f, upResult.probability, 0.001f)
        assertTrue("Expected positive return in uptrend, got ${upResult.returnRate}", upResult.returnRate > 0f)

        // Case B: End in a downtrend (5MA slope < 0) -> should only match the downtrend crossing (0% win)
        val downtrendCloses = baseCloses + listOf(110.0, 108.0, 106.0, 104.0, 102.0, 100.0)
        val downHighs = downtrendCloses.map { it + 0.5 }
        val downLows = downtrendCloses.map { it - 0.5 }

        val downResult = repository.calculateRangeBacktest(
            currentPrice = 100.0,
            highs = downHighs,
            lows = downLows,
            closes = downtrendCloses,
            historyDays = 60,
            forecastDays = 5
        )
        assertTrue(downResult.hasData)
        assertEquals(0.0f, downResult.probability, 0.001f)
        assertTrue("Expected negative return in downtrend, got ${downResult.returnRate}", downResult.returnRate < 0f)
    }

    @Test
    fun strategy1_monthlyMa_filtersByUptrendAndDowntrendSlope() {
        // Using M = 20 (>= 20 -> 20MA monthly).
        // Build a long wave with >= 20 days warm-up:
        // 0..24: steadily rising 76..100 (at i=24: close=100, 20MA slope > 0; i+20=44: close=120 -> WIN)
        // 25..44: steadily rising 101..120
        // 45..84: steadily falling 119..80 (at i=64: close=100, 20MA slope < 0; i+20=84: close=80 -> LOSS)
        val closes = mutableListOf<Double>()
        for (p in 76..100) closes.add(p.toDouble())      // 25 pts (0..24)
        for (p in 101..120) closes.add(p.toDouble())     // 20 pts (25..44)
        for (p in 119 downTo 80) closes.add(p.toDouble()) // 40 pts (45..84)

        // Case A: End with 20MA rising (21 pts 80..100 -> close[n-1]=100 > close[n-21]=80 -> 20MA slope > 0)
        val upTail = (80..100).map { it.toDouble() }
        val upCloses = closes + upTail
        val upResult = repository.calculateRangeBacktest(
            currentPrice = 100.0,
            highs = upCloses.map { it + 0.2 },
            lows = upCloses.map { it - 0.2 },
            closes = upCloses,
            historyDays = 100,
            forecastDays = 20
        )
        assertTrue(upResult.hasData)
        assertEquals(1.0f, upResult.probability, 0.001f)
        assertTrue(upResult.returnRate > 0f)

        // Case B: End with 20MA falling (21 pts 120..100 -> close[n-1]=100 < close[n-21]=120 -> 20MA slope < 0)
        val downTail = (120 downTo 100).map { it.toDouble() }
        val downCloses = closes + downTail
        val downResult = repository.calculateRangeBacktest(
            currentPrice = 100.0,
            highs = downCloses.map { it + 0.2 },
            lows = downCloses.map { it - 0.2 },
            closes = downCloses,
            historyDays = 100,
            forecastDays = 20
        )
        assertTrue(downResult.hasData)
        assertEquals(0.0f, downResult.probability, 0.001f)
        assertTrue(downResult.returnRate < 0f)
    }

    @Test
    fun strategy1_breakoutHighAndLow_keepsExistingBehavior() {
        val closes = (1..30).map { 100.0 + it }
        val highs = closes.map { it + 1.0 }
        val lows = closes.map { it - 1.0 }

        val highBreakout = repository.calculateRangeBacktest(
            currentPrice = 200.0,
            highs = highs,
            lows = lows,
            closes = closes,
            historyDays = 30,
            forecastDays = 5
        )
        assertTrue(highBreakout.hasData)
        assertEquals(1.0f, highBreakout.probability, 0.001f)

        val lowBreakout = repository.calculateRangeBacktest(
            currentPrice = 50.0,
            highs = highs,
            lows = lows,
            closes = closes,
            historyDays = 30,
            forecastDays = 5
        )
        assertTrue(lowBreakout.hasData)
        assertEquals(0.0f, lowBreakout.probability, 0.001f)
    }

    @Test
    fun strategies3to5_use1Ma5Ma20MaAndOneDaySlope() {
        // Strictly rising 40-day series:
        // Previously required >= 125 days (because of 120MA); with 1MA/5MA/20MA and 1-day slope,
        // 40 days is plenty and every day from index 20 onward has d > w > m and slopeD, slopeW, slopeM > 0.
        val risingCloses = (1..40).map { 100.0 + it }

        val s3 = repository.calculateMaStateBacktest(140.0, risingCloses, historyDays = 30, forecastDays = 5)
        assertTrue("Strategy 3 should have data with 40 closes", s3.hasData)
        assertEquals(1.0f, s3.probability, 0.001f)

        val s4 = repository.calculateAlignmentBacktest(140.0, risingCloses, historyDays = 30, forecastDays = 5)
        assertTrue("Strategy 4 should have data with 40 closes", s4.hasData)
        assertEquals(1.0f, s4.probability, 0.001f)

        val s5 = repository.calculateSlopeBacktest(140.0, risingCloses, historyDays = 30, forecastDays = 5)
        assertTrue("Strategy 5 should have data with 40 closes", s5.hasData)
        assertEquals(1.0f, s5.probability, 0.001f)

        // Strictly falling 40-day series -> 0% win rate
        val fallingCloses = (1..40).map { 200.0 - it }
        val s3Down = repository.calculateMaStateBacktest(160.0, fallingCloses, historyDays = 30, forecastDays = 5)
        assertTrue(s3Down.hasData)
        assertEquals(0.0f, s3Down.probability, 0.001f)

        val s5Down = repository.calculateSlopeBacktest(160.0, fallingCloses, historyDays = 30, forecastDays = 5)
        assertTrue(s5Down.hasData)
        assertEquals(0.0f, s5Down.probability, 0.001f)
    }
}
