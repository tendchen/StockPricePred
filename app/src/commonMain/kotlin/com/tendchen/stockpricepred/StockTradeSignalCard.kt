package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Market-aware Buy/Sell signal palette:
 * - TW convention: Red = Bullish / Buy (漲/買), Neutral Slate = Wait (觀望), Green = Bearish / Sell / Stop (跌/賣/停損)
 * - US convention: Green = Bullish / Buy (漲/買), Neutral Slate = Wait (觀望), Red = Bearish / Sell / Stop (跌/賣/停損)
 */
internal val tradeNeutralColor: Color = Color(0xFF546E7A)

internal fun tradeBullColor(isTwMarket: Boolean): Color =
    if (isTwMarket) Color(0xFFD32F2F) else Color(0xFF00897B)

internal fun tradeSoftBullColor(isTwMarket: Boolean): Color =
    if (isTwMarket) Color(0xFFE53935) else Color(0xFF2E7D32)

internal fun tradeBearColor(isTwMarket: Boolean): Color =
    if (isTwMarket) Color(0xFF2E7D32) else Color(0xFFD32F2F)

internal fun tradeStrongBearColor(isTwMarket: Boolean): Color =
    if (isTwMarket) Color(0xFF1B5E20) else Color(0xFFB71C1C)

internal fun tradeStanceColor(stance: TradeActionStance?, isTwMarket: Boolean): Color = when (stance) {
    TradeActionStance.STRONG_BUY -> tradeBullColor(isTwMarket)
    TradeActionStance.BUY_ZONE -> tradeSoftBullColor(isTwMarket)
    TradeActionStance.HOLD_WAIT -> tradeNeutralColor
    TradeActionStance.REDUCE_ZONE -> tradeBearColor(isTwMarket)
    TradeActionStance.SELL_CAUTION -> tradeStrongBearColor(isTwMarket)
    null -> tradeNeutralColor
}

internal fun tradeStanceShortLabel(stance: TradeActionStance): String = when (stance) {
    TradeActionStance.STRONG_BUY -> "買點"
    TradeActionStance.BUY_ZONE -> "偏多買"
    TradeActionStance.HOLD_WAIT -> "觀望"
    TradeActionStance.REDUCE_ZONE -> "賣點"
    TradeActionStance.SELL_CAUTION -> "警戒賣"
}

internal fun radarAlertColor(
    alertType: RadarAlertType,
    stance: TradeActionStance? = null,
    isTwMarket: Boolean
): Color = when (alertType) {
    RadarAlertType.BUY_TRIGGERED -> tradeBullColor(isTwMarket)
    RadarAlertType.DAY_TRADE_BUY -> tradeBullColor(isTwMarket)
    RadarAlertType.SELL_TRIGGERED -> tradeBearColor(isTwMarket)
    RadarAlertType.STOP_TRIGGERED -> tradeStrongBearColor(isTwMarket)
    RadarAlertType.NONE -> tradeStanceColor(stance, isTwMarket)
}

/**
 * Compact key-info summary card displayed in the Trading tab.
 * Tapping the card opens the 3-tab Trading Analysis Detail Screen on the 買賣點 tab.
 */
@Composable
internal fun DetailTradeSignalSummaryCard(
    report: TradeSignalReport?,
    isLoading: Boolean,
    isTwMarket: Boolean,
    horizon: TradeSignalHorizon,
    onOpenDetail: () -> Unit,
    positionPlan: PositionActionPlan? = null,
    modifier: Modifier = Modifier
) {
    val buyColor = tradeBullColor(isTwMarket)
    val sellColor = tradeBearColor(isTwMarket)
    val stopColor = tradeStrongBearColor(isTwMarket)
    val neutralColor = tradeNeutralColor

    val stanceColor = tradeStanceColor(report?.stance, isTwMarket)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenDetail),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "買賣點與風報比",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = horizon.label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    if (report != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = stanceColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${report.stance.label} · ${report.compositeScore}分",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = stanceColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "詳細",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "查看買賣點詳細分析",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (report == null) {
                Text(
                    text = if (isLoading) "正在載入歷史K線與支撐壓力，計算買賣區間中…" else "目前K線資料不足，點擊查看說明。",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                val plan = report.pricePlan
                val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }
                val rr = plan.currentRiskReward
                val rrColor = when {
                    rr == null -> neutralColor
                    rr >= 2.0 -> buyColor
                    rr >= 1.3 -> neutralColor
                    else -> sellColor
                }

                // Compact 4-column key-levels strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TradeSignalMiniMetric(
                        label = "買進觀察",
                        value = fmt(plan.buyZoneHigh),
                        valueColor = buyColor,
                        modifier = Modifier.weight(1f)
                    )
                    TradeSignalMiniMetric(
                        label = "目標1",
                        value = fmt(plan.target1),
                        valueColor = sellColor,
                        modifier = Modifier.weight(1f)
                    )
                    TradeSignalMiniMetric(
                        label = "停損參考",
                        value = fmt(plan.stopLoss),
                        valueColor = stopColor,
                        modifier = Modifier.weight(1f)
                    )
                    TradeSignalMiniMetric(
                        label = "風報比",
                        value = rr?.let { "${formatOneDecimal(it)}x" } ?: "--",
                        valueColor = rrColor,
                        modifier = Modifier.weight(0.85f)
                    )
                }

                // 1-line holding / concrete position action digest
                val advice = report.holdingAdvice
                val digestSeverity = positionPlan?.primarySeverity ?: advice.severity
                val digestTag = positionPlan?.let { "${it.profile.label}劇本" } ?: advice.tag
                val digestText = positionPlan?.summaryOneLiner ?: advice.headline
                val adviceColor = when (digestSeverity) {
                    HoldingAdviceSeverity.POSITIVE -> buyColor
                    HoldingAdviceSeverity.NEUTRAL -> neutralColor
                    HoldingAdviceSeverity.WARNING -> sellColor
                    HoldingAdviceSeverity.DANGER -> stopColor
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = adviceColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = digestTag,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = adviceColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = digestText,
                        fontSize = 12.sp,
                        fontWeight = if (positionPlan != null) FontWeight.Medium else FontWeight.Normal,
                        color = if (positionPlan != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun TradeSignalMiniMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color.Gray,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Full detailed 買賣點 tab content displayed inside StockTradingAnalysisDetailScreen.
 */
@Composable
internal fun TradeSignalDetailTabContent(
    symbol: String,
    isMarketIndex: Boolean,
    quote: StockQuote?,
    detail: StockDetail?,
    monthlyAvgVolume: Long?,
    technicalPoints: List<TechnicalPoint>,
    srSummary: SupportResistanceSummary?,
    nearestSupport: NearestSrLevel?,
    nearestResistance: NearestSrLevel?,
    afterHoursData: AfterHoursData?,
    analystData: AnalystInsightsData?,
    holdingPosition: StockPositionSummary?,
    costMethod: PortfolioCostMethod,
    onSelectCostMethod: ((PortfolioCostMethod) -> Unit)?,
    onAddTrade: (TradeType) -> Unit,
    onOpenPortfolio: () -> Unit,
    report: TradeSignalReport?,
    isLoading: Boolean,
    isTwMarket: Boolean,
    horizon: TradeSignalHorizon,
    onSelectHorizon: (TradeSignalHorizon) -> Unit,
    positionRiskProfile: PositionRiskProfile = PositionRiskProfile.BALANCED,
    onSelectPositionRiskProfile: (PositionRiskProfile) -> Unit = {},
    positionActionPlan: PositionActionPlan? = null,
    customPlanBudgetText: String = "",
    onCustomPlanBudgetTextChange: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val settingsStorage = remember { SettingsStorage() }
    var showFactorDetails by remember { mutableStateOf(true) }
    var holdingExpanded by remember {
        mutableStateOf(settingsStorage.getString("trade_signal_holding_expanded", "true") != "false")
    }

    val buyColor = tradeBullColor(isTwMarket)
    val sellColor = tradeBearColor(isTwMarket)
    val stopColor = tradeStrongBearColor(isTwMarket)
    val neutralColor = tradeNeutralColor

    val stanceColor = tradeStanceColor(report?.stance, isTwMarket)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Collapsible Buy/Sell Operation Guide (persisted in SettingsStorage)
        TradeSignalGuideCard()

        // 2. Holding Summary Card (stocks only — compare cost basis directly with buy/sell levels)
        if (!isMarketIndex) {
            DetailTradingHoldingCard(
                symbol = symbol,
                position = holdingPosition,
                isTwMarket = isTwMarket,
                costMethod = costMethod,
                onSelectCostMethod = onSelectCostMethod,
                isExpanded = holdingExpanded,
                onToggleExpanded = {
                    val next = !holdingExpanded
                    holdingExpanded = next
                    settingsStorage.putString("trade_signal_holding_expanded", next.toString())
                },
                onAddTrade = onAddTrade,
                onOpenPortfolio = onOpenPortfolio
            )
        }

        // 2.5 Concrete Position Action Plan Card (Price × Shares Playbook for individual stocks)
        if (!isMarketIndex && positionActionPlan != null) {
            PositionActionPlanCard(
                plan = positionActionPlan,
                riskProfile = positionRiskProfile,
                onSelectRiskProfile = onSelectPositionRiskProfile,
                customBudgetText = customPlanBudgetText,
                onCustomBudgetTextChange = onCustomPlanBudgetTextChange
            )
        }

        // 3. Core Buy/Sell Zone & Risk-Reward Analysis Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "買賣點與風報比分析",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
                if (report != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = stanceColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${report.stance.label} · ${report.compositeScore}分",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = stanceColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                } else if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            if (report == null) {
                Text(
                    text = if (isLoading) "正在載入歷史K線與支撐壓力，計算買賣區間中…" else "目前K線資料不足，暫無法計算買賣點與風報比。",
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            } else {
                val plan = report.pricePlan
                val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }

                // Row 1: Horizon toggle (短線 / 波段) + Stance Subtitle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TradeSignalHorizon.entries.forEach { option ->
                            val selected = option == horizon
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onSelectHorizon(option) }
                            ) {
                                Text(
                                    text = option.label,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    Text(
                        text = report.stance.subtitle,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                // Row 2: Visual Price Zone Bar (Stop-Loss <-> Buy Zone <-> Current <-> Sell/Target)
                PriceZoneRangeBar(
                    plan = plan,
                    isTwMarket = isTwMarket,
                    buyColor = buyColor,
                    sellColor = sellColor,
                    stopColor = stopColor
                )

                // Row 3 & 4: Balanced 2x2 Price Levels & Risk-Reward Grid
                val buyRangeText = formatSignalPriceRange(plan.buyZoneLow, plan.buyZoneHigh, isTwMarket)
                val rr = plan.currentRiskReward
                val rrColor = when {
                    rr == null -> neutralColor
                    rr >= 2.0 -> buyColor
                    rr >= 1.3 -> neutralColor
                    else -> sellColor
                }
                val pbRr = plan.pullbackRiskReward
                val rrSubText = if (!plan.inBuyZone && pbRr != null && (rr == null || pbRr > rr + 0.35)) {
                    "拉回買區可達 ${formatOneDecimal(pbRr)}x"
                } else {
                    "上檔 +${formatOneDecimal(plan.upsidePct)}% / 風險 -${formatOneDecimal(plan.downsideRiskPct)}%"
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PriceZoneTile(
                            title = if (plan.inBuyZone) "買進觀察區 · 現價區內" else "買進觀察區",
                            mainText = buyRangeText,
                            subText = plan.supportRefCode?.let { "依 $it 支撐帶估算" } ?: "依 14日波動估算",
                            accentColor = buyColor,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        PriceZoneTile(
                            title = if (plan.inSellZone) "賣出／停利 · 近壓力" else "賣出／停利目標",
                            mainText = "${fmt(plan.target1)} (+${formatOneDecimal(plan.upsidePct)}%)",
                            subText = "目標2 ${fmt(plan.target2)} (+${formatOneDecimal(plan.target2UpsidePct)}%)",
                            accentColor = sellColor,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PriceZoneTile(
                            title = "防守／停損參考",
                            mainText = fmt(plan.stopLoss),
                            subText = "下檔風險 -${formatOneDecimal(plan.downsideRiskPct)}%",
                            accentColor = stopColor,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        PriceZoneTile(
                            title = "現價風報比 (R/R)",
                            mainText = rr?.let { "${formatOneDecimal(it)}x" } ?: "--",
                            subText = rrSubText,
                            accentColor = rrColor,
                            mainColor = rrColor,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }

                // Row 4.5: Dow Theory & Elliott Wave Structural Inference
                report.dowWaveAnalysis?.let { dowWave ->
                    DowWaveStructureCard(
                        analysis = dowWave,
                        isTwMarket = isTwMarket
                    )
                }

                // Row 5: Holding-Aware (or Flat) Action Advice (shown for indices or fallback when PositionActionPlanCard isn't shown)
                if (isMarketIndex || positionActionPlan == null) {
                    val advice = report.holdingAdvice
                    val adviceColor = when (advice.severity) {
                        HoldingAdviceSeverity.POSITIVE -> buyColor
                        HoldingAdviceSeverity.NEUTRAL -> neutralColor
                        HoldingAdviceSeverity.WARNING -> sellColor
                        HoldingAdviceSeverity.DANGER -> stopColor
                    }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = adviceColor.copy(alpha = 0.08f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = adviceColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = advice.tag,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = adviceColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = advice.headline,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = advice.detail,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }

                // Row 6: Key Highlights
                if (report.keyHighlights.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        report.keyHighlights.forEach { bullet ->
                            Text(
                                text = "• $bullet",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                // Row 7: Six-Factor Breakdown
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showFactorDetails = !showFactorDetails }
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (showFactorDetails) "收合六維度評分明細" else "展開六維度評分明細（位階／趨勢／道氏波浪／動能／回測／籌碼）",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (showFactorDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                AnimatedVisibility(visible = showFactorDetails) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        report.factors.forEach { factor ->
                            FactorScoreRow(factor = factor, isTwMarket = isTwMarket)
                        }
                    }
                }

                Text(
                    text = "※ 量化規則引擎綜合支撐壓力、均線、道氏／波浪結構、RSI/KD、歷史回測與籌碼／分析師共識計算，僅供研究參考，不構成投資建議。",
                    fontSize = 10.5.sp,
                    color = Color.Gray,
                    lineHeight = 14.sp
                )
            }
        }
        }

        // 4. Recent Daily Trend Chart with Buy Zone, Target 1/2, Stop-Loss & Holding Cost Overlay
        if (technicalPoints.size >= 5) {
            TradeSignalPriceChartCard(
                points = technicalPoints,
                plan = report?.pricePlan,
                horizon = horizon,
                holdingCost = if (!isMarketIndex && holdingPosition?.isOpen == true) {
                    holdingPosition.averageCost.takeIf { it > 0.0 }
                } else {
                    null
                },
                isTwMarket = isTwMarket
            )
        }

        // 5. Technical Indicators (MA5/20, RSI, KD, 52W Range, Volume) + Chips / Analyst Consensus
        TradeSignalContextCard(
            quote = quote,
            detail = detail,
            monthlyAvgVolume = monthlyAvgVolume,
            technicalPoints = technicalPoints,
            afterHoursData = if (isMarketIndex) null else afterHoursData,
            analystData = if (isMarketIndex) null else analystData,
            isTwMarket = isTwMarket
        )

        // 6. Support & Resistance Quick Reference (Short / Medium / Long)
        DayTradeSupportResistanceCard(
            srSummary = srSummary,
            nearestSupport = nearestSupport,
            nearestResistance = nearestResistance,
            isTwMarket = isTwMarket
        )

        // 7. 5-Year Same-Month Stock Price & Return Seasonality Chart (近五年同月漲跌幅輔助買賣點判斷)
        if (technicalPoints.size >= 20) {
            FiveYearMonthlyPriceCard(
                pricePoints = technicalPoints,
                isTwMarket = isTwMarket,
                initiallyExpanded = true,
                collapsible = true
            )
        }
    }
}

@Composable
private fun TradeSignalGuideCard() {
    val settingsStorage = remember { SettingsStorage() }
    var isExpanded by remember {
        mutableStateOf(settingsStorage.getString("trade_signal_guide_expanded", "false") == "true")
    }
    val buyColor = Color(0xFF00897B)
    val blueColor = Color(0xFF1E88E5)
    val purpleColor = Color(0xFF6A1B9A)
    val warnColor = Color(0xFFC62828)

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val next = !isExpanded
                        isExpanded = next
                        settingsStorage.putString("trade_signal_guide_expanded", next.toString())
                    }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = buyColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "指南",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = buyColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "買賣點與風報比操作說明",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isExpanded) "收合" else "展開",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "收合買賣點操作說明" else "展開買賣點操作說明",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    TradeGuideSection(
                        title = "1. 先切對操作週期：短線 vs 波段",
                        accentColor = blueColor
                    ) {
                        Text(
                            text = "• 短線：採用近 30 日支撐壓力＋較緊停損（0.65×ATR14），適合數日～2 週操作。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• 波段：採用近 120 日支撐壓力＋較寬停損（1.0×ATR14），適合數週～數月佈局，不易被短線雜訊洗掉。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TradeGuideSection(
                        title = "2. 看懂四大價位與風報比 (R/R)",
                        accentColor = buyColor
                    ) {
                        Text(
                            text = "• 買進觀察區：貼近下方支撐帶，現價回測落入區間時進場勝率與成本優勢最高，未落入時寧等拉回、少追高。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• 目標 1／目標 2：對應上方壓力帶，可採分批停利（到目標 1 先出部分，其餘拉高移動停利拚目標 2）。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• 防守／停損參考：跌破代表原支撐結構破壞，應嚴守紀律停損控險。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• 現價風報比：≥ 2.0x 具明顯進場優勢、1.3x–2.0x 可分批試單、< 1.3x 追價不划算（請參考副標「拉回買區可達幾倍」）。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    TradeGuideSection(
                        title = "3. 確認結構、籌碼與多維度共鳴",
                        accentColor = purpleColor
                    ) {
                        Text(
                            text = "• 道氏／波浪結構：優先順著多頭結構（高點更高、低點更高）於回檔承接，避免在明確空頭結構盲目抄底。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• 六維度評分＋佐證：檢視位階、均線、RSI/KD、52 週高低位階與法人籌碼／分析師目標價是否同向支持。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = warnColor.copy(alpha = 0.08f)
                    ) {
                        Text(
                            text = "⚠ 紀律原則：對照上方「我的持股」成本與移動停利建議，分批進出場並於進場前設定好防守停損。本說明僅供研究參考，非投資建議。",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = warnColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TradeGuideSection(
    title: String,
    accentColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = accentColor.copy(alpha = 0.06f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            content()
        }
    }
}

@Composable
private fun TradeSignalPriceChartCard(
    points: List<TechnicalPoint>,
    plan: TradePricePlan?,
    horizon: TradeSignalHorizon,
    holdingCost: Double?,
    isTwMarket: Boolean
) {
    var isExpanded by remember { mutableStateOf(true) }
    val lookback = if (horizon == TradeSignalHorizon.SHORT) 60 else 120
    val visible = remember(points, lookback) { points.takeLast(lookback) }
    if (visible.size < 5) return

    val lastDateKey = visible.lastOrNull()?.date.orEmpty()
    var selectedIndex by remember(horizon, visible.size, lastDateKey) { mutableStateOf<Int?>(null) }
    var chartWidthPx by remember { mutableStateOf(1f) }
    val pointCountState = rememberUpdatedState(visible.size)

    fun mapTouchXToIndex(x: Float, widthPx: Float, count: Int): Int {
        if (count <= 1 || widthPx <= 0f) return 0
        val ratio = (x / widthPx).coerceIn(0f, 1f)
        return (ratio * (count - 1)).roundToInt().coerceIn(0, count - 1)
    }

    val activeIndex = (selectedIndex ?: visible.lastIndex).coerceIn(0, visible.lastIndex)
    val activePoint = visible[activeIndex]
    val prevClose = visible.getOrNull(activeIndex - 1)?.close
    val dayChangePct = if (prevClose != null && prevClose > 0.0) {
        ((activePoint.close - prevClose) / prevClose) * 100.0
    } else null

    val priceColor = MaterialTheme.colorScheme.primary
    val ma5Color = Color(0xFFFB8C00)
    val ma20Color = Color(0xFF7E57C2)
    val buyColor = tradeBullColor(isTwMarket)
    val targetColor = tradeBearColor(isTwMarket)
    val stopColor = tradeStrongBearColor(isTwMarket)
    val costColor = Color(0xFF8E24AA)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { isExpanded = !isExpanded }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "日線走勢與買賣區間圖",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = "近${visible.size}交易日",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "收合走勢圖" else "展開走勢圖",
                    tint = Color.Gray,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // Interactive Readout Box (updates live when tapping or sliding horizontally)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Top row: Selected date + daily change% + zone status + reset chip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = activePoint.date,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    if (dayChangePct != null) {
                                        val chgColor = when {
                                            dayChangePct > 0.0 -> trendColor(isPositive = true, isTwMarket = isTwMarket)
                                            dayChangePct < 0.0 -> trendColor(isPositive = false, isTwMarket = isTwMarket)
                                            else -> Color.Gray
                                        }
                                        val sign = if (dayChangePct > 0.0) "+" else ""
                                        Text(
                                            text = "$sign${formatOneDecimal(dayChangePct)}%",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = chgColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    if (plan != null) {
                                        val zoneTag: Pair<String, Color>? = when {
                                            activePoint.close <= plan.stopLoss -> "破停損" to stopColor
                                            activePoint.close in plan.buyZoneLow..plan.buyZoneHigh -> "買區內" to buyColor
                                            activePoint.close >= plan.target2 -> "達目標2" to targetColor
                                            activePoint.close >= plan.target1 -> "達目標1" to targetColor
                                            else -> null
                                        }
                                        if (zoneTag != null) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = zoneTag.second.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = zoneTag.first,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = zoneTag.second,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }

                                if (selectedIndex != null) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { selectedIndex = null }
                                    ) {
                                        Text(
                                            text = "回最新",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                } else {
                                    Text(
                                        text = "點擊或左右滑動查價",
                                        fontSize = 10.sp,
                                        color = Color.Gray,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            // Row 1: 收盤 / 5MA / 20MA (+ OHLC compact line)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ChartReadoutItem(
                                    label = "收盤",
                                    value = fmt(activePoint.close),
                                    color = priceColor,
                                    modifier = Modifier.weight(1f)
                                )
                                ChartReadoutItem(
                                    label = "5MA",
                                    value = activePoint.ma5?.let { fmt(it) } ?: "-",
                                    color = ma5Color,
                                    modifier = Modifier.weight(1f)
                                )
                                ChartReadoutItem(
                                    label = "20MA",
                                    value = activePoint.ma20?.let { fmt(it) } ?: "-",
                                    color = ma20Color,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Text(
                                text = "開 ${fmt(activePoint.open)}  高 ${fmt(activePoint.high)}  低 ${fmt(activePoint.low)}" +
                                    (holdingCost?.let { "  ·  成本 ${fmt(it)}" }.orEmpty()),
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Row 2: 買區 / 目標 / 停損 exact prices & range
                            if (plan != null) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ChartReadoutItem(
                                        label = "買區",
                                        value = formatSignalPriceRange(plan.buyZoneLow, plan.buyZoneHigh, isTwMarket),
                                        color = buyColor,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                    ChartReadoutItem(
                                        label = "目標 1 / 2",
                                        value = "${fmt(plan.target1)} / ${fmt(plan.target2)}",
                                        color = targetColor,
                                        modifier = Modifier.weight(1.3f)
                                    )
                                    ChartReadoutItem(
                                        label = "停損",
                                        value = fmt(plan.stopLoss),
                                        color = stopColor,
                                        modifier = Modifier.weight(0.85f)
                                    )
                                }
                            }
                        }
                    }

                    // Legend row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ChartLegendDot("收盤", priceColor)
                        ChartLegendDot("5MA", ma5Color)
                        ChartLegendDot("20MA", ma20Color)
                        if (plan != null) {
                            ChartLegendDot("買區", buyColor)
                            ChartLegendDot("目標", targetColor)
                            ChartLegendDot("停損", stopColor)
                        }
                        if (holdingCost != null) {
                            ChartLegendDot("成本", costColor)
                        }
                    }

                    // Price bounds (include price curve + plan levels + holding cost if reasonable)
                    val curveMin = visible.minOf { min(it.low, it.close) }
                    val curveMax = visible.maxOf { max(it.high, it.close) }
                    var minY = curveMin
                    var maxY = curveMax
                    if (plan != null) {
                        minY = min(minY, min(plan.stopLoss, plan.buyZoneLow))
                        maxY = max(maxY, plan.target1)
                        if (plan.target2 <= curveMax * 1.35) {
                            maxY = max(maxY, plan.target2)
                        }
                    }
                    if (holdingCost != null && holdingCost in (curveMin * 0.65)..(curveMax * 1.35)) {
                        minY = min(minY, holdingCost)
                        maxY = max(maxY, holdingCost)
                    }
                    val span = (maxY - minY).coerceAtLeast(curveMax * 0.02)
                    val paddedMin = minY - span * 0.06
                    val paddedMax = maxY + span * 0.06
                    val paddedSpan = (paddedMax - paddedMin).coerceAtLeast(0.01)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(195.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .onSizeChanged { size ->
                                    if (size.width > 0) chartWidthPx = size.width.toFloat()
                                }
                                .pointerInput(horizon, lastDateKey) {
                                    detectTapGestures { offset ->
                                        selectedIndex = mapTouchXToIndex(offset.x, chartWidthPx, pointCountState.value)
                                    }
                                }
                                .pointerInput(horizon, lastDateKey) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { offset ->
                                            selectedIndex = mapTouchXToIndex(offset.x, chartWidthPx, pointCountState.value)
                                        },
                                        onHorizontalDrag = { change, _ ->
                                            change.consume()
                                            selectedIndex = mapTouchXToIndex(change.position.x, chartWidthPx, pointCountState.value)
                                        }
                                    )
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            fun mapX(i: Int): Float = if (visible.size <= 1) w / 2f else (i.toFloat() / (visible.size - 1)) * w
                            fun mapY(v: Double): Float = h - (((v - paddedMin) / paddedSpan).toFloat().coerceIn(0f, 1f) * h)

                            // Horizontal grid lines
                            for (g in 0..3) {
                                val gy = h * (g / 3f)
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, gy),
                                    end = Offset(w, gy),
                                    strokeWidth = 0.8.dp.toPx()
                                )
                            }

                            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

                            // Buy Zone band + Target1/Target2 + StopLoss
                            if (plan != null) {
                                val buyTopY = mapY(plan.buyZoneHigh)
                                val buyBotY = mapY(plan.buyZoneLow)
                                drawRect(
                                    color = buyColor.copy(alpha = 0.14f),
                                    topLeft = Offset(0f, buyTopY),
                                    size = Size(w, (buyBotY - buyTopY).coerceAtLeast(2f))
                                )
                                drawLine(
                                    color = buyColor.copy(alpha = 0.7f),
                                    start = Offset(0f, buyTopY),
                                    end = Offset(w, buyTopY),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = dash
                                )

                                val t1Y = mapY(plan.target1)
                                drawLine(
                                    color = targetColor.copy(alpha = 0.85f),
                                    start = Offset(0f, t1Y),
                                    end = Offset(w, t1Y),
                                    strokeWidth = 1.2.dp.toPx(),
                                    pathEffect = dash
                                )

                                if (plan.target2 <= paddedMax) {
                                    val t2Y = mapY(plan.target2)
                                    drawLine(
                                        color = targetColor.copy(alpha = 0.45f),
                                        start = Offset(0f, t2Y),
                                        end = Offset(w, t2Y),
                                        strokeWidth = 1.dp.toPx(),
                                        pathEffect = dash
                                    )
                                }

                                val stopY = mapY(plan.stopLoss)
                                drawLine(
                                    color = stopColor.copy(alpha = 0.85f),
                                    start = Offset(0f, stopY),
                                    end = Offset(w, stopY),
                                    strokeWidth = 1.2.dp.toPx(),
                                    pathEffect = dash
                                )
                            }

                            // Holding cost line
                            if (holdingCost != null && holdingCost in paddedMin..paddedMax) {
                                val cY = mapY(holdingCost)
                                drawLine(
                                    color = costColor.copy(alpha = 0.85f),
                                    start = Offset(0f, cY),
                                    end = Offset(w, cY),
                                    strokeWidth = 1.3.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f)
                                )
                            }

                            // MA20 path
                            val ma20Path = Path()
                            var ma20Started = false
                            visible.forEachIndexed { idx, pt ->
                                val v = pt.ma20 ?: return@forEachIndexed
                                val x = mapX(idx)
                                val y = mapY(v)
                                if (!ma20Started) {
                                    ma20Path.moveTo(x, y)
                                    ma20Started = true
                                } else {
                                    ma20Path.lineTo(x, y)
                                }
                            }
                            if (ma20Started) {
                                drawPath(
                                    path = ma20Path,
                                    color = ma20Color.copy(alpha = 0.78f),
                                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }

                            // MA5 path
                            val ma5Path = Path()
                            var ma5Started = false
                            visible.forEachIndexed { idx, pt ->
                                val v = pt.ma5 ?: return@forEachIndexed
                                val x = mapX(idx)
                                val y = mapY(v)
                                if (!ma5Started) {
                                    ma5Path.moveTo(x, y)
                                    ma5Started = true
                                } else {
                                    ma5Path.lineTo(x, y)
                                }
                            }
                            if (ma5Started) {
                                drawPath(
                                    path = ma5Path,
                                    color = ma5Color.copy(alpha = 0.82f),
                                    style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }

                            // Close price line
                            val closePath = Path()
                            visible.forEachIndexed { idx, pt ->
                                val x = mapX(idx)
                                val y = mapY(pt.close)
                                if (idx == 0) closePath.moveTo(x, y) else closePath.lineTo(x, y)
                            }
                            drawPath(
                                path = closePath,
                                color = priceColor,
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )

                            // Interactive crosshair + highlighted dots for selected date
                            val cx = mapX(activeIndex)
                            val closeY = mapY(activePoint.close)
                            val crossDash = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                            drawLine(
                                color = crosshairColor,
                                start = Offset(cx, 0f),
                                end = Offset(cx, h),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = crossDash
                            )
                            if (selectedIndex != null) {
                                drawLine(
                                    color = crosshairColor.copy(alpha = 0.35f),
                                    start = Offset(0f, closeY),
                                    end = Offset(w, closeY),
                                    strokeWidth = 0.8.dp.toPx(),
                                    pathEffect = crossDash
                                )
                            }

                            // Highlight MA20 dot
                            activePoint.ma20?.let { v ->
                                val y = mapY(v)
                                drawCircle(color = surfaceColor, radius = 4.dp.toPx(), center = Offset(cx, y))
                                drawCircle(color = ma20Color, radius = 2.8.dp.toPx(), center = Offset(cx, y))
                            }
                            // Highlight MA5 dot
                            activePoint.ma5?.let { v ->
                                val y = mapY(v)
                                drawCircle(color = surfaceColor, radius = 4.dp.toPx(), center = Offset(cx, y))
                                drawCircle(color = ma5Color, radius = 2.8.dp.toPx(), center = Offset(cx, y))
                            }
                            // Highlight Close dot
                            drawCircle(color = surfaceColor, radius = 5.5.dp.toPx(), center = Offset(cx, closeY))
                            drawCircle(color = priceColor, radius = 3.8.dp.toPx(), center = Offset(cx, closeY))
                        }

                        // Right Y-axis labels
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(start = 6.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(fmt(paddedMax), fontSize = 9.5.sp, color = Color.Gray, maxLines = 1, softWrap = false)
                            Text(fmt((paddedMax + paddedMin) / 2.0), fontSize = 9.5.sp, color = Color.Gray, maxLines = 1, softWrap = false)
                            Text(fmt(paddedMin), fontSize = 9.5.sp, color = Color.Gray, maxLines = 1, softWrap = false)
                        }
                    }

                    // Date span footer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(visible.first().date, fontSize = 10.sp, color = Color.Gray)
                        Text(
                            text = "選取：${activePoint.date}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedIndex != null) priceColor else Color.Gray
                        )
                        Text(visible.last().date, fontSize = 10.sp, color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartReadoutItem(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color.Gray,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(color)
        )
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color.Gray,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun TradeSignalContextCard(
    quote: StockQuote?,
    detail: StockDetail?,
    monthlyAvgVolume: Long?,
    technicalPoints: List<TechnicalPoint>,
    afterHoursData: AfterHoursData?,
    analystData: AnalystInsightsData?,
    isTwMarket: Boolean
) {
    var isExpanded by remember { mutableStateOf(true) }
    val goodColor = Color(0xFF00796B)
    val warnColor = Color(0xFFEF6C00)
    val dangerColor = Color(0xFFC62828)
    val neutralColor = Color(0xFF546E7A)

    val lastPt = technicalPoints.lastOrNull()
    val currentPrice = quote?.currentPrice?.takeIf { it > 0.0 } ?: lastPt?.close
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }
    fun fmtVol(vol: Long): String = if (isTwMarket) "${formatWithCommas(vol)} 張" else formatCompactShares(vol)

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { isExpanded = !isExpanded }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isTwMarket) "技術指標、量能與法人籌碼佐證" else "技術指標、量能與分析師共識",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "收合佐證指標" else "展開佐證指標",
                    tint = Color.Gray,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Technical Indicators: MA5 / MA20 / RSI14 / KD9
                    if (lastPt != null) {
                        val ma5 = lastPt.ma5
                        val ma20 = lastPt.ma20
                        val ma5Bias = if (currentPrice != null && ma5 != null && ma5 > 0.0) ((currentPrice - ma5) / ma5) * 100.0 else null
                        val ma20Bias = if (currentPrice != null && ma20 != null && ma20 > 0.0) ((currentPrice - ma20) / ma20) * 100.0 else null
                        val rsi = lastPt.rsi14
                        val k9 = lastPt.k9
                        val d9 = lastPt.d9

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TradeContextTile(
                                title = "5日線 MA5",
                                value = ma5?.let { fmt(it) } ?: "-",
                                subText = ma5Bias?.let {
                                    val sign = if (it >= 0.0) "+" else ""
                                    "乖離 $sign${formatOneDecimal(it)}%"
                                } ?: "無資料",
                                accentColor = when {
                                    ma5Bias == null -> neutralColor
                                    ma5Bias >= 0.0 -> goodColor
                                    else -> dangerColor
                                },
                                modifier = Modifier.weight(1f)
                            )
                            TradeContextTile(
                                title = "20日線 MA20",
                                value = ma20?.let { fmt(it) } ?: "-",
                                subText = ma20Bias?.let {
                                    val sign = if (it >= 0.0) "+" else ""
                                    "乖離 $sign${formatOneDecimal(it)}%"
                                } ?: "無資料",
                                accentColor = when {
                                    ma20Bias == null -> neutralColor
                                    ma20Bias >= 0.0 -> goodColor
                                    else -> dangerColor
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val rsiColor = when {
                                rsi == null -> neutralColor
                                rsi >= 70.0 -> dangerColor
                                rsi <= 30.0 -> goodColor
                                rsi >= 55.0 -> Color(0xFF1E88E5)
                                else -> neutralColor
                            }
                            val rsiLabel = when {
                                rsi == null -> "無資料"
                                rsi >= 75.0 -> "高檔過熱留意回檔"
                                rsi >= 70.0 -> "偏熱超買區"
                                rsi <= 25.0 -> "深度超賣區"
                                rsi <= 30.0 -> "低檔超賣區"
                                rsi >= 50.0 -> "偏多動能"
                                else -> "偏弱整理"
                            }
                            TradeContextTile(
                                title = "14日 RSI",
                                value = rsi?.let { formatOneDecimal(it) } ?: "-",
                                subText = rsiLabel,
                                accentColor = rsiColor,
                                modifier = Modifier.weight(1f)
                            )

                            val kdColor = when {
                                k9 == null || d9 == null -> neutralColor
                                k9 >= 80.0 -> warnColor
                                k9 <= 20.0 -> goodColor
                                k9 >= d9 -> goodColor
                                else -> dangerColor
                            }
                            val kdSub = when {
                                k9 == null || d9 == null -> "無資料"
                                k9 >= 80.0 && k9 < d9 -> "高檔死叉警訊"
                                k9 <= 20.0 && k9 >= d9 -> "低檔金叉轉強"
                                k9 >= d9 -> "K > D 偏多"
                                else -> "K < D 偏弱"
                            }
                            TradeContextTile(
                                title = "9日 KD",
                                value = if (k9 != null && d9 != null) "${formatOneDecimal(k9)} / ${formatOneDecimal(d9)}" else "-",
                                subText = kdSub,
                                accentColor = kdColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // 2. 52-Week (Last 250 trading days) Position Bar
                    if (technicalPoints.size >= 20 && currentPrice != null) {
                        val yearSlice = technicalPoints.takeLast(250)
                        val low52 = yearSlice.minOf { min(it.low, it.close) }
                        val high52 = yearSlice.maxOf { max(it.high, it.close) }
                        val span52 = (high52 - low52).coerceAtLeast(0.01)
                        val posPct = (((currentPrice - low52) / span52) * 100.0).coerceIn(0.0, 100.0)
                        val posColor = when {
                            posPct >= 80.0 -> dangerColor
                            posPct <= 25.0 -> goodColor
                            else -> Color(0xFF1E88E5)
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "近一年高低位階（${yearSlice.size}日）",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "位處 ${formatOneDecimal(posPct)}%",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = posColor
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth((posPct / 100.0).toFloat().coerceIn(0.03f, 1f))
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(posColor)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("低 ${fmt(low52)}", fontSize = 10.5.sp, color = Color.Gray)
                                    Text("現價 ${fmt(currentPrice)}", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = posColor)
                                    Text("高 ${fmt(high52)}", fontSize = 10.5.sp, color = Color.Gray)
                                }
                            }
                        }
                    }

                    // 3. Today Volume vs 20-Day Average Volume
                    val todayVol = detail?.totalVolume
                    if (todayVol != null || monthlyAvgVolume != null) {
                        val ratioPct = if (todayVol != null && monthlyAvgVolume != null && monthlyAvgVolume > 0L) {
                            (todayVol.toDouble() / monthlyAvgVolume.toDouble()) * 100.0
                        } else null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "今日量 ${todayVol?.let { fmtVol(it) } ?: "-"}  /  月均量 ${monthlyAvgVolume?.let { fmtVol(it) } ?: "-"}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (ratioPct != null) {
                                Text(
                                    text = "${formatOneDecimal(ratioPct)}%",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (ratioPct >= 100.0) goodColor else neutralColor
                                )
                            }
                        }
                    }

                    // 4A. TW Institutional & Main Force Chips Summary
                    if (isTwMarket && afterHoursData != null && afterHoursData.institutionalDays.isNotEmpty()) {
                        val recent5 = afterHoursData.institutionalDays.take(5)
                        val foreign5 = recent5.sumOf { it.foreignNetLots }
                        val trust5 = recent5.sumOf { it.trustNetLots }
                        val dealer5 = recent5.sumOf { it.dealerNetLots }
                        val total5 = recent5.sumOf { it.totalNetLots }
                        val main20 = afterHoursData.mainForce20DaySum

                        fun signedLots(v: Long): String = "${if (v > 0L) "+" else ""}${formatWithCommas(v)}張"
                        fun lotsColor(v: Long): Color = when {
                            v > 0L -> Color(0xFFD32F2F)
                            v < 0L -> Color(0xFF2E7D32)
                            else -> Color.Gray
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("近${recent5.size}日三大法人累計", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = signedLots(total5),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = lotsColor(total5)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("外資 ${signedLots(foreign5)}", fontSize = 11.sp, color = lotsColor(foreign5))
                                    Text("投信 ${signedLots(trust5)}", fontSize = 11.sp, color = lotsColor(trust5))
                                    Text("自營 ${signedLots(dealer5)}", fontSize = 11.sp, color = lotsColor(dealer5))
                                }
                                if (afterHoursData.mainForceDays.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("近20日主力累計進出", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = signedLots(main20),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = lotsColor(main20)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4B. US Analyst Target & Consensus Summary
                    if (!isTwMarket && analystData != null && analystData.hasAnyData) {
                        val target = analystData.targetSummary
                        val latestTrend = analystData.trendPeriods.firstOrNull { it.total > 0 }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "華爾街分析師目標價${target?.numberOfAnalysts?.let { "（${it}位）" }.orEmpty()}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val meanTarget = target?.targetMean
                                    if (meanTarget != null && currentPrice != null && currentPrice > 0.0) {
                                        val impliedPct = ((meanTarget - currentPrice) / currentPrice) * 100.0
                                        val sign = if (impliedPct >= 0.0) "+" else ""
                                        Text(
                                            text = "均價 ${fmt(meanTarget)} ($sign${formatOneDecimal(impliedPct)}%)",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (impliedPct >= 0.0) goodColor else dangerColor
                                        )
                                    }
                                }
                                if (target != null && (target.targetLow != null || target.targetHigh != null)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("低標 ${target.targetLow?.let { fmt(it) } ?: "-"}", fontSize = 11.sp, color = Color.Gray)
                                        Text("中位 ${target.targetMedian?.let { fmt(it) } ?: "-"}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("高標 ${target.targetHigh?.let { fmt(it) } ?: "-"}", fontSize = 11.sp, color = Color.Gray)
                                    }
                                }
                                if (latestTrend != null) {
                                    val bullCount = latestTrend.strongBuy + latestTrend.buy
                                    val bearCount = latestTrend.sell + latestTrend.strongSell
                                    Text(
                                        text = "評級共識：買進 $bullCount · 持有 ${latestTrend.hold} · 賣出 $bearCount（共 ${latestTrend.total} 位）",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun TradeContextTile(
    title: String,
    value: String,
    subText: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = accentColor.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, fontSize = 10.5.sp, color = Color.Gray, maxLines = 1, softWrap = false)
            Text(
                text = value,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subText,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PriceZoneRangeBar(
    plan: TradePricePlan,
    isTwMarket: Boolean,
    buyColor: Color,
    sellColor: Color,
    stopColor: Color
) {
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }
    val minPrice = minOf(plan.stopLoss, plan.buyZoneLow, plan.currentPrice) * 0.992
    val maxPrice = maxOf(plan.target2, plan.sellZoneHigh, plan.currentPrice) * 1.008
    val span = (maxPrice - minPrice).coerceAtLeast(plan.currentPrice * 0.02)
    fun toFraction(price: Double): Float = (((price - minPrice) / span).toFloat()).coerceIn(0f, 1f)

    val trackBg = MaterialTheme.colorScheme.surfaceVariant
    val markerRing = MaterialTheme.colorScheme.surface
    val markerCore = MaterialTheme.colorScheme.primary

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val barH = 8.dp.toPx()
            val barTop = (size.height - barH) / 2f
            val radius = CornerRadius(barH / 2f, barH / 2f)

            // Base track
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barH),
                cornerRadius = radius
            )

            // Stop-loss region (left of stopLoss)
            val stopX = toFraction(plan.stopLoss) * size.width
            drawRoundRect(
                color = stopColor.copy(alpha = 0.35f),
                topLeft = Offset(0f, barTop),
                size = Size(stopX.coerceAtLeast(4f), barH),
                cornerRadius = radius
            )

            // Buy zone band
            val buyStart = toFraction(plan.buyZoneLow) * size.width
            val buyEnd = toFraction(plan.buyZoneHigh) * size.width
            drawRoundRect(
                color = buyColor.copy(alpha = 0.55f),
                topLeft = Offset(buyStart, barTop),
                size = Size((buyEnd - buyStart).coerceAtLeast(6f), barH),
                cornerRadius = radius
            )

            // Sell zone band
            val sellStart = toFraction(plan.sellZoneLow) * size.width
            val sellEnd = toFraction(plan.sellZoneHigh) * size.width
            drawRoundRect(
                color = sellColor.copy(alpha = 0.50f),
                topLeft = Offset(sellStart, barTop),
                size = Size((sellEnd - sellStart).coerceAtLeast(6f), barH),
                cornerRadius = radius
            )

            // Current price dot
            val curX = toFraction(plan.currentPrice) * size.width
            val cy = size.height / 2f
            drawCircle(
                color = markerRing,
                radius = 7.dp.toPx(),
                center = Offset(curX, cy)
            )
            drawCircle(
                color = markerCore,
                radius = 5.dp.toPx(),
                center = Offset(curX, cy)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "防守 ${fmt(plan.stopLoss)}",
                fontSize = 10.sp,
                color = stopColor
            )
            Text(
                text = "現價 ${fmt(plan.currentPrice)}",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "目標2 ${fmt(plan.target2)}",
                fontSize = 10.sp,
                color = sellColor
            )
        }
    }
}

private fun formatSignalPriceRange(low: Double, high: Double, isTwMarket: Boolean): String {
    val prefix = if (isTwMarket) "NT$" else "$"
    val lowStr = formatPriceText(low)
    val highStr = formatPriceText(high)
    return if (lowStr == highStr) "$prefix$lowStr" else "$prefix$lowStr ~ $highStr"
}

@Composable
private fun PriceZoneTile(
    title: String,
    mainText: String,
    subText: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    mainColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = accentColor.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mainText,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = mainColor,
                maxLines = 2,
                lineHeight = 17.sp
            )
            Text(
                text = subText,
                fontSize = 10.5.sp,
                color = Color.Gray,
                maxLines = 2,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun FactorScoreRow(factor: SignalFactorScore, isTwMarket: Boolean) {
    val barColor = when {
        !factor.isAvailable -> Color.Gray
        factor.score >= 62 -> tradeBullColor(isTwMarket)
        factor.score <= 40 -> tradeBearColor(isTwMarket)
        else -> tradeNeutralColor
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = factor.name,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (factor.isAvailable) "${factor.score} / 100" else "略過",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = barColor
            )
        }
        if (factor.isAvailable) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((factor.score / 100f).coerceIn(0.02f, 1f))
                        .clip(RoundedCornerShape(3.dp))
                        .background(barColor)
                )
            }
        }
        Text(
            text = factor.summary,
            fontSize = 11.sp,
            color = Color.Gray,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun DowWaveStructureCard(
    analysis: DowWaveAnalysis,
    isTwMarket: Boolean
) {
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }
    val dow = analysis.dow
    val wave = analysis.wave

    val dowColor = when (dow.trendState) {
        DowTrendState.UPTREND, DowTrendState.REVERSAL_UP -> tradeBullColor(isTwMarket)
        DowTrendState.DOWNTREND, DowTrendState.REVERSAL_DOWN -> tradeBearColor(isTwMarket)
        DowTrendState.CONSOLIDATION -> tradeNeutralColor
    }
    val waveColor = when (wave.phase.isBullishBias) {
        true -> tradeSoftBullColor(isTwMarket)
        false -> tradeBearColor(isTwMarket)
        null -> tradeNeutralColor
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "道氏趨勢 × 波浪結構推斷",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${analysis.horizon.label}波段 · ${analysis.compositeScore}分",
                    fontSize = 10.5.sp,
                    color = Color.Gray
                )
            }

            // 1. Dow Theory block
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = dowColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = "道氏｜${dow.trendLabel}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = dowColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = dow.structureLabel,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val dowLevels = buildList {
                    dow.keyDefensePrice?.let { add("關鍵防守 ${fmt(it)}") }
                    dow.keyBreakoutPrice?.let { add("突破確認 ${fmt(it)}") }
                    add(dow.volumeConfirmation)
                }.joinToString(" · ")
                Text(
                    text = dowLevels,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // 2. Elliott Wave block
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = waveColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "波浪｜${wave.stageLabel}",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = waveColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "信心 ${wave.confidenceLabel}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Text(
                    text = wave.summary,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
                val waveLevels = buildList {
                    val label = wave.fibRefLabel
                    val pLow = wave.fibRefPrice
                    val pHigh = wave.fibRefPriceHigh
                    if (label != null && pLow != null && pHigh != null) {
                        add("$label：${formatSignalPriceRange(minOf(pLow, pHigh), maxOf(pLow, pHigh), isTwMarket)}")
                    } else if (label != null && pLow != null) {
                        add("$label：${fmt(pLow)}")
                    }
                    if (wave.invalidationPrice != null && wave.invalidationLabel != null) {
                        add("${wave.invalidationLabel} ${fmt(wave.invalidationPrice)}")
                    }
                }.joinToString(" · ")
                if (waveLevels.isNotBlank()) {
                    Text(
                        text = waveLevels,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = waveColor,
                        lineHeight = 15.sp
                    )
                }
            }

            Text(
                text = "※ 波浪屬多情境量化推估，實戰請以道氏關鍵價位與風報比紀律為主。",
                fontSize = 10.sp,
                color = Color.Gray,
                lineHeight = 13.5.sp
            )
        }
    }
}

@Composable
private fun PositionActionPlanCard(
    plan: PositionActionPlan,
    riskProfile: PositionRiskProfile,
    onSelectRiskProfile: (PositionRiskProfile) -> Unit,
    customBudgetText: String,
    onCustomBudgetTextChange: (String) -> Unit
) {
    val isTw = plan.isTwMarket
    val stopColor = tradeStrongBearColor(isTw)
    val positiveAccent = tradeBullColor(isTw)
    val neutralAccent = tradeNeutralColor
    val warningAccent = tradeBearColor(isTw)
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTw) }

    val headerColor = when (plan.primarySeverity) {
        HoldingAdviceSeverity.POSITIVE -> positiveAccent
        HoldingAdviceSeverity.NEUTRAL -> neutralAccent
        HoldingAdviceSeverity.WARNING -> warningAccent
        HoldingAdviceSeverity.DANGER -> stopColor
    }

    val showBudgetControls = !plan.isHolding || plan.steps.any {
        it.kind == PositionActionKind.AVERAGE_DOWN_BUY ||
            (it.kind == PositionActionKind.AVERAGE_DOWN_BLOCKED && it.triggerPrice != null)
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + 3-profile switcher
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (plan.isHolding) "持股操盤劇本（價位 × 股數）" else "空手建倉試算（價位 × 股數）",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${riskProfile.subtitle}${if (isTw) " · 台股整張優先" else ""}",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Conservative / Balanced / Aggressive 3-tab selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PositionRiskProfile.entries.forEach { option ->
                    val selected = option == riskProfile
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelectRiskProfile(option) },
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                    ) {
                        Text(
                            text = option.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Primary status banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = headerColor.copy(alpha = 0.09f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = headerColor.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = plan.primaryTag,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = headerColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (plan.isHolding) {
                            Text(
                                text = "持倉 ${formatActionQuantity(plan.currentShares, isTw, shortForm = true)} · 均價 ${fmt(plan.averageCost)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = plan.primaryHeadline,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 17.sp
                    )
                }
            }

            // Optional budget customizer for averaging down / flat entry sizing
            if (showBudgetControls) {
                val presets = if (isTw) {
                    listOf("10萬" to "100000", "20萬" to "200000", "50萬" to "500000")
                } else {
                    listOf("\$1k" to "1000", "\$3k" to "3000", "\$5k" to "5000")
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (plan.isHolding) "攤平預算試算（選填）" else "建倉預算試算（選填）",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            presets.forEach { (label, rawVal) ->
                                val active = customBudgetText.trim() == rawVal
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .clickable { onCustomBudgetTextChange(if (active) "" else rawVal) },
                                    shape = RoundedCornerShape(5.dp),
                                    color = if (active) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            if (customBudgetText.isNotBlank()) {
                                Surface(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .clickable { onCustomBudgetTextChange("") },
                                    shape = RoundedCornerShape(5.dp),
                                    color = MaterialTheme.colorScheme.surface
                                ) {
                                    Text(
                                        text = "預設",
                                        fontSize = 10.5.sp,
                                        color = Color.Gray,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = customBudgetText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() }
                            if (filtered.length <= 10) onCustomBudgetTextChange(filtered)
                        },
                        placeholder = {
                            val defaultHint = if (plan.isHolding) {
                                "留空依「${riskProfile.label}」預設比例試算"
                            } else {
                                "預設 ${formatPortfolioCurrency(plan.effectiveBudgetUsed ?: 0.0, isTw)}"
                            }
                            Text(text = defaultHint, fontSize = 12.sp)
                        },
                        prefix = {
                            Text(
                                text = if (isTw) "NT$ " else "$ ",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = LocalTextStyle.current.copy(fontSize = 12.5.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Concrete Action Steps
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.steps.forEachIndexed { idx, step ->
                    PositionActionStepRow(
                        index = idx + 1,
                        step = step,
                        isTwMarket = isTw
                    )
                }
            }

            Text(
                text = "※ 以上股數與損益為依技術支撐壓力、ATR 波動與現有持股之紀律試算，未計入交易稅與手續費，實戰請搭配基本面與盤中量價確認。",
                fontSize = 10.sp,
                color = Color.Gray,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun PositionActionStepRow(
    index: Int,
    step: PositionActionStep,
    isTwMarket: Boolean
) {
    val accent = when (step.kind) {
        PositionActionKind.TAKE_PROFIT_TARGET -> tradeBearColor(isTwMarket)
        PositionActionKind.TRAILING_STOP_PROFIT -> tradeNeutralColor
        PositionActionKind.STOP_LOSS_SELL -> tradeStrongBearColor(isTwMarket)
        PositionActionKind.IMMEDIATE_STOP_REDUCE -> tradeStrongBearColor(isTwMarket)
        PositionActionKind.REBOUND_STOP_EXIT -> tradeBearColor(isTwMarket)
        PositionActionKind.AVERAGE_DOWN_BUY -> tradeBullColor(isTwMarket)
        PositionActionKind.AVERAGE_DOWN_BLOCKED -> tradeNeutralColor
        PositionActionKind.FLAT_ENTRY_BUY -> tradeBullColor(isTwMarket)
    }

    val pnlColor = step.projectedPnl?.let { pnl ->
        when {
            pnl > 0.0 -> tradeBullColor(isTwMarket)
            pnl < 0.0 -> tradeBearColor(isTwMarket)
            else -> MaterialTheme.colorScheme.onSurface
        }
    } ?: MaterialTheme.colorScheme.onSurface

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(9.dp),
        color = accent.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.24f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "$index · ${step.kind.badge}",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = step.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    lineHeight = 17.sp
                )
            }

            Text(
                text = "條件：${step.triggerLabel}",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = accent,
                lineHeight = 15.sp
            )

            if (step.actionShares > PORTFOLIO_EPSILON) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TradeSignalMiniMetric(
                        label = if (step.isBuy) "投入金額" else "賣出金額",
                        value = formatPortfolioCurrency(step.orderValue, isTwMarket),
                        valueColor = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (step.newAverageCost != null) {
                        TradeSignalMiniMetric(
                            label = "攤後新均價",
                            value = formatPortfolioUnitPrice(step.newAverageCost, isTwMarket),
                            valueColor = tradeBullColor(isTwMarket),
                            modifier = Modifier.weight(1f)
                        )
                    } else if (step.projectedPnl != null) {
                        val retText = step.projectedReturnPct?.let { " (${formatPortfolioSignedPercent(it)})" }.orEmpty()
                        TradeSignalMiniMetric(
                            label = "預估損益",
                            value = "${formatPortfolioCurrency(step.projectedPnl, isTwMarket, signed = true)}$retText",
                            valueColor = pnlColor,
                            modifier = Modifier.weight(1.25f)
                        )
                    }
                    TradeSignalMiniMetric(
                        label = "執行後持股",
                        value = if (step.remainingShares <= PORTFOLIO_EPSILON) {
                            "清倉 (0)"
                        } else {
                            formatActionQuantity(step.remainingShares, isTwMarket, shortForm = true)
                        },
                        valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.95f)
                    )
                }
            }

            Text(
                text = step.note,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.5.sp
            )
        }
    }
}


