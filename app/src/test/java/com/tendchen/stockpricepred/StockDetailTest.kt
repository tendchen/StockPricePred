package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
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
    }
}
