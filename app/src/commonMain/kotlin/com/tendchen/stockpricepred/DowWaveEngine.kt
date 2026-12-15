package com.tendchen.stockpricepred

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SwingPivot(
    val index: Int,
    val date: String,
    val price: Double,
    val isHigh: Boolean
)

enum class DowTrendState(
    val label: String
) {
    UPTREND("多頭結構"),
    REVERSAL_UP("結構翻多"),
    CONSOLIDATION("區間整理"),
    REVERSAL_DOWN("結構轉弱"),
    DOWNTREND("空頭結構")
}

data class DowTheoryAnalysis(
    val trendState: DowTrendState,
    val trendLabel: String,
    val structureLabel: String,
    val volumeConfirmation: String,
    val keyDefensePrice: Double?,
    val keyBreakoutPrice: Double?,
    val summary: String,
    val score: Int // 0..100
)

enum class ElliottWavePhase(
    val shortName: String,
    val isBullishBias: Boolean?
) {
    WAVE_1("第 1 浪・初升啟動", true),
    WAVE_2("第 2 浪・初升拉回", true),
    WAVE_3("第 3 浪・主升延伸", true),
    WAVE_4("第 4 浪・強勢整理", true),
    WAVE_5("第 5 浪・末升警戒", false),
    WAVE_A("A 浪・初跌修正", false),
    WAVE_B("B 浪・弱勢反彈", false),
    WAVE_C("C 浪・主跌趕底", false),
    SIDEWAYS("盤整整理浪", null)
}

data class ElliottWaveAnalysis(
    val phase: ElliottWavePhase,
    val stageLabel: String,
    val confidenceLabel: String, // 高 / 中 / 低
    val summary: String,
    val fibRefLabel: String?,
    val fibRefPrice: Double?,
    val fibRefPriceHigh: Double? = null,
    val invalidationPrice: Double?,
    val invalidationLabel: String?,
    val score: Int // 0..100
)

data class DowWaveAnalysis(
    val horizon: TradeSignalHorizon,
    val pivots: List<SwingPivot>,
    val dow: DowTheoryAnalysis,
    val wave: ElliottWaveAnalysis,
    val compositeScore: Int, // 0..100 (Dow 60% + Wave 40%)
    val combinedSummary: String
)

/**
 * Computes objective Dow Theory trend structure (HH/HL vs LH/LL + volume validation)
 * and probabilistic Elliott Wave stage + Fibonacci projection/retracement levels.
 */
internal fun computeDowWaveAnalysis(
    points: List<TechnicalPoint>,
    livePrice: Double,
    atr14: Double,
    horizon: TradeSignalHorizon
): DowWaveAnalysis? {
    if (points.size < 15 || livePrice <= 0.0) return null

    val windowSize = when (horizon) {
        TradeSignalHorizon.SHORT -> 80
        TradeSignalHorizon.MEDIUM -> 220
    }
    val rawWindow = points.takeLast(windowSize)
    if (rawWindow.size < 15) return null

    // Sync the latest bar with live price so intraday breakouts/breakdowns are reflected
    val lastBar = rawWindow.last()
    val effectivePoints = rawWindow.dropLast(1) + lastBar.copy(
        close = livePrice,
        high = max(lastBar.high, livePrice),
        low = min(lastBar.low, livePrice)
    )

    val atrPct = (atr14 / livePrice).coerceIn(0.008, 0.06)
    val baseSwingPct = when (horizon) {
        TradeSignalHorizon.SHORT -> (atrPct * 2.1).coerceIn(0.025, 0.075)
        TradeSignalHorizon.MEDIUM -> (atrPct * 3.6).coerceIn(0.045, 0.13)
    }

    var pivots = detectZigZagPivots(effectivePoints, baseSwingPct)
    if (pivots.size < 4) {
        val relaxedPct = (baseSwingPct * 0.62).coerceAtLeast(0.018)
        val relaxedPivots = detectZigZagPivots(effectivePoints, relaxedPct)
        if (relaxedPivots.size > pivots.size) {
            pivots = relaxedPivots
        }
    }

    if (pivots.size < 2) return null

    val dow = analyzeDowTheory(
        points = effectivePoints,
        pivots = pivots,
        livePrice = livePrice
    )
    val wave = inferElliottWave(
        pivots = pivots,
        dow = dow,
        livePrice = livePrice
    )

    // Dow Theory is more objective (60%), Elliott Wave is probabilistic scenario context (40%)
    val combinedScore = (dow.score * 0.60 + wave.score * 0.40).roundToInt().coerceIn(0, 100)
    val combinedSummary = "道氏${dow.trendLabel}(${dow.structureLabel})；波浪推估${wave.stageLabel}"

    return DowWaveAnalysis(
        horizon = horizon,
        pivots = pivots,
        dow = dow,
        wave = wave,
        compositeScore = combinedScore,
        combinedSummary = combinedSummary
    )
}

/**
 * Standard alternating High/Low ZigZag pivot detector using percentage reversal threshold.
 */
internal fun detectZigZagPivots(
    points: List<TechnicalPoint>,
    minSwingPct: Double
): List<SwingPivot> {
    if (points.size < 3 || minSwingPct <= 0.0) return emptyList()

    val pivots = mutableListOf<SwingPivot>()
    var trend = 0 // 0 = unknown, 1 = up (seeking high), -1 = down (seeking low)

    var extremeHighIdx = 0
    var extremeHighPrice = points[0].high.takeIf { it > 0.0 } ?: points[0].close
    var extremeLowIdx = 0
    var extremeLowPrice = points[0].low.takeIf { it > 0.0 } ?: points[0].close

    for (i in 1 until points.size) {
        val bar = points[i]
        val hi = bar.high.takeIf { it > 0.0 } ?: bar.close
        val lo = bar.low.takeIf { it > 0.0 } ?: bar.close

        when (trend) {
            0 -> {
                if (hi > extremeHighPrice) {
                    extremeHighPrice = hi
                    extremeHighIdx = i
                }
                if (lo < extremeLowPrice) {
                    extremeLowPrice = lo
                    extremeLowIdx = i
                }
                val riseFromLow = if (extremeLowPrice > 0.0) (hi - extremeLowPrice) / extremeLowPrice else 0.0
                val dropFromHigh = if (extremeHighPrice > 0.0) (extremeHighPrice - lo) / extremeHighPrice else 0.0

                if (riseFromLow >= minSwingPct && i > extremeLowIdx) {
                    pivots += SwingPivot(extremeLowIdx, points[extremeLowIdx].date, extremeLowPrice, isHigh = false)
                    trend = 1
                    extremeHighIdx = i
                    extremeHighPrice = hi
                } else if (dropFromHigh >= minSwingPct && i > extremeHighIdx) {
                    pivots += SwingPivot(extremeHighIdx, points[extremeHighIdx].date, extremeHighPrice, isHigh = true)
                    trend = -1
                    extremeLowIdx = i
                    extremeLowPrice = lo
                }
            }
            1 -> {
                if (hi >= extremeHighPrice) {
                    extremeHighPrice = hi
                    extremeHighIdx = i
                } else if (extremeHighPrice > 0.0 && (extremeHighPrice - lo) / extremeHighPrice >= minSwingPct) {
                    pivots += SwingPivot(extremeHighIdx, points[extremeHighIdx].date, extremeHighPrice, isHigh = true)
                    trend = -1
                    extremeLowIdx = i
                    extremeLowPrice = lo
                }
            }
            -1 -> {
                if (lo <= extremeLowPrice) {
                    extremeLowPrice = lo
                    extremeLowIdx = i
                } else if (extremeLowPrice > 0.0 && (hi - extremeLowPrice) / extremeLowPrice >= minSwingPct) {
                    pivots += SwingPivot(extremeLowIdx, points[extremeLowIdx].date, extremeLowPrice, isHigh = false)
                    trend = 1
                    extremeHighIdx = i
                    extremeHighPrice = hi
                }
            }
        }
    }

    // Append the latest developing extreme if distinct from the last confirmed pivot
    if (trend == 1 && (pivots.isEmpty() || extremeHighIdx > pivots.last().index)) {
        pivots += SwingPivot(extremeHighIdx, points[extremeHighIdx].date, extremeHighPrice, isHigh = true)
    } else if (trend == -1 && (pivots.isEmpty() || extremeLowIdx > pivots.last().index)) {
        pivots += SwingPivot(extremeLowIdx, points[extremeLowIdx].date, extremeLowPrice, isHigh = false)
    }

    return pivots
}

private fun analyzeDowTheory(
    points: List<TechnicalPoint>,
    pivots: List<SwingPivot>,
    livePrice: Double
): DowTheoryAnalysis {
    val highs = pivots.filter { it.isHigh }
    val lows = pivots.filter { !it.isHigh }

    val lastHigh = highs.lastOrNull()
    val prevHigh = highs.dropLast(1).lastOrNull()
    val lastLow = lows.lastOrNull()
    val prevLow = lows.dropLast(1).lastOrNull()

    // Volume confirmation over the most recent 15 bars
    val recentBars = points.takeLast(15).filter { it.volume > 0.0 }
    val upVolAvg = recentBars.filter { it.isUp }.map { it.volume }.takeIf { it.isNotEmpty() }?.average() ?: 0.0
    val downVolAvg = recentBars.filter { !it.isUp }.map { it.volume }.takeIf { it.isNotEmpty() }?.average() ?: 0.0

    val hh = prevHigh != null && lastHigh != null && lastHigh.price > prevHigh.price * 1.002
    val lh = prevHigh != null && lastHigh != null && lastHigh.price < prevHigh.price * 0.998
    val hl = prevLow != null && lastLow != null && lastLow.price > prevLow.price * 1.002
    val ll = prevLow != null && lastLow != null && lastLow.price < prevLow.price * 0.998

    val brokeAboveLastHigh = lastHigh != null && livePrice > lastHigh.price * 1.002
    val brokeBelowLastLow = lastLow != null && livePrice < lastLow.price * 0.998

    // Identify trend state using classic Dow HH/HL vs LH/LL rules
    val trendState: DowTrendState
    val structureLabel: String
    var baseScore: Double

    when {
        // Classic bullish breakdown: previously rising structure violated by breaking last higher low
        (hh || hl) && brokeBelowLastLow -> {
            trendState = DowTrendState.REVERSAL_DOWN
            structureLabel = "跌破前低・多頭結構破壞"
            baseScore = 30.0
        }
        // Classic bullish 1-2-3 breakout: prior lower highs/lows broken upward above last swing high
        (lh || ll) && brokeAboveLastHigh -> {
            trendState = DowTrendState.REVERSAL_UP
            structureLabel = "突破前高・空翻多確認"
            baseScore = 68.0
        }
        // Confirmed Uptrend (HH + HL)
        (hh || brokeAboveLastHigh) && hl && !brokeBelowLastLow -> {
            trendState = DowTrendState.UPTREND
            val isPullback = livePrice < lastHigh.price * 0.985
            structureLabel = if (isPullback) "頭頭高・底底高（次級拉回）" else "頭頭高・底底高"
            baseScore = if (isPullback) 74.0 else 72.0
        }
        // Confirmed Downtrend (LH + LL)
        lh && (ll || brokeBelowLastLow) && !brokeAboveLastHigh -> {
            trendState = DowTrendState.DOWNTREND
            val isBounce = lastLow != null && livePrice > lastLow.price * 1.015
            structureLabel = if (isBounce) "頭頭低・底底低（次級反彈）" else "頭頭低・底底低"
            baseScore = if (isBounce) 26.0 else 28.0
        }
        // Only 2-3 pivots available (early monotonic move)
        prevHigh == null || prevLow == null -> {
            val firstPrice = pivots.first().price
            val pctMove = if (firstPrice > 0.0) (livePrice - firstPrice) / firstPrice * 100.0 else 0.0
            when {
                pctMove >= 4.0 -> {
                    trendState = DowTrendState.UPTREND
                    structureLabel = "單邊推進多頭（低點墊高）"
                    baseScore = 66.0
                }
                pctMove <= -4.0 -> {
                    trendState = DowTrendState.DOWNTREND
                    structureLabel = "單邊下探空頭（反彈無力）"
                    baseScore = 32.0
                }
                else -> {
                    trendState = DowTrendState.CONSOLIDATION
                    structureLabel = "區間橫盤整理"
                    baseScore = 50.0
                }
            }
        }
        // Converging triangle (LH + HL) or expanding range (HH + LL)
        lh && hl -> {
            trendState = DowTrendState.CONSOLIDATION
            structureLabel = "三角收斂（高降底升）"
            baseScore = 52.0
        }
        hh && ll -> {
            trendState = DowTrendState.CONSOLIDATION
            structureLabel = "寬幅震盪（高過高低破低）"
            baseScore = 47.0
        }
        hl -> {
            trendState = DowTrendState.UPTREND
            structureLabel = "低點墊高・偏多震盪"
            baseScore = 62.0
        }
        lh -> {
            trendState = DowTrendState.DOWNTREND
            structureLabel = "高點下移・偏空震盪"
            baseScore = 38.0
        }
        else -> {
            trendState = DowTrendState.CONSOLIDATION
            structureLabel = "箱型區間整理"
            baseScore = 50.0
        }
    }

    // Dow Volume Principle: Volume must confirm the trend
    val volumeConfirmation: String = if (upVolAvg > 0.0 && downVolAvg > 0.0) {
        val ratio = upVolAvg / downVolAvg
        when (trendState) {
            DowTrendState.UPTREND, DowTrendState.REVERSAL_UP -> when {
                ratio >= 1.15 -> {
                    baseScore += 7.0
                    "量增價漲（量能確認）"
                }
                ratio <= 0.82 -> {
                    baseScore -= 6.0
                    "價漲量縮（量能背離）"
                }
                else -> "量能中性"
            }
            DowTrendState.DOWNTREND, DowTrendState.REVERSAL_DOWN -> when {
                ratio <= 0.85 -> {
                    baseScore -= 6.0
                    "殺盤帶量（賣壓確認）"
                }
                ratio >= 1.18 -> {
                    baseScore += 5.0
                    "跌勢量縮／低檔承接"
                }
                else -> "量能中性"
            }
            DowTrendState.CONSOLIDATION -> when {
                ratio >= 1.2 -> {
                    baseScore += 4.0
                    "盤整偏多量能"
                }
                ratio <= 0.8 -> {
                    baseScore -= 4.0
                    "盤整賣壓略重"
                }
                else -> "量縮整理"
            }
        }
    } else {
        "量能中性"
    }

    val keyDefense = lastLow?.price?.takeIf { it > 0.0 && it <= livePrice * 1.02 }
        ?: prevLow?.price?.takeIf { it > 0.0 }
    val keyBreakout = lastHigh?.price?.takeIf { it > 0.0 && it >= livePrice * 0.98 }
        ?: prevHigh?.price?.takeIf { it > 0.0 }

    val summary = when (trendState) {
        DowTrendState.UPTREND -> "$structureLabel，$volumeConfirmation；未跌破前波低點前維持偏多看待。"
        DowTrendState.REVERSAL_UP -> "$structureLabel，$volumeConfirmation；突破頸線後可觀察回測不破續攻。"
        DowTrendState.REVERSAL_DOWN -> "$structureLabel，$volumeConfirmation；短中期結構轉弱宜嚴守紀律。"
        DowTrendState.DOWNTREND -> "$structureLabel，$volumeConfirmation；未站回前波高點前反彈偏保守看待。"
        DowTrendState.CONSOLIDATION -> "$structureLabel，$volumeConfirmation；待帶量突破區間上下緣確認方向。"
    }

    return DowTheoryAnalysis(
        trendState = trendState,
        trendLabel = trendState.label,
        structureLabel = structureLabel,
        volumeConfirmation = volumeConfirmation,
        keyDefensePrice = keyDefense,
        keyBreakoutPrice = keyBreakout,
        summary = summary,
        score = baseScore.roundToInt().coerceIn(0, 100)
    )
}

private fun inferElliottWave(
    pivots: List<SwingPivot>,
    dow: DowTheoryAnalysis,
    livePrice: Double
): ElliottWaveAnalysis {
    val isBearishContext = dow.trendState == DowTrendState.DOWNTREND || dow.trendState == DowTrendState.REVERSAL_DOWN

    // 1. Try Bullish Impulse (1-2-3-4-5) when Dow is not clearly bearish
    if (!isBearishContext) {
        val bullishResult = tryMatchBullishImpulse(pivots, livePrice)
        if (bullishResult != null) return bullishResult
    }

    // 2. Try A-B-C Correction / Bearish Wave when Dow is bearish or topping off a major peak
    val abcResult = tryMatchAbcCorrection(pivots, livePrice, isBearishContext)
    if (abcResult != null) return abcResult

    // 3. Secondary check for bullish wave if ABC didn't fit cleanly
    if (isBearishContext) {
        val bullishFallback = tryMatchBullishImpulse(pivots, livePrice)
        if (bullishFallback != null) return bullishFallback
    }

    // 4. Honest fallback: Sideways / Unclear wave structure
    val recentHigh = pivots.filter { it.isHigh }.lastOrNull()?.price
    val recentLow = pivots.filter { !it.isHigh }.lastOrNull()?.price
    return ElliottWaveAnalysis(
        phase = ElliottWavePhase.SIDEWAYS,
        stageLabel = ElliottWavePhase.SIDEWAYS.shortName,
        confidenceLabel = "低",
        summary = "近期高低點交錯，屬盤整修正結構，暫無明確單邊推動浪，建議待突破區間再定浪。",
        fibRefLabel = if (recentHigh != null && recentLow != null) "箱型區間" else null,
        fibRefPrice = recentLow,
        fibRefPriceHigh = recentHigh,
        invalidationPrice = recentLow,
        invalidationLabel = recentLow?.let { "下緣支撐" },
        score = 50
    )
}

private fun tryMatchBullishImpulse(
    pivots: List<SwingPivot>,
    livePrice: Double
): ElliottWaveAnalysis? {
    // Anchor at the lowest swing low in the recent pivot history (excluding only the very last bar if high)
    val lowCandidates = pivots.withIndex().filter { !it.value.isHigh }
    val anchorEntry = lowCandidates.minByOrNull { it.value.price } ?: return null
    val seq = pivots.subList(anchorEntry.index, pivots.size)
    if (seq.size < 2) return null

    val p0 = seq[0].price // Wave 1 start (major low)
    if (p0 <= 0.0) return null

    // Case A: 5+ pivots starting from major low: P0(L) -> P1(H) -> P2(L) -> P3(H) -> P4(L) [-> P5(H)]
    if (seq.size >= 5) {
        val p1 = seq[1].price
        val p2 = seq[2].price
        val p3 = seq[3].price
        val p4 = seq[4].price
        val w1 = p1 - p0
        val w3 = p3 - p2

        // Validate core Elliott rules: W2 > P0, W3 breaks P1, W4 doesn't deeply overlap W1
        if (w1 > 0.0 && p2 > p0 && p3 > p1 && w3 > 0.0 && p4 >= p1 * 0.985 && livePrice >= p4 * 0.98) {
            val w3Ratio = w3 / w1
            val wave5EqualTarget = p4 + w1
            val wave5FibTarget = p4 + (p3 - p0) * 0.618
            val targetLow = min(wave5EqualTarget, wave5FibTarget)
            val targetHigh = max(wave5EqualTarget, wave5FibTarget)

            return if (livePrice >= p3 * 0.995 || (seq.size >= 6 && seq[5].price > p3)) {
                // Wave 5: Late-stage rally / exhaustion caution
                val w5Now = max(livePrice, seq.getOrNull(5)?.price ?: livePrice) - p4
                val w5PctOfW1 = (w5Now / w1 * 100.0).roundToInt()
                val extended = w5Now >= w1 * 0.95
                ElliottWaveAnalysis(
                    phase = ElliottWavePhase.WAVE_5,
                    stageLabel = ElliottWavePhase.WAVE_5.shortName,
                    confidenceLabel = if (w3Ratio >= 1.0) "高" else "中",
                    summary = "已進入第 5 浪末升推升（約為第 1 浪 ${w5PctOfW1}%），${if (extended) "漲幅已近滿足區，慎防背離反轉" else "動能尚存但宜上移移動停利"}。",
                    fibRefLabel = "第 5 浪 Fib 滿足區",
                    fibRefPrice = targetLow,
                    fibRefPriceHigh = targetHigh,
                    invalidationPrice = p4,
                    invalidationLabel = "第 4 浪防守低點",
                    score = if (extended) 38 else 46
                )
            } else {
                // Wave 4: Healthy consolidation after Wave 3
                val w4RetracePct = ((p3 - livePrice) / w3 * 100.0).roundToInt().coerceIn(0, 100)
                val fib236 = p3 - w3 * 0.236
                val fib382 = p3 - w3 * 0.382
                ElliottWaveAnalysis(
                    phase = ElliottWavePhase.WAVE_4,
                    stageLabel = ElliottWavePhase.WAVE_4.shortName,
                    confidenceLabel = if (w3Ratio >= 1.15) "高" else "中",
                    summary = "第 3 浪主升（第 1 浪 ${formatOneDecimal(w3Ratio)}x）後進入第 4 浪強勢整理，已回吐約 ${w4RetracePct}%，守穩前高具第 5 浪機會。",
                    fibRefLabel = "第 4 浪 Fib 0.236~0.382 支撐",
                    fibRefPrice = fib382,
                    fibRefPriceHigh = fib236,
                    invalidationPrice = p1,
                    invalidationLabel = "第 1 浪高點（重疊失效位）",
                    score = if (w4RetracePct in 20..45) 68 else 62
                )
            }
        }
    }

    // Case B: 3 or 4 pivots from major low: P0(L) -> P1(H) -> P2(L) [-> P3(H)]
    if (seq.size >= 3) {
        val p1 = seq[1].price
        val p2 = seq[2].price
        val w1 = p1 - p0
        if (w1 > 0.0 && p2 > p0 && livePrice >= p0) {
            val w2Retrace = (p1 - p2) / w1
            if (livePrice >= p1 * 0.995 || (seq.size >= 4 && seq[3].price > p1 && livePrice >= p2)) {
                val peak = max(livePrice, seq.getOrNull(3)?.price ?: livePrice)
                val w3Now = peak - p2
                val w3Mult = w3Now / w1
                val isPullingBackFromP3 = seq.size >= 4 && livePrice < seq[3].price * 0.965 && seq[3].price > p1

                return if (isPullingBackFromP3) {
                    val p3 = seq[3].price
                    val w3 = (p3 - p2).coerceAtLeast(w1 * 0.2)
                    val retracePct = ((p3 - livePrice) / w3 * 100.0).roundToInt().coerceIn(0, 100)
                    val fib382 = p3 - w3 * 0.382
                    val fib236 = p3 - w3 * 0.236
                    ElliottWaveAnalysis(
                        phase = ElliottWavePhase.WAVE_4,
                        stageLabel = ElliottWavePhase.WAVE_4.shortName,
                        confidenceLabel = "中",
                        summary = "主升突破後拉回整理（回吐第 3 浪約 ${retracePct}%），觀察守穩 ${formatOneDecimal(fib382)}～前高區間。",
                        fibRefLabel = "Fib 0.236~0.382 回檔撐",
                        fibRefPrice = fib382,
                        fibRefPriceHigh = fib236,
                        invalidationPrice = p1,
                        invalidationLabel = "第 1 浪高點防守",
                        score = if (livePrice >= p1 * 0.985) 66 else 52
                    )
                } else {
                    // Active Wave 3 main rally
                    val fib100 = p2 + w1 * 1.0
                    val fib1618 = p2 + w1 * 1.618
                    val nearExtended = w3Mult >= 1.55
                    ElliottWaveAnalysis(
                        phase = ElliottWavePhase.WAVE_3,
                        stageLabel = ElliottWavePhase.WAVE_3.shortName,
                        confidenceLabel = if (w2Retrace in 0.25..0.786) "高" else "中",
                        summary = "突破第 1 浪高點進入第 3 浪主升段（目前約第 1 浪 ${formatOneDecimal(w3Mult)}x），${if (nearExtended) "已接近 1.618 延伸目標宜防短線震盪" else "趨勢動能最強階段"}。",
                        fibRefLabel = "第 3 浪 Fib 1.0~1.618 目標",
                        fibRefPrice = fib100,
                        fibRefPriceHigh = fib1618,
                        invalidationPrice = p2,
                        invalidationLabel = "第 2 浪起漲防守點",
                        score = if (nearExtended) 58 else 74
                    )
                }
            } else {
                // Still inside Wave 2 pullback (holding above P0)
                val curRetracePct = ((p1 - livePrice) / w1 * 100.0).roundToInt().coerceIn(0, 100)
                val fib382 = p1 - w1 * 0.382
                val fib618 = p1 - w1 * 0.618
                val inGoldenZone = curRetracePct in 35..65
                return ElliottWaveAnalysis(
                    phase = ElliottWavePhase.WAVE_2,
                    stageLabel = ElliottWavePhase.WAVE_2.shortName,
                    confidenceLabel = if (inGoldenZone) "高" else "中",
                    summary = "初升段後進行第 2 浪回測（已回吐約 ${curRetracePct}%，未破前低），${if (inGoldenZone) "落於 0.382~0.618 黃金回檔觀察區" else "守住起漲點可待轉強訊號"}。",
                    fibRefLabel = "Fib 0.382~0.618 黃金回檔區",
                    fibRefPrice = fib618,
                    fibRefPriceHigh = fib382,
                    invalidationPrice = p0,
                    invalidationLabel = "波浪失效點（起漲前低）",
                    score = if (inGoldenZone) 76 else 66
                )
            }
        }
    }

    // Case C: 2 pivots from major low: P0(L) -> P1(H) -> Live
    val p1 = seq[1].price
    val w1 = p1 - p0
    if (w1 > 0.0 && livePrice > p0) {
        val retrace = (p1 - livePrice) / w1
        return if (retrace >= 0.22 && retrace <= 0.786) {
            val pct = (retrace * 100.0).roundToInt()
            val fib382 = p1 - w1 * 0.382
            val fib618 = p1 - w1 * 0.618
            ElliottWaveAnalysis(
                phase = ElliottWavePhase.WAVE_2,
                stageLabel = ElliottWavePhase.WAVE_2.shortName,
                confidenceLabel = "中",
                summary = "初升段拉回修正（已回吐約 ${pct}%），若於 0.382~0.618 區間止跌縮量具分批觀察價值。",
                fibRefLabel = "Fib 0.382~0.618 黃金回檔區",
                fibRefPrice = fib618,
                fibRefPriceHigh = fib382,
                invalidationPrice = p0,
                invalidationLabel = "波浪失效點（前低）",
                score = if (pct in 35..65) 72 else 64
            )
        } else if (retrace < 0.22) {
            val fib1618 = p0 + w1 * 1.618
            ElliottWaveAnalysis(
                phase = ElliottWavePhase.WAVE_1,
                stageLabel = ElliottWavePhase.WAVE_1.shortName,
                confidenceLabel = "中",
                summary = "自前波低點展開初升段推升，建議留意後續第 2 浪拉回測試支撐之佈局節奏。",
                fibRefLabel = "短線延伸參考",
                fibRefPrice = fib1618,
                invalidationPrice = p0,
                invalidationLabel = "起漲防守前低",
                score = 64
            )
        } else {
            null
        }
    }
    return null
}

private fun tryMatchAbcCorrection(
    pivots: List<SwingPivot>,
    livePrice: Double,
    isBearishContext: Boolean
): ElliottWaveAnalysis? {
    val highCandidates = pivots.withIndex().filter { it.value.isHigh }
    val anchorEntry = highCandidates.maxByOrNull { it.value.price } ?: return null
    val seq = pivots.subList(anchorEntry.index, pivots.size)
    if (seq.isEmpty()) return null

    val p0 = seq[0].price // Major swing high
    if (p0 <= 0.0 || livePrice >= p0 * 0.995) return null

    // P0(H) -> PA(L) -> PB(H) -> Live
    if (seq.size >= 3) {
        val pA = seq[1].price
        val pB = seq[2].price
        val waveA = p0 - pA
        if (waveA > 0.0 && pB < p0) {
            val bBouncePct = ((pB - pA) / waveA * 100.0).roundToInt().coerceIn(0, 100)
            if (livePrice < pA * 1.005 || (seq.size >= 4 && seq[3].price < pA)) {
                // Wave C active breakdown below Wave A low
                val cEqualTarget = (pB - waveA).coerceAtLeast(livePrice * 0.5)
                val cExtTarget = (pB - waveA * 1.272).coerceAtLeast(livePrice * 0.45)
                val cDropNow = pB - livePrice
                val cRatio = cDropNow / waveA
                val nearExhaustion = cRatio >= 0.92
                return ElliottWaveAnalysis(
                    phase = ElliottWavePhase.WAVE_C,
                    stageLabel = ElliottWavePhase.WAVE_C.shortName,
                    confidenceLabel = if (isBearishContext) "高" else "中",
                    summary = "跌破 A 浪低點進入 C 浪修正（目前已達 A 浪 ${formatOneDecimal(cRatio)}x），${if (nearExhaustion) "已接近等幅滿足區留意止跌訊號" else "空方慣性延續宜等待落底確認"}。",
                    fibRefLabel = "C 浪等幅 (1.0~1.272x) 滿足區",
                    fibRefPrice = cExtTarget,
                    fibRefPriceHigh = cEqualTarget,
                    invalidationPrice = pB,
                    invalidationLabel = "B 浪反彈高點（翻多界線）",
                    score = if (nearExhaustion) 42 else 28
                )
            } else {
                // Wave B rebound inside A-wave range
                val fib382 = pA + waveA * 0.382
                val fib618 = pA + waveA * 0.618
                return ElliottWaveAnalysis(
                    phase = ElliottWavePhase.WAVE_B,
                    stageLabel = ElliottWavePhase.WAVE_B.shortName,
                    confidenceLabel = if (isBearishContext) "中" else "低",
                    summary = "初跌後處於 B 浪反彈測試（反彈約 A 浪 ${bBouncePct}%），若量縮受阻於 0.382~0.618 區間留意 C 浪再探風險。",
                    fibRefLabel = "B 浪 Fib 0.382~0.618 反壓",
                    fibRefPrice = fib382,
                    fibRefPriceHigh = fib618,
                    invalidationPrice = p0,
                    invalidationLabel = "前波高點（突破取消空浪）",
                    score = 35
                )
            }
        }
    }

    // P0(H) -> PA(L) -> Live (initial Wave A drop or early Wave B bounce)
    if (seq.size >= 2) {
        val pA = seq[1].price
        val waveA = p0 - pA
        if (waveA > 0.0) {
            val bounceRatio = (livePrice - pA) / waveA
            return if (bounceRatio in 0.22..0.786) {
                val pct = (bounceRatio * 100.0).roundToInt()
                val fib382 = pA + waveA * 0.382
                val fib618 = pA + waveA * 0.618
                ElliottWaveAnalysis(
                    phase = ElliottWavePhase.WAVE_B,
                    stageLabel = ElliottWavePhase.WAVE_B.shortName,
                    confidenceLabel = "中",
                    summary = "自低點反彈約 A 浪 ${pct}%，屬 B 浪反彈測試階段，建議待站回前高或二次築底再積極切入。",
                    fibRefLabel = "B 浪 Fib 0.382~0.618 反壓",
                    fibRefPrice = fib382,
                    fibRefPriceHigh = fib618,
                    invalidationPrice = p0,
                    invalidationLabel = "前高壓力位",
                    score = 38
                )
            } else {
                val dropPct = ((p0 - livePrice) / p0 * 100.0)
                ElliottWaveAnalysis(
                    phase = ElliottWavePhase.WAVE_A,
                    stageLabel = ElliottWavePhase.WAVE_A.shortName,
                    confidenceLabel = if (isBearishContext) "中" else "低",
                    summary = "自前波高點回落約 ${formatOneDecimal(dropPct)}%，處於 A 浪修正階段，宜先觀察止跌與量縮訊號。",
                    fibRefLabel = "前波高點壓力",
                    fibRefPrice = p0,
                    invalidationPrice = p0,
                    invalidationLabel = "突破前高解除修正",
                    score = 32
                )
            }
        }
    }

    return null
}
