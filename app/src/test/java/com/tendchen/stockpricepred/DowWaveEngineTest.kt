package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DowWaveEngineTest {

    /**
     * Builds synthetic daily OHLCV candles by linearly interpolating between waypoint prices.
     */
    private fun buildPathPoints(
        waypoints: List<Pair<Int, Double>>,
        upVolume: Double = 1500.0,
        downVolume: Double = 900.0
    ): List<TechnicalPoint> {
        val closes = mutableListOf<Double>()
        for (w in 0 until waypoints.lastIndex) {
            val (startIdx, startPrice) = waypoints[w]
            val (endIdx, endPrice) = waypoints[w + 1]
            val steps = (endIdx - startIdx).coerceAtLeast(1)
            for (s in 0 until steps) {
                val frac = s.toDouble() / steps.toDouble()
                closes += startPrice + (endPrice - startPrice) * frac
            }
        }
        closes += waypoints.last().second

        return closes.mapIndexed { idx, close ->
            val prev = if (idx > 0) closes[idx - 1] else close
            val isUp = close >= prev
            TechnicalPoint(
                date = "2026-10-${(idx + 1).toString().padStart(2, '0')}",
                close = close,
                ma5 = if (idx >= 4) closes.subList(idx - 4, idx + 1).average() else null,
                ma20 = if (idx >= 19) closes.subList(idx - 19, idx + 1).average() else null,
                volume = if (isUp) upVolume else downVolume,
                rsi14 = 55.0,
                isUp = isUp,
                open = prev,
                high = maxOf(close, prev) * 1.005,
                low = minOf(close, prev) * 0.995,
                k9 = 55.0,
                d9 = 52.0
            )
        }
    }

    @Test
    fun computeDowWaveAnalysis_detectsUptrendAndWave3MainRally() {
        // P0=100 -> P1=115 (+15%) -> P2=107 (53% pullback) -> Live=128 (Wave 3 active)
        val points = buildPathPoints(
            waypoints = listOf(
                0 to 105.0,
                5 to 100.0,   // P0 low
                15 to 115.0,  // P1 high
                23 to 107.0,  // P2 higher low
                35 to 128.0   // Wave 3 breakout above P1
            ),
            upVolume = 1800.0,
            downVolume = 900.0
        )

        val result = computeDowWaveAnalysis(
            points = points,
            livePrice = 128.0,
            atr14 = 2.0,
            horizon = TradeSignalHorizon.SHORT
        )

        assertNotNull(result)
        assertEquals(DowTrendState.UPTREND, result!!.dow.trendState)
        assertTrue(result.dow.structureLabel.contains("頭頭高・底底高"))
        assertTrue(result.dow.volumeConfirmation.contains("量能確認"))
        assertEquals(ElliottWavePhase.WAVE_3, result.wave.phase)
        assertNotNull(result.wave.fibRefPrice)
        assertNotNull(result.wave.fibRefPriceHigh)
        assertTrue(result.wave.fibRefPriceHigh!! > result.wave.fibRefPrice!!)
        assertTrue(result.compositeScore >= 68)
    }

    @Test
    fun computeDowWaveAnalysis_detectsWave2GoldenPullback() {
        // P0=100 -> P1=120 (+20%) -> pull back to 110 (50% retracement, inside Fib 0.382-0.618)
        val points = buildPathPoints(
            waypoints = listOf(
                0 to 106.0,
                6 to 100.0,   // P0 low
                18 to 120.0,  // P1 high
                28 to 110.0   // Wave 2 pullback (50% retracement)
            )
        )

        val result = computeDowWaveAnalysis(
            points = points,
            livePrice = 110.0,
            atr14 = 2.0,
            horizon = TradeSignalHorizon.SHORT
        )

        assertNotNull(result)
        assertEquals(ElliottWavePhase.WAVE_2, result!!.wave.phase)
        assertTrue(result.wave.summary.contains("第 2 浪") || result.wave.summary.contains("拉回"))
        assertNotNull(result.wave.invalidationPrice)
        assertTrue(result.wave.invalidationPrice!! <= 101.0)
        assertTrue(result.wave.score >= 64)
    }

    @Test
    fun computeDowWaveAnalysis_detectsWave5LateStageCaution() {
        // P0=100 -> P1=112 -> P2=106 -> P3=126 -> P4=118 -> Live=133 (Wave 5 extended)
        val points = buildPathPoints(
            waypoints = listOf(
                0 to 104.0,
                4 to 100.0,   // P0
                12 to 112.0,  // P1
                18 to 106.0,  // P2 (> P0)
                28 to 126.0,  // P3 (> P1)
                35 to 118.0,  // P4 (> P1)
                44 to 133.0   // P5 (> P3)
            )
        )

        val result = computeDowWaveAnalysis(
            points = points,
            livePrice = 133.0,
            atr14 = 2.0,
            horizon = TradeSignalHorizon.SHORT
        )

        assertNotNull(result)
        assertEquals(DowTrendState.UPTREND, result!!.dow.trendState)
        assertEquals(ElliottWavePhase.WAVE_5, result.wave.phase)
        assertTrue(result.wave.score <= 50)
        assertNotNull(result.wave.invalidationPrice)
    }

    @Test
    fun computeDowWaveAnalysis_detectsDowntrendAndWaveCBreakdown() {
        // P0=140 -> PA=120 -> PB=130 -> Live=110 (Dow LH/LL + Wave C active)
        val points = buildPathPoints(
            waypoints = listOf(
                0 to 132.0,
                5 to 140.0,   // P0 peak
                15 to 120.0,  // PA low
                24 to 130.0,  // PB lower high
                36 to 110.0   // Wave C below PA
            ),
            upVolume = 800.0,
            downVolume = 1700.0
        )

        val result = computeDowWaveAnalysis(
            points = points,
            livePrice = 110.0,
            atr14 = 2.2,
            horizon = TradeSignalHorizon.SHORT
        )

        assertNotNull(result)
        assertEquals(DowTrendState.DOWNTREND, result!!.dow.trendState)
        assertTrue(result.dow.structureLabel.contains("頭頭低・底底低"))
        assertEquals(ElliottWavePhase.WAVE_C, result.wave.phase)
        assertTrue(result.compositeScore <= 42)
    }

    @Test
    fun computeDowWaveAnalysis_returnsNullWhenTooFewBars() {
        val shortPoints = buildPathPoints(listOf(0 to 100.0, 8 to 105.0))
        val result = computeDowWaveAnalysis(
            points = shortPoints,
            livePrice = 105.0,
            atr14 = 1.5,
            horizon = TradeSignalHorizon.SHORT
        )
        assertNull(result)
    }

    @Test
    fun computeTradeSignalReport_includesDowWaveAnalysisAndSixthFactor() {
        val points = buildPathPoints(
            waypoints = listOf(
                0 to 104.0,
                5 to 100.0,
                15 to 115.0,
                23 to 107.0,
                35 to 126.0
            )
        )
        val report = computeTradeSignalReport(
            symbol = "2330.TW",
            isTwMarket = true,
            quote = null,
            technicalPoints = points,
            srSummary = null,
            horizon = TradeSignalHorizon.SHORT
        )

        assertNotNull(report)
        assertNotNull(report!!.dowWaveAnalysis)
        val dowFactor = report.factors.firstOrNull { it.key == "dow_wave" }
        assertNotNull(dowFactor)
        assertTrue(dowFactor!!.isAvailable)
        assertEquals(6, report.factors.size)
        val totalWeights = report.factors.sumOf { it.weight }
        assertEquals(1.0, totalWeights, 0.001)
    }
}
