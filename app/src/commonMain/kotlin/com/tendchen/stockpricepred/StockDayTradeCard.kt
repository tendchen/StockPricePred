package com.tendchen.stockpricepred

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Compact key-info summary card displayed in the Trading tab.
 * Tapping the card opens the 3-tab Trading Analysis Detail Screen on the 當沖 tab.
 */
@Composable
internal fun DetailDayTradeSummaryCard(
    report: DayTradeReport?,
    isLoading: Boolean,
    isTwMarket: Boolean,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bullColor = if (isTwMarket) Color(0xFFD32F2F) else Color(0xFF00897B)
    val bearColor = if (isTwMarket) Color(0xFF2E7D32) else Color(0xFFD32F2F)
    val neutralColor = Color(0xFF546E7A)
    val warnColor = Color(0xFFEF6C00)
    val dangerColor = Color(0xFFC62828)
    val goodColor = Color(0xFF00796B)

    val dirColor = when (report?.direction) {
        DayTradeDirection.LONG_BIAS -> bullColor
        DayTradeDirection.SHORT_BIAS -> bearColor
        DayTradeDirection.NEUTRAL_WAIT -> neutralColor
        DayTradeDirection.AVOID -> dangerColor
        null -> Color.Gray
    }

    val suitColor = when (report?.suitability) {
        DayTradeSuitability.HIGH -> goodColor
        DayTradeSuitability.MODERATE -> warnColor
        DayTradeSuitability.LOW -> dangerColor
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
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "當沖／短線雷達",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (report != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = dirColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = report.direction.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = dirColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = suitColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "適性 ${report.suitabilityScore}分",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = suitColor,
                                maxLines = 1,
                                softWrap = false,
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
                        contentDescription = "查看當沖詳細分析",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (report == null) {
                Text(
                    text = if (isLoading) "計算盤中即時價量與當沖指標..." else "尚無足夠盤中價量資料，點擊查看說明。",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                val vwap = report.vwap
                val vwapColor = when (vwap?.status) {
                    VwapStatus.STRONG_ABOVE -> bullColor
                    VwapStatus.OVEREXTENDED_ABOVE -> warnColor
                    VwapStatus.WEAK_BELOW -> bearColor
                    VwapStatus.OVEREXTENDED_BELOW -> warnColor
                    else -> neutralColor
                }
                val vol = report.volume
                val rvolColor = when {
                    vol?.rvol == null -> neutralColor
                    vol.rvol >= 1.2 -> goodColor
                    vol.rvol >= 0.75 -> neutralColor
                    else -> dangerColor
                }
                val atr = report.atr
                val atrColor = when {
                    atr == null -> neutralColor
                    atr.exhaustionPct >= 85.0 -> dangerColor
                    atr.exhaustionPct >= 60.0 -> warnColor
                    else -> goodColor
                }
                val rrPlan = report.rrPlan
                val rrColor = when {
                    rrPlan == null -> neutralColor
                    (rrPlan.netRr ?: 0.0) >= 1.5 -> goodColor
                    rrPlan.isWorthwhile -> warnColor
                    else -> dangerColor
                }

                // Compact 4-column intraday KPI strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DayTradeMiniMetric(
                        label = "均價 VWAP",
                        value = vwap?.let { dtFmtPrice(it.vwap, isTwMarket) } ?: "-",
                        valueColor = vwapColor,
                        modifier = Modifier.weight(1f)
                    )
                    DayTradeMiniMetric(
                        label = "量比 RVOL",
                        value = vol?.rvol?.let { "${dtFmtDec2(it)}x" } ?: "-",
                        valueColor = rvolColor,
                        modifier = Modifier.weight(0.9f)
                    )
                    DayTradeMiniMetric(
                        label = "ATR消耗",
                        value = atr?.let { "${it.exhaustionPct.roundToInt()}%" } ?: "-",
                        valueColor = atrColor,
                        modifier = Modifier.weight(0.85f)
                    )
                    DayTradeMiniMetric(
                        label = "淨風報比",
                        value = rrPlan?.netRr?.let { "1:${dtFmtDec2(it)}" } ?: "-",
                        valueColor = rrColor,
                        modifier = Modifier.weight(0.95f)
                    )
                }

                // Concise 1-line summary (prioritize critical warning if present)
                val topWarn = report.warnings.firstOrNull()
                if (topWarn != null) {
                    Text(
                        text = "⚠ $topWarn",
                        fontSize = 11.5.sp,
                        color = if (topWarn.contains("不划算") || topWarn.contains("跌停") || topWarn.contains("漲停")) {
                            dangerColor
                        } else {
                            Color(0xFFBF360C)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = report.headline,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun DayTradeMiniMetric(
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
 * Full detailed 當沖 tab content displayed inside StockTradingAnalysisDetailScreen.
 */
@Composable
internal fun DayTradeDetailTabContent(
    report: DayTradeReport?,
    isLoading: Boolean,
    isTwMarket: Boolean,
    modifier: Modifier = Modifier
) {
    val bullColor = if (isTwMarket) Color(0xFFD32F2F) else Color(0xFF00897B)
    val bearColor = if (isTwMarket) Color(0xFF2E7D32) else Color(0xFFD32F2F)
    val neutralColor = Color(0xFF546E7A)
    val warnColor = Color(0xFFEF6C00)
    val dangerColor = Color(0xFFC62828)
    val goodColor = Color(0xFF00796B)

    val dirColor = when (report?.direction) {
        DayTradeDirection.LONG_BIAS -> bullColor
        DayTradeDirection.SHORT_BIAS -> bearColor
        DayTradeDirection.NEUTRAL_WAIT -> neutralColor
        DayTradeDirection.AVOID -> dangerColor
        null -> Color.Gray
    }

    val suitColor = when (report?.suitability) {
        DayTradeSuitability.HIGH -> goodColor
        DayTradeSuitability.MODERATE -> warnColor
        DayTradeSuitability.LOW -> dangerColor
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "當沖／短線雷達明細",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (report != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = dirColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = report.direction.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = dirColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (report != null) {
                    Text(
                        text = "${report.suitability.label}（${report.suitabilityScore}/100）",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = suitColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (report == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("計算盤中即時價量與當沖指標...", fontSize = 12.sp, color = Color.Gray)
                        }
                    } else {
                        Text("尚無足夠盤中價量資料可供當沖分析", fontSize = 12.sp, color = Color.Gray)
                    }
                }
            } else {
                // Headline digest
                if (report.headline.isNotBlank()) {
                    Text(
                        text = report.headline,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                }

                // All Warnings Banner
                if (report.warnings.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = warnColor.copy(alpha = 0.09f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            report.warnings.forEach { warn ->
                                Text(
                                    text = "⚠ $warn",
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    color = if (warn.contains("不划算") || warn.contains("跌停") || warn.contains("漲停")) {
                                        dangerColor
                                    } else {
                                        Color(0xFFBF360C)
                                    }
                                )
                            }
                        }
                    }
                }

                // 2x2 Core Intraday KPI Grid (VWAP, ORB 15m, RVOL, ATR Exhaustion)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 1. VWAP
                    val vwap = report.vwap
                    val vwapColor = when (vwap?.status) {
                        VwapStatus.STRONG_ABOVE -> bullColor
                        VwapStatus.OVEREXTENDED_ABOVE -> warnColor
                        VwapStatus.WEAK_BELOW -> bearColor
                        VwapStatus.OVEREXTENDED_BELOW -> warnColor
                        else -> neutralColor
                    }
                    DayTradeMetricTile(
                        title = "均價 VWAP",
                        value = vwap?.let { dtFmtPrice(it.vwap, isTwMarket) } ?: "-",
                        badge = vwap?.let { dtFmtSignedPct(it.deviationPct) } ?: "-",
                        subtitle = vwap?.status?.label ?: "無均價資料",
                        accentColor = vwapColor,
                        modifier = Modifier.weight(1f)
                    )

                    // 2. ORB 15m
                    val orb = report.orb15
                    val orbColor = when (orb?.status) {
                        OrbStatus.BREAKOUT_UP, OrbStatus.FALSE_BREAKOUT_DOWN -> bullColor
                        OrbStatus.BREAKOUT_DOWN, OrbStatus.FALSE_BREAKOUT_UP -> bearColor
                        else -> neutralColor
                    }
                    DayTradeMetricTile(
                        title = "開盤 15 分區間",
                        value = orb?.let {
                            "${dtFmtPrice(it.low, isTwMarket)}–${dtFmtPrice(it.high, isTwMarket)}"
                        } ?: "-",
                        badge = orb?.let { "幅 ${dtFmtDec2(it.rangePct)}%" } ?: "-",
                        subtitle = orb?.status?.label ?: "無開盤分時資料",
                        accentColor = orbColor,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 3. Estimated Volume & RVOL
                    val vol = report.volume
                    val rvolColor = when {
                        vol?.rvol == null -> neutralColor
                        vol.rvol >= 1.2 -> goodColor
                        vol.rvol >= 0.75 -> neutralColor
                        else -> dangerColor
                    }
                    val estVolText = vol?.let {
                        if (isTwMarket) "估 ${dtFormatLots(it.estimatedFullDayVolume)} 張"
                        else "估 ${dtFormatShares(it.estimatedFullDayVolume)}"
                    } ?: "無量能資料"
                    DayTradeMetricTile(
                        title = "預估量比 RVOL",
                        value = vol?.rvol?.let { "${dtFmtDec2(it)}x" } ?: "-",
                        badge = estVolText,
                        subtitle = vol?.label ?: "待計算",
                        accentColor = rvolColor,
                        modifier = Modifier.weight(1f)
                    )

                    // 4. ATR Exhaustion
                    val atr = report.atr
                    val atrColor = when {
                        atr == null -> neutralColor
                        atr.exhaustionPct >= 85.0 -> dangerColor
                        atr.exhaustionPct >= 60.0 -> warnColor
                        else -> goodColor
                    }
                    DayTradeMetricTile(
                        title = "ATR 波幅消耗",
                        value = atr?.let { "${it.exhaustionPct.roundToInt()}%" } ?: "-",
                        badge = atr?.let { "今幅 ${dtFmtDec2(it.todayRangePct)}%" } ?: "-",
                        subtitle = atr?.label ?: "日線資料不足",
                        accentColor = atrColor,
                        progressFraction = atr?.let { (it.exhaustionPct / 100.0).coerceIn(0.0, 1.0).toFloat() },
                        modifier = Modifier.weight(1f)
                    )
                }

                // TW Phase 2 Summary Row: Official Day-Trade Ratio + Data-Driven Next-Day-Flipper Summary
                val twChip = report.twChipContext
                if (isTwMarket && twChip != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val dtRatio = twChip.latestRatioPercent
                        val dtColor = when {
                            twChip.shortSellSuspended -> dangerColor
                            dtRatio == null -> neutralColor
                            dtRatio >= 50.0 -> dangerColor
                            dtRatio >= 35.0 -> warnColor
                            else -> goodColor
                        }
                        DayTradeMetricTile(
                            title = "官方當沖比",
                            value = dtRatio?.let { "${dtFmtDec2(it)}%" }
                                ?: twChip.latestDayTradeLots?.let { "${dtFormatLots(it)} 張" }
                                ?: "-",
                            badge = twChip.avg5DayRatioPercent?.let { "5日均 ${dtFmtDec2(it)}%" }
                                ?: twChip.latestDate.ifBlank { "-" },
                            subtitle = if (twChip.shortSellSuspended) "⚠ 暫停先賣後買" else twChip.ratioLabel,
                            accentColor = dtColor,
                            progressFraction = dtRatio?.let { (it / 100.0).coerceIn(0.0, 1.0).toFloat() },
                            modifier = Modifier.weight(1f)
                        )

                        val flipper = twChip.flipperSummary
                        val flipColor = when (flipper?.riskLevel) {
                            FlipperRiskLevel.HIGH -> dangerColor
                            FlipperRiskLevel.MODERATE -> warnColor
                            FlipperRiskLevel.LOW -> goodColor
                            null -> neutralColor
                        }
                        DayTradeMetricTile(
                            title = "隔日沖分點統計",
                            value = flipper?.riskLevel?.label ?: "統計中",
                            badge = if (flipper != null && flipper.flipperBuyers.isNotEmpty()) {
                                "${flipper.flipperBuyers.size}家 · 佔${dtFmtDec2(flipper.totalFlipperVolumeSharePct)}%"
                            } else {
                                flipper?.let { "近${it.analyzedDays}日" } ?: "-"
                            },
                            subtitle = if (flipper != null && flipper.flipperBuyers.isNotEmpty()) {
                                "前日淨買 ${dtFormatLots(flipper.totalFlipperBuyLots)} 張"
                            } else {
                                "未見高頻短沖集中"
                            },
                            accentColor = flipColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Intraday RR & Breakeven Cost Plan
                report.rrPlan?.let { plan ->
                    DayTradeRrPlanBox(
                        plan = plan,
                        isTwMarket = isTwMarket,
                        goodColor = goodColor,
                        warnColor = warnColor,
                        dangerColor = dangerColor
                    )
                }

                // TW Phase 2 Detailed Chip Box (Official Day-Trade Ratio + Detected Flipper Brokers)
                if (isTwMarket && twChip != null) {
                    DayTradeTwChipSection(
                        chip = twChip,
                        goodColor = goodColor,
                        warnColor = warnColor,
                        dangerColor = dangerColor
                    )
                }

                // Intraday Key Levels (POC, ORB30, Prev H/L, Pivot S2..R2)
                DayTradeKeyLevelsSection(
                    keyLevels = report.keyLevels,
                    orb30 = report.orb30,
                    currentPrice = report.currentPrice,
                    isTwMarket = isTwMarket,
                    bullColor = bullColor,
                    bearColor = bearColor
                )

                // Order Flow & 5-Level Order Book Imbalance
                report.orderFlow?.let { flow ->
                    DayTradeOrderFlowSection(
                        flow = flow,
                        isTwMarket = isTwMarket,
                        bullColor = bullColor,
                        bearColor = bearColor
                    )
                }

                // Highlights
                if (report.highlights.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "盤中結構判讀",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        report.highlights.forEach { line ->
                            Text(
                                text = "• $line",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = if (isTwMarket) {
                        "註：台股當沖成本以證交稅減半 0.15%＋電子手續費 6 折（約 0.321%）估算；官方當沖比來自 TWSE／TPEx 盤後統計，隔日沖分點為近 25 日分點「買進隔日回吐 ≥50%」純數據統計，僅供操作紀律參考。"
                    } else {
                        "註：美股以零證交稅＋微幅滑價費用（約 0.02%）估算；所有價位與風報比僅供日內紀律參考，非投資建議。"
                    },
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    color = Color.Gray
                )
            }
        }
    }
}

@Composable
private fun DayTradeMetricTile(
    title: String,
    value: String,
    badge: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    progressFraction: Float? = null
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = badge,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progressFraction != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction.coerceIn(0.03f, 1f))
                            .background(accentColor)
                    )
                }
            }
            Text(
                text = subtitle,
                fontSize = 10.5.sp,
                color = accentColor,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DayTradeRrPlanBox(
    plan: DayTradeCostAndRrPlan,
    isTwMarket: Boolean,
    goodColor: Color,
    warnColor: Color,
    dangerColor: Color
) {
    val rrColor = when {
        (plan.netRr ?: 0.0) >= 1.5 -> goodColor
        plan.isWorthwhile -> warnColor
        else -> dangerColor
    }
    val dirTag = if (plan.isLongSetup) "日內偏多試算" else "日內偏空試算"

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = rrColor.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$dirTag · 損益兩平需 ${plan.breakevenTicks} 檔（1檔=${dtFmtPrice(plan.tickSize, isTwMarket)}）",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = rrColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "淨 RR 1:${plan.netRr?.let { dtFmtDec2(it) } ?: "-"}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = rrColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("參考防守(${plan.stopLossReason})", fontSize = 10.5.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${dtFmtPrice(plan.stopLossPrice, isTwMarket)} (-${dtFmtDec2(plan.riskPct)}%)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = dangerColor
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("參考目標(${plan.targetReason})", fontSize = 10.5.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${dtFmtPrice(plan.targetPrice, isTwMarket)} (+${dtFmtDec2(plan.rewardPct)}%)",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = goodColor
                    )
                }
            }

            Text(
                text = plan.verdict,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = rrColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun DayTradeKeyLevelsSection(
    keyLevels: IntradayKeyLevels,
    orb30: OrbSignal?,
    currentPrice: Double,
    isTwMarket: Boolean,
    bullColor: Color,
    bearColor: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "日內關鍵價位（POC / 昨高低 / Pivot）",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Row 1: POC, ORB30, Prev H/L
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val pocLabel = keyLevels.pocPrice?.let { dtFmtPrice(it, isTwMarket) } ?: "-"
                val pocSub = keyLevels.pocVolume?.let { vol ->
                    if (isTwMarket) "${dtFormatLots(vol)} 張" else dtFormatShares(vol)
                } ?: "-"
                DayTradeLevelMiniCell(
                    label = "最大量價 POC",
                    value = pocLabel,
                    sub = pocSub,
                    color = if (keyLevels.pocPrice != null && currentPrice >= keyLevels.pocPrice) bullColor else bearColor,
                    modifier = Modifier.weight(1f)
                )
                DayTradeLevelMiniCell(
                    label = "ORB 30 分",
                    value = orb30?.let { "${dtFmtPrice(it.low, isTwMarket)}–${dtFmtPrice(it.high, isTwMarket)}" } ?: "-",
                    sub = orb30?.status?.label ?: "-",
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                DayTradeLevelMiniCell(
                    label = "昨低 / 昨高",
                    value = if (keyLevels.prevLow != null && keyLevels.prevHigh != null) {
                        "${dtFmtPrice(keyLevels.prevLow, isTwMarket)} / ${dtFmtPrice(keyLevels.prevHigh, isTwMarket)}"
                    } else "-",
                    sub = keyLevels.gapPct?.let { g ->
                        val f = when (keyLevels.gapFilled) {
                            true -> "已補"
                            false -> "未補"
                            null -> ""
                        }
                        "缺口 ${dtFmtSignedPct(g)} $f".trim()
                    } ?: "-",
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 2: Floor Pivot S2 / S1 / P / R1 / R2
            if (keyLevels.pivotP != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val items = listOf(
                        "S2" to keyLevels.pivotS2,
                        "S1" to keyLevels.pivotS1,
                        "P" to keyLevels.pivotP,
                        "R1" to keyLevels.pivotR1,
                        "R2" to keyLevels.pivotR2
                    )
                    items.forEach { (code, price) ->
                        val isRes = code.startsWith("R")
                        val isSup = code.startsWith("S")
                        val tint = when {
                            isRes -> Color(0xFFD84315)
                            isSup -> Color(0xFF00897B)
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(6.dp),
                            color = tint.copy(alpha = 0.09f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(code, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = tint)
                                Text(
                                    text = price?.let { dtFmtPrice(it, isTwMarket) } ?: "-",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayTradeLevelMiniCell(
    label: String,
    value: String,
    sub: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, fontSize = 10.5.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DayTradeOrderFlowSection(
    flow: OrderFlowSignal,
    isTwMarket: Boolean,
    bullColor: Color,
    bearColor: Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "盤口力道（內外盤與五檔失衡）",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = flow.label,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        flow.label.contains("買") -> bullColor
                        flow.label.contains("賣") -> bearColor
                        else -> Color.Gray
                    }
                )
            }

            if (flow.outerPercent != null && flow.innerPercent != null) {
                val outerFrac = (flow.outerPercent / 100.0).coerceIn(0.05, 0.95).toFloat()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .weight(outerFrac)
                            .fillMaxHeight()
                            .background(bullColor)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f - outerFrac)
                            .fillMaxHeight()
                            .background(bearColor)
                    )
                }
            }

            Text(
                text = flow.note,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isTwMarket && (flow.heaviestBidWallPrice != null || flow.heaviestAskWallPrice != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    flow.heaviestBidWallPrice?.let { p ->
                        Text(
                            text = "最大買牆：${dtFmtPrice(p, true)} (${dtFormatLots(flow.heaviestBidWallLots ?: 0L)}張)",
                            fontSize = 11.sp,
                            color = bullColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    flow.heaviestAskWallPrice?.let { p ->
                        Text(
                            text = "最大賣牆：${dtFmtPrice(p, true)} (${dtFormatLots(flow.heaviestAskWallLots ?: 0L)}張)",
                            fontSize = 11.sp,
                            color = bearColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

private fun dtFormatLots(lots: Long): String {
    val neg = lots < 0L
    val digits = abs(lots).toString()
    val sb = StringBuilder()
    for (i in digits.indices) {
        if (i > 0 && (digits.length - i) % 3 == 0) sb.append(',')
        sb.append(digits[i])
    }
    return if (neg) "-$sb" else sb.toString()
}

private fun dtFormatShares(shares: Long): String = when {
    shares >= 1_000_000L -> {
        val scaled = ((shares / 1_000_000.0) * 100.0).roundToLong()
        "${scaled / 100}.${(abs(scaled % 100)).toString().padStart(2, '0')}M"
    }
    shares >= 10_000L -> {
        val scaled = ((shares / 1_000.0) * 10.0).roundToLong()
        "${scaled / 10}.${abs(scaled % 10)}K"
    }
    else -> dtFormatLots(shares)
}

@Composable
private fun DayTradeTwChipSection(
    chip: TwChipDayTradeContext,
    goodColor: Color,
    warnColor: Color,
    dangerColor: Color
) {
    val flipper = chip.flipperSummary
    val riskColor = when (flipper?.riskLevel) {
        FlipperRiskLevel.HIGH -> dangerColor
        FlipperRiskLevel.MODERATE -> warnColor
        FlipperRiskLevel.LOW -> goodColor
        null -> Color.Gray
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "盤後短沖籌碼（當沖比＋統計隔日沖）",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (chip.latestDate.isNotBlank()) {
                    Text(
                        text = chip.latestDate,
                        fontSize = 10.5.sp,
                        color = Color.Gray
                    )
                }
            }

            if (chip.latestRatioPercent != null || chip.latestDayTradeLots != null) {
                val ratioStr = chip.latestRatioPercent?.let { "${dtFmtDec2(it)}%" } ?: "-"
                val avgStr = chip.avg5DayRatioPercent?.let { " · 近5日均 ${dtFmtDec2(it)}%" }.orEmpty()
                val lotsStr = chip.latestDayTradeLots?.let { "（當沖 ${dtFormatLots(it)} 張）" }.orEmpty()
                Text(
                    text = "官方當沖比：$ratioStr$lotsStr$avgStr",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (chip.shortSellSuspended) {
                Text(
                    text = "⚠ 證交所／櫃買公告暫停先賣後買當日沖銷",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = dangerColor
                )
            }

            if (flipper != null) {
                Text(
                    text = flipper.summary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = if (flipper.flipperBuyers.isNotEmpty()) riskColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (flipper.flipperBuyers.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        flipper.flipperBuyers.take(5).forEach { m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(riskColor.copy(alpha = 0.08f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${m.brokerName}（近期 ${m.nextDayFlipCount}/${m.buyAppearances} 次隔日賣）",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "+${dtFormatLots(m.latestNetBuyLots)}張 (${dtFmtDec2(m.volumeSharePercent)}%)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = riskColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
