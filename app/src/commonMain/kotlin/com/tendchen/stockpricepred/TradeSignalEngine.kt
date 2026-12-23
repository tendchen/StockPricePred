package com.tendchen.stockpricepred

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class TradeSignalHorizon(
    val code: String,
    val label: String,
    val srTimeframe: SrTimeframe,
    val stopAtrMultiplier: Double
) {
    SHORT("SHORT", "短線", SrTimeframe.SHORT, 0.65),
    MEDIUM("MEDIUM", "波段", SrTimeframe.MEDIUM, 1.0);

    companion object {
        fun fromCode(code: String): TradeSignalHorizon =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) } ?: SHORT
    }
}

enum class TradeActionStance(
    val label: String,
    val subtitle: String
) {
    STRONG_BUY("分批買進區", "多因子共鳴且風報比佳，具進場優勢"),
    BUY_ZONE("偏多／拉回買點", "結構偏多，可觀察分批佈局或回測買區"),
    HOLD_WAIT("觀望／區間震盪", "多空訊號分歧或現價風報比普通"),
    REDUCE_ZONE("偏空／逢高減碼", "接近壓力或動能轉弱，留意分批獲利了結"),
    SELL_CAUTION("高檔警戒／控險", "上檔空間受限且偏空訊號集中，嚴守紀律")
}

enum class HoldingAdviceSeverity {
    POSITIVE,
    NEUTRAL,
    WARNING,
    DANGER
}

data class SignalFactorScore(
    val key: String,
    val name: String,
    val score: Int,           // 0..100 (50 = neutral)
    val weight: Double,
    val summary: String,
    val isAvailable: Boolean
)

data class TradePricePlan(
    val currentPrice: Double,
    val atr14: Double,
    val buyZoneLow: Double,
    val buyZoneHigh: Double,
    val sellZoneLow: Double,
    val sellZoneHigh: Double,
    val target1: Double,
    val target2: Double,
    val stopLoss: Double,
    val upsidePct: Double,
    val target2UpsidePct: Double,
    val downsideRiskPct: Double,
    val currentRiskReward: Double?,
    val pullbackRiskReward: Double?,
    val inBuyZone: Boolean,
    val inSellZone: Boolean,
    val supportRefCode: String?,
    val resistanceRefCode: String?
)

data class HoldingActionAdvice(
    val tag: String,
    val severity: HoldingAdviceSeverity,
    val headline: String,
    val detail: String,
    val trailingStopPrice: Double? = null
)

data class TradeSignalReport(
    val symbol: String,
    val horizon: TradeSignalHorizon,
    val compositeScore: Int,          // 0..100
    val stance: TradeActionStance,
    val pricePlan: TradePricePlan,
    val factors: List<SignalFactorScore>,
    val holdingAdvice: HoldingActionAdvice,
    val keyHighlights: List<String>,
    val dowWaveAnalysis: DowWaveAnalysis? = null
)

internal fun computeTradeSignalReport(
    symbol: String,
    isTwMarket: Boolean,
    quote: StockQuote?,
    technicalPoints: List<TechnicalPoint>,
    srSummary: SupportResistanceSummary?,
    afterHoursData: AfterHoursData? = null,
    analystData: AnalystInsightsData? = null,
    holdingPosition: StockPositionSummary? = null,
    horizon: TradeSignalHorizon = TradeSignalHorizon.SHORT
): TradeSignalReport? {
    val livePrice = quote?.currentPrice?.takeIf { it > 0.0 }
        ?: srSummary?.currentPrice?.takeIf { it > 0.0 }
        ?: technicalPoints.lastOrNull()?.close?.takeIf { it > 0.0 }
        ?: return null

    if (technicalPoints.size < 5 && srSummary == null) return null

    val effectiveSr = srSummary ?: computeSupportResistanceSummary(
        points = technicalPoints,
        livePrice = livePrice
    ) ?: return null

    val selectedHorizon = effectiveSr.forTimeframe(horizon.srTimeframe)
    val fallbackHorizon = if (horizon == TradeSignalHorizon.SHORT) effectiveSr.mediumTerm else effectiveSr.shortTerm

    val supports = selectedHorizon.supports.ifEmpty { fallbackHorizon.supports }
    val resistances = selectedHorizon.resistances.ifEmpty { fallbackHorizon.resistances }
    val atr14 = selectedHorizon.atr14.coerceAtLeast(livePrice * 0.006)

    // 1. Build Price Plan (Buy Zone, Sell Zone, Targets, Stop-Loss, Risk-Reward)
    val s1 = supports.firstOrNull()
    val r1 = resistances.firstOrNull()
    val r2 = resistances.getOrNull(1)

    val rawBuyLow = s1?.low ?: (livePrice - 1.2 * atr14).coerceAtLeast(livePrice * 0.85)
    val rawBuyHigh = if (s1 != null) {
        max(s1.high, s1.center + 0.25 * atr14).coerceAtMost(livePrice * 1.005)
    } else {
        (livePrice - 0.35 * atr14).coerceAtLeast(rawBuyLow)
    }
    val buyZoneLow = min(rawBuyLow, rawBuyHigh).coerceAtLeast(0.01)
    val buyZoneHigh = max(rawBuyLow, rawBuyHigh).coerceAtLeast(buyZoneLow)

    val stopBuffer = horizon.stopAtrMultiplier * atr14
    val minStopFloor = livePrice * if (horizon == TradeSignalHorizon.SHORT) 0.82 else 0.72
    val rawStop = (min(buyZoneLow, livePrice) - stopBuffer)
        .coerceAtLeast(minStopFloor)
        .coerceAtLeast(0.01)
    val maxStopCeiling = (livePrice - max(livePrice * 0.008, 0.45 * atr14)).coerceAtLeast(0.01)
    val stopLoss = min(rawStop, maxStopCeiling).coerceAtLeast(0.01)

    val minTargetFloor = livePrice + max(livePrice * 0.01, 0.65 * atr14)
    val target1 = max(r1?.center ?: (livePrice + 1.8 * atr14), minTargetFloor)
    val target2 = max(
        r2?.center ?: max((r1?.high ?: target1) + 0.9 * atr14, target1 + 1.2 * atr14),
        target1 + max(target1 * 0.015, 0.75 * atr14)
    )

    val rawSellLow = r1?.low?.coerceAtLeast(livePrice * 0.995) ?: (target1 - 0.3 * atr14)
    val rawSellHigh = r1?.high?.coerceAtLeast(target1) ?: (target1 + 0.35 * atr14)
    val sellZoneLow = min(rawSellLow, rawSellHigh).coerceAtLeast(livePrice * 0.995)
    val sellZoneHigh = max(rawSellLow, rawSellHigh).coerceAtLeast(sellZoneLow)

    val upsidePct = ((target1 - livePrice) / livePrice) * 100.0
    val target2UpsidePct = ((target2 - livePrice) / livePrice) * 100.0
    val downsideRiskPct = ((livePrice - stopLoss) / livePrice) * 100.0
    val currentRiskReward = if (downsideRiskPct > 0.1 && upsidePct > 0.0) {
        upsidePct / downsideRiskPct
    } else null

    val buyMid = (buyZoneLow + buyZoneHigh) / 2.0
    val pbUpside = if (buyMid > 0.0) ((target1 - buyMid) / buyMid) * 100.0 else 0.0
    val pbRisk = if (buyMid > 0.0) ((buyMid - stopLoss) / buyMid) * 100.0 else 0.0
    val pullbackRiskReward = if (pbRisk > 0.1 && pbUpside > 0.0) {
        pbUpside / pbRisk
    } else null

    val inBuyZone = livePrice <= buyZoneHigh * 1.008 && livePrice >= stopLoss
    val inSellZone = livePrice >= sellZoneLow * 0.992

    val pricePlan = TradePricePlan(
        currentPrice = livePrice,
        atr14 = atr14,
        buyZoneLow = buyZoneLow,
        buyZoneHigh = buyZoneHigh,
        sellZoneLow = sellZoneLow,
        sellZoneHigh = sellZoneHigh,
        target1 = target1,
        target2 = target2,
        stopLoss = stopLoss,
        upsidePct = upsidePct,
        target2UpsidePct = target2UpsidePct,
        downsideRiskPct = downsideRiskPct,
        currentRiskReward = currentRiskReward,
        pullbackRiskReward = pullbackRiskReward,
        inBuyZone = inBuyZone,
        inSellZone = inSellZone,
        supportRefCode = s1?.code,
        resistanceRefCode = r1?.code
    )

    // 2. Score Factor 1: Support/Resistance Position & Risk-Reward (Weight 0.26)
    val positionFactor = scorePositionAndRr(
        livePrice = livePrice,
        s1 = s1,
        r1 = r1,
        pricePlan = pricePlan
    )

    // 3. Score Factor 2: Trend & Volume (Weight 0.20)
    val trendFactor = scoreTrendAndVolume(
        livePrice = livePrice,
        points = technicalPoints
    )

    // 4. Score Factor 3: Dow Theory & Elliott Wave Structure (Weight 0.16)
    val dowWaveAnalysis = computeDowWaveAnalysis(
        points = technicalPoints,
        livePrice = livePrice,
        atr14 = atr14,
        horizon = horizon
    )
    val dowWaveFactor = if (dowWaveAnalysis != null) {
        SignalFactorScore(
            key = "dow_wave",
            name = "道氏／波浪",
            score = dowWaveAnalysis.compositeScore,
            weight = 0.16,
            summary = dowWaveAnalysis.combinedSummary,
            isAvailable = true
        )
    } else {
        SignalFactorScore(
            key = "dow_wave",
            name = "道氏／波浪",
            score = 50,
            weight = 0.16,
            summary = "K線轉折波段不足，暫無法判讀道氏與波浪結構",
            isAvailable = false
        )
    }

    // 5. Score Factor 4: Momentum RSI / KD (Weight 0.16)
    val momentumFactor = scoreMomentum(points = technicalPoints)

    // 6. Score Factor 5: Backtest Strategy Consensus (Weight 0.12)
    val backtestFactor = scoreBacktest(quote = quote)

    // 7. Score Factor 6: Chips (TW) or Analyst Targets (US) (Weight 0.10)
    val flowFactor = if (isTwMarket) {
        scoreTwInstitutionalFlow(afterHoursData = afterHoursData)
    } else {
        scoreUsAnalystConsensus(livePrice = livePrice, analystData = analystData)
    }

    val allFactors = listOf(positionFactor, trendFactor, dowWaveFactor, momentumFactor, backtestFactor, flowFactor)
    val activeFactors = allFactors.filter { it.isAvailable && it.weight > 0.0 }
    val totalWeight = activeFactors.sumOf { it.weight }
    val compositeScore = if (totalWeight > 0.0) {
        (activeFactors.sumOf { it.score * it.weight } / totalWeight).roundToInt().coerceIn(0, 100)
    } else {
        50
    }

    // 8. Determine Action Stance with Risk-Reward & Bullish Breakout guardrails
    val rr = currentRiskReward ?: 0.0
    val lastPt = technicalPoints.last()
    val isMomentumRollingOver =
        (lastPt.rsi14 != null && lastPt.rsi14 >= 78.0) ||
            (lastPt.k9 != null && lastPt.d9 != null && lastPt.k9 > 75.0 && lastPt.k9 < lastPt.d9)
    val isBullishUptrendBreakout =
        lastPt.ma5 != null && lastPt.ma20 != null &&
            livePrice > lastPt.ma5 && lastPt.ma5 > lastPt.ma20 &&
            trendFactor.score >= 62 && !isMomentumRollingOver

    val rawStance = when {
        compositeScore >= 72 && rr >= 1.5 -> TradeActionStance.STRONG_BUY
        compositeScore >= 60 -> TradeActionStance.BUY_ZONE
        compositeScore >= 42 -> TradeActionStance.HOLD_WAIT
        compositeScore >= 28 -> TradeActionStance.REDUCE_ZONE
        else -> TradeActionStance.SELL_CAUTION
    }
    // Do not mislabel an active bullish volume breakout as bearish/reduce purely because chasing RR is low
    val stance = if (isBullishUptrendBreakout && (rawStance == TradeActionStance.REDUCE_ZONE || rawStance == TradeActionStance.SELL_CAUTION)) {
        TradeActionStance.HOLD_WAIT
    } else {
        rawStance
    }

    // 9. Position-Aware Holding Advice
    val holdingAdvice = buildHoldingAdvice(
        livePrice = livePrice,
        isTwMarket = isTwMarket,
        compositeScore = compositeScore,
        stance = stance,
        pricePlan = pricePlan,
        s1 = s1,
        holdingPosition = holdingPosition
    )

    // 10. Key human-readable highlights (top 3 most impactful insights)
    val highlights = buildKeyHighlights(
        pricePlan = pricePlan,
        factors = activeFactors,
        stance = stance,
        isTwMarket = isTwMarket,
        isBullishOverextended = isBullishUptrendBreakout && rawStance != stance
    )

    return TradeSignalReport(
        symbol = symbol,
        horizon = horizon,
        compositeScore = compositeScore,
        stance = stance,
        pricePlan = pricePlan,
        factors = allFactors,
        holdingAdvice = holdingAdvice,
        keyHighlights = highlights,
        dowWaveAnalysis = dowWaveAnalysis
    )
}

private fun scorePositionAndRr(
    livePrice: Double,
    s1: SupportResistanceZone?,
    r1: SupportResistanceZone?,
    pricePlan: TradePricePlan
): SignalFactorScore {
    var score = 50.0
    val notes = mutableListOf<String>()

    val supportPrice = s1?.center ?: pricePlan.buyZoneHigh
    val resistPrice = r1?.center ?: pricePlan.target1
    val span = (resistPrice - supportPrice).coerceAtLeast(livePrice * 0.01)
    val channelPos = ((livePrice - supportPrice) / span).coerceIn(0.0, 1.0)

    // Closer to support -> higher score; closer to resistance -> lower score
    score += (0.5 - channelPos) * 44.0

    val rr = pricePlan.currentRiskReward
    if (rr != null) {
        when {
            rr >= 2.5 -> score += 16.0
            rr >= 1.8 -> score += 11.0
            rr >= 1.3 -> score += 5.0
            rr < 0.6 -> score -= 18.0
            rr < 1.0 -> score -= 10.0
        }
        notes += "現價風報比 ${formatOneDecimal(rr)}x"
    }

    if (pricePlan.inBuyZone) {
        score += if (s1?.strength == SrStrength.STRONG) 10.0 else 6.0
        notes += "已進入支撐買進區"
    } else if (pricePlan.inSellZone) {
        score -= if (r1?.strength == SrStrength.STRONG) 10.0 else 6.0
        notes += "接近壓力警戒區"
    } else {
        val distToS = abs((livePrice - supportPrice) / livePrice * 100.0)
        val distToR = abs((resistPrice - livePrice) / livePrice * 100.0)
        notes += "距支撐 ${formatOneDecimal(distToS)}%／距壓力 ${formatOneDecimal(distToR)}%"
    }

    return SignalFactorScore(
        key = "sr_rr",
        name = "位階與風報比",
        score = score.roundToInt().coerceIn(0, 100),
        weight = 0.26,
        summary = notes.joinToString("，"),
        isAvailable = true
    )
}

private fun scoreTrendAndVolume(
    livePrice: Double,
    points: List<TechnicalPoint>
): SignalFactorScore {
    if (points.size < 5) {
        return SignalFactorScore("trend", "趨勢與量能", 50, 0.20, "K線資料不足", isAvailable = false)
    }
    val last = points.last()
    val ma5 = last.ma5
    val ma20 = last.ma20
    var score = 50.0
    val notes = mutableListOf<String>()

    // Relative volume check (max of latest single-day surge and 3d avg vs 20d avg)
    val volWindow = points.takeLast(20).map { it.volume }.filter { it > 0.0 }
    var volRatio = 1.0
    if (volWindow.size >= 5) {
        val avg20 = volWindow.average()
        val recentVol = points.takeLast(3).map { it.volume }.filter { it > 0.0 }.average()
        val lastDayVolRatio = if (avg20 > 0.0 && last.volume > 0.0) last.volume / avg20 else 0.0
        val recent3dVolRatio = if (avg20 > 0.0 && recentVol > 0.0) recentVol / avg20 else 0.0
        volRatio = max(lastDayVolRatio, recent3dVolRatio)
    }

    val isBullishBreakout = ma5 != null && ma20 != null &&
        livePrice > ma5 && ma5 > ma20 &&
        volRatio >= 1.35 && last.isUp

    if (ma5 != null && ma20 != null && ma20 > 0.0) {
        val bias20Pct = ((livePrice - ma20) / ma20) * 100.0
        when {
            livePrice > ma5 && ma5 > ma20 -> {
                score += 18.0
                notes += "短中期均線多頭排列"
            }
            livePrice > ma20 && livePrice <= ma5 -> {
                score += 8.0
                notes += "站穩月線、短線回測5MA"
            }
            livePrice < ma5 && ma5 < ma20 -> {
                score -= 18.0
                notes += "均線空頭排列"
            }
            else -> {
                score -= 4.0
                notes += "均線糾結震盪"
            }
        }

        // MA20 slope over last 5 trading days
        val ma20Prev = points.getOrNull(points.size - 6)?.ma20
        if (ma20Prev != null && ma20Prev > 0.0) {
            val slopePct = ((ma20 - ma20Prev) / ma20Prev) * 100.0
            when {
                slopePct >= 1.2 -> score += 8.0
                slopePct >= 0.2 -> score += 4.0
                slopePct <= -1.2 -> score -= 8.0
                slopePct <= -0.2 -> score -= 4.0
            }
        }

        // Guard against chasing extreme overextension above 20MA (lighter deduction during active volume breakout)
        when {
            bias20Pct >= 12.0 -> {
                if (isBullishBreakout) {
                    score -= 5.0
                    notes += "帶量強攻但月線正乖離 +${formatOneDecimal(bias20Pct)}% 偏大，忌過度追價"
                } else {
                    score -= 14.0
                    notes += "月線正乖離 +${formatOneDecimal(bias20Pct)}% 偏大"
                }
            }
            bias20Pct <= -10.0 -> {
                score += 8.0
                notes += "月線負乖離 ${formatOneDecimal(bias20Pct)}% 具反彈機會"
            }
        }
    } else {
        notes += "均線計算中"
    }

    if (volRatio >= 1.35) {
        if (last.isUp) {
            score += if (volRatio >= 1.8) 9.0 else 6.0
            notes += "帶量上攻(${formatOneDecimal(volRatio)}x)"
        } else {
            score -= 7.0
            notes += "出量回檔(${formatOneDecimal(volRatio)}x)"
        }
    }

    return SignalFactorScore(
        key = "trend",
        name = "趨勢與量能",
        score = score.roundToInt().coerceIn(0, 100),
        weight = 0.20,
        summary = notes.joinToString("，").ifBlank { "趨勢中性" },
        isAvailable = true
    )
}

private fun scoreMomentum(points: List<TechnicalPoint>): SignalFactorScore {
    if (points.size < 2) {
        return SignalFactorScore("momentum", "動能 RSI/KD", 50, 0.16, "動能資料不足", isAvailable = false)
    }
    val last = points.last()
    val prev = points[points.size - 2]
    val rsi = last.rsi14
    val k = last.k9
    val d = last.d9

    if (rsi == null && (k == null || d == null)) {
        return SignalFactorScore("momentum", "動能 RSI/KD", 50, 0.16, "指標尚未產生", isAvailable = false)
    }

    var score = 50.0
    val notes = mutableListOf<String>()

    if (rsi != null) {
        when {
            rsi < 30.0 -> {
                score += 20.0
                notes += "RSI14 ${rsi.roundToInt()} 超賣"
            }
            rsi < 42.0 -> {
                score += 9.0
                notes += "RSI14 ${rsi.roundToInt()} 偏低檔"
            }
            rsi <= 60.0 -> {
                score += 2.0
                notes += "RSI14 ${rsi.roundToInt()} 中性"
            }
            rsi <= 70.0 -> {
                score -= 5.0
                notes += "RSI14 ${rsi.roundToInt()} 偏強高檔"
            }
            rsi <= 80.0 -> {
                score -= 15.0
                notes += "RSI14 ${rsi.roundToInt()} 過熱"
            }
            else -> {
                score -= 22.0
                notes += "RSI14 ${rsi.roundToInt()} 極度過熱"
            }
        }
    }

    if (k != null && d != null) {
        val prevK = prev.k9
        val prevD = prev.d9
        val goldenCross = prevK != null && prevD != null && prevK <= prevD && k > d
        val deathCross = prevK != null && prevD != null && prevK >= prevD && k < d

        when {
            goldenCross && k < 55.0 -> {
                score += 15.0
                notes += "KD 低中檔黃金交叉"
            }
            goldenCross -> {
                score += 6.0
                notes += "KD 黃金交叉"
            }
            deathCross && k > 65.0 -> {
                score -= 15.0
                notes += "KD 高檔死亡交叉"
            }
            deathCross -> {
                score -= 7.0
                notes += "KD 死亡交叉"
            }
            k < 25.0 -> {
                score += 10.0
                notes += "KD 低檔超賣(K=${k.roundToInt()})"
            }
            k > 80.0 -> {
                score -= 10.0
                notes += "KD 高檔鈍化(K=${k.roundToInt()})"
            }
            k > d -> score += 3.0
            else -> score -= 3.0
        }
    }

    return SignalFactorScore(
        key = "momentum",
        name = "動能 RSI/KD",
        score = score.roundToInt().coerceIn(0, 100),
        weight = 0.16,
        summary = notes.joinToString("，"),
        isAvailable = true
    )
}

private fun scoreBacktest(quote: StockQuote?): SignalFactorScore {
    if (quote == null ||
        !quote.hasBacktestData ||
        quote.backtestConfidence == BacktestConfidence.NONE ||
        quote.backtestSampleCount < 3
    ) {
        return SignalFactorScore("backtest", "歷史回測", 50, 0.12, "回測樣本不足", isAvailable = false)
    }

    val prob = quote.backtestProbability.toDouble().coerceIn(0.0, 100.0)
    val expRet = quote.backtestReturn.toDouble()
    val confScale = when (quote.backtestConfidence) {
        BacktestConfidence.HIGH -> 1.0
        BacktestConfidence.MEDIUM -> 0.78
        BacktestConfidence.LOW -> 0.50
        BacktestConfidence.NONE -> 0.0
    }

    var delta = (prob - 50.0) * 0.95
    delta += (expRet * 2.5).coerceIn(-16.0, 16.0)
    val payoff = quote.backtestPayoffRatio?.toDouble()
    if (payoff != null) {
        when {
            payoff >= 1.6 -> delta += 6.0
            payoff < 0.85 -> delta -= 6.0
        }
    }

    val score = (50.0 + delta * confScale).roundToInt().coerceIn(0, 100)
    val retText = if (expRet >= 0.0) "+${formatOneDecimal(expRet)}%" else "${formatOneDecimal(expRet)}%"
    val summary = "勝率 ${prob.roundToInt()}%、期望報酬 $retText（${quote.backtestSampleCount} 筆）"

    return SignalFactorScore(
        key = "backtest",
        name = "歷史回測",
        score = score,
        weight = 0.12,
        summary = summary,
        isAvailable = true
    )
}

private fun scoreTwInstitutionalFlow(afterHoursData: AfterHoursData?): SignalFactorScore {
    if (afterHoursData == null || afterHoursData.isLoading) {
        return SignalFactorScore("chips", "籌碼／法人", 50, 0.10, "籌碼資料讀取中", isAvailable = false)
    }
    val recentDays = afterHoursData.institutionalDays.take(5)
    if (recentDays.isEmpty() && afterHoursData.mainForceDays.isEmpty()) {
        return SignalFactorScore("chips", "籌碼／法人", 50, 0.10, "暫無法人籌碼資料", isAvailable = false)
    }

    var score = 50.0
    val notes = mutableListOf<String>()

    if (recentDays.isNotEmpty()) {
        val net5d = recentDays.sumOf { it.totalNetLots }
        val buyDays = recentDays.count { it.totalNetLots > 0L }
        val sellDays = recentDays.count { it.totalNetLots < 0L }
        when {
            net5d > 0L && buyDays >= 4 -> score += 22.0
            net5d > 0L && buyDays >= 3 -> score += 13.0
            net5d > 0L -> score += 6.0
            net5d < 0L && sellDays >= 4 -> score -= 22.0
            net5d < 0L && sellDays >= 3 -> score -= 13.0
            net5d < 0L -> score -= 6.0
        }
        val sign = if (net5d > 0L) "+" else ""
        notes += "近${recentDays.size}日三大法人 ${sign}${formatWithCommas(net5d)} 張"
    }

    if (afterHoursData.mainForceDays.isNotEmpty()) {
        val mf20 = afterHoursData.mainForce20DaySum
        when {
            mf20 > 0L -> {
                score += 8.0
                notes += "20日主力買超"
            }
            mf20 < 0L -> {
                score -= 8.0
                notes += "20日主力賣超"
            }
        }
    }

    return SignalFactorScore(
        key = "chips",
        name = "籌碼／法人",
        score = score.roundToInt().coerceIn(0, 100),
        weight = 0.10,
        summary = notes.joinToString("，"),
        isAvailable = true
    )
}

private fun scoreUsAnalystConsensus(
    livePrice: Double,
    analystData: AnalystInsightsData?
): SignalFactorScore {
    val summary = analystData?.targetSummary
    if (analystData == null || analystData.isLoading || summary == null) {
        return SignalFactorScore("analyst", "分析師共識", 50, 0.10, "暫無分析師目標價", isAvailable = false)
    }
    val targetMean = summary.targetMean
    val recMean = summary.recommendationMean
    if (targetMean == null && recMean == null) {
        return SignalFactorScore("analyst", "分析師共識", 50, 0.10, "暫無分析師目標價", isAvailable = false)
    }

    var score = 50.0
    val notes = mutableListOf<String>()

    if (targetMean != null && targetMean > 0.0) {
        val upsidePct = ((targetMean - livePrice) / livePrice) * 100.0
        score += (upsidePct * 1.1).coerceIn(-25.0, 25.0)
        val sign = if (upsidePct >= 0.0) "+" else ""
        notes += "均價目標 ${formatPriceText(targetMean)} (${sign}${formatOneDecimal(upsidePct)}%)"
    }

    if (recMean != null) {
        // 1.0 = Strong Buy, 3.0 = Hold, 5.0 = Strong Sell
        score += ((3.0 - recMean) * 10.0).coerceIn(-18.0, 18.0)
    }

    return SignalFactorScore(
        key = "analyst",
        name = "分析師共識",
        score = score.roundToInt().coerceIn(0, 100),
        weight = 0.10,
        summary = notes.joinToString("，").ifBlank { "分析師評等中性" },
        isAvailable = true
    )
}

private fun buildHoldingAdvice(
    livePrice: Double,
    isTwMarket: Boolean,
    compositeScore: Int,
    stance: TradeActionStance,
    pricePlan: TradePricePlan,
    s1: SupportResistanceZone?,
    holdingPosition: StockPositionSummary?
): HoldingActionAdvice {
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }

    if (holdingPosition == null || !holdingPosition.isOpen) {
        return when {
            stance == TradeActionStance.STRONG_BUY && pricePlan.inBuyZone -> HoldingActionAdvice(
                tag = "空手：可分批試單",
                severity = HoldingAdviceSeverity.POSITIVE,
                headline = "現價已落於買進區間內，風報比具優勢",
                detail = "建議於 ${fmt(pricePlan.buyZoneLow)} ~ ${fmt(pricePlan.buyZoneHigh)} 分批佈局，跌破 ${fmt(pricePlan.stopLoss)} 嚴守停損，第一目標看 ${fmt(pricePlan.target1)}。"
            )
            stance == TradeActionStance.STRONG_BUY || stance == TradeActionStance.BUY_ZONE -> {
                val pbRrText = pricePlan.pullbackRiskReward?.let { "（回測買區風報比約 ${formatOneDecimal(it)}x）" } ?: ""
                HoldingActionAdvice(
                    tag = "空手：等待回測買區",
                    severity = HoldingAdviceSeverity.POSITIVE,
                    headline = "結構偏多，拉回至支撐區再切入更划算",
                    detail = "可留意拉回 ${fmt(pricePlan.buyZoneLow)} ~ ${fmt(pricePlan.buyZoneHigh)} 分批承接$pbRrText，防守點設於 ${fmt(pricePlan.stopLoss)}。"
                )
            }
            stance == TradeActionStance.REDUCE_ZONE || stance == TradeActionStance.SELL_CAUTION -> HoldingActionAdvice(
                tag = "空手：暫勿追高",
                severity = HoldingAdviceSeverity.WARNING,
                headline = "現價偏高或結構偏弱，追價風報比不佳",
                detail = "上方壓力位於 ${fmt(pricePlan.sellZoneLow)} ~ ${fmt(pricePlan.sellZoneHigh)}，建議耐心等待拉回至 ${fmt(pricePlan.buyZoneHigh)} 以下再重新評估。"
            )
            else -> HoldingActionAdvice(
                tag = "空手：區間觀望",
                severity = HoldingAdviceSeverity.NEUTRAL,
                headline = "目前多空訊號均衡，暫無明顯進場優勢",
                detail = "可設定價格提醒：回測 ${fmt(pricePlan.buyZoneHigh)} 附近觀察買點，或帶量站上 ${fmt(pricePlan.sellZoneHigh)} 後再順勢評估。"
            )
        }
    }

    val retPct = holdingPosition.unrealizedReturnPct
    val avgCost = holdingPosition.averageCost
    val retText = formatPortfolioSignedPercent(retPct)
    val weightNote = if (holdingPosition.weightPct >= 35.0) {
        "另此檔佔投資組合 ${formatOneDecimal(holdingPosition.weightPct)}%，留意單一標的集中度。"
    } else ""

    val trailingStop = if (retPct >= 8.0) {
        max(avgCost * 1.02, s1?.low ?: pricePlan.stopLoss).coerceAtMost(livePrice * 0.97)
    } else {
        pricePlan.stopLoss
    }

    return when {
        retPct >= 15.0 && (pricePlan.inSellZone || stance == TradeActionStance.REDUCE_ZONE || stance == TradeActionStance.SELL_CAUTION) -> {
            HoldingActionAdvice(
                tag = "持股：分批停利",
                severity = HoldingAdviceSeverity.WARNING,
                headline = "帳面獲利 $retText，且已進入壓力／高檔區",
                detail = "均價 ${fmt(avgCost)}。建議在 ${fmt(pricePlan.sellZoneLow)} ~ ${fmt(pricePlan.sellZoneHigh)} 分批獲利了結 1/3～1/2，其餘部位將移動停利上調至 ${fmt(trailingStop)} 鎖住利潤。$weightNote",
                trailingStopPrice = trailingStop
            )
        }
        retPct > 0.0 && compositeScore >= 52 -> {
            HoldingActionAdvice(
                tag = "持股：續抱／移動停利",
                severity = HoldingAdviceSeverity.POSITIVE,
                headline = "帳面獲利 $retText，趨勢與位階仍維持健康",
                detail = "均價 ${fmt(avgCost)}。可續抱看往第一目標 ${fmt(pricePlan.target1)}，並以 ${fmt(trailingStop)} 作為移動停利／防守參考。$weightNote",
                trailingStopPrice = trailingStop
            )
        }
        retPct > 0.0 -> {
            HoldingActionAdvice(
                tag = "持股：留意獲利回吐",
                severity = HoldingAdviceSeverity.WARNING,
                headline = "帳面獲利 $retText，但短線動能已有轉弱跡象",
                detail = "均價 ${fmt(avgCost)}。若無法站穩 ${fmt(pricePlan.target1)}，可逢高先調節部分部位，並守住 ${fmt(max(avgCost, pricePlan.stopLoss))} 避免獲利轉虧。$weightNote",
                trailingStopPrice = max(avgCost, pricePlan.stopLoss).coerceAtMost(livePrice * 0.985)
            )
        }
        retPct <= -10.0 || (livePrice <= pricePlan.stopLoss && compositeScore < 45) -> {
            HoldingActionAdvice(
                tag = "持股：控險／停損評估",
                severity = HoldingAdviceSeverity.DANGER,
                headline = "帳面虧損 $retText，切勿在弱勢趨勢盲目攤平",
                detail = "均價 ${fmt(avgCost)}。防守參考價為 ${fmt(pricePlan.stopLoss)}，若反彈至 ${fmt(pricePlan.target1)} 無量站上或持續破底，建議分批減碼控制最大回撤。$weightNote",
                trailingStopPrice = pricePlan.stopLoss
            )
        }
        compositeScore >= 58 -> {
            HoldingActionAdvice(
                tag = "持股：支撐觀察／分批攤平",
                severity = HoldingAdviceSeverity.NEUTRAL,
                headline = "帳面小幅回檔 $retText，但整體結構仍具支撐",
                detail = "均價 ${fmt(avgCost)}。可觀察 ${fmt(pricePlan.buyZoneLow)} ~ ${fmt(pricePlan.buyZoneHigh)} 止穩訊號再決定是否小額攤平，嚴守 ${fmt(pricePlan.stopLoss)} 防守線。$weightNote",
                trailingStopPrice = pricePlan.stopLoss
            )
        }
        else -> {
            HoldingActionAdvice(
                tag = "持股：區間觀察控風險",
                severity = HoldingAdviceSeverity.NEUTRAL,
                headline = "帳面損益 $retText，目前盤勢偏向震盪整理",
                detail = "均價 ${fmt(avgCost)}。暫時觀望不急於加碼，留意下方防守 ${fmt(pricePlan.stopLoss)} 與上方解套／壓力區 ${fmt(pricePlan.target1)}。$weightNote",
                trailingStopPrice = pricePlan.stopLoss
            )
        }
    }
}

private fun buildKeyHighlights(
    pricePlan: TradePricePlan,
    factors: List<SignalFactorScore>,
    stance: TradeActionStance,
    isTwMarket: Boolean,
    isBullishOverextended: Boolean = false
): List<String> {
    val highlights = mutableListOf<String>()
    val rr = pricePlan.currentRiskReward
    val pbRr = pricePlan.pullbackRiskReward
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }

    if (isBullishOverextended) {
        highlights += "趨勢均線多頭且帶量上攻，但短線正乖離偏大、現價追高風報比不足，空手建議等拉回買區、持股可守移動停利續抱"
    }

    if (rr != null) {
        val rrEval = when {
            rr >= 2.0 -> "優勢"
            rr >= 1.3 -> "尚可"
            else -> "偏低"
        }
        val extraPb = if (!pricePlan.inBuyZone && pbRr != null && pbRr > rr + 0.4) {
            "；若等拉回買區可提升至 ${formatOneDecimal(pbRr)}x"
        } else ""
        highlights += "現價風報比 ${formatOneDecimal(rr)}x（$rrEval，潛在 +${formatOneDecimal(pricePlan.upsidePct)}% vs 風險 -${formatOneDecimal(pricePlan.downsideRiskPct)}%）$extraPb"
    }

    val strongestBull = factors.maxByOrNull { it.score }
    if (strongestBull != null && strongestBull.score >= 62) {
        highlights += "偏多支撐（${strongestBull.name}）：${strongestBull.summary}"
    }

    val strongestBear = factors.minByOrNull { it.score }
    if (strongestBear != null && strongestBear.score <= 42) {
        highlights += "風險留意（${strongestBear.name}）：${strongestBear.summary}"
    }

    if (highlights.size < 2) {
        highlights += when (stance) {
            TradeActionStance.STRONG_BUY, TradeActionStance.BUY_ZONE ->
                "關鍵觀察：買區 ${fmt(pricePlan.buyZoneLow)} ~ ${fmt(pricePlan.buyZoneHigh)}，防守 ${fmt(pricePlan.stopLoss)}"
            else ->
                "關鍵價位：壓力 ${fmt(pricePlan.sellZoneLow)} ~ ${fmt(pricePlan.sellZoneHigh)}，防守 ${fmt(pricePlan.stopLoss)}"
        }
    }

    return highlights.take(3)
}
