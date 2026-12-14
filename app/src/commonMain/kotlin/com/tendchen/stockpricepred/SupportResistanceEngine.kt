package com.tendchen.stockpricepred

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class SrTimeframe(val label: String, val lookbackDesc: String) {
    SHORT("短期", "近30日"),
    MEDIUM("中期", "近120日"),
    LONG("長期", "近2年")
}

enum class SrStrength(val label: String) {
    STRONG("強"),
    MEDIUM("中"),
    WEAK("弱")
}

data class SupportResistanceZone(
    val code: String,              // "R2", "R1", "S1", "S2"
    val isResistance: Boolean,
    val center: Double,
    val low: Double,
    val high: Double,
    val distancePct: Double,       // (center - currentPrice) / currentPrice * 100.0
    val strength: SrStrength,
    val score: Double,
    val touches: Int,
    val reasons: List<String>
)

data class SupportResistanceHorizon(
    val timeframe: SrTimeframe,
    val currentPrice: Double,
    val atr14: Double,
    val resistances: List<SupportResistanceZone>, // Near -> Far: [R1, R2]
    val supports: List<SupportResistanceZone>     // Near -> Far: [S1, S2]
)

data class NearestSrLevel(
    val zone: SupportResistanceZone,
    val timeframe: SrTimeframe
) {
    val shortTag: String
        get() = when (timeframe) {
            SrTimeframe.SHORT -> "短"
            SrTimeframe.MEDIUM -> "中"
            SrTimeframe.LONG -> "長"
        }
}

data class SupportResistanceSummary(
    val currentPrice: Double,
    val shortTerm: SupportResistanceHorizon,
    val mediumTerm: SupportResistanceHorizon,
    val longTerm: SupportResistanceHorizon
) {
    fun forTimeframe(tf: SrTimeframe): SupportResistanceHorizon = when (tf) {
        SrTimeframe.SHORT -> shortTerm
        SrTimeframe.MEDIUM -> mediumTerm
        SrTimeframe.LONG -> longTerm
    }

    fun nearestSupportAcrossHorizons(): NearestSrLevel? {
        val candidates = listOf(
            SrTimeframe.SHORT to shortTerm.supports,
            SrTimeframe.MEDIUM to mediumTerm.supports,
            SrTimeframe.LONG to longTerm.supports
        ).flatMap { (tf, zones) -> zones.map { NearestSrLevel(it, tf) } }
        return candidates.minWithOrNull(
            compareBy<NearestSrLevel> {
                // Round to 0.01% bucket so identical/overlapping prices prefer 短 > 中 > 長
                (abs(it.zone.distancePct) * 100.0).toLong()
            }.thenBy { it.timeframe.ordinal }
        )
    }

    fun nearestResistanceAcrossHorizons(): NearestSrLevel? {
        val candidates = listOf(
            SrTimeframe.SHORT to shortTerm.resistances,
            SrTimeframe.MEDIUM to mediumTerm.resistances,
            SrTimeframe.LONG to longTerm.resistances
        ).flatMap { (tf, zones) -> zones.map { NearestSrLevel(it, tf) } }
        return candidates.minWithOrNull(
            compareBy<NearestSrLevel> {
                (abs(it.zone.distancePct) * 100.0).toLong()
            }.thenBy { it.timeframe.ordinal }
        )
    }
}

private data class SrCandidate(
    val price: Double,
    val weight: Double,
    val tag: String,
    val factorKind: String
)

private data class SrCluster(
    val center: Double,
    val low: Double,
    val high: Double,
    val score: Double,
    val touches: Int,
    val reasons: List<String>,
    val isProjected: Boolean = false
)

internal fun computeSupportResistanceSummary(
    points: List<TechnicalPoint>,
    livePrice: Double? = null
): SupportResistanceSummary? {
    if (points.size < 5) return null
    val effectivePoints = if (livePrice != null && livePrice > 0.0) {
        val last = points.last()
        val updatedLast = last.copy(
            close = livePrice,
            high = max(last.high, livePrice),
            low = min(last.low, livePrice)
        )
        points.dropLast(1) + updatedLast
    } else {
        points
    }

    val currentPrice = effectivePoints.last().close
    if (currentPrice <= 0.0) return null

    val atr14 = computeAtr14(effectivePoints).coerceAtLeast(currentPrice * 0.005)

    val shortHorizon = computeHorizonSr(
        allPoints = effectivePoints,
        timeframe = SrTimeframe.SHORT,
        currentPrice = currentPrice,
        atr14 = atr14
    )
    val mediumHorizon = computeHorizonSr(
        allPoints = effectivePoints,
        timeframe = SrTimeframe.MEDIUM,
        currentPrice = currentPrice,
        atr14 = atr14
    )
    val longHorizon = computeHorizonSr(
        allPoints = effectivePoints,
        timeframe = SrTimeframe.LONG,
        currentPrice = currentPrice,
        atr14 = atr14
    )

    return SupportResistanceSummary(
        currentPrice = currentPrice,
        shortTerm = shortHorizon,
        mediumTerm = mediumHorizon,
        longTerm = longHorizon
    )
}

internal fun computeAtr14(points: List<TechnicalPoint>): Double {
    if (points.size < 2) {
        val p = points.lastOrNull() ?: return 0.0
        return (p.high - p.low).coerceAtLeast(p.close * 0.015)
    }
    val recent = points.takeLast(60)
    val trs = ArrayList<Double>(recent.size - 1)
    for (i in 1 until recent.size) {
        val prevClose = recent[i - 1].close
        val cur = recent[i]
        val tr = max(
            cur.high - cur.low,
            max(abs(cur.high - prevClose), abs(cur.low - prevClose))
        )
        if (tr.isFinite() && tr >= 0.0) trs.add(tr)
    }
    if (trs.isEmpty()) return points.last().close * 0.015
    val period = min(14, trs.size)
    var atr = trs.take(period).average()
    for (i in period until trs.size) {
        atr = (atr * (period - 1) + trs[i]) / period
    }
    return atr
}

private fun computeSma(points: List<TechnicalPoint>, period: Int): Double? {
    if (points.size < period || period <= 0) return null
    var sum = 0.0
    for (i in (points.size - period) until points.size) {
        sum += points[i].close
    }
    return sum / period
}

private fun computeBollinger20(points: List<TechnicalPoint>): Pair<Double, Double>? {
    if (points.size < 20) return null
    val slice = points.takeLast(20)
    val mean = slice.sumOf { it.close } / 20.0
    val variance = slice.sumOf { (it.close - mean) * (it.close - mean) } / 20.0
    val std = sqrt(variance)
    return (mean + 2.0 * std) to (mean - 2.0 * std)
}

private fun computeHorizonSr(
    allPoints: List<TechnicalPoint>,
    timeframe: SrTimeframe,
    currentPrice: Double,
    atr14: Double
): SupportResistanceHorizon {
    val windowBars: Int
    val swingK: Int
    val mergeTol: Double
    val halfBand: Double
    val minTierGap: Double

    when (timeframe) {
        SrTimeframe.SHORT -> {
            windowBars = 30
            swingK = 2
            mergeTol = max(0.75 * atr14, currentPrice * 0.012)
            halfBand = (0.35 * atr14).coerceIn(currentPrice * 0.004, currentPrice * 0.025)
            minTierGap = max(1.0 * atr14, currentPrice * 0.015)
        }
        SrTimeframe.MEDIUM -> {
            windowBars = 120
            swingK = 5
            mergeTol = max(1.10 * atr14, currentPrice * 0.022)
            halfBand = (0.45 * atr14).coerceIn(currentPrice * 0.007, currentPrice * 0.035)
            minTierGap = max(1.4 * atr14, currentPrice * 0.025)
        }
        SrTimeframe.LONG -> {
            windowBars = 500
            swingK = 10
            mergeTol = max(1.50 * atr14, currentPrice * 0.035)
            halfBand = (0.60 * atr14).coerceIn(currentPrice * 0.012, currentPrice * 0.050)
            minTierGap = max(2.0 * atr14, currentPrice * 0.040)
        }
    }

    val window = if (allPoints.size > windowBars) allPoints.takeLast(windowBars) else allPoints
    val n = window.size
    val candidates = mutableListOf<SrCandidate>()

    val avgVol = window.map { it.volume }.filter { it > 0.0 }.let {
        if (it.isNotEmpty()) it.average() else 0.0
    }

    // 1. Swing Highs & Swing Lows (Fractals)
    val effectiveK = swingK.coerceAtMost(((n - 1) / 2).coerceAtLeast(1))
    if (n >= effectiveK * 2 + 1) {
        for (i in effectiveK until (n - effectiveK)) {
            val h = window[i].high
            val l = window[i].low
            var isSwingHigh = true
            var isSwingLow = true
            for (j in (i - effectiveK)..(i + effectiveK)) {
                if (j == i) continue
                if (window[j].high > h) isSwingHigh = false
                if (window[j].low < l) isSwingLow = false
                if (!isSwingHigh && !isSwingLow) break
            }
            val recencyFactor = 0.55 + 0.45 * (i.toDouble() / (n - 1).coerceAtLeast(1))
            val volBoost = if (avgVol > 0.0 && window[i].volume > avgVol * 1.35) 1.30 else 1.0
            if (isSwingHigh) {
                candidates.add(SrCandidate(h, 2.2 * recencyFactor * volBoost, "前高", "SWING"))
            }
            if (isSwingLow) {
                candidates.add(SrCandidate(l, 2.2 * recencyFactor * volBoost, "前低", "SWING"))
            }
        }
    }

    // Also include the period's absolute High & Low (important when extremes lie near edges)
    val periodHighBar = window.maxByOrNull { it.high }
    val periodLowBar = window.minByOrNull { it.low }
    if (periodHighBar != null) {
        candidates.add(SrCandidate(periodHighBar.high, 2.0, "區間高", "EXTREME"))
    }
    if (periodLowBar != null) {
        candidates.add(SrCandidate(periodLowBar.low, 2.0, "區間低", "EXTREME"))
    }

    // 2. Volume Profile High-Volume Nodes (HVN)
    val minLow = periodLowBar?.low ?: currentPrice
    val maxHigh = periodHighBar?.high ?: currentPrice
    val priceSpan = maxHigh - minLow
    val binCount = 40
    val binVolumes = DoubleArray(binCount)
    if (priceSpan > 0.0 && avgVol > 0.0) {
        for (bar in window) {
            if (bar.volume <= 0.0) continue
            val bStart = (((bar.low - minLow) / priceSpan) * binCount).toInt().coerceIn(0, binCount - 1)
            val bEnd = (((bar.high - minLow) / priceSpan) * binCount).toInt().coerceIn(0, binCount - 1)
            val spread = (bEnd - bStart + 1).coerceAtLeast(1)
            val perBin = bar.volume / spread
            for (b in bStart..bEnd) binVolumes[b] += perBin
        }
        val avgBinVol = binVolumes.average()
        if (avgBinVol > 0.0) {
            val hvnPeaks = mutableListOf<Pair<Int, Double>>()
            for (b in 0 until binCount) {
                val v = binVolumes[b]
                if (v < avgBinVol * 1.35) continue
                val leftOk = b == 0 || v >= binVolumes[b - 1]
                val rightOk = b == binCount - 1 || v >= binVolumes[b + 1]
                if (leftOk && rightOk) {
                    hvnPeaks.add(b to v)
                }
            }
            hvnPeaks.sortByDescending { it.second }
            val pickedBins = mutableListOf<Int>()
            for ((binIdx, volVal) in hvnPeaks) {
                if (pickedBins.any { abs(it - binIdx) < 2 }) continue
                pickedBins.add(binIdx)
                val binCenter = minLow + (binIdx + 0.5) / binCount * priceSpan
                val ratioBoost = (volVal / avgBinVol).coerceIn(1.35, 3.0)
                candidates.add(SrCandidate(binCenter, 1.4 * ratioBoost, "大量區", "VOLUME"))
                if (pickedBins.size >= 6) break
            }
        }
    }

    // 3. Key Moving Averages, Bollinger Bands, and 52-Week High/Low
    when (timeframe) {
        SrTimeframe.SHORT -> {
            computeSma(allPoints, 5)?.let { candidates.add(SrCandidate(it, 1.3, "5MA", "MA")) }
            computeSma(allPoints, 10)?.let { candidates.add(SrCandidate(it, 1.6, "10MA", "MA")) }
            computeSma(allPoints, 20)?.let { candidates.add(SrCandidate(it, 2.2, "20MA", "MA")) }
            computeBollinger20(allPoints)?.let { (upper, lower) ->
                candidates.add(SrCandidate(upper, 1.5, "布林上軌", "BB"))
                candidates.add(SrCandidate(lower, 1.5, "布林下軌", "BB"))
            }
        }
        SrTimeframe.MEDIUM -> {
            computeSma(allPoints, 20)?.let { candidates.add(SrCandidate(it, 1.8, "20MA", "MA")) }
            computeSma(allPoints, 60)?.let { candidates.add(SrCandidate(it, 2.8, "60MA", "MA")) }
            computeSma(allPoints, 120)?.let { candidates.add(SrCandidate(it, 2.4, "120MA", "MA")) }
        }
        SrTimeframe.LONG -> {
            computeSma(allPoints, 120)?.let { candidates.add(SrCandidate(it, 2.2, "120MA", "MA")) }
            computeSma(allPoints, 240)?.let { candidates.add(SrCandidate(it, 3.2, "240MA", "MA")) }
            val yearWindow = allPoints.takeLast(min(252, allPoints.size))
            yearWindow.maxOfOrNull { it.high }?.let {
                candidates.add(SrCandidate(it, 2.8, "52週高", "WEEK52"))
            }
            yearWindow.minOfOrNull { it.low }?.let {
                candidates.add(SrCandidate(it, 2.8, "52週低", "WEEK52"))
            }
        }
    }

    // 4. Unclosed Gaps (important for TW limit/opening gaps and US earnings gaps)
    if (n >= 3) {
        for (i in 1 until n) {
            val prev = window[i - 1]
            val cur = window[i]
            // Gap up: cur.low > prev.high * 1.006 -> prev.high acts as support if unfilled
            if (cur.low > prev.high * 1.006) {
                var filled = false
                for (j in (i + 1) until n) {
                    if (window[j].low <= prev.high * 1.002) {
                        filled = true
                        break
                    }
                }
                if (!filled) {
                    candidates.add(SrCandidate(prev.high, 2.1, "缺口", "GAP"))
                }
            }
            // Gap down: cur.high < prev.low * 0.994 -> prev.low acts as resistance if unfilled
            if (cur.high < prev.low * 0.994) {
                var filled = false
                for (j in (i + 1) until n) {
                    if (window[j].high >= prev.low * 0.998) {
                        filled = true
                        break
                    }
                }
                if (!filled) {
                    candidates.add(SrCandidate(prev.low, 2.1, "缺口", "GAP"))
                }
            }
        }
    }

    // 5. Cluster nearby candidates into Confluence Zones
    val sorted = candidates.filter { it.price.isFinite() && it.price > 0.0 }.sortedBy { it.price }
    val grouped = mutableListOf<MutableList<SrCandidate>>()
    for (cand in sorted) {
        val lastGroup = grouped.lastOrNull()
        if (lastGroup != null) {
            val groupCenter = lastGroup.sumOf { it.price * it.weight } / lastGroup.sumOf { it.weight }
            if (abs(cand.price - groupCenter) <= mergeTol) {
                lastGroup.add(cand)
                continue
            }
        }
        grouped.add(mutableListOf(cand))
    }

    val tagPriority = mapOf(
        "支壓互換" to 1,
        "52週高" to 2,
        "52週低" to 2,
        "240MA" to 3,
        "120MA" to 4,
        "60MA" to 5,
        "20MA" to 6,
        "大量區" to 7,
        "缺口" to 8,
        "10MA" to 9,
        "5MA" to 10,
        "布林上軌" to 11,
        "布林下軌" to 11,
        "前高" to 12,
        "前低" to 12,
        "區間高" to 13,
        "區間低" to 13
    )

    val clusters = grouped.map { members ->
        val wSum = members.sumOf { it.weight }.coerceAtLeast(1e-6)
        val center = members.sumOf { it.price * it.weight } / wSum
        val minMem = members.minOf { it.price }
        val maxMem = members.maxOf { it.price }
        val zoneLow = min(center - halfBand, max(minMem, center - halfBand * 1.4)).coerceAtLeast(0.01)
        val zoneHigh = max(center + halfBand, min(maxMem, center + halfBand * 1.4))

        // Count distinct historical tests & role reversals (price touching the zone from above/below)
        var testsFromBelow = 0
        var testsFromAbove = 0
        var lastTouchIdx = -10
        for (i in 0 until n) {
            val bar = window[i]
            val touchesZone = bar.high >= zoneLow && bar.low <= zoneHigh
            if (touchesZone && (i - lastTouchIdx) >= 3) {
                if (bar.close <= center) testsFromBelow++ else testsFromAbove++
                lastTouchIdx = i
            }
        }
        val totalTouches = testsFromBelow + testsFromAbove
        val hasRoleReversal = testsFromBelow >= 1 && testsFromAbove >= 1

        val distinctFactors = members.map { it.factorKind }.toSet().size
        var score = members.sumOf { it.weight }
        score += min(totalTouches, 5) * 0.75
        if (hasRoleReversal) score += 1.6
        if (distinctFactors >= 2) score += (distinctFactors - 1) * 1.4

        // Volume concentration bonus at cluster center
        if (priceSpan > 0.0 && avgVol > 0.0) {
            val bIdx = (((center - minLow) / priceSpan) * binCount).toInt().coerceIn(0, binCount - 1)
            val avgBinVol = binVolumes.average()
            if (avgBinVol > 0.0 && binVolumes[bIdx] > avgBinVol * 1.25) {
                score += 0.9
            }
        }

        val rawTags = members.map { it.tag }.toMutableSet()
        if (hasRoleReversal) rawTags.add("支壓互換")
        val orderedTags = rawTags
            .sortedBy { tagPriority[it] ?: 50 }
            .take(3)
            .toMutableList()
        if (totalTouches >= 2 && orderedTags.size < 3) {
            orderedTags.add("測試${totalTouches}次")
        }

        SrCluster(
            center = center,
            low = zoneLow,
            high = zoneHigh,
            score = score,
            touches = totalTouches,
            reasons = orderedTags
        )
    }

    // 6. Select Top 2 Resistances (R1, R2) & Top 2 Supports (S1, S2)
    val nearBuffer = max(0.25 * atr14, currentPrice * 0.004)
    val resistancePool = clusters.filter { it.center > currentPrice + nearBuffer }
    val supportPool = clusters.filter { it.center < currentPrice - nearBuffer }

    val selectedResistances = selectTwoTiers(
        pool = resistancePool,
        currentPrice = currentPrice,
        minTierGap = minTierGap,
        isResistance = true
    ).toMutableList()

    val selectedSupports = selectTwoTiers(
        pool = supportPool,
        currentPrice = currentPrice,
        minTierGap = minTierGap,
        isResistance = false
    ).toMutableList()

    // 7. Projected Fibonacci fallback when stock is at breakout highs or breakdown lows
    val swingSpan = max(maxHigh - minLow, atr14 * 3.0)
    if (selectedResistances.size < 2) {
        val baseRef = max(maxHigh, currentPrice)
        val projLevels = listOf(
            (baseRef + swingSpan * 0.272) to "費波1.272",
            (baseRef + swingSpan * 0.618) to "費波1.618",
            (currentPrice + atr14 * 2.0) to "ATR推估",
            (currentPrice + atr14 * 4.0) to "ATR推估"
        )
        for ((projPrice, tag) in projLevels) {
            if (selectedResistances.size >= 2) break
            if (projPrice <= currentPrice + nearBuffer) continue
            if (selectedResistances.any { abs(it.center - projPrice) < minTierGap }) continue
            selectedResistances.add(
                SrCluster(
                    center = projPrice,
                    low = (projPrice - halfBand).coerceAtLeast(currentPrice + nearBuffer * 0.5),
                    high = projPrice + halfBand,
                    score = 2.0,
                    touches = 0,
                    reasons = listOf(tag),
                    isProjected = true
                )
            )
        }
        selectedResistances.sortBy { it.center }
    }

    if (selectedSupports.size < 2) {
        val baseRef = min(minLow, currentPrice)
        val projLevels = listOf(
            (baseRef - swingSpan * 0.272) to "費波推估",
            (baseRef - swingSpan * 0.618) to "費波推估",
            (currentPrice - atr14 * 2.0) to "ATR推估",
            (currentPrice - atr14 * 4.0) to "ATR推估"
        )
        for ((projPrice, tag) in projLevels) {
            if (selectedSupports.size >= 2) break
            if (projPrice <= 0.01 || projPrice >= currentPrice - nearBuffer) continue
            if (selectedSupports.any { abs(it.center - projPrice) < minTierGap }) continue
            selectedSupports.add(
                SrCluster(
                    center = projPrice,
                    low = (projPrice - halfBand).coerceAtLeast(0.01),
                    high = min(projPrice + halfBand, currentPrice - nearBuffer * 0.5),
                    score = 2.0,
                    touches = 0,
                    reasons = listOf(tag),
                    isProjected = true
                )
            )
        }
        selectedSupports.sortByDescending { it.center }
    }

    fun toZone(cluster: SrCluster, code: String, isResistance: Boolean): SupportResistanceZone {
        val distPct = ((cluster.center - currentPrice) / currentPrice) * 100.0
        val strength = when {
            cluster.isProjected -> SrStrength.WEAK
            cluster.score >= 7.0 -> SrStrength.STRONG
            cluster.score >= 4.0 -> SrStrength.MEDIUM
            else -> SrStrength.WEAK
        }
        return SupportResistanceZone(
            code = code,
            isResistance = isResistance,
            center = cluster.center,
            low = cluster.low,
            high = cluster.high,
            distancePct = distPct,
            strength = strength,
            score = cluster.score,
            touches = cluster.touches,
            reasons = cluster.reasons
        )
    }

    val finalResistances = selectedResistances
        .sortedBy { it.center }
        .take(2)
        .mapIndexed { idx, c -> toZone(c, "R${idx + 1}", isResistance = true) }

    val finalSupports = selectedSupports
        .sortedByDescending { it.center }
        .take(2)
        .mapIndexed { idx, c -> toZone(c, "S${idx + 1}", isResistance = false) }

    return SupportResistanceHorizon(
        timeframe = timeframe,
        currentPrice = currentPrice,
        atr14 = atr14,
        resistances = finalResistances,
        supports = finalSupports
    )
}

private fun selectTwoTiers(
    pool: List<SrCluster>,
    currentPrice: Double,
    minTierGap: Double,
    isResistance: Boolean
): List<SrCluster> {
    if (pool.isEmpty()) return emptyList()
    // Order nearest-to-current first
    val ordered = if (isResistance) pool.sortedBy { it.center } else pool.sortedByDescending { it.center }

    // Rank each candidate balancing confluence strength and proximity to current price
    fun rankValue(c: SrCluster): Double {
        val relDist = abs(c.center - currentPrice) / currentPrice
        return c.score / (1.0 + relDist * 4.0)
    }

    // Tier 1: prefer a strong level within the closer half of the pool
    val nearCutoff = ordered.take(max(3, (ordered.size + 1) / 2))
    val first = nearCutoff.maxByOrNull { rankValue(it) } ?: ordered.first()

    // Tier 2: strongest level further out by at least minTierGap
    val furtherPool = ordered.filter {
        if (isResistance) it.center >= first.center + minTierGap
        else it.center <= first.center - minTierGap
    }
    val second = furtherPool.maxByOrNull { it.score / (1.0 + abs(it.center - currentPrice) / currentPrice * 1.5) }

    // If no level exists further out, check if there is a nearer distinct level inside
    val altInner = if (second == null) {
        ordered.filter {
            if (isResistance) it.center <= first.center - minTierGap
            else it.center >= first.center + minTierGap
        }.maxByOrNull { rankValue(it) }
    } else null

    val result = listOfNotNull(first, second ?: altInner)
    return if (isResistance) result.sortedBy { it.center } else result.sortedByDescending { it.center }
}
