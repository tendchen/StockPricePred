package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
    modifier: Modifier = Modifier
) {
    val buyColor = Color(0xFF00897B)
    val sellColor = Color(0xFFD84315)
    val stopColor = Color(0xFFC62828)
    val neutralColor = Color(0xFF546E7A)

    val stanceColor = when (report?.stance) {
        TradeActionStance.STRONG_BUY -> Color(0xFF00796B)
        TradeActionStance.BUY_ZONE -> Color(0xFF1E88E5)
        TradeActionStance.HOLD_WAIT -> neutralColor
        TradeActionStance.REDUCE_ZONE -> Color(0xFFEF6C00)
        TradeActionStance.SELL_CAUTION -> stopColor
        null -> Color.Gray
    }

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
                    rr >= 2.0 -> Color(0xFF2E7D32)
                    rr >= 1.3 -> Color(0xFF1E88E5)
                    else -> Color(0xFFEF6C00)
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

                // 1-line holding / action advice digest
                val advice = report.holdingAdvice
                val adviceColor = when (advice.severity) {
                    HoldingAdviceSeverity.POSITIVE -> Color(0xFF00796B)
                    HoldingAdviceSeverity.NEUTRAL -> Color(0xFF1E88E5)
                    HoldingAdviceSeverity.WARNING -> Color(0xFFEF6C00)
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
                            text = advice.tag,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = adviceColor,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = advice.headline,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    report: TradeSignalReport?,
    isLoading: Boolean,
    isTwMarket: Boolean,
    horizon: TradeSignalHorizon,
    onSelectHorizon: (TradeSignalHorizon) -> Unit,
    modifier: Modifier = Modifier
) {
    var showFactorDetails by remember { mutableStateOf(true) }

    val buyColor = Color(0xFF00897B)
    val sellColor = Color(0xFFD84315)
    val stopColor = Color(0xFFC62828)
    val neutralColor = Color(0xFF546E7A)

    val stanceColor = when (report?.stance) {
        TradeActionStance.STRONG_BUY -> Color(0xFF00796B)
        TradeActionStance.BUY_ZONE -> Color(0xFF1E88E5)
        TradeActionStance.HOLD_WAIT -> neutralColor
        TradeActionStance.REDUCE_ZONE -> Color(0xFFEF6C00)
        TradeActionStance.SELL_CAUTION -> stopColor
        null -> Color.Gray
    }

    Card(
        modifier = modifier.fillMaxWidth(),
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
                    rr >= 2.0 -> Color(0xFF2E7D32)
                    rr >= 1.3 -> Color(0xFF1E88E5)
                    else -> Color(0xFFEF6C00)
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

                // Row 5: Holding-Aware (or Flat) Action Advice
                val advice = report.holdingAdvice
                val adviceColor = when (advice.severity) {
                    HoldingAdviceSeverity.POSITIVE -> Color(0xFF00796B)
                    HoldingAdviceSeverity.NEUTRAL -> Color(0xFF1E88E5)
                    HoldingAdviceSeverity.WARNING -> Color(0xFFEF6C00)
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
                            FactorScoreRow(factor = factor)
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
private fun FactorScoreRow(factor: SignalFactorScore) {
    val barColor = when {
        !factor.isAvailable -> Color.Gray
        factor.score >= 62 -> Color(0xFF00897B)
        factor.score <= 40 -> Color(0xFFD84315)
        else -> Color(0xFF1E88E5)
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
        DowTrendState.UPTREND, DowTrendState.REVERSAL_UP -> Color(0xFF00796B)
        DowTrendState.DOWNTREND, DowTrendState.REVERSAL_DOWN -> Color(0xFFD84315)
        DowTrendState.CONSOLIDATION -> Color(0xFF546E7A)
    }
    val waveColor = when (wave.phase.isBullishBias) {
        true -> Color(0xFF1565C0)
        false -> Color(0xFFE65100)
        null -> Color(0xFF546E7A)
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

