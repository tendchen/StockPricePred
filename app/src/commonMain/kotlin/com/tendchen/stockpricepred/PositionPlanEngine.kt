package com.tendchen.stockpricepred

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

private const val TW_LOT_SHARES = 1000.0

enum class PositionRiskProfile(
    val code: String,
    val label: String,
    val subtitle: String,
    val tp1Fraction: Double,
    val tp2Fraction: Double,
    val partialStopFraction: Double,
    val trailingAtrBuffer: Double,
    val trailingProfitFloorRatio: Double,
    val allowAverageDown: Boolean,
    val avgDownScoreMin: Int,
    val avgDownMaxWeightPct: Double,
    val defaultAvgDownFraction: Double,
    val flatRiskFraction: Double
) {
    CONSERVATIVE(
        code = "CONSERVATIVE",
        label = "保守",
        subtitle = "快收獲利、嚴守停損、不主動攤平",
        tp1Fraction = 0.50,
        tp2Fraction = 0.50,
        partialStopFraction = 0.65,
        trailingAtrBuffer = 0.70,
        trailingProfitFloorRatio = 0.55,
        allowAverageDown = false,
        avgDownScoreMin = 101,
        avgDownMaxWeightPct = 20.0,
        defaultAvgDownFraction = 0.0,
        flatRiskFraction = 0.50
    ),
    BALANCED(
        code = "BALANCED",
        label = "平衡",
        subtitle = "分批停利、移動防守、偏多支撐才小額攤平",
        tp1Fraction = 0.35,
        tp2Fraction = 0.40,
        partialStopFraction = 0.50,
        trailingAtrBuffer = 1.00,
        trailingProfitFloorRatio = 0.40,
        allowAverageDown = true,
        avgDownScoreMin = 56,
        avgDownMaxWeightPct = 30.0,
        defaultAvgDownFraction = 0.35,
        flatRiskFraction = 0.75
    ),
    AGGRESSIVE(
        code = "AGGRESSIVE",
        label = "積極",
        subtitle = "放大波段空間、支撐區逢低攤平拉低成本",
        tp1Fraction = 0.25,
        tp2Fraction = 0.35,
        partialStopFraction = 0.35,
        trailingAtrBuffer = 1.35,
        trailingProfitFloorRatio = 0.25,
        allowAverageDown = true,
        avgDownScoreMin = 48,
        avgDownMaxWeightPct = 40.0,
        defaultAvgDownFraction = 0.50,
        flatRiskFraction = 1.00
    );

    companion object {
        fun fromCode(code: String?): PositionRiskProfile =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: BALANCED
    }
}

enum class PositionActionKind(val badge: String) {
    TAKE_PROFIT_TARGET("達標停利"),
    TRAILING_STOP_PROFIT("移動停利"),
    STOP_LOSS_SELL("跌破停損"),
    IMMEDIATE_STOP_REDUCE("立即控險"),
    REBOUND_STOP_EXIT("反彈減虧"),
    AVERAGE_DOWN_BUY("拉回攤平"),
    AVERAGE_DOWN_BLOCKED("暫禁攤平"),
    FLAT_ENTRY_BUY("分批建倉")
}

data class PositionActionStep(
    val kind: PositionActionKind,
    val severity: HoldingAdviceSeverity,
    val title: String,
    val triggerLabel: String,
    val triggerPrice: Double?,
    val actionShares: Double,
    val isBuy: Boolean,
    val orderValue: Double,
    val remainingShares: Double,
    val projectedPnl: Double? = null,
    val projectedReturnPct: Double? = null,
    val newAverageCost: Double? = null,
    val note: String
)

data class PositionActionPlan(
    val symbol: String,
    val isTwMarket: Boolean,
    val profile: PositionRiskProfile,
    val isHolding: Boolean,
    val currentPrice: Double,
    val currentShares: Double,
    val averageCost: Double,
    val primaryTag: String,
    val primarySeverity: HoldingAdviceSeverity,
    val primaryHeadline: String,
    val summaryOneLiner: String,
    val trailingStopPrice: Double?,
    val hardStopPrice: Double,
    val target1Price: Double,
    val target2Price: Double,
    val reboundExitPrice: Double?,
    val effectiveBudgetUsed: Double?,
    val steps: List<PositionActionStep>
)

internal fun formatActionQuantity(shares: Double, isTwMarket: Boolean, shortForm: Boolean = false): String {
    if (!shares.isFinite() || shares <= PORTFOLIO_EPSILON) return "0 股"
    if (isTwMarket) {
        val roundedShares = round(shares).toLong()
        val lots = roundedShares / 1000L
        val odd = roundedShares % 1000L
        return when {
            lots > 0L && odd == 0L -> {
                if (shortForm) "${formatWithCommas(lots.toDouble(), 0)} 張"
                else "${formatWithCommas(lots.toDouble(), 0)} 張（${formatWithCommas(roundedShares.toDouble(), 0)} 股）"
            }
            lots > 0L && odd > 0L -> {
                if (shortForm) "${lots} 張 ${odd} 股"
                else "${lots} 張 ${odd} 股（${formatWithCommas(roundedShares.toDouble(), 0)} 股）"
            }
            else -> {
                if (shortForm) "${formatWithCommas(roundedShares.toDouble(), 0)} 股"
                else "${formatWithCommas(roundedShares.toDouble(), 0)} 股（零股）"
            }
        }
    }
    return "${formatPortfolioShares(shares)} 股"
}

/**
 * Rounds sell quantity according to market convention:
 * - TW: prefers whole lots (1,000 shares) whenever holding >= 2 lots; for single-lot holdings,
 *   partial exits resolve to whole 1 lot unless odd-lot shares already exist; pure odd-lot holdings
 *   round to 100-share increments (or exact shares if < 100).
 * - US: whole shares when holding >= 2 shares; fractional (2 decimals) when holding < 2 shares.
 */
internal fun roundSellActionShares(
    holdingShares: Double,
    fraction: Double,
    isTwMarket: Boolean,
    fullExit: Boolean = false
): Double {
    if (!holdingShares.isFinite() || holdingShares <= PORTFOLIO_EPSILON) return 0.0
    if (fullExit || fraction >= 0.95) return holdingShares

    val clamped = fraction.coerceIn(0.10, 0.95)
    if (isTwMarket) {
        val totalRounded = round(holdingShares)
        val wholeLots = floor(totalRounded / TW_LOT_SHARES).toLong()
        if (wholeLots >= 2L) {
            val sellLots = round(wholeLots * clamped).toLong().coerceIn(1L, wholeLots - 1L)
            return sellLots * TW_LOT_SHARES
        }
        if (wholeLots == 1L) {
            val oddPart = totalRounded - TW_LOT_SHARES
            if (oddPart >= 100.0 && clamped <= 0.55) {
                return oddPart
            }
            // User prefers whole lots in TW: for a single 1-lot holding, exit the whole 1 lot cleanly
            return TW_LOT_SHARES
        }
        // Pure odd-lot holding (< 1,000 shares)
        if (totalRounded >= 200.0) {
            val raw = totalRounded * clamped
            val step100 = (round(raw / 100.0) * 100.0).coerceIn(100.0, totalRounded - 100.0)
            return step100
        }
        if (totalRounded >= 2.0) {
            return round(totalRounded * clamped).coerceIn(1.0, totalRounded - 1.0)
        }
        return totalRounded
    }

    // US market
    if (holdingShares >= 2.0) {
        val maxPartial = max(1.0, floor(holdingShares) - if (holdingShares == floor(holdingShares)) 1.0 else 0.0)
        return round(holdingShares * clamped).coerceIn(1.0, maxPartial)
    }
    val frac = round(holdingShares * clamped * 100.0) / 100.0
    return if (frac >= 0.01 && frac < holdingShares) frac else holdingShares
}

/**
 * Rounds buy / average-down quantity according to market convention and optional budget:
 * - TW: prefers whole lots (1,000 shares). If customBudget is given and covers >= 1 lot, buys whole lots;
 *   if customBudget is smaller than 1 lot, falls back to odd-lot shares so the user still gets a usable calculation.
 * - US: whole shares when budget >= 1 share price; fractional (2 decimals) when budget < 1 share price.
 */
internal fun roundBuyActionShares(
    buyPrice: Double,
    holdingShares: Double,
    defaultFraction: Double,
    isTwMarket: Boolean,
    customBudget: Double?
): Pair<Double, Boolean> { // (shares, usedOddLotFallback)
    if (!buyPrice.isFinite() || buyPrice <= 0.0) return Pair(0.0, false)

    if (customBudget != null && customBudget.isFinite() && customBudget > 0.0) {
        if (isTwMarket) {
            val lotCost = buyPrice * TW_LOT_SHARES
            val lots = floor(customBudget / lotCost).toLong()
            if (lots >= 1L) {
                return Pair(lots * TW_LOT_SHARES, false)
            }
            val rawOdd = floor(customBudget / buyPrice)
            val cleanOdd = if (rawOdd >= 100.0) floor(rawOdd / 10.0) * 10.0 else rawOdd
            return Pair(cleanOdd.coerceAtLeast(0.0), cleanOdd > 0.0)
        }
        if (customBudget >= buyPrice) {
            return Pair(floor(customBudget / buyPrice), false)
        }
        val frac = floor((customBudget / buyPrice) * 100.0) / 100.0
        return Pair(frac.coerceAtLeast(0.0), frac > 0.0)
    }

    // No custom budget -> size relative to existing holding (or 1 unit if flat)
    if (isTwMarket) {
        if (holdingShares >= TW_LOT_SHARES) {
            val currentLots = floor(holdingShares / TW_LOT_SHARES).toLong()
            val addLots = max(1L, round(currentLots * defaultFraction).toLong())
            return Pair(addLots * TW_LOT_SHARES, false)
        }
        if (holdingShares > PORTFOLIO_EPSILON) {
            val raw = holdingShares * defaultFraction
            val cleanOdd = if (holdingShares >= 100.0) {
                max(100.0, round(raw / 100.0) * 100.0)
            } else {
                max(1.0, round(raw))
            }
            return Pair(cleanOdd, true)
        }
        return Pair(TW_LOT_SHARES, false)
    }

    if (holdingShares >= 2.0) {
        return Pair(max(1.0, round(holdingShares * defaultFraction)), false)
    }
    if (holdingShares > PORTFOLIO_EPSILON) {
        val frac = round(holdingShares * defaultFraction * 100.0) / 100.0
        return Pair(max(0.1, frac), true)
    }
    return Pair(max(1.0, floor(3000.0 / buyPrice)), false)
}

internal fun defaultReferenceBudget(isTwMarket: Boolean, unitPrice: Double): Double {
    if (!unitPrice.isFinite() || unitPrice <= 0.0) return if (isTwMarket) 200_000.0 else 3_000.0
    return if (isTwMarket) {
        val oneLot = unitPrice * TW_LOT_SHARES
        max(200_000.0, oneLot)
    } else {
        max(3_000.0, unitPrice * 5.0)
    }
}

internal fun computePositionActionPlan(
    report: TradeSignalReport,
    isTwMarket: Boolean,
    holdingPosition: StockPositionSummary?,
    srSummary: SupportResistanceSummary? = null,
    profile: PositionRiskProfile = PositionRiskProfile.BALANCED,
    customAddBudget: Double? = null
): PositionActionPlan {
    val plan = report.pricePlan
    val livePrice = plan.currentPrice
    val atr = plan.atr14.coerceAtLeast(livePrice * 0.008)
    val score = report.compositeScore
    val stance = report.stance
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }
    val fmtQty: (Double) -> String = { q -> formatActionQuantity(q, isTwMarket, shortForm = false) }
    val fmtShortQty: (Double) -> String = { q -> formatActionQuantity(q, isTwMarket, shortForm = true) }

    val selectedSr = srSummary?.forTimeframe(report.horizon.srTimeframe)
    val s1 = selectedSr?.supports?.firstOrNull()
    val s2 = selectedSr?.supports?.getOrNull(1)

    val validBudget = customAddBudget?.takeIf { it.isFinite() && it > 0.0 }

    // ======================== CASE 0: FLAT (NO HOLDING) ========================
    if (holdingPosition == null || !holdingPosition.isOpen) {
        val entryPrice = if (plan.inBuyZone) {
            livePrice
        } else {
            ((plan.buyZoneLow + plan.buyZoneHigh) / 2.0).coerceAtMost(livePrice)
        }
        val baseBudget = validBudget ?: defaultReferenceBudget(isTwMarket, entryPrice)
        val stagedBudget = baseBudget * profile.flatRiskFraction
        val (entryQty, usedOddFallback) = roundBuyActionShares(
            buyPrice = entryPrice,
            holdingShares = 0.0,
            defaultFraction = 1.0,
            isTwMarket = isTwMarket,
            customBudget = stagedBudget
        )
        val safeEntryQty = if (entryQty > PORTFOLIO_EPSILON) entryQty else if (isTwMarket) TW_LOT_SHARES else 1.0
        val entryCost = safeEntryQty * entryPrice
        val stopLossRisk = (plan.stopLoss - entryPrice) * safeEntryQty
        val stopLossPct = if (entryPrice > 0.0) ((plan.stopLoss - entryPrice) / entryPrice) * 100.0 else 0.0
        val tp1SellQty = roundSellActionShares(safeEntryQty, profile.tp1Fraction, isTwMarket)
        val tp1Gain = (plan.target1 - entryPrice) * tp1SellQty
        val tp1Pct = if (entryPrice > 0.0) ((plan.target1 - entryPrice) / entryPrice) * 100.0 else 0.0
        val oddHint = if (usedOddFallback && isTwMarket) "（預算不足 1 張，改以零股試算）" else ""

        val steps = buildList {
            val buyTrigger = if (plan.inBuyZone) {
                "現價已落買區（${fmt(plan.buyZoneLow)} ~ ${fmt(plan.buyZoneHigh)}）"
            } else {
                "拉回至買區 ${fmt(plan.buyZoneLow)} ~ ${fmt(plan.buyZoneHigh)}"
            }
            add(
                PositionActionStep(
                    kind = PositionActionKind.FLAT_ENTRY_BUY,
                    severity = if (stance == TradeActionStance.STRONG_BUY || stance == TradeActionStance.BUY_ZONE) {
                        HoldingAdviceSeverity.POSITIVE
                    } else {
                        HoldingAdviceSeverity.NEUTRAL
                    },
                    title = "分批試單買進 ${fmtQty(safeEntryQty)}",
                    triggerLabel = buyTrigger,
                    triggerPrice = entryPrice,
                    actionShares = safeEntryQty,
                    isBuy = true,
                    orderValue = entryCost,
                    remainingShares = safeEntryQty,
                    note = "依「${profile.label}」風格與試算資金 ${formatPortfolioCurrency(baseBudget, isTwMarket)} 配置第一批約 ${formatPortfolioCurrency(entryCost, isTwMarket)}$oddHint。"
                )
            )
            add(
                PositionActionStep(
                    kind = PositionActionKind.STOP_LOSS_SELL,
                    severity = HoldingAdviceSeverity.DANGER,
                    title = "跌破 ${fmt(plan.stopLoss)} 全數停損 ${fmtQty(safeEntryQty)}",
                    triggerLabel = "進場後跌破結構停損 ${fmt(plan.stopLoss)}",
                    triggerPrice = plan.stopLoss,
                    actionShares = safeEntryQty,
                    isBuy = false,
                    orderValue = safeEntryQty * plan.stopLoss,
                    remainingShares = 0.0,
                    projectedPnl = stopLossRisk,
                    projectedReturnPct = stopLossPct,
                    note = "預設停損最大虧損約 ${formatPortfolioCurrency(stopLossRisk, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(stopLossPct)}），進場前先確認可承受此風險。"
                )
            )
            add(
                PositionActionStep(
                    kind = PositionActionKind.TAKE_PROFIT_TARGET,
                    severity = HoldingAdviceSeverity.POSITIVE,
                    title = "達目標 1（${fmt(plan.target1)}）賣出 ${fmtQty(tp1SellQty)}",
                    triggerLabel = "上漲至目標 1：${fmt(plan.target1)}",
                    triggerPrice = plan.target1,
                    actionShares = tp1SellQty,
                    isBuy = false,
                    orderValue = tp1SellQty * plan.target1,
                    remainingShares = (safeEntryQty - tp1SellQty).coerceAtLeast(0.0),
                    projectedPnl = tp1Gain,
                    projectedReturnPct = tp1Pct,
                    note = "達標先落袋約 ${formatPortfolioCurrency(tp1Gain, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(tp1Pct)}），其餘部位再看目標 2（${fmt(plan.target2)}）。"
                )
            )
        }

        val oneLiner = if (stance == TradeActionStance.REDUCE_ZONE || stance == TradeActionStance.SELL_CAUTION) {
            "空手暫勿追高｜等拉回 ${fmt(plan.buyZoneHigh)} 試單 ${fmtShortQty(safeEntryQty)}"
        } else {
            "空手試算｜${fmt(entryPrice)} 買 ${fmtShortQty(safeEntryQty)}，破 ${fmt(plan.stopLoss)} 停損"
        }

        return PositionActionPlan(
            symbol = report.symbol,
            isTwMarket = isTwMarket,
            profile = profile,
            isHolding = false,
            currentPrice = livePrice,
            currentShares = 0.0,
            averageCost = 0.0,
            primaryTag = if (plan.inBuyZone && score >= 55) "空手：買區試單試算" else "空手：建倉劇本試算",
            primarySeverity = report.holdingAdvice.severity,
            primaryHeadline = report.holdingAdvice.headline,
            summaryOneLiner = oneLiner,
            trailingStopPrice = null,
            hardStopPrice = plan.stopLoss,
            target1Price = plan.target1,
            target2Price = plan.target2,
            reboundExitPrice = null,
            effectiveBudgetUsed = baseBudget,
            steps = steps
        )
    }

    // ======================== HOLDING POSITION ========================
    val shares = holdingPosition.holdingShares
    val avgCost = holdingPosition.averageCost.takeIf { it > 0.0 } ?: livePrice
    val retPct = holdingPosition.unrealizedReturnPct
    val weightPct = holdingPosition.weightPct

    // Compute profile-aware trailing stop (strictly below livePrice)
    val trailingStop: Double? = if (retPct > 0.0) {
        val profitFloor = avgCost + (livePrice - avgCost) * profile.trailingProfitFloorRatio
        val atrTrail = livePrice - profile.trailingAtrBuffer * atr
        val structTrail = max(s1?.low ?: plan.stopLoss, plan.stopLoss)
        if (retPct >= 5.0) {
            val candidate = max(avgCost * 1.005, min(atrTrail, max(profitFloor, structTrail)))
            candidate.coerceIn(avgCost * 1.002, livePrice * 0.988)
        } else {
            val candidate = max(plan.stopLoss, min(avgCost * 0.995, atrTrail))
            candidate.coerceAtMost(livePrice * 0.988)
        }
    } else {
        null
    }

    // Compute hard stop (strictly below livePrice when possible)
    val hardStop = if (livePrice > plan.stopLoss * 1.005) {
        plan.stopLoss
    } else {
        val lowerS2 = s2?.low?.takeIf { it > 0.0 && it < livePrice * 0.985 }
        lowerS2 ?: (livePrice - max(livePrice * 0.03, 0.9 * atr)).coerceAtLeast(0.01)
    }

    // Compute realistic rebound-exit price when underwater (strictly above livePrice)
    val reboundExitPrice: Double? = if (retPct <= 0.0) {
        val minRebound = livePrice * 1.015
        val targetRef = max(plan.target1, minRebound)
        when {
            avgCost in minRebound..(targetRef * 1.04) -> avgCost
            else -> targetRef
        }
    } else {
        null
    }

    // Helper to build average-down (or blocked) step when underwater
    fun buildAverageDownStep(): PositionActionStep {
        val weightBlocked = weightPct >= profile.avgDownMaxWeightPct
        val scoreBlocked = score < profile.avgDownScoreMin
        val profileBlocked = !profile.allowAverageDown

        if (profileBlocked || weightBlocked || scoreBlocked) {
            val reason = when {
                profileBlocked -> "目前為「${profile.label}」風格，紀律原則為虧損部位不主動攤平，優先嚴控風險。"
                scoreBlocked -> "目前多因子評分僅 $score 分（${profile.label}風格需 ≥ ${profile.avgDownScoreMin} 分），弱勢下檔未止穩前不宜接刀攤平。"
                else -> "此檔已佔投資組合 ${formatOneDecimal(weightPct)}%（達「${profile.label}」單檔上限 ${formatOneDecimal(profile.avgDownMaxWeightPct)}%），避免過度集中。"
            }
            return PositionActionStep(
                kind = PositionActionKind.AVERAGE_DOWN_BLOCKED,
                severity = HoldingAdviceSeverity.WARNING,
                title = "目前不建議攤平加碼",
                triggerLabel = "安全閘門攔截（先守紀律，不盲目加碼）",
                triggerPrice = null,
                actionShares = 0.0,
                isBuy = false,
                orderValue = 0.0,
                remainingShares = shares,
                note = reason
            )
        }

        val buyPrice = when {
            livePrice in plan.buyZoneLow..plan.buyZoneHigh ->
                ((plan.buyZoneLow + min(livePrice, plan.buyZoneHigh)) / 2.0).coerceAtMost(livePrice)
            livePrice > plan.buyZoneHigh -> plan.buyZoneHigh
            else -> s2?.center?.takeIf { it > 0.0 && it < livePrice } ?: (livePrice - 0.5 * atr).coerceAtLeast(0.01)
        }
        val (buyQty, usedOddFallback) = roundBuyActionShares(
            buyPrice = buyPrice,
            holdingShares = shares,
            defaultFraction = profile.defaultAvgDownFraction,
            isTwMarket = isTwMarket,
            customBudget = validBudget
        )
        if (buyQty <= PORTFOLIO_EPSILON) {
            return PositionActionStep(
                kind = PositionActionKind.AVERAGE_DOWN_BLOCKED,
                severity = HoldingAdviceSeverity.NEUTRAL,
                title = "設定預算不足以買進",
                triggerLabel = "拉回買區參考價 ${fmt(buyPrice)}",
                triggerPrice = buyPrice,
                actionShares = 0.0,
                isBuy = true,
                orderValue = 0.0,
                remainingShares = shares,
                note = "目前輸入的加碼預算低於單單位買進門檻，請提高試算預算或改以減碼控險為主。"
            )
        }
        val addCost = buyQty * buyPrice
        val newTotalShares = shares + buyQty
        val newAvgCost = (shares * avgCost + addCost) / newTotalShares
        val oldGapPct = ((avgCost - livePrice) / livePrice) * 100.0
        val newGapPct = ((newAvgCost - livePrice) / livePrice) * 100.0
        val oddHint = if (usedOddFallback && isTwMarket && validBudget != null) "（預算不足 1 張，改以零股試算）" else ""

        return PositionActionStep(
            kind = PositionActionKind.AVERAGE_DOWN_BUY,
            severity = HoldingAdviceSeverity.POSITIVE,
            title = "於 ${fmt(buyPrice)} 買進 ${fmtQty(buyQty)} 攤平",
            triggerLabel = "拉回支撐買區（${fmt(plan.buyZoneLow)} ~ ${fmt(plan.buyZoneHigh)}）止穩",
            triggerPrice = buyPrice,
            actionShares = buyQty,
            isBuy = true,
            orderValue = addCost,
            remainingShares = newTotalShares,
            newAverageCost = newAvgCost,
            note = "投入約 ${formatPortfolioCurrency(addCost, isTwMarket)}$oddHint，均價可由 ${fmt(avgCost)} 降至 ${fmt(newAvgCost)}（離現價回本距離由 +${formatOneDecimal(max(0.0, oldGapPct))}% 縮至 +${formatOneDecimal(max(0.0, newGapPct))}%），總部位達 ${fmtShortQty(newTotalShares)}。"
        )
    }

    // ==================== REGIME A: HIGH PROFIT IN SELL/CAUTION ZONE ====================
    if (retPct >= 10.0 && (plan.inSellZone || stance == TradeActionStance.REDUCE_ZONE || stance == TradeActionStance.SELL_CAUTION)) {
        val sellPrice1 = max(livePrice, plan.sellZoneLow)
        val tp1Qty = roundSellActionShares(shares, profile.tp1Fraction, isTwMarket)
        val remAfterTp1 = (shares - tp1Qty).coerceAtLeast(0.0)
        val tp1Pnl = (sellPrice1 - avgCost) * tp1Qty
        val tp1Ret = ((sellPrice1 - avgCost) / avgCost) * 100.0
        val trailPrice = trailingStop ?: max(avgCost * 1.02, plan.stopLoss)

        val steps = buildList {
            add(
                PositionActionStep(
                    kind = PositionActionKind.TAKE_PROFIT_TARGET,
                    severity = HoldingAdviceSeverity.WARNING,
                    title = "高檔區先賣出 ${fmtQty(tp1Qty)} 獲利了結",
                    triggerLabel = "現價〜壓力區 ${fmt(plan.sellZoneLow)} ~ ${fmt(plan.sellZoneHigh)}",
                    triggerPrice = sellPrice1,
                    actionShares = tp1Qty,
                    isBuy = false,
                    orderValue = tp1Qty * sellPrice1,
                    remainingShares = remAfterTp1,
                    projectedPnl = tp1Pnl,
                    projectedReturnPct = tp1Ret,
                    note = if (remAfterTp1 > PORTFOLIO_EPSILON) {
                        "分批入袋約 ${formatPortfolioCurrency(tp1Pnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(tp1Ret)}），保留 ${fmtShortQty(remAfterTp1)} 拚波段延伸。"
                    } else {
                        "此檔為單一單位部位，達高檔壓力先整批入袋約 ${formatPortfolioCurrency(tp1Pnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(tp1Ret)}）。"
                    }
                )
            )
            if (remAfterTp1 > PORTFOLIO_EPSILON) {
                val trailPnl = (trailPrice - avgCost) * remAfterTp1
                val trailRet = ((trailPrice - avgCost) / avgCost) * 100.0
                add(
                    PositionActionStep(
                        kind = PositionActionKind.TRAILING_STOP_PROFIT,
                        severity = HoldingAdviceSeverity.POSITIVE,
                        title = "跌破 ${fmt(trailPrice)} 賣出剩餘 ${fmtQty(remAfterTp1)} 停利",
                        triggerLabel = "剩餘部位移動停利線：${fmt(trailPrice)}",
                        triggerPrice = trailPrice,
                        actionShares = remAfterTp1,
                        isBuy = false,
                        orderValue = remAfterTp1 * trailPrice,
                        remainingShares = 0.0,
                        projectedPnl = trailPnl,
                        projectedReturnPct = trailRet,
                        note = "若轉弱跌破移動停利線，剩餘部位全出仍可鎖定約 ${formatPortfolioCurrency(trailPnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(trailRet)}）獲利。"
                    )
                )
                if (plan.target2 > sellPrice1 * 1.015) {
                    val tp2Qty = roundSellActionShares(remAfterTp1, profile.tp2Fraction, isTwMarket)
                    val tp2Pnl = (plan.target2 - avgCost) * tp2Qty
                    val tp2Ret = ((plan.target2 - avgCost) / avgCost) * 100.0
                    add(
                        PositionActionStep(
                            kind = PositionActionKind.TAKE_PROFIT_TARGET,
                            severity = HoldingAdviceSeverity.POSITIVE,
                            title = "續抱衝高至 ${fmt(plan.target2)} 再賣 ${fmtQty(tp2Qty)}",
                            triggerLabel = "延伸目標 2：${fmt(plan.target2)}",
                            triggerPrice = plan.target2,
                            actionShares = tp2Qty,
                            isBuy = false,
                            orderValue = tp2Qty * plan.target2,
                            remainingShares = (remAfterTp1 - tp2Qty).coerceAtLeast(0.0),
                            projectedPnl = tp2Pnl,
                            projectedReturnPct = tp2Ret,
                            note = "若強勢突破壓力續攻目標 2，這批可再入袋 ${formatPortfolioCurrency(tp2Pnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(tp2Ret)}）。"
                        )
                    )
                }
            }
        }

        val oneLiner = if (remAfterTp1 > PORTFOLIO_EPSILON) {
            "分批停利｜${fmt(sellPrice1)} 賣 ${fmtShortQty(tp1Qty)}，破 ${fmt(trailPrice)} 全停利"
        } else {
            "高檔停利｜${fmt(sellPrice1)} 附近賣 ${fmtShortQty(tp1Qty)} 入袋"
        }

        return PositionActionPlan(
            symbol = report.symbol,
            isTwMarket = isTwMarket,
            profile = profile,
            isHolding = true,
            currentPrice = livePrice,
            currentShares = shares,
            averageCost = avgCost,
            primaryTag = "持股：分批獲利了結",
            primarySeverity = HoldingAdviceSeverity.WARNING,
            primaryHeadline = "帳面獲利 ${formatPortfolioSignedPercent(retPct)} 且進入高檔壓力，先收割部分利潤",
            summaryOneLiner = oneLiner,
            trailingStopPrice = trailPrice,
            hardStopPrice = hardStop,
            target1Price = plan.target1,
            target2Price = plan.target2,
            reboundExitPrice = null,
            effectiveBudgetUsed = validBudget,
            steps = steps
        )
    }

    // ==================== REGIME B: IN PROFIT (HOLD & TRAIL) ====================
    if (retPct > 0.0) {
        val trailPrice = trailingStop ?: max(avgCost, plan.stopLoss)
        val tp1Price = max(plan.target1, livePrice * 1.01)
        val tp1Qty = roundSellActionShares(shares, profile.tp1Fraction, isTwMarket)
        val remAfterTp1 = (shares - tp1Qty).coerceAtLeast(0.0)
        val tp1Pnl = (tp1Price - avgCost) * tp1Qty
        val tp1Ret = ((tp1Price - avgCost) / avgCost) * 100.0
        val trailAllPnl = (trailPrice - avgCost) * shares
        val trailAllRet = ((trailPrice - avgCost) / avgCost) * 100.0

        val steps = buildList {
            add(
                PositionActionStep(
                    kind = PositionActionKind.TAKE_PROFIT_TARGET,
                    severity = HoldingAdviceSeverity.POSITIVE,
                    title = "持股續抱，等 ${fmt(tp1Price)} 賣出 ${fmtQty(tp1Qty)} 停利",
                    triggerLabel = "達第一目標價：${fmt(tp1Price)}",
                    triggerPrice = tp1Price,
                    actionShares = tp1Qty,
                    isBuy = false,
                    orderValue = tp1Qty * tp1Price,
                    remainingShares = remAfterTp1,
                    projectedPnl = tp1Pnl,
                    projectedReturnPct = tp1Ret,
                    note = if (remAfterTp1 > PORTFOLIO_EPSILON) {
                        "獲利了結約 ${formatPortfolioCurrency(tp1Pnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(tp1Ret)}），剩餘 ${fmtShortQty(remAfterTp1)} 續抱看目標 2（${fmt(plan.target2)}）。"
                    } else {
                        "達標整批出場可獲利約 ${formatPortfolioCurrency(tp1Pnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(tp1Ret)}）；若趨勢續強亦可改守移動停利續抱。"
                    }
                )
            )
            add(
                PositionActionStep(
                    kind = PositionActionKind.TRAILING_STOP_PROFIT,
                    severity = if (score >= 52) HoldingAdviceSeverity.NEUTRAL else HoldingAdviceSeverity.WARNING,
                    title = "續抱防守：跌破 ${fmt(trailPrice)} 賣出 ${fmtQty(shares)} 停利",
                    triggerLabel = "移動停利／保本防守線：${fmt(trailPrice)}",
                    triggerPrice = trailPrice,
                    actionShares = shares,
                    isBuy = false,
                    orderValue = shares * trailPrice,
                    remainingShares = 0.0,
                    projectedPnl = trailAllPnl,
                    projectedReturnPct = trailAllRet,
                    note = if (trailAllPnl >= 0.0) {
                        "守住獲利不回吐：跌破此價全數停利仍可保留約 ${formatPortfolioCurrency(trailAllPnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(trailAllRet)}）。"
                    } else {
                        "目前獲利緩衝較薄，跌破 ${fmt(trailPrice)} 先停損／保本控險（預估 ${formatPortfolioCurrency(trailAllPnl, isTwMarket, signed = true)}）。"
                    }
                )
            )
            if (remAfterTp1 > PORTFOLIO_EPSILON && plan.target2 > tp1Price * 1.015) {
                val tp2Qty = roundSellActionShares(remAfterTp1, profile.tp2Fraction, isTwMarket)
                val tp2Pnl = (plan.target2 - avgCost) * tp2Qty
                val tp2Ret = ((plan.target2 - avgCost) / avgCost) * 100.0
                add(
                    PositionActionStep(
                        kind = PositionActionKind.TAKE_PROFIT_TARGET,
                        severity = HoldingAdviceSeverity.POSITIVE,
                        title = "波段達目標 2（${fmt(plan.target2)}）再賣 ${fmtQty(tp2Qty)}",
                        triggerLabel = "波段第二目標價：${fmt(plan.target2)}",
                        triggerPrice = plan.target2,
                        actionShares = tp2Qty,
                        isBuy = false,
                        orderValue = tp2Qty * plan.target2,
                        remainingShares = (remAfterTp1 - tp2Qty).coerceAtLeast(0.0),
                        projectedPnl = tp2Pnl,
                        projectedReturnPct = tp2Ret,
                        note = "若突破目標 1 續攻，第二批可再實現約 ${formatPortfolioCurrency(tp2Pnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(tp2Ret)}）。"
                    )
                )
            }
        }

        val isHealthy = score >= 52
        return PositionActionPlan(
            symbol = report.symbol,
            isTwMarket = isTwMarket,
            profile = profile,
            isHolding = true,
            currentPrice = livePrice,
            currentShares = shares,
            averageCost = avgCost,
            primaryTag = if (isHealthy) "持股：續抱／移動停利" else "持股：獲利防守警戒",
            primarySeverity = if (isHealthy) HoldingAdviceSeverity.POSITIVE else HoldingAdviceSeverity.WARNING,
            primaryHeadline = if (isHealthy) {
                "帳面獲利 ${formatPortfolioSignedPercent(retPct)}，可續抱看目標並以移動停利護航"
            } else {
                "帳面獲利 ${formatPortfolioSignedPercent(retPct)}，動能轉弱請嚴守移動停利"
            },
            summaryOneLiner = if (isHealthy) {
                "續抱｜目標 ${fmt(tp1Price)} 賣 ${fmtShortQty(tp1Qty)}，跌破 ${fmt(trailPrice)} 停利"
            } else {
                "防回吐｜跌破 ${fmt(trailPrice)} 賣 ${fmtShortQty(shares)} 停利"
            },
            trailingStopPrice = trailPrice,
            hardStopPrice = hardStop,
            target1Price = tp1Price,
            target2Price = plan.target2,
            reboundExitPrice = null,
            effectiveBudgetUsed = validBudget,
            steps = steps
        )
    }

    // ==================== REGIME C: BROKEN STOP OR DEEP LOSS ====================
    val brokenStop = livePrice <= plan.stopLoss * 1.005
    if (brokenStop && score < 52) {
        val immQty = roundSellActionShares(shares, profile.partialStopFraction, isTwMarket)
        val remAfterImm = (shares - immQty).coerceAtLeast(0.0)
        val immPnl = (livePrice - avgCost) * immQty
        val immRet = ((livePrice - avgCost) / avgCost) * 100.0
        val rebPrice = reboundExitPrice ?: max(plan.target1, livePrice * 1.03)

        val steps = buildList {
            add(
                PositionActionStep(
                    kind = PositionActionKind.IMMEDIATE_STOP_REDUCE,
                    severity = HoldingAdviceSeverity.DANGER,
                    title = "現價 ${fmt(livePrice)} 附近先停損賣出 ${fmtQty(immQty)}",
                    triggerLabel = "已跌破原停損 ${fmt(plan.stopLoss)} 且結構偏空",
                    triggerPrice = livePrice,
                    actionShares = immQty,
                    isBuy = false,
                    orderValue = immQty * livePrice,
                    remainingShares = remAfterImm,
                    projectedPnl = immPnl,
                    projectedReturnPct = immRet,
                    note = if (remAfterImm > PORTFOLIO_EPSILON) {
                        "先實現虧損約 ${formatPortfolioCurrency(immPnl, isTwMarket, signed = true)} 降低曝險，避免破底擴大損失；剩餘 ${fmtShortQty(remAfterImm)} 觀察反彈減虧。"
                    } else {
                        "此檔為單一單位部位且已破位轉弱，建議果斷全數停損（約 ${formatPortfolioCurrency(immPnl, isTwMarket, signed = true)}）保留資金。"
                    }
                )
            )
            if (remAfterImm > PORTFOLIO_EPSILON) {
                val rebPnl = (rebPrice - avgCost) * remAfterImm
                val rebRet = ((rebPrice - avgCost) / avgCost) * 100.0
                val savedVsNow = (rebPrice - livePrice) * remAfterImm
                add(
                    PositionActionStep(
                        kind = PositionActionKind.REBOUND_STOP_EXIT,
                        severity = HoldingAdviceSeverity.WARNING,
                        title = "剩餘 ${fmtQty(remAfterImm)} 等回升至 ${fmt(rebPrice)} 停損",
                        triggerLabel = "反彈壓力／減虧出場價：${fmt(rebPrice)}",
                        triggerPrice = rebPrice,
                        actionShares = remAfterImm,
                        isBuy = false,
                        orderValue = remAfterImm * rebPrice,
                        remainingShares = 0.0,
                        projectedPnl = rebPnl,
                        projectedReturnPct = rebRet,
                        note = "若短線超賣反彈至 ${fmt(rebPrice)} 出場，可比現在賣出多挽回約 ${formatPortfolioCurrency(savedVsNow, isTwMarket)}。"
                    )
                )
                val floorPnl = (hardStop - avgCost) * remAfterImm
                val floorRet = ((hardStop - avgCost) / avgCost) * 100.0
                add(
                    PositionActionStep(
                        kind = PositionActionKind.STOP_LOSS_SELL,
                        severity = HoldingAdviceSeverity.DANGER,
                        title = "再破 ${fmt(hardStop)} 清倉剩餘 ${fmtQty(remAfterImm)}",
                        triggerLabel = "最後停損底線：${fmt(hardStop)}",
                        triggerPrice = hardStop,
                        actionShares = remAfterImm,
                        isBuy = false,
                        orderValue = remAfterImm * hardStop,
                        remainingShares = 0.0,
                        projectedPnl = floorPnl,
                        projectedReturnPct = floorRet,
                        note = "若反彈失敗再度破底，剩餘部位全數止血（預估 ${formatPortfolioCurrency(floorPnl, isTwMarket, signed = true)}），絕不凹單。"
                    )
                )
            }
            add(buildAverageDownStep())
        }

        return PositionActionPlan(
            symbol = report.symbol,
            isTwMarket = isTwMarket,
            profile = profile,
            isHolding = true,
            currentPrice = livePrice,
            currentShares = shares,
            averageCost = avgCost,
            primaryTag = "持股：立即控險停損",
            primarySeverity = HoldingAdviceSeverity.DANGER,
            primaryHeadline = "已跌破結構停損且趨勢偏弱，優先減碼止血",
            summaryOneLiner = if (remAfterImm > PORTFOLIO_EPSILON) {
                "立即停損｜現價先賣 ${fmtShortQty(immQty)}，破 ${fmt(hardStop)} 清倉"
            } else {
                "立即停損｜已破 ${fmt(plan.stopLoss)}，建議賣出 ${fmtShortQty(immQty)}"
            },
            trailingStopPrice = null,
            hardStopPrice = hardStop,
            target1Price = plan.target1,
            target2Price = plan.target2,
            reboundExitPrice = rebPrice,
            effectiveBudgetUsed = validBudget,
            steps = steps
        )
    }

    // ==================== REGIME D: UNDERWATER (REBOUND EXIT / STOP / CONDITIONAL AVG DOWN) ====================
    val isDeepLoss = retPct <= -10.0
    val rebPrice = reboundExitPrice ?: max(plan.target1, livePrice * 1.02)
    val rebQty = roundSellActionShares(shares, profile.partialStopFraction, isTwMarket)
    val remAfterReb = (shares - rebQty).coerceAtLeast(0.0)
    val rebPnl = (rebPrice - avgCost) * rebQty
    val rebRet = ((rebPrice - avgCost) / avgCost) * 100.0
    val savedVsNow = (rebPrice - livePrice) * rebQty

    val stopQty = if (profile == PositionRiskProfile.CONSERVATIVE || isDeepLoss) {
        shares
    } else {
        roundSellActionShares(shares, profile.partialStopFraction, isTwMarket)
    }
    val remAfterStop = (shares - stopQty).coerceAtLeast(0.0)
    val stopPnl = (hardStop - avgCost) * stopQty
    val stopRet = ((hardStop - avgCost) / avgCost) * 100.0

    val avgDownStep = buildAverageDownStep()
    val canAvgDown = avgDownStep.kind == PositionActionKind.AVERAGE_DOWN_BUY

    val steps = buildList {
        if (isDeepLoss) {
            // Deep loss: prioritize rebound exit & hard stop first, then average-down gate
            add(
                PositionActionStep(
                    kind = PositionActionKind.REBOUND_STOP_EXIT,
                    severity = HoldingAdviceSeverity.WARNING,
                    title = "續抱等回升至 ${fmt(rebPrice)} 賣出 ${fmtQty(rebQty)} 減虧",
                    triggerLabel = "反彈壓力／減虧停損價：${fmt(rebPrice)}",
                    triggerPrice = rebPrice,
                    actionShares = rebQty,
                    isBuy = false,
                    orderValue = rebQty * rebPrice,
                    remainingShares = remAfterReb,
                    projectedPnl = rebPnl,
                    projectedReturnPct = rebRet,
                    note = "目前尚守防守線，不急於殺低；若反彈至 ${fmt(rebPrice)} 減碼可比現價多挽回 ${formatPortfolioCurrency(savedVsNow, isTwMarket)}（預估損益 ${formatPortfolioCurrency(rebPnl, isTwMarket, signed = true)}）。"
                )
            )
            add(
                PositionActionStep(
                    kind = PositionActionKind.STOP_LOSS_SELL,
                    severity = HoldingAdviceSeverity.DANGER,
                    title = "跌破 ${fmt(hardStop)} 停損賣出 ${fmtQty(stopQty)}",
                    triggerLabel = "跌破結構防守線：${fmt(hardStop)}",
                    triggerPrice = hardStop,
                    actionShares = stopQty,
                    isBuy = false,
                    orderValue = stopQty * hardStop,
                    remainingShares = remAfterStop,
                    projectedPnl = stopPnl,
                    projectedReturnPct = stopRet,
                    note = "若無法反彈反而跌破 ${fmt(hardStop)}，立即停損控制虧損在約 ${formatPortfolioCurrency(stopPnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(stopRet)}）。"
                )
            )
            add(avgDownStep)
        } else {
            // Mild underwater (-10%..0%): if favorable structure, put average-down first; else rebound & stop
            if (canAvgDown) {
                add(avgDownStep)
            }
            add(
                PositionActionStep(
                    kind = if (rebPnl >= 0.0) PositionActionKind.TAKE_PROFIT_TARGET else PositionActionKind.REBOUND_STOP_EXIT,
                    severity = if (rebPnl >= 0.0) HoldingAdviceSeverity.POSITIVE else HoldingAdviceSeverity.NEUTRAL,
                    title = if (rebPnl >= 0.0) {
                        "續抱等回升至 ${fmt(rebPrice)} 賣出 ${fmtQty(rebQty)} 解套獲利"
                    } else {
                        "續抱等回升至 ${fmt(rebPrice)} 賣出 ${fmtQty(rebQty)} 減虧停損"
                    },
                    triggerLabel = "上方目標／解套壓力：${fmt(rebPrice)}",
                    triggerPrice = rebPrice,
                    actionShares = rebQty,
                    isBuy = false,
                    orderValue = rebQty * rebPrice,
                    remainingShares = remAfterReb,
                    projectedPnl = rebPnl,
                    projectedReturnPct = rebRet,
                    note = "若順利回升至 ${fmt(rebPrice)} 出場 ${fmtShortQty(rebQty)}，預估損益 ${formatPortfolioCurrency(rebPnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(rebRet)}）。"
                )
            )
            add(
                PositionActionStep(
                    kind = PositionActionKind.STOP_LOSS_SELL,
                    severity = HoldingAdviceSeverity.DANGER,
                    title = "跌破 ${fmt(hardStop)} 賣出 ${fmtQty(stopQty)} 停損",
                    triggerLabel = "跌破下方防守價：${fmt(hardStop)}",
                    triggerPrice = hardStop,
                    actionShares = stopQty,
                    isBuy = false,
                    orderValue = stopQty * hardStop,
                    remainingShares = remAfterStop,
                    projectedPnl = stopPnl,
                    projectedReturnPct = stopRet,
                    note = "嚴防小套變深套：跌破 ${fmt(hardStop)} 先執行停損（約 ${formatPortfolioCurrency(stopPnl, isTwMarket, signed = true)}），剩餘 ${fmtShortQty(remAfterStop)}。"
                )
            )
            if (!canAvgDown) {
                add(avgDownStep)
            }
        }
    }

    val summaryLine = when {
        isDeepLoss -> "反彈減虧｜回升 ${fmt(rebPrice)} 賣 ${fmtShortQty(rebQty)}，破 ${fmt(hardStop)} 停損 ${fmtShortQty(stopQty)}"
        canAvgDown && avgDownStep.triggerPrice != null ->
            "拉回攤平｜${fmt(avgDownStep.triggerPrice)} 買 ${fmtShortQty(avgDownStep.actionShares)}，破 ${fmt(hardStop)} 停損"
        else ->
            "成本防守｜回升 ${fmt(rebPrice)} 賣 ${fmtShortQty(rebQty)}，破 ${fmt(hardStop)} 停損 ${fmtShortQty(stopQty)}"
    }

    return PositionActionPlan(
        symbol = report.symbol,
        isTwMarket = isTwMarket,
        profile = profile,
        isHolding = true,
        currentPrice = livePrice,
        currentShares = shares,
        averageCost = avgCost,
        primaryTag = when {
            isDeepLoss -> "持股：反彈減虧／控險"
            canAvgDown -> "持股：支撐攤平／防守"
            else -> "持股：區間觀察／嚴守停損"
        },
        primarySeverity = when {
            isDeepLoss -> HoldingAdviceSeverity.DANGER
            canAvgDown -> HoldingAdviceSeverity.POSITIVE
            else -> HoldingAdviceSeverity.NEUTRAL
        },
        primaryHeadline = when {
            isDeepLoss -> "帳面虧損 ${formatPortfolioSignedPercent(retPct)}，規劃反彈減虧與破線停損雙重紀律"
            canAvgDown -> "帳面小幅回檔 ${formatPortfolioSignedPercent(retPct)}，結構偏多可於買區分批攤平"
            else -> "帳面小幅回檔 ${formatPortfolioSignedPercent(retPct)}，暫不攤平、以反彈解套與停損線為主"
        },
        summaryOneLiner = summaryLine,
        trailingStopPrice = null,
        hardStopPrice = hardStop,
        target1Price = plan.target1,
        target2Price = plan.target2,
        reboundExitPrice = rebPrice,
        effectiveBudgetUsed = validBudget,
        steps = steps
    )
}
