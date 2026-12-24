package com.tendchen.stockpricepred

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class TradingAnalysisTab(val title: String) {
    TRADE_SIGNAL("買賣點"),
    DAY_TRADE("當沖"),
    AI_DIAGNOSIS("AI 診斷")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StockTradingAnalysisDetailScreen(
    symbol: String,
    displayName: String,
    quote: StockQuote?,
    isTwMarket: Boolean,
    isMarketIndex: Boolean,
    selectedTab: TradingAnalysisTab,
    onSelectTab: (TradingAnalysisTab) -> Unit,
    tradeSignalReport: TradeSignalReport?,
    isTradeSignalLoading: Boolean,
    signalHorizon: TradeSignalHorizon,
    onSelectSignalHorizon: (TradeSignalHorizon) -> Unit,
    positionRiskProfile: PositionRiskProfile = PositionRiskProfile.BALANCED,
    onSelectPositionRiskProfile: (PositionRiskProfile) -> Unit = {},
    positionActionPlan: PositionActionPlan? = null,
    customPlanBudgetText: String = "",
    onCustomPlanBudgetTextChange: (String) -> Unit = {},
    dayTradeReport: DayTradeReport?,
    isDayTradeLoading: Boolean,
    detail: StockDetail? = null,
    referencePrice: Double? = null,
    monthlyAvgVolume: Long? = null,
    technicalPoints: List<TechnicalPoint> = emptyList(),
    srSummary: SupportResistanceSummary? = null,
    nearestSupport: NearestSrLevel? = null,
    nearestResistance: NearestSrLevel? = null,
    afterHoursData: AfterHoursData? = null,
    analystData: AnalystInsightsData? = null,
    holdingPosition: StockPositionSummary? = null,
    costMethod: PortfolioCostMethod = PortfolioCostMethod.NET_BREAKEVEN,
    onSelectCostMethod: ((PortfolioCostMethod) -> Unit)? = null,
    onAddTrade: (TradeType) -> Unit = {},
    onOpenPortfolio: () -> Unit = {},
    intradaySrMode: IntradaySrDisplayMode = IntradaySrDisplayMode.NEAR,
    onSelectIntradaySrMode: (IntradaySrDisplayMode) -> Unit = {},
    usIntradayMode: UsIntradaySessionMode = UsIntradaySessionMode.ALL,
    onSelectUsIntradayMode: (UsIntradaySessionMode) -> Unit = {},
    recentTradesLimit: Int = 10,
    onSelectRecentTradesLimit: (Int) -> Unit = {},
    isTradingRefreshing: Boolean = false,
    onRefreshTrading: () -> Unit = {},
    aiDiagnosis: AiDiagnosisResult?,
    geminiModelId: String,
    hasUserGeminiApiKey: Boolean,
    availableAiNewsCount: Int,
    aiDiagnosisNewsCount: Int,
    onSelectAiDiagnosisNewsCount: ((Int) -> Unit)?,
    hasHolding: Boolean,
    onRunAiDiagnosis: (forceRefresh: Boolean) -> Unit,
    onOpenGeminiSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlatformBackHandler(enabled = true, onBack = onBack)

    val tabs = if (isMarketIndex) {
        listOf(TradingAnalysisTab.TRADE_SIGNAL, TradingAnalysisTab.AI_DIAGNOSIS)
    } else {
        listOf(TradingAnalysisTab.TRADE_SIGNAL, TradingAnalysisTab.DAY_TRADE, TradingAnalysisTab.AI_DIAGNOSIS)
    }
    val effectiveTab = if (selectedTab in tabs) selectedTab else TradingAnalysisTab.TRADE_SIGNAL

    val signalScrollState = rememberScrollState()
    val dayTradeScrollState = rememberScrollState()
    val aiScrollState = rememberScrollState()

    val stockTitle = if (displayName != symbol) displayName else symbol
    val stockSubtitle = if (isMarketIndex) {
        "${if (isTwMarket) "台股大盤" else "美股大盤"} · $symbol"
    } else if (displayName != symbol) {
        symbol
    } else if (isTwMarket) {
        "台股"
    } else {
        quote?.companyName?.takeIf { it.isNotBlank() && !it.equals(symbol, ignoreCase = true) }.orEmpty()
    }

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
                        contentDescription = "返回上一頁"
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stockTitle,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (stockSubtitle.isNotBlank()) {
                        Text(
                            text = stockSubtitle,
                            fontSize = 12.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Live price & change badge on the right for reference while reading details
                if (quote != null && quote.currentPrice > 0.0) {
                    val isUp = quote.change > 0.0
                    val isDown = quote.change < 0.0
                    val priceColor = when {
                        isUp -> if (isTwMarket) Color(0xFFD32F2F) else Color(0xFF00897B)
                        isDown -> if (isTwMarket) Color(0xFF2E7D32) else Color(0xFFD32F2F)
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    val sign = if (quote.percentChange > 0.0) "+" else ""
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text(
                            text = formatPortfolioUnitPrice(quote.currentPrice, isTwMarket),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = priceColor,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "$sign${formatOneDecimal(quote.percentChange)}%",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = priceColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // 3-Tab Switcher: 買賣點 / 當沖 / AI 診斷
            PrimaryTabRow(
                selectedTabIndex = tabs.indexOf(effectiveTab).coerceAtLeast(0),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEach { tab ->
                    Tab(
                        selected = effectiveTab == tab,
                        onClick = { onSelectTab(tab) },
                        text = {
                            Text(
                                text = tab.title,
                                fontSize = 14.sp,
                                fontWeight = if (effectiveTab == tab) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            when (effectiveTab) {
                TradingAnalysisTab.TRADE_SIGNAL -> {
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
                                .verticalScroll(signalScrollState)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            TradeSignalDetailTabContent(
                                symbol = symbol,
                                isMarketIndex = isMarketIndex,
                                quote = quote,
                                detail = detail,
                                monthlyAvgVolume = monthlyAvgVolume,
                                technicalPoints = technicalPoints,
                                srSummary = srSummary,
                                nearestSupport = nearestSupport,
                                nearestResistance = nearestResistance,
                                afterHoursData = afterHoursData,
                                analystData = analystData,
                                holdingPosition = holdingPosition,
                                costMethod = costMethod,
                                onSelectCostMethod = onSelectCostMethod,
                                onAddTrade = onAddTrade,
                                onOpenPortfolio = onOpenPortfolio,
                                report = tradeSignalReport,
                                isLoading = isTradeSignalLoading,
                                isTwMarket = isTwMarket,
                                horizon = signalHorizon,
                                onSelectHorizon = onSelectSignalHorizon,
                                positionRiskProfile = positionRiskProfile,
                                onSelectPositionRiskProfile = onSelectPositionRiskProfile,
                                positionActionPlan = positionActionPlan,
                                customPlanBudgetText = customPlanBudgetText,
                                onCustomPlanBudgetTextChange = onCustomPlanBudgetTextChange
                            )
                        }
                    }
                }

                TradingAnalysisTab.DAY_TRADE -> {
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
                                .verticalScroll(dayTradeScrollState)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            DayTradeDetailTabContent(
                                symbol = symbol,
                                quote = quote,
                                detail = detail,
                                referencePrice = referencePrice,
                                monthlyAvgVolume = monthlyAvgVolume,
                                srSummary = srSummary,
                                nearestSupport = nearestSupport,
                                nearestResistance = nearestResistance,
                                intradaySrMode = intradaySrMode,
                                onSelectIntradaySrMode = onSelectIntradaySrMode,
                                usIntradayMode = usIntradayMode,
                                onSelectUsIntradayMode = onSelectUsIntradayMode,
                                recentTradesLimit = recentTradesLimit,
                                onSelectRecentTradesLimit = onSelectRecentTradesLimit,
                                report = dayTradeReport,
                                isLoading = isDayTradeLoading,
                                isTwMarket = isTwMarket
                            )
                        }
                    }
                }

                TradingAnalysisTab.AI_DIAGNOSIS -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(aiScrollState)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        AiDiagnosisDetailTabContent(
                            diagnosis = aiDiagnosis,
                            geminiModelId = geminiModelId,
                            hasUserApiKey = hasUserGeminiApiKey,
                            newsCount = availableAiNewsCount,
                            maxNewsCount = aiDiagnosisNewsCount,
                            onSelectMaxNewsCount = onSelectAiDiagnosisNewsCount,
                            hasHolding = hasHolding,
                            onRunDiagnosis = onRunAiDiagnosis,
                            onOpenGeminiSettings = onOpenGeminiSettings
                        )
                    }
                }
            }
        }
    }
}
