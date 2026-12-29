package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StockDetailTest {
    private val repository = StockRepository()

    @Test
    fun parseTwOrderBook_parsesFiveBidAndAskLevels() {
        val book = repository.parseTwOrderBook(
            aStr = "2015.0000_2020.0000_2025.0000_2030.0000_2035.0000_",
            fStr = "407_470_553_565_275_",
            bStr = "2010.0000_2005.0000_2000.0000_1995.0000_1990.0000_",
            gStr = "606_716_2160_999_831_"
        )
        assertNotNull(book)
        assertEquals(5, book!!.asks.size)
        assertEquals(5, book.bids.size)

        assertEquals(1, book.asks[0].level)
        assertEquals(2015.0, book.asks[0].price!!, 0.001)
        assertEquals("2015.00", book.asks[0].priceLabel)
        assertEquals(407L, book.asks[0].volume)

        assertEquals(5, book.asks[4].level)
        assertEquals(2035.0, book.asks[4].price!!, 0.001)
        assertEquals(275L, book.asks[4].volume)

        assertEquals(1, book.bids[0].level)
        assertEquals(2010.0, book.bids[0].price!!, 0.001)
        assertEquals(606L, book.bids[0].volume)

        assertEquals(3, book.bids[2].level)
        assertEquals(2000.0, book.bids[2].price!!, 0.001)
        assertEquals(2160L, book.bids[2].volume)
    }

    @Test
    fun parseTwOrderBook_handlesMarketPriceAndDashes() {
        val book = repository.parseTwOrderBook(
            aStr = "0.0000_135.5000_-_",
            fStr = "12_55_-_",
            bStr = "-",
            gStr = "-"
        )
        assertNotNull(book)
        assertEquals(2, book!!.asks.size)
        assertNull(book.asks[0].price)
        assertEquals("市價", book.asks[0].priceLabel)
        assertEquals(12L, book.asks[0].volume)
        assertEquals(135.5, book.asks[1].price!!, 0.001)
        assertTrue(book.bids.isEmpty())
    }

    @Test
    fun parseYahooIntradayTrades_usSharesAndTwLots() {
        // 3 bars: two valid with volume, one trailing incomplete bar with vol=0
        val sampleJson = """
            {
              "chart": {
                "result": [{
                  "meta": { "chartPreviousClose": 100.0 },
                  "timestamp": [1796966640, 1796966700, 1796966760],
                  "indicators": {
                    "quote": [{
                      "close": [101.25, 102.50, 103.00],
                      "volume": [350, 307827, 0]
                    }]
                  }
                }]
              }
            }
        """.trimIndent()

        // US market: raw share volume, skips trailing vol=0
        val (usRef, usTrades) = repository.parseYahooIntradayTrades(sampleJson, isTwMarket = false, limit = 10)
        assertEquals(100.0, usRef!!, 0.001)
        assertEquals(2, usTrades.size)
        assertEquals(102.50, usTrades[0].price, 0.001)
        assertEquals(307827.0, usTrades[0].volume, 0.001)
        assertEquals(false, usTrades[0].isLots)
        assertEquals(350.0, usTrades[1].volume, 0.001)

        // TW market: converts shares to lots (307827 -> 308 lots, 350 -> 0.4 lots)
        val (twRef, twTrades) = repository.parseYahooIntradayTrades(sampleJson, isTwMarket = true, limit = 10)
        assertEquals(100.0, twRef!!, 0.001)
        assertEquals(2, twTrades.size)
        assertEquals(308.0, twTrades[0].volume, 0.001)
        assertEquals(true, twTrades[0].isLots)
        assertEquals(0.4, twTrades[1].volume, 0.001)
    }

    @Test
    fun mergeTwTrades_prependsLiveMisTicksAndSkipsSameMinuteYahooBar() {
        val liveTicks = listOf(
            TradeTick("13:24:15", 2020.0, 12.0, isLots = true),
            TradeTick("13:24:05", 2015.0, 8.0, isLots = true)
        )
        val yahooTrades = listOf(
            TradeTick("13:24:00", 2020.0, 308.0, isLots = true), // same minute 13:24 -> skipped
            TradeTick("13:23:00", 2020.0, 302.0, isLots = true),
            TradeTick("13:22:00", 2015.0, 122.0, isLots = true)
        )
        val merged = repository.mergeTwTrades(liveTicks, yahooTrades, limit = 10)
        assertEquals(4, merged.size)
        assertEquals("13:24:15", merged[0].time)
        assertEquals("13:24:05", merged[1].time)
        assertEquals("13:23:00", merged[2].time)
        assertEquals("13:22:00", merged[3].time)
    }

    @Test
    fun formattingHelpers_formatPriceAndVolumesCleanly() {
        assertEquals("2010.00", formatPriceText(2010.0))
        assertEquals("128.61", formatPriceText(128.614))
        assertEquals("3,296", formatWithCommas(3296L))
        assertEquals("451,558", formatWithCommas(451558L))
        assertEquals("0.4", formatVolumeText(0.4, isLots = true))
        assertEquals("308", formatVolumeText(308.0, isLots = true))
        assertEquals("451,558", formatVolumeText(451558.0, isLots = false))
        assertEquals("3436.1億", formatRevenueValue(343_610_000_000.0, "TWD"))
        assertEquals("$96.2B", formatRevenueValue(96_221_000_000.0, "USD"))
        assertEquals("12.5萬", formatCompactVolume(125_000.0, isTwMarket = true))
        assertEquals("45.2M", formatCompactVolume(45_200_000.0, isTwMarket = false))
    }

    @Test
    fun formatEpochSecToDate_handlesLeapYearAndTimezone() {
        // 2024-02-29 00:00:00 UTC = 1709164800
        assertEquals("2024-02-29", repository.formatEpochSecToDate(1709164800L, tzOffsetSec = 0L))
        // 2026-12-11 05:30:00 UTC -> 2026-12-11 13:30:00 Asia/Taipei (+8h)
        assertEquals("2026-12-11", repository.formatEpochSecToDate(1796967000L, tzOffsetSec = 28800L))
    }

    @Test
    fun computeTechnicalPoints_calculatesMaAndWilderRsiCorrectly() {
        val count = 25
        val baseTs = 1704067200L // 2024-01-01 UTC
        val timestamps = (0 until count).map { baseTs + it * 86400L }
        val closes = (0 until count).map { 100.0 + it * 2.0 } // strictly rising
        val volumes = List(count) { 250_000.0 } // 250 lots for TW

        val twPoints = repository.computeTechnicalPoints(timestamps, closes, volumes, isTwMarket = true, tzOffsetSec = 0L)
        assertEquals(count, twPoints.size)
        assertEquals("2024-01-01", twPoints[0].date)
        assertNull(twPoints[3].ma5)
        assertEquals(104.0, twPoints[4].ma5!!, 0.001) // avg(100,102,104,106,108) = 104
        assertNull(twPoints[18].ma20)
        assertEquals(119.0, twPoints[19].ma20!!, 0.001) // avg(100..138 step 2) = 119
        assertNull(twPoints[13].rsi14)
        assertEquals(100.0, twPoints[14].rsi14!!, 0.001) // strictly rising -> RSI = 100
        assertNull(twPoints[7].k9)
        assertNull(twPoints[7].d9)
        // Strictly rising closes: RSV = 100 on day 8 -> K = 2/3*50 + 1/3*100 = 66.6667, D = 2/3*50 + 1/3*66.6667 = 55.5556
        assertEquals(66.667, twPoints[8].k9!!, 0.01)
        assertEquals(55.556, twPoints[8].d9!!, 0.01)
        assertTrue(twPoints.last().k9!! > twPoints.last().d9!!)
        assertEquals(250.0, twPoints[0].volume, 0.001) // converted to lots

        // Oscillating series (alternating -2 and +4) -> RSI and KD strictly between 0 and 100
        val mixedCloses = (0 until count).map { if (it % 2 == 0) 100.0 + it else 97.0 + it }
        val usPoints = repository.computeTechnicalPoints(timestamps, mixedCloses, volumes, isTwMarket = false, tzOffsetSec = 0L)
        val lastRsi = usPoints.last().rsi14!!
        assertTrue("Expected RSI in (0, 100), got $lastRsi", lastRsi > 0.0 && lastRsi < 100.0)
        val lastK = usPoints.last().k9!!
        val lastD = usPoints.last().d9!!
        assertTrue("Expected K in (0, 100), got $lastK", lastK > 0.0 && lastK < 100.0)
        assertTrue("Expected D in (0, 100), got $lastD", lastD > 0.0 && lastD < 100.0)
        assertEquals(250_000.0, usPoints[0].volume, 0.001) // raw shares for US
    }

    @Test
    fun parseFinMindMonthlyRevenue_keepsLatestFiveYearsSorted() {
        val json = """
            {
              "msg": "success",
              "status": 200,
              "data": [
                {"revenue_year": 2021, "revenue_month": 12, "revenue": 150000000000},
                {"revenue_year": 2022, "revenue_month": 12, "revenue": 192560242000},
                {"revenue_year": 2023, "revenue_month": 1, "revenue": 200050544000},
                {"revenue_year": 2024, "revenue_month": 2, "revenue": 181648000000},
                {"revenue_year": 2024, "revenue_month": 1, "revenue": 215785000000},
                {"revenue_year": 2025, "revenue_month": 1, "revenue": 293288000000},
                {"revenue_year": 2026, "revenue_month": 1, "revenue": 350000000000}
              ]
            }
        """.trimIndent()

        val parsed = repository.parseFinMindMonthlyRevenue(json)
        val years = parsed.map { it.year }.distinct()
        assertEquals(listOf(2022, 2023, 2024, 2025, 2026), years)
        assertEquals(6, parsed.size)
        assertEquals(2022, parsed[0].year)
        assertEquals(2024, parsed[2].year)
        assertEquals(1, parsed[2].month)
        assertEquals(2024, parsed[3].year)
        assertEquals(2, parsed[3].month)
    }

    @Test
    fun parseFinMindFinancials_computesGrossMarginEpsAndAnnualTotals() {
        val json = """
            {
              "msg": "success",
              "status": 200,
              "data": [
                {"date": "2024-03-31", "type": "Revenue", "value": 500.0},
                {"date": "2024-03-31", "type": "GrossProfit", "value": 250.0},
                {"date": "2024-03-31", "type": "EPS", "value": 8.5},
                {"date": "2024-06-30", "type": "Revenue", "value": 600.0},
                {"date": "2024-06-30", "type": "GrossProfit", "value": 360.0},
                {"date": "2024-06-30", "type": "EPS", "value": 9.5},
                {"date": "2025-03-31", "type": "Revenue", "value": 800.0},
                {"date": "2025-03-31", "type": "GrossProfit", "value": 480.0},
                {"date": "2025-03-31", "type": "EPS", "value": 13.0}
              ]
            }
        """.trimIndent()

        val parsed = repository.parseFinMindFinancials(json)
        assertEquals(3, parsed.grossMargins.size)
        assertEquals("24Q1", parsed.grossMargins[0].label)
        assertEquals(50.0, parsed.grossMargins[0].value, 0.001)
        assertEquals(60.0, parsed.grossMargins[1].value, 0.001)

        assertEquals(3, parsed.epsSeries.size)
        assertEquals(8.5, parsed.epsSeries[0].value, 0.001)
        assertEquals(2, parsed.annualEpsSummaries.size)
        assertEquals(2024, parsed.annualEpsSummaries[0].year)
        assertEquals(18.0, parsed.annualEpsSummaries[0].totalEps, 0.001)
        assertEquals(2, parsed.annualEpsSummaries[0].quarterCount)
        assertEquals(2025, parsed.annualEpsSummaries[1].year)
        assertEquals(13.0, parsed.annualEpsSummaries[1].totalEps, 0.001)
    }

    @Test
    fun parseYahooFundamentals_computesUsQuarterlyAndAnnualMetrics() {
        val json = """
            {
              "timeseries": {
                "result": [
                  {
                    "meta": {"type": ["quarterlyOperatingRevenue"]},
                    "quarterlyOperatingRevenue": [
                      {"asOfDate": "2026-04-30", "currencyCode": "USD", "reportedValue": {"raw": 80000000000.0}}
                    ]
                  },
                  {
                    "meta": {"type": ["quarterlyGrossProfit"]},
                    "quarterlyGrossProfit": [
                      {"asOfDate": "2026-04-30", "currencyCode": "USD", "reportedValue": {"raw": 60000000000.0}}
                    ]
                  },
                  {
                    "meta": {"type": ["quarterlyDilutedNIAvailtoComStockholders"]},
                    "quarterlyDilutedNIAvailtoComStockholders": [
                      {"asOfDate": "2026-04-30", "currencyCode": "USD", "reportedValue": {"raw": 48000000000.0}}
                    ]
                  },
                  {
                    "meta": {"type": ["quarterlyOrdinarySharesNumber"]},
                    "quarterlyOrdinarySharesNumber": [
                      {"asOfDate": "2026-04-30", "currencyCode": "USD", "reportedValue": {"raw": 24000000000.0}}
                    ]
                  },
                  {
                    "meta": {"type": ["annualDilutedNIAvailtoComStockholders"]},
                    "annualDilutedNIAvailtoComStockholders": [
                      {"asOfDate": "2025-01-31", "currencyCode": "USD", "reportedValue": {"raw": 72000000000.0}},
                      {"asOfDate": "2026-01-31", "currencyCode": "USD", "reportedValue": {"raw": 120000000000.0}}
                    ]
                  },
                  {
                    "meta": {"type": ["annualOrdinarySharesNumber"]},
                    "annualOrdinarySharesNumber": [
                      {"asOfDate": "2025-01-31", "currencyCode": "USD", "reportedValue": {"raw": 24000000000.0}},
                      {"asOfDate": "2026-01-31", "currencyCode": "USD", "reportedValue": {"raw": 24000000000.0}}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = repository.parseYahooFundamentals(json, isTwMarket = false)
        assertEquals("USD", parsed.currency)
        assertEquals(1, parsed.quarterlyRevenues.size)
        assertEquals("26Q2", parsed.quarterlyRevenues[0].label)
        assertEquals(75.0, parsed.grossMargins[0].value, 0.001)
        assertEquals(2.0, parsed.epsSeries[0].value, 0.001)
        assertEquals(3, parsed.annualEpsSummaries.size)
        assertEquals(3.0, parsed.annualEpsSummaries[0].totalEps, 0.001)
        assertEquals(5.0, parsed.annualEpsSummaries[1].totalEps, 0.001)
        assertEquals(2027, parsed.annualEpsSummaries[2].year)
        assertEquals(1, parsed.annualEpsSummaries[2].quarterCount)
        assertEquals(2.0, parsed.annualEpsSummaries[2].totalEps, 0.001)
    }

    @Test
    fun parseVisitStats_parsesValidAndErrorPayloads() {
        // Legacy payload (before Worker upgrade)
        val legacy = repository.parseVisitStats("""{"date":"2026-12-13","daily":15,"total":1234}""")
        assertNotNull(legacy)
        assertEquals("2026-12-13", legacy!!.date)
        assertEquals(15L, legacy.dailyCount)
        assertEquals(1234L, legacy.totalCount)
        assertEquals(15L, legacy.webDailyCount)
        assertEquals(1234L, legacy.webTotalCount)
        assertEquals(0L, legacy.appDailyCount)
        assertEquals(0L, legacy.appTotalCount)
        assertNull(legacy.onlineCount)
        assertEquals(false, legacy.hasPlatformBreakdown)
        assertNull(legacy.errorMessage)

        // New payload with Web/App breakdown and live online counts
        val modern = repository.parseVisitStats(
            """{"date":"2026-12-15","daily":18,"total":1250,"webDaily":11,"webTotal":1200,"appDaily":7,"appTotal":50,"online":5,"webOnline":3,"appOnline":2,"onlineWindowSec":240}"""
        )
        assertNotNull(modern)
        assertEquals("2026-12-15", modern!!.date)
        assertEquals(18L, modern.dailyCount)
        assertEquals(1250L, modern.totalCount)
        assertEquals(11L, modern.webDailyCount)
        assertEquals(1200L, modern.webTotalCount)
        assertEquals(7L, modern.appDailyCount)
        assertEquals(50L, modern.appTotalCount)
        assertEquals(5L, modern.onlineCount)
        assertEquals(3L, modern.webOnlineCount)
        assertEquals(2L, modern.appOnlineCount)
        assertEquals(true, modern.hasPlatformBreakdown)
        assertNull(modern.errorMessage)

        val err = repository.parseVisitStats("""{"error":"VISIT_STATS KV not bound"}""")
        assertNotNull(err)
        assertEquals("VISIT_STATS KV not bound", err!!.errorMessage)
    }

    @Test
    fun computeTechnicalPoints_preservesAndSanitizesOhlcForCandlesticks() {
        val timestamps = listOf(1704067200L, 1704153600L)
        val opens = listOf(100.0, 106.0)
        val highs = listOf(108.0, 105.0) // 105 < open 106 -> should clamp to >= 106
        val lows = listOf(98.0, 107.0)   // 107 > close 104 -> should clamp to <= 104
        val closes = listOf(105.0, 104.0)
        val volumes = listOf(100_000.0, 200_000.0)

        val pts = repository.computeTechnicalPoints(
            timestamps = timestamps,
            closes = closes,
            volumes = volumes,
            isTwMarket = true,
            tzOffsetSec = 0L,
            opens = opens,
            highs = highs,
            lows = lows
        )
        assertEquals(2, pts.size)
        assertEquals(100.0, pts[0].open, 0.001)
        assertEquals(108.0, pts[0].high, 0.001)
        assertEquals(98.0, pts[0].low, 0.001)
        assertEquals(105.0, pts[0].close, 0.001)

        assertEquals(106.0, pts[1].open, 0.001)
        assertEquals(106.0, pts[1].high, 0.001)
        assertEquals(104.0, pts[1].low, 0.001)
        assertEquals(104.0, pts[1].close, 0.001)
    }

    @Test
    fun parseFinMindDividends_aggregatesCashAndStockDividendsForLatestFiveYears() {
        val json = """
            {
              "msg": "success",
              "status": 200,
              "data": [
                {"date": "2021-08-03", "CashEarningsDistribution": 0.4, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.0, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2021-08-01"},
                {"date": "2022-08-03", "CashEarningsDistribution": 0.8, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.0, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2022-08-01"},
                {"date": "2023-04-15", "CashEarningsDistribution": 0.0, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.0, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": ""},
                {"date": "2023-08-03", "CashEarningsDistribution": 0.5, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.2, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2023-08-01"},
                {"date": "2024-08-02", "CashEarningsDistribution": 1.2, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.2, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2024-08-01"},
                {"date": "2025-07-28", "CashEarningsDistribution": 1.2, "CashStatutorySurplus": 0.1, "StockEarningsDistribution": 0.1, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2025-07-25"},
                {"date": "2026-06-17", "CashEarningsDistribution": 6.0, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.0, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2026-06-11"},
                {"date": "2026-09-22", "CashEarningsDistribution": 7.0, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.0, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2026-09-16"}
              ]
            }
        """.trimIndent()

        val parsed = repository.parseFinMindDividends(json)
        assertEquals(listOf(2022, 2023, 2024, 2025, 2026), parsed.map { it.year })
        assertEquals(0.8, parsed[0].cashDividend, 0.001)
        assertEquals(0.5, parsed[1].cashDividend, 0.001)
        assertEquals(1.2, parsed[2].cashDividend, 0.001)
        assertEquals(0.2, parsed[2].stockDividend, 0.001)
        assertEquals(1.4, parsed[2].totalDividend, 0.001)
        assertEquals(1.3, parsed[3].cashDividend, 0.001)
        assertEquals(0.1, parsed[3].stockDividend, 0.001)
        assertEquals(13.0, parsed[4].cashDividend, 0.001)
        assertEquals(2, parsed[4].payoutCount)
        assertEquals(2, parsed[4].payouts.size)
        assertEquals("2026-06-11", parsed[4].payouts[0].exDate)
        assertEquals(6.0, parsed[4].payouts[0].cashDividend, 0.001)
        assertEquals("2026-09-16", parsed[4].payouts[1].exDate)
        assertEquals(7.0, parsed[4].payouts[1].cashDividend, 0.001)
    }

    @Test
    fun parseYahooDividends_aggregatesByYearAndKeepsLatestFiveYears() {
        // 2021-05-07, 2022-05-06, 2023-05-12, 2024-05-10, 2025-05-09, 2026-05-08, 2026-08-07
        val json = """
            {
              "chart": {
                "result": [{
                  "meta": {"gmtoffset": -18000},
                  "events": {
                    "dividends": {
                      "1620394200": {"amount": 0.22, "date": 1620394200},
                      "1651843800": {"amount": 0.23, "date": 1651843800},
                      "1683898200": {"amount": 0.24, "date": 1683898200},
                      "1715347800": {"amount": 0.25, "date": 1715347800},
                      "1746797400": {"amount": 0.26, "date": 1746797400},
                      "1778247000": {"amount": 0.27, "date": 1778247000},
                      "1786109400": {"amount": 0.27, "date": 1786109400}
                    }
                  }
                }]
              }
            }
        """.trimIndent()

        val parsed = repository.parseYahooDividends(json, defaultTzOffsetSec = -18000L)
        assertEquals(listOf(2022, 2023, 2024, 2025, 2026), parsed.map { it.year })
        assertEquals(0.23, parsed[0].cashDividend, 0.001)
        assertEquals(0.24, parsed[1].cashDividend, 0.001)
        assertEquals(0.25, parsed[2].cashDividend, 0.001)
        assertEquals(1, parsed[2].payoutCount)
        assertEquals(0.26, parsed[3].cashDividend, 0.001)
        assertEquals(0.54, parsed[4].cashDividend, 0.001)
        assertEquals(2, parsed[4].payoutCount)
        assertEquals(2, parsed[4].payouts.size)
        assertEquals("2026-05-08", parsed[4].payouts[0].exDate)
        assertEquals("2026-08-07", parsed[4].payouts[1].exDate)
    }

    @Test
    fun parseFinMindDividends_fillsMissingGapYearsWithZero() {
        val json = """
            {
              "msg": "success",
              "status": 200,
              "data": [
                {"date": "2022-08-01", "CashEarningsDistribution": 1.8, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.0, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2022-07-20"},
                {"date": "2023-08-01", "CashEarningsDistribution": 1.35, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.0, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2023-07-18"},
                {"date": "2026-08-01", "CashEarningsDistribution": 0.5, "CashStatutorySurplus": 0.0, "StockEarningsDistribution": 0.0, "StockStatutorySurplus": 0.0, "CashExDividendTradingDate": "2026-07-15"}
              ]
            }
        """.trimIndent()

        val parsed = repository.parseFinMindDividends(json, referenceEndYear = 2026)
        assertEquals(listOf(2022, 2023, 2024, 2025, 2026), parsed.map { it.year })
        assertEquals(1.8, parsed[0].totalDividend, 0.001)
        assertEquals(1.35, parsed[1].totalDividend, 0.001)
        assertEquals(0.0, parsed[2].totalDividend, 0.001)
        assertEquals(0, parsed[2].payoutCount)
        assertEquals(0.0, parsed[3].totalDividend, 0.001)
        assertEquals(0, parsed[3].payoutCount)
        assertEquals(0.5, parsed[4].totalDividend, 0.001)
    }

    @Test
    fun appVersionInfo_matchesExpectedTimestampFormat() {
        assertTrue(
            "Expected 1.2.YYMMDD.HHMM but got ${AppVersionInfo.VERSION_NAME}",
            Regex("""^1\.2\.\d{6}\.\d{4}$""").matches(AppVersionInfo.VERSION_NAME)
        )
        assertEquals("v${AppVersionInfo.VERSION_NAME}", AppVersionInfo.DISPLAY_VERSION)
    }

    @Test
    fun parseYahooIntradayTrades_parsesYahooTwRealtimeApacLibraChartsInLots() {
        val json = """
            [
              {
                "symbol": "2330.TW",
                "chart": {
                  "meta": {
                    "symbol": "2330.TW",
                    "regularMarketPrice": 2075.0,
                    "chartPreviousClose": 2010.0,
                    "previousClose": 2010.0
                  },
                  "timestamp": [1797210000, 1797210060],
                  "indicators": {
                    "quote": [
                      {
                        "open": [2045.0, 2060.0],
                        "high": [2065.0, 2075.0],
                        "low": [2045.0, 2060.0],
                        "close": [2060.0, 2070.0],
                        "volume": [2337, 343]
                      }
                    ]
                  }
                }
              }
            ]
        """.trimIndent()

        val chart = repository.parseTwRealtimeChartPayload(json)
        assertNotNull(chart)

        val (refPrice, trades) = repository.parseYahooIntradayTrades(json, isTwMarket = true, limit = 10)
        assertEquals(2010.0, refPrice!!, 0.001)
        assertEquals(2, trades.size)
        assertEquals(2070.0, trades[0].price, 0.001)
        assertEquals(343.0, trades[0].volume, 0.001)
        assertTrue(trades[0].isLots)
        assertEquals(2060.0, trades[1].price, 0.001)
        assertEquals(2337.0, trades[1].volume, 0.001)
    }

    @Test
    fun resolveTwIntradaySeries_replacesPreviousDayChartWhenTodayTradeStarts() {
        // Previous day 2026-12-11 13:25 & 13:30 Taipei (UTC+8)
        val prevDayTs = listOf(1796966700L, 1796967000L)
        val prevDayCloses = listOf(2005.0, 2010.0)
        val prevDayVols = listOf(500f, 800f)

        // Today 2026-12-14 09:02:00 Taipei = 1797210120
        val todayTradeTs = 1797210120L
        val (resolvedTs, resolvedCloses, resolvedVols) = repository.resolveTwIntradaySeries(
            intradayTimestamps = prevDayTs,
            intradayCloses = prevDayCloses,
            intradayVolumes = prevDayVols,
            realtimeTimestampSec = todayTradeTs,
            realtimePrice = 2070.0,
            realtimeOpen = 2045.0,
            realtimeVolumeLots = 120f,
            hasRealTrade = true
        )

        // Should discard previous day's chart and start at today's 09:00 open -> 09:02 trade
        assertEquals(listOf(1797210000L, todayTradeTs), resolvedTs)
        assertEquals(listOf(2045.0, 2070.0), resolvedCloses)
        assertEquals(listOf(0f, 120f), resolvedVols)

        // Before 09:00 (hasRealTrade = false), keep previous day's chart
        val (preMarketTs, _, _) = repository.resolveTwIntradaySeries(
            intradayTimestamps = prevDayTs,
            intradayCloses = prevDayCloses,
            intradayVolumes = prevDayVols,
            realtimeTimestampSec = 1797209400L, // 08:50 Taipei
            realtimePrice = 2010.0,
            realtimeOpen = null,
            realtimeVolumeLots = 0f,
            hasRealTrade = false
        )
        assertEquals(prevDayTs, preMarketTs)
    }

    @Test
    fun searchLocalSymbols_twExactCodeRanksFirstAndDoesNotMatchAnagrams() {
        val exact = repository.searchLocalSymbols("2303", isTwMarket = true)
        assertTrue(exact.isNotEmpty())
        assertEquals("2303.TW", exact.first().symbol)
        assertTrue("2303 should not match 2330.TW", exact.none { it.symbol == "2330.TW" })

        val prefix = repository.searchLocalSymbols("230", isTwMarket = true)
        assertTrue(prefix.any { it.symbol == "2303.TW" })
        assertTrue("230 prefix should not match 2330.TW", prefix.none { it.symbol == "2330.TW" })

        val byName = repository.searchLocalSymbols("聯電", isTwMarket = true)
        assertTrue(byName.isNotEmpty())
        assertEquals("2303.TW", byName.first().symbol)
    }

    @Test
    fun parseTwPriceVolumes_parsesAndSortsDescendingByPrice() {
        val json = """
            {
              "date": "2026-12-14T00:00:00+08:00",
              "priceByVolumes": [
                {"price": "2065", "volumeK": "1484"},
                {"price": "2080", "volumeK": "83"},
                {"price": "2070", "volumeK": "2904"},
                {"price": "2060", "volumeK": "0"}
              ]
            }
        """.trimIndent()

        val levels = repository.parseTwPriceVolumes(json)
        assertEquals(3, levels.size)
        assertEquals(listOf("2080", "2070", "2065"), levels.map { it.priceLabel })
        assertEquals(listOf(83L, 2904L, 1484L), levels.map { it.volumeLots })
    }

    @Test
    fun parseTwInstitutionalTrades_parsesDailyNetHoldingsPriceAndChange() {
        val json = """
            {
              "list": [
                {
                  "date": "2026-12-10T00:00:00+08:00",
                  "formattedDate": "2026/12/10",
                  "foreignBuyVolK": 10000,
                  "foreignSellVolK": 8000,
                  "foreignDiffVolK": 2000,
                  "foreignHoldPercent": "67.80",
                  "investmentTrustBuyVolK": 500,
                  "investmentTrustSellVolK": 200,
                  "investmentTrustDiffVolK": 300,
                  "dealerBuyVolK": 400,
                  "dealerSellVolK": 500,
                  "dealerDiffVolK": -100,
                  "totalBuyVolK": 10900,
                  "totalSellVolK": 8700,
                  "totalDiffVolK": 2200,
                  "price": "2110",
                  "changePercent": 0.015,
                  "volumeK": "25000"
                },
                {
                  "date": "2026-12-11T00:00:00+08:00",
                  "formattedDate": "2026/12/11",
                  "foreignBuyVolK": 16139,
                  "foreignSellVolK": 23250,
                  "foreignDiffVolK": -7111,
                  "foreignHoldPercent": "67.45",
                  "investmentTrustBuyVolK": 581,
                  "investmentTrustSellVolK": 511,
                  "investmentTrustDiffVolK": 70,
                  "dealerBuyVolK": 1458,
                  "dealerSellVolK": 1708,
                  "dealerDiffVolK": -250,
                  "totalBuyVolK": 18178,
                  "totalSellVolK": 25469,
                  "totalDiffVolK": -7292,
                  "price": "2010",
                  "changePercent": -0.0474,
                  "volumeK": "32713"
                }
              ]
            }
        """.trimIndent()

        val days = repository.parseTwInstitutionalTrades(json)
        assertEquals(2, days.size)
        // Sorted newest first
        assertEquals("2026-12-11", days[0].date)
        assertEquals(-7111L, days[0].foreignNetLots)
        assertEquals(70L, days[0].trustNetLots)
        assertEquals(-250L, days[0].dealerNetLots)
        assertEquals(-7292L, days[0].totalNetLots)
        assertEquals(67.45, days[0].foreignHoldPercent!!, 0.001)
        assertEquals(2010.0, days[0].closePrice!!, 0.001)
        assertEquals(-4.74, days[0].changePercent!!, 0.001)
        assertEquals(32713L, days[0].volumeLots)
        assertEquals("2026-12-10", days[1].date)
        assertEquals(2200L, days[1].totalNetLots)
    }

    @Test
    fun parseTwBrokerTrades_computesMainForceSumAndSortsBrokersByVolumeShare() {
        val instByDate = mapOf(
            "2026-12-11" to InstitutionalDayRecord(
                date = "2026-12-11",
                displayDate = "2026/12/11",
                foreignBuyLots = 1000, foreignSellLots = 2000, foreignNetLots = -1000,
                trustBuyLots = 100, trustSellLots = 50, trustNetLots = 50,
                dealerBuyLots = 50, dealerSellLots = 100, dealerNetLots = -50,
                totalBuyLots = 1150, totalSellLots = 2150, totalNetLots = -1000,
                closePrice = 2010.0,
                changePercent = -4.74,
                volumeLots = 10000L
            )
        )
        val json = """
            {
              "list": [
                {
                  "date": "2026-12-10T00:00:00+08:00",
                  "totalDifferenceVolK": 1500,
                  "totalOverbuyVolK": 3000,
                  "totalOversellVolK": 1500,
                  "tradeVolumeRate": "0.10",
                  "buyerRankList": [],
                  "sellerRankList": []
                },
                {
                  "date": "2026-12-11T00:00:00+08:00",
                  "totalDifferenceVolK": -500,
                  "totalOverbuyVolK": 2000,
                  "totalOversellVolK": 2500,
                  "tradeVolumeRate": "0.05",
                  "buyerRankList": [
                    {"name": "臺銀證券", "buyVolK": "1200", "sellVolK": "100", "rank": 1, "volume": 1100},
                    {"name": "瑞銀", "buyVolK": "2000", "sellVolK": "1800", "rank": 2, "volume": 200}
                  ],
                  "sellerRankList": [
                    {"name": "元大總公司", "buyVolK": "900", "sellVolK": "2100", "rank": 1, "volume": 1200}
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsed = repository.parseTwBrokerTrades(json, instByDate)
        assertEquals(2, parsed.mainForceDays.size)
        assertEquals("2026-12-11", parsed.mainForceDays[0].date)
        assertEquals(-500L, parsed.mainForceDays[0].netLots)
        assertEquals(-4.74, parsed.mainForceDays[0].changePercent!!, 0.001)
        assertEquals(1000L, parsed.mainForce20DaySum) // -500 + 1500

        // Broker share % = (buy + sell) / (2 * 10000) * 100
        // 瑞銀: 3800 / 20000 = 19.0%, 元大總公司: 3000 / 20000 = 15.0%, 臺銀證券: 1300 / 20000 = 6.5%
        assertEquals(3, parsed.topBrokers.size)
        assertEquals("瑞銀", parsed.topBrokers[0].brokerName)
        assertEquals(1, parsed.topBrokers[0].rank)
        assertEquals(19.0, parsed.topBrokers[0].volumeSharePercent, 0.001)
        assertEquals("元大總公司", parsed.topBrokers[1].brokerName)
        assertEquals(15.0, parsed.topBrokers[1].volumeSharePercent, 0.001)
        assertEquals(-1200L, parsed.topBrokers[1].netLots)
        assertEquals("臺銀證券", parsed.topBrokers[2].brokerName)
        assertEquals(6.5, parsed.topBrokers[2].volumeSharePercent, 0.001)
    }

    @Test
    fun parseTwCalendarEvents_parsesMeetingDividendRightsAndCapitalIncreaseEvents() {
        val yahooJson = """
            {
              "calendars": [
                {
                  "eventType": "dividend",
                  "date": "2026-08-13T00:00:00+08:00",
                  "detail": {"exDate": "2026-08-13T00:00:00+08:00", "payDate": "2026-08-28T00:00:00+08:00", "cash": "1.35", "stock": "0.10"}
                },
                {
                  "eventType": "shareHoldersMeeting",
                  "date": "2026-06-18T00:00:00+08:00",
                  "detail": {"date": "2026-06-18T09:00:00+08:00", "place": "台北會議廳", "cash": "1.35"}
                },
                {
                  "eventType": "underWriting",
                  "date": "2026-09-01T00:00:00+08:00",
                  "detail": {"typeDesc": "現金增資", "price": "50.0", "payDate": "2026-09-05T00:00:00+08:00", "depositoryDate": "2026-09-15T00:00:00+08:00"}
                },
                {
                  "eventType": "capitalIncrease",
                  "date": "2026-09-18T00:00:00+08:00",
                  "detail": {"date": "2026-09-18T00:00:00+08:00", "raiseBaseDate": "2026-08-19T00:00:00+08:00", "type": "2", "typeName": "無償增資"}
                }
              ]
            }
        """.trimIndent()

        val finMindJson = """
            {
              "data": [
                {
                  "CashExDividendTradingDate": "2026-08-13",
                  "StockExDividendTradingDate": "2026-08-25",
                  "CashEarningsDistribution": 1.35,
                  "CashStatutorySurplus": 0.0,
                  "StockEarningsDistribution": 0.0,
                  "StockStatutorySurplus": 0.0,
                  "TotalNumberOfCashCapitalIncrease": 5000000.0,
                  "CashIncreaseSubscriptionRate": 10.5,
                  "CashIncreaseSubscriptionpRrice": 50.0
                }
              ]
            }
        """.trimIndent()

        val events = repository.parseTwCalendarEvents(yahooJson, finMindJson)
        val categories = events.map { it.category }.toSet()
        assertTrue(CalendarEventCategory.SHAREHOLDERS_MEETING in categories)
        assertTrue(CalendarEventCategory.EX_DIVIDEND in categories)
        assertTrue(CalendarEventCategory.EX_RIGHTS in categories)
        assertTrue(CalendarEventCategory.CASH_INCREASE_EX_RIGHTS in categories)
        assertTrue(CalendarEventCategory.CASH_INCREASE_PAYMENT in categories)
        assertTrue(CalendarEventCategory.CASH_INCREASE_LISTING in categories)
        assertTrue(CalendarEventCategory.EX_RIGHTS_LISTING in categories)
        // Sorted descending by date
        assertEquals("2026-09-18", events.first().date)
        assertEquals("2026-06-18", events.last().date)
    }

    @Test
    fun parseTaiexMisJson_parsesLiveIndexHighLowAndChange() {
        val json = """
            {
              "msgArray": [
                {
                  "c": "t00",
                  "n": "發行量加權股價指數",
                  "o": "37321.96",
                  "h": "37811.58",
                  "l": "36922.06",
                  "y": "36814.39",
                  "z": "37204.89",
                  "t": "10:40:00",
                  "tlong": "1797216000000"
                }
              ]
            }
        """.trimIndent()

        val quote = repository.parseTaiexMisJson(json)
        assertNotNull(quote)
        assertEquals(37204.89, quote!!.price, 0.001)
        assertEquals(36814.39, quote.prevClose, 0.001)
        assertEquals(390.50, quote.change, 0.01)
        assertEquals(37811.58, quote.high!!, 0.001)
        assertEquals(36922.06, quote.low!!, 0.001)
        assertEquals("10:40:00", quote.time)
        assertTrue(quote.hasRealTrade)

        assertEquals(TaiexDisplayMode.HIDDEN, TaiexDisplayMode.fromCode(0))
        assertEquals(TaiexDisplayMode.TEXT, TaiexDisplayMode.fromCode(1))
        assertEquals(TaiexDisplayMode.CARD, TaiexDisplayMode.fromCode(2))
        assertEquals(TaiexDisplayMode.CARD, TaiexDisplayMode.fromCode(99))
    }

    @Test
    fun parseTwStockQuoteDetails_parsesOpenAvgInnerOuterLimitsAndVolume() {
        val json = """
            [
              {
                "symbol": "2330.TW",
                "regularMarketOpen": {"raw": "2045", "fmt": "2,045"},
                "regularMarketDayHigh": {"raw": "2080", "fmt": "2,080"},
                "regularMarketDayLow": {"raw": "2030", "fmt": "2,030"},
                "regularMarketPreviousClose": {"raw": "2010", "fmt": "2,010"},
                "limitUpPrice": {"raw": "2210", "fmt": "2,210"},
                "limitDownPrice": {"raw": "1810", "fmt": "1,810"},
                "volumeK": 15385,
                "avgPrice": "2055.5",
                "inMarket": 7836,
                "outMarket": 6119,
                "inMarketPercentage": "56.15%",
                "outMarketPercentage": "43.85%"
              }
            ]
        """.trimIndent()

        val parsed = repository.parseTwStockQuoteDetails(json)
        assertNotNull(parsed)
        assertEquals(2045.0, parsed!!.openPrice!!, 0.001)
        assertEquals(2080.0, parsed.dayHigh!!, 0.001)
        assertEquals(2030.0, parsed.dayLow!!, 0.001)
        assertEquals(2010.0, parsed.previousClose!!, 0.001)
        assertEquals(2210.0, parsed.limitUpPrice!!, 0.001)
        assertEquals(1810.0, parsed.limitDownPrice!!, 0.001)
        assertEquals(15385L, parsed.totalVolumeLots)
        assertEquals(2055.5, parsed.avgPrice!!, 0.001)
        assertEquals(7836L, parsed.innerVolumeLots)
        assertEquals(6119L, parsed.outerVolumeLots)
        assertEquals(56.15, parsed.innerPercent!!, 0.01)
        assertEquals(43.85, parsed.outerPercent!!, 0.01)

        val amplitude = repository.computeAmplitudePercent(parsed.dayHigh, parsed.dayLow, parsed.previousClose)
        assertNotNull(amplitude)
        // (2080 - 2030) / 2010 * 100 = 2.48756...
        assertEquals(2.4875, amplitude!!, 0.001)
    }

    @Test
    fun parseTwStockQuoteDetails_computesInnerOuterPercentWhenOmitted() {
        val json = """
            [
              {
                "inMarket": 300,
                "outMarket": 700,
                "volumeK": 1000
              }
            ]
        """.trimIndent()

        val parsed = repository.parseTwStockQuoteDetails(json)
        assertNotNull(parsed)
        assertEquals(30.0, parsed!!.innerPercent!!, 0.01)
        assertEquals(70.0, parsed.outerPercent!!, 0.01)
    }

    @Test
    fun buildIntradayPointsWithVwap_computesCumulativeVwapAndLocalTimeLabels() {
        // 2026-12-14 09:00, 09:01, 09:02 Taipei (UTC+8)
        val ts = listOf(1797210000L, 1797210060L, 1797210120L)
        val prices = listOf(100.0, 102.0, 105.0)
        val volumes = listOf(0.0, 100.0, 300.0)

        val pts = repository.buildIntradayPointsWithVwap(
            timestamps = ts,
            prices = prices,
            volumes = volumes,
            tzOffsetSec = 28800L
        )
        assertEquals(3, pts.size)
        assertEquals("09:00", pts[0].timeLabel)
        assertEquals("09:01", pts[1].timeLabel)
        assertEquals("09:02", pts[2].timeLabel)

        // Bar 0 has 0 vol -> fallback running avg = 100.0
        assertEquals(100.0, pts[0].vwap, 0.001)
        // Bar 1 has vol 100 @ 102 -> VWAP = 102.0
        assertEquals(102.0, pts[1].vwap, 0.001)
        // Bar 2 has vol 300 @ 105 -> VWAP = (102*100 + 105*300) / 400 = 41700 / 400 = 104.25
        assertEquals(104.25, pts[2].vwap, 0.001)

        // US EDT (-4h = -14400s): 2026-07-01 09:30 EDT = 13:30 UTC
        val usLabel = repository.formatEpochSecToHHmm(1782912600L, -14400L)
        assertEquals("09:30", usLabel)
    }

    @Test
    fun parseTwStockNewsRss_parsesItemsAndConvertsGmtToTaipeiTime() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <rss version="2.0"><channel>
              <item>
                <title><![CDATA[台積電早盤強彈 &amp; 營收創高]]></title>
                <link>https://tw.stock.yahoo.com/news/tsmc-1.html</link>
                <pubDate>Mon, 14 Dec 2026 02:51:13 GMT</pubDate>
                <description><![CDATA[台積電今日早盤開高走高，法人看好後市。]]></description>
              </item>
              <item>
                <title><![CDATA[夜盤轉強帶動半導體]]></title>
                <link>https://tw.stock.yahoo.com/news/tsmc-2.html</link>
                <pubDate>Sun, 13 Dec 2026 23:30:00 GMT</pubDate>
                <description><![CDATA[美股收紅激勵亞股表現。]]></description>
              </item>
            </channel></rss>
        """.trimIndent()

        val items = repository.parseTwStockNewsRss(xml)
        assertEquals(2, items.size)
        assertEquals("台積電早盤強彈 & 營收創高", items[0].title)
        assertEquals("2026/12/14 10:51", items[0].publishedAt)
        assertEquals("台積電今日早盤開高走高，法人看好後市。", items[0].summary)
        // 23:30 GMT + 8h rolls over to next day 07:30 Taipei
        assertEquals("2026/12/14 07:30", items[1].publishedAt)
    }

    @Test
    fun parseYahooNewsArticleHtml_extractsMetadataAndCleanBodyParagraphs() {
        val html = """
            <html>
            <head>
              <script type="application/ld+json">
                {"@type":"NewsArticle","headline":"台積電法說聚焦先進製程","author":{"@type":"Person","name":"民視財經網"},"datePublished":"2026-12-14T02:51:13Z"}
              </script>
            </head>
            <body>
              <article>
                <picture><img src="cover.jpg"/></picture>
                <svg><path d="M0 0h10v10z"/></svg>
                <p>將 Yahoo 加入 Google 優先推薦來源</p>
                <div class="atoms">
                  <p class="mb-module-gap text-batcave">第一段：台積電（2330）受惠 AI 需求強勁，先進製程產能滿載。</p>
                  <p class="mb-module-gap text-batcave">第二段：法人預期今年資本支出將維持高檔水準。</p>
                  <p class="read-more-vendor">點我看更多民視報導</p>
                </div>
              </article>
            </body>
            </html>
        """.trimIndent()

        val parsed = repository.parseYahooNewsArticleHtml(
            html = html,
            fallbackTitle = "fallback",
            fallbackTime = "",
            fallbackSummary = "summary",
            url = "https://tw.stock.yahoo.com/news/test.html"
        )
        assertEquals("台積電法說聚焦先進製程", parsed.title)
        assertEquals("民視財經網", parsed.source)
        assertEquals("2026/12/14 10:51", parsed.publishedAt)
        assertEquals(2, parsed.paragraphs.size)
        assertEquals("第一段：台積電（2330）受惠 AI 需求強勁，先進製程產能滿載。", parsed.paragraphs[0])
        assertEquals("第二段：法人預期今年資本支出將維持高檔水準。", parsed.paragraphs[1])
        assertNull(parsed.errorMessage)
    }

    @Test
    fun parseFinMindStockNews_parsesAndDeduplicatesNewestFirst() {
        val json = """
            {
              "msg": "success",
              "status": 200,
              "data": [
                {"date": "2026-12-13 09:00:00", "stock_id": "2330", "link": "https://example.com/1", "source": "經濟日報", "title": "台積電舊聞 - 經濟日報"},
                {"date": "2026-12-14 10:15:00", "stock_id": "2330", "link": "https://example.com/2", "source": "工商時報", "title": "台積電最新消息 - 工商時報"}
              ]
            }
        """.trimIndent()

        val items = repository.parseFinMindStockNews(json)
        assertEquals(2, items.size)
        assertEquals("台積電最新消息", items[0].title)
        assertEquals("工商時報", items[0].source)
        assertEquals("2026/12/14 10:15", items[0].publishedAt)
    }

    @Test
    fun syncIntradayPointsWithLiveQuote_alignsLatestPriceAndCalibratesVwap() {
        val base = listOf(
            IntradayPoint(1797210000L, "09:00", 2045.0, 2045.0, 500.0),
            IntradayPoint(1797221640L, "12:14", 2040.0, 2055.9, 22.0)
        )

        // Same minute: updates last price in-place and calibrates final VWAP to official 2054.0
        val sameMin = syncIntradayPointsWithLiveQuote(
            points = base,
            livePrice = 2045.0,
            officialAvgPrice = 2054.0,
            liveTimeLabel = "12:14:35",
            isTwMarket = true
        )
        assertEquals(2, sameMin.size)
        assertEquals("12:14", sameMin.last().timeLabel)
        assertEquals(2045.0, sameMin.last().price, 0.001)
        assertEquals(2054.0, sameMin.last().vwap, 0.001)

        // Newer minute within TW session: appends live point at 12:16
        val nextMin = syncIntradayPointsWithLiveQuote(
            points = base,
            livePrice = 2050.0,
            officialAvgPrice = 2054.0,
            liveTimeLabel = "12:16:05",
            isTwMarket = true
        )
        assertEquals(3, nextMin.size)
        assertEquals("12:16", nextMin.last().timeLabel)
        assertEquals(2050.0, nextMin.last().price, 0.001)
        assertEquals(2054.0, nextMin.last().vwap, 0.001)

        // After-hours timestamp (14:30) does not append past 13:30 session end
        val afterClose = syncIntradayPointsWithLiveQuote(
            points = base,
            livePrice = 2045.0,
            officialAvgPrice = 2054.0,
            liveTimeLabel = "14:30:00",
            isTwMarket = true
        )
        assertEquals(2, afterClose.size)
        assertEquals(2045.0, afterClose.last().price, 0.001)
        assertEquals(2054.0, afterClose.last().vwap, 0.001)

        // Strictly older quote timestamp (09:41 -> 56.1) must NOT overwrite a newer chart bar (09:48 -> 56.2)
        val freshChart = listOf(
            IntradayPoint(1798074000L, "09:41", 56.1, 56.3, 1.0),
            IntradayPoint(1798074420L, "09:48", 56.2, 56.3, 1.0)
        )
        val preserved = syncIntradayPointsWithLiveQuote(
            points = freshChart,
            livePrice = 56.1,
            officialAvgPrice = 56.3,
            liveTimeLabel = "09:41:00",
            isTwMarket = true
        )
        assertEquals(2, preserved.size)
        assertEquals("09:48", preserved.last().timeLabel)
        assertEquals(56.2, preserved.last().price, 0.001)

        // Fresher trade in detail (09:48 -> 56.2) wins over stale quote (09:41 -> 56.1)
        val detail = StockDetail(
            symbol = "6261.TWO",
            isTwMarket = true,
            intradayPoints = freshChart,
            recentTrades = listOf(TradeTick("09:48", 56.2, 1.0, isLots = true)),
            latestPrice = 56.2,
            latestPriceTime = "09:48",
            lastUpdated = "09:48:15",
            isLoading = false
        )
        val staleQuote = StockQuote(
            currentPrice = 56.1,
            change = -0.1,
            percentChange = -0.18,
            dayHigh = 57.0,
            dayLow = 56.0,
            afterHoursPrice = null,
            afterHoursChange = null,
            afterHoursPercentChange = null,
            lastUpdated = "09:41:00",
            chartPoints = emptyList(),
            chartTimestamps = emptyList(),
            chartVolumes = emptyList(),
            previousClose = 56.2f,
            backtestProbability = 0.5f,
            backtestReturn = 0f
        )
        val (freshestPrice, freshestTime) = resolveFreshestLivePriceAndTime(detail, staleQuote)
        assertEquals(56.2, freshestPrice!!, 0.001)
        assertEquals("09:48", freshestTime)
    }

    @Test
    fun parseUsStockNewsRss_extractsItemsGuidsAndSummaries() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0">
              <channel>
                <item>
                  <guid isPermaLink="false">uuid-nvda-1</guid>
                  <title>Nvidia AI Chip Demand Surges Into 2027</title>
                  <link>https://finance.yahoo.com/news/nvidia-ai-chip-demand.html</link>
                  <pubDate>Mon, 14 Dec 2026 06:26:40 +0000</pubDate>
                  <description>Nomura expects AI chip supply to grow 52% next year.</description>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val entries = repository.parseUsStockNewsRssEntries(xml)
        assertEquals(1, entries.size)
        assertEquals("uuid-nvda-1", entries[0].guid)
        assertEquals("Nvidia AI Chip Demand Surges Into 2027", entries[0].item.title)
        assertEquals("Nomura expects AI chip supply to grow 52% next year.", entries[0].item.summary)
        assertEquals("Yahoo Finance", entries[0].item.source)
        assertEquals("2026/12/14 14:26", entries[0].item.publishedAt)

        val flat = repository.parseUsStockNewsRss(xml)
        assertEquals(1, flat.size)
        assertEquals(entries[0].item, flat[0])
    }

    @Test
    fun parseYahooSearchNews_prioritizesTargetTickerAndMergesRssSummary() {
        val json = """
            {
              "news": [
                {
                  "uuid": "uuid-other",
                  "title": "Broad Market Update",
                  "publisher": "Reuters",
                  "link": "https://finance.yahoo.com/news/broad-market.html",
                  "providerPublishTime": 1797229500,
                  "relatedTickers": ["SPY"]
                },
                {
                  "uuid": "uuid-nvda-1",
                  "title": "Nvidia AI Chip Demand Surges",
                  "publisher": "Stocktwits",
                  "link": "https://finance.yahoo.com/markets/stocks/articles/nvda-1.html",
                  "providerPublishTime": 1797229600,
                  "relatedTickers": ["NVDA", "AAPL"]
                }
              ]
            }
        """.trimIndent()

        val items = repository.parseYahooSearchNews(
            jsonStr = json,
            symbol = "NVDA",
            rssSummaryByGuid = mapOf("uuid-nvda-1" to "Merged RSS summary for NVDA.")
        )
        assertEquals(2, items.size)
        assertEquals("Nvidia AI Chip Demand Surges", items[0].title)
        assertEquals("Stocktwits", items[0].source)
        assertEquals("Merged RSS summary for NVDA.", items[0].summary)
        assertEquals("2026/12/14 14:26", items[0].publishedAt)
        assertEquals("Broad Market Update", items[1].title)
    }

    @Test
    fun parseYahooNewsArticleHtml_extractsUsYahooFinanceArticleAndSkipsPromoAndRelated() {
        val html = """
            <html>
            <head>
              <script type="application/ld+json">
                {
                  "@type": "NewsArticle",
                  "headline": "Nvidia Valuation Hits 13-Year Low",
                  "author": {"name": "Stocktwits"},
                  "datePublished": "2026-12-14T06:26:40.000Z"
                }
              </script>
            </head>
            <body>
              <article>
                <p class="text neo-mb-6">The above button links to Coinbase. Yahoo Finance is not a broker-dealer.</p>
                <p class="text text-block paragraph">First real paragraph about Nvidia earnings growth.</p>
                <p class="text text-block paragraph">See what 10M+ investors are talking about.</p>
                <p class="text text-block paragraph">Second real paragraph about AI infrastructure demand.</p>
                <p class="text text-block paragraph">Related:</p>
                <p class="text text-block paragraph">Unrelated headline that should be excluded.</p>
              </article>
            </body>
            </html>
        """.trimIndent()

        val parsed = repository.parseYahooNewsArticleHtml(
            html = html,
            fallbackTitle = "Fallback",
            fallbackTime = "",
            fallbackSummary = "",
            url = "https://finance.yahoo.com/markets/stocks/articles/nvda.html"
        )
        assertEquals("Nvidia Valuation Hits 13-Year Low", parsed.title)
        assertEquals("Stocktwits", parsed.source)
        assertEquals("2026/12/14 14:26", parsed.publishedAt)
        assertEquals(2, parsed.paragraphs.size)
        assertEquals("First real paragraph about Nvidia earnings growth.", parsed.paragraphs[0])
        assertEquals("Second real paragraph about AI infrastructure demand.", parsed.paragraphs[1])
        assertNull(parsed.errorMessage)
    }

    @Test
    fun parseYahooAnalysisHtml_extractsRecommendationTrendTargetsAndRatings() {
        val innerJson = """
            {"quoteSummary":{"result":[{"recommendationTrend":{"trend":[{"period":"0m","strongBuy":11,"buy":40,"hold":12,"sell":2,"strongSell":0},{"period":"-1m","strongBuy":10,"buy":39,"hold":12,"sell":2,"strongSell":0},{"period":"-2m","strongBuy":9,"buy":45,"hold":3,"sell":1,"strongSell":0}]},"financialData":{"currentPrice":{"raw":127.53},"targetLowPrice":{"raw":135.0},"targetMeanPrice":{"raw":233.16},"targetMedianPrice":{"raw":230.0},"targetHighPrice":{"raw":350.0},"numberOfAnalystOpinions":{"raw":58},"recommendationMean":{"raw":1.66},"recommendationKey":"buy"},"upgradeDowngradeHistory":{"history":[{"epochGradeDate":1794507445,"firm":"Melius Research","toGrade":"Hold","fromGrade":"Buy","action":"down","priceTargetAction":"Lowers","currentPriceTarget":185.0,"priorPriceTarget":315.0},{"epochGradeDate":1794507187,"firm":"DA Davidson","toGrade":"Buy","fromGrade":"","action":"init","priceTargetAction":"Announces","currentPriceTarget":200.0,"priorPriceTarget":0.0}]}}]}}
        """.trimIndent().replace("\\", "\\\\").replace("\"", "\\\"")

        val html = """
            <html><body>
            <script type="application/json" data-sveltekit-fetched data-url="https://query1.finance.yahoo.com/v10/finance/quoteSummary/NVDA?modules=financialData%2CrecommendationTrend%2CupgradeDowngradeHistory">
              {"status":200,"body":"$innerJson"}
            </script>
            </body></html>
        """.trimIndent()

        val result = repository.parseYahooAnalysisHtml(html, "NVDA")
        assertTrue(result.hasAnyData)
        assertNull(result.errorMessage)

        // Chronological order: -2m, -1m, 0m
        assertEquals(3, result.trendPeriods.size)
        assertEquals("-2m", result.trendPeriods[0].period)
        assertEquals("0m", result.trendPeriods[2].period)
        assertEquals(11, result.trendPeriods[2].strongBuy)
        assertEquals(40, result.trendPeriods[2].buy)
        assertEquals(65, result.trendPeriods[2].total)

        // Target prices
        val targets = result.targetSummary!!
        assertEquals(127.53, targets.currentPrice!!, 0.001)
        assertEquals(135.0, targets.targetLow!!, 0.001)
        assertEquals(233.16, targets.targetMean!!, 0.001)
        assertEquals(350.0, targets.targetHigh!!, 0.001)
        assertEquals(58, targets.numberOfAnalysts)
        assertEquals("buy", targets.recommendationKey)

        // Recent rating events (newest first)
        assertEquals(2, result.recentRatings.size)
        assertEquals("Melius Research", result.recentRatings[0].firm)
        assertEquals("down", result.recentRatings[0].action)
        assertEquals("Buy", result.recentRatings[0].fromGrade)
        assertEquals("Hold", result.recentRatings[0].toGrade)
        assertEquals(315.0, result.recentRatings[0].priorPriceTarget!!, 0.001)
        assertEquals(185.0, result.recentRatings[0].currentPriceTarget!!, 0.001)
        assertEquals("init", result.recentRatings[1].action)
        assertNull(result.recentRatings[1].priorPriceTarget)
        assertEquals(200.0, result.recentRatings[1].currentPriceTarget!!, 0.001)
    }

    @Test
    fun computeSupportResistanceSummary_detectsRangeBoundZonesAndOrdering() {
        // Construct a 150-day oscillating series between floor ~100 and ceiling ~120,
        // with heavier volume near 100 and 120, ending right in the middle at 110.
        val points = (0 until 150).map { i ->
            val phase = i % 20
            val close = when {
                phase <= 10 -> 100.0 + phase * 2.0      // 100 -> 120
                else -> 120.0 - (phase - 10) * 2.0      // 120 -> 100
            }
            val vol = if (close <= 103.0 || close >= 117.0) 5000.0 else 1500.0
            TechnicalPoint(
                date = "2026-01-${(i % 28) + 1}",
                close = close,
                ma5 = null,
                ma20 = null,
                volume = vol,
                rsi14 = null,
                isUp = phase in 1..10,
                open = close - 0.5,
                high = close + 1.0,
                low = close - 1.0
            )
        } + TechnicalPoint(
            date = "2026-12-14",
            close = 110.0,
            ma5 = 110.0,
            ma20 = 110.0,
            volume = 2000.0,
            rsi14 = 50.0,
            isUp = true,
            open = 109.5,
            high = 110.5,
            low = 109.0
        )

        val summary = computeSupportResistanceSummary(points)!!
        assertEquals(110.0, summary.currentPrice, 0.001)

        listOf(summary.shortTerm, summary.mediumTerm, summary.longTerm).forEach { horizon ->
            assertTrue("Expected at least 1 resistance for ${horizon.timeframe}", horizon.resistances.isNotEmpty())
            assertTrue("Expected at least 1 support for ${horizon.timeframe}", horizon.supports.isNotEmpty())
            assertTrue(horizon.resistances.first().center > 110.0)
            assertTrue(horizon.supports.first().center < 110.0)
            if (horizon.resistances.size == 2) {
                assertTrue(horizon.resistances[1].center > horizon.resistances[0].center)
            }
            if (horizon.supports.size == 2) {
                assertTrue(horizon.supports[1].center < horizon.supports[0].center)
            }
        }

        // Medium term should accurately identify the ~120 ceiling and ~100 floor with strong confluence
        val medR1 = summary.mediumTerm.resistances.first()
        val medS1 = summary.mediumTerm.supports.first()
        assertTrue("Expected medium R1 near 120, got ${medR1.center}", medR1.center in 115.0..124.0)
        assertTrue("Expected medium S1 near 100, got ${medS1.center}", medS1.center in 96.0..105.0)
        assertTrue("Expected strong or medium ceiling zone", medR1.strength != SrStrength.WEAK)
        assertTrue("Expected strong or medium floor zone", medS1.strength != SrStrength.WEAK)
    }

    @Test
    fun computeSupportResistanceSummary_breakoutUsesFibonacciFallbackAndLivePrice() {
        // 80-day series trading between 90 and 100, then live price rockets to 125 (far above all history)
        val points = (0 until 80).map { i ->
            val close = 95.0 + (if (i % 6 < 3) 3.0 else -3.0)
            TechnicalPoint(
                date = "2026-06-${(i % 28) + 1}",
                close = close,
                ma5 = null,
                ma20 = null,
                volume = 2000.0,
                rsi14 = null,
                isUp = i % 2 == 0,
                open = close - 0.4,
                high = close + 1.5,
                low = close - 1.5
            )
        }

        val summary = computeSupportResistanceSummary(points, livePrice = 125.0)!!
        assertEquals(125.0, summary.currentPrice, 0.001)

        // Breakout above all history -> projected Fibonacci resistances above 125 (WEAK) + real supports below 125
        val shortH = summary.shortTerm
        assertEquals(2, shortH.resistances.size)
        assertTrue(shortH.resistances.all { it.center > 125.0 && it.strength == SrStrength.WEAK })
        assertTrue(shortH.resistances.any { r -> r.reasons.any { it.contains("費波") || it.contains("ATR") } })
        assertTrue(shortH.supports.isNotEmpty())
        assertTrue(shortH.supports.first().center < 125.0)
    }

    @Test
    fun mapPricesToMetricAxis_alignsPricesChronologicallyAndFindsNearestPriorPrice() {
        val metrics = listOf(
            FundamentalMetricPoint(label = "25Q1", periodDate = "2025-03-31", value = 10.0),
            FundamentalMetricPoint(label = "25Q2", periodDate = "2025-06-30", value = 12.0),
            FundamentalMetricPoint(label = "25Q3", periodDate = "2025-09-30", value = 14.0)
        )
        fun tp(date: String, close: Double) = TechnicalPoint(
            date = date, close = close, ma5 = null, ma20 = null, volume = 1000.0, rsi14 = null, isUp = true
        )
        val prices = listOf(
            tp("2025-01-15", 90.0),  // before window -> excluded
            tp("2025-03-31", 100.0), // exact Q1 -> xFrac = 0.0
            tp("2025-05-15", 110.0), // roughly halfway Q1..Q2 -> xFrac ~ 0.25
            tp("2025-06-27", 118.0), // Friday before Monday Q2 end
            tp("2025-06-30", 120.0), // exact Q2 -> xFrac = 0.5
            tp("2025-09-29", 138.0), // day before Q3 end
            tp("2025-11-01", 150.0)  // after window -> excluded
        )

        val mapped = mapPricesToMetricAxis(metrics, prices)
        assertEquals(5, mapped.size)
        assertEquals(0.0f, mapped.first().xFrac, 0.001f)
        assertEquals(100.0, mapped.first().price, 0.001)
        assertTrue("Mid-quarter point should sit near 0.25", mapped[1].xFrac in 0.20f..0.30f)
        assertEquals(0.5f, mapped[3].xFrac, 0.001f)
        assertTrue("2025-09-29 should sit right near 1.0", mapped.last().xFrac > 0.98f)

        // Nearest price on or before target date (weekend/holiday fallback)
        assertEquals(138.0, findNearestPriceOnOrBefore("2025-09-30", prices)!!, 0.001)
        assertEquals(120.0, findNearestPriceOnOrBefore("2025-06-30", prices)!!, 0.001)
        assertNull(findNearestPriceOnOrBefore("2020-01-01", prices))
    }

    @Test
    fun buildLatestYearMonthlyPriceSeries_selectsLatestYearAndComputesMonthEnds() {
        val revenues = listOf(
            MonthlyRevenuePoint(year = 2024, month = 12, revenue = 100.0),
            MonthlyRevenuePoint(year = 2025, month = 1, revenue = 110.0),
            MonthlyRevenuePoint(year = 2025, month = 6, revenue = 130.0)
        )
        fun tp(date: String, close: Double) = TechnicalPoint(
            date = date, close = close, ma5 = null, ma20 = null, volume = 1000.0, rsi14 = null, isUp = true
        )
        val prices = listOf(
            tp("2024-12-31", 500.0),
            tp("2025-01-02", 510.0),
            tp("2025-01-24", 525.0),
            tp("2025-06-15", 580.0),
            tp("2025-06-30", 600.0),
            tp("2025-12-31", 650.0)
        )

        val series = buildLatestYearMonthlyPriceSeries(revenues, prices)
        assertNotNull(series)
        assertEquals(2025, series!!.year)
        assertEquals(5, series.points.size)
        assertTrue(series.points.first().xFrac < 0.02f)
        assertEquals(1.0f, series.points.last().xFrac, 0.001f)
        assertEquals(525.0, series.monthEndPrices[1]!!, 0.001)
        assertEquals(600.0, series.monthEndPrices[6]!!, 0.001)
        assertEquals(650.0, series.monthEndPrices[12]!!, 0.001)
        assertNull(series.monthEndPrices[3])
    }

    @Test
    fun nearestAcrossHorizons_picksClosestLevelAndTagsHorizon() {
        fun zone(code: String, isRes: Boolean, center: Double, cur: Double) = SupportResistanceZone(
            code = code,
            isResistance = isRes,
            center = center,
            low = center - 1.0,
            high = center + 1.0,
            distancePct = ((center - cur) / cur) * 100.0,
            strength = SrStrength.MEDIUM,
            score = 5.0,
            touches = 2,
            reasons = listOf("波段轉折")
        )

        val cur = 100.0
        val summary = SupportResistanceSummary(
            currentPrice = cur,
            shortTerm = SupportResistanceHorizon(
                timeframe = SrTimeframe.SHORT,
                currentPrice = cur,
                atr14 = 2.0,
                resistances = listOf(zone("R1", true, 108.0, cur)),
                supports = listOf(zone("S1", false, 94.0, cur))
            ),
            mediumTerm = SupportResistanceHorizon(
                timeframe = SrTimeframe.MEDIUM,
                currentPrice = cur,
                atr14 = 2.0,
                resistances = listOf(zone("R1", true, 106.0, cur)),
                supports = listOf(zone("S1", false, 98.0, cur)) // closer support than short (94)
            ),
            longTerm = SupportResistanceHorizon(
                timeframe = SrTimeframe.LONG,
                currentPrice = cur,
                atr14 = 2.0,
                resistances = listOf(zone("R1", true, 103.0, cur)), // closer resistance than short & medium
                supports = listOf(zone("S1", false, 90.0, cur))
            )
        )

        val nearestSup = summary.nearestSupportAcrossHorizons()!!
        assertEquals(98.0, nearestSup.zone.center, 0.001)
        assertEquals(SrTimeframe.MEDIUM, nearestSup.timeframe)
        assertEquals("中", nearestSup.shortTag)

        val nearestRes = summary.nearestResistanceAcrossHorizons()!!
        assertEquals(103.0, nearestRes.zone.center, 0.001)
        assertEquals(SrTimeframe.LONG, nearestRes.timeframe)
        assertEquals("長", nearestRes.shortTag)

        // Tie-breaking: when short and medium have the same level, prefer 短
        val tieSummary = summary.copy(
            shortTerm = summary.shortTerm.copy(supports = listOf(zone("S1", false, 98.0, cur)))
        )
        val tieSup = tieSummary.nearestSupportAcrossHorizons()!!
        assertEquals(SrTimeframe.SHORT, tieSup.timeframe)
        assertEquals("短", tieSup.shortTag)
    }

    @Test
    fun parseUsIndexChart_parsesPriceChangeSparklineAndStoredIndexSelection() {
        val json = """
            {
              "chart": {
                "result": [
                  {
                    "meta": {
                      "symbol": "^GSPC",
                      "regularMarketPrice": 6050.5,
                      "chartPreviousClose": 6000.0,
                      "regularMarketDayHigh": 6062.25,
                      "regularMarketDayLow": 5995.1,
                      "regularMarketTime": 1797260400
                    },
                    "timestamp": [1797256800, 1797258600, 1797260400],
                    "indicators": {
                      "quote": [
                        {
                          "close": [6010.0, 6032.5, 6050.5],
                          "high": [6015.0, 6040.0, 6062.25],
                          "low": [5995.1, 6020.0, 6030.0],
                          "volume": [1000000, 1200000, 1500000]
                        }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val quote = repository.parseUsIndexChart(json, UsMarketIndex.SP500)
        assertNotNull(quote)
        assertEquals("標普 500", quote!!.companyName)
        assertEquals(6050.5, quote.currentPrice, 0.001)
        assertEquals(50.5, quote.change, 0.001)
        assertEquals(0.84, quote.percentChange, 0.01)
        assertEquals(6062.25, quote.dayHigh!!, 0.001)
        assertEquals(5995.1, quote.dayLow!!, 0.001)
        assertEquals(3, quote.chartPoints.size)
        assertEquals(6000f, quote.previousClose, 0.01f)

        // Custom stored selection preserves canonical enum order & handles empty/invalid fallback
        assertEquals(UsMarketIndex.entries, UsMarketIndex.parseStoredList(""))
        assertEquals(
            listOf(UsMarketIndex.NASDAQ, UsMarketIndex.SOX),
            UsMarketIndex.parseStoredList("^SOX,^IXIC,INVALID")
        )
    }

    @Test
    fun twMarketIndex_parsesTpexMisQuoteAndStoredSelection() {
        val otcMisJson = """
            {"msgArray":[{"c":"o00","n":"櫃買指數","o":"291.55","h":"294.94","l":"286.63","y":"290.70","z":"286.98","t":"13:33:00","tlong":"1797226380000"}]}
        """.trimIndent()
        val parsed = repository.parseTaiexMisJson(otcMisJson)
        assertNotNull(parsed)
        assertEquals(286.98, parsed!!.price, 0.001)
        assertEquals(290.70, parsed.prevClose, 0.001)
        assertEquals(-3.72, parsed.change, 0.01)
        assertEquals(294.94, parsed.high!!, 0.001)
        assertEquals(286.63, parsed.low!!, 0.001)

        assertEquals(TwMarketIndex.defaultEnabled, TwMarketIndex.parseStoredList(""))
        assertEquals(
            listOf(TwMarketIndex.TPEX),
            TwMarketIndex.parseStoredList("^TWOII")
        )
        assertEquals(
            listOf(TwMarketIndex.TAIEX, TwMarketIndex.TPEX),
            TwMarketIndex.parseStoredList("otc_o00.tw,^TWII")
        )
    }

    @Test
    fun parseTwSectorsMisJson_parsesSectorsComputesPctAndSortsDescending() {
        val json = """
            {
              "msgArray": [
                {"c": "t01", "n": "水泥類指數", "y": "100.00", "o": "99.50", "z": "98.50", "t": "13:30:00"},
                {"c": "t24", "n": "半導體類指數", "y": "500.00", "o": "510.00", "z": "515.00", "t": "13:33:00"},
                {"c": "t15", "n": "航運類指數", "y": "200.00", "o": "202.00", "z": "-", "t": "09:05:00"},
                {"c": "t99", "n": "無效資料", "y": "0", "o": "-", "z": "-"}
              ]
            }
        """.trimIndent()

        val result = repository.parseTwSectorsMisJson(json)
        assertTrue(result.isTwMarket)
        assertNull(result.errorMessage)
        assertEquals("13:33:00", result.lastUpdated)
        assertEquals(3, result.sectors.size)

        // Sorted descending by percentChange: 半導體 (+3.0%) > 航運 (+1.0%, falls back to open) > 水泥 (-1.5%)
        assertEquals("半導體", result.sectors[0].name)
        assertEquals("T24", result.sectors[0].code)
        assertEquals(3.0, result.sectors[0].percentChange, 0.001)

        assertEquals("航運", result.sectors[1].name)
        assertEquals(202.0, result.sectors[1].price, 0.001)
        assertEquals(1.0, result.sectors[1].percentChange, 0.001)

        assertEquals("水泥", result.sectors[2].name)
        assertEquals(-1.5, result.sectors[2].percentChange, 0.001)
    }

    @Test
    fun filterIntradaySrLevels_respectsOffNearFivePercentAndAllModes() {
        fun level(isRes: Boolean, center: Double) = NearestSrLevel(
            timeframe = SrTimeframe.SHORT,
            zone = SupportResistanceZone(
                code = if (isRes) "R1" else "S1",
                isResistance = isRes,
                center = center,
                low = center - 0.5,
                high = center + 0.5,
                distancePct = ((center - 100.0) / 100.0) * 100.0,
                strength = SrStrength.MEDIUM,
                score = 5.0,
                touches = 2,
                reasons = listOf("波段轉折")
            )
        )

        val closeRes = level(isRes = true, center = 102.5)  // +2.5% (within ±5%)
        val farSup = level(isRes = false, center = 92.0)    // -8.0% (beyond ±5%)

        val off = filterIntradaySrLevels(farSup, closeRes, anchorPrice = 100.0, mode = IntradaySrDisplayMode.OFF)
        assertNull(off.support)
        assertNull(off.resistance)
        assertFalse(off.hiddenSupportFar)
        assertFalse(off.hiddenResistanceFar)

        val near = filterIntradaySrLevels(farSup, closeRes, anchorPrice = 100.0, mode = IntradaySrDisplayMode.NEAR)
        assertNull(near.support)
        assertNotNull(near.resistance)
        assertTrue(near.hiddenSupportFar)
        assertFalse(near.hiddenResistanceFar)

        val all = filterIntradaySrLevels(farSup, closeRes, anchorPrice = 100.0, mode = IntradaySrDisplayMode.ALL)
        assertNotNull(all.support)
        assertNotNull(all.resistance)
        assertFalse(all.hiddenSupportFar)
        assertFalse(all.hiddenResistanceFar)

        assertEquals(IntradaySrDisplayMode.NEAR, IntradaySrDisplayMode.fromCode("unknown"))
        assertEquals(IntradaySrDisplayMode.OFF, IntradaySrDisplayMode.fromCode("off"))
        assertEquals(IntradaySrDisplayMode.ALL, IntradaySrDisplayMode.fromCode("all"))
    }

    @Test
    fun parseIntradayChart_usPrePostTagsSessionsPrefersRegularOpenAndResolvesOvernight() {
        // Mon 2026-12-14 EST (gmtoffset = -18000):
        // pre: 04:00..09:30 ET (1797238800..1797258600)
        // regular: 09:30..16:00 ET (1797258600..1797282000)
        // post: 16:00..20:00 ET (1797282000..1797296400)
        // Bars at 07:30 ET (pre), 10:00 ET (regular), 17:30 ET (post)
        val json = """
            {
              "chart": {
                "result": [{
                  "meta": {
                    "symbol": "NVDA",
                    "gmtoffset": -18000,
                    "chartPreviousClose": 130.0,
                    "regularMarketPrice": 135.0,
                    "regularMarketDayHigh": 136.5,
                    "regularMarketDayLow": 132.0,
                    "regularMarketVolume": 50000000,
                    "fulldayPrice": 137.25,
                    "currentTradingPeriod": {
                      "pre": {"start": 1797238800, "end": 1797258600, "gmtoffset": -18000},
                      "regular": {"start": 1797258600, "end": 1797282000, "gmtoffset": -18000},
                      "post": {"start": 1797282000, "end": 1797296400, "gmtoffset": -18000}
                    }
                  },
                  "timestamp": [1797251400, 1797260400, 1797287400],
                  "indicators": {
                    "quote": [{
                      "open": [131.0, 133.5, 135.2],
                      "high": [131.5, 135.5, 136.0],
                      "low": [130.5, 133.0, 135.0],
                      "close": [131.2, 135.0, 135.8],
                      "volume": [12000, 800000, 45000]
                    }]
                  }
                }]
              }
            }
        """.trimIndent()

        // Mon 2026-12-14 21:30 ET = 1797301800 (Blue Ocean overnight)
        val parsed = repository.parseIntradayChart(
            jsonStr = json,
            isTwMarket = false,
            nowEpochSec = 1797301800L
        )
        assertEquals(listOf(IntradaySession.PRE_MARKET, IntradaySession.REGULAR, IntradaySession.POST_MARKET), parsed.sessions)
        assertEquals(133.5, parsed.openPrice!!, 0.001) // prefers first REGULAR bar open over pre-market open
        assertEquals(135.0, parsed.regularClosePrice!!, 0.001)

        val ext = parsed.extendedQuote
        assertNotNull(ext)
        assertEquals(UsExtendedSession.OVERNIGHT, ext!!.session)
        assertEquals("夜盤", ext.session.label)
        assertEquals(137.25, ext.price, 0.001)
        assertEquals(2.25, ext.change, 0.001)
        assertEquals((2.25 / 135.0) * 100.0, ext.percentChange, 0.001)

        // Regular session (11:00 ET = 1797264000) -> no extended badge
        val duringRegular = repository.parseIntradayChart(
            jsonStr = json,
            isTwMarket = false,
            nowEpochSec = 1797264000L
        )
        assertNull(duringRegular.extendedQuote)

        // Pre-market (07:30 ET = 1797251400) -> PRE_MARKET ("盤前")
        val duringPre = repository.parseIntradayChart(
            jsonStr = json,
            isTwMarket = false,
            nowEpochSec = 1797251400L
        )
        val preExt = duringPre.extendedQuote
        assertNotNull(preExt)
        assertEquals(UsExtendedSession.PRE_MARKET, preExt!!.session)
        assertEquals("盤前", preExt.session.label)

        // Post-market (17:30 ET = 1797287400) -> POST_MARKET ("盤後")
        val duringPost = repository.parseIntradayChart(
            jsonStr = json,
            isTwMarket = false,
            nowEpochSec = 1797287400L
        )
        val postExt = duringPost.extendedQuote
        assertNotNull(postExt)
        assertEquals(UsExtendedSession.POST_MARKET, postExt!!.session)
        assertEquals("盤後", postExt.session.label)

        // Weekend (Sat 2026-12-19 12:00 ET = 1797699600) with fulldayPrice == lastPostBarPrice -> POST_MARKET ("盤後")
        val weekendJson = json.replace("\"fulldayPrice\": 137.25", "\"fulldayPrice\": 135.8")
        val weekend = repository.parseIntradayChart(
            jsonStr = weekendJson,
            isTwMarket = false,
            nowEpochSec = 1797699600L
        )
        val wkExt = weekend.extendedQuote
        assertNotNull(wkExt)
        assertEquals(UsExtendedSession.POST_MARKET, wkExt!!.session)
        assertEquals(135.8, wkExt.price, 0.001)

        // Direct overnight window checks
        assertTrue(repository.isUsOvernightWindow(1797301800L, -18000L))  // Mon 21:30 ET
        assertFalse(repository.isUsOvernightWindow(1797264000L, -18000L)) // Mon 11:00 ET
        assertFalse(repository.isUsOvernightWindow(1797699600L, -18000L)) // Sat 12:00 ET
    }

    @Test
    fun parseRobinhood24x5Historicals_mergesOvernightAfterPostAndBeforePre() {
        // Exact UTC ISO parsing checks (including leap day)
        assertEquals(1709164800L, repository.parseIsoUtcToEpochSec("2024-02-29T00:00:00Z"))
        assertEquals(1797296400L, repository.parseIsoUtcToEpochSec("2026-12-15T01:00:00Z")) // 20:00 ET

        assertTrue(repository.isUsEquityForOvernight("NVDA"))
        assertTrue(repository.isUsEquityForOvernight("BRK-B"))
        assertFalse(repository.isUsEquityForOvernight("2330.TW"))
        assertFalse(repository.isUsEquityForOvernight("^GSPC"))
        assertFalse(repository.isUsEquityForOvernight("ES=F"))
        assertFalse(repository.isUsEquityForOvernight("BTC-USD"))

        // Robinhood JSON with previous night overnight (before 04:00 ET = 09:00 UTC),
        // pre/reg/post bars, and tonight's live overnight (after 20:00 ET = 2026-12-15T01:00:00Z)
        val rhJson = """
            {
              "symbol": "NVDA",
              "open_time": "2026-12-15T01:00:00Z",
              "historicals": [
                {"begins_at":"2026-12-14T02:00:00Z","open_price":"129.0","close_price":"129.5","high_price":"129.8","low_price":"128.9","volume":5000,"session":"overnight","interpolated":false},
                {"begins_at":"2026-12-14T12:30:00Z","open_price":"131.0","close_price":"131.2","high_price":"131.5","low_price":"130.5","volume":12000,"session":"pre","interpolated":false},
                {"begins_at":"2026-12-15T01:00:00Z","open_price":"135.8","close_price":"136.4","high_price":"136.6","low_price":"135.7","volume":9200,"session":"overnight","interpolated":false},
                {"begins_at":"2026-12-15T01:05:00Z","open_price":"136.4","close_price":"137.0","high_price":"137.2","low_price":"136.3","volume":8100,"session":"overnight","interpolated":false}
              ]
            }
        """.trimIndent()

        val parsedRh = repository.parseRobinhood24x5Historicals(rhJson)
        assertEquals(1797296400L, parsedRh.openTimeSec)
        assertEquals(4, parsedRh.bars.size)

        val yahooPeriods = StockRepository.UsTradingPeriods(
            preStart = 1797238800L,   // 04:00 ET (09:00 UTC)
            preEnd = 1797258600L,     // 09:30 ET
            regStart = 1797258600L,
            regEnd = 1797282000L,     // 16:00 ET
            postStart = 1797282000L,
            postEnd = 1797296400L,    // 20:00 ET (2026-12-15T01:00:00Z)
            tzOffsetSec = -18000L
        )
        val baseChart = StockRepository.ParsedIntradayChart(
            referencePrice = 130.0,
            regularClosePrice = 135.0,
            tzOffsetSec = -18000L,
            usPeriods = yahooPeriods,
            timestamps = listOf(1797251400L, 1797260400L, 1797287400L),
            prices = listOf(131.2, 135.0, 135.8),
            typicalPrices = listOf(131.1, 134.5, 135.6),
            volumes = listOf(12000.0, 800000.0, 45000.0),
            sessions = listOf(IntradaySession.PRE_MARKET, IntradaySession.REGULAR, IntradaySession.POST_MARKET),
            extendedQuote = StockRepository.ResolvedUsExtendedQuote(
                session = UsExtendedSession.OVERNIGHT,
                price = 137.25,
                change = 2.25,
                percentChange = (2.25 / 135.0) * 100.0,
                timeLabel = "20:08"
            )
        )

        // Active overnight after 20:00 ET -> appends tonight's 2 Robinhood bars + fresher live tip
        val (mergedAfter, ovAfter) = repository.mergeUsOvernightIntoParsedChart(
            base = baseChart,
            rh = parsedRh,
            nowEpochSec = 1797296880L // 20:08 ET (3 min after 20:05 bar)
        )
        assertEquals(2, ovAfter.size)
        assertEquals(6, mergedAfter.timestamps.size) // 3 yahoo + 2 rh + 1 live tip
        assertEquals(IntradaySession.OVERNIGHT, mergedAfter.sessions[3])
        assertEquals(IntradaySession.OVERNIGHT, mergedAfter.sessions[4])
        assertEquals(IntradaySession.OVERNIGHT, mergedAfter.sessions[5])
        assertEquals(137.25, mergedAfter.prices.last(), 0.001)

        // During daytime (only earlier overnight before 04:00 ET exists) -> prepends before pre-market
        val rhBeforeOnly = parsedRh.copy(bars = parsedRh.bars.take(2))
        val (mergedBefore, ovBefore) = repository.mergeUsOvernightIntoParsedChart(
            base = baseChart.copy(extendedQuote = null),
            rh = rhBeforeOnly,
            nowEpochSec = 1797260400L
        )
        assertEquals(1, ovBefore.size)
        assertEquals(4, mergedBefore.timestamps.size)
        assertEquals(IntradaySession.OVERNIGHT, mergedBefore.sessions.first())
        assertEquals(129.5, mergedBefore.prices.first(), 0.001)

        // Interpolated-only non-24h stock returns empty overnight list
        val fakeInterp = parsedRh.copy(
            bars = listOf(
                StockRepository.RobinhoodBar(1797296400L, 50.0, 50.0, 50.0, 50.0, 0.0, IntradaySession.OVERNIGHT, interpolated = true)
            )
        )
        assertTrue(repository.extractRelevantUsOvernightBars(fakeInterp, yahooPeriods, 1797287400L, 1797251400L).isEmpty())

        assertEquals(UsIntradaySessionMode.ALL, UsIntradaySessionMode.fromCode("unknown"))
        assertEquals(UsIntradaySessionMode.REGULAR, UsIntradaySessionMode.fromCode("regular"))
        assertEquals(UsIntradaySessionMode.OVERNIGHT, UsIntradaySessionMode.fromCode("overnight"))
    }

    @Test
    fun roundRobinQuoteScheduler_spreadsRequestsEvenlyAcross20sCycle() {
        assertEquals(20_000L, QUOTE_POLL_INTERVAL_MS)

        // Step spacing scales with watchlist size so all stocks finish within 20s, clamping at 500ms
        assertEquals(20_000L, computeSteadyRoundRobinStepMs(1))
        assertEquals(5_000L, computeSteadyRoundRobinStepMs(4))
        assertEquals(4_000L, computeSteadyRoundRobinStepMs(5))
        assertEquals(2_000L, computeSteadyRoundRobinStepMs(10))
        assertEquals(1_000L, computeSteadyRoundRobinStepMs(20))
        assertEquals(500L, computeSteadyRoundRobinStepMs(40))
        assertEquals(500L, computeSteadyRoundRobinStepMs(60))

        // Selection prioritizes unloaded symbols in watchlist order first
        val symbols = listOf("NVDA", "QCOM", "GOOG", "MU", "AAPL")
        assertNull(selectNextRoundRobinSymbol(emptyList(), emptyMap()))
        assertEquals("NVDA", selectNextRoundRobinSymbol(symbols, emptyMap()))
        assertEquals("QCOM", selectNextRoundRobinSymbol(symbols, mapOf("NVDA" to 100L)))

        // Newly added top symbol jumps ahead of already-fetched steady-state symbols
        val steadyFetched = mapOf(
            "NVDA" to 0L,
            "QCOM" to 950L,
            "GOOG" to 1_900L,
            "MU" to 2_850L,
            "AAPL" to 3_800L
        )
        assertEquals("TSLA", selectNextRoundRobinSymbol(listOf("TSLA") + symbols, steadyFetched))

        // Once all loaded, picks oldest fetched symbol in strict round-robin order
        assertEquals("NVDA", selectNextRoundRobinSymbol(symbols, steadyFetched))
        assertEquals("QCOM", selectNextRoundRobinSymbol(symbols, steadyFetched + ("NVDA" to 20_000L)))

        // Initial load: first stock immediate (0ms), subsequent unloaded stocks staggered by INITIAL_STOCK_STAGGER_MS
        assertEquals(
            0L,
            computeNextRoundRobinDelayMs(
                targetSymbol = "NVDA",
                symbolCount = 5,
                lastFetchedAtMs = emptyMap(),
                lastAnyFetchStartedAtMs = null,
                lastAnyFetchFinishedAtMs = null,
                nowMs = 0L
            )
        )
        assertEquals(
            INITIAL_STOCK_STAGGER_MS,
            computeNextRoundRobinDelayMs(
                targetSymbol = "QCOM",
                symbolCount = 5,
                lastFetchedAtMs = mapOf("NVDA" to 0L),
                lastAnyFetchStartedAtMs = 0L,
                lastAnyFetchFinishedAtMs = 600L,
                nowMs = 600L
            )
        )
        // Newly added stock after idle period fetches immediately
        assertEquals(
            0L,
            computeNextRoundRobinDelayMs(
                targetSymbol = "TSLA",
                symbolCount = 6,
                lastFetchedAtMs = steadyFetched,
                lastAnyFetchStartedAtMs = 3_800L,
                lastAnyFetchFinishedAtMs = 4_400L,
                nowMs = 10_000L
            )
        )

        // Steady state: start-time-based pacing absorbs 600ms network latency so full 5-stock cycle completes in 20s
        assertEquals(
            15_600L, // 20_000 - (4_400 - 0) -> starts NVDA at t=20_000ms
            computeNextRoundRobinDelayMs(
                targetSymbol = "NVDA",
                symbolCount = 5,
                lastFetchedAtMs = steadyFetched,
                lastAnyFetchStartedAtMs = 3_800L,
                lastAnyFetchFinishedAtMs = 4_400L,
                nowMs = 4_400L
            )
        )
        assertEquals(
            3_400L, // 4_000ms step from NVDA start (20_000) minus 600ms fetch time -> starts QCOM at t=24_000ms
            computeNextRoundRobinDelayMs(
                targetSymbol = "QCOM",
                symbolCount = 5,
                lastFetchedAtMs = steadyFetched + ("NVDA" to 20_000L),
                lastAnyFetchStartedAtMs = 20_000L,
                lastAnyFetchFinishedAtMs = 20_600L,
                nowMs = 20_600L
            )
        )
        // Slow request (> stepMs) still respects MIN_POST_FETCH_COOLDOWN_MS to avoid request bursts
        assertEquals(
            MIN_POST_FETCH_COOLDOWN_MS,
            computeNextRoundRobinDelayMs(
                targetSymbol = "QCOM",
                symbolCount = 5,
                lastFetchedAtMs = steadyFetched + ("NVDA" to 20_000L),
                lastAnyFetchStartedAtMs = 20_000L,
                lastAnyFetchFinishedAtMs = 24_500L,
                nowMs = 24_500L
            )
        )
    }

    @Test
    fun computeMonthlyAverageVolume_averagesLatest20PositiveDays() {
        val points = (1..25).map { day ->
            TechnicalPoint(
                date = "2026-11-${day.toString().padStart(2, '0')}",
                close = 100.0,
                ma5 = null,
                ma20 = null,
                volume = if (day <= 5) 99999.0 else 1000.0 * (day - 5), // last 20 days: 1000..20000 -> avg 10500
                rsi14 = null,
                isUp = true
            )
        } + TechnicalPoint(
            date = "2026-11-26",
            close = 100.0,
            ma5 = null,
            ma20 = null,
            volume = 0.0, // ignored zero volume bar
            rsi14 = null,
            isUp = true
        )
        assertEquals(10500L, computeMonthlyAverageVolume(points))
        assertNull(computeMonthlyAverageVolume(emptyList()))
    }

    @Test
    fun formatIntradayChangeParts_formatsPositiveNegativeAndFlatCorrectly() {
        assertEquals("+15.00" to "(+1.50%)", formatIntradayChangeParts(1015.0, 1000.0))
        assertEquals("-12.50" to "(-1.25%)", formatIntradayChangeParts(987.5, 1000.0))
        assertEquals("0.00" to "(0.00%)", formatIntradayChangeParts(1000.0, 1000.0))
    }

    @Test
    fun parseYahooFundamentals_marksNonCalendarFiscalYearAndAppendsInProgressYtd() {
        val json = """
            {
              "timeseries": {
                "result": [
                  {
                    "meta": { "type": ["annualDilutedNIAvailtoComStockholders"] },
                    "annualDilutedNIAvailtoComStockholders": [
                      { "asOfDate": "2025-01-31", "currencyCode": "USD", "reportedValue": { "raw": 72880000000 } },
                      { "asOfDate": "2026-01-31", "currencyCode": "USD", "reportedValue": { "raw": 120070000000 } }
                    ]
                  },
                  {
                    "meta": { "type": ["annualOrdinarySharesNumber"] },
                    "annualOrdinarySharesNumber": [
                      { "asOfDate": "2025-01-31", "reportedValue": { "raw": 24480000000 } },
                      { "asOfDate": "2026-01-31", "reportedValue": { "raw": 24300000000 } }
                    ]
                  },
                  {
                    "meta": { "type": ["quarterlyDilutedNIAvailtoComStockholders"] },
                    "quarterlyDilutedNIAvailtoComStockholders": [
                      { "asOfDate": "2026-01-31", "reportedValue": { "raw": 32000000000 } },
                      { "asOfDate": "2026-04-30", "reportedValue": { "raw": 35000000000 } },
                      { "asOfDate": "2026-07-31", "reportedValue": { "raw": 38000000000 } }
                    ]
                  },
                  {
                    "meta": { "type": ["quarterlyOrdinarySharesNumber"] },
                    "quarterlyOrdinarySharesNumber": [
                      { "asOfDate": "2026-01-31", "reportedValue": { "raw": 24300000000 } },
                      { "asOfDate": "2026-04-30", "reportedValue": { "raw": 24300000000 } },
                      { "asOfDate": "2026-07-31", "reportedValue": { "raw": 24300000000 } }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = repository.parseYahooFundamentals(json, isTwMarket = false)
        assertEquals(3, parsed.annualEpsSummaries.size)
        val fy2025 = parsed.annualEpsSummaries[0]
        val fy2026 = parsed.annualEpsSummaries[1]
        val fy2027Ytd = parsed.annualEpsSummaries[2]

        assertTrue(fy2025.isFiscalYear)
        assertEquals("FY2025 (25/01止)", formatAnnualEpsLabel(fy2025))

        assertTrue(fy2026.isFiscalYear)
        assertEquals("2026-01-31", fy2026.periodEndDate)
        assertEquals("FY2026 (26/01止)", formatAnnualEpsLabel(fy2026))
        assertEquals(120070000000.0 / 24300000000.0, fy2026.totalEps, 0.001)

        assertTrue(fy2027Ytd.isFiscalYear)
        assertEquals(2027, fy2027Ytd.year)
        assertEquals(2, fy2027Ytd.quarterCount)
        assertEquals("FY2027 (2季)", formatAnnualEpsLabel(fy2027Ytd))
        assertEquals((35000000000.0 + 38000000000.0) / 24300000000.0, fy2027Ytd.totalEps, 0.001)
    }

    @Test
    fun parseYahooAnalysisHtml_extractsQuarterlyConsensusEstimatesFor0qAndNext1q() {
        val rawQuoteSummary = """
            {
              "quoteSummary": {
                "result": [
                  {
                    "earningsTrend": {
                      "trend": [
                        {
                          "period": "0q",
                          "endDate": "2026-12-31",
                          "earningsEstimate": {
                            "avg": { "raw": 33.14 },
                            "low": { "raw": 31.20 },
                            "high": { "raw": 35.80 },
                            "numberOfAnalysts": { "raw": 21 },
                            "growth": { "raw": 0.42 }
                          },
                          "revenueEstimate": {
                            "avg": { "raw": 1710000000000 },
                            "low": { "raw": 1650000000000 },
                            "high": { "raw": 1780000000000 },
                            "numberOfAnalysts": { "raw": 26 },
                            "growth": { "raw": 0.636 }
                          }
                        },
                        {
                          "period": "+1q",
                          "endDate": "2027-03-31",
                          "earningsEstimate": {
                            "avg": { "raw": 33.80 },
                            "numberOfAnalysts": { "raw": 19 }
                          },
                          "revenueEstimate": {
                            "avg": { "raw": 1740000000000 },
                            "numberOfAnalysts": { "raw": 24 }
                          }
                        },
                        {
                          "period": "0y",
                          "endDate": "2026-12-31",
                          "earningsEstimate": { "avg": { "raw": 120.0 } }
                        }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = repository.parseYahooAnalysisHtml(rawQuoteSummary, "2330.TW")
        assertTrue(parsed.hasAnyData)
        assertEquals(2, parsed.quarterlyEstimates.size)

        val q0 = parsed.quarterlyEstimates[0]
        assertEquals("0q", q0.period)
        assertEquals("26Q4估", q0.label)
        assertEquals(33.14, q0.epsAvg!!, 0.001)
        assertEquals(31.20, q0.epsLow!!, 0.001)
        assertEquals(35.80, q0.epsHigh!!, 0.001)
        assertEquals(21, q0.epsAnalysts)
        assertEquals(42.0, q0.epsGrowthPct!!, 0.01)
        assertEquals(1_710_000_000_000.0, q0.revenueAvg!!, 1.0)
        assertEquals("1.71兆", formatRevenueValue(q0.revenueAvg, "TWD"))
        assertEquals(63.6, q0.revenueGrowthPct!!, 0.01)

        val q1 = parsed.quarterlyEstimates[1]
        assertEquals("+1q", q1.period)
        assertEquals("27Q1估", q1.label)
        assertEquals(33.80, q1.epsAvg!!, 0.001)
    }

    @Test
    fun mergeEstimatesAndBuildMetricPriceOverlay_scalesProportionallyAndExtendsToLivePrice() {
        val actuals = listOf(
            FundamentalMetricPoint(label = "25Q4", periodDate = "2025-12-31", value = 10.0),
            FundamentalMetricPoint(label = "26Q1", periodDate = "2026-03-31", value = 12.0),
            FundamentalMetricPoint(label = "26Q2", periodDate = "2026-06-30", value = 15.0)
        )
        val estimates = listOf(
            QuarterlyConsensusEstimate(
                period = "0q",
                endDate = "2026-09-30",
                label = "26Q3估",
                epsAvg = 18.0,
                epsLow = 16.5,
                epsHigh = 19.5,
                epsAnalysts = 22,
                epsGrowthPct = 35.0
            ),
            QuarterlyConsensusEstimate(
                period = "+1q",
                endDate = "2026-12-31",
                label = "26Q4估",
                epsAvg = 20.0,
                epsAnalysts = 20
            )
        )
        val merged = mergeEpsEstimates(actuals, estimates)
        assertEquals(5, merged.size)
        assertTrue(merged[3].isEstimate)
        assertEquals("26Q3估", merged[3].label)
        assertEquals(18.0, merged[3].value, 0.001)

        fun tp(date: String, close: Double) = TechnicalPoint(
            date = date, close = close, ma5 = null, ma20 = null, volume = 100.0, rsi14 = null, isUp = true
        )
        val histPrices = listOf(
            tp("2025-12-31", 100.0),
            tp("2026-03-31", 125.0),
            tp("2026-06-30", 145.0)
        )
        val withLive = appendLivePricePoint(histPrices, currentPrice = 160.0, todayDate = "2026-08-15")
        assertEquals(4, withLive.size)
        assertEquals("2026-08-15", withLive.last().date)
        assertEquals(160.0, withLive.last().close, 0.001)

        // With estimates covering 2026-09-30 & 2026-12-31, today's price lands between 26Q2 (idx 2) and 26Q3估 (idx 3)
        val overlayWithEst = buildMetricPriceOverlay(merged, withLive, useIndexedScale = true)
        assertTrue(overlayWithEst.isProportional)
        assertEquals(4.0, overlayWithEst.totalXSpan, 0.001)
        assertEquals(10.0, overlayWithEst.baseMetricValue!!, 0.001)
        assertEquals(100.0, overlayWithEst.basePrice!!, 0.001)
        assertEquals(160.0, overlayWithEst.latestPrice!!, 0.001)
        assertEquals(60.0, overlayWithEst.priceChangePct!!, 0.01)
        assertEquals(16.0, overlayWithEst.maxEquivValue!!, 0.01) // 10 * (160/100) = 16
        assertTrue(overlayWithEst.points.last().xFrac in 0.55f..0.70f)

        // Without estimates (e.g., Gross Margin), price extends past last actual bar to xFrac = 1.0
        val overlayNoEst = buildMetricPriceOverlay(actuals, withLive, useIndexedScale = false)
        assertFalse(overlayNoEst.isProportional)
        assertTrue(overlayNoEst.totalXSpan > 2.0)
        assertEquals(1.0f, overlayNoEst.points.last().xFrac, 0.001f)
    }

    @Test
    fun parseYahooSplitsAndSecCompanyFacts_derivesQ4AndSplitAdjustsEps() {
        val chartJson = """
            {
              "chart": {
                "result": [
                  {
                    "meta": { "gmtoffset": -14400 },
                    "events": {
                      "splits": {
                        "1718026200": { "date": 1718026200, "numerator": 10.0, "denominator": 1.0 }
                      }
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val splits = repository.parseYahooSplits(chartJson)
        assertEquals(1, splits.size)
        assertEquals("2024-06-10", splits[0].date)
        assertEquals(10.0, splits[0].ratio, 0.001)

        val tickersJson = """{"0":{"cik_str":1045810,"ticker":"NVDA","title":"NVIDIA CORP"}}"""
        val cikMap = repository.parseSecTickerCikMap(tickersJson)
        assertEquals("0001045810", cikMap["NVDA"])

        val secFacts = """
            {
              "facts": {
                "us-gaap": {
                  "Revenues": {
                    "units": {
                      "USD": [
                        {"start":"2023-01-30","end":"2023-04-30","val":7192000000,"form":"10-Q","filed":"2023-05-26"},
                        {"start":"2023-05-01","end":"2023-07-30","val":13507000000,"form":"10-Q","filed":"2023-08-28"},
                        {"start":"2023-07-31","end":"2023-10-29","val":18120000000,"form":"10-Q","filed":"2023-11-21"},
                        {"start":"2023-01-30","end":"2023-10-29","val":38819000000,"form":"10-Q","filed":"2023-11-21"},
                        {"start":"2023-01-30","end":"2024-01-28","val":60922000000,"form":"10-K","filed":"2024-02-21"}
                      ]
                    }
                  },
                  "GrossProfit": {
                    "units": {
                      "USD": [
                        {"start":"2023-01-30","end":"2023-04-30","val":4648000000,"form":"10-Q","filed":"2023-05-26"},
                        {"start":"2023-05-01","end":"2023-07-30","val":9462000000,"form":"10-Q","filed":"2023-08-28"},
                        {"start":"2023-07-31","end":"2023-10-29","val":13400000000,"form":"10-Q","filed":"2023-11-21"},
                        {"start":"2023-01-30","end":"2023-10-29","val":27510000000,"form":"10-Q","filed":"2023-11-21"},
                        {"start":"2023-01-30","end":"2024-01-28","val":44301000000,"form":"10-K","filed":"2024-02-21"}
                      ]
                    }
                  },
                  "EarningsPerShareDiluted": {
                    "units": {
                      "USD/shares": [
                        {"start":"2023-01-30","end":"2023-04-30","val":0.82,"form":"10-Q","filed":"2024-05-29"},
                        {"start":"2023-05-01","end":"2023-07-30","val":0.25,"form":"10-Q","filed":"2024-08-28"},
                        {"start":"2023-07-31","end":"2023-10-29","val":0.37,"form":"10-Q","filed":"2024-11-20"},
                        {"start":"2023-01-30","end":"2023-10-29","val":0.70,"form":"10-Q","filed":"2024-11-20"},
                        {"start":"2023-01-30","end":"2024-01-28","val":1.19,"form":"10-K","filed":"2025-02-26"}
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = repository.parseSecCompanyFacts(secFacts, splits)
        // Q1, Q2, Q3 + derived Q4 (Annual - 9M YTD)
        assertEquals(4, parsed.quarterlyRevenues.size)
        assertEquals(22_103_000_000.0, parsed.quarterlyRevenues[3].value, 1.0)
        assertEquals(4, parsed.grossMargins.size)
        // Q4 gross margin: (44301 - 27510) / (60922 - 38819) = 16791 / 22103 = 75.967%
        assertEquals(75.967, parsed.grossMargins[3].value, 0.05)

        // Split-adjusted EPS: Q1 filed before 2024-06-10 -> 0.82 / 10 = 0.082; Q2 filed after -> 0.25; Q4 = 1.19 - 0.70 = 0.49
        assertEquals(4, parsed.epsSeries.size)
        assertEquals(0.082, parsed.epsSeries[0].value, 0.001)
        assertEquals(0.25, parsed.epsSeries[1].value, 0.001)
        assertEquals(0.37, parsed.epsSeries[2].value, 0.001)
        assertEquals(0.49, parsed.epsSeries[3].value, 0.001)
    }

    @Test
    fun selectChartXTickIndices_keepsAllFivePointsAndEvenlySpacedTicks() {
        // 5 points must keep ALL 5 ticks (never skipping middle point 26Q1!)
        assertEquals(listOf(0, 1, 2, 3, 4), selectChartXTickIndices(5, maxTicks = 5))
        assertEquals(listOf(0, 1, 2, 3, 4), selectChartXTickIndices(5, maxTicks = 6))
        // 7 points -> uniform step 2
        assertEquals(listOf(0, 2, 4, 6), selectChartXTickIndices(7, maxTicks = 6))
        // 20 points (5 years) -> clean yearly spacing + latest
        assertEquals(listOf(0, 4, 8, 12, 16, 19), selectChartXTickIndices(20, maxTicks = 6))
        assertEquals(listOf(0, 5, 10, 15, 19), selectChartXTickIndices(20, maxTicks = 5))

        val fiveQ = (1..5).map { FundamentalMetricPoint("25Q$it", "2025-03-31", 70.0) }
        val twentyQ = (1..20).map { FundamentalMetricPoint("22Q1", "2022-03-31", 70.0) }
        assertEquals("近5季毛利率走勢圖", formatMetricRangeTitle(fiveQ, "毛利率"))
        assertEquals("近五年毛利率走勢圖", formatMetricRangeTitle(twentyQ, "毛利率"))
    }

    @Test
    fun parseSecCompanyFacts_extractsAccountsReceivableInstantSnapshots() {
        val secFacts = """
            {
              "facts": {
                "us-gaap": {
                  "AccountsReceivableNetCurrent": {
                    "units": {
                      "USD": [
                        {"end":"2025-10-26","val":33391000000,"form":"10-Q","filed":"2025-11-20"},
                        {"end":"2025-10-26","val":33400000000,"form":"10-Q/A","filed":"2025-12-01"},
                        {"end":"2026-01-25","val":38466000000,"form":"10-K","filed":"2026-02-25"},
                        {"end":"2026-04-26","val":40710000000,"form":"10-Q","filed":"2026-05-28"},
                        {"end":"2026-07-26","val":63059000000,"form":"10-Q","filed":"2026-08-27"},
                        {"end":"2026-10-25","val":81033000000,"form":"10-Q","filed":"2026-11-20"}
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = repository.parseSecCompanyFacts(secFacts)
        assertEquals(5, parsed.accountsReceivables.size)
        // Newer 10-Q/A filing replaces earlier 10-Q for same end date
        assertEquals(33_400_000_000.0, parsed.accountsReceivables[0].value, 1.0)
        assertEquals(81_033_000_000.0, parsed.accountsReceivables.last().value, 1.0)
        assertEquals("2026-10-25", parsed.accountsReceivables.last().periodDate)
    }

    @Test
    fun parseFinMindBalanceSheet_combinesBaseAndRelatedPartyReceivables() {
        val json = """
            {
              "status": 200,
              "data": [
                {"date":"2025-09-30","type":"AccountsReceivableNet","value":300000000000.0},
                {"date":"2025-09-30","type":"AccountsReceivableDuefromRelatedPartiesNet","value":5000000000.0},
                {"date":"2025-12-31","type":"AccountsReceivableNet","value":280000000000.0},
                {"date":"2026-09-30","type":"AccountsReceivableNet","value":475000000000.0}
              ]
            }
        """.trimIndent()

        val list = repository.parseFinMindBalanceSheet(json)
        assertEquals(3, list.size)
        assertEquals(305_000_000_000.0, list[0].value, 1.0)
        assertEquals("25Q3", list[0].label)
        assertEquals(475_000_000_000.0, list[2].value, 1.0)
        assertEquals("26Q3", list[2].label)
    }

    @Test
    fun computeAccountsReceivableHealth_classifiesWarningCautionAndHealthy() {
        // 1. WARNING: AR YoY +140% vs Revenue YoY +60% -> spread +80%, DSO jumps sharply
        val warnAr = listOf(
            FundamentalMetricPoint("25Q3", "2025-10-26", 33_391_000_000.0),
            FundamentalMetricPoint("26Q2", "2026-07-26", 63_059_000_000.0),
            FundamentalMetricPoint("26Q3", "2026-10-25", 81_033_000_000.0)
        )
        val warnRev = listOf(
            FundamentalMetricPoint("25Q3", "2025-10-26", 57_000_000_000.0),
            FundamentalMetricPoint("26Q2", "2026-07-26", 82_000_000_000.0),
            FundamentalMetricPoint("26Q3", "2026-10-25", 91_200_000_000.0)
        )
        val warnHealth = computeAccountsReceivableHealth(warnAr, warnRev)
        assertNotNull(warnHealth)
        assertEquals(ArHealthLevel.WARNING, warnHealth!!.level)
        assertEquals((81_033.0 / 91_200.0) * 91.25, warnHealth.latestDsoDays!!, 0.2)
        assertTrue(warnHealth.growthSpreadPct!! > 70.0)
        assertTrue(warnHealth.dsoYoYDeltaDays!! > 20.0)
        assertNotNull(warnHealth.perQuarterDetails["2026-10-25"]?.arQoQPct)

        // 2. CAUTION: AR YoY +25% vs Revenue YoY +10% -> spread +15%
        val cautionAr = listOf(
            FundamentalMetricPoint("25Q3", "2025-09-30", 100.0),
            FundamentalMetricPoint("26Q3", "2026-09-30", 125.0)
        )
        val cautionRev = listOf(
            FundamentalMetricPoint("25Q3", "2025-09-30", 200.0),
            FundamentalMetricPoint("26Q3", "2026-09-30", 220.0)
        )
        val cautionHealth = computeAccountsReceivableHealth(cautionAr, cautionRev)
        assertNotNull(cautionHealth)
        assertEquals(ArHealthLevel.CAUTION, cautionHealth!!.level)
        assertEquals(15.0, cautionHealth.growthSpreadPct!!, 0.1)

        // 3. HEALTHY: AR YoY +5% vs Revenue YoY +20% -> spread -15%
        val healthyAr = listOf(
            FundamentalMetricPoint("25Q3", "2025-09-30", 100.0),
            FundamentalMetricPoint("26Q3", "2026-09-30", 105.0)
        )
        val healthyRev = listOf(
            FundamentalMetricPoint("25Q3", "2025-09-30", 200.0),
            FundamentalMetricPoint("26Q3", "2026-09-30", 240.0)
        )
        val healthy = computeAccountsReceivableHealth(healthyAr, healthyRev)
        assertNotNull(healthy)
        assertEquals(ArHealthLevel.HEALTHY, healthy!!.level)
        assertEquals(-15.0, healthy.growthSpreadPct!!, 0.1)
    }

    @Test
    fun resolveUsCardSparklineSeries_resetsToRegularOpenAndPreservesPreOvernightOutsideRegular() {
        val preStart = 1_798_016_400L   // 04:00 ET (17:00 TPE)
        val regStart = preStart + 5 * 3600 + 1800 // 09:30 ET (22:30 TPE)
        val regEnd = regStart + 6 * 3600 + 1800   // 16:00 ET (05:00 TPE)
        val postEnd = regEnd + 4 * 3600           // 20:00 ET (09:00 TPE)
        val periods = StockRepository.UsTradingPeriods(
            preStart = preStart,
            preEnd = regStart,
            regStart = regStart,
            regEnd = regEnd,
            postStart = regEnd,
            postEnd = postEnd,
            tzOffsetSec = -18000L
        )
        val prevOvernight = listOf(
            StockRepository.RobinhoodBar(
                timestampSec = preStart - 3600,
                open = 134.0, high = 135.0, low = 133.5, close = 134.5,
                volume = 500.0, session = IntradaySession.OVERNIGHT, interpolated = false
            ),
            StockRepository.RobinhoodBar(
                timestampSec = preStart - 300,
                open = 134.5, high = 135.2, low = 134.2, close = 135.0,
                volume = 700.0, session = IntradaySession.OVERNIGHT, interpolated = false
            )
        )

        // 1. Live Regular session (22:49 TPE): strips overnight & pre-market, anchors [regStart, regEnd]
        val liveTs = listOf(preStart, regStart - 300, regStart, regStart + 300, regStart + 600)
        val liveCloses = listOf(135.1, 135.4, 136.0, 136.3, 136.5)
        val liveVols = listOf(100f, 200f, 1000f, 1200f, 1500f)
        val regularRes = repository.resolveUsCardSparklineSeries(
            intradayTimestamps = liveTs,
            intradayCloses = liveCloses,
            intradayVolumes = liveVols,
            usOvernightBars = prevOvernight,
            usPeriods = periods,
            regularMarketPrice = 136.5,
            regularMarketTime = regStart + 600,
            nowEpochSec = regStart + 1140 // 19 minutes after open
        )
        assertEquals(listOf(regStart, regStart + 300, regStart + 600), regularRes.timestamps)
        assertEquals(listOf(136.0, 136.3, 136.5), regularRes.closes)
        assertNull(regularRes.overnightStartTs)
        assertNull(regularRes.overnightEndTs)
        assertEquals(regStart, regularRes.sessionStartTs)
        assertEquals(regEnd, regularRes.sessionEndTs)

        // 2. Right at market open (no 5m bar yet, live regularMarketTime >= regStart): resets cleanly to 1 point
        val openTickRes = repository.resolveUsCardSparklineSeries(
            intradayTimestamps = listOf(preStart, regStart - 300),
            intradayCloses = listOf(135.1, 135.4),
            intradayVolumes = listOf(100f, 200f),
            usOvernightBars = prevOvernight,
            usPeriods = periods,
            regularMarketPrice = 136.2,
            regularMarketTime = regStart + 5,
            nowEpochSec = regStart + 10
        )
        assertEquals(listOf(regStart + 5), openTickRes.timestamps)
        assertEquals(listOf(136.2), openTickRes.closes)
        assertEquals(regStart, openTickRes.sessionStartTs)
        assertEquals(regEnd, openTickRes.sessionEndTs)
        assertNull(openTickRes.overnightStartTs)

        // 3. Pre-market (before regStart): keeps preceding overnight + pre-market with purple shading
        val preRes = repository.resolveUsCardSparklineSeries(
            intradayTimestamps = listOf(preStart, preStart + 300),
            intradayCloses = listOf(135.1, 135.3),
            intradayVolumes = listOf(100f, 150f),
            usOvernightBars = prevOvernight,
            usPeriods = periods,
            nowEpochSec = preStart + 600
        )
        assertEquals(4, preRes.timestamps.size)
        assertEquals(preStart - 3600, preRes.timestamps.first())
        assertEquals(preStart - 3600, preRes.overnightStartTs)
        assertEquals(preStart - 300, preRes.overnightEndTs)
        assertEquals(regStart, preRes.sessionEndTs)

        // 4. Post-market (after regEnd, no new overnight yet): keeps regular + post from regStart
        val postRes = repository.resolveUsCardSparklineSeries(
            intradayTimestamps = listOf(preStart, regStart, regEnd - 300, regEnd + 600),
            intradayCloses = listOf(135.1, 136.0, 138.0, 139.0),
            intradayVolumes = listOf(100f, 1000f, 2000f, 400f),
            usOvernightBars = prevOvernight,
            usPeriods = periods,
            nowEpochSec = regEnd + 900
        )
        assertEquals(listOf(regStart, regEnd - 300, regEnd + 600), postRes.timestamps)
        assertNull(postRes.overnightStartTs)
        assertEquals(regStart, postRes.sessionStartTs)
        assertEquals(regEnd + 600, postRes.sessionEndTs)

        // 5. Active Overnight after Post-market close: keeps regular + post + tonight's overnight
        val tonightOvernight = listOf(
            StockRepository.RobinhoodBar(
                timestampSec = postEnd + 300,
                open = 139.0, high = 140.0, low = 138.8, close = 139.8,
                volume = 900.0, session = IntradaySession.OVERNIGHT, interpolated = false
            )
        )
        val overnightRes = repository.resolveUsCardSparklineSeries(
            intradayTimestamps = listOf(preStart, regStart, regEnd - 300, postEnd - 300),
            intradayCloses = listOf(135.1, 136.0, 138.0, 139.0),
            intradayVolumes = listOf(100f, 1000f, 2000f, 300f),
            usOvernightBars = tonightOvernight,
            usPeriods = periods,
            nowEpochSec = postEnd + 600
        )
        assertEquals(listOf(regStart, regEnd - 300, postEnd - 300, postEnd + 300), overnightRes.timestamps)
        assertEquals(postEnd + 300, overnightRes.overnightStartTs)
        assertEquals(postEnd + 300, overnightRes.overnightEndTs)
    }

    @Test
    fun resolveQuotePreviousClose_prefersMetaPreviousCloseOverHistoryFallback() {
        // When Yahoo 1d history drops yesterday's null bar, history[size - 2] is 2 days ago (141.44),
        // while meta.previousClose / chartPreviousClose has the real previous close (134.93).
        val prev = repository.resolveQuotePreviousClose(
            realtimeTwPrevClose = null,
            metaPreviousClose = 134.93,
            metaChartPreviousClose = 134.93,
            filteredHistoryCloses = listOf(137.77, 141.22, 141.44, 136.52),
            regularPrice = 136.52
        )
        assertEquals(134.93, prev, 0.0001)

        // TWSE MIS official prevClose takes top priority when available
        val twPrev = repository.resolveQuotePreviousClose(
            realtimeTwPrevClose = 2145.0,
            metaPreviousClose = 2140.0,
            metaChartPreviousClose = 2140.0,
            filteredHistoryCloses = listOf(2100.0, 2065.0),
            regularPrice = 2065.0
        )
        assertEquals(2145.0, twPrev, 0.0001)

        // Falls back to chartPreviousClose, then history[size - 2], then regularPrice
        val chartFallback = repository.resolveQuotePreviousClose(
            realtimeTwPrevClose = null,
            metaPreviousClose = null,
            metaChartPreviousClose = 341.54,
            filteredHistoryCloses = listOf(330.0, 342.28),
            regularPrice = 342.28
        )
        assertEquals(341.54, chartFallback, 0.0001)

        val historyFallback = repository.resolveQuotePreviousClose(
            realtimeTwPrevClose = null,
            metaPreviousClose = null,
            metaChartPreviousClose = null,
            filteredHistoryCloses = listOf(100.0, 105.0, 108.0),
            regularPrice = 108.0
        )
        assertEquals(105.0, historyFallback, 0.0001)
    }

    @Test
    fun resolveUsRegularEndMin_andHalfDayIntradayXFractions_spanFullWidth() {
        // 1. Explicit Yahoo tradingPeriods regular end (12/24 Christmas Eve 13:00 = 780 min)
        assertEquals(780, resolveUsRegularEndMin(regularSessionEndMin = 780, rawPoints = emptyList()))

        // 2. Fallback inference from earliest POST_MARKET bar (13:01 -> snapped to 13:00 = 780 min)
        val halfDayBars = listOf(
            IntradayPoint(timestampSec = 1798122600L, timeLabel = "09:30", price = 255.0, volume = 1000.0, vwap = 255.0, session = IntradaySession.REGULAR),
            IntradayPoint(timestampSec = 1798128900L, timeLabel = "11:15", price = 256.5, volume = 800.0, vwap = 255.7, session = IntradaySession.REGULAR),
            IntradayPoint(timestampSec = 1798135200L, timeLabel = "13:00", price = 258.0, volume = 1200.0, vwap = 256.6, session = IntradaySession.REGULAR),
            IntradayPoint(timestampSec = 1798135260L, timeLabel = "13:01", price = 258.1, volume = 200.0, vwap = 256.7, session = IntradaySession.POST_MARKET)
        )
        assertEquals(780, resolveUsRegularEndMin(regularSessionEndMin = null, rawPoints = halfDayBars))

        // 3. Normal US day defaults to 16:00 (960 min)
        val normalBars = listOf(
            IntradayPoint(timestampSec = 1798122600L, timeLabel = "09:30", price = 255.0, volume = 1000.0, vwap = 255.0, session = IntradaySession.REGULAR),
            IntradayPoint(timestampSec = 1798146000L, timeLabel = "16:00", price = 258.0, volume = 1200.0, vwap = 256.6, session = IntradaySession.REGULAR),
            IntradayPoint(timestampSec = 1798146300L, timeLabel = "16:05", price = 258.1, volume = 200.0, vwap = 256.7, session = IntradaySession.POST_MARKET)
        )
        assertEquals(960, resolveUsRegularEndMin(regularSessionEndMin = null, rawPoints = normalBars))

        // 4. US_REGULAR mapping on 12/24 half-day maps 09:30 -> 0.0, 11:15 -> 0.5, 13:00 -> 1.0 (full width!)
        val regOnlyBars = halfDayBars.filter { it.session == IntradaySession.REGULAR }
        val mapping = computeIntradayXFractions(
            points = regOnlyBars,
            isTwMarket = false,
            usRegularEndMin = 780
        )
        assertEquals(IntradayAxisLayout.US_REGULAR, mapping.layout)
        assertEquals(3, mapping.fractions.size)
        assertEquals(0.0f, mapping.fractions[0], 0.001f)
        assertEquals(0.5f, mapping.fractions[1], 0.001f)
        assertEquals(1.0f, mapping.fractions[2], 0.001f)

        // 5. Same 13:00 bar on a normal 16:00 day maps to 210 / 390 (~0.5385)
        val normalMapping = computeIntradayXFractions(
            points = regOnlyBars,
            isTwMarket = false,
            usRegularEndMin = 960
        )
        assertEquals(210f / 390f, normalMapping.fractions[2], 0.001f)
    }

    @Test
    fun parseTwMarginShortFinMind_parsesChangesBalancesAndRatios() {
        val sampleJson = """
            {
              "msg": "success",
              "status": 200,
              "data": [
                {
                  "date": "2026-12-24",
                  "stock_id": "2330",
                  "MarginPurchaseBuy": 191,
                  "MarginPurchaseSell": 603,
                  "MarginPurchaseCashRepayment": 6,
                  "MarginPurchaseLimit": 6483091,
                  "MarginPurchaseYesterdayBalance": 27988,
                  "MarginPurchaseTodayBalance": 27570,
                  "ShortSaleBuy": 1,
                  "ShortSaleSell": 4,
                  "ShortSaleCashRepayment": 0,
                  "ShortSaleYesterdayBalance": 16,
                  "ShortSaleTodayBalance": 19,
                  "OffsetLoanAndShort": 0
                },
                {
                  "date": "2026-12-28",
                  "stock_id": "2330",
                  "MarginPurchaseBuy": 153,
                  "MarginPurchaseSell": 628,
                  "MarginPurchaseCashRepayment": 10,
                  "MarginPurchaseLimit": 6483091,
                  "MarginPurchaseYesterdayBalance": 27570,
                  "MarginPurchaseTodayBalance": 27085,
                  "ShortSaleBuy": 3,
                  "ShortSaleSell": 12,
                  "ShortSaleCashRepayment": 0,
                  "ShortSaleYesterdayBalance": 19,
                  "ShortSaleTodayBalance": 28,
                  "OffsetLoanAndShort": 1
                }
              ]
            }
        """.trimIndent()

        val instByDate = mapOf(
            "2026-12-28" to InstitutionalDayRecord(
                date = "2026-12-28",
                displayDate = "2026/12/28",
                foreignBuyLots = 1000,
                foreignSellLots = 500,
                foreignNetLots = 500,
                trustBuyLots = 100,
                trustSellLots = 50,
                trustNetLots = 50,
                dealerBuyLots = 20,
                dealerSellLots = 10,
                dealerNetLots = 10,
                totalBuyLots = 1120,
                totalSellLots = 560,
                totalNetLots = 560,
                closePrice = 1085.0,
                changePercent = 1.4
            )
        )

        val records = repository.parseTwMarginShortFinMind(sampleJson, instByDate)
        assertEquals(2, records.size)

        // Sorted newest first
        val latest = records[0]
        assertEquals("2026-12-28", latest.date)
        assertEquals("2026/12/28", latest.displayDate)
        assertEquals(-485L, latest.marginChangeLots)
        assertEquals(27085L, latest.marginBalanceLots)
        assertEquals(9L, latest.shortChangeLots)
        assertEquals(28L, latest.shortBalanceLots)
        assertEquals(1L, latest.offsetLots)
        assertEquals(1085.0, latest.closePrice ?: 0.0, 0.001)
        assertEquals(1.4, latest.changePercent ?: 0.0, 0.001)
        assertEquals((28.0 / 27085.0) * 100.0, latest.shortMarginRatioPercent ?: 0.0, 0.0001)
        assertEquals((27085.0 / 6483091.0) * 100.0, latest.marginUsagePercent ?: 0.0, 0.0001)

        val prev = records[1]
        assertEquals("2026-12-24", prev.date)
        assertEquals(-418L, prev.marginChangeLots)
        assertEquals(27570L, prev.marginBalanceLots)
        assertEquals(3L, prev.shortChangeLots)
        assertEquals(19L, prev.shortBalanceLots)
    }

    @Test
    fun computeFiveYearMonthlyPriceSeasonality_computesSameMonthReturnsAndWinRates() {
        // Span 6 calendar years (2021-12 .. 2026-02) so 2022-01 uses 2021-12 close as baseline
        fun pt(date: String, open: Double, high: Double, low: Double, close: Double) = TechnicalPoint(
            date = date,
            open = open,
            high = high,
            low = low,
            close = close,
            volume = 1000.0,
            ma5 = null,
            ma20 = null,
            rsi14 = null,
            isUp = close >= open
        )
        val dailyPoints = listOf(
            pt("2021-12-30", 98.0, 101.0, 97.0, 100.0),
            pt("2022-01-03", 101.0, 104.0, 100.0, 103.0),
            pt("2022-01-28", 108.0, 112.0, 107.0, 110.0), // Jan 2022: +10% vs Dec 2021 (100)
            pt("2022-02-25", 109.0, 110.0, 98.0, 99.0),   // Feb 2022: -10% vs Jan 2022 (110)
            pt("2022-12-30", 118.0, 121.0, 117.0, 120.0),
            pt("2023-01-31", 121.0, 127.0, 120.0, 126.0), // Jan 2023: +5% vs Dec 2022 (120)
            pt("2023-12-29", 138.0, 141.0, 137.0, 140.0),
            pt("2024-01-31", 141.0, 145.0, 132.0, 133.0), // Jan 2024: -5% vs Dec 2023 (140)
            pt("2024-12-31", 198.0, 202.0, 197.0, 200.0),
            pt("2025-01-31", 202.0, 225.0, 200.0, 220.0), // Jan 2025: +10% vs Dec 2024 (200)
            pt("2025-12-31", 248.0, 252.0, 246.0, 250.0),
            pt("2026-01-30", 252.0, 280.0, 251.0, 275.0), // Jan 2026: +10% vs Dec 2025 (250)
            pt("2026-02-26", 274.0, 276.0, 260.0, 261.25) // Feb 2026: -5% vs Jan 2026 (275)
        )

        val seasonality = computeFiveYearMonthlyPriceSeasonality(dailyPoints, maxYears = 5)
        assertNotNull(seasonality)
        seasonality!!

        // Latest 5 years: 2022..2026
        assertEquals(listOf(2022, 2023, 2024, 2025, 2026), seasonality.years)
        assertEquals(2026, seasonality.latestYear)
        assertEquals(2, seasonality.latestMonth)

        // Jan 2022 uses Dec 2021 close (100.0) -> +10%
        val jan2022 = seasonality.pointsByYearMonth[2022 to 1]!!
        assertEquals(100.0, jan2022.baselinePrice, 0.001)
        assertEquals(110.0, jan2022.closePrice, 0.001)
        assertEquals(10.0, jan2022.monthlyReturnPercent, 0.001)

        // January stats across 5 years: +10, +5, -5, +10, +10 -> 4/5 up (80%), avg = +6.0%
        val janStat = seasonality.monthStats[1]!!
        assertEquals(5, janStat.sampleCount)
        assertEquals(4, janStat.upCount)
        assertEquals(1, janStat.downCount)
        assertEquals(80.0, janStat.winRatePercent, 0.001)
        assertEquals(6.0, janStat.avgReturnPercent, 0.001)

        // February stats across 2 years: -10%, -5% -> 0/2 up (0%), avg = -7.5%
        val febStat = seasonality.monthStats[2]!!
        assertEquals(2, febStat.sampleCount)
        assertEquals(0, febStat.upCount)
        assertEquals(2, febStat.downCount)
        assertEquals(0.0, febStat.winRatePercent, 0.001)
        assertEquals(-7.5, febStat.avgReturnPercent, 0.001)
    }
}
