package com.tendchen.stockpricepred

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

internal const val AI_DIAGNOSIS_MAX_NEWS_COUNT = 3
internal const val AI_DIAGNOSIS_NEWS_COUNT_MIN = 0
internal const val AI_DIAGNOSIS_NEWS_COUNT_MAX = 30
internal const val AI_DIAGNOSIS_MAX_ANALYST_ARTICLES = 2
internal const val GEMINI_API_KEY_SIGNUP_URL = "https://aistudio.google.com/apikey"

internal fun sanitizeAiDiagnosisNewsCount(count: Int): Int =
    count.coerceIn(AI_DIAGNOSIS_NEWS_COUNT_MIN, AI_DIAGNOSIS_NEWS_COUNT_MAX)

internal fun extractGeminiApiKeyFromClipboard(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val googleKeyMatch = Regex("""AIza[0-9A-Za-z\-_]{20,}""").find(trimmed)
    if (googleKeyMatch != null) return googleKeyMatch.value
    if (trimmed.length >= 20 && trimmed.none { it.isWhitespace() }) {
        return trimmed
    }
    return null
}

enum class GeminiModelOption(
    val modelId: String,
    val label: String,
    val desc: String
) {
    AUTO("auto", "自動選擇最佳可用模型（推薦）", "自動偵測你 API Key 目前支援的最新快速模型"),
    HYDROGEN_4("gemini-4-hydrogen", "Gemini 4 Hydrogen", "最新世代日常主力（免費／付費皆支援）"),
    FLASH_38("gemini-3.8-flash", "Gemini 3.8 Flash", "最新 Flash 穩定版，速度快且中文財經分析佳"),
    FLASH_LITE_35("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "極速回應、最節省免費 Token 額度"),
    PRO_31("gemini-3.1-pro-preview", "Gemini 3.1 Pro", "深度多因子推理（回應較慢）");

    companion object {
        fun fromModelId(id: String): GeminiModelOption =
            entries.firstOrNull { it.modelId.equals(id.trim(), ignoreCase = true) } ?: AUTO
    }
}

internal fun normalizeGeminiModelId(raw: String): String {
    val clean = raw.trim().removePrefix("models/")
    if (clean.isEmpty() || clean.equals("auto", ignoreCase = true)) return GeminiModelOption.AUTO.modelId
    // Migrate retired legacy 2.5 defaults to AUTO
    if (clean.equals("gemini-2.5-flash", ignoreCase = true) ||
        clean.equals("gemini-2.5-pro", ignoreCase = true)
    ) {
        return GeminiModelOption.AUTO.modelId
    }
    return if (clean.startsWith("gemini-", ignoreCase = true)) clean else GeminiModelOption.AUTO.modelId
}

data class AiDiagnosisResult(
    val symbol: String,
    val modelUsed: String = GeminiModelOption.AUTO.modelId,
    val statusMessage: String = "",
    val generatedAt: String = "",
    val sourceMode: String = "",
    val verdict: String = "",
    val confidence: String = "",
    val newsSentiment: String = "",
    val summary: String = "",
    val newsAnalysis: String = "",
    val buyPlan: String = "",
    val sellPlan: String = "",
    val holdingAdvice: String = "",
    val catalysts: List<String> = emptyList(),
    val risks: List<String> = emptyList(),
    val rawFallbackText: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val needsApiKeyConfig: Boolean = false
) {
    val hasContent: Boolean
        get() = summary.isNotBlank() || !rawFallbackText.isNullOrBlank()
}

private val aiDiagnosisJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

internal fun buildAiDiagnosisPrompt(
    symbol: String,
    displayName: String,
    isTwMarket: Boolean,
    quote: StockQuote?,
    signalReport: TradeSignalReport?,
    technicalData: TechnicalData?,
    fundamentalData: FundamentalData?,
    afterHoursData: AfterHoursData?,
    analystData: AnalystInsightsData?,
    newsData: StockNewsData?,
    holdingPosition: StockPositionSummary?,
    maxNewsCount: Int = AI_DIAGNOSIS_MAX_NEWS_COUNT,
    positionRiskProfile: PositionRiskProfile = PositionRiskProfile.BALANCED
): String {
    val marketLabel = if (isTwMarket) "台股" else "美股"
    val isIndex = isMarketIndexSymbol(symbol)
    val subjectLabel = if (isIndex) "大盤指數" else "個股"
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }
    val sb = StringBuilder()

    sb.appendLine("你是一位專業、客觀且重視風險控管的股票分析師。請使用繁體中文（台灣股市習慣用語），根據以下真實即時數據、技術指標、基本面、籌碼／分析師觀點、近期新聞與使用者部位狀態，提供具體且可執行的${subjectLabel}深度診斷。")
    sb.appendLine("嚴格規則：")
    sb.appendLine("1. 只能引用以下提供的數據與新聞，絕不捏造未提供的價格、財報數字或新聞事件。")
    sb.appendLine("2. 請直接輸出完整合法的純 JSON（不要加上 markdown 程式碼區塊或額外解說），所有欄位皆須為繁體中文，每個文字欄位精簡扼要（2~3 句內）、具價位紀律。")
    sb.appendLine()
    sb.appendLine("【標的與即時行情】")
    sb.appendLine("- 市場：$marketLabel")
    sb.appendLine("- 代號／名稱：$symbol / $displayName")
    if (quote != null && quote.currentPrice > 0.0) {
        val sign = if (quote.change >= 0.0) "+" else ""
        sb.appendLine("- 現價：${fmt(quote.currentPrice)}（漲跌 $sign${formatPriceText(quote.change)} / $sign${formatOneDecimal(quote.percentChange)}%）")
        if (quote.dayHigh != null && quote.dayLow != null) {
            sb.appendLine("- 今日區間：高 ${fmt(quote.dayHigh)} / 低 ${fmt(quote.dayLow)}")
        }
        if (!isTwMarket && quote.afterHoursPrice != null && !quote.afterHoursLabel.isNullOrBlank()) {
            val extSign = if ((quote.afterHoursPercentChange ?: 0.0) >= 0.0) "+" else ""
            sb.appendLine("- ${quote.afterHoursLabel}：${fmt(quote.afterHoursPrice)}（$extSign${formatOneDecimal(quote.afterHoursPercentChange ?: 0.0)}%）")
        }
        if (quote.hasBacktestData && quote.backtestSampleCount > 0) {
            val retSign = if (quote.backtestReturn >= 0f) "+" else ""
            sb.appendLine("- 歷史回測：勝率 ${quote.backtestProbability.roundToInt()}%、期望報酬 $retSign${formatOneDecimal(quote.backtestReturn.toDouble())}%（樣本 ${quote.backtestSampleCount} 筆，信心 ${quote.backtestConfidence.name}）")
        }
    }

    if (signalReport != null) {
        val plan = signalReport.pricePlan
        sb.appendLine()
        sb.appendLine("【量化買賣點與風報比引擎（${signalReport.horizon.label}）】")
        sb.appendLine("- 綜合評分：${signalReport.compositeScore}/100（${signalReport.stance.label}）")
        sb.appendLine("- 買進觀察區：${fmt(plan.buyZoneLow)} ~ ${fmt(plan.buyZoneHigh)}（目前${if (plan.inBuyZone) "已在區內" else "尚未進入"}）")
        sb.appendLine("- 防守／停損價：${fmt(plan.stopLoss)}（下檔風險 -${formatOneDecimal(plan.downsideRiskPct)}%）")
        sb.appendLine("- 賣出／停利目標：目標1 ${fmt(plan.target1)} (+${formatOneDecimal(plan.upsidePct)}%)、目標2 ${fmt(plan.target2)} (+${formatOneDecimal(plan.target2UpsidePct)}%)")
        plan.currentRiskReward?.let { rr ->
            val pb = plan.pullbackRiskReward?.let { "；若等拉回買區風報比 ${formatOneDecimal(it)}x" }.orEmpty()
            sb.appendLine("- 現價風報比：${formatOneDecimal(rr)}x$pb")
        }
        signalReport.dowWaveAnalysis?.let { dw ->
            sb.appendLine("- 道氏理論推斷：${dw.dow.trendLabel}（${dw.dow.structureLabel}，${dw.dow.volumeConfirmation}）" +
                (dw.dow.keyDefensePrice?.let { "，關鍵防守 ${fmt(it)}" }.orEmpty()) +
                (dw.dow.keyBreakoutPrice?.let { "，突破確認 ${fmt(it)}" }.orEmpty()))
            val fibNote = when {
                dw.wave.fibRefLabel != null && dw.wave.fibRefPrice != null && dw.wave.fibRefPriceHigh != null ->
                    "，${dw.wave.fibRefLabel} ${fmt(dw.wave.fibRefPrice)}~${fmt(dw.wave.fibRefPriceHigh)}"
                dw.wave.fibRefLabel != null && dw.wave.fibRefPrice != null ->
                    "，${dw.wave.fibRefLabel} ${fmt(dw.wave.fibRefPrice)}"
                else -> ""
            }
            val invNote = dw.wave.invalidationPrice?.let { "，失效位 ${fmt(it)}" }.orEmpty()
            sb.appendLine("- 波浪理論推估（信心${dw.wave.confidenceLabel}）：${dw.wave.stageLabel}$fibNote$invNote；${dw.wave.summary}")
        }
        signalReport.factors.filter { it.isAvailable }.forEach { f ->
            sb.appendLine("  * ${f.name} (${f.score}/100)：${f.summary}")
        }
    }

    val techPoints = technicalData?.points.orEmpty()
    if (techPoints.isNotEmpty()) {
        val last = techPoints.last()
        val recent20 = techPoints.takeLast(20)
        val high20 = recent20.maxOf { it.high }
        val low20 = recent20.minOf { it.low }
        sb.appendLine()
        sb.appendLine("【技術面指標】")
        sb.appendLine(
            "- 最新收盤(${last.date})：${fmt(last.close)}" +
                (last.ma5?.let { "、5MA=${fmt(it)}" }.orEmpty()) +
                (last.ma20?.let { "、20MA=${fmt(it)}" }.orEmpty())
        )
        sb.appendLine(
            "- 指標：" +
                (last.rsi14?.let { "RSI14=${formatOneDecimal(it)}" } ?: "RSI14=N/A") +
                (if (last.k9 != null && last.d9 != null) "、K9=${formatOneDecimal(last.k9)} / D9=${formatOneDecimal(last.d9)}" else "") +
                "；近20日區間 ${fmt(low20)} ~ ${fmt(high20)}"
        )
    }

    if (fundamentalData != null && !fundamentalData.isLoading) {
        val fundLines = mutableListOf<String>()
        val revs = fundamentalData.monthlyRevenues
        if (revs.isNotEmpty()) {
            val latest = revs.last()
            val prevYear = revs.firstOrNull { it.year == latest.year - 1 && it.month == latest.month }
            val yoyText = if (prevYear != null && prevYear.revenue > 0.0) {
                val yoy = ((latest.revenue - prevYear.revenue) / prevYear.revenue) * 100.0
                val sign = if (yoy >= 0.0) "+" else ""
                "（年增 $sign${formatOneDecimal(yoy)}%）"
            } else ""
            fundLines += "最新月營收(${latest.year}/${latest.month})：${formatRevenueValue(latest.revenue, fundamentalData.currency)}$yoyText"
        }
        val latestMargin = fundamentalData.grossMargins.lastOrNull()
        if (latestMargin != null) {
            fundLines += "最新毛利率(${latestMargin.label})：${formatOneDecimal(latestMargin.value)}%"
        }
        val recentEps = fundamentalData.epsSeries.takeLast(4)
        if (recentEps.isNotEmpty()) {
            fundLines += "近${recentEps.size}季 EPS：" + recentEps.joinToString("、") { "${it.label}=${formatOneDecimal(it.value)}" }
        }
        val recentDivs = fundamentalData.annualDividends.takeLast(3)
        if (recentDivs.isNotEmpty()) {
            fundLines += "近${recentDivs.size}年股利：" + recentDivs.joinToString("、") { "${it.year}年 ${formatOneDecimal(it.totalDividend)}" }
        }
        if (fundLines.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("【基本面快照】")
            fundLines.forEach { sb.appendLine("- $it") }
        }
    }

    if (isTwMarket && afterHoursData != null && !afterHoursData.isLoading) {
        val chipLines = mutableListOf<String>()
        val recentInst = afterHoursData.institutionalDays.take(5)
        if (recentInst.isNotEmpty()) {
            val foreign5 = recentInst.sumOf { it.foreignNetLots }
            val trust5 = recentInst.sumOf { it.trustNetLots }
            val total5 = recentInst.sumOf { it.totalNetLots }
            chipLines += "近${recentInst.size}日法人合計：${formatSignedLots(total5)}張（外資 ${formatSignedLots(foreign5)}、投信 ${formatSignedLots(trust5)}）"
        }
        if (afterHoursData.mainForceDays.isNotEmpty()) {
            chipLines += "近20日主力累計：${formatSignedLots(afterHoursData.mainForce20DaySum)}張"
        }
        val latestMargin = afterHoursData.marginShortDays.firstOrNull()
        if (latestMargin != null) {
            val recentMargin5 = afterHoursData.marginShortDays.take(5)
            val marginSum5 = recentMargin5.sumOf { it.marginChangeLots }
            val shortSum5 = recentMargin5.sumOf { it.shortChangeLots }
            val ratioPart = latestMargin.shortMarginRatioPercent?.let { "，券資比 ${formatOneDecimal(it)}%" }.orEmpty()
            chipLines += "資券(${latestMargin.displayDate})：融資餘額 ${formatWithCommas(latestMargin.marginBalanceLots)}張(單日 ${formatSignedLots(latestMargin.marginChangeLots)} / 近${recentMargin5.size}日 ${formatSignedLots(marginSum5)})、融券餘額 ${formatWithCommas(latestMargin.shortBalanceLots)}張(單日 ${formatSignedLots(latestMargin.shortChangeLots)} / 近${recentMargin5.size}日 ${formatSignedLots(shortSum5)})$ratioPart"
        }
        val latestDayTrade = afterHoursData.dayTradeDays.firstOrNull()
        if (latestDayTrade != null) {
            val techVolByDate = technicalData?.points.orEmpty().associate { it.date to it.volume }
            val resolvedRatio = latestDayTrade.dayTradeRatioPercent ?: techVolByDate[latestDayTrade.date]
                ?.takeIf { it > 0.0 }
                ?.let { ((latestDayTrade.dayTradeLots.toDouble() / it) * 100.0).coerceIn(0.0, 100.0) }
            val ratios5 = afterHoursData.dayTradeDays.take(5).mapNotNull { rec ->
                rec.dayTradeRatioPercent ?: techVolByDate[rec.date]
                    ?.takeIf { it > 0.0 }
                    ?.let { ((rec.dayTradeLots.toDouble() / it) * 100.0).coerceIn(0.0, 100.0) }
            }
            val ratioPart = resolvedRatio?.let { "${formatOneDecimal(it)}%" } ?: "${latestDayTrade.dayTradeLots}張"
            val avg5Part = ratios5.takeIf { it.isNotEmpty() }?.let { "（近${it.size}日均 ${formatOneDecimal(it.average())}%）" }.orEmpty()
            val suspPart = if (latestDayTrade.shortSellSuspended) "；官方暫停先賣後買當沖" else ""
            chipLines += "官方當沖比(${latestDayTrade.displayDate})：$ratioPart$avg5Part$suspPart"
        }
        afterHoursData.overnightFlipperSummary?.let { flipper ->
            if (flipper.flipperBuyers.isNotEmpty()) {
                chipLines += "隔日沖分點統計(${flipper.riskLevel.label})：${flipper.summary}"
            }
        }
        val events = afterHoursData.calendarEvents.take(3)
        if (events.isNotEmpty()) {
            chipLines += "近期重要事件：" + events.joinToString("；") { "${it.date} ${it.category.label} ${it.title}".trim() }
        }
        if (chipLines.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("【台股盤後籌碼與事件】")
            chipLines.forEach { sb.appendLine("- $it") }
        }
    }

    if (!isTwMarket && analystData != null && !analystData.isLoading && analystData.hasAnyData) {
        sb.appendLine()
        sb.appendLine("【華爾街分析師共識】")
        analystData.targetSummary?.let { ts ->
            val parts = buildList {
                ts.targetLow?.let { add("低 ${fmt(it)}") }
                ts.targetMean?.let { add("均 ${fmt(it)}") }
                ts.targetHigh?.let { add("高 ${fmt(it)}") }
                ts.numberOfAnalysts?.let { add("${it}位分析師") }
                if (ts.recommendationKey.isNotBlank()) add("共識 ${ts.recommendationKey}")
            }
            if (parts.isNotEmpty()) sb.appendLine("- 目標價與評等：${parts.joinToString(" / ")}")
        }
        val recentRatings = analystData.recentRatings.take(3)
        if (recentRatings.isNotEmpty()) {
            sb.appendLine("- 近期評等動態：")
            recentRatings.forEach { r ->
                val targetNote = r.currentPriceTarget?.let { " 目標價 ${fmt(it)}" }.orEmpty()
                sb.appendLine("  * ${r.date} ${r.firm}：${r.action} ${r.toGrade}$targetNote".trim())
            }
        }
    }

    val analystArticles = newsData?.analystArticles.orEmpty().take(AI_DIAGNOSIS_MAX_ANALYST_ARTICLES)
    if (analystArticles.isNotEmpty()) {
        sb.appendLine()
        sb.appendLine("【大盤分析師／研究觀點（最新 ${analystArticles.size} 則）】")
        analystArticles.forEachIndexed { idx, item ->
            val meta = listOf(item.publishedAt, item.source).filter { it.isNotBlank() }.joinToString(" / ")
            val shortSummary = item.summary.trim().take(80)
            sb.appendLine("${idx + 1}. [$meta] ${item.title}")
            if (shortSummary.isNotBlank() && shortSummary != item.title) {
                sb.appendLine("   摘要：$shortSummary")
            }
        }
    }

    val safeNewsLimit = sanitizeAiDiagnosisNewsCount(maxNewsCount)
    val newsItems = if (safeNewsLimit > 0) newsData?.items.orEmpty().take(safeNewsLimit) else emptyList()
    sb.appendLine()
    if (safeNewsLimit == 0) {
        sb.appendLine("【近期相關新聞（設定不帶入）】")
        sb.appendLine("- 使用者設定本次分析不帶入新聞。")
    } else {
        sb.appendLine("【近期相關新聞（最新 ${newsItems.size} 則）】")
        if (newsItems.isEmpty()) {
            sb.appendLine("- 目前無抓取到最新相關新聞。")
        } else {
            newsItems.forEachIndexed { idx, item ->
                val meta = listOf(item.publishedAt, item.source).filter { it.isNotBlank() }.joinToString(" / ")
                val shortSummary = item.summary.trim().take(80)
                sb.appendLine("${idx + 1}. [$meta] ${item.title}")
                if (shortSummary.isNotBlank() && shortSummary != item.title) {
                    sb.appendLine("   摘要：$shortSummary")
                }
            }
        }
    }

    sb.appendLine()
    sb.appendLine("【使用者個人持股狀態】")
    if (holdingPosition != null && holdingPosition.isOpen) {
        sb.appendLine("- 狀態：持有中")
        sb.appendLine("- 持股數量：${formatPortfolioShares(holdingPosition.holdingShares)} 股")
        sb.appendLine("- 平均成本：${fmt(holdingPosition.averageCost)}")
        sb.appendLine("- 未實現損益：${formatPortfolioCurrency(holdingPosition.unrealizedPnl, isTwMarket, signed = true)}（${formatPortfolioSignedPercent(holdingPosition.unrealizedReturnPct)}）")
        sb.appendLine("- 投資組合佔比：${formatOneDecimal(holdingPosition.weightPct)}%")
    } else {
        sb.appendLine("- 狀態：目前空手（無持有部位）")
    }

    if (signalReport != null && !isMarketIndexSymbol(symbol)) {
        val posPlan = computePositionActionPlan(
            report = signalReport,
            isTwMarket = isTwMarket,
            holdingPosition = holdingPosition,
            profile = positionRiskProfile
        )
        sb.appendLine()
        sb.appendLine("【系統持股操盤劇本（${posPlan.profile.label}風格，價位 × 股數試算）】")
        sb.appendLine("- 主指令：${posPlan.summaryOneLiner}")
        posPlan.steps.forEachIndexed { idx, step ->
            val pnlPart = step.projectedPnl?.let { "，預估損益 ${formatPortfolioCurrency(it, isTwMarket, signed = true)}" }.orEmpty()
            val avgPart = step.newAverageCost?.let { "，攤後新均價 ${fmt(it)}" }.orEmpty()
            sb.appendLine("  ${idx + 1}. [${step.kind.badge}] ${step.title}（條件：${step.triggerLabel}$pnlPart$avgPart）")
        }
    }

    sb.appendLine()
    sb.appendLine("請嚴格依以下 JSON Schema 輸出（不要加任何 markdown 圍欄）：")
    sb.appendLine(
        """
        {
          "verdict": "從「偏多佈局 / 逢低分批 / 區間觀望 / 逢高減碼 / 高檔警戒」中擇一",
          "confidence": "高 / 中 / 低",
          "newsSentiment": "利多 / 中性偏多 / 中性 / 中性偏空 / 利空",
          "summary": "2~3句核心總結：點出目前位階、多空主軸與最關鍵觀察點",
          "newsAnalysis": "2~3句解讀近期新聞與基本面／籌碼的實質影響與市場定價狀態",
          "buyPlan": "具體買進策略：給出分批區間、進場確認條件與不追高原則",
          "sellPlan": "具體賣出與風險控管：給出第一／第二停利目標與明確停損紀律",
          "holdingAdvice": "針對使用者目前持股成本、損益與權重（或空手狀態）的專屬操作建議",
          "catalysts": ["正向催化劑1（簡短一句）", "正向催化劑2（簡短一句）"],
          "risks": ["主要風險點1（簡短一句）", "主要風險點2（簡短一句）"]
        }
        """.trimIndent()
    )

    return sb.toString()
}

internal fun buildGeminiGenerateContentBody(
    prompt: String,
    modelId: String = "",
    includeThinkingConfig: Boolean = true
): String {
    val cleanModel = modelId.trim().removePrefix("models/").lowercase()
    val payload = buildJsonObject {
        put("contents", buildJsonArray {
            add(buildJsonObject {
                put("role", "user")
                put("parts", buildJsonArray {
                    add(buildJsonObject {
                        put("text", prompt)
                    })
                })
            })
        })
        put("generationConfig", buildJsonObject {
            put("temperature", 0.35)
            // Constrain thinking budget/level so Flash/Hydrogen models don't spend 40-90s reasoning
            // internally before returning a short structured JSON diagnosis.
            put("maxOutputTokens", if (includeThinkingConfig) 3072 else 4096)
            put("responseMimeType", "application/json")
            if (includeThinkingConfig && cleanModel.isNotEmpty()) {
                when {
                    cleanModel.startsWith("gemini-3") || cleanModel.startsWith("gemini-4") -> {
                        put("thinkingConfig", buildJsonObject {
                            put("thinkingLevel", "low")
                            put("includeThoughts", false)
                        })
                    }
                    cleanModel.startsWith("gemini-2.5") -> {
                        val budget = if ("pro" in cleanModel) 512 else 0
                        put("thinkingConfig", buildJsonObject {
                            put("thinkingBudget", budget)
                            put("includeThoughts", false)
                        })
                    }
                }
            }
        })
    }
    return payload.toString()
}

internal fun isGeminiThinkingConfigError(rawResponse: String): Boolean {
    val root = try {
        aiDiagnosisJson.parseToJsonElement(rawResponse.trim()).jsonObject
    } catch (_: Throwable) {
        return false
    }
    val err = root["error"] as? JsonObject ?: return false
    val code = err["code"]?.jsonPrimitive?.intOrNull
    val msg = err["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
    return code == 400 && (
        msg.contains("thinkingConfig", ignoreCase = true) ||
            msg.contains("thinkingLevel", ignoreCase = true) ||
            msg.contains("thinkingBudget", ignoreCase = true) ||
            msg.contains("thinking", ignoreCase = true)
        )
}

internal fun buildWorkerAiProxyBody(prompt: String, modelId: String): String {
    val payload = buildJsonObject {
        put("model", modelId)
        put("prompt", prompt)
    }
    return payload.toString()
}

internal fun extractGeminiErrorCode(rawResponse: String): Int? {
    val root = try {
        aiDiagnosisJson.parseToJsonElement(rawResponse.trim()).jsonObject
    } catch (_: Throwable) {
        return null
    }
    val err = root["error"] as? JsonObject ?: return null
    val code = err["code"]?.jsonPrimitive?.intOrNull
    if (code != null) return code
    val status = err["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
    return when (status.uppercase()) {
        "NOT_FOUND" -> 404
        "RESOURCE_EXHAUSTED" -> 429
        "UNAVAILABLE" -> 503
        "INTERNAL" -> 500
        else -> null
    }
}

internal fun isGeminiModelNotFoundError(rawResponse: String): Boolean {
    val root = try {
        aiDiagnosisJson.parseToJsonElement(rawResponse.trim()).jsonObject
    } catch (_: Throwable) {
        return false
    }
    val err = root["error"] as? JsonObject ?: return false
    val code = err["code"]?.jsonPrimitive?.intOrNull
    val status = err["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
    val msg = err["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
    return code == 404 ||
        status.equals("NOT_FOUND", ignoreCase = true) ||
        msg.contains("is not found", ignoreCase = true) ||
        msg.contains("not supported for generateContent", ignoreCase = true)
}

internal fun parseAvailableGeminiTextModels(rawModelsJson: String): List<String> {
    val root = try {
        aiDiagnosisJson.parseToJsonElement(rawModelsJson.trim()).jsonObject
    } catch (_: Throwable) {
        return emptyList()
    }
    val modelsArr = root["models"] as? JsonArray ?: return emptyList()
    val excludedSubstrings = listOf(
        "tts", "image", "live", "embedding", "imagen", "veo", "aqa",
        "nano-banana", "robotics", "computer-use", "audio", "vision", "learnlm"
    )
    return modelsArr.mapNotNull { elem ->
        val obj = elem as? JsonObject ?: return@mapNotNull null
        val rawName = obj["name"]?.jsonPrimitive?.contentOrNull?.trim() ?: return@mapNotNull null
        val id = rawName.removePrefix("models/")
        if (!id.startsWith("gemini-", ignoreCase = true)) return@mapNotNull null
        val lower = id.lowercase()
        if (excludedSubstrings.any { it in lower }) return@mapNotNull null
        val methods = (obj["supportedGenerationMethods"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            .orEmpty()
        if (methods.isNotEmpty() && methods.none { it.equals("generateContent", ignoreCase = true) }) {
            return@mapNotNull null
        }
        id
    }.distinct()
}

internal fun rankAvailableGeminiModels(
    availableModels: List<String>,
    excludeModels: Set<String> = emptySet()
): List<String> {
    val excludeLower = excludeModels.map { it.trim().lowercase() }.toSet()
    val candidates = availableModels.filterNot { it.trim().lowercase() in excludeLower }
    if (candidates.isEmpty()) return emptyList()

    val preferredOrder = listOf(
        "gemini-4-hydrogen",
        "gemini-3.8-flash",
        "gemini-3.6-flash",
        "gemini-3.5-flash-lite",
        "gemini-3-flash-preview",
        "gemini-3.1-flash-lite",
        "gemini-2.5-flash-lite",
        "gemini-2.5-flash",
        "gemini-2.0-flash",
        "gemini-2.0-flash-lite",
        "gemini-flash-latest",
        "gemini-3.1-pro-preview"
    )
    val ranked = mutableListOf<String>()
    val remaining = candidates.toMutableList()
    for (pref in preferredOrder) {
        val found = remaining.firstOrNull { it.equals(pref, ignoreCase = true) }
        if (found != null) {
            ranked += found
            remaining.remove(found)
        }
    }
    // Prefer flash / hydrogen general models before pro / experimental models
    val flashRest = remaining.filter {
        val l = it.lowercase()
        ("hydrogen" in l || "flash" in l) && "exp" !in l
    }
    ranked += flashRest
    remaining.removeAll(flashRest.toSet())
    ranked += remaining
    return ranked
}

internal fun pickBestAvailableGeminiModel(
    availableModels: List<String>,
    excludeModel: String? = null
): String? {
    val excluded = if (excludeModel != null) setOf(excludeModel) else emptySet()
    return rankAvailableGeminiModels(availableModels, excluded).firstOrNull()
}

internal fun parseGeminiDiagnosisResponse(
    rawResponse: String,
    symbol: String,
    modelUsed: String,
    generatedAt: String,
    sourceMode: String
): AiDiagnosisResult {
    val trimmed = rawResponse.trim()
    if (trimmed.isEmpty()) {
        return AiDiagnosisResult(
            symbol = symbol,
            modelUsed = modelUsed,
            generatedAt = generatedAt,
            sourceMode = sourceMode,
            errorMessage = "Gemini 回傳空白內容，請稍後再試。"
        )
    }

    val root = try {
        aiDiagnosisJson.parseToJsonElement(trimmed).jsonObject
    } catch (_: Throwable) {
        return AiDiagnosisResult(
            symbol = symbol,
            modelUsed = modelUsed,
            generatedAt = generatedAt,
            sourceMode = sourceMode,
            errorMessage = "無法解析 AI 回應：${trimmed.take(140)}"
        )
    }

    // 1. Check Worker or Gemini API error payload
    val errorElem = root["error"]
    if (errorElem != null) {
        val workerCode = root["code"]?.jsonPrimitive?.contentOrNull
        if (errorElem is JsonPrimitive) {
            val msg = errorElem.contentOrNull.orEmpty()
            return AiDiagnosisResult(
                symbol = symbol,
                modelUsed = modelUsed,
                generatedAt = generatedAt,
                sourceMode = sourceMode,
                errorMessage = msg.ifBlank { "AI 服務回傳錯誤" },
                needsApiKeyConfig = workerCode == "NO_API_KEY"
            )
        }
        if (errorElem is JsonObject) {
            val code = errorElem["code"]?.jsonPrimitive?.intOrNull
            val status = errorElem["status"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val detail = errorElem["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val friendly = when {
                code == 400 && detail.contains("API key", ignoreCase = true) ->
                    "Gemini API Key 無效，請確認是否複製完整（$detail）"
                code == 401 || code == 403 ->
                    "Gemini API Key 權限不足或無效，請重新檢查設定。"
                code == 429 || status == "RESOURCE_EXHAUSTED" ->
                    "模型 $modelUsed 免費額度／速率已達上限（429），請稍候 1 分鐘再試，或改用「自動選擇」／Flash-Lite 模型。"
                code == 503 || status == "UNAVAILABLE" ->
                    "模型 $modelUsed 目前尖峰過載忙碌（503），屬 Google 端暫時擁塞，請稍後重試或於設定切換其他可用模型。"
                code == 404 ->
                    "找不到模型 $modelUsed，請於設定按「偵測可用模型」或改選「自動選擇」。"
                else ->
                    "Gemini API 錯誤${code?.let { " ($it)" }.orEmpty()}：${detail.ifBlank { status }}"
            }
            return AiDiagnosisResult(
                symbol = symbol,
                modelUsed = modelUsed,
                generatedAt = generatedAt,
                sourceMode = sourceMode,
                errorMessage = friendly,
                needsApiKeyConfig = (code == 400 && detail.contains("API key", ignoreCase = true)) || code == 401 || code == 403
            )
        }
    }

    // 2. Extract generated text from Gemini candidates[0].content.parts
    val textContent = extractGeminiCandidateText(root)
    if (textContent.isNullOrBlank()) {
        val blockReason = root["promptFeedback"]?.jsonObject
            ?.get("blockReason")?.jsonPrimitive?.contentOrNull
        return AiDiagnosisResult(
            symbol = symbol,
            modelUsed = modelUsed,
            generatedAt = generatedAt,
            sourceMode = sourceMode,
            errorMessage = if (!blockReason.isNullOrBlank()) {
                "AI 回應被安全機制略過（$blockReason），請稍後再試。"
            } else {
                "Gemini 未回傳分析文字，請稍後再試。"
            }
        )
    }

    // 3. Parse structured JSON from model text (stripping optional code fences)
    val finishReason = extractGeminiFinishReason(root)
    val cleanedJson = stripMarkdownJsonFence(textContent)
    val parsedObj = try {
        aiDiagnosisJson.parseToJsonElement(cleanedJson).jsonObject
    } catch (_: Throwable) {
        // Attempt to extract the first {...} block if model added wrapper prose
        val firstBrace = cleanedJson.indexOf('{')
        val lastBrace = cleanedJson.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            try {
                aiDiagnosisJson.parseToJsonElement(cleanedJson.substring(firstBrace, lastBrace + 1)).jsonObject
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    if (parsedObj == null) {
        // Salvage structured fields if response was truncated (e.g., MAX_TOKENS)
        val salvaged = salvageTruncatedDiagnosisJson(
            rawJsonText = cleanedJson,
            symbol = symbol,
            modelUsed = modelUsed,
            generatedAt = generatedAt,
            sourceMode = sourceMode,
            wasTruncated = finishReason.equals("MAX_TOKENS", ignoreCase = true)
        )
        if (salvaged != null) return salvaged

        val fallbackNote = if (finishReason.equals("MAX_TOKENS", ignoreCase = true)) {
            "\n\n（註：本次回應長度達上限而被截斷，請點擊右上角重新整理再試一次。）"
        } else {
            ""
        }
        return AiDiagnosisResult(
            symbol = symbol,
            modelUsed = modelUsed,
            generatedAt = generatedAt,
            sourceMode = sourceMode,
            verdict = "AI 綜合分析",
            rawFallbackText = textContent.trim() + fallbackNote
        )
    }

    fun str(key: String): String = parsedObj[key]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    fun strList(key: String): List<String> {
        val arr = parsedObj[key] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { it.jsonPrimitive.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } }
    }

    val summary = str("summary")
    return AiDiagnosisResult(
        symbol = symbol,
        modelUsed = modelUsed,
        generatedAt = generatedAt,
        sourceMode = sourceMode,
        verdict = str("verdict").ifBlank { "AI 綜合分析" },
        confidence = str("confidence").ifBlank { "中" },
        newsSentiment = str("newsSentiment").ifBlank { "中性" },
        summary = summary,
        newsAnalysis = str("newsAnalysis"),
        buyPlan = str("buyPlan"),
        sellPlan = str("sellPlan"),
        holdingAdvice = str("holdingAdvice"),
        catalysts = strList("catalysts"),
        risks = strList("risks"),
        rawFallbackText = if (summary.isBlank()) textContent.trim() else null
    )
}

private fun extractGeminiFinishReason(root: JsonObject): String? {
    val candidates = root["candidates"]?.jsonArray
        ?: root["data"]?.jsonObject?.get("candidates")?.jsonArray
        ?: return null
    val first = candidates.firstOrNull()?.jsonObject ?: return null
    return first["finishReason"]?.jsonPrimitive?.contentOrNull
}

private fun salvageTruncatedDiagnosisJson(
    rawJsonText: String,
    symbol: String,
    modelUsed: String,
    generatedAt: String,
    sourceMode: String,
    wasTruncated: Boolean
): AiDiagnosisResult? {
    fun unescapeJsonString(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    else -> sb.append(next)
                }
                i += 2
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString().trim()
    }

    fun extractField(key: String): String {
        val regex = Regex(""""$key"\s*:\s*"((?:[^"\\]|\\.)*)(?:"|$)""")
        val match = regex.find(rawJsonText) ?: return ""
        return unescapeJsonString(match.groupValues[1])
    }

    fun extractStringList(key: String): List<String> {
        val startRegex = Regex(""""$key"\s*:\s*\[""")
        val startMatch = startRegex.find(rawJsonText) ?: return emptyList()
        val afterBracket = rawJsonText.substring(startMatch.range.last + 1)
        val endIdx = afterBracket.indexOf(']')
        val slice = if (endIdx >= 0) afterBracket.substring(0, endIdx) else afterBracket
        val itemRegex = Regex(""""((?:[^"\\]|\\.)*)"(?=\s*(?:,|$))""")
        return itemRegex.findAll(slice)
            .map { unescapeJsonString(it.groupValues[1]) }
            .filter { it.isNotBlank() }
            .toList()
    }

    val verdict = extractField("verdict")
    val confidence = extractField("confidence")
    val newsSentiment = extractField("newsSentiment")
    val summary = extractField("summary")
    val newsAnalysis = extractField("newsAnalysis")
    val buyPlan = extractField("buyPlan")
    val sellPlan = extractField("sellPlan")
    val holdingAdvice = extractField("holdingAdvice")
    val catalysts = extractStringList("catalysts")
    val risks = extractStringList("risks")

    val hasAnyContent = summary.isNotBlank() ||
        newsAnalysis.isNotBlank() ||
        buyPlan.isNotBlank() ||
        sellPlan.isNotBlank() ||
        holdingAdvice.isNotBlank()
    if (!hasAnyContent) return null

    val truncatedSuffix = if (wasTruncated) "…（回應過長已截斷，建議點右上角重新整理再試）" else ""
    val finalSummary = if (summary.isNotBlank() && newsAnalysis.isBlank() && buyPlan.isBlank() && truncatedSuffix.isNotEmpty()) {
        summary + truncatedSuffix
    } else {
        summary
    }

    return AiDiagnosisResult(
        symbol = symbol,
        modelUsed = modelUsed,
        generatedAt = generatedAt,
        sourceMode = sourceMode,
        verdict = verdict.ifBlank { "AI 綜合分析" },
        confidence = confidence.ifBlank { "中" },
        newsSentiment = newsSentiment.ifBlank { "中性" },
        summary = finalSummary,
        newsAnalysis = newsAnalysis,
        buyPlan = buyPlan,
        sellPlan = sellPlan,
        holdingAdvice = holdingAdvice,
        catalysts = catalysts,
        risks = risks
    )
}

private fun extractGeminiCandidateText(root: JsonObject): String? {
    // Support both direct Gemini response and Worker wrapper { data: ... }
    val candidates = root["candidates"]?.jsonArray
        ?: root["data"]?.jsonObject?.get("candidates")?.jsonArray
        ?: return null
    val first = candidates.firstOrNull()?.jsonObject ?: return null
    val parts = first["content"]?.jsonObject?.get("parts")?.jsonArray ?: return null
    // Skip Gemini internal thinking parts (`thought: true`) if present
    val visibleTexts = parts.mapNotNull { partElem ->
        val obj = partElem.jsonObject
        val isThought = obj["thought"]?.jsonPrimitive?.booleanOrNull == true
        if (isThought) null else obj["text"]?.jsonPrimitive?.contentOrNull
    }
    return visibleTexts.joinToString("\n").trim().takeIf { it.isNotEmpty() }
}

private fun stripMarkdownJsonFence(raw: String): String {
    var s = raw.trim()
    if (s.startsWith("```")) {
        val firstNewline = s.indexOf('\n')
        if (firstNewline > 0) {
            s = s.substring(firstNewline + 1)
        }
        if (s.endsWith("```")) {
            s = s.dropLast(3)
        }
    }
    return s.trim()
}
