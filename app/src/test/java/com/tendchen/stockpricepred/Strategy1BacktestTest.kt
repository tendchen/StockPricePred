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

        // Strategy 1 (filterByMaTrend = false): ignores MA slope and matches both crossings (1 win + 1 loss = 50%)
        val noTrendUpResult = repository.calculateRangeBacktest(
            currentPrice = 100.0,
            highs = upHighs,
            lows = upLows,
            closes = uptrendCloses,
            historyDays = 60,
            forecastDays = 5,
            filterByMaTrend = false
        )
        assertTrue(noTrendUpResult.hasData)
        assertEquals(0.5f, noTrendUpResult.probability, 0.001f)
    }

    @Test
    fun strategy1_monthlyMa_filtersByUptrendAndDowntrendSlope() {
        // Using M = 20 (>= 20 -> 20MA monthly) with steep slopes (> 1% / < -1%) so neither crossing is flat:
        // 0..24: rising by 2/day from 52..100 (at i=24: close=100, 20MA slope ≈ +2.4% > +1%; i+20=44: close=140 -> WIN)
        // 25..44: rising by 2/day from 102..140
        // 45..84: falling by 2/day from 138..60 (at i=64: close=100, 20MA slope ≈ -1.7% < -1%; i+20=84: close=60 -> LOSS)
        val closes = mutableListOf<Double>()
        for (k in 0..24) closes.add(52.0 + k * 2.0)        // 25 pts (0..24), ends at 100
        for (k in 1..20) closes.add(100.0 + k * 2.0)       // 20 pts (25..44), ends at 140
        for (k in 1..40) closes.add(140.0 - k * 2.0)       // 40 pts (45..84), ends at 60

        // Case A: End with 20MA rising (21 pts 60..100 -> 20MA slope > 0)
        val upTail = (0..20).map { 60.0 + it * 2.0 }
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

        // Case B: End with 20MA falling (21 pts 140..100 -> 20MA slope < 0)
        val downTail = (0..20).map { 140.0 - it * 2.0 }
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
    fun strategy1_flatSlopeWithin1Percent_includedInBothUpAndDownTrends() {
        // Historical crossing at i=5 has a slight negative 5MA slope of -0.4% (within ±1% flat band),
        // followed 5 days later by 110.0 (WIN).
        // closes[0..5]: 102, 100, 100, 100, 100, 100 -> ma[4]=100.4, ma[5]=100.0 -> slopeRate = -0.398% (flat!)
        // closes[6..10]: 105, 107, 108, 109, 110 (futureClose at i=10 is 110 -> WIN)
        val base = listOf(
            102.0, 100.0, 100.0, 100.0, 100.0, 100.0,
            105.0, 107.0, 108.0, 109.0, 110.0
        )

        // Today is uptrend (5MA slope > +1%): should STILL match the flat (-0.4%) historical day at i=5
        val upCloses = base + listOf(80.0, 85.0, 90.0, 95.0, 100.0)
        val upHighs = upCloses.mapIndexed { idx, c -> if (idx == 5) 100.5 else c }
        val upLows = upCloses.mapIndexed { idx, c -> if (idx == 5) 99.5 else c }
        // Ensure only i=5 contains 100.0 in [low, high] within search range (5 until 11)
        val upResult = repository.calculateRangeBacktest(
            currentPrice = 100.0,
            highs = upHighs,
            lows = upLows,
            closes = upCloses,
            historyDays = 60,
            forecastDays = 5
        )
        assertTrue("Expected flat historical day to match during uptrend", upResult.hasData)
        assertEquals(1.0f, upResult.probability, 0.001f)

        // Today is downtrend (5MA slope < -1%): should ALSO match the flat (-0.4%) historical day at i=5
        val downCloses = base + listOf(120.0, 115.0, 110.0, 105.0, 100.0)
        val downHighs = downCloses.mapIndexed { idx, c -> if (idx == 5) 100.5 else c }
        val downLows = downCloses.mapIndexed { idx, c -> if (idx == 5) 99.5 else c }
        val downResult = repository.calculateRangeBacktest(
            currentPrice = 100.0,
            highs = downHighs,
            lows = downLows,
            closes = downCloses,
            historyDays = 60,
            forecastDays = 5
        )
        assertTrue("Expected flat historical day to match during downtrend", downResult.hasData)
        assertEquals(1.0f, downResult.probability, 0.001f)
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

    @Test
    fun strategies3And5_includeFlatSlopesWithin1Percent() {
        // Indices 0..24: flat around 100 (day 20 slightly dips from 100.0 to 99.6 -> -0.4% within ±1% flat band)
        // Indices 25..29: jump to 110 (so i=20 has futureClose(i+5=25)=110 -> WIN)
        // Indices 30..34: strongly rising 112, 115, 118, 121, 125 (so today's 1MA/5MA/20MA slopes are all > +1%)
        val closes = MutableList(20) { 100.0 } +
            listOf(99.6, 100.0, 100.0, 100.0, 100.0) +
            listOf(110.0, 110.0, 110.0, 110.0, 110.0) +
            listOf(112.0, 115.0, 118.0, 121.0, 125.0)

        val s5 = repository.calculateSlopeBacktest(125.0, closes, historyDays = 20, forecastDays = 5)
        assertTrue("Strategy 5 should match flat historical days within ±1%", s5.hasData)
        assertEquals(1.0f, s5.probability, 0.001f)

        val s3 = repository.calculateMaStateBacktest(125.0, closes, historyDays = 20, forecastDays = 5)
        assertTrue("Strategy 3 should match aligned flat historical days within ±1%", s3.hasData)
        assertEquals(1.0f, s3.probability, 0.001f)
    }
}
