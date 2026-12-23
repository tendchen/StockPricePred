package com.tendchen.stockpricepred

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PositionPlanEngineTest {

    private fun sampleReport(
        symbol: String = "2330.TW",
        currentPrice: Double = 1000.0,
        compositeScore: Int = 62,
        stance: TradeActionStance = TradeActionStance.BUY_ZONE,
        buyLow: Double = 960.0,
        buyHigh: Double = 985.0,
        sellLow: Double = 1045.0,
        sellHigh: Double = 1065.0,
        target1: Double = 1055.0,
        target2: Double = 1100.0,
        stopLoss: Double = 940.0,
        atr14: Double = 18.0,
        inBuyZone: Boolean = false,
        inSellZone: Boolean = false
    ): TradeSignalReport {
        val plan = TradePricePlan(
            currentPrice = currentPrice,
            atr14 = atr14,
            buyZoneLow = buyLow,
            buyZoneHigh = buyHigh,
            sellZoneLow = sellLow,
            sellZoneHigh = sellHigh,
            target1 = target1,
            target2 = target2,
            stopLoss = stopLoss,
            upsidePct = ((target1 - currentPrice) / currentPrice) * 100.0,
            target2UpsidePct = ((target2 - currentPrice) / currentPrice) * 100.0,
            downsideRiskPct = ((currentPrice - stopLoss) / currentPrice) * 100.0,
            currentRiskReward = 1.8,
            pullbackRiskReward = 2.4,
            inBuyZone = inBuyZone,
            inSellZone = inSellZone,
            supportRefCode = "S1",
            resistanceRefCode = "R1"
        )
        return TradeSignalReport(
            symbol = symbol,
            horizon = TradeSignalHorizon.SHORT,
            compositeScore = compositeScore,
            stance = stance,
            pricePlan = plan,
            factors = emptyList(),
            holdingAdvice = HoldingActionAdvice(
                tag = "測試",
                severity = HoldingAdviceSeverity.NEUTRAL,
                headline = "測試標題",
                detail = "測試說明",
                trailingStopPrice = stopLoss
            ),
            keyHighlights = emptyList()
        )
    }

    private fun samplePosition(
        symbol: String = "2330.TW",
        market: String = "TW",
        shares: Double = 3000.0,
        avgCost: Double = 950.0,
        currentPrice: Double = 1000.0,
        weightPct: Double = 20.0
    ): StockPositionSummary {
        val invested = shares * avgCost
        val mv = shares * currentPrice
        val unrealized = mv - invested
        val retPct = if (invested > 0.0) (unrealized / invested) * 100.0 else 0.0
        return StockPositionSummary(
            symbol = symbol,
            market = market,
            holdingShares = shares,
            averageCost = avgCost,
            investedCost = invested,
            totalBoughtCost = invested,
            totalSoldProceeds = 0.0,
            currentPrice = currentPrice,
            previousClose = currentPrice,
            hasLiveQuote = true,
            marketValue = mv,
            unrealizedPnl = unrealized,
            unrealizedReturnPct = retPct,
            realizedPnl = 0.0,
            cumulativePnl = unrealized,
            cumulativeReturnPct = retPct,
            dailyPnl = 0.0,
            dailyReturnPct = 0.0,
            transactionCount = 1,
            weightPct = weightPct
        )
    }

    @Test
    fun twLotRounding_prefersWholeLotsAndFallsBackForOddLots() {
        // 3 lots partial 35% -> 1 lot (1,000 shares)
        assertEquals(1000.0, roundSellActionShares(3000.0, 0.35, isTwMarket = true), 0.01)
        // 5 lots partial 50% -> 3 lots (3,000 shares) or 2 lots (2,000 shares), always multiple of 1,000
        val fiveLotsPartial = roundSellActionShares(5000.0, 0.40, isTwMarket = true)
        assertEquals(2000.0, fiveLotsPartial, 0.01)
        // Single 1 lot -> whole 1 lot cleanly
        assertEquals(1000.0, roundSellActionShares(1000.0, 0.35, isTwMarket = true), 0.01)
        // Pure odd-lot 600 shares -> rounded to 100-share step (200 shares)
        assertEquals(200.0, roundSellActionShares(600.0, 0.35, isTwMarket = true), 0.01)

        // Buy rounding with budget covering 2 lots
        val (buyLots, oddFlag1) = roundBuyActionShares(100.0, 3000.0, 0.35, isTwMarket = true, customBudget = 250_000.0)
        assertEquals(2000.0, buyLots, 0.01)
        assertFalse(oddFlag1)

        // Buy rounding with budget < 1 lot falls back to odd lots
        val (buyOdd, oddFlag2) = roundBuyActionShares(1000.0, 1000.0, 0.35, isTwMarket = true, customBudget = 50_000.0)
        assertEquals(50.0, buyOdd, 0.01)
        assertTrue(oddFlag2)

        assertEquals("2 張（2,000 股）", formatActionQuantity(2000.0, isTwMarket = true))
        assertEquals("2 張", formatActionQuantity(2000.0, isTwMarket = true, shortForm = true))
        assertEquals("500 股（零股）", formatActionQuantity(500.0, isTwMarket = true))
    }

    @Test
    fun profitHoldPlaybook_generatesTargetTakeProfitAndProfileAwareTrailingStop() {
        val report = sampleReport(
            symbol = "NVDA",
            currentPrice = 150.0,
            compositeScore = 68,
            stance = TradeActionStance.BUY_ZONE,
            buyLow = 140.0,
            buyHigh = 144.0,
            sellLow = 160.0,
            sellHigh = 166.0,
            target1 = 162.0,
            target2 = 172.0,
            stopLoss = 136.0,
            atr14 = 4.0
        )
        val pos = samplePosition(symbol = "NVDA", market = "US", shares = 100.0, avgCost = 130.0, currentPrice = 150.0)

        val cons = computePositionActionPlan(report, isTwMarket = false, holdingPosition = pos, profile = PositionRiskProfile.CONSERVATIVE)
        val bal = computePositionActionPlan(report, isTwMarket = false, holdingPosition = pos, profile = PositionRiskProfile.BALANCED)
        val agg = computePositionActionPlan(report, isTwMarket = false, holdingPosition = pos, profile = PositionRiskProfile.AGGRESSIVE)

        assertTrue(cons.isHolding)
        val consTp1 = cons.steps.first { it.kind == PositionActionKind.TAKE_PROFIT_TARGET }
        val aggTp1 = agg.steps.first { it.kind == PositionActionKind.TAKE_PROFIT_TARGET }
        assertEquals(50.0, consTp1.actionShares, 0.01)
        assertEquals(25.0, aggTp1.actionShares, 0.01)
        assertTrue((consTp1.projectedPnl ?: 0.0) > 0.0)

        // Conservative trailing stop should be tighter (higher) than aggressive trailing stop
        assertNotNull(cons.trailingStopPrice)
        assertNotNull(agg.trailingStopPrice)
        assertTrue(cons.trailingStopPrice!! >= bal.trailingStopPrice!!)
        assertTrue(bal.trailingStopPrice >= agg.trailingStopPrice!!)
        assertTrue(cons.trailingStopPrice!! < 150.0 && cons.trailingStopPrice!! > 130.0)
    }

    @Test
    fun underwaterPlaybook_computesAverageDownNewCostAndRespectsSafetyGates() {
        val report = sampleReport(
            symbol = "2330.TW",
            currentPrice = 975.0,
            compositeScore = 62,
            stance = TradeActionStance.BUY_ZONE,
            buyLow = 960.0,
            buyHigh = 985.0,
            target1 = 1030.0,
            target2 = 1070.0,
            stopLoss = 935.0,
            atr14 = 16.0,
            inBuyZone = true
        )
        val pos = samplePosition(symbol = "2330.TW", market = "TW", shares = 3000.0, avgCost = 1020.0, currentPrice = 975.0, weightPct = 20.0)

        // Balanced allows averaging down when score >= 56 & weight < 30%
        val bal = computePositionActionPlan(report, isTwMarket = true, holdingPosition = pos, profile = PositionRiskProfile.BALANCED)
        val avgStep = bal.steps.firstOrNull { it.kind == PositionActionKind.AVERAGE_DOWN_BUY }
        assertNotNull(avgStep)
        assertEquals(1000.0, avgStep!!.actionShares, 0.01) // Whole lot in TW
        assertNotNull(avgStep.newAverageCost)
        assertTrue(avgStep.newAverageCost!! < 1020.0)
        assertEquals(4000.0, avgStep.remainingShares, 0.01)

        // Conservative blocks averaging down
        val cons = computePositionActionPlan(report, isTwMarket = true, holdingPosition = pos, profile = PositionRiskProfile.CONSERVATIVE)
        assertTrue(cons.steps.any { it.kind == PositionActionKind.AVERAGE_DOWN_BLOCKED })
        assertFalse(cons.steps.any { it.kind == PositionActionKind.AVERAGE_DOWN_BUY })

        // High weight (>= 30%) blocks averaging down in Balanced mode
        val heavyPos = pos.copy(weightPct = 36.0)
        val heavyBal = computePositionActionPlan(report, isTwMarket = true, holdingPosition = heavyPos, profile = PositionRiskProfile.BALANCED)
        assertTrue(heavyBal.steps.any { it.kind == PositionActionKind.AVERAGE_DOWN_BLOCKED })
    }

    @Test
    fun brokenStopWeakTrendPlaybook_triggersImmediateStopAndReboundExitAndBlocksAverageDown() {
        val report = sampleReport(
            symbol = "NVDA",
            currentPrice = 118.0,
            compositeScore = 34,
            stance = TradeActionStance.SELL_CAUTION,
            buyLow = 122.0,
            buyHigh = 126.0,
            target1 = 132.0,
            target2 = 140.0,
            stopLoss = 120.0,
            atr14 = 4.0
        )
        val pos = samplePosition(symbol = "NVDA", market = "US", shares = 40.0, avgCost = 142.0, currentPrice = 118.0)

        val plan = computePositionActionPlan(report, isTwMarket = false, holdingPosition = pos, profile = PositionRiskProfile.BALANCED)
        assertEquals(HoldingAdviceSeverity.DANGER, plan.primarySeverity)
        assertTrue(plan.steps.any { it.kind == PositionActionKind.IMMEDIATE_STOP_REDUCE && it.actionShares == 20.0 })
        assertTrue(plan.steps.any { it.kind == PositionActionKind.REBOUND_STOP_EXIT && it.actionShares == 20.0 })
        assertTrue(plan.steps.any { it.kind == PositionActionKind.STOP_LOSS_SELL && it.triggerPrice!! < 118.0 })
        assertTrue(plan.steps.any { it.kind == PositionActionKind.AVERAGE_DOWN_BLOCKED })
    }

    @Test
    fun flatPlaybook_computesEntrySharesStopRiskAndTakeProfitFromCustomBudget() {
        val report = sampleReport(
            symbol = "AAPL",
            currentPrice = 200.0,
            compositeScore = 64,
            stance = TradeActionStance.BUY_ZONE,
            buyLow = 192.0,
            buyHigh = 198.0,
            target1 = 215.0,
            target2 = 228.0,
            stopLoss = 186.0,
            atr14 = 4.0
        )
        val flatPlan = computePositionActionPlan(
            report = report,
            isTwMarket = false,
            holdingPosition = null,
            profile = PositionRiskProfile.AGGRESSIVE,
            customAddBudget = 2000.0
        )
        assertFalse(flatPlan.isHolding)
        val entry = flatPlan.steps.first { it.kind == PositionActionKind.FLAT_ENTRY_BUY }
        assertEquals(10.0, entry.actionShares, 0.01) // $2,000 / $195 -> 10 shares
        val stop = flatPlan.steps.first { it.kind == PositionActionKind.STOP_LOSS_SELL }
        assertEquals(10.0, stop.actionShares, 0.01)
        assertTrue((stop.projectedPnl ?: 0.0) < 0.0)
    }
}
