package com.tendchen.stockpricepred

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiDiagnosisEngineTest {

    @Test
    fun buildAiDiagnosisPrompt_includesNewsHoldingsAndPlanAZones() {
        val quote = StockQuote(
            currentPrice = 1050.0,
            change = 15.0,
            percentChange = 1.45,
            dayHigh = 1060.0,
            dayLow = 1040.0,
            afterHoursPrice = null,
            afterHoursChange = null,
            afterHoursPercentChange = null,
            lastUpdated = "13:30",
            chartPoints = emptyList(),
            chartTimestamps = emptyList(),
            chartVolumes = emptyList(),
            previousClose = 1035f,
            backtestProbability = 66f,
            backtestReturn = 3.8f,
            hasBacktestData = true,
            backtestSampleCount = 22,
            backtestConfidence = BacktestConfidence.HIGH
        )
        val news = StockNewsData(
            symbol = "2330.TW",
            items = listOf(
                StockNewsItem(
                    title = "台積電 2 奈米產能滿載，法人上修目標價",
                    summary = "供應鏈指出明年先進製程需求強勁。",
                    link = "https://example.com/1",
                    publishedAt = "2026-12-15",
                    source = "經濟日報"
                )
            ),
            isLoading = false
        )
        val holding = StockPositionSummary(
            symbol = "2330.TW",
            market = "TW",
            holdingShares = 1000.0,
            averageCost = 920.0,
            investedCost = 920_000.0,
            totalBoughtCost = 920_000.0,
            totalSoldProceeds = 0.0,
            currentPrice = 1050.0,
            previousClose = 1035.0,
            hasLiveQuote = true,
            marketValue = 1_050_000.0,
            unrealizedPnl = 130_000.0,
            unrealizedReturnPct = 14.13,
            realizedPnl = 0.0,
            cumulativePnl = 130_000.0,
            cumulativeReturnPct = 14.13,
            dailyPnl = 15_000.0,
            dailyReturnPct = 1.45,
            transactionCount = 1,
            weightPct = 42.5
        )

        val prompt = buildAiDiagnosisPrompt(
            symbol = "2330.TW",
            displayName = "台積電",
            isTwMarket = true,
            quote = quote,
            signalReport = null,
            technicalData = null,
            fundamentalData = null,
            afterHoursData = null,
            analystData = null,
            newsData = news,
            holdingPosition = holding
        )

        assertTrue(prompt.contains("2330.TW / 台積電"))
        assertTrue(prompt.contains("台積電 2 奈米產能滿載"))
        assertTrue(prompt.contains("持有中"))
        assertTrue(prompt.contains("920.00"))
        assertTrue(prompt.contains("42.5%"))

        val body = buildGeminiGenerateContentBody(prompt, modelId = "gemini-3-flash-preview")
        val parsed = Json.parseToJsonElement(body).jsonObject
        val genCfg = parsed["generationConfig"]!!.jsonObject
        assertEquals("application/json", genCfg["responseMimeType"]!!.jsonPrimitive.content)
        assertEquals("3072", genCfg["maxOutputTokens"]!!.jsonPrimitive.content)
        val thinkingCfg = genCfg["thinkingConfig"]!!.jsonObject
        assertEquals("low", thinkingCfg["thinkingLevel"]!!.jsonPrimitive.content)
        assertTrue(parsed["contents"]!!.jsonArray.isNotEmpty())

        val body25 = buildGeminiGenerateContentBody(prompt, modelId = "gemini-2.5-flash")
        val thinking25 = Json.parseToJsonElement(body25).jsonObject["generationConfig"]!!.jsonObject["thinkingConfig"]!!.jsonObject
        assertEquals("0", thinking25["thinkingBudget"]!!.jsonPrimitive.content)

        val body20 = buildGeminiGenerateContentBody(prompt, modelId = "gemini-2.0-flash")
        assertNull(Json.parseToJsonElement(body20).jsonObject["generationConfig"]!!.jsonObject["thinkingConfig"])
    }

    @Test
    fun parseGeminiDiagnosisResponse_salvagesTruncatedMaxTokensJsonGracefully() {
        val truncatedInner = """
            {
              "verdict": "逢低分批",
              "confidence": "高",
              "newsSentiment": "利多",
              "summary": "目前股價位於月線上方整理，基本面獲利動能強勁，短線拉回可分批佈局
        """.trimIndent()
        val rawResponse = """
            {
              "candidates": [
                {
                  "finishReason": "MAX_TOKENS",
                  "content": {
                    "parts": [
                      {"text": ${kotlinx.serialization.json.JsonPrimitive(truncatedInner)}}
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = parseGeminiDiagnosisResponse(
            rawResponse = rawResponse,
            symbol = "2330.TW",
            modelUsed = "gemini-4-hydrogen",
            generatedAt = "21:30",
            sourceMode = "個人 API Key"
        )

        assertNull(result.errorMessage)
        assertNull(result.rawFallbackText)
        assertEquals("逢低分批", result.verdict)
        assertEquals("高", result.confidence)
        assertEquals("利多", result.newsSentiment)
        assertTrue(result.summary.contains("目前股價位於月線上方整理"))
        assertTrue(result.summary.contains("回應過長已截斷"))
    }

    @Test
    fun buildAiDiagnosisPrompt_limitsNewsToLatestThreeItems() {
        val news = StockNewsData(
            symbol = "NVDA",
            items = (1..8).map { idx ->
                StockNewsItem(
                    title = "新聞標題 #$idx",
                    summary = "新聞摘要 #$idx",
                    link = "https://example.com/$idx",
                    publishedAt = "2026-12-15",
                    source = "Source$idx"
                )
            },
            isLoading = false
        )

        val prompt = buildAiDiagnosisPrompt(
            symbol = "NVDA",
            displayName = "NVIDIA",
            isTwMarket = false,
            quote = null,
            signalReport = null,
            technicalData = null,
            fundamentalData = null,
            afterHoursData = null,
            analystData = null,
            newsData = news,
            holdingPosition = null
        )

        assertTrue(prompt.contains("【近期相關新聞（最新 3 則）】"))
        assertTrue(prompt.contains("新聞標題 #1"))
        assertTrue(prompt.contains("新聞標題 #3"))
        assertFalse(prompt.contains("新聞標題 #4"))
        assertFalse(prompt.contains("新聞標題 #8"))
    }

    @Test
    fun extractGeminiApiKeyFromClipboard_extractsKeyFromRawOrNoisyText() {
        val sampleKey = "AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz123456"
        assertEquals(sampleKey, extractGeminiApiKeyFromClipboard("  $sampleKey \n"))
        assertEquals(
            sampleKey,
            extractGeminiApiKeyFromClipboard("API Key: $sampleKey (keep secret)")
        )
        assertNull(extractGeminiApiKeyFromClipboard(""))
        assertNull(extractGeminiApiKeyFromClipboard("just some random words"))
    }

    @Test
    fun parseGeminiDiagnosisResponse_skipsThoughtPartsAndParsesStructuredJson() {
        val innerJson = """
            ```json
            {
              "verdict": "逢低分批",
              "confidence": "高",
              "newsSentiment": "利多",
              "summary": "先進製程需求強勁且均線維持多頭，拉回月線附近具佈局價值。",
              "newsAnalysis": "2 奈米滿載消息強化中長線毛利與營收能見度。",
              "buyPlan": "建議回測 1,015 ~ 1,030 支撐帶分批承接，不追高。",
              "sellPlan": "第一目標看 1,100，若有效跌破 990 嚴守停損。",
              "holdingAdvice": "均價 920 獲利逾 14%，可續抱並將移動停利設在 1,000 附近。",
              "catalysts": ["AI 晶片代工需求持續上修", "三大法人近期偏多操作"],
              "risks": ["短線乖離偏大留意震盪", "單一持股比重逾 40% 留意集中風險"]
            }
            ```
        """.trimIndent()

        val rawResponse = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "thought": true, "text": "internal chain of thought should be ignored" },
                      { "text": ${Json.encodeToString(kotlinx.serialization.serializer<String>(), innerJson)} }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = parseGeminiDiagnosisResponse(
            rawResponse = rawResponse,
            symbol = "2330.TW",
            modelUsed = "gemini-2.5-flash",
            generatedAt = "21:05",
            sourceMode = "個人 API Key"
        )

        assertNull(result.errorMessage)
        assertFalse(result.needsApiKeyConfig)
        assertTrue(result.hasContent)
        assertEquals("逢低分批", result.verdict)
        assertEquals("高", result.confidence)
        assertEquals("利多", result.newsSentiment)
        assertTrue(result.summary.contains("多頭"))
        assertTrue(result.newsAnalysis.contains("2 奈米"))
        assertTrue(result.buyPlan.contains("1,015"))
        assertTrue(result.sellPlan.contains("1,100"))
        assertTrue(result.holdingAdvice.contains("920"))
        assertEquals(2, result.catalysts.size)
        assertEquals(2, result.risks.size)
        assertNull(result.rawFallbackText)
    }

    @Test
    fun parseGeminiDiagnosisResponse_handlesRateLimitAndMissingKeyErrorsGracefully() {
        val rateLimitJson = """
            {"error":{"code":429,"message":"Quota exceeded","status":"RESOURCE_EXHAUSTED"}}
        """.trimIndent()
        val rateLimitResult = parseGeminiDiagnosisResponse(
            rawResponse = rateLimitJson,
            symbol = "NVDA",
            modelUsed = "gemini-3.1-pro-preview",
            generatedAt = "21:06",
            sourceMode = "個人 API Key"
        )
        val rateLimitError = rateLimitResult.errorMessage
        assertNotNull(rateLimitError)
        assertTrue(rateLimitError!!.contains("429"))
        assertFalse(rateLimitError.contains("2.5"))
        assertFalse(rateLimitResult.needsApiKeyConfig)

        val overloadJson = """
            {"error":{"code":503,"message":"This model is currently experiencing high demand","status":"UNAVAILABLE"}}
        """.trimIndent()
        assertEquals(503, extractGeminiErrorCode(overloadJson))
        val overloadResult = parseGeminiDiagnosisResponse(
            rawResponse = overloadJson,
            symbol = "NVDA",
            modelUsed = "gemini-3.8-flash",
            generatedAt = "21:06",
            sourceMode = "個人 API Key"
        )
        val overloadError = overloadResult.errorMessage
        assertNotNull(overloadError)
        assertTrue(overloadError!!.contains("503"))
        assertTrue(overloadError.contains("gemini-3.8-flash"))

        val workerNoKeyJson = """
            {"error":"尚未設定 Gemini API Key","code":"NO_API_KEY"}
        """.trimIndent()
        val noKeyResult = parseGeminiDiagnosisResponse(
            rawResponse = workerNoKeyJson,
            symbol = "NVDA",
            modelUsed = "gemini-4-hydrogen",
            generatedAt = "21:06",
            sourceMode = "Cloudflare Worker"
        )
        assertNotNull(noKeyResult.errorMessage)
        assertTrue(noKeyResult.needsApiKeyConfig)
    }

    @Test
    fun parseGeminiDiagnosisResponse_fallsBackToPlainTextWhenNotJson() {
        val raw = """
            {"candidates":[{"content":{"parts":[{"text":"這是一段非 JSON 的文字分析結論。"}]}}]}
        """.trimIndent()
        val result = parseGeminiDiagnosisResponse(
            rawResponse = raw,
            symbol = "AAPL",
            modelUsed = "gemini-4-hydrogen",
            generatedAt = "21:07",
            sourceMode = "個人 API Key"
        )
        assertNull(result.errorMessage)
        assertTrue(result.hasContent)
        assertEquals("這是一段非 JSON 的文字分析結論。", result.rawFallbackText)
    }

    @Test
    fun parseAvailableGeminiTextModels_filtersSpecializedAndPicksBestGeneralModel() {
        val listModelsJson = """
            {
              "models": [
                {"name": "models/gemini-3.8-flash-tts", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3-pro-image", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/text-embedding-004", "supportedGenerationMethods": ["embedContent"]},
                {"name": "models/gemini-3.5-flash-lite", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-3.8-flash", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-4-hydrogen", "supportedGenerationMethods": ["generateContent"]},
                {"name": "models/gemini-4-live", "supportedGenerationMethods": ["bidiGenerateContent"]}
              ]
            }
        """.trimIndent()

        val models = parseAvailableGeminiTextModels(listModelsJson)
        assertEquals(
            listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-4-hydrogen"),
            models
        )
        assertEquals(
            listOf("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.5-flash-lite"),
            rankAvailableGeminiModels(models)
        )
        assertEquals("gemini-4-hydrogen", pickBestAvailableGeminiModel(models))
        assertEquals(
            "gemini-3.8-flash",
            pickBestAvailableGeminiModel(models, excludeModel = "gemini-4-hydrogen")
        )
        assertTrue(
            isGeminiModelNotFoundError("""{"error":{"code":404,"message":"models/gemini-2.5-flash is not found","status":"NOT_FOUND"}}""")
        )
        // Legacy retired model ID gracefully maps to AUTO, while custom live gemini IDs are preserved
        assertEquals("auto", normalizeGeminiModelId("gemini-2.5-flash"))
        assertEquals("gemini-3.6-flash", normalizeGeminiModelId("gemini-3.6-flash"))
    }

    @Test
    fun buildAiDiagnosisPrompt_respectsConfigurableNewsCountAndDefaultsToThree() {
        val newsItems = (1..8).map { i ->
            StockNewsItem(
                title = "新聞標題 #$i",
                link = "https://example.com/$i",
                source = "財經媒體",
                publishedAt = "2026-12-18 09:0$i",
                summary = "新聞摘要內容 #$i"
            )
        }
        val newsData = StockNewsData(symbol = "NVDA", items = newsItems, isLoading = false)

        // Default = 3
        val defaultPrompt = buildAiDiagnosisPrompt(
            symbol = "NVDA",
            displayName = "NVDA",
            isTwMarket = false,
            quote = null,
            signalReport = null,
            technicalData = null,
            fundamentalData = null,
            afterHoursData = null,
            analystData = null,
            newsData = newsData,
            holdingPosition = null
        )
        assertTrue(defaultPrompt.contains("最新 3 則"))
        assertTrue(defaultPrompt.contains("新聞標題 #3"))
        assertFalse(defaultPrompt.contains("新聞標題 #4"))

        // Custom = 5
        val fivePrompt = buildAiDiagnosisPrompt(
            symbol = "NVDA",
            displayName = "NVDA",
            isTwMarket = false,
            quote = null,
            signalReport = null,
            technicalData = null,
            fundamentalData = null,
            afterHoursData = null,
            analystData = null,
            newsData = newsData,
            holdingPosition = null,
            maxNewsCount = 5
        )
        assertTrue(fivePrompt.contains("最新 5 則"))
        assertTrue(fivePrompt.contains("新聞標題 #5"))
        assertFalse(fivePrompt.contains("新聞標題 #6"))

        // Custom = 0 (exclude news)
        val zeroPrompt = buildAiDiagnosisPrompt(
            symbol = "NVDA",
            displayName = "NVDA",
            isTwMarket = false,
            quote = null,
            signalReport = null,
            technicalData = null,
            fundamentalData = null,
            afterHoursData = null,
            analystData = null,
            newsData = newsData,
            holdingPosition = null,
            maxNewsCount = 0
        )
        assertTrue(zeroPrompt.contains("設定不帶入"))
        assertFalse(zeroPrompt.contains("新聞標題 #1"))

        assertEquals(0, sanitizeAiDiagnosisNewsCount(-5))
        assertEquals(AI_DIAGNOSIS_NEWS_COUNT_MAX, sanitizeAiDiagnosisNewsCount(99))
    }
}
