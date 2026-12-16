package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketOverviewEngineTest {

    private val repository = StockRepository()

    private fun indexQuote(
        price: Double,
        change: Double,
        pct: Double,
        high: Double = price * 1.006,
        low: Double = price * 0.994
    ): StockQuote = StockQuote(
        currentPrice = price,
        change = change,
        percentChange = pct,
        dayHigh = high,
        dayLow = low,
        afterHoursPrice = null,
        afterHoursChange = null,
        afterHoursPercentChange = null,
        lastUpdated = "13:30",
        chartPoints = emptyList(),
        chartTimestamps = emptyList(),
        chartVolumes = emptyList(),
        previousClose = (price - change).toFloat(),
        backtestProbability = 0f,
        backtestReturn = 0f
    )

    @Test
    fun parseTwSectorsMisJson_parsesOtcSectorsWithCleanNames() {
        val json = """
            {
              "msgArray": [
                {"c":"o24","n":"櫃買半導體類指數","y":"178.24","z":"189.75","t":"13:30:00"},
                {"c":"o32","n":"櫃買文化創意業類指數","y":"240.42","z":"242.81","t":"13:30:00"},
                {"c":"o16","n":"櫃買觀光餐旅類指數","y":"61.33","z":"61.04","t":"13:30:00"}
              ]
            }
        """.trimIndent()

        val result = repository.parseTwSectorsMisJson(json, board = SectorBoard.TW_OTC)
        assertEquals(SectorBoard.TW_OTC, result.board)
        assertEquals(3, result.sectors.size)
        assertEquals("半導體", result.sectors[0].name)
        assertEquals("O24", result.sectors[0].code)
        assertTrue(result.sectors[0].percentChange > 6.0)
        assertEquals("文化創意", result.sectors[1].name)
        assertEquals("觀光餐旅", result.sectors[2].name)
        assertTrue(result.sectors[2].percentChange < 0.0)
    }

    @Test
    fun analyzeMarketOverview_twListedDetectsStrongBullAndLargeCapLeadership() {
        val sectors = listOf(
            SectorPerformanceItem("T24", "半導體", 620.0, 18.0, 2.99),
            SectorPerformanceItem("T25", "電腦週邊", 305.0, 6.0, 2.01),
            SectorPerformanceItem("T17", "金融保險", 2100.0, 20.0, 0.96),
            SectorPerformanceItem("T15", "航運", 180.0, 1.5, 0.84),
            SectorPerformanceItem("T16", "觀光餐旅", 110.0, -0.5, -0.45)
        )
        val twQuotes = mapOf(
            TwMarketIndex.TAIEX to indexQuote(23400.0, 320.0, 1.39, high = 23420.0, low = 23100.0),
            TwMarketIndex.TPEX to indexQuote(268.0, 1.2, 0.45)
        )

        val analysis = analyzeMarketOverview(
            board = SectorBoard.TW_LISTED,
            sectors = sectors,
            twQuotes = twQuotes
        )

        assertNotNull(analysis)
        assertEquals(MarketOverviewStance.STRONG_BULL, analysis!!.stance)
        assertEquals(4, analysis.upCount)
        assertEquals(1, analysis.downCount)
        assertEquals(80, analysis.breadthPct)
        assertEquals("半導體", analysis.topGainers.first().name)
        assertEquals("觀光餐旅", analysis.topLosers.first().name)
        assertTrue(analysis.headline.contains("大型權值領漲"))
        assertTrue(analysis.insights.any { it.contains("當日相對高檔區") })
    }

    @Test
    fun analyzeMarketOverview_usMarketDetectsTechRiskOnRotation() {
        val sectors = listOf(
            SectorPerformanceItem("SMH", "半導體", 260.0, 7.5, 2.97),
            SectorPerformanceItem("XLK", "科技", 240.0, 4.2, 1.78),
            SectorPerformanceItem("XLC", "通訊服務", 102.0, 1.2, 1.19),
            SectorPerformanceItem("XLF", "金融", 49.0, 0.2, 0.41),
            SectorPerformanceItem("XLP", "必需消費", 80.0, -0.3, -0.37),
            SectorPerformanceItem("XLU", "公用事業", 77.0, -0.5, -0.65)
        )
        val usQuotes = mapOf(
            UsMarketIndex.SP500 to indexQuote(6050.0, 52.0, 0.87),
            UsMarketIndex.NASDAQ to indexQuote(19800.0, 290.0, 1.49),
            UsMarketIndex.DOW to indexQuote(43900.0, 110.0, 0.25),
            UsMarketIndex.SOX to indexQuote(5320.0, 130.0, 2.50)
        )

        val analysis = analyzeMarketOverview(
            board = SectorBoard.US_SECTORS,
            sectors = sectors,
            usQuotes = usQuotes
        )

        assertNotNull(analysis)
        assertEquals(MarketOverviewStance.BULL_ROTATION, analysis!!.stance)
        assertEquals(4, analysis.upCount)
        assertEquals(2, analysis.downCount)
        assertTrue(analysis.headline.contains("Risk-On"))
        assertTrue(analysis.insights.any { it.contains("成長／科技類股主導攻勢") })
    }

    @Test
    fun analyzeMarketOverview_returnsNullWhenNoData() {
        assertNull(
            analyzeMarketOverview(
                board = SectorBoard.TW_LISTED,
                sectors = emptyList(),
                twQuotes = emptyMap()
            )
        )
    }

    @Test
    fun marketIndexHelpers_identifyTwAndUsIndicesCorrectly() {
        assertTrue(isMarketIndexSymbol("^TWII"))
        assertTrue(isMarketIndexSymbol("^twoii"))
        assertTrue(isMarketIndexSymbol("^GSPC"))
        assertTrue(isMarketIndexSymbol("^SOX"))
        assertTrue(!isMarketIndexSymbol("2330.TW"))
        assertTrue(!isMarketIndexSymbol("NVDA"))

        assertTrue(isTwMarketIndexSymbol("^TWII"))
        assertTrue(isTwMarketIndexSymbol("^TWOII"))
        assertTrue(!isTwMarketIndexSymbol("^GSPC"))
        assertTrue(!isTwMarketIndexSymbol("2330.TW"))

        assertEquals("加權指數", marketIndexDisplayName("^TWII"))
        assertEquals("櫃買指數", marketIndexDisplayName("^TWOII"))
        assertEquals("標普 500", marketIndexDisplayName("^GSPC"))
        assertEquals("費城半導體", marketIndexDisplayName("^SOX"))
        assertNull(marketIndexDisplayName("2330.TW"))
    }

    @Test
    fun isoDateToTaipeiNoonEpochSec_parsesValidAndRejectsInvalidDates() {
        val ts1 = repository.isoDateToTaipeiNoonEpochSec("2025-01-02")
        val ts2 = repository.isoDateToTaipeiNoonEpochSec("2025-01-03")
        assertNotNull(ts1)
        assertNotNull(ts2)
        assertEquals(86_400L, ts2!! - ts1!!)
        assertNull(repository.isoDateToTaipeiNoonEpochSec("invalid-date"))
        assertNull(repository.isoDateToTaipeiNoonEpochSec("2025-13-40"))
    }

    @Test
    fun parseFinMindTechnicalPoints_parsesTpexDailyBarsAndComputesIndicators() {
        val rows = (1..25).joinToString(",") { day ->
            val dd = day.toString().padStart(2, '0')
            val base = 250.0 + day * 0.8
            """{"date":"2025-03-$dd","stock_id":"TPEx","Trading_Volume":${1_000_000L + day * 50_000L},"open":${base - 0.5},"max":${base + 1.2},"min":${base - 1.1},"close":$base}"""
        }
        val json = """{"msg":"success","status":200,"data":[$rows]}"""

        val points = repository.parseFinMindTechnicalPoints(json, isTwMarket = true)
        assertEquals(25, points.size)
        assertEquals("2025-03-01", points.first().date)
        assertEquals("2025-03-25", points.last().date)
        assertNotNull(points.last().ma5)
        assertNotNull(points.last().ma20)
        assertNotNull(points.last().rsi14)
        assertNotNull(points.last().k9)
        assertNotNull(points.last().d9)

        val sr = computeSupportResistanceSummary(points = points, livePrice = points.last().close)
        assertNotNull(sr)
    }
}
