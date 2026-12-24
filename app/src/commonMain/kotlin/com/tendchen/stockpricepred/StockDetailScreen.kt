package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
    newsData: StockNewsData? = null,
    analystData: AnalystInsightsData? = null,
    activeNewsArticle: NewsArticleContent? = null,
    onOpenNewsArticle: (StockNewsItem) -> Unit = {},
    onCloseNewsArticle: () -> Unit = {},
    onRefreshNews: () -> Unit = {},
    isTradingRefreshing: Boolean = false,
    onRefreshTrading: () -> Unit = {},
    holdingPosition: StockPositionSummary? = null,
    costMethod: PortfolioCostMethod = PortfolioCostMethod.NET_BREAKEVEN,
    onSelectCostMethod: ((PortfolioCostMethod) -> Unit)? = null,
    onAddTrade: (TradeType) -> Unit = {},
    onOpenPortfolio: () -> Unit = {},
    aiDiagnosis: AiDiagnosisResult? = null,
    geminiModelId: String = GeminiModelOption.AUTO.modelId,
    aiDiagnosisNewsCount: Int = AI_DIAGNOSIS_MAX_NEWS_COUNT,
    onSelectAiDiagnosisNewsCount: ((Int) -> Unit)? = null,
    hasUserGeminiApiKey: Boolean = false,
    onRequestAiDiagnosis: (TradeSignalReport?, Boolean) -> Unit = { _, _ -> },
    onOpenGeminiSettings: () -> Unit = {},
    twListedSectors: MarketSectorsData? = null,
    twOtcSectors: MarketSectorsData? = null,
    usSectors: MarketSectorsData? = null,
    twIndexQuotes: Map<TwMarketIndex, StockQuote> = emptyMap(),
    usIndexQuotes: Map<UsMarketIndex, StockQuote> = emptyMap(),
    selectedTwSectorBoard: SectorBoard = SectorBoard.TW_LISTED,
    onSelectTwSectorBoard: (SectorBoard) -> Unit = {},
    selectedTab: DetailTab,
    onSelectTab: (DetailTab) -> Unit,
    activeAnalysisTab: TradingAnalysisTab? = null,
    onSelectAnalysisTab: (TradingAnalysisTab?) -> Unit = {},
    isTwMarket: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isMarketIndex = remember(symbol) { isMarketIndexSymbol(symbol) }
    val effectiveIsTw = if (isMarketIndex) isTwMarketIndexSymbol(symbol) else (detail?.isTwMarket ?: isTwMarket)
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
    var signalHorizon by remember {
        mutableStateOf(
            TradeSignalHorizon.fromCode(
                settingsStorage.getString("trading_signal_horizon", TradeSignalHorizon.SHORT.code)
            )
        )
    }
    var positionRiskProfile by remember {
        mutableStateOf(
            PositionRiskProfile.fromCode(
                settingsStorage.getString("trading_position_risk_profile", PositionRiskProfile.BALANCED.code)
            )
        )
    }
    var customPlanBudgetText by rememberSaveable(symbol) { mutableStateOf("") }
    var showIntradayDayTradeOverlay by remember {
        mutableStateOf(settingsStorage.getString("trading_intraday_day_trade_overlay", "false") == "true")
    }
    var intradayChartExpanded by remember { mutableStateOf(true) }
    var indexOverviewExpanded by remember {
        mutableStateOf(settingsStorage.getString("index_detail_overview_expanded", "true") != "false")
    }
    var orderBookExpanded by remember { mutableStateOf(true) }
    var priceVolumeExpanded by remember { mutableStateOf(true) }
    var recentTradesExpanded by remember { mutableStateOf(true) }
    var afterHoursExpanded by remember { mutableStateOf(true) }
    var activeAfterHoursDetailName by rememberSaveable(symbol) { mutableStateOf<String?>(null) }
    val activeAfterHoursDetail = activeAfterHoursDetailName?.let { name ->
        AfterHoursDetailType.entries.firstOrNull { it.name == name }
    }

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
    val parsedPlanBudget = customPlanBudgetText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
    val positionActionPlan = remember(
        isMarketIndex,
        tradeSignalReport,
        effectiveIsTw,
        holdingPosition,
        tradingSrSummary,
        positionRiskProfile,
        parsedPlanBudget
    ) {
        val rep = tradeSignalReport
        if (isMarketIndex || rep == null) {
            null
        } else {
            computePositionActionPlan(
                report = rep,
                isTwMarket = effectiveIsTw,
                holdingPosition = holdingPosition,
                srSummary = tradingSrSummary,
                profile = positionRiskProfile,
                customAddBudget = parsedPlanBudget
            )
        }
    }
    val dayTradeReport = remember(
        symbol,
        isMarketIndex,
        effectiveIsTw,
        quote,
        detail,
        technicalData?.points,
        monthlyAvgVolume,
        afterHoursData
    ) {
        if (isMarketIndex) {
            null
        } else {
            computeDayTradeReport(
                symbol = symbol,
                isTwMarket = effectiveIsTw,
                quote = quote,
                detail = detail,
                technicalPoints = technicalData?.points.orEmpty(),
                monthlyAvgVolume = monthlyAvgVolume,
                afterHoursData = afterHoursData
            )
        }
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
            onBack = { activeAfterHoursDetailName = null },
            modifier = modifier
        )
        return
    }

    val analysisTab = activeAnalysisTab
    if (analysisTab != null) {
        StockTradingAnalysisDetailScreen(
            symbol = symbol,
            displayName = displayName,
            quote = quote,
            isTwMarket = effectiveIsTw,
            isMarketIndex = isMarketIndex,
            selectedTab = analysisTab,
            onSelectTab = { onSelectAnalysisTab(it) },
            tradeSignalReport = tradeSignalReport,
            isTradeSignalLoading = technicalData?.isLoading == true && tradeSignalReport == null,
            signalHorizon = signalHorizon,
            onSelectSignalHorizon = { nextHorizon ->
                signalHorizon = nextHorizon
                settingsStorage.putString("trading_signal_horizon", nextHorizon.code)
            },
            positionRiskProfile = positionRiskProfile,
            onSelectPositionRiskProfile = { nextProfile ->
                positionRiskProfile = nextProfile
                settingsStorage.putString("trading_position_risk_profile", nextProfile.code)
            },
            positionActionPlan = positionActionPlan,
            customPlanBudgetText = customPlanBudgetText,
            onCustomPlanBudgetTextChange = { customPlanBudgetText = it },
            dayTradeReport = dayTradeReport,
            isDayTradeLoading = (detail?.isLoading == true || technicalData?.isLoading == true) && dayTradeReport == null,
            detail = detail,
            referencePrice = referencePrice,
            monthlyAvgVolume = monthlyAvgVolume,
            technicalPoints = technicalData?.points.orEmpty(),
            srSummary = tradingSrSummary,
            nearestSupport = nearestSupportLevel,
            nearestResistance = nearestResistanceLevel,
            afterHoursData = afterHoursData,
            analystData = analystData,
            holdingPosition = holdingPosition,
            costMethod = costMethod,
            onSelectCostMethod = onSelectCostMethod,
            onAddTrade = onAddTrade,
            onOpenPortfolio = onOpenPortfolio,
            intradaySrMode = intradaySrMode,
            onSelectIntradaySrMode = { mode ->
                intradaySrMode = mode
                settingsStorage.putString("trading_intraday_sr_mode", mode.code)
            },
            usIntradayMode = usIntradayMode,
            onSelectUsIntradayMode = { mode ->
                usIntradayMode = mode
                settingsStorage.putString("trading_us_intraday_mode", mode.code)
            },
            recentTradesLimit = recentTradesLimit,
            onSelectRecentTradesLimit = { limit ->
                recentTradesLimit = limit
                settingsStorage.putString("trading_recent_trades_limit", limit.toString())
            },
            isTradingRefreshing = isTradingRefreshing,
            onRefreshTrading = onRefreshTrading,
            aiDiagnosis = aiDiagnosis,
            geminiModelId = geminiModelId,
            hasUserGeminiApiKey = hasUserGeminiApiKey,
            availableAiNewsCount = newsData?.items?.size ?: 0,
            aiDiagnosisNewsCount = aiDiagnosisNewsCount,
            onSelectAiDiagnosisNewsCount = onSelectAiDiagnosisNewsCount,
            hasHolding = !isMarketIndex && holdingPosition?.isOpen == true,
            onRunAiDiagnosis = { forceRefresh ->
                onRequestAiDiagnosis(tradeSignalReport, forceRefresh)
            },
            onOpenGeminiSettings = onOpenGeminiSettings,
            onBack = { onSelectAnalysisTab(null) },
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
                    if (isMarketIndex) {
                        Text(
                            text = displayName,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${if (effectiveIsTw) "台股大盤" else "美股大盤"} · $symbol",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (effectiveIsTw) {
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

            // Tabs: Market Index = 交易面 / 技術面 / 消息面; Stock = 交易面 / 技術面 / 基本面 / 消息面
            val tabs = if (isMarketIndex) {
                listOf(DetailTab.TRADING, DetailTab.TECHNICAL, DetailTab.NEWS)
            } else {
                listOf(DetailTab.TRADING, DetailTab.TECHNICAL, DetailTab.FUNDAMENTAL, DetailTab.NEWS)
            }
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
                        // 0. Scrollable Quick-Entry Bar for 買賣點 / 當沖 / AI診斷 (scrolls away naturally)
                        DetailQuickAnalysisBar(
                            isMarketIndex = isMarketIndex,
                            isTwMarket = effectiveIsTw,
                            tradeSignalReport = tradeSignalReport,
                            isSignalLoading = technicalData?.isLoading == true && tradeSignalReport == null,
                            dayTradeReport = dayTradeReport,
                            isDayTradeLoading = (detail?.isLoading == true || technicalData?.isLoading == true) && dayTradeReport == null,
                            aiDiagnosis = aiDiagnosis,
                            onSelectTab = { onSelectAnalysisTab(it) }
                        )

                        // 1. User Holding Summary (stocks only, placed at top and scrolls with content)
                        if (!isMarketIndex) {
                            DetailTradingHoldingCard(
                                symbol = symbol,
                                position = holdingPosition,
                                isTwMarket = effectiveIsTw,
                                costMethod = costMethod,
                                onSelectCostMethod = onSelectCostMethod,
                                isExpanded = holdingExpanded,
                                onToggleExpanded = {
                                    val next = !holdingExpanded
                                    holdingExpanded = next
                                    settingsStorage.putString("trading_holding_expanded", next.toString())
                                },
                                onAddTrade = onAddTrade,
                                onOpenPortfolio = onOpenPortfolio
                            )
                        }

                        // 2. Price Summary Card (精簡含內外盤／詳細含月平均量與最近支撐壓力)
                        val (freshestLivePrice, freshestLiveTime) = resolveFreshestLivePriceAndTime(detail, quote)
                        val effectiveQuote = if (quote != null && freshestLivePrice != null && freshestLivePrice > 0.0 &&
                            abs(quote.currentPrice - freshestLivePrice) > 0.0001
                        ) {
                            val prev = referencePrice?.takeIf { it > 0.0 }
                                ?: quote.previousClose.toDouble().takeIf { it > 0.0 }
                                ?: (quote.currentPrice - quote.change).takeIf { it > 0.0 }
                                ?: freshestLivePrice
                            val diff = freshestLivePrice - prev
                            val pct = if (prev > 0.0) (diff / prev) * 100.0 else 0.0
                            quote.copy(
                                currentPrice = freshestLivePrice,
                                change = diff,
                                percentChange = pct,
                                lastUpdated = freshestLiveTime?.takeIf { it.isNotBlank() } ?: quote.lastUpdated
                            )
                        } else {
                            quote
                        }
                        if (effectiveQuote != null && effectiveQuote.currentPrice >= 0.0) {
                            PriceSummaryCard(
                                quote = effectiveQuote,
                                detail = detail,
                                referencePrice = referencePrice,
                                monthlyAvgVolume = monthlyAvgVolume,
                                nearestSupport = nearestSupportLevel,
                                nearestResistance = nearestResistanceLevel,
                                isTwMarket = effectiveIsTw,
                                isMarketIndex = isMarketIndex,
                                isDetailed = showDetailedSummary,
                                onSetDetailed = { detailed ->
                                    showDetailedSummary = detailed
                                    settingsStorage.putString("trading_summary_detailed", detailed.toString())
                                }
                            )
                        }

                        // 3. Today's Intraday Price + VWAP + Volume Chart (今日走勢與均價)
                        val effectiveExtLabel = detail?.extendedSessionLabel ?: effectiveQuote?.afterHoursLabel
                        val effectiveExtPrice = detail?.extendedPrice ?: effectiveQuote?.afterHoursPrice
                        val effectiveExtChange = detail?.extendedChange ?: effectiveQuote?.afterHoursChange
                        val effectiveExtPct = detail?.extendedPercentChange ?: effectiveQuote?.afterHoursPercentChange
                        IntradayPriceVwapChartCard(
                            symbol = symbol,
                            points = detail?.intradayPoints.orEmpty(),
                            referencePrice = referencePrice,
                            regularClosePrice = detail?.regularClosePrice ?: freshestLivePrice,
                            currentPrice = freshestLivePrice,
                            officialAvgPrice = detail?.avgPrice?.takeIf { it > 0.0 },
                            liveTimeLabel = freshestLiveTime,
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
                            dayTradeOrbHigh = if (isMarketIndex) null else dayTradeReport?.orb15?.high,
                            dayTradeOrbLow = if (isMarketIndex) null else dayTradeReport?.orb15?.low,
                            dayTradePocPrice = if (isMarketIndex) null else dayTradeReport?.keyLevels?.pocPrice,
                            showDayTradeOverlay = if (isMarketIndex) false else showIntradayDayTradeOverlay,
                            onToggleDayTradeOverlay = { enabled ->
                                showIntradayDayTradeOverlay = enabled
                                settingsStorage.putString("trading_intraday_day_trade_overlay", enabled.toString())
                            },
                            isTwMarket = effectiveIsTw,
                            isLoading = detail?.isLoading == true,
                            isExpanded = intradayChartExpanded,
                            onToggleExpanded = { intradayChartExpanded = !intradayChartExpanded }
                        )

                        if (isMarketIndex) {
                            // Full Detailed Market Overview & Sector Performance inside Market Index Trading Tab
                            val activeBoard = if (effectiveIsTw) selectedTwSectorBoard else SectorBoard.US_SECTORS
                            val activeSectors = when (activeBoard) {
                                SectorBoard.TW_LISTED -> twListedSectors
                                SectorBoard.TW_OTC -> twOtcSectors
                                SectorBoard.US_SECTORS -> usSectors
                            }
                            HomeMarketOverviewCard(
                                isTwMarket = effectiveIsTw,
                                selectedBoard = activeBoard,
                                sectorsData = activeSectors,
                                twQuotes = if (effectiveIsTw) twIndexQuotes else emptyMap(),
                                usQuotes = if (!effectiveIsTw) usIndexQuotes else emptyMap(),
                                isExpanded = indexOverviewExpanded,
                                isDetailed = true,
                                allowDetailToggle = false,
                                onToggleExpanded = {
                                    val next = !indexOverviewExpanded
                                    indexOverviewExpanded = next
                                    settingsStorage.putString("index_detail_overview_expanded", next.toString())
                                },
                                onSelectTwBoard = onSelectTwSectorBoard
                            )
                        } else {
                            // 4. TW 5-Level Order Book (上下五檔委買委賣) - Only for TW Market
                            if (effectiveIsTw) {
                                TwOrderBookCard(
                                    orderBook = detail?.orderBook,
                                    referencePrice = referencePrice,
                                    isLoading = detail?.isLoading == true,
                                    isExpanded = orderBookExpanded,
                                    onToggleExpanded = { orderBookExpanded = !orderBookExpanded }
                                )
                            }

                            // 5. Recent Trades (前五筆 / 前十筆成交明細)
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

                            // 6. TW Intraday Price-Volume Distribution (分價量表) - Only for TW Market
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
                        }

                        if (!isMarketIndex) {
                            // 7. TW After-Hours Info (盤後資訊: 三大法人 / 主力進出 / 券商進出 / 行事曆)
                            if (effectiveIsTw) {
                                TwAfterHoursCard(
                                    afterHoursData = afterHoursData,
                                    isExpanded = afterHoursExpanded,
                                    onToggleExpanded = { afterHoursExpanded = !afterHoursExpanded },
                                    onOpenDetail = { activeAfterHoursDetailName = it.name }
                                )
                            }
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
                    // Scrollable Quick-Entry Bar on Technical / Fundamental / News tabs too
                    DetailQuickAnalysisBar(
                        isMarketIndex = isMarketIndex,
                        isTwMarket = effectiveIsTw,
                        tradeSignalReport = tradeSignalReport,
                        isSignalLoading = technicalData?.isLoading == true && tradeSignalReport == null,
                        dayTradeReport = dayTradeReport,
                        isDayTradeLoading = (detail?.isLoading == true || technicalData?.isLoading == true) && dayTradeReport == null,
                        aiDiagnosis = aiDiagnosis,
                        onSelectTab = { onSelectAnalysisTab(it) }
                    )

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
                                pricePoints = technicalData?.points.orEmpty(),
                                analystData = analystData,
                                currentPrice = quote?.currentPrice?.takeIf { it > 0.0 }
                            )
                        }

                        DetailTab.NEWS -> {
                            NewsTabContent(
                                newsData = newsData,
                                analystData = analystData,
                                currentPrice = quote?.currentPrice?.takeIf { it > 0.0 },
                                isTwMarket = effectiveIsTw,
                                isMarketIndex = isMarketIndex,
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
private fun DetailQuickAnalysisBar(
    isMarketIndex: Boolean,
    isTwMarket: Boolean,
    tradeSignalReport: TradeSignalReport?,
    isSignalLoading: Boolean,
    dayTradeReport: DayTradeReport?,
    isDayTradeLoading: Boolean,
    aiDiagnosis: AiDiagnosisResult?,
    onSelectTab: (TradingAnalysisTab) -> Unit
) {
    val bullColor = if (isTwMarket) Color(0xFFD32F2F) else Color(0xFF00897B)
    val bearColor = if (isTwMarket) Color(0xFF2E7D32) else Color(0xFFD32F2F)
    val neutralColor = Color(0xFF546E7A)

    val signalAccent = when (tradeSignalReport?.stance) {
        TradeActionStance.STRONG_BUY -> Color(0xFF00796B)
        TradeActionStance.BUY_ZONE -> Color(0xFF1565C0)
        TradeActionStance.HOLD_WAIT -> neutralColor
        TradeActionStance.REDUCE_ZONE -> Color(0xFFE65100)
        TradeActionStance.SELL_CAUTION -> Color(0xFFC62828)
        null -> MaterialTheme.colorScheme.primary
    }
    val signalSub = when {
        tradeSignalReport != null -> {
            val shortStance = when (tradeSignalReport.stance) {
                TradeActionStance.STRONG_BUY -> "買進區"
                TradeActionStance.BUY_ZONE -> "偏多"
                TradeActionStance.HOLD_WAIT -> "觀望"
                TradeActionStance.REDUCE_ZONE -> "減碼"
                TradeActionStance.SELL_CAUTION -> "警戒"
            }
            "${tradeSignalReport.compositeScore}分·$shortStance"
        }
        isSignalLoading -> "計算中"
        else -> "查看區間"
    }

    val dayTradeAccent = when (dayTradeReport?.direction) {
        DayTradeDirection.LONG_BIAS -> bullColor
        DayTradeDirection.SHORT_BIAS -> bearColor
        DayTradeDirection.NEUTRAL_WAIT -> neutralColor
        DayTradeDirection.AVOID -> Color(0xFFC62828)
        null -> Color(0xFFE65100)
    }
    val dayTradeSub = when {
        dayTradeReport != null -> {
            val shortDir = when (dayTradeReport.direction) {
                DayTradeDirection.LONG_BIAS -> "偏多"
                DayTradeDirection.SHORT_BIAS -> "偏空"
                DayTradeDirection.NEUTRAL_WAIT -> "觀望"
                DayTradeDirection.AVOID -> "不宜"
            }
            "$shortDir·${dayTradeReport.suitabilityScore}分"
        }
        isDayTradeLoading -> "分析中"
        else -> "短線雷達"
    }

    val aiAccent = when {
        aiDiagnosis == null || !aiDiagnosis.hasContent -> Color(0xFF6A1B9A)
        aiDiagnosis.verdict.contains("買") || aiDiagnosis.verdict.contains("多") || aiDiagnosis.verdict.contains("低") -> Color(0xFF00796B)
        aiDiagnosis.verdict.contains("減") || aiDiagnosis.verdict.contains("警") || aiDiagnosis.verdict.contains("空") -> Color(0xFFD84315)
        else -> Color(0xFF6A1B9A)
    }
    val aiSub = when {
        aiDiagnosis?.isLoading == true -> "診斷中..."
        aiDiagnosis?.hasContent == true -> aiDiagnosis.verdict.take(6).ifBlank { "已完成" }
        else -> "一鍵診斷"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DetailQuickAnalysisPill(
            title = "買賣點",
            subtitle = signalSub,
            accent = signalAccent,
            onClick = { onSelectTab(TradingAnalysisTab.TRADE_SIGNAL) },
            modifier = Modifier.weight(1f)
        )
        if (!isMarketIndex) {
            DetailQuickAnalysisPill(
                title = "當沖",
                subtitle = dayTradeSub,
                accent = dayTradeAccent,
                onClick = { onSelectTab(TradingAnalysisTab.DAY_TRADE) },
                modifier = Modifier.weight(1f)
            )
        }
        DetailQuickAnalysisPill(
            title = "AI診斷",
            subtitle = aiSub,
            accent = aiAccent,
            onClick = { onSelectTab(TradingAnalysisTab.AI_DIAGNOSIS) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DetailQuickAnalysisPill(
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = title,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = accent.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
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
    isMarketIndex: Boolean = false,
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
                        text = if (isMarketIndex) formatIndexPoints(quote.currentPrice) else "$${formatPriceText(quote.currentPrice)}",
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
                                    text = if (isMarketIndex) formatIndexPoints(extPrice) else "$${formatPriceText(extPrice)}",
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

            // Compact Section: 內盤量 / 外盤量 & 比例條 (台股個股或具內外盤量資料時直接顯示於精簡模式)
            if ((!isMarketIndex && isTwMarket) || detail?.innerVolume != null || detail?.outerVolume != null) {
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

internal fun formatPercent2Decimals(percent: Double): String {
    val scaled = (percent * 100.0).roundToLong()
    val whole = scaled / 100
    val frac = abs(scaled % 100)
    val fracStr = if (frac < 10) "0$frac" else "$frac"
    return "$whole.$fracStr%"
}

internal fun formatCompactShares(shares: Long): String {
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
internal fun TwOrderBookCard(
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
internal fun TwPriceVolumeCard(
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

internal fun formatPercentText(percent: Double): String {
    val tenths = (percent.coerceAtLeast(0.0) * 10.0).roundToLong()
    return "${tenths / 10}.${tenths % 10}%"
}

@Composable
internal fun RecentTradesCard(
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

internal fun trendColor(isPositive: Boolean, isTwMarket: Boolean): Color {
    return if (isTwMarket) {
        if (isPositive) Color(0xFFE53935) else Color(0xFF43A047)
    } else {
        if (isPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
    }
}

@Composable
internal fun priceColorAgainstRef(price: Double?, referencePrice: Double?, isTwMarket: Boolean): Color {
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
