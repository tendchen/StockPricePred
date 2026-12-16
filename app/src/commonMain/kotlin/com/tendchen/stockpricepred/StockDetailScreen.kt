package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockDetailScreen(
    symbol: String,
    displayName: String,
    quote: StockQuote?,
    detail: StockDetail?,
    technicalData: TechnicalData?,
    fundamentalData: FundamentalData?,
    afterHoursData: AfterHoursData? = null,
    marketSectorsData: MarketSectorsData? = null,
    newsData: StockNewsData? = null,
    analystData: AnalystInsightsData? = null,
    activeNewsArticle: NewsArticleContent? = null,
    onOpenNewsArticle: (StockNewsItem) -> Unit = {},
    onCloseNewsArticle: () -> Unit = {},
    onRefreshNews: () -> Unit = {},
    isTradingRefreshing: Boolean = false,
    onRefreshTrading: () -> Unit = {},
    holdingPosition: StockPositionSummary? = null,
    onAddTrade: (TradeType) -> Unit = {},
    onOpenPortfolio: () -> Unit = {},
    aiDiagnosis: AiDiagnosisResult? = null,
    geminiModelId: String = GeminiModelOption.AUTO.modelId,
    hasUserGeminiApiKey: Boolean = false,
    onRequestAiDiagnosis: (TradeSignalReport?, Boolean) -> Unit = { _, _ -> },
    onOpenGeminiSettings: () -> Unit = {},
    selectedTab: DetailTab,
    onSelectTab: (DetailTab) -> Unit,
    isTwMarket: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val effectiveIsTw = detail?.isTwMarket ?: isTwMarket
    val referencePrice = detail?.referencePrice ?: quote?.previousClose?.toDouble()?.takeIf { it > 0.0 }
    val tradingScrollState = rememberScrollState()
    val technicalScrollState = rememberScrollState()
    val fundamentalScrollState = rememberScrollState()
    val newsScrollState = rememberScrollState()
    val settingsStorage = remember { SettingsStorage() }
    var showDetailedSummary by remember {
        mutableStateOf(settingsStorage.getString("trading_summary_detailed", "false") == "true")
    }
    var recentTradesLimit by remember {
        mutableStateOf(
            if (settingsStorage.getString("trading_recent_trades_limit", "10") == "5") 5 else 10
        )
    }
    var intradaySrMode by remember {
        mutableStateOf(
            IntradaySrDisplayMode.fromCode(
                settingsStorage.getString("trading_intraday_sr_mode", IntradaySrDisplayMode.NEAR.code)
            )
        )
    }
    var usIntradayMode by remember {
        mutableStateOf(
            UsIntradaySessionMode.fromCode(
                settingsStorage.getString("trading_us_intraday_mode", UsIntradaySessionMode.ALL.code)
            )
        )
    }
    var holdingExpanded by remember {
        mutableStateOf(settingsStorage.getString("trading_holding_expanded", "true") != "false")
    }
    var signalExpanded by remember {
        mutableStateOf(settingsStorage.getString("trading_signal_expanded", "true") != "false")
    }
    var signalHorizon by remember {
        mutableStateOf(
            TradeSignalHorizon.fromCode(
                settingsStorage.getString("trading_signal_horizon", TradeSignalHorizon.SHORT.code)
            )
        )
    }
    var aiDiagnosisExpanded by remember {
        mutableStateOf(settingsStorage.getString("trading_ai_diagnosis_expanded", "true") != "false")
    }
    var intradayChartExpanded by remember { mutableStateOf(true) }
    var orderBookExpanded by remember { mutableStateOf(true) }
    var priceVolumeExpanded by remember { mutableStateOf(true) }
    var recentTradesExpanded by remember { mutableStateOf(true) }
    var sectorsExpanded by remember {
        mutableStateOf(settingsStorage.getString("trading_sectors_expanded", "true") != "false")
    }
    var afterHoursExpanded by remember { mutableStateOf(true) }
    var activeAfterHoursDetail by remember(symbol) { mutableStateOf<AfterHoursDetailType?>(null) }

    val tradingSrSummary = remember(technicalData?.points, quote?.currentPrice) {
        val pts = technicalData?.points.orEmpty()
        if (pts.size >= 5) {
            computeSupportResistanceSummary(
                points = pts,
                livePrice = quote?.currentPrice?.takeIf { it > 0.0 }
            )
        } else {
            null
        }
    }
    val nearestSupportLevel = remember(tradingSrSummary) {
        tradingSrSummary?.nearestSupportAcrossHorizons()
    }
    val nearestResistanceLevel = remember(tradingSrSummary) {
        tradingSrSummary?.nearestResistanceAcrossHorizons()
    }
    val monthlyAvgVolume = remember(technicalData?.points) {
        computeMonthlyAverageVolume(technicalData?.points.orEmpty())
    }
    val tradeSignalReport = remember(
        symbol,
        effectiveIsTw,
        quote,
        technicalData?.points,
        tradingSrSummary,
        afterHoursData,
        analystData,
        holdingPosition,
        signalHorizon
    ) {
        computeTradeSignalReport(
            symbol = symbol,
            isTwMarket = effectiveIsTw,
            quote = quote,
            technicalPoints = technicalData?.points.orEmpty(),
            srSummary = tradingSrSummary,
            afterHoursData = afterHoursData,
            analystData = analystData,
            holdingPosition = holdingPosition,
            horizon = signalHorizon
        )
    }

    if (activeNewsArticle != null) {
        NewsArticleReaderScreen(
            symbol = symbol,
            displayName = displayName,
            article = activeNewsArticle,
            onBack = onCloseNewsArticle,
            modifier = modifier
        )
        return
    }

    val detailView = activeAfterHoursDetail
    if (detailView != null) {
        StockAfterHoursDetailScreen(
            symbol = symbol,
            displayName = displayName,
            detailType = detailView,
            afterHoursData = afterHoursData,
            onBack = { activeAfterHoursDetail = null },
            modifier = modifier
        )
        return
    }

    PlatformBackHandler(enabled = true, onBack = onBack)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 850.dp)
                .fillMaxWidth()
        ) {
            // Top Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回"
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (effectiveIsTw) {
                        val isNameFound = displayName != symbol
                        Text(
                            text = if (isNameFound) displayName else symbol,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isNameFound) symbol else "台股",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    } else {
                        Text(
                            text = symbol,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subName = quote?.companyName
                        if (!subName.isNullOrBlank() && subName.uppercase().trim() != symbol.uppercase().trim()) {
                            Text(
                                text = subName,
                                fontSize = 12.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val updatedText = detail?.lastUpdated?.takeIf { it.isNotBlank() }
                    ?: quote?.lastUpdated?.takeIf { it.isNotBlank() }
                    ?: ""
                if (updatedText.isNotEmpty()) {
                    Text(
                        text = "更新 $updatedText",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            }

            // Tabs: 交易面 / 技術面 / 基本面 / 消息面 (TW & US)
            val tabs = listOf(DetailTab.TRADING, DetailTab.TECHNICAL, DetailTab.FUNDAMENTAL, DetailTab.NEWS)
            val effectiveSelectedTab = if (selectedTab in tabs) selectedTab else DetailTab.TRADING
            PrimaryTabRow(
                selectedTabIndex = tabs.indexOf(effectiveSelectedTab).coerceAtLeast(0),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEach { tab ->
                    Tab(
                        selected = effectiveSelectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        text = {
                            Text(
                                text = tab.title,
                                fontSize = 14.sp,
                                fontWeight = if (effectiveSelectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            if (effectiveSelectedTab == DetailTab.TRADING) {
                PullToRefreshBox(
                    isRefreshing = isTradingRefreshing,
                    onRefresh = onRefreshTrading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(tradingScrollState)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // 1. Price Summary Card (精簡 / 詳細，詳細模式含月平均量、最近支撐／壓力價位與短中長標註)
                        if (quote != null && quote.currentPrice >= 0.0) {
                            PriceSummaryCard(
                                quote = quote,
                                detail = detail,
                                referencePrice = referencePrice,
                                monthlyAvgVolume = monthlyAvgVolume,
                                nearestSupport = nearestSupportLevel,
                                nearestResistance = nearestResistanceLevel,
                                isTwMarket = effectiveIsTw,
                                isDetailed = showDetailedSummary,
                                onSetDetailed = { detailed ->
                                    showDetailedSummary = detailed
                                    settingsStorage.putString("trading_summary_detailed", detailed.toString())
                                }
                            )
                        }

                        // 1.5 User Holding Summary for this stock (持股均價、個股現值、累積與當日損益，可收折)
                        DetailTradingHoldingCard(
                            symbol = symbol,
                            position = holdingPosition,
                            isTwMarket = effectiveIsTw,
                            isExpanded = holdingExpanded,
                            onToggleExpanded = {
                                val next = !holdingExpanded
                                holdingExpanded = next
                                settingsStorage.putString("trading_holding_expanded", next.toString())
                            },
                            onAddTrade = onAddTrade,
                            onOpenPortfolio = onOpenPortfolio
                        )

                        // 1.8 Buy/Sell Zone & Risk-Reward Signal Engine (方案 A：免 Key 多因子買賣點＋持股診斷)
                        DetailTradeSignalCard(
                            report = tradeSignalReport,
                            isLoading = technicalData?.isLoading == true && tradeSignalReport == null,
                            isTwMarket = effectiveIsTw,
                            horizon = signalHorizon,
                            onSelectHorizon = { nextHorizon ->
                                signalHorizon = nextHorizon
                                settingsStorage.putString("trading_signal_horizon", nextHorizon.code)
                            },
                            isExpanded = signalExpanded,
                            onToggleExpanded = {
                                val next = !signalExpanded
                                signalExpanded = next
                                settingsStorage.putString("trading_signal_expanded", next.toString())
                            }
                        )

                        // 1.9 Gemini AI Deep Diagnosis (方案 B：結合新聞＋財報＋籌碼＋持股之 AI 深度診斷)
                        DetailAiDiagnosisCard(
                            diagnosis = aiDiagnosis,
                            geminiModelId = geminiModelId,
                            hasUserApiKey = hasUserGeminiApiKey,
                            newsCount = (newsData?.items?.size ?: 0).coerceAtMost(AI_DIAGNOSIS_MAX_NEWS_COUNT),
                            hasHolding = holdingPosition?.isOpen == true,
                            isExpanded = aiDiagnosisExpanded,
                            onToggleExpanded = {
                                val next = !aiDiagnosisExpanded
                                aiDiagnosisExpanded = next
                                settingsStorage.putString("trading_ai_diagnosis_expanded", next.toString())
                            },
                            onRunDiagnosis = { forceRefresh ->
                                onRequestAiDiagnosis(tradeSignalReport, forceRefresh)
                            },
                            onOpenGeminiSettings = onOpenGeminiSettings
                        )

                        // 2. Today's Intraday Price + VWAP + Volume Chart (今日走勢與均價，含平盤線、支撐壓力與美股盤前後/夜盤)
                        val effectiveExtLabel = detail?.extendedSessionLabel ?: quote?.afterHoursLabel
                        val effectiveExtPrice = detail?.extendedPrice ?: quote?.afterHoursPrice
                        val effectiveExtChange = detail?.extendedChange ?: quote?.afterHoursChange
                        val effectiveExtPct = detail?.extendedPercentChange ?: quote?.afterHoursPercentChange
                        IntradayPriceVwapChartCard(
                            symbol = symbol,
                            points = detail?.intradayPoints.orEmpty(),
                            referencePrice = referencePrice,
                            regularClosePrice = detail?.regularClosePrice ?: quote?.currentPrice?.takeIf { it > 0.0 },
                            currentPrice = quote?.currentPrice?.takeIf { it > 0.0 },
                            officialAvgPrice = detail?.avgPrice?.takeIf { it > 0.0 },
                            liveTimeLabel = detail?.lastUpdated?.takeIf { it.isNotBlank() } ?: quote?.lastUpdated,
                            nearestSupport = nearestSupportLevel,
                            nearestResistance = nearestResistanceLevel,
                            srDisplayMode = intradaySrMode,
                            onSelectSrDisplayMode = { mode ->
                                intradaySrMode = mode
                                settingsStorage.putString("trading_intraday_sr_mode", mode.code)
                            },
                            usSessionMode = usIntradayMode,
                            onSelectUsSessionMode = { mode ->
                                usIntradayMode = mode
                                settingsStorage.putString("trading_us_intraday_mode", mode.code)
                            },
                            extendedSessionLabel = effectiveExtLabel,
                            extendedPrice = effectiveExtPrice,
                            extendedChange = effectiveExtChange,
                            extendedPercentChange = effectiveExtPct,
                            overnightTrackHigh = detail?.overnightTrackHigh,
                            overnightTrackLow = detail?.overnightTrackLow,
                            overnightTrackCount = detail?.overnightTrackCount ?: 0,
                            isTwMarket = effectiveIsTw,
                            isLoading = detail?.isLoading == true,
                            isExpanded = intradayChartExpanded,
                            onToggleExpanded = { intradayChartExpanded = !intradayChartExpanded }
                        )

                        // 3. TW 5-Level Order Book (上下五檔委買委賣) - Only for TW Market
                        if (effectiveIsTw) {
                            TwOrderBookCard(
                                orderBook = detail?.orderBook,
                                referencePrice = referencePrice,
                                isLoading = detail?.isLoading == true,
                                isExpanded = orderBookExpanded,
                                onToggleExpanded = { orderBookExpanded = !orderBookExpanded }
                            )
                        }

                        // 4. Recent Trades (前五筆 / 前十筆成交明細) - Placed right below 5-level order book
                        RecentTradesCard(
                            trades = detail?.recentTrades.orEmpty(),
                            referencePrice = referencePrice,
                            isTwMarket = effectiveIsTw,
                            isLoading = detail?.isLoading == true,
                            errorMessage = detail?.errorMessage,
                            isExpanded = recentTradesExpanded,
                            onToggleExpanded = { recentTradesExpanded = !recentTradesExpanded },
                            tradeLimit = recentTradesLimit,
                            onSelectTradeLimit = { limit ->
                                recentTradesLimit = limit
                                settingsStorage.putString("trading_recent_trades_limit", limit.toString())
                            }
                        )

                        // 5. TW Intraday Price-Volume Distribution (分價量表) - Only for TW Market
                        if (effectiveIsTw) {
                            TwPriceVolumeCard(
                                symbol = symbol,
                                priceVolumes = detail?.priceVolumes.orEmpty(),
                                currentPrice = quote?.currentPrice?.takeIf { it > 0.0 },
                                referencePrice = referencePrice,
                                isLoading = detail?.isLoading == true,
                                isExpanded = priceVolumeExpanded,
                                onToggleExpanded = { priceVolumeExpanded = !priceVolumeExpanded }
                            )
                        }

                        // 6. Market Sectors Performance (類股漲跌) - Placed right before 盤後資訊
                        MarketSectorsCard(
                            sectorsData = marketSectorsData,
                            isTwMarket = effectiveIsTw,
                            isExpanded = sectorsExpanded,
                            onToggleExpanded = {
                                val next = !sectorsExpanded
                                sectorsExpanded = next
                                settingsStorage.putString("trading_sectors_expanded", next.toString())
                            }
                        )

                        // 7. TW After-Hours Info (盤後資訊: 三大法人 / 主力進出 / 券商進出 / 行事曆)
                        if (effectiveIsTw) {
                            TwAfterHoursCard(
                                afterHoursData = afterHoursData,
                                isExpanded = afterHoursExpanded,
                                onToggleExpanded = { afterHoursExpanded = !afterHoursExpanded },
                                onOpenDetail = { activeAfterHoursDetail = it }
                            )
                        }
                    }
                }
            } else {
                val activeScrollState = when (effectiveSelectedTab) {
                    DetailTab.TECHNICAL -> technicalScrollState
                    DetailTab.FUNDAMENTAL -> fundamentalScrollState
                    DetailTab.NEWS -> newsScrollState
                    DetailTab.TRADING -> tradingScrollState
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(activeScrollState)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (effectiveSelectedTab) {
                        DetailTab.TECHNICAL -> {
                            TechnicalTabContent(
                                technicalData = technicalData,
                                isTwMarket = effectiveIsTw,
                                currentPrice = quote?.currentPrice?.takeIf { it > 0.0 }
                            )
                        }

                        DetailTab.FUNDAMENTAL -> {
                            FundamentalTabContent(
                                fundamentalData = fundamentalData,
                                isTwMarket = effectiveIsTw,
                                pricePoints = technicalData?.points.orEmpty()
                            )
                        }

                        DetailTab.NEWS -> {
                            NewsTabContent(
                                newsData = newsData,
                                analystData = analystData,
                                currentPrice = quote?.currentPrice?.takeIf { it > 0.0 },
                                isTwMarket = effectiveIsTw,
                                onOpenArticle = onOpenNewsArticle,
                                onRefresh = onRefreshNews
                            )
                        }

                        DetailTab.TRADING -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun PriceSummaryCard(
    quote: StockQuote,
    detail: StockDetail?,
    referencePrice: Double?,
    monthlyAvgVolume: Long?,
    nearestSupport: NearestSrLevel?,
    nearestResistance: NearestSrLevel?,
    isTwMarket: Boolean,
    isDetailed: Boolean,
    onSetDetailed: (Boolean) -> Unit
) {
    val isPositive = quote.change >= 0
    val changeColor = if (quote.change == 0.0) {
        MaterialTheme.colorScheme.onSurface
    } else {
        trendColor(isPositive, isTwMarket)
    }
    val sign = if (quote.change > 0.0) "+" else ""

    val effectiveHigh = detail?.dayHigh ?: quote.dayHigh
    val effectiveLow = detail?.dayLow ?: quote.dayLow
    val effectiveAmplitude = detail?.amplitudePercent ?: run {
        if (effectiveHigh != null && effectiveLow != null && referencePrice != null && referencePrice > 0.0 && effectiveHigh >= effectiveLow) {
            ((effectiveHigh - effectiveLow) / referencePrice) * 100.0
        } else {
            null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Header Row (always visible)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "$${formatPriceText(quote.currentPrice)}",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = changeColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "$sign${formatPriceText(quote.change)} ($sign${quote.percentChange}%)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = changeColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (!isTwMarket) {
                        val extPrice = detail?.extendedPrice ?: quote.afterHoursPrice
                        val extChange = detail?.extendedChange ?: quote.afterHoursChange
                        val extPct = detail?.extendedPercentChange ?: quote.afterHoursPercentChange
                        val extLabel = detail?.extendedSessionLabel ?: quote.afterHoursLabel ?: "盤後"
                        if (extPrice != null && extPrice > 0.0 && extChange != null && extPct != null) {
                            val isExtFlat = abs(extChange) < 0.005
                            val extColor = if (isExtFlat) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                trendColor(extChange >= 0.0, isTwMarket = false)
                            }
                            val extSign = if (extChange > 0.0001) "+" else ""
                            Row(
                                modifier = Modifier.padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (extLabel == "夜盤") {
                                        Color(0xFF7E57C2).copy(alpha = 0.16f)
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    }
                                ) {
                                    Text(
                                        text = extLabel,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (extLabel == "夜盤") Color(0xFF673AB7) else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Text(
                                    text = "$${formatPriceText(extPrice)}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = extColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "$extSign${formatPriceText(extChange)} ($extSign${formatPriceText(extPct)}%)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = extColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    CompactDetailModeToggle(
                        isDetailed = isDetailed,
                        onSelectDetailed = onSetDetailed
                    )
                    if (effectiveHigh != null && effectiveLow != null) {
                        Text(
                            text = "高: ${formatPriceText(effectiveHigh)}  低: ${formatPriceText(effectiveLow)}",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Detailed Section (expandable via 精簡 / 詳細 toggle)
            AnimatedVisibility(visible = isDetailed) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Row 1: 開盤價 / 均價 / 震幅
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryMetricCell(
                            label = "開盤",
                            value = detail?.openPrice?.let { formatPriceText(it) } ?: "-",
                            valueColor = priceColorAgainstRef(detail?.openPrice, referencePrice, isTwMarket),
                            modifier = Modifier.weight(1f)
                        )
                        SummaryMetricCell(
                            label = "均價",
                            value = detail?.avgPrice?.let { formatPriceText(it) } ?: "-",
                            valueColor = priceColorAgainstRef(detail?.avgPrice, referencePrice, isTwMarket),
                            modifier = Modifier.weight(1f)
                        )
                        SummaryMetricCell(
                            label = "震幅",
                            value = effectiveAmplitude?.let { formatPercent2Decimals(it) } ?: "-",
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row 2: 總量 / 月均量 (20日)
                    val totalVolLabel = detail?.totalVolume?.let { vol ->
                        if (isTwMarket) {
                            "${formatWithCommas(vol)} 張"
                        } else {
                            formatCompactShares(vol)
                        }
                    } ?: "-"
                    val monthlyAvgVolLabel = monthlyAvgVolume?.let { vol ->
                        if (isTwMarket) {
                            "${formatWithCommas(vol)} 張"
                        } else {
                            formatCompactShares(vol)
                        }
                    } ?: "-"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SummaryMetricCell(
                            label = "總量",
                            value = totalVolLabel,
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryMetricCell(
                            label = "月平均量 (20日)",
                            value = monthlyAvgVolLabel,
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row 2.5: 漲停 / 跌停 (台股或有漲跌停資料時顯示)
                    if (isTwMarket || detail?.limitUpPrice != null || detail?.limitDownPrice != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SummaryMetricCell(
                                label = "漲停",
                                value = detail?.limitUpPrice?.let { formatPriceText(it) } ?: "-",
                                valueColor = if (detail?.limitUpPrice != null) {
                                    trendColor(isPositive = true, isTwMarket = isTwMarket)
                                } else {
                                    Color.Gray
                                },
                                modifier = Modifier.weight(1f)
                            )
                            SummaryMetricCell(
                                label = "跌停",
                                value = detail?.limitDownPrice?.let { formatPriceText(it) } ?: "-",
                                valueColor = if (detail?.limitDownPrice != null) {
                                    trendColor(isPositive = false, isTwMarket = isTwMarket)
                                } else {
                                    Color.Gray
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Row 3: 最近支撐(短/中/長) / 最近壓力(短/中/長)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val supportLabel = nearestSupport?.let {
                            "支撐(${it.shortTag}) ${formatOneDecimal(it.zone.distancePct)}%"
                        } ?: "最近支撐"
                        val resistanceLabel = nearestResistance?.let {
                            val signPct = if (it.zone.distancePct >= 0.0) "+" else ""
                            "壓力(${it.shortTag}) $signPct${formatOneDecimal(it.zone.distancePct)}%"
                        } ?: "最近壓力"
                        SummaryMetricCell(
                            label = supportLabel,
                            value = nearestSupport?.let { formatPriceText(it.zone.center) } ?: "-",
                            valueColor = if (nearestSupport != null) Color(0xFF00897B) else Color.Gray,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryMetricCell(
                            label = resistanceLabel,
                            value = nearestResistance?.let { formatPriceText(it.zone.center) } ?: "-",
                            valueColor = if (nearestResistance != null) Color(0xFFD84315) else Color.Gray,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Row 4: 內盤量 / 外盤量 & 比例條 (台股)
                    if (isTwMarket || detail?.innerVolume != null || detail?.outerVolume != null) {
                        val innerVol = detail?.innerVolume
                        val outerVol = detail?.outerVolume
                        val innerPct = detail?.innerPercent
                        val outerPct = detail?.outerPercent
                        val innerColor = Color(0xFF2E7D32)
                        val outerColor = Color(0xFFE53935)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val innerPctSuffix = innerPct?.let { " (${formatPercentText(it)})" }.orEmpty()
                                val outerPctSuffix = outerPct?.let { " (${formatPercentText(it)})" }.orEmpty()
                                Text(
                                    text = if (innerVol != null) {
                                        "內盤 ${formatWithCommas(innerVol)}張$innerPctSuffix"
                                    } else {
                                        "內盤量: -"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (innerVol != null) innerColor else Color.Gray,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = if (outerVol != null) {
                                        "外盤 ${formatWithCommas(outerVol)}張$outerPctSuffix"
                                    } else {
                                        "外盤量: -"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (outerVol != null) outerColor else Color.Gray,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            val inRatio = when {
                                innerPct != null && outerPct != null && (innerPct + outerPct) > 0.0 ->
                                    (innerPct / (innerPct + outerPct)).toFloat().coerceIn(0.02f, 0.98f)
                                innerVol != null && outerVol != null && (innerVol + outerVol) > 0L ->
                                    (innerVol.toFloat() / (innerVol + outerVol).toFloat()).coerceIn(0.02f, 0.98f)
                                else -> null
                            }
                            if (inRatio != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(inRatio)
                                            .fillMaxHeight()
                                            .background(innerColor)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f - inRatio)
                                            .fillMaxHeight()
                                            .background(outerColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactDetailModeToggle(
    isDetailed: Boolean,
    onSelectDetailed: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        listOf(false to "精簡", true to "詳細").forEach { (detailedOption, label) ->
            val selected = isDetailed == detailedOption
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                    )
                    .clickable { onSelectDetailed(detailedOption) }
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun SummaryMetricCell(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color.Gray,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatPercent2Decimals(percent: Double): String {
    val scaled = (percent * 100.0).roundToLong()
    val whole = scaled / 100
    val frac = abs(scaled % 100)
    val fracStr = if (frac < 10) "0$frac" else "$frac"
    return "$whole.$fracStr%"
}

private fun formatCompactShares(shares: Long): String {
    return when {
        shares >= 1_000_000L -> {
            val scaled = ((shares / 1_000_000.0) * 100.0).roundToLong()
            val whole = scaled / 100
            val frac = abs(scaled % 100)
            val fracStr = if (frac < 10) "0$frac" else "$frac"
            "$whole.${fracStr}M"
        }
        shares >= 10_000L -> {
            val scaled = ((shares / 1_000.0) * 10.0).roundToLong()
            "${scaled / 10}.${abs(scaled % 10)}K"
        }
        else -> formatWithCommas(shares)
    }
}

internal fun computeMonthlyAverageVolume(points: List<TechnicalPoint>): Long? {
    val recentVolumes = points
        .asSequence()
        .map { it.volume }
        .filter { it.isFinite() && it > 0.0 }
        .toList()
        .takeLast(20)
    if (recentVolumes.isEmpty()) return null
    return recentVolumes.average().roundToLong().takeIf { it > 0L }
}

@Composable
internal fun CollapsibleSectionHeader(
    title: String,
    subtitle: String,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = Color.Gray
            )
            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (isExpanded) "收折" else "展開",
                tint = Color.Gray,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TwOrderBookCard(
    orderBook: TwOrderBook?,
    referencePrice: Double?,
    isLoading: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            CollapsibleSectionHeader(
                title = "上下五檔委買委賣",
                subtitle = "單位：張",
                isExpanded = isExpanded,
                onToggle = onToggleExpanded
            )

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

            if (isLoading && orderBook == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (orderBook == null || (orderBook.bids.isEmpty() && orderBook.asks.isEmpty())) {
                Text(
                    text = "目前無五檔委買委賣資料",
                    fontSize = 13.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                val maxVol = (orderBook.bids.map { it.volume } + orderBook.asks.map { it.volume })
                    .maxOrNull()
                    ?.coerceAtLeast(1L) ?: 1L
                val bidTotal = orderBook.bids.sumOf { it.volume }
                val askTotal = orderBook.asks.sumOf { it.volume }

                // Column Headers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("買量", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE53935), modifier = Modifier.weight(1.1f))
                    Text("委買價", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFE53935), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("委賣價", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF43A047), modifier = Modifier.weight(1f))
                    Text("賣量", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF43A047), textAlign = TextAlign.End, modifier = Modifier.weight(1.1f))
                }

                // 5 Levels Side-by-Side
                for (rowIdx in 0 until 5) {
                    val bid = orderBook.bids.getOrNull(rowIdx)
                    val ask = orderBook.asks.getOrNull(rowIdx)
                    if (bid == null && ask == null) continue

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Bid Volume with depth bar (aligned right toward center)
                        Box(
                            modifier = Modifier
                                .weight(1.1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (bid != null && bid.volume > 0) {
                                val fraction = (bid.volume.toFloat() / maxVol.toFloat()).coerceIn(0.05f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fraction)
                                        .align(Alignment.CenterEnd)
                                        .background(Color(0xFFE53935).copy(alpha = 0.14f))
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "買${rowIdx + 1}",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                                Text(
                                    text = bid?.let { formatWithCommas(it.volume) } ?: "-",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Bid Price
                        Text(
                            text = bid?.priceLabel ?: "-",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = priceColorAgainstRef(bid?.price, referencePrice, isTwMarket = true),
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                        )

                        // Center divider
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        )

                        // Ask Price
                        Text(
                            text = ask?.priceLabel ?: "-",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = priceColorAgainstRef(ask?.price, referencePrice, isTwMarket = true),
                            textAlign = TextAlign.Start,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 6.dp)
                        )

                        // Ask Volume with depth bar (aligned left from center)
                        Box(
                            modifier = Modifier
                                .weight(1.1f)
                                .height(26.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            if (ask != null && ask.volume > 0) {
                                val fraction = (ask.volume.toFloat() / maxVol.toFloat()).coerceIn(0.05f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(fraction)
                                        .align(Alignment.CenterStart)
                                        .background(Color(0xFF43A047).copy(alpha = 0.14f))
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = ask?.let { formatWithCommas(it.volume) } ?: "-",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "賣${rowIdx + 1}",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "委買總量：${formatWithCommas(bidTotal)} 張",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFE53935)
                    )
                    Text(
                        text = "委賣總量：${formatWithCommas(askTotal)} 張",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF43A047)
                    )
                }
            }
                }
            }
        }
    }
}

@Composable
private fun TwPriceVolumeCard(
    symbol: String,
    priceVolumes: List<PriceVolumeLevel>,
    currentPrice: Double?,
    referencePrice: Double?,
    isLoading: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    var showAllLevels by remember(symbol) { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            val totalVol = priceVolumes.sumOf { it.volumeLots }
            CollapsibleSectionHeader(
                title = "分價量表",
                subtitle = if (totalVol > 0L) "總量：${formatWithCommas(totalVol)} 張" else "單位：張",
                isExpanded = isExpanded,
                onToggle = onToggleExpanded
            )

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

            if (isLoading && priceVolumes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (priceVolumes.isEmpty()) {
                Text(
                    text = "目前無分價量表資料",
                    fontSize = 13.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                val maxLevel = priceVolumes.maxByOrNull { it.volumeLots }!!
                val maxVol = maxLevel.volumeLots.coerceAtLeast(1L)
                val safeTotal = totalVol.coerceAtLeast(1L)
                val maxPct = (maxLevel.volumeLots.toDouble() / safeTotal.toDouble()) * 100.0

                // Highlight max-volume price (POC / 最大量價位)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "最大量價位",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${maxLevel.priceLabel}（${formatWithCommas(maxLevel.volumeLots)} 張 · ${formatPercentText(maxPct)}）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = priceColorAgainstRef(maxLevel.price, referencePrice, isTwMarket = true)
                    )
                }

                // Column Headers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "價位",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        modifier = Modifier.weight(0.95f)
                    )
                    Text(
                        text = "成交量（張）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        modifier = Modifier.weight(1.65f)
                    )
                    Text(
                        text = "佔比",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(0.65f)
                    )
                }

                val defaultLimit = 15
                val displayedLevels = if (showAllLevels || priceVolumes.size <= defaultLimit) {
                    priceVolumes
                } else {
                    val anchorIdx = currentPrice?.let { cur ->
                        priceVolumes.indexOfFirst { abs(it.price - cur) < 0.001 }.takeIf { it >= 0 }
                    } ?: priceVolumes.indexOf(maxLevel).coerceAtLeast(0)
                    val half = defaultLimit / 2
                    val maxStart = (priceVolumes.size - defaultLimit).coerceAtLeast(0)
                    val startIdx = (anchorIdx - half).coerceIn(0, maxStart)
                    priceVolumes.subList(startIdx, (startIdx + defaultLimit).coerceAtMost(priceVolumes.size))
                }

                displayedLevels.forEach { level ->
                    val isCurrent = currentPrice != null && abs(level.price - currentPrice) < 0.001
                    val isMax = level.price == maxLevel.price && level.volumeLots == maxLevel.volumeLots
                    val barFraction = (level.volumeLots.toFloat() / maxVol.toFloat()).coerceIn(0.03f, 1f)
                    val pct = (level.volumeLots.toDouble() / safeTotal.toDouble()) * 100.0
                    val priceColor = priceColorAgainstRef(level.price, referencePrice, isTwMarket = true)
                    val baseBarColor = when {
                        referencePrice != null && referencePrice > 0.0 && level.price - referencePrice > 0.0001 -> Color(0xFFE53935)
                        referencePrice != null && referencePrice > 0.0 && level.price - referencePrice < -0.0001 -> Color(0xFF43A047)
                        else -> Color(0xFF1E88E5)
                    }
                    val rowBg = if (isCurrent) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    } else {
                        Color.Transparent
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(0.95f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = level.priceLabel,
                                fontSize = 13.sp,
                                fontWeight = if (isCurrent || isMax) FontWeight.Bold else FontWeight.SemiBold,
                                color = priceColor
                            )
                            if (isCurrent) {
                                Text(
                                    text = "現",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(3.dp))
                                        .padding(horizontal = 3.dp, vertical = 1.dp)
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1.65f)
                                .height(24.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(barFraction)
                                    .background(baseBarColor.copy(alpha = if (isMax) 0.32f else 0.18f))
                            )
                            Text(
                                text = formatWithCommas(level.volumeLots),
                                fontSize = 12.sp,
                                fontWeight = if (isMax) FontWeight.Bold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }

                        Text(
                            text = formatPercentText(pct),
                            fontSize = 12.sp,
                            fontWeight = if (isMax) FontWeight.Bold else FontWeight.Normal,
                            color = if (isMax) priceColor else Color.Gray,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.65f)
                        )
                    }
                }

                if (priceVolumes.size > defaultLimit) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        TextButton(
                            onClick = { showAllLevels = !showAllLevels },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (showAllLevels) "收合顯示" else "展開全部（共 ${priceVolumes.size} 檔）",
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Text(
                    text = "資料來源：Yahoo 奇摩股市當日分價量表（單位：張）",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
                }
            }
        }
    }
}

private fun formatPercentText(percent: Double): String {
    val tenths = (percent.coerceAtLeast(0.0) * 10.0).roundToLong()
    return "${tenths / 10}.${tenths % 10}%"
}

@Composable
private fun RecentTradesCard(
    trades: List<TradeTick>,
    referencePrice: Double?,
    isTwMarket: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    tradeLimit: Int,
    onSelectTradeLimit: (Int) -> Unit
) {
    val unitLabel = if (isTwMarket) "張" else "股"
    val cardTitle = if (tradeLimit == 5) "前五筆成交明細" else "前十筆成交明細"

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            CollapsibleSectionHeader(
                title = cardTitle,
                subtitle = "單位：$unitLabel",
                isExpanded = isExpanded,
                onToggle = onToggleExpanded
            )

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Toggle pill: 前5筆 / 前10筆
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "顯示筆數",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            softWrap = false
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                .padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(5 to "前5筆", 10 to "前10筆").forEach { (limitOption, label) ->
                                val selected = tradeLimit == limitOption
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                        )
                                        .clickable { onSelectTradeLimit(limitOption) }
                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

            if (isLoading && trades.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (trades.isEmpty()) {
                Text(
                    text = errorMessage ?: "目前無成交明細資料",
                    fontSize = 13.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                // Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "成交時間",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        modifier = Modifier.weight(1.1f)
                    )
                    Text(
                        text = "成交價位",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (isTwMarket) "成交張數" else "成交股數",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.1f)
                    )
                }

                trades.take(tradeLimit).forEachIndexed { idx, tick ->
                    val rowBg = if (idx % 2 == 1) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    } else {
                        Color.Transparent
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg, RoundedCornerShape(4.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tick.time.ifBlank { "-" },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.1f)
                        )
                        Text(
                            text = formatPriceText(tick.price),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = priceColorAgainstRef(tick.price, referencePrice, isTwMarket),
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${formatVolumeText(tick.volume, tick.isLots)} $unitLabel",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                }

                Text(
                    text = if (isTwMarket) {
                        "資料來源：證交所／櫃買中心即時成交（每 20 秒更新）與分鐘成交明細"
                    } else {
                        "資料來源：Yahoo Finance 分鐘成交明細（每 20 秒更新）"
                    },
                    fontSize = 11.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
                }
            }
        }
    }
}

private fun trendColor(isPositive: Boolean, isTwMarket: Boolean): Color {
    return if (isTwMarket) {
        if (isPositive) Color(0xFFE53935) else Color(0xFF43A047)
    } else {
        if (isPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
    }
}

@Composable
private fun priceColorAgainstRef(price: Double?, referencePrice: Double?, isTwMarket: Boolean): Color {
    if (price == null || referencePrice == null || referencePrice <= 0.0) {
        return MaterialTheme.colorScheme.onSurface
    }
    val diff = price - referencePrice
    return when {
        diff > 0.0001 -> trendColor(isPositive = true, isTwMarket = isTwMarket)
        diff < -0.0001 -> trendColor(isPositive = false, isTwMarket = isTwMarket)
        else -> MaterialTheme.colorScheme.onSurface
    }
}

internal fun formatPriceText(price: Double): String {
    val scaled = (price * 100.0).roundToLong()
    val isNeg = scaled < 0
    val absScaled = abs(scaled)
    val whole = absScaled / 100
    val frac = absScaled % 100
    val fracStr = if (frac < 10) "0$frac" else "$frac"
    return "${if (isNeg) "-" else ""}$whole.$fracStr"
}

internal fun formatWithCommas(value: Long): String {
    val isNeg = value < 0
    val digits = abs(value).toString()
    val sb = StringBuilder()
    for (i in digits.indices) {
        if (i > 0 && (digits.length - i) % 3 == 0) {
            sb.append(',')
        }
        sb.append(digits[i])
    }
    return if (isNeg) "-$sb" else sb.toString()
}

internal fun formatVolumeText(volume: Double, isLots: Boolean): String {
    if (volume <= 0.0) return "0"
    return if (isLots && volume < 1.0) {
        val tenths = (volume * 10.0).roundToLong().coerceAtLeast(1L)
        "${tenths / 10}.${tenths % 10}"
    } else {
        formatWithCommas(volume.roundToLong())
    }
}

@Composable
private fun MarketSectorsCard(
    sectorsData: MarketSectorsData?,
    isTwMarket: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    var sortDescending by remember { mutableStateOf(true) }
    var showAll by remember { mutableStateOf(false) }

    val sectors = sectorsData?.sectors.orEmpty()
    val upCount = sectors.count { it.percentChange > 0.005 }
    val downCount = sectors.count { it.percentChange < -0.005 }
    val subtitle = when {
        sectors.isNotEmpty() -> {
            val timePart = sectorsData?.lastUpdated?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
            "漲 $upCount · 跌 $downCount$timePart"
        }
        sectorsData?.isLoading == true -> "載入中..."
        else -> ""
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CollapsibleSectionHeader(
                title = if (isTwMarket) "類股漲跌" else "美股類股漲跌",
                subtitle = subtitle,
                isExpanded = isExpanded,
                onToggle = onToggleExpanded
            )

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (sectorsData?.isLoading == true && sectors.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp))
                        }
                    } else if (sectors.isEmpty()) {
                        Text(
                            text = sectorsData?.errorMessage ?: "目前無類股漲跌資料",
                            fontSize = 13.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    } else {
                        // Control bar: 漲幅排行 / 跌幅排行 + 前10 / 全部
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(true to "漲幅排行", false to "跌幅排行").forEach { (descOption, label) ->
                                    val selected = sortDescending == descOption
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                            )
                                            .clickable { sortDescending = descOption }
                                            .padding(horizontal = 10.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            if (sectors.size > 10) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(false to "前10", true to "全部(${sectors.size})").forEach { (allOption, label) ->
                                        val selected = showAll == allOption
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                                )
                                                .clickable { showAll = allOption }
                                                .padding(horizontal = 9.dp, vertical = 3.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val ordered = remember(sectors, sortDescending) {
                            if (sortDescending) {
                                sectors.sortedByDescending { it.percentChange }
                            } else {
                                sectors.sortedBy { it.percentChange }
                            }
                        }
                        val displayed = if (showAll || ordered.size <= 10) ordered else ordered.take(10)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            displayed.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    pair.forEach { item ->
                                        SectorPerformanceTile(
                                            item = item,
                                            isTwMarket = isTwMarket,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        Text(
                            text = if (isTwMarket) {
                                "資料來源：臺灣證券交易所上市類股即時指數（依漲跌幅排序）"
                            } else {
                                "資料來源：Yahoo Finance 美股主要類股 ETF（依漲跌幅排序）"
                            },
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectorPerformanceTile(
    item: SectorPerformanceItem,
    isTwMarket: Boolean,
    modifier: Modifier = Modifier
) {
    val isFlat = abs(item.percentChange) < 0.005
    val isPositive = item.percentChange >= 0.0
    val accentColor = if (isFlat) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        trendColor(isPositive = isPositive, isTwMarket = isTwMarket)
    }
    val heatRatio = (abs(item.percentChange) / 4.0).coerceIn(0.0, 1.0).toFloat()
    val tileBg = if (isFlat) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    } else {
        accentColor.copy(alpha = 0.07f + heatRatio * 0.13f)
    }
    val pctSign = when {
        isFlat -> ""
        isPositive -> "+"
        else -> ""
    }
    val pctText = "$pctSign${formatPriceText(item.percentChange)}%"
    val subText = if (isTwMarket) {
        formatPriceText(item.price)
    } else {
        "${item.code} · ${formatPriceText(item.price)}"
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(tileBg)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
        ) {
            Text(
                text = item.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subText,
                fontSize = 10.sp,
                color = Color.Gray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = pctText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.End
        )
    }
}
