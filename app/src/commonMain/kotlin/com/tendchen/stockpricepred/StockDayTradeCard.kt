package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
    symbol: String,
    quote: StockQuote?,
    detail: StockDetail?,
    referencePrice: Double?,
    monthlyAvgVolume: Long?,
    srSummary: SupportResistanceSummary?,
    nearestSupport: NearestSrLevel?,
    nearestResistance: NearestSrLevel?,
    intradaySrMode: IntradaySrDisplayMode,
    onSelectIntradaySrMode: (IntradaySrDisplayMode) -> Unit,
    usIntradayMode: UsIntradaySessionMode,
    onSelectUsIntradayMode: (UsIntradaySessionMode) -> Unit,
    recentTradesLimit: Int,
    onSelectRecentTradesLimit: (Int) -> Unit,
    report: DayTradeReport?,
    isLoading: Boolean,
    isTwMarket: Boolean,
    modifier: Modifier = Modifier
) {
    val bullColor = tradeBullColor(isTwMarket)
    val bearColor = tradeBearColor(isTwMarket)
    val neutralColor = tradeNeutralColor
    val warnColor = Color(0xFFEF6C00)
    val dangerColor = Color(0xFFE65100)
    val goodColor = Color(0xFF1565C0)

    val settingsStorage = remember { SettingsStorage() }
    var showDayTradeOverlay by remember {
        mutableStateOf(settingsStorage.getString("day_trade_tab_overlay", "true") != "false")
    }
    var intradayChartExpanded by remember { mutableStateOf(true) }
    var orderBookExpanded by remember { mutableStateOf(true) }
    var recentTradesExpanded by remember { mutableStateOf(true) }
    var priceVolumeExpanded by remember { mutableStateOf(false) }

    val dirColor = when (report?.direction) {
        DayTradeDirection.LONG_BIAS -> bullColor
        DayTradeDirection.SHORT_BIAS -> bearColor
        DayTradeDirection.NEUTRAL_WAIT -> neutralColor
        DayTradeDirection.AVOID -> dangerColor
        null -> Color.Gray
    }

    val suitColor = when (report?.suitability) {
        DayTradeSuitability.HIGH -> goodColor
        DayTradeSuitability.MODERATE -> neutralColor
        DayTradeSuitability.LOW -> dangerColor
        null -> Color.Gray
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Primary Verdict & Core Intraday Radar Card (immediately visible at top — no scrolling needed)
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
                // Header Row 1: Title + Score Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "當沖趨勢與風險評估",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (report != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = suitColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "${report.suitabilityScore} / 100 分",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = suitColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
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
                    // Header Row 2: Direction Badge + Suitability/Risk Badge (ample breathing room, never wraps)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = dirColor.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, dirColor.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "趨勢：${report.direction.label}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = dirColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = suitColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = report.suitability.label,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = suitColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Compact Suitability Score Progress Bar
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
                                .fillMaxWidth((report.suitabilityScore / 100f).coerceIn(0.04f, 1f))
                                .clip(RoundedCornerShape(3.dp))
                                .background(suitColor)
                        )
                    }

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
                                            Color(0xFFC62828)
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
                }
            }
        }

        // 2. Today's Intraday Price + VWAP Chart with Day-Trade Lines (ORB15/POC ON by default) & S/R Overlay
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
            nearestSupport = nearestSupport,
            nearestResistance = nearestResistance,
            srDisplayMode = intradaySrMode,
            onSelectSrDisplayMode = onSelectIntradaySrMode,
            usSessionMode = usIntradayMode,
            onSelectUsSessionMode = onSelectUsIntradayMode,
            extendedSessionLabel = effectiveExtLabel,
            extendedPrice = effectiveExtPrice,
            extendedChange = effectiveExtChange,
            extendedPercentChange = effectiveExtPct,
            overnightTrackHigh = detail?.overnightTrackHigh,
            overnightTrackLow = detail?.overnightTrackLow,
            overnightTrackCount = detail?.overnightTrackCount ?: 0,
            dayTradeOrbHigh = report?.orb15?.high,
            dayTradeOrbLow = report?.orb15?.low,
            dayTradePocPrice = report?.keyLevels?.pocPrice,
            showDayTradeOverlay = showDayTradeOverlay,
            onToggleDayTradeOverlay = { enabled ->
                showDayTradeOverlay = enabled
                settingsStorage.putString("day_trade_tab_overlay", enabled.toString())
            },
            regularSessionEndMin = detail?.regularSessionEndMin,
            isTwMarket = isTwMarket,
            isLoading = detail?.isLoading == true,
            isExpanded = intradayChartExpanded,
            onToggleExpanded = { intradayChartExpanded = !intradayChartExpanded }
        )

        // 3. Collapsible Day-Trade Line Guide (ORB15 / POC / VWAP), placed right under the chart
        DayTradeLineGuideCard(isTwMarket = isTwMarket)

        // 4. Detailed Intraday Structure Breakdown (Key Levels, Order Flow, TW Chip Detail, Highlights)
        if (report != null) {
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
                    Text(
                        text = "盤中結構與關鍵點位明細",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )

                    val twChip = report.twChipContext
                    if (isTwMarket && twChip != null) {
                        DayTradeTwChipSection(
                            chip = twChip,
                            goodColor = goodColor,
                            warnColor = warnColor,
                            dangerColor = dangerColor
                        )
                    }

                    DayTradeKeyLevelsSection(
                        keyLevels = report.keyLevels,
                        orb30 = report.orb30,
                        currentPrice = report.currentPrice,
                        isTwMarket = isTwMarket,
                        bullColor = bullColor,
                        bearColor = bearColor
                    )

                    report.orderFlow?.let { flow ->
                        DayTradeOrderFlowSection(
                            flow = flow,
                            isTwMarket = isTwMarket,
                            bullColor = bullColor,
                            bearColor = bearColor
                        )
                    }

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

        // 5. Live Intraday Overview: Open/High/Low/Amplitude/Limit + Today Volume vs 20D Avg + Inner/Outer Bar
        DayTradeLiveOverviewCard(
            quote = quote,
            detail = detail,
            referencePrice = referencePrice,
            monthlyAvgVolume = monthlyAvgVolume,
            volumeInfo = report?.volume,
            isTwMarket = isTwMarket
        )

        // 6. Support & Resistance Quick Reference Card (Nearest + Short/Medium/Long R2/R1/S1/S2)
        DayTradeSupportResistanceCard(
            srSummary = srSummary,
            nearestSupport = nearestSupport,
            nearestResistance = nearestResistance,
            isTwMarket = isTwMarket
        )

        // 6. TW 5-Level Order Book (上下五檔) - quick execution view without switching back
        if (isTwMarket) {
            TwOrderBookCard(
                orderBook = detail?.orderBook,
                referencePrice = referencePrice,
                isLoading = detail?.isLoading == true,
                isExpanded = orderBookExpanded,
                onToggleExpanded = { orderBookExpanded = !orderBookExpanded }
            )
        }

        // 7. Recent Trades (即時成交明細: 前五筆／前十筆)
        RecentTradesCard(
            trades = detail?.recentTrades.orEmpty(),
            referencePrice = referencePrice,
            isTwMarket = isTwMarket,
            isLoading = detail?.isLoading == true,
            errorMessage = detail?.errorMessage,
            isExpanded = recentTradesExpanded,
            onToggleExpanded = { recentTradesExpanded = !recentTradesExpanded },
            tradeLimit = recentTradesLimit,
            onSelectTradeLimit = onSelectRecentTradesLimit
        )

        // 8. TW Intraday Price-Volume Distribution (分價量表 - 預設收合，一點即展開確認堆量區)
        if (isTwMarket) {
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
}

@Composable
private fun DayTradeLiveOverviewCard(
    quote: StockQuote?,
    detail: StockDetail?,
    referencePrice: Double?,
    monthlyAvgVolume: Long?,
    volumeInfo: VolumeRvolSignal?,
    isTwMarket: Boolean
) {
    val goodColor = Color(0xFF00796B)
    val dangerColor = Color(0xFFC62828)
    val neutralColor = Color(0xFF546E7A)
    val innerColor = Color(0xFF2E7D32)
    val outerColor = Color(0xFFE53935)

    val currentPrice = quote?.currentPrice?.takeIf { it > 0.0 }
    val effectiveHigh = detail?.dayHigh ?: quote?.dayHigh
    val effectiveLow = detail?.dayLow ?: quote?.dayLow
    val effectiveAmplitude = detail?.amplitudePercent ?: run {
        val ref = referencePrice ?: quote?.previousClose?.toDouble()?.takeIf { it > 0.0 }
        if (effectiveHigh != null && effectiveLow != null && ref != null && ref > 0.0 && effectiveHigh >= effectiveLow) {
            ((effectiveHigh - effectiveLow) / ref) * 100.0
        } else {
            null
        }
    }
    val todayVol = detail?.totalVolume
    val estFullVol = volumeInfo?.estimatedFullDayVolume
    val rvol = volumeInfo?.rvol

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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "盤中即時概況與量能對比",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
                val updated = detail?.lastUpdated?.takeIf { it.isNotBlank() } ?: quote?.lastUpdated.orEmpty()
                if (updated.isNotBlank()) {
                    Text(
                        text = updated,
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }
            }

            // Row 1: 開盤 / 最高 / 最低 / 震幅
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DayTradeOverviewCell(
                    label = "開盤",
                    value = detail?.openPrice?.let { formatPriceText(it) } ?: "-",
                    valueColor = priceColorAgainstRef(detail?.openPrice, referencePrice, isTwMarket),
                    modifier = Modifier.weight(1f)
                )
                DayTradeOverviewCell(
                    label = "最高",
                    value = effectiveHigh?.let { formatPriceText(it) } ?: "-",
                    valueColor = priceColorAgainstRef(effectiveHigh, referencePrice, isTwMarket),
                    modifier = Modifier.weight(1f)
                )
                DayTradeOverviewCell(
                    label = "最低",
                    value = effectiveLow?.let { formatPriceText(it) } ?: "-",
                    valueColor = priceColorAgainstRef(effectiveLow, referencePrice, isTwMarket),
                    modifier = Modifier.weight(1f)
                )
                DayTradeOverviewCell(
                    label = "震幅",
                    value = effectiveAmplitude?.let { formatPercent2Decimals(it) } ?: "-",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(0.95f)
                )
            }

            // Row 1.5: TW 漲停 / 跌停 與距離現價空間
            if (isTwMarket && (detail?.limitUpPrice != null || detail?.limitDownPrice != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val upPrice = detail.limitUpPrice
                    val upDist = if (upPrice != null && currentPrice != null && currentPrice > 0.0) {
                        ((upPrice - currentPrice) / currentPrice) * 100.0
                    } else null
                    val downPrice = detail.limitDownPrice
                    val downDist = if (downPrice != null && currentPrice != null && currentPrice > 0.0) {
                        ((downPrice - currentPrice) / currentPrice) * 100.0
                    } else null

                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = trendColor(isPositive = true, isTwMarket = true).copy(alpha = 0.08f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("漲停", fontSize = 11.sp, color = Color.Gray)
                            Text(
                                text = upPrice?.let {
                                    val distStr = upDist?.let { d -> " (+${formatOneDecimal(d.coerceAtLeast(0.0))}%)" }.orEmpty()
                                    "${formatPriceText(it)}$distStr"
                                } ?: "-",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = trendColor(isPositive = true, isTwMarket = true),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        color = trendColor(isPositive = false, isTwMarket = true).copy(alpha = 0.08f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("跌停", fontSize = 11.sp, color = Color.Gray)
                            Text(
                                text = downPrice?.let {
                                    val distStr = downDist?.let { d -> " (${formatOneDecimal(d)}%)" }.orEmpty()
                                    "${formatPriceText(it)}$distStr"
                                } ?: "-",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = trendColor(isPositive = false, isTwMarket = true),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Row 2: 今日量 vs 20日均量 & 盤中推估全日量比較
            val volRatioPct = if (todayVol != null && monthlyAvgVolume != null && monthlyAvgVolume > 0L) {
                (todayVol.toDouble() / monthlyAvgVolume.toDouble()) * 100.0
            } else null
            val estRatioColor = when {
                rvol != null && rvol >= 1.2 -> goodColor
                rvol != null && rvol >= 0.75 -> neutralColor
                rvol != null -> dangerColor
                volRatioPct != null && volRatioPct >= 100.0 -> goodColor
                else -> neutralColor
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = estRatioColor.copy(alpha = 0.07f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "今日量 vs 月均量 (20日)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val statusBadge = when {
                            rvol != null -> "推估量比 ${dtFmtDec2(rvol)}x · ${volumeInfo.label}"
                            volRatioPct != null -> "達月均 ${formatOneDecimal(volRatioPct)}%"
                            else -> "等待量能資料"
                        }
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = estRatioColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = statusBadge,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = estRatioColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DayTradeOverviewCell(
                            label = "今日累積量",
                            value = todayVol?.let { fmtVol(it) } ?: "-",
                            valueColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        DayTradeOverviewCell(
                            label = "20日均量",
                            value = monthlyAvgVolume?.let { fmtVol(it) } ?: "-",
                            valueColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        DayTradeOverviewCell(
                            label = "預估全日量",
                            value = estFullVol?.let { fmtVol(it) } ?: "-",
                            valueColor = estRatioColor,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Visual bar comparing Today Volume & Projected Full-Day Volume against 20D Avg (= 100%)
                    if (monthlyAvgVolume != null && monthlyAvgVolume > 0L && (todayVol != null || estFullVol != null)) {
                        val actualRatio = (todayVol?.toDouble() ?: 0.0) / monthlyAvgVolume.toDouble()
                        val estRatio = (estFullVol?.toDouble() ?: actualRatio) / monthlyAvgVolume.toDouble()
                        val maxScale = maxOf(1.2, actualRatio, estRatio)
                        val actualFrac = (actualRatio / maxScale).toFloat().coerceIn(0.02f, 1f)
                        val estFrac = (estRatio / maxScale).toFloat().coerceIn(actualFrac, 1f)
                        val avgMarkerFrac = (1.0 / maxScale).toFloat().coerceIn(0.05f, 0.95f)

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            ) {
                                // Projected full-day volume shadow bar
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(estFrac)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(estRatioColor.copy(alpha = 0.30f))
                                )
                                // Actual cumulative volume bar
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(actualFrac)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(estRatioColor)
                                )
                                // 20-day average (100%) reference tick
                                Row(modifier = Modifier.fillMaxSize()) {
                                    Spacer(modifier = Modifier.weight(avgMarkerFrac))
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .fillMaxHeight()
                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                                    )
                                    Spacer(modifier = Modifier.weight((1f - avgMarkerFrac).coerceAtLeast(0.01f)))
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = volRatioPct?.let { "目前累積 ${formatOneDecimal(it)}% 月均量" } ?: "",
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                                Text(
                                    text = "標線 = 20日均量 (100%)",
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                }
            }

            // Row 3: 內外盤比例條 (台股或有內外盤資料時顯示)
            if (isTwMarket || detail?.innerVolume != null || detail?.outerVolume != null) {
                val innerVol = detail?.innerVolume
                val outerVol = detail?.outerVolume
                val innerPct = detail?.innerPercent
                val outerPct = detail?.outerPercent

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val innerPctSuffix = innerPct?.let { " (${formatPercentText(it)})" }.orEmpty()
                        val outerPctSuffix = outerPct?.let { " (${formatPercentText(it)})" }.orEmpty()
                        Text(
                            text = if (innerVol != null) "內盤 ${formatWithCommas(innerVol)}張$innerPctSuffix" else "內盤量: -",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (innerVol != null) innerColor else Color.Gray,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = if (outerVol != null) "外盤 ${formatWithCommas(outerVol)}張$outerPctSuffix" else "外盤量: -",
                            fontSize = 11.5.sp,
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

@Composable
private fun DayTradeOverviewCell(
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

@Composable
internal fun DayTradeSupportResistanceCard(
    srSummary: SupportResistanceSummary?,
    nearestSupport: NearestSrLevel?,
    nearestResistance: NearestSrLevel?,
    isTwMarket: Boolean
) {
    val supportColor = Color(0xFF00897B)
    val resistanceColor = Color(0xFFD84315)
    var isExpanded by remember { mutableStateOf(true) }
    var selectedTf by remember { mutableStateOf(SrTimeframe.SHORT) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "關鍵支撐與壓力位階",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (!isExpanded && (nearestSupport != null || nearestResistance != null)) {
                        val sText = nearestSupport?.let { "支 ${dtFmtPrice(it.zone.center, isTwMarket)}" } ?: ""
                        val rText = nearestResistance?.let { "壓 ${dtFmtPrice(it.zone.center, isTwMarket)}" } ?: ""
                        Text(
                            text = listOf(sText, rText).filter { it.isNotBlank() }.joinToString(" / "),
                            fontSize = 11.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "收合支撐壓力" else "展開支撐壓力",
                    tint = Color.Gray,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                if (srSummary == null) {
                    Text(
                        text = "歷史K線載入中或筆數不足，暫無法計算支撐壓力位階。",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Nearest Support & Nearest Resistance across timeframes
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                color = supportColor.copy(alpha = 0.09f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val supTag = nearestSupport?.let {
                                        "最近支撐(${it.shortTag} ${it.zone.code})"
                                    } ?: "最近支撐"
                                    Text(supTag, fontSize = 10.5.sp, color = supportColor, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = nearestSupport?.let { dtFmtPrice(it.zone.center, isTwMarket) } ?: "-",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = supportColor
                                    )
                                    Text(
                                        text = nearestSupport?.let {
                                            "距現價 ${formatOneDecimal(it.zone.distancePct)}% · ${it.zone.strength.label}支撐"
                                        } ?: "暫無下方支撐",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                color = resistanceColor.copy(alpha = 0.09f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val resTag = nearestResistance?.let {
                                        "最近壓力(${it.shortTag} ${it.zone.code})"
                                    } ?: "最近壓力"
                                    Text(resTag, fontSize = 10.5.sp, color = resistanceColor, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = nearestResistance?.let { dtFmtPrice(it.zone.center, isTwMarket) } ?: "-",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = resistanceColor
                                    )
                                    Text(
                                        text = nearestResistance?.let {
                                            val sign = if (it.zone.distancePct >= 0.0) "+" else ""
                                            "距現價 $sign${formatOneDecimal(it.zone.distancePct)}% · ${it.zone.strength.label}壓力"
                                        } ?: "暫無上方壓力",
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Timeframe selector: 短期 / 中期 / 長期
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SrTimeframe.entries.forEach { tf ->
                                val selected = selectedTf == tf
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                        .clickable { selectedTf = tf }
                                        .padding(vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${tf.label}(${tf.lookbackDesc})",
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        // Detailed R2 / R1 / S1 / S2 rows for selected timeframe
                        val horizon = srSummary.forTimeframe(selectedTf)
                        val orderedZones = horizon.resistances.reversed() + horizon.supports
                        if (orderedZones.isEmpty()) {
                            Text(
                                text = "此週期尚無明顯支撐壓力區間。",
                                fontSize = 11.5.sp,
                                color = Color.Gray
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                orderedZones.forEach { zone ->
                                    val zoneColor = if (zone.isResistance) resistanceColor else supportColor
                                    val sign = if (zone.distancePct >= 0.0) "+" else ""
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = zoneColor.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = zone.code,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = zoneColor,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = "${dtFmtPrice(zone.low, isTwMarket)}–${dtFmtPrice(zone.high, isTwMarket)}",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "$sign${formatOneDecimal(zone.distancePct)}%",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = zoneColor
                                            )
                                            Text(
                                                text = "${zone.strength.label}·${zone.touches}次",
                                                fontSize = 10.5.sp,
                                                color = Color.Gray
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
    }
}

@Composable
private fun DayTradeLineGuideCard(
    isTwMarket: Boolean
) {
    val settingsStorage = remember { SettingsStorage() }
    var isExpanded by remember {
        mutableStateOf(settingsStorage.getString("day_trade_line_guide_expanded", "false") == "true")
    }
    val orbBlue = Color(0xFF0288D1)
    val pocPurple = Color(0xFF8E24AA)
    val vwapAmber = Color(0xFFEF6C00)
    val goodColor = Color(0xFF00796B)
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
                        settingsStorage.putString("day_trade_line_guide_expanded", next.toString())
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
                        color = orbBlue.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "指南",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = orbBlue,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "當沖線操作說明（ORB15 / POC / VWAP）",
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
                        contentDescription = if (isExpanded) "收合當沖線操作說明" else "展開當沖線操作說明",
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

                    // 1. Line definitions
                    DayTradeGuideSection(
                        title = "1. 圖上三條關鍵線怎麼看",
                        accentColor = orbBlue
                    ) {
                        DayTradeGuideBullet(
                            tag = "ORB15",
                            tagColor = orbBlue,
                            text = "藍色區間帶＋上下虛線：開盤前 15 分鐘高低點，上緣為短線多方突破門檻、下緣為轉弱門檻。"
                        )
                        DayTradeGuideBullet(
                            tag = "POC",
                            tagColor = pocPurple,
                            text = "紫色虛線：今日成交量最密集、最多人換手的成本價位，常形成強力磁吸與支撐／壓力。"
                        )
                        DayTradeGuideBullet(
                            tag = "VWAP",
                            tagColor = vwapAmber,
                            text = "均價線：今日市場加權平均成本；股價站上代表買方平均獲利（偏多），跌破則平均套牢（偏空）。"
                        )
                    }

                    // 2. ORB15 tactics
                    DayTradeGuideSection(
                        title = "2. 遇到 ORB15（藍色區間）操作策略",
                        accentColor = orbBlue
                    ) {
                        Text(
                            text = "• 帶量向上突破上緣：順勢偏多，優先等回測上緣或 VWAP 不破再進場；跌回上緣或 VWAP 下方即停損。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• 帶量向下跌破下緣：順勢偏空／多單減碼，反彈測下緣或 VWAP 過不去偏空；重新站回上緣即停損。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• 假突破迅速跌回區間內：多頭力竭訊號，原多單立即停損不硬拗；一直在區間內震盪時宜觀望少做。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 3. POC tactics
                    DayTradeGuideSection(
                        title = "3. 遇到 POC（紫色最大量線）操作策略",
                        accentColor = pocPurple
                    ) {
                        Text(
                            text = "• 由下往上接近 POC：常遇解套賣壓；若帶量站上且外盤轉強，代表換手成功，壓力轉支撐。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• 由上往下回測 POC：常有支撐買盤；若跌破且反彈站不回，最大量區轉套牢壓，易加速走弱。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• POC 與 VWAP 重疊附近：支撐／壓力效力加倍，有效突破或跌破時走勢通常較乾脆。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 4. 4-point pre-trade checklist
                    DayTradeGuideSection(
                        title = "4. 下單前 4 項過濾檢查（避免假突破被巴）",
                        accentColor = goodColor
                    ) {
                        Text(
                            text = "• 量比 RVOL：突破 ORB15／POC 時建議 RVOL ≥ 1.2x 且外盤大於內盤；縮量突破易假破。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "• ATR 波幅消耗：若已消耗 ≥ 80% 代表日內空間所剩無幾，突破追價風險高，寧可放棄。",
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isTwMarket) {
                                "• 淨風報比與稅費：台股當沖成本約 0.32%（證交稅減半＋手續費），確認淨 RR ≥ 1.5 再出手。"
                            } else {
                                "• 淨風報比：扣除點差與滑價後，確認淨風報比至少 ≥ 1.5 再出手。"
                            },
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isTwMarket) {
                            Text(
                                text = "• 隔日沖分點風險：若隔日沖風險偏高，開盤 15–30 分鐘常先拉高倒貨，勿追早盤第一根急拉，等 ORB15 成形消化賣壓再評估。",
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = warnColor.copy(alpha = 0.08f)
                    ) {
                        Text(
                            text = "⚠ 紀律原則：進場前先設定停損位（如 ORB 邊界或 POC 破位），觸及即執行，切忌當沖虧損硬拗成留倉。本說明僅供研究參考，非投資建議。",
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
private fun DayTradeGuideSection(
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
private fun DayTradeGuideBullet(
    tag: String,
    tagColor: Color,
    text: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = tagColor.copy(alpha = 0.16f),
            modifier = Modifier.padding(top = 1.dp)
        ) {
            Text(
                text = tag,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = tagColor,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            text = text,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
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
