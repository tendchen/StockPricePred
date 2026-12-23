package com.tendchen.stockpricepred

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.round

enum class RadarSource(val label: String) {
    HOLDING("我的持股"),
    WATCHLIST("名片清單"),
    HOT("熱門股")
}

enum class RadarAlertType(val label: String, val shortLabel: String, val priority: Int) {
    STOP_TRIGGERED("觸及停損／防守線", "破防守", 4),
    BUY_TRIGGERED("已到買點區", "到買點", 3),
    SELL_TRIGGERED("已到賣點／停利區", "到賣點", 2),
    NONE("觀察中", "觀察", 0)
}

data class HotStockCandidate(
    val symbol: String,
    val name: String? = null,
    val hotReason: String = "熱門股"
)

data class RadarScanItem(
    val symbol: String,
    val displayName: String,
    val isTwMarket: Boolean,
    val sources: Set<RadarSource>,
    val hotReason: String? = null,
    val currentPrice: Double,
    val changePercent: Double,
    val compositeScore: Int,
    val stance: TradeActionStance,
    val alertType: RadarAlertType,
    val alertHeadline: String,
    val alertReason: String,
    val buyZoneLow: Double,
    val buyZoneHigh: Double,
    val sellZoneLow: Double,
    val sellZoneHigh: Double,
    val target1: Double,
    val stopLoss: Double,
    val riskReward: Double?,
    val distanceToBuyPct: Double,
    val distanceToSellPct: Double,
    val actionSummary: String,
    val recommendScore: Double,
    val isInWatchlist: Boolean,
    val isHolding: Boolean
)

data class SignalRadarSnapshot(
    val market: String,
    val scannedAtEpochSec: Long = 0L,
    val scannedAtLabel: String = "",
    val triggeredAlerts: List<RadarScanItem> = emptyList(),
    val hotRecommendations: List<RadarScanItem> = emptyList(),
    val watchlistItems: List<RadarScanItem> = emptyList(),
    val isLoading: Boolean = false,
    val progressText: String = "",
    val errorMessage: String? = null
)

private val radarJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

private val fallbackUsHotCandidates = listOf(
    HotStockCandidate("NVDA", "NVIDIA", "熱門科技"),
    HotStockCandidate("AAPL", "Apple", "熱門權值"),
    HotStockCandidate("MSFT", "Microsoft", "熱門權值"),
    HotStockCandidate("TSLA", "Tesla", "熱門動能"),
    HotStockCandidate("AMD", "AMD", "熱門半導體"),
    HotStockCandidate("META", "Meta", "熱門科技"),
    HotStockCandidate("AMZN", "Amazon", "熱門權值"),
    HotStockCandidate("AVGO", "Broadcom", "熱門半導體"),
    HotStockCandidate("PLTR", "Palantir", "熱門題材"),
    HotStockCandidate("MU", "Micron", "熱門記憶體")
)

private val fallbackTwHotCandidates = listOf(
    HotStockCandidate("2330.TW", "台積電", "熱門權值"),
    HotStockCandidate("2317.TW", "鴻海", "熱門AI"),
    HotStockCandidate("2454.TW", "聯發科", "熱門半導體"),
    HotStockCandidate("2382.TW", "廣達", "熱門AI"),
    HotStockCandidate("2303.TW", "聯電", "熱門成交"),
    HotStockCandidate("2891.TW", "中信金", "熱門金融"),
    HotStockCandidate("2603.TW", "長榮", "熱門航運"),
    HotStockCandidate("3231.TW", "緯創", "熱門AI"),
    HotStockCandidate("2308.TW", "台達電", "熱門權值"),
    HotStockCandidate("0050.TW", "元大台灣50", "熱門ETF")
)

internal fun isValidHotEquitySymbol(raw: String, isTwMarket: Boolean): Boolean {
    val sym = raw.uppercase().trim()
    if (sym.isBlank() || sym.length > 14) return false
    if (sym.startsWith("^") || sym.contains("=") || sym.contains("&")) return false
    return if (isTwMarket) {
        (sym.endsWith(".TW") || sym.endsWith(".TWO")) && sym.substringBefore('.').all { it.isLetterOrDigit() }
    } else {
        !sym.endsWith(".TW") && !sym.endsWith(".TWO") && !sym.endsWith("-USD") &&
            !sym.contains(".") && sym.all { it.isLetter() || it == '-' }
    }
}

internal fun parseYahooTrendingSymbols(jsonStr: String, isTwMarket: Boolean): List<HotStockCandidate> {
    val root = try {
        radarJson.parseToJsonElement(jsonStr) as? JsonObject
    } catch (_: Throwable) {
        null
    } ?: return emptyList()
    val quotes = root["finance"]?.jsonObject
        ?.get("result")?.jsonArray
        ?.firstOrNull()?.jsonObject
        ?.get("quotes")?.jsonArray
        ?: return emptyList()

    val out = mutableListOf<HotStockCandidate>()
    for (el in quotes) {
        val sym = (el as? JsonObject)?.get("symbol")?.jsonPrimitive?.contentOrNull?.uppercase()?.trim() ?: continue
        if (isValidHotEquitySymbol(sym, isTwMarket)) {
            out.add(HotStockCandidate(symbol = sym, name = null, hotReason = "Yahoo 熱搜"))
        }
    }
    return out
}

internal fun parseYahooMostActivesSymbols(jsonStr: String): List<HotStockCandidate> {
    val root = try {
        radarJson.parseToJsonElement(jsonStr) as? JsonObject
    } catch (_: Throwable) {
        null
    } ?: return emptyList()
    val quotes = root["finance"]?.jsonObject
        ?.get("result")?.jsonArray
        ?.firstOrNull()?.jsonObject
        ?.get("quotes")?.jsonArray
        ?: return emptyList()

    val out = mutableListOf<HotStockCandidate>()
    for (el in quotes) {
        val obj = el as? JsonObject ?: continue
        val sym = obj["symbol"]?.jsonPrimitive?.contentOrNull?.uppercase()?.trim() ?: continue
        if (!isValidHotEquitySymbol(sym, isTwMarket = false)) continue
        val name = obj["shortName"]?.jsonPrimitive?.contentOrNull
            ?: obj["longName"]?.jsonPrimitive?.contentOrNull
        out.add(HotStockCandidate(symbol = sym, name = name, hotReason = "成交熱門"))
    }
    return out
}

internal fun parseTwseTopVolumeStocks(jsonStr: String): List<HotStockCandidate> {
    val arr = try {
        radarJson.parseToJsonElement(jsonStr) as? JsonArray
    } catch (_: Throwable) {
        null
    } ?: return emptyList()

    val out = mutableListOf<HotStockCandidate>()
    for (el in arr) {
        val obj = el as? JsonObject ?: continue
        val code = obj["Code"]?.jsonPrimitive?.contentOrNull?.trim() ?: continue
        if (code.length !in 4..6 || !code.all { it.isLetterOrDigit() }) continue
        // Skip inverse / leveraged ETFs (ending in L or R) so recommendations focus on clean stocks & standard ETFs
        if (code.startsWith("00") && (code.endsWith("L", ignoreCase = true) || code.endsWith("R", ignoreCase = true))) {
            continue
        }
        val name = obj["Name"]?.jsonPrimitive?.contentOrNull?.trim()
        out.add(HotStockCandidate(symbol = "$code.TW", name = name, hotReason = "成交量前20"))
    }
    return out
}

internal fun mergeHotStockCandidates(
    primary: List<HotStockCandidate>,
    secondary: List<HotStockCandidate>,
    isTwMarket: Boolean,
    limit: Int = 12
): List<HotStockCandidate> {
    val seen = LinkedHashMap<String, HotStockCandidate>()
    for (cand in primary + secondary) {
        val norm = cand.symbol.uppercase().trim()
        if (!isValidHotEquitySymbol(norm, isTwMarket)) continue
        val existing = seen[norm]
        if (existing == null) {
            seen[norm] = cand.copy(symbol = norm)
        } else if (existing.name.isNullOrBlank() && !cand.name.isNullOrBlank()) {
            seen[norm] = existing.copy(name = cand.name)
        }
        if (seen.size >= limit) break
    }
    if (seen.isEmpty()) {
        val fallback = if (isTwMarket) fallbackTwHotCandidates else fallbackUsHotCandidates
        fallback.take(limit).forEach { seen[it.symbol] = it }
    }
    return seen.values.toList()
}

internal fun evaluateRadarScanItem(
    symbol: String,
    displayName: String,
    isTwMarket: Boolean,
    quote: StockQuote?,
    technicalPoints: List<TechnicalPoint>,
    sources: Set<RadarSource>,
    hotReason: String? = null,
    holdingPosition: StockPositionSummary? = null,
    horizon: TradeSignalHorizon = TradeSignalHorizon.SHORT,
    riskProfile: PositionRiskProfile = PositionRiskProfile.BALANCED
): RadarScanItem? {
    val livePrice = quote?.currentPrice?.takeIf { it.isFinite() && it > 0.0 }
        ?: technicalPoints.lastOrNull()?.close?.takeIf { it.isFinite() && it > 0.0 }
        ?: return null
    if (technicalPoints.size < 10) return null

    val srSummary = computeSupportResistanceSummary(points = technicalPoints, livePrice = livePrice) ?: return null
    val report = computeTradeSignalReport(
        symbol = symbol,
        isTwMarket = isTwMarket,
        quote = quote,
        technicalPoints = technicalPoints,
        srSummary = srSummary,
        holdingPosition = holdingPosition,
        horizon = horizon
    ) ?: return null

    val posPlan = computePositionActionPlan(
        report = report,
        isTwMarket = isTwMarket,
        holdingPosition = holdingPosition,
        srSummary = srSummary,
        profile = riskProfile
    )

    val plan = report.pricePlan
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }
    val isHolding = holdingPosition?.isOpen == true
    val distToBuyPct = ((livePrice - plan.buyZoneHigh) / livePrice) * 100.0
    val distToSellPct = ((plan.sellZoneLow - livePrice) / livePrice) * 100.0
    val nearBuyZone = plan.inBuyZone || (livePrice > plan.stopLoss && distToBuyPct <= 1.5 && distToBuyPct >= -3.0)
    val reachedSellZone = plan.inSellZone || livePrice >= plan.target1 * 0.995 || distToSellPct <= 0.8
    val trailingStop = posPlan.trailingStopPrice

    val (alertType, alertHeadline, alertReason) = when {
        // 1. Holding hit stop-loss, deep-loss breakdown, or trailing stop (highest urgency)
        isHolding && livePrice <= plan.stopLoss * 1.005 -> Triple(
            RadarAlertType.STOP_TRIGGERED,
            "跌破停損 ${fmt(plan.stopLoss)}",
            "現價 ${fmt(livePrice)} 已觸及結構停損線，${posPlan.summaryOneLiner}"
        )
        holdingPosition != null && holdingPosition.isOpen && (
            posPlan.primarySeverity == HoldingAdviceSeverity.DANGER ||
                (holdingPosition.unrealizedReturnPct <= -10.0 &&
                    (report.stance == TradeActionStance.SELL_CAUTION || report.compositeScore <= 44))
            ) -> Triple(
            RadarAlertType.STOP_TRIGGERED,
            "持股虧損 ${formatPortfolioSignedPercent(holdingPosition.unrealizedReturnPct)} 破防守警戒",
            "結構偏弱（${report.compositeScore} 分 · ${report.stance.label}），${posPlan.summaryOneLiner}"
        )
        isHolding && trailingStop != null && livePrice <= trailingStop * 1.003 -> Triple(
            RadarAlertType.STOP_TRIGGERED,
            "觸及移動停利 ${fmt(trailingStop)}",
            "現價 ${fmt(livePrice)} 逼近移動停利防守位，留意鎖住帳面獲利"
        )
        // 2. Reached Buy Zone with favorable structure
        nearBuyZone && report.compositeScore >= 56 &&
            (report.stance == TradeActionStance.STRONG_BUY || report.stance == TradeActionStance.BUY_ZONE) -> {
            val rrText = plan.currentRiskReward?.let { "，風報比 ${formatOneDecimal(it)}x" }.orEmpty()
            val buyStatus = if (plan.inBuyZone) "已落入買區" else "逼近買區上緣"
            Triple(
                RadarAlertType.BUY_TRIGGERED,
                "$buyStatus ${fmt(plan.buyZoneLow)}~${fmt(plan.buyZoneHigh)}",
                "評分 ${report.compositeScore} 分（${report.stance.label}）$rrText，目標 ${fmt(plan.target1)}、防守 ${fmt(plan.stopLoss)}"
            )
        }
        // 3. Reached Sell Zone / Target 1 / High-level reduce warning
        reachedSellZone && (isHolding || report.stance == TradeActionStance.REDUCE_ZONE || report.stance == TradeActionStance.SELL_CAUTION || report.compositeScore <= 46) -> {
            val sellTag = if (holdingPosition != null && holdingPosition.isOpen && holdingPosition.unrealizedReturnPct > 0.0) "達標停利區" else "已到賣點壓力區"
            Triple(
                RadarAlertType.SELL_TRIGGERED,
                "$sellTag ${fmt(plan.sellZoneLow)}~${fmt(plan.sellZoneHigh)}",
                "現價 ${fmt(livePrice)} 進入壓力區（目標1 ${fmt(plan.target1)}），${posPlan.summaryOneLiner}"
            )
        }
        holdingPosition != null && holdingPosition.isOpen && holdingPosition.unrealizedReturnPct >= 12.0 &&
            (report.stance == TradeActionStance.REDUCE_ZONE || report.stance == TradeActionStance.SELL_CAUTION) -> Triple(
            RadarAlertType.SELL_TRIGGERED,
            "獲利達 ${formatPortfolioSignedPercent(holdingPosition.unrealizedReturnPct)} 且動能轉弱",
            posPlan.summaryOneLiner
        )
        else -> Triple(
            RadarAlertType.NONE,
            "${report.stance.label} · ${report.compositeScore} 分",
            if (distToBuyPct > 0.0) {
                "距買區尚有 ${formatOneDecimal(distToBuyPct)}%，目標 ${fmt(plan.target1)}"
            } else {
                "現價位處支撐附近，防守 ${fmt(plan.stopLoss)}"
            }
        )
    }

    // Compute recommendation ranking score for Hot Stocks & Watchlist sorting
    val rrBonus = ((plan.currentRiskReward ?: plan.pullbackRiskReward ?: 1.0).coerceIn(0.0, 3.5) - 1.0) * 6.0
    val buyProximityBonus = when {
        alertType == RadarAlertType.BUY_TRIGGERED -> 22.0
        plan.inBuyZone -> 12.0
        distToBuyPct in 0.0..4.0 -> 7.0
        else -> 0.0
    }
    val cautionPenalty = if (report.stance == TradeActionStance.SELL_CAUTION) -15.0 else 0.0
    val recommendScore = report.compositeScore.toDouble() + rrBonus + buyProximityBonus + cautionPenalty

    val changePct = quote?.percentChange ?: run {
        val prev = technicalPoints.getOrNull(technicalPoints.size - 2)?.close ?: livePrice
        if (prev > 0.0) round(((livePrice - prev) / prev) * 10000.0) / 100.0 else 0.0
    }

    return RadarScanItem(
        symbol = symbol.uppercase().trim(),
        displayName = displayName.ifBlank { symbol },
        isTwMarket = isTwMarket,
        sources = sources,
        hotReason = hotReason,
        currentPrice = livePrice,
        changePercent = changePct,
        compositeScore = report.compositeScore,
        stance = report.stance,
        alertType = alertType,
        alertHeadline = alertHeadline,
        alertReason = alertReason,
        buyZoneLow = plan.buyZoneLow,
        buyZoneHigh = plan.buyZoneHigh,
        sellZoneLow = plan.sellZoneLow,
        sellZoneHigh = plan.sellZoneHigh,
        target1 = plan.target1,
        stopLoss = plan.stopLoss,
        riskReward = plan.currentRiskReward ?: plan.pullbackRiskReward,
        distanceToBuyPct = distToBuyPct,
        distanceToSellPct = distToSellPct,
        actionSummary = posPlan.summaryOneLiner,
        recommendScore = recommendScore,
        isInWatchlist = RadarSource.WATCHLIST in sources || isHolding,
        isHolding = isHolding
    )
}

internal const val DEFAULT_ALERT_COOLDOWN_SEC = 4L * 3600L // 4 hours per symbol + alertType

internal fun buildAlertCooldownKey(symbol: String, alertType: RadarAlertType): String =
    "${symbol.uppercase().trim()}|${alertType.name}"

internal fun deserializeAlertCooldownMap(raw: String, nowEpochSec: Long): MutableMap<String, Long> {
    val map = mutableMapOf<String, Long>()
    if (raw.isBlank()) return map
    val pruneBefore = nowEpochSec - 48L * 3600L
    raw.split(";").forEach { entry ->
        val idx = entry.indexOf('=')
        if (idx > 0 && idx < entry.lastIndex) {
            val k = entry.substring(0, idx).trim()
            val ts = entry.substring(idx + 1).trim().toLongOrNull()
            if (k.isNotBlank() && ts != null && ts >= pruneBefore) {
                map[k] = ts
            }
        }
    }
    return map
}

internal fun serializeAlertCooldownMap(map: Map<String, Long>, nowEpochSec: Long): String {
    val pruneBefore = nowEpochSec - 48L * 3600L
    return map.entries
        .filter { it.value >= pruneBefore }
        .sortedByDescending { it.value }
        .take(120)
        .joinToString(";") { "${it.key}=${it.value}" }
}

internal fun filterNewlyTriggeredAlerts(
    triggeredAlerts: List<RadarScanItem>,
    lastNotifiedMap: Map<String, Long>,
    nowEpochSec: Long,
    cooldownSec: Long = DEFAULT_ALERT_COOLDOWN_SEC
): List<RadarScanItem> {
    return triggeredAlerts.filter { item ->
        if (item.alertType == RadarAlertType.NONE) return@filter false
        val key = buildAlertCooldownKey(item.symbol, item.alertType)
        val lastSent = lastNotifiedMap[key]
        lastSent == null || (nowEpochSec - lastSent) >= cooldownSec
    }
}

internal fun buildTradeNotificationContent(item: RadarScanItem): Pair<String, String> {
    val nameLabel = if (item.displayName != item.symbol) "${item.displayName} (${item.symbol})" else item.symbol
    val priceText = formatPortfolioUnitPrice(item.currentPrice, item.isTwMarket)
    val sourceBadge = when {
        item.isHolding -> "持股"
        item.isInWatchlist -> "名片"
        else -> "熱門推薦"
    }
    val title = "[$sourceBadge・${item.alertType.shortLabel}] $nameLabel $priceText"
    val body = "${item.alertHeadline}。${item.alertReason}"
    return Pair(title, body)
}
