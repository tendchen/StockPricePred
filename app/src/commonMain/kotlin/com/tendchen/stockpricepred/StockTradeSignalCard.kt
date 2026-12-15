package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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

@Composable
internal fun DetailTradeSignalCard(
    report: TradeSignalReport?,
    isLoading: Boolean,
    isTwMarket: Boolean,
    horizon: TradeSignalHorizon,
    onSelectHorizon: (TradeSignalHorizon) -> Unit,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showFactorDetails by remember { mutableStateOf(false) }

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
            // Header row (clickable to expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "買賣點與風報比",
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
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = stanceColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "收合買賣點分析" else "展開買賣點分析",
                    tint = Color.Gray
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                if (report == null) {
                    Text(
                        text = if (isLoading) "正在載入歷史K線與支撐壓力，計算買賣區間中…" else "目前K線資料不足，暫無法計算買賣點與風報比。",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                } else {
                    val plan = report.pricePlan
                    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTwMarket) }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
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

                        // Row 3: 3-Column Price Levels (買進區 / 停損防守 / 賣出停利)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PriceZoneTile(
                                title = if (plan.inBuyZone) "買進觀察區 (區內)" else "買進觀察區",
                                mainText = "${fmt(plan.buyZoneLow)}~${fmt(plan.buyZoneHigh)}",
                                subText = plan.supportRefCode?.let { "依 $it 支撐帶" } ?: "依 ATR 估算",
                                accentColor = buyColor,
                                modifier = Modifier.weight(1f)
                            )
                            PriceZoneTile(
                                title = "防守／停損",
                                mainText = fmt(plan.stopLoss),
                                subText = "風險 -${formatOneDecimal(plan.downsideRiskPct)}%",
                                accentColor = stopColor,
                                modifier = Modifier.weight(1f)
                            )
                            PriceZoneTile(
                                title = if (plan.inSellZone) "停利目標 (近壓)" else "賣出／停利",
                                mainText = fmt(plan.target1),
                                subText = "+${formatOneDecimal(plan.upsidePct)}% · 目標2 ${fmt(plan.target2)}",
                                accentColor = sellColor,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Row 4: Risk-Reward Ratio Banner
                        val rr = plan.currentRiskReward
                        val rrColor = when {
                            rr == null -> neutralColor
                            rr >= 2.0 -> Color(0xFF2E7D32)
                            rr >= 1.3 -> Color(0xFF1E88E5)
                            else -> Color(0xFFEF6C00)
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            color = rrColor.copy(alpha = 0.08f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "現價風報比",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = rr?.let { "${formatOneDecimal(it)}x" } ?: "--",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = rrColor
                                    )
                                    Text(
                                        text = "(+${formatOneDecimal(plan.upsidePct)}% / -${formatOneDecimal(plan.downsideRiskPct)}%)",
                                        fontSize = 11.sp,
                                        color = Color.Gray
                                    )
                                }
                                val pbRr = plan.pullbackRiskReward
                                if (!plan.inBuyZone && pbRr != null && (rr == null || pbRr > rr + 0.35)) {
                                    Text(
                                        text = "拉回買區 ${formatOneDecimal(pbRr)}x",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = buyColor
                                    )
                                }
                            }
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

                        // Row 7: Toggleable 5-Factor Breakdown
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
                                text = if (showFactorDetails) "收合五維度評分明細" else "展開五維度評分明細（位階／趨勢／動能／回測／籌碼）",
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
                            text = "※ 量化規則引擎綜合支撐壓力、均線、RSI/KD、歷史回測與籌碼／分析師共識計算，僅供研究參考，不構成投資建議。",
                            fontSize = 10.5.sp,
                            color = Color.Gray,
                            lineHeight = 14.sp
                        )
                    }
                }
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

@Composable
private fun PriceZoneTile(
    title: String,
    mainText: String,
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = mainText,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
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
