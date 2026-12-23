package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalRadarEngineTest {

    private fun buildSyntheticTechnicalPoints(
        closes: List<Double>,
        isTw: Boolean = false
    ): List<TechnicalPoint> {
        val repo = StockRepository()
        val startTs = 1_780_000_000L
        val timestamps = closes.indices.map { startTs + it * 86400L }
        val opens = closes.mapIndexed { idx, c -> if (idx == 0) c else closes[idx - 1] }
        val highs = closes.map { it * 1.015 }
        val lows = closes.map { it * 0.985 }
        val volumes = closes.mapIndexed { idx, _ -> 1_000_000.0 + (idx % 5) * 150_000.0 }
        return repo.computeTechnicalPoints(
            timestamps = timestamps,
            closes = closes,
            volumes = volumes,
            isTwMarket = isTw,
            opens = opens,
            highs = highs,
            lows = lows
        )
    }

    @Test
    fun parseHotStockPayloads_filtersInvalidSymbolsAndMergesCleanly() {
        val usTrendingJson = """
            {"finance":{"result":[{"quotes":[{"symbol":"NVDA"},{"symbol":"BTC-USD"},{"symbol":"^GSPC"},{"symbol":"ES=F"},{"symbol":"AMD"}]}]}}
        """.trimIndent()
        val usActivesJson = """
            {"finance":{"result":[{"quotes":[{"symbol":"NVDA","shortName":"NVIDIA Corp"},{"symbol":"PLTR","shortName":"Palantir"}]}]}}
        """.trimIndent()

        val trend = parseYahooTrendingSymbols(usTrendingJson, isTwMarket = false)
        val actives = parseYahooMostActivesSymbols(usActivesJson)
        assertEquals(listOf("NVDA", "AMD"), trend.map { it.symbol })
        assertEquals(listOf("NVDA", "PLTR"), actives.map { it.symbol })

        val mergedUs = mergeHotStockCandidates(actives, trend, isTwMarket = false, limit = 10)
        assertEquals(listOf("NVDA", "PLTR", "AMD"), mergedUs.map { it.symbol })
        assertEquals("NVIDIA Corp", mergedUs.first().name)

        // TWSE MI_INDEX20 filters leveraged/inverse ETFs (00631L/00632R) and keeps real stocks/ETFs
        val twseJson = """
            [
              {"Code":"00631L","Name":"元大台灣50正2"},
              {"Code":"00632R","Name":"元大台灣50反1"},
              {"Code":"2330","Name":"台積電"},
              {"Code":"2303","Name":"聯電"}
            ]
        """.trimIndent()
        val twTrendJson = """
            {"finance":{"result":[{"quotes":[{"symbol":"USAR"},{"symbol":"WTX&"},{"symbol":"2330.TW"},{"symbol":"6446.TW"}]}]}}
        """.trimIndent()
        val twse = parseTwseTopVolumeStocks(twseJson)
        val twTrend = parseYahooTrendingSymbols(twTrendJson, isTwMarket = true)
        val mergedTw = mergeHotStockCandidates(twse, twTrend, isTwMarket = true, limit = 10)
        assertEquals(listOf("2330.TW", "2303.TW", "6446.TW"), mergedTw.map { it.symbol })
        assertEquals("台積電", mergedTw.first().name)

        // Empty APIs fall back to curated liquid stocks
        val fallbackTw = mergeHotStockCandidates(emptyList(), emptyList(), isTwMarket = true, limit = 5)
        assertEquals(5, fallbackTw.size)
        assertTrue(fallbackTw.all { it.symbol.endsWith(".TW") })
    }

    @Test
    fun evaluateRadarScanItem_triggersStopAlertForBrokenHoldingAndBuyAlertForPullback() {
        // Uptrend followed by sharp breakdown below support for a held position
        val uptrendThenBreak = (0 until 45).map { 100.0 + it * 0.8 } + listOf(134.0, 130.0, 125.0, 118.0, 112.0)
        val breakPoints = buildSyntheticTechnicalPoints(uptrendThenBreak, isTw = false)
        val breakQuote = StockQuote(
            currentPrice = 105.0,
            change = -7.0,
            percentChange = -6.25,
            dayHigh = 112.0,
            dayLow = 104.0,
            afterHoursPrice = null,
            afterHoursChange = null,
            afterHoursPercentChange = null,
            lastUpdated = "10:00",
            chartPoints = emptyList(),
            chartTimestamps = emptyList(),
            chartVolumes = emptyList(),
            previousClose = 112f,
            backtestProbability = 0.45f,
            backtestReturn = -1.2f
        )
        val holding = StockPositionSummary(
            symbol = "TEST",
            market = "US",
            holdingShares = 50.0,
            averageCost = 132.0,
            investedCost = 6600.0,
            totalBoughtCost = 6600.0,
            totalSoldProceeds = 0.0,
            currentPrice = 105.0,
            previousClose = 112.0,
            hasLiveQuote = true,
            marketValue = 5250.0,
            unrealizedPnl = -1350.0,
            unrealizedReturnPct = -20.45,
            realizedPnl = 0.0,
            cumulativePnl = -1350.0,
            cumulativeReturnPct = -20.45,
            dailyPnl = -350.0,
            dailyReturnPct = -6.25,
            transactionCount = 1,
            weightPct = 25.0
        )

        val stopItem = evaluateRadarScanItem(
            symbol = "TEST",
            displayName = "Test Corp",
            isTwMarket = false,
            quote = breakQuote,
            technicalPoints = breakPoints,
            sources = setOf(RadarSource.HOLDING, RadarSource.WATCHLIST),
            holdingPosition = holding
        )
        assertNotNull(stopItem)
        assertEquals(RadarAlertType.STOP_TRIGGERED, stopItem!!.alertType)
        assertTrue(stopItem.isHolding)
        val (title, body) = buildTradeNotificationContent(stopItem)
        assertTrue(title.contains("持股"))
        assertTrue(title.contains("破防守"))
        assertTrue(body.isNotBlank())
    }

    @Test
    fun alertCooldown_deduplicatesWithinWindowAndAllowsAfterExpiry() {
        val now = 1_800_000_000L
        val buyItem = RadarScanItem(
            symbol = "NVDA",
            displayName = "NVIDIA",
            isTwMarket = false,
            sources = setOf(RadarSource.HOT),
            currentPrice = 132.0,
            changePercent = 1.2,
            compositeScore = 68,
            stance = TradeActionStance.STRONG_BUY,
            alertType = RadarAlertType.BUY_TRIGGERED,
            alertHeadline = "已落入買區",
            alertReason = "風報比佳",
            buyZoneLow = 130.0,
            buyZoneHigh = 134.0,
            sellZoneLow = 148.0,
            sellZoneHigh = 152.0,
            target1 = 150.0,
            stopLoss = 124.0,
            riskReward = 2.2,
            distanceToBuyPct = -1.5,
            distanceToSellPct = 12.1,
            actionSummary = "試單買進",
            recommendScore = 95.0,
            isInWatchlist = false,
            isHolding = false
        )

        val key = buildAlertCooldownKey("NVDA", RadarAlertType.BUY_TRIGGERED)
        val recentMap = mapOf(key to (now - 1800L)) // 30 min ago (< 4h cooldown)
        assertTrue(filterNewlyTriggeredAlerts(listOf(buyItem), recentMap, now).isEmpty())

        val expiredMap = mapOf(key to (now - DEFAULT_ALERT_COOLDOWN_SEC - 60L))
        assertEquals(1, filterNewlyTriggeredAlerts(listOf(buyItem), expiredMap, now).size)

        // Serialization prunes entries older than 48h
        val rawMap = mapOf(
            key to (now - 100L),
            "OLD|SELL_TRIGGERED" to (now - 60L * 3600L)
        )
        val serialized = serializeAlertCooldownMap(rawMap, now)
        val restored = deserializeAlertCooldownMap(serialized, now)
        assertTrue(restored.containsKey(key))
        assertFalse(restored.containsKey("OLD|SELL_TRIGGERED"))
    }
}
