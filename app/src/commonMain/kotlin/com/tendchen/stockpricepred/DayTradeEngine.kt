package com.tendchen.stockpricepred

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class DayTradeDirection(val label: String) {
    LONG_BIAS("偏多操作"),
    SHORT_BIAS("偏空操作"),
    NEUTRAL_WAIT("區間觀望"),
    AVOID("暫不宜當沖")
}

enum class DayTradeSuitability(val label: String) {
    HIGH("當沖適性佳"),
    MODERATE("適性普通"),
    LOW("當沖風險偏高")
}

enum class VwapStatus(val label: String) {
    STRONG_ABOVE("站穩均價之上"),
    OVEREXTENDED_ABOVE("均價上方偏熱"),
    NEAR_VWAP("貼近均價攻防"),
    WEAK_BELOW("受壓均價之下"),
    OVEREXTENDED_BELOW("均價下方偏冷")
}

enum class OrbStatus(val label: String) {
    BREAKOUT_UP("帶價向上突破"),
    BREAKOUT_DOWN("跌破開盤區間"),
    FALSE_BREAKOUT_UP("假突破回落"),
    FALSE_BREAKOUT_DOWN("假跌破拉回"),
    INSIDE_RANGE("區間內整理"),
    FORMING("開盤區間形成中")
}

data class VwapSignal(
    val vwap: Double,
    val deviationPct: Double,
    val slopeRising: Boolean?,
    val status: VwapStatus,
    val note: String
)

data class OrbSignal(
    val windowMinutes: Int,
    val high: Double,
    val low: Double,
    val rangePct: Double,
    val status: OrbStatus,
    val note: String
)

data class VolumeRvolSignal(
    val currentVolume: Long,
    val estimatedFullDayVolume: Long,
    val monthlyAvgVolume: Long?,
    val rvol: Double?,
    val elapsedMinutes: Int,
    val sessionTotalMinutes: Int,
    val label: String,
    val note: String
)

data class AtrExhaustionSignal(
    val atr5: Double,
    val atr14: Double,
    val todayRange: Double,
    val todayRangePct: Double,
    val exhaustionPct: Double,
    val remainingRange: Double,
    val label: String,
    val note: String
)

data class IntradayKeyLevels(
    val prevHigh: Double?,
    val prevLow: Double?,
    val prevClose: Double?,
    val gapPct: Double?,
    val gapFilled: Boolean?,
    val pocPrice: Double?,
    val pocVolume: Long?,
    val pivotP: Double?,
    val pivotR1: Double?,
    val pivotR2: Double?,
    val pivotS1: Double?,
    val pivotS2: Double?
)

data class OrderFlowSignal(
    val outerPercent: Double?,
    val innerPercent: Double?,
    val bidTotalLots: Long?,
    val askTotalLots: Long?,
    val bidAskRatio: Double?,
    val heaviestBidWallPrice: Double?,
    val heaviestBidWallLots: Long?,
    val heaviestAskWallPrice: Double?,
    val heaviestAskWallLots: Long?,
    val label: String,
    val note: String
)

data class DayTradeCostAndRrPlan(
    val isLongSetup: Boolean,
    val entryPrice: Double,
    val stopLossPrice: Double,
    val stopLossReason: String,
    val targetPrice: Double,
    val targetReason: String,
    val riskPct: Double,
    val rewardPct: Double,
    val netRewardPct: Double,
    val grossRr: Double?,
    val netRr: Double?,
    val tickSize: Double,
    val estimatedRoundTripCostPct: Double,
    val breakevenTicks: Int,
    val isWorthwhile: Boolean,
    val verdict: String
)

data class TwChipDayTradeContext(
    val latestDate: String,
    val latestRatioPercent: Double?,
    val avg5DayRatioPercent: Double?,
    val latestDayTradeLots: Long?,
    val shortSellSuspended: Boolean,
    val ratioLabel: String,
    val flipperSummary: OvernightFlipperSummary?
)

data class DayTradeReport(
    val symbol: String,
    val isTwMarket: Boolean,
    val currentPrice: Double,
    val suitabilityScore: Int,
    val suitability: DayTradeSuitability,
    val direction: DayTradeDirection,
    val headline: String,
    val vwap: VwapSignal?,
    val orb15: OrbSignal?,
    val orb30: OrbSignal?,
    val volume: VolumeRvolSignal?,
    val atr: AtrExhaustionSignal?,
    val keyLevels: IntradayKeyLevels,
    val orderFlow: OrderFlowSignal?,
    val rrPlan: DayTradeCostAndRrPlan?,
    val twChipContext: TwChipDayTradeContext? = null,
    val highlights: List<String>,
    val warnings: List<String>
)

// 台股升降單位表 (TWSE/TPEx 標準跳動檔位)
internal fun twTickSize(price: Double): Double = when {
    price < 10.0 -> 0.01
    price < 50.0 -> 0.05
    price < 100.0 -> 0.1
    price < 500.0 -> 0.5
    price < 1000.0 -> 1.0
    else -> 5.0
}

// 盤中 U 型成交量累積佔比模型（早盤與尾盤量能顯著高於午盤）
internal fun estimateCumulativeVolumeFraction(elapsedMinutes: Int, totalMinutes: Int): Double {
    if (totalMinutes <= 0) return 1.0
    if (elapsedMinutes >= totalMinutes) return 1.0
    val p = (elapsedMinutes.toDouble() / totalMinutes.toDouble()).coerceIn(0.0, 1.0)
    // Piecewise linear anchor points (progress -> cumulative daily volume fraction)
    val knots = listOf(
        0.00 to 0.00,
        0.05 to 0.12,
        0.11 to 0.22,
        0.25 to 0.37,
        0.50 to 0.55,
        0.75 to 0.72,
        0.90 to 0.85,
        1.00 to 1.00
    )
    for (i in 0 until knots.lastIndex) {
        val (x0, y0) = knots[i]
        val (x1, y1) = knots[i + 1]
        if (p <= x1) {
            val t = if (x1 > x0) (p - x0) / (x1 - x0) else 0.0
            return (y0 + (y1 - y0) * t).coerceIn(0.06, 1.0)
        }
    }
    return 1.0
}

private fun parseMinutesOfDay(timeLabel: String): Int? {
    val parts = timeLabel.trim().split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

private fun computeAtr(points: List<TechnicalPoint>, period: Int): Double? {
    if (points.size < 2) return null
    val trs = ArrayList<Double>(points.size)
    for (i in 1 until points.size) {
        val cur = points[i]
        val prevClose = points[i - 1].close
        val high = max(cur.high, cur.close)
        val low = min(cur.low, cur.close)
        if (high <= 0.0 || low <= 0.0 || prevClose <= 0.0) continue
        val tr = max(high - low, max(abs(high - prevClose), abs(low - prevClose)))
        if (tr.isFinite() && tr >= 0.0) trs += tr
    }
    if (trs.isEmpty()) return null
    val slice = trs.takeLast(period.coerceAtLeast(1))
    return slice.average().takeIf { it.isFinite() && it > 0.0 }
}

private fun findPreviousCompletedBar(
    technicalPoints: List<TechnicalPoint>,
    referencePrice: Double?,
    openPrice: Double?
): TechnicalPoint? {
    if (technicalPoints.isEmpty()) return null
    val last = technicalPoints.last()
    val secondLast = technicalPoints.getOrNull(technicalPoints.lastIndex - 1)
    if (secondLast == null) return last

    if (referencePrice != null && referencePrice > 0.0) {
        val diffLast = abs(last.close - referencePrice) / referencePrice
        val diffSecond = abs(secondLast.close - referencePrice) / referencePrice
        return if (diffSecond < diffLast && diffSecond <= 0.015) secondLast else last
    }
    if (openPrice != null && openPrice > 0.0 && abs(last.open - openPrice) / openPrice <= 0.002) {
        return secondLast
    }
    return last
}

private fun computeOrbSignal(
    regularPoints: List<IntradayPoint>,
    isTwMarket: Boolean,
    windowMinutes: Int,
    currentPrice: Double
): OrbSignal? {
    if (regularPoints.size < 2) return null
    val sessionStartMin = if (isTwMarket) 9 * 60 else 9 * 60 + 30
    val firstTs = regularPoints.first().timestampSec

    fun elapsedMin(pt: IntradayPoint): Int {
        val mod = parseMinutesOfDay(pt.timeLabel)
        if (mod != null && mod >= sessionStartMin - 5) {
            return (mod - sessionStartMin).coerceAtLeast(0)
        }
        return ((pt.timestampSec - firstTs) / 60L).toInt().coerceAtLeast(0)
    }

    val maxElapsed = regularPoints.maxOf { elapsedMin(it) }
    val windowPts = regularPoints.filter { elapsedMin(it) < windowMinutes }
    if (windowPts.isEmpty()) return null

    val orbHigh = windowPts.maxOf { it.price }
    val orbLow = windowPts.minOf { it.price }
    if (orbHigh <= 0.0 || orbLow <= 0.0) return null
    val rangePct = ((orbHigh - orbLow) / orbLow) * 100.0

    if (maxElapsed < windowMinutes) {
        return OrbSignal(
            windowMinutes = windowMinutes,
            high = orbHigh,
            low = orbLow,
            rangePct = rangePct,
            status = OrbStatus.FORMING,
            note = "開盤前 ${windowMinutes} 分區間形成中（${dtFmtPrice(orbLow, isTwMarket)}～${dtFmtPrice(orbHigh, isTwMarket)}）"
        )
    }

    val postPts = regularPoints.filter { elapsedMin(it) >= windowMinutes }
    val postMax = postPts.maxOfOrNull { it.price } ?: currentPrice
    val postMin = postPts.minOfOrNull { it.price } ?: currentPrice
    val eps = orbHigh * 0.0005 // 0.05% tolerance to filter noise

    val status = when {
        currentPrice > orbHigh + eps -> OrbStatus.BREAKOUT_UP
        currentPrice < orbLow - eps -> OrbStatus.BREAKOUT_DOWN
        postMax > orbHigh * 1.002 && currentPrice <= orbHigh -> OrbStatus.FALSE_BREAKOUT_UP
        postMin < orbLow * 0.998 && currentPrice >= orbLow -> OrbStatus.FALSE_BREAKOUT_DOWN
        else -> OrbStatus.INSIDE_RANGE
    }

    val note = when (status) {
        OrbStatus.BREAKOUT_UP ->
            "現價站上開盤 ${windowMinutes} 分高點 ${dtFmtPrice(orbHigh, isTwMarket)}，日內偏多動能延續"
        OrbStatus.BREAKOUT_DOWN ->
            "現價跌破開盤 ${windowMinutes} 分低點 ${dtFmtPrice(orbLow, isTwMarket)}，日內結構偏弱"
        OrbStatus.FALSE_BREAKOUT_UP ->
            "盤中曾衝破 ${dtFmtPrice(orbHigh, isTwMarket)} 後回落區間內，留意假突破賣壓"
        OrbStatus.FALSE_BREAKOUT_DOWN ->
            "盤中曾跌破 ${dtFmtPrice(orbLow, isTwMarket)} 後拉回區間內，下檔具短線承接"
        OrbStatus.INSIDE_RANGE ->
            "維持在開盤 ${windowMinutes} 分區間 ${dtFmtPrice(orbLow, isTwMarket)}～${dtFmtPrice(orbHigh, isTwMarket)} 內震盪"
        OrbStatus.FORMING ->
            "開盤區間形成中"
    }

    return OrbSignal(
        windowMinutes = windowMinutes,
        high = orbHigh,
        low = orbLow,
        rangePct = rangePct,
        status = status,
        note = note
    )
}

private fun computeIntradayPoc(
    isTwMarket: Boolean,
    priceVolumes: List<PriceVolumeLevel>,
    regularPoints: List<IntradayPoint>,
    currentPrice: Double
): Pair<Double, Long>? {
    if (priceVolumes.isNotEmpty()) {
        val top = priceVolumes.maxByOrNull { it.volumeLots }
        if (top != null && top.price > 0.0 && top.volumeLots > 0L) {
            return top.price to top.volumeLots
        }
    }
    if (regularPoints.isEmpty() || currentPrice <= 0.0) return null
    val bucketStep = if (isTwMarket) {
        twTickSize(currentPrice)
    } else {
        when {
            currentPrice < 20.0 -> 0.05
            currentPrice < 100.0 -> 0.25
            currentPrice < 500.0 -> 0.50
            else -> 1.0
        }
    }
    if (bucketStep <= 0.0) return null
    val buckets = HashMap<Long, Double>()
    for (pt in regularPoints) {
        if (pt.price <= 0.0 || pt.volume <= 0.0) continue
        val key = (pt.price / bucketStep).roundToLong()
        buckets[key] = (buckets[key] ?: 0.0) + pt.volume
    }
    val best = buckets.maxByOrNull { it.value } ?: return null
    val pocPrice = best.key * bucketStep
    val pocVol = best.value.roundToLong().coerceAtLeast(1L)
    return pocPrice to pocVol
}

fun computeDayTradeReport(
    symbol: String,
    isTwMarket: Boolean,
    quote: StockQuote?,
    detail: StockDetail?,
    technicalPoints: List<TechnicalPoint>,
    monthlyAvgVolume: Long? = computeMonthlyAverageVolume(technicalPoints),
    afterHoursData: AfterHoursData? = null
): DayTradeReport? {
    val currentPrice = quote?.currentPrice?.takeIf { it.isFinite() && it > 0.0 }
        ?: detail?.intradayPoints?.lastOrNull { it.price > 0.0 }?.price
        ?: return null

    val referencePrice = detail?.referencePrice?.takeIf { it > 0.0 }
        ?: quote?.previousClose?.toDouble()?.takeIf { it > 0.0 }
    val openPrice = detail?.openPrice?.takeIf { it > 0.0 }
        ?: detail?.intradayPoints?.firstOrNull { it.session == IntradaySession.REGULAR && it.price > 0.0 }?.price
    val regularPoints = detail?.intradayPoints
        ?.filter { it.session == IntradaySession.REGULAR && it.price > 0.0 }
        .orEmpty()

    val dayHigh = detail?.dayHigh?.takeIf { it > 0.0 }
        ?: quote?.dayHigh?.takeIf { it > 0.0 }
        ?: regularPoints.maxOfOrNull { it.price }
    val dayLow = detail?.dayLow?.takeIf { it > 0.0 }
        ?: quote?.dayLow?.takeIf { it > 0.0 }
        ?: regularPoints.minOfOrNull { it.price }

    // 1. VWAP Signal
    val effectiveVwap = detail?.avgPrice?.takeIf { it.isFinite() && it > 0.0 }
        ?: regularPoints.lastOrNull { it.vwap > 0.0 }?.vwap
    val vwapSignal: VwapSignal? = effectiveVwap?.let { vwap ->
        val devPct = ((currentPrice - vwap) / vwap) * 100.0
        val slopeRising: Boolean? = if (regularPoints.size >= 10) {
            val prevVwap = regularPoints[(regularPoints.lastIndex - 10).coerceAtLeast(0)].vwap
            val lastVwap = regularPoints.last().vwap
            if (prevVwap > 0.0 && lastVwap > 0.0) {
                val deltaPct = (lastVwap - prevVwap) / prevVwap * 100.0
                when {
                    deltaPct > 0.05 -> true
                    deltaPct < -0.05 -> false
                    else -> null
                }
            } else null
        } else null

        val status = when {
            devPct >= 2.2 -> VwapStatus.OVEREXTENDED_ABOVE
            devPct >= 0.25 -> VwapStatus.STRONG_ABOVE
            devPct <= -2.2 -> VwapStatus.OVEREXTENDED_BELOW
            devPct <= -0.25 -> VwapStatus.WEAK_BELOW
            else -> VwapStatus.NEAR_VWAP
        }
        val slopeText = when (slopeRising) {
            true -> "，均價線緩步墊高"
            false -> "，均價線下彎"
            null -> ""
        }
        val note = when (status) {
            VwapStatus.OVEREXTENDED_ABOVE ->
                "高於均價 ${dtFmtSignedPct(devPct)}，短線偏熱追高易回測均價$slopeText"
            VwapStatus.STRONG_ABOVE ->
                "站穩均價 ${dtFmtPrice(vwap, isTwMarket)} 之上（${dtFmtSignedPct(devPct)}），偏多防守明確$slopeText"
            VwapStatus.NEAR_VWAP ->
                "貼近均價 ${dtFmtPrice(vwap, isTwMarket)}（${dtFmtSignedPct(devPct)}），觀察多空表態$slopeText"
            VwapStatus.WEAK_BELOW ->
                "受壓於均價 ${dtFmtPrice(vwap, isTwMarket)} 下方（${dtFmtSignedPct(devPct)}），反彈不過偏弱$slopeText"
            VwapStatus.OVEREXTENDED_BELOW ->
                "低於均價 ${dtFmtSignedPct(devPct)}，短線急殺偏冷慎防反彈軋空$slopeText"
        }
        VwapSignal(
            vwap = vwap,
            deviationPct = devPct,
            slopeRising = slopeRising,
            status = status,
            note = note
        )
    }

    // 2. ORB 15m & 30m Signals
    val orb15 = computeOrbSignal(regularPoints, isTwMarket, 15, currentPrice)
    val orb30 = computeOrbSignal(regularPoints, isTwMarket, 30, currentPrice)

    // 3. Intraday Estimated Volume & RVOL
    val sessionTotalMin = if (isTwMarket) 270 else 390
    val sessionStartMin = if (isTwMarket) 9 * 60 else 9 * 60 + 30
    val elapsedMinutes = if (regularPoints.isNotEmpty()) {
        val lastMod = parseMinutesOfDay(regularPoints.last().timeLabel)
        val firstTs = regularPoints.first().timestampSec
        val lastTs = regularPoints.last().timestampSec
        val rawElapsed = if (lastMod != null && lastMod >= sessionStartMin) {
            (lastMod - sessionStartMin + 1)
        } else {
            (((lastTs - firstTs) / 60L).toInt() + 1)
        }
        rawElapsed.coerceIn(1, sessionTotalMin)
    } else {
        sessionTotalMin
    }

    val curVol = detail?.totalVolume?.takeIf { it > 0L }
        ?: regularPoints.sumOf { it.volume }.roundToLong().takeIf { it > 0L }
    val volumeSignal: VolumeRvolSignal? = curVol?.let { vol ->
        val frac = estimateCumulativeVolumeFraction(elapsedMinutes, sessionTotalMin)
        val estFull = (vol.toDouble() / frac).roundToLong().coerceAtLeast(vol)
        val rvol = monthlyAvgVolume?.takeIf { it > 0L }?.let { estFull.toDouble() / it.toDouble() }
        val (label, note) = when {
            rvol == null -> "量能觀察中" to "尚無 20 日均量基準，暫以當日成交量參考"
            rvol >= 1.8 -> "量能爆量充沛" to "預估量達月均量 ${dtFmtDec2(rvol)} 倍，流動性與動能充足"
            rvol >= 1.2 -> "量能溫和放大" to "預估量為月均量 ${dtFmtDec2(rvol)} 倍，具備短線換手條件"
            rvol >= 0.75 -> "量能中性平穩" to "預估量約月均量 ${dtFmtDec2(rvol)} 倍，留意區間洗盤"
            else -> "量能明顯偏低" to "預估量僅月均量 ${dtFmtDec2(rvol)} 倍，滑價與假訊號風險較高"
        }
        VolumeRvolSignal(
            currentVolume = vol,
            estimatedFullDayVolume = estFull,
            monthlyAvgVolume = monthlyAvgVolume,
            rvol = rvol,
            elapsedMinutes = elapsedMinutes,
            sessionTotalMinutes = sessionTotalMin,
            label = label,
            note = note
        )
    }

    // 4. ATR Exhaustion Signal
    val atr5 = computeAtr(technicalPoints, 5)
    val atr14 = computeAtr(technicalPoints, 14)
    val atrSignal: AtrExhaustionSignal? = if (atr14 != null && dayHigh != null && dayLow != null && dayHigh >= dayLow) {
        val effAtr5 = atr5 ?: atr14
        val blendedAtr = (effAtr5 + atr14) / 2.0
        val todayRange = dayHigh - dayLow
        val basePrice = referencePrice ?: currentPrice
        val todayRangePct = if (basePrice > 0.0) (todayRange / basePrice) * 100.0 else 0.0
        val exhaustionPct = if (blendedAtr > 0.0) (todayRange / blendedAtr) * 100.0 else 0.0
        val remaining = max(0.0, blendedAtr - todayRange)
        val (label, note) = when {
            exhaustionPct >= 105.0 ->
                "超額波動慎防反轉" to "今日已走完平常波幅的 ${exhaustionPct.roundToInt()}%，追價空間有限"
            exhaustionPct >= 80.0 ->
                "波幅接近滿足" to "已消耗 ${exhaustionPct.roundToInt()}% 日均波幅，剩餘延伸空間偏窄"
            exhaustionPct >= 45.0 ->
                "波動達中段" to "已消耗 ${exhaustionPct.roundToInt()}% 日均波幅，仍有約 ${dtFmtPrice(remaining, isTwMarket)} 空間"
            else ->
                "波動空間充裕" to "僅消耗 ${exhaustionPct.roundToInt()}% 日均波幅，若出量仍具延續空間"
        }
        AtrExhaustionSignal(
            atr5 = effAtr5,
            atr14 = atr14,
            todayRange = todayRange,
            todayRangePct = todayRangePct,
            exhaustionPct = exhaustionPct,
            remainingRange = remaining,
            label = label,
            note = note
        )
    } else null

    // 5. Key Intraday Levels (Previous H/L/C, Gap, Intraday POC, Classic Floor Pivot Points)
    val prevBar = findPreviousCompletedBar(technicalPoints, referencePrice, openPrice)
    val prevHigh = prevBar?.high?.takeIf { it > 0.0 }
    val prevLow = prevBar?.low?.takeIf { it > 0.0 }
    val prevClose = referencePrice ?: prevBar?.close?.takeIf { it > 0.0 }
    val gapPct = if (openPrice != null && prevClose != null && prevClose > 0.0) {
        ((openPrice - prevClose) / prevClose) * 100.0
    } else null
    val gapFilled = if (gapPct != null && abs(gapPct) >= 0.4 && prevClose != null && dayLow != null && dayHigh != null) {
        if (gapPct > 0.0) dayLow <= prevClose else dayHigh >= prevClose
    } else null

    val poc = computeIntradayPoc(
        isTwMarket = isTwMarket,
        priceVolumes = detail?.priceVolumes.orEmpty(),
        regularPoints = regularPoints,
        currentPrice = currentPrice
    )

    val pivotP = if (prevHigh != null && prevLow != null && prevClose != null) {
        (prevHigh + prevLow + prevClose) / 3.0
    } else null
    val pivotR1 = if (pivotP != null && prevLow != null) 2.0 * pivotP - prevLow else null
    val pivotS1 = if (pivotP != null && prevHigh != null) 2.0 * pivotP - prevHigh else null
    val pivotR2 = if (pivotP != null && prevHigh != null && prevLow != null) pivotP + (prevHigh - prevLow) else null
    val pivotS2 = if (pivotP != null && prevHigh != null && prevLow != null) pivotP - (prevHigh - prevLow) else null

    val keyLevels = IntradayKeyLevels(
        prevHigh = prevHigh,
        prevLow = prevLow,
        prevClose = prevClose,
        gapPct = gapPct,
        gapFilled = gapFilled,
        pocPrice = poc?.first,
        pocVolume = poc?.second,
        pivotP = pivotP,
        pivotR1 = pivotR1,
        pivotR2 = pivotR2,
        pivotS1 = pivotS1,
        pivotS2 = pivotS2
    )

    // 6. Order Flow & 5-Level Order Book Imbalance
    val outerPct = detail?.outerPercent?.takeIf { it.isFinite() && it in 0.0..100.0 }
    val innerPct = detail?.innerPercent?.takeIf { it.isFinite() && it in 0.0..100.0 }
    val bidSum = detail?.orderBook?.bids?.sumOf { it.volume }?.takeIf { it > 0L }
    val askSum = detail?.orderBook?.asks?.sumOf { it.volume }?.takeIf { it > 0L }
    val bidAskRatio = if (bidSum != null && askSum != null && askSum > 0L) {
        bidSum.toDouble() / askSum.toDouble()
    } else null
    val maxBid = detail?.orderBook?.bids?.filter { it.price != null && it.volume > 0L }?.maxByOrNull { it.volume }
    val maxAsk = detail?.orderBook?.asks?.filter { it.price != null && it.volume > 0L }?.maxByOrNull { it.volume }

    val orderFlowSignal: OrderFlowSignal? = if (outerPct != null || bidAskRatio != null) {
        val score = run {
            var s = 0.0
            if (outerPct != null) s += (outerPct - 50.0) * 1.4
            if (bidAskRatio != null) {
                s += ((bidAskRatio - 1.0).coerceIn(-1.5, 1.5)) * 12.0
            }
            s
        }
        val label = when {
            score >= 16.0 -> "主動買氣偏強"
            score >= 5.0 -> "買盤略佔優勢"
            score <= -16.0 -> "主動賣壓偏重"
            score <= -5.0 -> "賣盤略佔優勢"
            else -> "多空力道拉鋸"
        }
        val parts = mutableListOf<String>()
        if (outerPct != null && innerPct != null) {
            parts += "外盤 ${outerPct.roundToInt()}% / 內盤 ${innerPct.roundToInt()}%"
        }
        if (bidAskRatio != null && bidSum != null && askSum != null) {
            parts += "五檔委買賣比 ${dtFmtDec2(bidAskRatio)}"
        }
        if (maxAsk?.price != null && maxAsk.volume > 0L && bidSum != null && maxAsk.volume >= (askSum ?: 1L) * 0.45) {
            parts += "賣壓較厚處 ${dtFmtPrice(maxAsk.price, isTwMarket)}"
        } else if (maxBid?.price != null && maxBid.volume > 0L && askSum != null && maxBid.volume >= (bidSum ?: 1L) * 0.45) {
            parts += "買盤支撐處 ${dtFmtPrice(maxBid.price, isTwMarket)}"
        }
        OrderFlowSignal(
            outerPercent = outerPct,
            innerPercent = innerPct,
            bidTotalLots = bidSum,
            askTotalLots = askSum,
            bidAskRatio = bidAskRatio,
            heaviestBidWallPrice = maxBid?.price,
            heaviestBidWallLots = maxBid?.volume,
            heaviestAskWallPrice = maxAsk?.price,
            heaviestAskWallLots = maxAsk?.volume,
            label = label,
            note = parts.joinToString(" · ")
        )
    } else null

    // 7. Directional Bias Score (-100 .. +100)
    var dirPoints = 0
    vwapSignal?.let {
        dirPoints += when (it.status) {
            VwapStatus.STRONG_ABOVE -> 28
            VwapStatus.OVEREXTENDED_ABOVE -> 14
            VwapStatus.NEAR_VWAP -> 0
            VwapStatus.WEAK_BELOW -> -28
            VwapStatus.OVEREXTENDED_BELOW -> -14
        }
        if (it.slopeRising == true) dirPoints += 8
        if (it.slopeRising == false) dirPoints -= 8
    }
    orb15?.let {
        dirPoints += when (it.status) {
            OrbStatus.BREAKOUT_UP -> 24
            OrbStatus.FALSE_BREAKOUT_DOWN -> 12
            OrbStatus.BREAKOUT_DOWN -> -24
            OrbStatus.FALSE_BREAKOUT_UP -> -12
            OrbStatus.INSIDE_RANGE, OrbStatus.FORMING -> 0
        }
    }
    keyLevels.pocPrice?.let { pocP ->
        val pocDiffPct = (currentPrice - pocP) / pocP * 100.0
        if (pocDiffPct >= 0.25) dirPoints += 10
        else if (pocDiffPct <= -0.25) dirPoints -= 10
    }
    orderFlowSignal?.outerPercent?.let { o ->
        if (o >= 56.0) dirPoints += 12
        else if (o <= 44.0) dirPoints -= 12
    }

    val provisionalLong = dirPoints >= 0

    // 8. Intraday Cost & Risk-Reward Plan (including TW halved day-trade tax + commission)
    val tickSize = if (isTwMarket) twTickSize(currentPrice) else 0.01
    // TW day-trade: 0.15% halved securities transaction tax + ~0.171% round-trip commission (0.1425% * 2 * 0.6 discount)
    val roundTripCostPct = if (isTwMarket) 0.321 else 0.02
    val costAmount = currentPrice * (roundTripCostPct / 100.0)
    val breakevenTicks = ceil(costAmount / tickSize).toInt().coerceAtLeast(1)

    val refAtr = atrSignal?.let { (it.atr5 + it.atr14) / 2.0 } ?: (currentPrice * 0.02)
    val minRiskDist = max(tickSize * 2.0, currentPrice * 0.004)
    val maxRiskDist = max(refAtr * 0.9, currentPrice * 0.035)

    val rrPlan: DayTradeCostAndRrPlan = buildIntradayRrPlan(
        isLongSetup = provisionalLong,
        entryPrice = currentPrice,
        vwap = vwapSignal?.vwap,
        orb15 = orb15,
        dayHigh = dayHigh,
        dayLow = dayLow,
        limitUp = detail?.limitUpPrice,
        limitDown = detail?.limitDownPrice,
        keyLevels = keyLevels,
        refAtr = refAtr,
        minRiskDist = minRiskDist,
        maxRiskDist = maxRiskDist,
        tickSize = tickSize,
        roundTripCostPct = roundTripCostPct,
        breakevenTicks = breakevenTicks
    )

    // 9. Day-Trading Suitability Score (0..100)
    var suitScore = 55
    // Liquidity / RVOL
    val rvolVal = volumeSignal?.rvol
    if (rvolVal != null) {
        suitScore += when {
            rvolVal >= 1.8 -> 18
            rvolVal >= 1.2 -> 10
            rvolVal >= 0.8 -> 0
            rvolVal >= 0.5 -> -14
            else -> -24
        }
    }
    // Volatility suitability (too dead or already exhausted)
    atrSignal?.let {
        val atrPct = (it.atr14 / currentPrice) * 100.0
        if (atrPct < 1.2) suitScore -= 15 // Too low daily range to cover day-trade costs
        else if (atrPct >= 2.2) suitScore += 8

        suitScore += when {
            it.exhaustionPct >= 105.0 -> -18
            it.exhaustionPct >= 85.0 -> -10
            it.exhaustionPct in 20.0..65.0 -> 8
            else -> 0
        }
    }
    // RR quality
    val netRr = rrPlan.netRr
    if (netRr != null) {
        suitScore += when {
            netRr >= 1.8 -> 16
            netRr >= 1.2 -> 8
            netRr >= 0.8 -> -8
            else -> -16
        }
    }
    // Near limit up / limit down penalty (TW)
    val nearLimitUp = detail?.limitUpPrice?.let { it > 0.0 && (it - currentPrice) / currentPrice <= 0.008 } == true
    val nearLimitDown = detail?.limitDownPrice?.let { it > 0.0 && (currentPrice - it) / currentPrice <= 0.008 } == true
    if (nearLimitUp || nearLimitDown) suitScore -= 18

    // 9.5 TW Phase-2 After-Hours Chip Context (Official Day-Trade Ratio + Statistical Next-Day-Flipper Brokers)
    val twChipContext: TwChipDayTradeContext? = if (isTwMarket && afterHoursData != null && !afterHoursData.isLoading) {
        val techVolByDate = technicalPoints.associate { it.date to it.volume.roundToLong() }
        val resolvedDayTrade = afterHoursData.dayTradeDays.map { rec ->
            if (rec.dayTradeRatioPercent != null) {
                rec
            } else {
                val fallbackTotal = techVolByDate[rec.date]?.takeIf { it > 0L }
                val ratio = fallbackTotal?.let {
                    ((rec.dayTradeLots.toDouble() / it.toDouble()) * 100.0).coerceIn(0.0, 100.0)
                }
                rec.copy(totalVolumeLots = fallbackTotal, dayTradeRatioPercent = ratio)
            }
        }
        val latestDt = resolvedDayTrade.firstOrNull()
        val ratios5 = resolvedDayTrade.take(5).mapNotNull { it.dayTradeRatioPercent }
        val avg5Ratio = ratios5.takeIf { it.isNotEmpty() }?.average()
        val latestRatio = latestDt?.dayTradeRatioPercent
        val flipper = afterHoursData.overnightFlipperSummary
        if (latestDt != null || flipper != null) {
            val ratioLabel = when {
                latestRatio == null -> "當沖比待更新"
                latestRatio >= 50.0 -> "當沖過熱 (≥50%)"
                latestRatio >= 35.0 -> "當沖活躍"
                latestRatio >= 20.0 -> "當沖溫和"
                else -> "當沖偏低"
            }
            TwChipDayTradeContext(
                latestDate = latestDt?.displayDate ?: flipper?.latestDate.orEmpty(),
                latestRatioPercent = latestRatio,
                avg5DayRatioPercent = avg5Ratio,
                latestDayTradeLots = latestDt?.dayTradeLots,
                shortSellSuspended = latestDt?.shortSellSuspended == true,
                ratioLabel = ratioLabel,
                flipperSummary = flipper
            )
        } else null
    } else null

    // Factor extreme day-trade overheat & high overnight flipper dump risk into suitability score
    if (twChipContext?.latestRatioPercent != null && twChipContext.latestRatioPercent >= 60.0) {
        suitScore -= 6
    }
    if (twChipContext?.flipperSummary?.riskLevel == FlipperRiskLevel.HIGH && provisionalLong) {
        suitScore -= 6
    }

    val finalSuitScore = suitScore.coerceIn(5, 98)
    val suitability = when {
        finalSuitScore >= 70 -> DayTradeSuitability.HIGH
        finalSuitScore >= 45 -> DayTradeSuitability.MODERATE
        else -> DayTradeSuitability.LOW
    }

    val direction = when {
        finalSuitScore < 38 || nearLimitUp || nearLimitDown -> DayTradeDirection.AVOID
        dirPoints >= 20 -> DayTradeDirection.LONG_BIAS
        dirPoints <= -20 -> DayTradeDirection.SHORT_BIAS
        else -> DayTradeDirection.NEUTRAL_WAIT
    }

    // 10. Warnings & Highlights
    val warnings = mutableListOf<String>()
    if (twChipContext?.shortSellSuspended == true) {
        warnings += "官方公告暫停先賣後買當日沖銷，無法先空後補。"
    }
    if (twChipContext?.flipperSummary?.riskLevel == FlipperRiskLevel.HIGH) {
        val f = twChipContext.flipperSummary
        warnings += "前日高頻隔日沖分點淨買超 ${f.totalFlipperBuyLots} 張（佔總量 ${dtFmtDec2(f.totalFlipperVolumeSharePct)}%），留意開盤獲利了結賣壓。"
    }
    if (twChipContext?.latestRatioPercent != null && twChipContext.latestRatioPercent >= 50.0) {
        val avgNote = twChipContext.avg5DayRatioPercent?.let { "（近5日均 ${dtFmtDec2(it)}%）" }.orEmpty()
        warnings += "前日官方當沖比達 ${dtFmtDec2(twChipContext.latestRatioPercent)}%$avgNote，短線籌碼浮動大易急拉急殺。"
    }
    if (rvolVal != null && rvolVal < 0.75) {
        warnings += "預估量比僅 ${dtFmtDec2(rvolVal)}x，量能偏低容易洗盤或產生滑價。"
    }
    if (atrSignal != null && atrSignal.exhaustionPct >= 85.0) {
        warnings += "今日波幅已消耗日均 ATR 的 ${atrSignal.exhaustionPct.roundToInt()}%，剩餘空間有限慎防追高殺低。"
    }
    if (!rrPlan.isWorthwhile) {
        val rrText = rrPlan.netRr?.let { "1 : ${dtFmtDec2(it)}" } ?: "不足"
        warnings += "目前日內淨風報比為 $rrText（低於 1.2），追價不划算，建議等拉回靠近防守位再評估。"
    }
    if (vwapSignal?.status == VwapStatus.OVEREXTENDED_ABOVE) {
        warnings += "現價高於均價 ${dtFmtSignedPct(vwapSignal.deviationPct)}，短線偏熱需防回測均價。"
    } else if (vwapSignal?.status == VwapStatus.OVEREXTENDED_BELOW) {
        warnings += "現價低於均價 ${dtFmtSignedPct(vwapSignal.deviationPct)}，短線急跌需防急彈。"
    }
    if (orb15?.status == OrbStatus.FALSE_BREAKOUT_UP) {
        warnings += "開盤 15 分高點出現假突破回落，多單追價風險偏高。"
    }
    if (nearLimitUp) warnings += "股價逼近漲停價，上方獲利空間受限且易鎖死或爆量打開。"
    if (nearLimitDown) warnings += "股價逼近跌停價，下檔流動性風險極高。"

    val highlights = mutableListOf<String>()
    vwapSignal?.let { highlights += "均價(VWAP)：${it.note}。" }
    orb15?.let { highlights += "開盤 15 分區間：${it.note}。" }
    volumeSignal?.let { highlights += "量能節奏：${it.note}。" }
    twChipContext?.let { chip ->
        if (chip.latestRatioPercent != null) {
            val avgPart = chip.avg5DayRatioPercent?.let { "，近5日均 ${dtFmtDec2(it)}%" }.orEmpty()
            highlights += "官方當沖比(${chip.latestDate})：${dtFmtDec2(chip.latestRatioPercent)}%$avgPart（${chip.ratioLabel}）。"
        }
        chip.flipperSummary?.takeIf { it.flipperBuyers.isNotEmpty() }?.let { f ->
            highlights += f.summary
        }
    }
    keyLevels.pocPrice?.let { pocP ->
        val rel = if (currentPrice >= pocP) "上方（轉為短線支撐）" else "下方（留意上檔套牢壓力）"
        highlights += "當日最大量價(POC)在 ${dtFmtPrice(pocP, isTwMarket)}，現價位於其$rel。"
    }
    if (keyLevels.gapPct != null && abs(keyLevels.gapPct) >= 0.5) {
        val dirTxt = if (keyLevels.gapPct > 0.0) "跳空開高" else "跳空開低"
        val fillTxt = when (keyLevels.gapFilled) {
            true -> "，盤中已回補缺口"
            false -> "，缺口尚未回補"
            null -> ""
        }
        highlights += "今日${dirTxt} ${dtFmtSignedPct(keyLevels.gapPct)}$fillTxt。"
    }

    val headline = buildString {
        append(direction.label)
        append(" · ")
        val rrText = rrPlan.netRr?.let { "日內淨 RR 1:${dtFmtDec2(it)}" } ?: "待觀察"
        append(rrText)
        if (rvolVal != null) {
            append(" · 量比 ${dtFmtDec2(rvolVal)}x")
        }
        if (twChipContext?.latestRatioPercent != null) {
            append(" · 當沖比 ${twChipContext.latestRatioPercent.roundToInt()}%")
        } else if (atrSignal != null) {
            append(" · ATR 已走 ${atrSignal.exhaustionPct.roundToInt()}%")
        }
    }

    return DayTradeReport(
        symbol = symbol,
        isTwMarket = isTwMarket,
        currentPrice = currentPrice,
        suitabilityScore = finalSuitScore,
        suitability = suitability,
        direction = direction,
        headline = headline,
        vwap = vwapSignal,
        orb15 = orb15,
        orb30 = orb30,
        volume = volumeSignal,
        atr = atrSignal,
        keyLevels = keyLevels,
        orderFlow = orderFlowSignal,
        rrPlan = rrPlan,
        twChipContext = twChipContext,
        highlights = highlights.take(5),
        warnings = warnings
    )
}

private fun buildIntradayRrPlan(
    isLongSetup: Boolean,
    entryPrice: Double,
    vwap: Double?,
    orb15: OrbSignal?,
    dayHigh: Double?,
    dayLow: Double?,
    limitUp: Double?,
    limitDown: Double?,
    keyLevels: IntradayKeyLevels,
    refAtr: Double,
    minRiskDist: Double,
    maxRiskDist: Double,
    tickSize: Double,
    roundTripCostPct: Double,
    breakevenTicks: Int
): DayTradeCostAndRrPlan {
    val costAmount = entryPrice * (roundTripCostPct / 100.0)

    if (isLongSetup) {
        // Candidate intraday stops below entry (prefer closest valid structural defense)
        val stopCandidates = listOfNotNull(
            vwap?.let { it to "VWAP 均價" },
            orb15?.low?.let { it to "ORB15 下緣" },
            keyLevels.pocPrice?.let { it to "POC 最大量價" },
            dayLow?.let { it to "當日低點" },
            keyLevels.pivotS1?.let { it to "Pivot S1" }
        ).filter { (p, _) ->
            val dist = entryPrice - p
            dist >= minRiskDist && dist <= maxRiskDist
        }.sortedByDescending { it.first } // Highest = tightest valid structural stop

        val (rawStop, stopReason) = stopCandidates.firstOrNull()
            ?: (max(tickSize, entryPrice - min(maxRiskDist, max(minRiskDist, refAtr * 0.45))) to "日內 ATR 防守")

        // Candidate intraday targets above entry
        val minTargetDist = max(costAmount * 1.5, minRiskDist * 0.8)
        val targetCandidates = listOfNotNull(
            dayHigh?.let { it to "當日高點" },
            orb15?.high?.let { it to "ORB15 上緣" },
            keyLevels.prevHigh?.let { it to "昨日高點" },
            keyLevels.pivotR1?.let { it to "Pivot R1" },
            keyLevels.pivotR2?.let { it to "Pivot R2" },
            limitUp?.let { it to "漲停價" }
        ).filter { (p, _) ->
            val dist = p - entryPrice
            dist >= minTargetDist && (limitUp == null || p <= limitUp + 0.0001)
        }.sortedBy { it.first }

        val fallbackTarget = (entryPrice + max(refAtr * 0.75, minTargetDist * 1.4)).let { t ->
            if (limitUp != null && limitUp > entryPrice) min(t, limitUp) else t
        }
        val (rawTarget, targetReason) = targetCandidates.firstOrNull()
            ?: (fallbackTarget to "日內 ATR 延伸目標")

        val risk = (entryPrice - rawStop).coerceAtLeast(tickSize)
        val reward = (rawTarget - entryPrice).coerceAtLeast(0.0)
        val riskPct = (risk / entryPrice) * 100.0
        val rewardPct = (reward / entryPrice) * 100.0
        val netReward = reward - costAmount
        val netRisk = risk + costAmount
        val netRewardPct = (netReward / entryPrice) * 100.0
        val grossRr = if (risk > 0.0) reward / risk else null
        val netRr = if (netRisk > 0.0 && netReward > 0.0) netReward / netRisk else 0.0
        val worthwhile = netRr >= 1.2

        val verdict = when {
            netRr >= 1.8 ->
                "偏多風報比佳（淨 RR 1 : ${dtFmtDec2(netRr)}），防守 $stopReason、目標看 $targetReason"
            netRr >= 1.2 ->
                "偏多風報比達標（淨 RR 1 : ${dtFmtDec2(netRr)}），須嚴守 $stopReason 停損紀律"
            else ->
                "偏多淨 RR 僅 1 : ${dtFmtDec2(netRr)}（低於 1.2），目前追價不划算，建議等拉回靠近 $stopReason"
        }

        return DayTradeCostAndRrPlan(
            isLongSetup = true,
            entryPrice = entryPrice,
            stopLossPrice = rawStop,
            stopLossReason = stopReason,
            targetPrice = rawTarget,
            targetReason = targetReason,
            riskPct = riskPct,
            rewardPct = rewardPct,
            netRewardPct = netRewardPct,
            grossRr = grossRr,
            netRr = netRr,
            tickSize = tickSize,
            estimatedRoundTripCostPct = roundTripCostPct,
            breakevenTicks = breakevenTicks,
            isWorthwhile = worthwhile,
            verdict = verdict
        )
    } else {
        // Short intraday setup: stop above entry, target below entry
        val stopCandidates = listOfNotNull(
            vwap?.let { it to "VWAP 均價" },
            orb15?.high?.let { it to "ORB15 上緣" },
            keyLevels.pocPrice?.let { it to "POC 最大量價" },
            dayHigh?.let { it to "當日高點" },
            keyLevels.pivotR1?.let { it to "Pivot R1" }
        ).filter { (p, _) ->
            val dist = p - entryPrice
            dist >= minRiskDist && dist <= maxRiskDist
        }.sortedBy { it.first } // Lowest = tightest valid stop above entry

        val (rawStop, stopReason) = stopCandidates.firstOrNull()
            ?: ((entryPrice + min(maxRiskDist, max(minRiskDist, refAtr * 0.45))) to "日內 ATR 防守")

        val minTargetDist = max(costAmount * 1.5, minRiskDist * 0.8)
        val targetCandidates = listOfNotNull(
            dayLow?.let { it to "當日低點" },
            orb15?.low?.let { it to "ORB15 下緣" },
            keyLevels.prevLow?.let { it to "昨日低點" },
            keyLevels.pivotS1?.let { it to "Pivot S1" },
            keyLevels.pivotS2?.let { it to "Pivot S2" },
            limitDown?.let { it to "跌停價" }
        ).filter { (p, _) ->
            val dist = entryPrice - p
            dist >= minTargetDist && (limitDown == null || p >= limitDown - 0.0001)
        }.sortedByDescending { it.first }

        val fallbackTarget = max(tickSize, entryPrice - max(refAtr * 0.75, minTargetDist * 1.4)).let { t ->
            if (limitDown != null && limitDown < entryPrice) max(t, limitDown) else t
        }
        val (rawTarget, targetReason) = targetCandidates.firstOrNull()
            ?: (fallbackTarget to "日內 ATR 回測目標")

        val risk = (rawStop - entryPrice).coerceAtLeast(tickSize)
        val reward = (entryPrice - rawTarget).coerceAtLeast(0.0)
        val riskPct = (risk / entryPrice) * 100.0
        val rewardPct = (reward / entryPrice) * 100.0
        val netReward = reward - costAmount
        val netRisk = risk + costAmount
        val netRewardPct = (netReward / entryPrice) * 100.0
        val grossRr = if (risk > 0.0) reward / risk else null
        val netRr = if (netRisk > 0.0 && netReward > 0.0) netReward / netRisk else 0.0
        val worthwhile = netRr >= 1.2

        val verdict = when {
            netRr >= 1.8 ->
                "偏空風報比佳（淨 RR 1 : ${dtFmtDec2(netRr)}），防守 $stopReason、目標看 $targetReason"
            netRr >= 1.2 ->
                "偏空風報比達標（淨 RR 1 : ${dtFmtDec2(netRr)}），站回 $stopReason 須嚴守停損"
            else ->
                "偏空淨 RR 僅 1 : ${dtFmtDec2(netRr)}（低於 1.2），目前追空不划算，建議等反彈靠近 $stopReason"
        }

        return DayTradeCostAndRrPlan(
            isLongSetup = false,
            entryPrice = entryPrice,
            stopLossPrice = rawStop,
            stopLossReason = stopReason,
            targetPrice = rawTarget,
            targetReason = targetReason,
            riskPct = riskPct,
            rewardPct = rewardPct,
            netRewardPct = netRewardPct,
            grossRr = grossRr,
            netRr = netRr,
            tickSize = tickSize,
            estimatedRoundTripCostPct = roundTripCostPct,
            breakevenTicks = breakevenTicks,
            isWorthwhile = worthwhile,
            verdict = verdict
        )
    }
}

internal fun dtFmtPrice(value: Double, isTwMarket: Boolean): String {
    val scaled = (value * 100.0).roundToLong()
    val sign = if (scaled < 0L) "-" else ""
    val absVal = abs(scaled)
    val whole = absVal / 100L
    val frac = absVal % 100L
    return if (isTwMarket && whole >= 1000L && frac == 0L) {
        "$sign$whole"
    } else {
        "$sign$whole.${frac.toString().padStart(2, '0')}"
    }
}

internal fun dtFmtDec2(value: Double): String {
    val scaled = (value * 100.0).roundToLong()
    val sign = if (scaled < 0L) "-" else ""
    val absVal = abs(scaled)
    return "$sign${absVal / 100L}.${(absVal % 100L).toString().padStart(2, '0')}"
}

internal fun dtFmtSignedPct(value: Double): String {
    val prefix = if (value > 0.005) "+" else ""
    return "$prefix${dtFmtDec2(value)}%"
}
