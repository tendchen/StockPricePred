package com.tendchen.stockpricepred

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

private val YearPalette5 = listOf(
    Color(0xFF90A4AE), // oldest
    Color(0xFF8E24AA),
    Color(0xFF00897B),
    Color(0xFFFB8C00),
    Color(0xFF1E88E5)  // latest
)
private val YearPaletteMid = Color(0xFFFB8C00)
private val YearPaletteLatest = Color(0xFF1E88E5)
private val GrossMarginColor = Color(0xFF00897B)
private val EpsPositiveColor = Color(0xFF1E88E5)
private val EpsNegativeColor = Color(0xFFE53935)
private val PriceOverlayColor = Color(0xFF7E57C2)
private val EstimateAccentColor = Color(0xFFFF8F00)
private val AccountsReceivableColor = Color(0xFFEF6C00)
private val ArHealthyColor = Color(0xFF2E7D32)
private val ArCautionColor = Color(0xFFEF6C00)
private val ArWarningColor = Color(0xFFD32F2F)

@Composable
fun FundamentalTabContent(
    fundamentalData: FundamentalData?,
    isTwMarket: Boolean,
    pricePoints: List<TechnicalPoint> = emptyList(),
    analystData: AnalystInsightsData? = null,
    currentPrice: Double? = null
) {
    val effectiveIsTw = fundamentalData?.isTwMarket ?: isTwMarket
    val settingsStorage = remember { SettingsStorage() }
    var showPriceBg by remember {
        mutableStateOf(settingsStorage.getString("fundamental_show_price_bg", "true") != "false")
    }

    if (fundamentalData == null || (fundamentalData.isLoading &&
            fundamentalData.monthlyRevenues.isEmpty() &&
            fundamentalData.quarterlyRevenues.isEmpty() &&
            fundamentalData.grossMargins.isEmpty() &&
            fundamentalData.epsSeries.isEmpty() &&
            fundamentalData.accountsReceivables.isEmpty() &&
            fundamentalData.annualDividends.isEmpty())
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 48.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
        }
        return
    }

    val hasAny = fundamentalData.monthlyRevenues.isNotEmpty() ||
        fundamentalData.quarterlyRevenues.isNotEmpty() ||
        fundamentalData.grossMargins.isNotEmpty() ||
        fundamentalData.epsSeries.isNotEmpty() ||
        fundamentalData.accountsReceivables.isNotEmpty() ||
        fundamentalData.annualDividends.isNotEmpty()

    if (!hasAny) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Text(
                text = fundamentalData.errorMessage ?: "目前查無基本面財報資料",
                fontSize = 14.sp,
                color = Color.Gray,
                modifier = Modifier.padding(20.dp)
            )
        }
        return
    }

    val todayDate = remember(effectiveIsTw) {
        epochSecToIsoDate(currentEpochSeconds(), if (effectiveIsTw) 28800L else -18000L)
    }
    val livePricePoints = remember(pricePoints, currentPrice, todayDate) {
        appendLivePricePoint(pricePoints, currentPrice, todayDate)
    }
    val activePricePoints = if (showPriceBg) livePricePoints else emptyList()
    val quarterlyEstimates = analystData?.quarterlyEstimates.orEmpty()
    val mergedQuarterlyRevenues = remember(fundamentalData.quarterlyRevenues, quarterlyEstimates) {
        mergeRevenueEstimates(fundamentalData.quarterlyRevenues, quarterlyEstimates)
    }
    val mergedEpsSeries = remember(fundamentalData.epsSeries, quarterlyEstimates) {
        mergeEpsEstimates(fundamentalData.epsSeries, quarterlyEstimates)
    }
    val arHealth = remember(fundamentalData.accountsReceivables, fundamentalData.quarterlyRevenues) {
        computeAccountsReceivableHealth(
            accountsReceivables = fundamentalData.accountsReceivables,
            quarterlyRevenues = fundamentalData.quarterlyRevenues
        )
    }
    val hasEstimates = quarterlyEstimates.any { it.hasEps || it.hasRevenue }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Price Overlay Toggle Bar
        if (livePricePoints.isNotEmpty()) {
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
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(PriceOverlayColor)
                    )
                    Text(
                        text = "等比對照股價走勢（延伸至現價）",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val next = !showPriceBg
                            showPriceBg = next
                            settingsStorage.putString("fundamental_show_price_bg", next.toString())
                        },
                    shape = RoundedCornerShape(8.dp),
                    color = if (showPriceBg) {
                        PriceOverlayColor.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val tint = if (showPriceBg) PriceOverlayColor else Color.Gray
                        Text(
                            text = if (showPriceBg) "股價對照 開" else "股價對照 關",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tint,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (showPriceBg) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "已開啟",
                                tint = tint,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }

        // 1. Revenue Chart: 5-Year Monthly (1~12月) for TW, or Quarterly Revenue (+ estimates) for US
        if (fundamentalData.monthlyRevenues.isNotEmpty()) {
            MonthlyRevenue5YearCard(
                revenues = fundamentalData.monthlyRevenues,
                currency = fundamentalData.currency,
                pricePoints = activePricePoints,
                isTwMarket = effectiveIsTw,
                quarterlyEstimates = quarterlyEstimates
            )
        } else if (mergedQuarterlyRevenues.isNotEmpty()) {
            MetricTrendCard(
                title = formatMetricRangeTitle(mergedQuarterlyRevenues, "季營收"),
                subtitle = if (!effectiveIsTw) "美股採季報制" else null,
                points = mergedQuarterlyRevenues,
                lineColor = YearPaletteLatest,
                isBarChart = true,
                pricePoints = activePricePoints,
                isTwMarket = effectiveIsTw,
                useIndexedPriceScale = true,
                valueFormatter = { formatRevenueValue(it, fundamentalData.currency) }
            )
        } else {
            EmptyFundamentalCard(
                title = "近五年月營收走勢圖 (1~12月)",
                message = "目前無月營收資料"
            )
        }

        // 1.5 Accounts Receivable vs Stock Price + DSO & Growth Comparison Alert
        if (fundamentalData.accountsReceivables.isNotEmpty()) {
            MetricTrendCard(
                title = formatMetricRangeTitle(fundamentalData.accountsReceivables, "應收帳款"),
                subtitle = "應收帳款 vs 股價",
                points = fundamentalData.accountsReceivables,
                lineColor = AccountsReceivableColor,
                isBarChart = true,
                pricePoints = activePricePoints,
                isTwMarket = effectiveIsTw,
                useIndexedPriceScale = true,
                valueFormatter = { formatRevenueValue(it, fundamentalData.currency) },
                activeSubDetailProvider = { _, pt ->
                    val detail = arHealth?.perQuarterDetails?.get(pt.periodDate)
                    if (detail != null) {
                        val parts = buildList {
                            detail.dsoDays?.let { add("DSO ${formatOneDecimal(it)}天") }
                            detail.arYoYPct?.let { pct ->
                                val s = if (pct >= 0.0) "+" else ""
                                add("YoY $s${formatOneDecimal(pct)}%")
                            }
                            detail.arQoQPct?.let { pct ->
                                val s = if (pct >= 0.0) "+" else ""
                                add("QoQ $s${formatOneDecimal(pct)}%")
                            }
                        }
                        parts.joinToString(" · ").ifBlank { null }
                    } else null
                },
                bottomContent = arHealth?.let { health ->
                    { AccountsReceivableHealthPanel(health = health) }
                }
            )
        }

        // 2. Gross Margin Chart (%)
        if (fundamentalData.grossMargins.isNotEmpty()) {
            MetricTrendCard(
                title = "${formatMetricRangeTitle(fundamentalData.grossMargins, "毛利率")} (%)",
                subtitle = "逐季毛利率",
                points = fundamentalData.grossMargins,
                lineColor = GrossMarginColor,
                isBarChart = false,
                pricePoints = activePricePoints,
                isTwMarket = effectiveIsTw,
                useIndexedPriceScale = false,
                valueFormatter = { "${formatOneDecimal(it)}%" }
            )
        } else {
            EmptyFundamentalCard(
                title = "近五年毛利率走勢圖 (%)",
                message = "目前無毛利率資料"
            )
        }

        // 3. EPS Chart (+ estimates) + 5-Year Annual Summary
        if (mergedEpsSeries.isNotEmpty() || fundamentalData.annualEpsSummaries.isNotEmpty()) {
            EpsTrendCard(
                epsSeries = mergedEpsSeries,
                annualSummaries = fundamentalData.annualEpsSummaries,
                currency = fundamentalData.currency,
                pricePoints = activePricePoints,
                isTwMarket = effectiveIsTw
            )
        } else {
            EmptyFundamentalCard(
                title = "近五年 EPS 走勢圖",
                message = "目前無 EPS 資料"
            )
        }

        // 4. 5-Year Dividend Data
        if (fundamentalData.annualDividends.isNotEmpty()) {
            Dividend5YearCard(
                dividends = fundamentalData.annualDividends,
                currency = fundamentalData.currency,
                isTwMarket = effectiveIsTw
            )
        } else {
            EmptyFundamentalCard(
                title = "近五年股利資料",
                message = "近五年無股利發放紀錄"
            )
        }

        val estimateNote = if (hasEstimates) "；下季預估來自 Yahoo Finance 法人共識（毛利率無免費預估）" else ""
        val hasSecHistory = !effectiveIsTw &&
            (fundamentalData.grossMargins.size >= 8 || fundamentalData.quarterlyRevenues.size >= 8)
        Text(
            text = if (effectiveIsTw) {
                "資料來源：FinMind 公開財報／月營收／股利資料$estimateNote（點擊或長按圖表可檢視各期數值與股價對照）"
            } else if (hasSecHistory) {
                "資料來源：SEC EDGAR 官方五年財報、Yahoo Finance 股利資料$estimateNote（點擊或長按圖表可檢視各期數值與股價對照）"
            } else {
                "資料來源：Yahoo Finance 公開財報與股利資料$estimateNote（點擊或長按圖表可檢視各期數值與股價對照）"
            },
            fontSize = 11.sp,
            color = Color.Gray
        )
    }
}

@Composable
private fun MonthlyRevenue5YearCard(
    revenues: List<MonthlyRevenuePoint>,
    currency: String,
    pricePoints: List<TechnicalPoint> = emptyList(),
    isTwMarket: Boolean = true,
    quarterlyEstimates: List<QuarterlyConsensusEstimate> = emptyList()
) {
    val years = remember(revenues) { revenues.map { it.year }.distinct().sorted().takeLast(5) }
    val yearColors = remember(years) {
        val palette = YearPalette5.takeLast(years.size)
        years.mapIndexed { idx, yr -> yr to (palette.getOrNull(idx) ?: YearPaletteLatest) }.toMap()
    }
    val byYearMonth = remember(revenues) {
        revenues.associateBy { it.year to it.month }
    }
    val monthlyPriceSeries = remember(revenues, pricePoints) {
        buildLatestYearMonthlyPriceSeries(revenues, pricePoints)
    }
    val pricePrefix = if (isTwMarket) "" else "$"

    val latestPoint = revenues.lastOrNull()
    var selectedMonth by remember(revenues) { mutableStateOf(latestPoint?.month ?: 12) }
    var chartWidthPx by remember { mutableStateOf(1f) }

    fun mapXToMonth(x: Float, widthPx: Float): Int {
        if (widthPx <= 0f) return 1
        val pad = widthPx * 0.04f
        val usable = (widthPx - 2f * pad).coerceAtLeast(1f)
        val ratio = ((x - pad) / usable).coerceIn(0f, 1f)
        return (ratio * 11f).roundToInt().coerceIn(0, 11) + 1
    }

    val maxRev = revenues.maxOfOrNull { it.revenue }?.coerceAtLeast(1.0) ?: 1.0
    val minRev = revenues.minOfOrNull { it.revenue } ?: 0.0
    val yMin = (minRev * 0.85).coerceAtLeast(0.0)
    val yMax = maxRev * 1.08
    val yRange = (yMax - yMin).coerceAtLeast(1.0)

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
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "近五年月營收走勢圖 (1~12月)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    years.forEach { yr ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(yearColors[yr] ?: YearPaletteLatest)
                            )
                            Text(
                                text = "$yr",
                                fontSize = 12.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (monthlyPriceSeries != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(10.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(PriceOverlayColor)
                            )
                            Text(
                                text = "${monthlyPriceSeries.year}股價",
                                fontSize = 11.sp,
                                color = PriceOverlayColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Selected Month Comparison Readout (3 items per row so 5 years never wrap)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedMonth}月營收比較",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val monthPrice = monthlyPriceSeries?.monthEndPrices?.get(selectedMonth)
                        if (monthlyPriceSeries != null && monthPrice != null) {
                            Text(
                                text = "${monthlyPriceSeries.year}年${selectedMonth}月股價 $pricePrefix${formatPriceText(monthPrice)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PriceOverlayColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    val yearRows = remember(years) { years.chunked(3) }
                    yearRows.forEach { rowYears ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowYears.forEach { yr ->
                                val value = byYearMonth[yr to selectedMonth]?.revenue
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(yearColors[yr] ?: YearPaletteLatest)
                                        )
                                        Text(
                                            text = "${yr}年",
                                            fontSize = 11.sp,
                                            color = Color.Gray,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                    Text(
                                        text = value?.let { formatRevenueValue(it, currency) } ?: "-",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            repeat(3 - rowYears.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 1~12 Month Multi-Year Line Chart
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { if (it.width > 0) chartWidthPx = it.width.toFloat() }
                    .pointerInput(revenues) {
                        detectTapGestures { offset ->
                            selectedMonth = mapXToMonth(offset.x, chartWidthPx)
                        }
                    }
                    .pointerInput(revenues) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                selectedMonth = mapXToMonth(offset.x, chartWidthPx)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                selectedMonth = mapXToMonth(change.position.x, chartWidthPx)
                            }
                        )
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (monthlyPriceSeries != null && monthlyPriceSeries.points.isNotEmpty()) {
                        val pMin = monthlyPriceSeries.points.minOf { it.price }
                        val pMax = monthlyPriceSeries.points.maxOf { it.price }
                        Text(
                            text = "${monthlyPriceSeries.year}股價 $pricePrefix${formatPriceText(pMin)} ~ $pricePrefix${formatPriceText(pMax)}",
                            fontSize = 10.sp,
                            color = PriceOverlayColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Text(
                        text = "最高 ${formatRevenueValue(maxRev, currency)}",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(165.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val padX = w * 0.04f
                    val usableW = (w - 2f * padX).coerceAtLeast(1f)

                    fun xOfMonth(m: Int): Float = padX + ((m - 1).toFloat() / 11f) * usableW
                    fun yOfRev(v: Double): Float = (h - ((v - yMin) / yRange).toFloat() * h).coerceIn(4.dp.toPx(), h - 4.dp.toPx())

                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    listOf(0.15f, 0.5f, 0.85f).forEach { frac ->
                        val y = h * frac
                        drawLine(Color.Gray.copy(alpha = 0.2f), Offset(padX, y), Offset(w - padX, y), 1.dp.toPx(), pathEffect = dash)
                    }

                    // Background Stock Price Area & Line for latest year
                    if (monthlyPriceSeries != null && monthlyPriceSeries.points.size >= 2) {
                        drawBackgroundPriceSeries(
                            overlayPoints = monthlyPriceSeries.points,
                            padX = padX,
                            usableW = usableW,
                            chartHeight = h
                        )
                    }

                    // Selected month vertical guide
                    val selX = xOfMonth(selectedMonth)
                    drawLine(
                        color = Color(0xFF546E7A).copy(alpha = 0.7f),
                        start = Offset(selX, 0f),
                        end = Offset(selX, h),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dash
                    )

                    // Draw each year's curve across months 1..12
                    years.forEachIndexed { yrIdx, yr ->
                        val color = yearColors[yr] ?: YearPaletteLatest
                        val isLatestYear = yrIdx == years.lastIndex
                        val strokePx = if (isLatestYear) 2.5.dp.toPx() else 1.7.dp.toPx()
                        val path = Path()
                        var started = false
                        for (m in 1..12) {
                            val pt = byYearMonth[yr to m]
                            if (pt != null) {
                                val x = xOfMonth(m)
                                val y = yOfRev(pt.revenue)
                                if (!started) {
                                    path.moveTo(x, y)
                                    started = true
                                } else {
                                    path.lineTo(x, y)
                                }
                            } else {
                                started = false
                            }
                        }
                        if (started) {
                            drawPath(path = path, color = color, style = Stroke(width = strokePx))
                        }

                        // Draw data dots
                        for (m in 1..12) {
                            val pt = byYearMonth[yr to m] ?: continue
                            val x = xOfMonth(m)
                            val y = yOfRev(pt.revenue)
                            val r = if (m == selectedMonth) 4.8.dp.toPx() else if (isLatestYear) 2.8.dp.toPx() else 2.dp.toPx()
                            if (m == selectedMonth) {
                                drawCircle(Color.White, radius = r + 1.5.dp.toPx(), center = Offset(x, y))
                            }
                            drawCircle(color, radius = r, center = Offset(x, y))
                        }
                    }
                }

                // 1..12 Month Labels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (m in 1..12) {
                        Text(
                            text = "$m",
                            fontSize = 10.sp,
                            fontWeight = if (m == selectedMonth) FontWeight.Bold else FontWeight.Normal,
                            color = if (m == selectedMonth) MaterialTheme.colorScheme.primary else Color.Gray,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Consensus Quarterly Revenue Estimates Strip (for TW stocks with Yahoo analyst coverage)
            val revEstimates = remember(quarterlyEstimates) { quarterlyEstimates.filter { it.hasRevenue } }
            if (revEstimates.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EstimateAccentColor.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(EstimateAccentColor)
                                )
                                Text(
                                    text = "法人預估季營收（市場共識）",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EstimateAccentColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Text(
                                text = "單季合計",
                                fontSize = 10.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            revEstimates.take(2).forEach { est ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                                            RoundedCornerShape(6.dp)
                                        )
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = est.label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        if (est.revenueAnalysts != null) {
                                            Text(
                                                text = "${est.revenueAnalysts}位",
                                                fontSize = 10.sp,
                                                color = Color.Gray,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    Text(
                                        text = formatRevenueValue(est.revenueAvg!!, currency),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EstimateAccentColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    val yoyStr = est.revenueGrowthPct?.let { pct ->
                                        val s = if (pct >= 0.0) "+" else ""
                                        "YoY $s${formatOneDecimal(pct)}%"
                                    }
                                    val rangeStr = if (est.revenueLow != null && est.revenueHigh != null) {
                                        "${formatRevenueValue(est.revenueLow, currency)}~${formatRevenueValue(est.revenueHigh, currency)}"
                                    } else null
                                    val detailLine = listOfNotNull(yoyStr, rangeStr).joinToString(" · ")
                                    if (detailLine.isNotBlank()) {
                                        Text(
                                            text = detailLine,
                                            fontSize = 10.sp,
                                            color = Color.Gray,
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
    }
}

@Composable
private fun MetricTrendCard(
    title: String,
    subtitle: String?,
    points: List<FundamentalMetricPoint>,
    lineColor: Color,
    isBarChart: Boolean,
    pricePoints: List<TechnicalPoint> = emptyList(),
    isTwMarket: Boolean = true,
    useIndexedPriceScale: Boolean = false,
    valueFormatter: (Double) -> String,
    activeSubDetailProvider: ((Int, FundamentalMetricPoint) -> String?)? = null,
    bottomContent: (@Composable () -> Unit)? = null
) {
    val defaultIdx = remember(points) {
        points.indexOfFirst { it.isEstimate }.takeIf { it >= 0 } ?: points.lastIndex.coerceAtLeast(0)
    }
    var selectedIdx by remember(points) { mutableStateOf(defaultIdx) }
    var chartWidthPx by remember { mutableStateOf(1f) }
    val countState = rememberUpdatedState(points.size)

    val priceOverlay = remember(points, pricePoints, useIndexedPriceScale) {
        buildMetricPriceOverlay(
            metricPoints = points,
            pricePoints = pricePoints,
            useIndexedScale = useIndexedPriceScale,
            extendToLatestPrice = true
        )
    }
    val totalXSpanState = rememberUpdatedState(
        priceOverlay.totalXSpan.coerceAtLeast((points.size - 1).coerceAtLeast(1).toDouble())
    )
    val pricePrefix = if (isTwMarket) "" else "$"
    val hasEstimates = remember(points) { points.any { it.isEstimate } }
    val lastActualIdx = remember(points) { points.indexOfLast { !it.isEstimate } }

    fun mapXToIdx(x: Float, widthPx: Float, count: Int, span: Double): Int {
        if (count <= 1 || widthPx <= 0f) return 0
        val pad = widthPx * 0.05f
        val usable = (widthPx - 2f * pad).coerceAtLeast(1f)
        val ratio = ((x - pad) / usable).coerceIn(0f, 1f)
        return (ratio * span).roundToInt().coerceIn(0, count - 1)
    }

    val safeIdx = selectedIdx.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val activePoint = points[safeIdx]
    val activePeriodPrice = remember(activePoint.periodDate, activePoint.isEstimate, pricePoints) {
        if (activePoint.isEstimate) null else findNearestPriceOnOrBefore(activePoint.periodDate, pricePoints)
    }

    val minActualOrEst = points.minOfOrNull { it.value } ?: 0.0
    val maxActualOrEst = points.maxOfOrNull { it.value } ?: 1.0
    val whiskerMin = points.mapNotNull { it.estimateLow }.minOrNull()
        ?.coerceAtLeast(minActualOrEst - abs(maxActualOrEst - minActualOrEst).coerceAtLeast(1.0) * 0.4)
    val whiskerMax = points.mapNotNull { it.estimateHigh }.maxOrNull()
        ?.coerceAtMost(maxActualOrEst + abs(maxActualOrEst - minActualOrEst).coerceAtLeast(1.0) * 0.45)

    var rawMinVal = minOf(minActualOrEst, whiskerMin ?: minActualOrEst)
    var rawMaxVal = maxOf(maxActualOrEst, whiskerMax ?: maxActualOrEst)
    if (priceOverlay.isProportional) {
        priceOverlay.minEquivValue?.let { rawMinVal = minOf(rawMinVal, it) }
        priceOverlay.maxEquivValue?.let { rawMaxVal = maxOf(rawMaxVal, it) }
    }
    val padVal = ((rawMaxVal - rawMinVal) * 0.14).coerceAtLeast(if (isBarChart) 0.2 else 0.5)
    val yMin = if (isBarChart) minOf(0.0, rawMinVal - padVal) else rawMinVal - padVal
    val yMax = if (isBarChart) maxOf(0.0, rawMaxVal + padVal) else rawMaxVal + padVal
    val yRange = (yMax - yMin).coerceAtLeast(0.01)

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                if (!subtitle.isNullOrBlank()) {
                    Text(text = subtitle, fontSize = 11.sp, color = Color.Gray)
                }
            }

            // Active point readout (+ estimate details or corresponding stock price)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (activePoint.isEstimate) {
                            EstimateAccentColor.copy(alpha = 0.10f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${activePoint.label} (${activePoint.periodDate})",
                            fontSize = 12.sp,
                            fontWeight = if (activePoint.isEstimate) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (activePoint.isEstimate) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = EstimateAccentColor.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = "法人預估",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EstimateAccentColor,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    if (activePoint.isEstimate) {
                        val parts = buildList {
                            if (activePoint.estimateLow != null && activePoint.estimateHigh != null) {
                                add("區間 ${valueFormatter(activePoint.estimateLow)}~${valueFormatter(activePoint.estimateHigh)}")
                            }
                            activePoint.yoyGrowthPct?.let { pct ->
                                val s = if (pct >= 0.0) "+" else ""
                                add("YoY $s${formatOneDecimal(pct)}%")
                            }
                            activePoint.analystCount?.let { add("${it}位分析師") }
                        }
                        if (parts.isNotEmpty()) {
                            Text(
                                text = parts.joinToString(" · "),
                                fontSize = 11.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        val subDetail = activeSubDetailProvider?.invoke(safeIdx, activePoint)
                        if (activePeriodPrice != null) {
                            Text(
                                text = "同期股價 $pricePrefix${formatPriceText(activePeriodPrice)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = PriceOverlayColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        if (!subDetail.isNullOrBlank()) {
                            Text(
                                text = subDetail,
                                fontSize = 11.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = valueFormatter(activePoint.value),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (activePoint.isEstimate) EstimateAccentColor else lineColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { if (it.width > 0) chartWidthPx = it.width.toFloat() }
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            selectedIdx = mapXToIdx(offset.x, chartWidthPx, countState.value, totalXSpanState.value)
                        }
                    }
                    .pointerInput(points) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                selectedIdx = mapXToIdx(offset.x, chartWidthPx, countState.value, totalXSpanState.value)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                selectedIdx = mapXToIdx(change.position.x, chartWidthPx, countState.value, totalXSpanState.value)
                            }
                        )
                    }
            ) {
                // Legend & Scale Header
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (priceOverlay.points.size >= 2) {
                            val latestP = priceOverlay.latestPrice
                            val pctText = priceOverlay.priceChangePct?.let { pct ->
                                val s = if (pct >= 0.0) "+" else ""
                                " ($s${formatOneDecimal(pct)}%)"
                            }.orEmpty()
                            val priceTag = if (priceOverlay.isProportional) {
                                "等比股價 現價 $pricePrefix${latestP?.let { formatPriceText(it) } ?: "-"}$pctText"
                            } else {
                                "股價走勢 現價 $pricePrefix${latestP?.let { formatPriceText(it) } ?: "-"}"
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(10.dp)
                                        .height(2.5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(PriceOverlayColor)
                                )
                                Text(
                                    text = priceTag,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PriceOverlayColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }

                        if (hasEstimates) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(EstimateAccentColor)
                                )
                                Text(
                                    text = "法人預估",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = EstimateAccentColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                priceOverlay.isProportional && priceOverlay.baseLabel.isNotBlank() ->
                                    "基準 ${priceOverlay.baseLabel}起（與指標同比例縮放）"
                                priceOverlay.points.size >= 2 -> {
                                    val pMin = priceOverlay.points.minOf { it.price }
                                    val pMax = priceOverlay.points.maxOf { it.price }
                                    "股價區間 $pricePrefix${formatPriceText(pMin)} ~ $pricePrefix${formatPriceText(pMax)}"
                                }
                                else -> ""
                            },
                            fontSize = 10.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "高 ${valueFormatter(maxActualOrEst)} / 低 ${valueFormatter(minActualOrEst)}",
                            fontSize = 10.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(155.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val padX = w * 0.05f
                    val usableW = (w - 2f * padX).coerceAtLeast(1f)
                    val count = points.size
                    val totalSpan = totalXSpanState.value.toFloat().coerceAtLeast(1f)

                    fun xOf(i: Int): Float = if (count <= 1) w / 2f else padX + (i.toFloat() / totalSpan) * usableW
                    fun yOf(v: Double): Float = (h - ((v - yMin) / yRange).toFloat() * h).coerceIn(6.dp.toPx(), h - 6.dp.toPx())

                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    val estDash = PathEffect.dashPathEffect(floatArrayOf(8f, 5f), 0f)
                    listOf(0.15f, 0.5f, 0.85f).forEach { frac ->
                        val y = h * frac
                        drawLine(Color.Gray.copy(alpha = 0.2f), Offset(padX, y), Offset(w - padX, y), 1.dp.toPx(), pathEffect = dash)
                    }

                    // Selected vertical guide
                    val selX = xOf(safeIdx)
                    drawLine(
                        color = Color(0xFF546E7A).copy(alpha = 0.55f),
                        start = Offset(selX, 0f),
                        end = Offset(selX, h),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dash
                    )

                    if (isBarChart) {
                        val zeroY = yOf(0.0)
                        drawLine(Color.Gray.copy(alpha = 0.5f), Offset(padX, zeroY), Offset(w - padX, zeroY), 1.dp.toPx())
                        val step = if (count > 1) usableW / (totalSpan + 1f) else usableW * 0.35f
                        val barW = (step * 0.55f).coerceIn(6.dp.toPx(), 24.dp.toPx())

                        points.forEachIndexed { idx, pt ->
                            val cx = xOf(idx)
                            val vy = yOf(pt.value)
                            val top = minOf(zeroY, vy)
                            val barH = abs(vy - zeroY).coerceAtLeast(2.dp.toPx())
                            if (pt.isEstimate) {
                                val alpha = if (idx == safeIdx) 0.38f else 0.20f
                                drawRect(
                                    color = EstimateAccentColor.copy(alpha = alpha),
                                    topLeft = Offset(cx - barW / 2f, top),
                                    size = Size(barW, barH)
                                )
                                drawRect(
                                    color = EstimateAccentColor.copy(alpha = 0.9f),
                                    topLeft = Offset(cx - barW / 2f, top),
                                    size = Size(barW, barH),
                                    style = Stroke(width = 1.4.dp.toPx(), pathEffect = estDash)
                                )
                                // Analyst estimate low ~ high range whisker
                                val low = pt.estimateLow
                                val high = pt.estimateHigh
                                if (low != null && high != null && high > low) {
                                    val yLow = yOf(low)
                                    val yHigh = yOf(high)
                                    val capHalf = 3.5.dp.toPx()
                                    drawLine(
                                        color = EstimateAccentColor.copy(alpha = 0.85f),
                                        start = Offset(cx, yHigh),
                                        end = Offset(cx, yLow),
                                        strokeWidth = 1.4.dp.toPx()
                                    )
                                    drawLine(
                                        color = EstimateAccentColor.copy(alpha = 0.85f),
                                        start = Offset(cx - capHalf, yHigh),
                                        end = Offset(cx + capHalf, yHigh),
                                        strokeWidth = 1.4.dp.toPx()
                                    )
                                    drawLine(
                                        color = EstimateAccentColor.copy(alpha = 0.85f),
                                        start = Offset(cx - capHalf, yLow),
                                        end = Offset(cx + capHalf, yLow),
                                        strokeWidth = 1.4.dp.toPx()
                                    )
                                }
                            } else {
                                val barColor = if (pt.value >= 0.0) lineColor else EpsNegativeColor
                                val alpha = if (idx == safeIdx) 0.90f else 0.48f
                                drawRect(
                                    color = barColor.copy(alpha = alpha),
                                    topLeft = Offset(cx - barW / 2f, top),
                                    size = Size(barW, barH)
                                )
                            }
                        }
                    }

                    // Connecting trend line (solid for actuals, dashed amber for estimates)
                    if (lastActualIdx >= 0) {
                        val actualPath = Path()
                        for (idx in 0..lastActualIdx) {
                            val x = xOf(idx)
                            val y = yOf(points[idx].value)
                            if (idx == 0) actualPath.moveTo(x, y) else actualPath.lineTo(x, y)
                        }
                        if (lastActualIdx > 0) {
                            drawPath(path = actualPath, color = lineColor, style = Stroke(width = 2.2.dp.toPx()))
                        }
                    }
                    if (hasEstimates) {
                        val startEstIdx = if (lastActualIdx >= 0) lastActualIdx else 0
                        if (startEstIdx < points.lastIndex) {
                            val estPath = Path()
                            for (idx in startEstIdx..points.lastIndex) {
                                val x = xOf(idx)
                                val y = yOf(points[idx].value)
                                if (idx == startEstIdx) estPath.moveTo(x, y) else estPath.lineTo(x, y)
                            }
                            drawPath(
                                path = estPath,
                                color = EstimateAccentColor,
                                style = Stroke(width = 2.2.dp.toPx(), pathEffect = estDash)
                            )
                        }
                    }

                    // Stock Price Overlay (proportional on shared Y-axis when available, or dual-axis min-max; extends to today)
                    if (priceOverlay.points.size >= 2) {
                        if (priceOverlay.isProportional &&
                            priceOverlay.baseMetricValue != null &&
                            priceOverlay.basePrice != null &&
                            priceOverlay.basePrice > 0.0
                        ) {
                            drawProportionalPriceSeries(
                                overlayPoints = priceOverlay.points,
                                baseMetricValue = priceOverlay.baseMetricValue,
                                basePrice = priceOverlay.basePrice,
                                padX = padX,
                                usableW = usableW,
                                chartHeight = h,
                                yOfMetric = ::yOf
                            )
                        } else {
                            drawBackgroundPriceSeries(
                                overlayPoints = priceOverlay.points,
                                padX = padX,
                                usableW = usableW,
                                chartHeight = h
                            )
                        }
                    }

                    // Metric data nodes on top
                    points.forEachIndexed { idx, pt ->
                        val x = xOf(idx)
                        val y = yOf(pt.value)
                        if (pt.isEstimate) {
                            val r = if (idx == safeIdx) 5.dp.toPx() else 3.6.dp.toPx()
                            drawCircle(Color.White, radius = r, center = Offset(x, y))
                            drawCircle(
                                color = EstimateAccentColor,
                                radius = r,
                                center = Offset(x, y),
                                style = Stroke(width = 2.2.dp.toPx())
                            )
                        } else {
                            val dotColor = if (isBarChart && pt.value < 0.0) EpsNegativeColor else lineColor
                            if (idx == safeIdx) {
                                drawCircle(Color.White, radius = 5.8.dp.toPx(), center = Offset(x, y))
                                drawCircle(dotColor, radius = 4.2.dp.toPx(), center = Offset(x, y))
                            } else {
                                drawCircle(dotColor, radius = 2.8.dp.toPx(), center = Offset(x, y))
                            }
                        }
                    }
                }

                // Period Labels — positioned at exact Canvas xOf(idx) coordinates so every tick aligns with its bar/dot
                val priceExtendedPastBars = priceOverlay.totalXSpan > (points.size - 1).toDouble() + 0.05
                val totalSpanF = totalXSpanState.value.toFloat().coerceAtLeast(1f)
                val primaryColor = MaterialTheme.colorScheme.primary
                val tickIndices = remember(points.size, priceExtendedPastBars) {
                    selectChartXTickIndices(
                        count = points.size,
                        maxTicks = if (priceExtendedPastBars) 5 else 6
                    )
                }
                val xTicks = remember(points, tickIndices, safeIdx, totalSpanF, priceExtendedPastBars, primaryColor) {
                    buildList {
                        tickIndices.forEach { idx ->
                            val pt = points[idx]
                            val xFrac = if (points.size <= 1) 0.5f else (idx.toFloat() / totalSpanF).coerceIn(0f, 1f)
                            val labelColor = when {
                                idx == safeIdx && pt.isEstimate -> EstimateAccentColor
                                idx == safeIdx -> primaryColor
                                pt.isEstimate -> EstimateAccentColor
                                else -> Color.Gray
                            }
                            add(
                                ChartXTick(
                                    xFrac = xFrac,
                                    label = pt.label,
                                    color = labelColor,
                                    bold = idx == safeIdx || pt.isEstimate
                                )
                            )
                        }
                        if (priceExtendedPastBars) {
                            add(
                                ChartXTick(
                                    xFrac = 1.0f,
                                    label = "現價",
                                    color = PriceOverlayColor,
                                    bold = true
                                )
                            )
                        }
                    }
                }
                AlignedChartXAxisLabels(
                    ticks = xTicks,
                    padXFraction = 0.05f,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (bottomContent != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                bottomContent()
            }
        }
    }
}

@Composable
private fun AccountsReceivableHealthPanel(
    health: AccountsReceivableHealth
) {
    val accentColor = when (health.level) {
        ArHealthLevel.WARNING -> ArWarningColor
        ArHealthLevel.CAUTION -> ArCautionColor
        ArHealthLevel.HEALTHY -> ArHealthyColor
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(accentColor.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "DSO 與應收增速健檢 (${health.latestLabel})",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = accentColor.copy(alpha = 0.16f)
            ) {
                Text(
                    text = health.badgeText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // 3 compact metric columns: DSO, AR YoY, Rev YoY (and spread)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "最新 DSO",
                    fontSize = 10.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = health.latestDsoDays?.let { "${formatOneDecimal(it)} 天" } ?: "--",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
                val dsoSub = health.dsoYoYDeltaDays?.let { d ->
                    val s = if (d >= 0.0) "+" else ""
                    "YoY $s${formatOneDecimal(d)}天"
                } ?: health.arToRevPct?.let { "佔季營收 ${formatOneDecimal(it)}%" }
                if (!dsoSub.isNullOrBlank()) {
                    Text(
                        text = dsoSub,
                        fontSize = 10.sp,
                        color = if ((health.dsoYoYDeltaDays ?: 0.0) >= 8.0) accentColor else Color.Gray,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "應收帳款年增",
                    fontSize = 10.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
                val arYoYText = health.arYoYPct?.let { pct ->
                    val s = if (pct >= 0.0) "+" else ""
                    "$s${formatOneDecimal(pct)}%"
                } ?: "--"
                Text(
                    text = arYoYText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccountsReceivableColor,
                    maxLines = 1,
                    softWrap = false
                )
                val qoqSub = health.arQoQPct?.let { pct ->
                    val s = if (pct >= 0.0) "+" else ""
                    "季增 $s${formatOneDecimal(pct)}%"
                }
                if (!qoqSub.isNullOrBlank()) {
                    Text(
                        text = qoqSub,
                        fontSize = 10.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "季營收年增",
                    fontSize = 10.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
                val revYoYText = health.revYoYPct?.let { pct ->
                    val s = if (pct >= 0.0) "+" else ""
                    "$s${formatOneDecimal(pct)}%"
                } ?: "--"
                Text(
                    text = revYoYText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = YearPaletteLatest,
                    maxLines = 1,
                    softWrap = false
                )
                val spreadVal = health.growthSpreadPct
                if (spreadVal != null) {
                    val s = if (spreadVal >= 0.0) "+" else ""
                    Text(
                        text = "增速差 $s${formatOneDecimal(spreadVal)}%",
                        fontSize = 10.sp,
                        fontWeight = if (spreadVal >= 10.0) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (spreadVal >= 10.0) accentColor else Color.Gray,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Text(
            text = health.summaryText,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private data class ChartXTick(
    val xFrac: Float,
    val label: String,
    val color: Color,
    val bold: Boolean
)

@Composable
private fun AlignedChartXAxisLabels(
    ticks: List<ChartXTick>,
    padXFraction: Float = 0.05f,
    modifier: Modifier = Modifier
) {
    if (ticks.isEmpty()) return
    Layout(
        content = {
            ticks.forEach { tick ->
                Text(
                    text = tick.label,
                    fontSize = 10.sp,
                    fontWeight = if (tick.bold) FontWeight.Bold else FontWeight.Normal,
                    color = tick.color,
                    maxLines = 1,
                    softWrap = false
                )
            }
        },
        modifier = modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val padX = width * padXFraction
        val usableW = (width - 2f * padX).coerceAtLeast(1f)
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(childConstraints) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val minGapPx = 4.dp.roundToPx()

        layout(width, height) {
            // Compute desired x position for each label centered at exact Canvas xOf(tick)
            val positions = placeables.mapIndexed { idx, p ->
                val centerX = (padX + ticks[idx].xFrac.coerceIn(0f, 1f) * usableW).roundToInt()
                (centerX - p.width / 2).coerceIn(0, (width - p.width).coerceAtLeast(0))
            }
            val placed = BooleanArray(placeables.size)
            var lastRight = Int.MIN_VALUE
            for (i in placeables.indices) {
                val x = positions[i]
                if (x >= lastRight + minGapPx) {
                    placed[i] = true
                    lastRight = x + placeables[i].width
                } else if (i == placeables.lastIndex && i > 0) {
                    // Always keep the rightmost label (e.g. latest quarter / 現價) if it only collided with the one before it
                    val prevIdx = (i - 1 downTo 0).firstOrNull { placed[it] }
                    val prevPrevRight = if (prevIdx != null) {
                        (prevIdx - 1 downTo 0).firstOrNull { placed[it] }
                            ?.let { positions[it] + placeables[it].width } ?: Int.MIN_VALUE
                    } else Int.MIN_VALUE
                    if (prevIdx != null && x >= prevPrevRight + minGapPx) {
                        placed[prevIdx] = false
                        placed[i] = true
                    }
                }
            }
            for (i in placeables.indices) {
                if (placed[i]) {
                    placeables[i].placeRelative(x = positions[i], y = 0)
                }
            }
        }
    }
}

@Composable
private fun EpsTrendCard(
    epsSeries: List<FundamentalMetricPoint>,
    annualSummaries: List<AnnualEpsSummary>,
    currency: String,
    pricePoints: List<TechnicalPoint> = emptyList(),
    isTwMarket: Boolean = true
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (epsSeries.isNotEmpty()) {
            MetricTrendCard(
                title = formatMetricRangeTitle(epsSeries, " EPS "),
                subtitle = "單位：$currency / 股",
                points = epsSeries,
                lineColor = EpsPositiveColor,
                isBarChart = true,
                pricePoints = pricePoints,
                isTwMarket = isTwMarket,
                useIndexedPriceScale = true,
                valueFormatter = { formatPriceText(it) }
            )
        }

        if (annualSummaries.isNotEmpty()) {
            val displaySummaries = remember(annualSummaries) { annualSummaries.takeLast(5) }
            val summaryRows = remember(displaySummaries) { displaySummaries.chunked(3) }
            val hasNonCalendarFy = remember(displaySummaries) { displaySummaries.any { it.isFiscalYear } }
            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (hasNonCalendarFy) "近五年財年 EPS 累計" else "近五年年度 EPS 累計",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    summaryRows.forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { summary ->
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = formatAnnualEpsLabel(summary),
                                        fontSize = 11.sp,
                                        color = Color.Gray,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = formatPriceText(summary.totalEps),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (summary.totalEps >= 0.0) EpsPositiveColor else EpsNegativeColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    if (hasNonCalendarFy) {
                        Text(
                            text = "註：採非曆年制會計年度（FY），括號為該財年截止年月",
                            fontSize = 10.sp,
                            color = Color.Gray
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Dividend5YearCard(
    dividends: List<AnnualDividendSummary>,
    currency: String,
    isTwMarket: Boolean
) {
    val displayList = remember(dividends) { dividends.sortedByDescending { it.year }.take(5) }
    val latestMultiYear = remember(displayList) { displayList.firstOrNull { it.payouts.size > 1 }?.year }
    var expandedYears by remember(displayList) {
        mutableStateOf(if (latestMultiYear != null) setOf(latestMultiYear) else emptySet())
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
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "近五年股利資料（年度累計）",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = "單位：$currency / 股",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (displayList.any { it.payouts.size > 1 }) {
                    Text(
                        text = "下列數字為該年度所有配息加總，點擊年度可展開／收合單次除息明細",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }
            }

            // Table Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "年度",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(if (isTwMarket) 1.8f else 1.7f)
                )
                if (isTwMarket) {
                    Text(
                        text = "現金累計",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.85f)
                    )
                    Text(
                        text = "股票累計",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.85f)
                    )
                    Text(
                        text = "年度合計",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.85f)
                    )
                } else {
                    Text(
                        text = "配息次數",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.85f)
                    )
                    Text(
                        text = "年度現金累計",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.Gray,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1.25f)
                    )
                }
            }

            displayList.forEachIndexed { idx, item ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                }
                val hasMultiPayouts = item.payouts.size > 1
                val isExpanded = hasMultiPayouts && item.year in expandedYears

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .then(
                                if (hasMultiPayouts) {
                                    Modifier.clickable {
                                        expandedYears = if (isExpanded) {
                                            expandedYears - item.year
                                        } else {
                                            expandedYears + item.year
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(if (isTwMarket) 1.8f else 1.7f)) {
                            val countTag = if (isTwMarket && item.payoutCount > 1) " (${item.payoutCount}次)" else ""
                            val yearColor = if (hasMultiPayouts) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${item.year}$countTag",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = yearColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (hasMultiPayouts) {
                                    Icon(
                                        imageVector = if (isExpanded) {
                                            Icons.Default.KeyboardArrowUp
                                        } else {
                                            Icons.Default.KeyboardArrowDown
                                        },
                                        contentDescription = if (isExpanded) "收合明細" else "展開明細",
                                        tint = yearColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            if (item.payouts.size == 1) {
                                Text(
                                    text = "除息 ${item.payouts.first().exDate}",
                                    fontSize = 10.sp,
                                    color = Color.Gray,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        if (isTwMarket) {
                            val isZeroYear = item.totalDividend <= 0.0
                            Text(
                                text = if (isZeroYear) "0" else formatPriceText(item.cashDividend),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (item.cashDividend > 0.0) YearPaletteLatest else Color.Gray,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.weight(0.85f)
                            )
                            Text(
                                text = if (isZeroYear) "0" else formatPriceText(item.stockDividend),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (item.stockDividend > 0.0) YearPaletteMid else Color.Gray,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.weight(0.85f)
                            )
                            Text(
                                text = if (isZeroYear) "0" else formatPriceText(item.totalDividend),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isZeroYear) Color.Gray else GrossMarginColor,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.weight(0.85f)
                            )
                        } else {
                            val isZeroYear = item.cashDividend <= 0.0
                            Text(
                                text = "${item.payoutCount} 次",
                                fontSize = 13.sp,
                                color = Color.Gray,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.weight(0.85f)
                            )
                            Text(
                                text = if (isZeroYear) "$0" else "$${formatPriceText(item.cashDividend)}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isZeroYear) Color.Gray else GrossMarginColor,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.weight(1.25f)
                            )
                        }
                    }

                    // Per-payout breakdown for multi-payout years (e.g., 0050 semi-annual, 2330/US quarterly)
                    if (isExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, end = 2.dp, bottom = 2.dp)
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f),
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            item.payouts.forEachIndexed { pIdx, payout ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "第${pIdx + 1}次 · ${payout.exDate}",
                                        fontSize = 11.sp,
                                        color = Color.Gray,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.weight(if (isTwMarket) 1.9f else 2.05f)
                                    )
                                    if (isTwMarket) {
                                        Text(
                                            text = formatPriceText(payout.cashDividend),
                                            fontSize = 11.sp,
                                            color = YearPaletteLatest,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.weight(0.8f)
                                        )
                                        Text(
                                            text = formatPriceText(payout.stockDividend),
                                            fontSize = 11.sp,
                                            color = if (payout.stockDividend > 0.0) YearPaletteMid else Color.Gray,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.weight(0.8f)
                                        )
                                        Text(
                                            text = formatPriceText(payout.cashDividend + payout.stockDividend),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.weight(0.8f)
                                        )
                                    } else {
                                        Text(
                                            text = "除息",
                                            fontSize = 11.sp,
                                            color = Color.Gray,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.weight(0.55f)
                                        )
                                        Text(
                                            text = "$${formatPriceText(payout.cashDividend)}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.weight(1.2f)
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

@Composable
private fun EmptyFundamentalCard(title: String, message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(text = message, fontSize = 13.sp, color = Color.Gray)
        }
    }
}

internal fun formatRevenueValue(value: Double, currency: String): String {
    val absVal = abs(value)
    val sign = if (value < 0) "-" else ""
    return if (currency.equals("TWD", ignoreCase = true)) {
        when {
            absVal >= 1_000_000_000_000.0 -> "${sign}${formatPriceText(absVal / 1_000_000_000_000.0)}兆"
            absVal >= 100_000_000.0 -> "${sign}${formatOneDecimal(absVal / 100_000_000.0)}億"
            absVal >= 10_000.0 -> "${sign}${formatOneDecimal(absVal / 10_000.0)}萬"
            else -> "${sign}${formatWithCommas(absVal.toLong())}"
        }
    } else {
        when {
            absVal >= 1_000_000_000.0 -> "$sign$${formatOneDecimal(absVal / 1_000_000_000.0)}B"
            absVal >= 1_000_000.0 -> "$sign$${formatOneDecimal(absVal / 1_000_000.0)}M"
            absVal >= 1_000.0 -> "$sign$${formatOneDecimal(absVal / 1_000.0)}K"
            else -> "$sign$${formatWithCommas(absVal.toLong())}"
        }
    }
}

internal fun formatAnnualEpsLabel(summary: AnnualEpsSummary): String {
    if (summary.isFiscalYear) {
        if (summary.quarterCount < 4) {
            return "FY${summary.year} (${summary.quarterCount}季)"
        }
        val parts = summary.periodEndDate.split("-")
        val yy = parts.getOrNull(0)?.takeLast(2)
        val mm = parts.getOrNull(1)?.padStart(2, '0')
        return if (!yy.isNullOrBlank() && !mm.isNullOrBlank()) {
            "FY${summary.year} ($yy/${mm}止)"
        } else {
            "FY${summary.year} (全年)"
        }
    }
    val sub = if (summary.quarterCount < 4) "(${summary.quarterCount}季)" else "(全年)"
    return "${summary.year} $sub"
}

internal fun formatMetricRangeTitle(
    points: List<FundamentalMetricPoint>,
    metricName: String
): String {
    val actuals = points.filter { !it.isEstimate }
    val isQuarterly = actuals.any { it.label.contains("Q", ignoreCase = true) }
    val prefix = when {
        !isQuarterly -> "近五年"
        actuals.size >= 16 -> "近五年"
        actuals.size >= 12 -> "近三年"
        actuals.size >= 8 -> "近兩年"
        actuals.isNotEmpty() -> "近${actuals.size}季"
        else -> "近五年"
    }
    return "${prefix}${metricName}走勢圖"
}

internal fun selectChartXTickIndices(
    count: Int,
    maxTicks: Int = 6
): List<Int> {
    if (count <= 0) return emptyList()
    val limit = maxTicks.coerceAtLeast(2)
    if (count <= limit) return (0 until count).toList()

    val lastIdx = count - 1
    var step = 2
    while (((lastIdx + step - 1) / step) + 1 > limit) {
        step++
    }
    val ticks = mutableListOf<Int>()
    var idx = 0
    while (idx <= lastIdx) {
        ticks.add(idx)
        idx += step
    }
    val lastTick = ticks.last()
    if (lastTick != lastIdx) {
        val gap = lastIdx - lastTick
        if (gap >= (step + 1) / 2 && ticks.size < limit) {
            ticks.add(lastIdx)
        } else if (ticks.size >= 2) {
            ticks[ticks.lastIndex] = lastIdx
        } else {
            ticks.add(lastIdx)
        }
    }
    return ticks
}

private fun epochDayToIsoDate(epochDay: Long): String {
    val z = epochDay + 719468L
    val era = if (z >= 0L) z / 146097L else (z - 146096L) / 146097L
    val doe = z - era * 146097L
    val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val mp = (5L * doy + 2L) / 153L
    val d = doy - (153L * mp + 2L) / 5L + 1L
    val m = mp + if (mp < 10L) 3L else -9L
    val year = y + if (m <= 2L) 1L else 0L
    val yStr = year.toString().padStart(4, '0')
    val mStr = m.toString().padStart(2, '0')
    val dStr = d.toString().padStart(2, '0')
    return "$yStr-$mStr-$dStr"
}

private fun epochSecToIsoDate(epochSec: Long, tzOffsetSec: Long): String {
    val shifted = epochSec + tzOffsetSec
    val epochDay = if (shifted >= 0L) shifted / 86400L else (shifted - 86399L) / 86400L
    return epochDayToIsoDate(epochDay)
}

private fun addDaysToIsoDate(isoDate: String, days: Long): String {
    val epochDay = parseIsoDateToDayNumber(isoDate) ?: return isoDate
    return epochDayToIsoDate(epochDay + days)
}

internal fun appendLivePricePoint(
    pricePoints: List<TechnicalPoint>,
    currentPrice: Double?,
    todayDate: String
): List<TechnicalPoint> {
    if (currentPrice == null || !currentPrice.isFinite() || currentPrice <= 0.0 || todayDate.isBlank()) {
        return pricePoints
    }
    if (pricePoints.isEmpty()) return pricePoints
    val last = pricePoints.last()
    return when {
        todayDate > last.date -> pricePoints + TechnicalPoint(
            date = todayDate,
            close = currentPrice,
            ma5 = null,
            ma20 = null,
            volume = 0.0,
            rsi14 = null,
            isUp = currentPrice >= last.close
        )
        todayDate == last.date -> pricePoints.dropLast(1) + last.copy(close = currentPrice)
        else -> pricePoints
    }
}

internal fun mergeRevenueEstimates(
    actuals: List<FundamentalMetricPoint>,
    estimates: List<QuarterlyConsensusEstimate>
): List<FundamentalMetricPoint> {
    if (actuals.isEmpty() || estimates.isEmpty()) return actuals
    val isQuarterly = actuals.any { it.label.contains("Q", ignoreCase = true) }
    if (!isQuarterly) return actuals
    val lastDate = actuals.last().periodDate
    var fallbackOffset = 91L
    val seenDates = actuals.map { it.periodDate }.toMutableSet()
    val appended = estimates.mapNotNull { est ->
        val avg = est.revenueAvg?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
        val effectiveDate = when {
            est.endDate.isNotBlank() && est.endDate > lastDate -> est.endDate
            est.endDate.isNotBlank() -> return@mapNotNull null
            else -> addDaysToIsoDate(lastDate, fallbackOffset).also { fallbackOffset += 91L }
        }
        if (!seenDates.add(effectiveDate)) return@mapNotNull null
        FundamentalMetricPoint(
            label = est.label,
            periodDate = effectiveDate,
            value = avg,
            isEstimate = true,
            estimateLow = est.revenueLow,
            estimateHigh = est.revenueHigh,
            analystCount = est.revenueAnalysts,
            yoyGrowthPct = est.revenueGrowthPct
        )
    }
    return actuals + appended
}

internal fun mergeEpsEstimates(
    actuals: List<FundamentalMetricPoint>,
    estimates: List<QuarterlyConsensusEstimate>
): List<FundamentalMetricPoint> {
    if (actuals.isEmpty() || estimates.isEmpty()) return actuals
    val isQuarterly = actuals.any { it.label.contains("Q", ignoreCase = true) }
    if (!isQuarterly) return actuals
    val lastDate = actuals.last().periodDate
    var fallbackOffset = 91L
    val seenDates = actuals.map { it.periodDate }.toMutableSet()
    val appended = estimates.mapNotNull { est ->
        val avg = est.epsAvg?.takeIf { it.isFinite() } ?: return@mapNotNull null
        val effectiveDate = when {
            est.endDate.isNotBlank() && est.endDate > lastDate -> est.endDate
            est.endDate.isNotBlank() -> return@mapNotNull null
            else -> addDaysToIsoDate(lastDate, fallbackOffset).also { fallbackOffset += 91L }
        }
        if (!seenDates.add(effectiveDate)) return@mapNotNull null
        FundamentalMetricPoint(
            label = est.label,
            periodDate = effectiveDate,
            value = avg,
            isEstimate = true,
            estimateLow = est.epsLow,
            estimateHigh = est.epsHigh,
            analystCount = est.epsAnalysts,
            yoyGrowthPct = est.epsGrowthPct
        )
    }
    return actuals + appended
}

internal data class PriceOverlayPoint(
    val xFrac: Float,
    val price: Double,
    val date: String
)

internal data class MetricPriceOverlayData(
    val points: List<PriceOverlayPoint> = emptyList(),
    val totalXSpan: Double = 1.0,
    val isProportional: Boolean = false,
    val baseMetricValue: Double? = null,
    val basePrice: Double? = null,
    val baseLabel: String = "",
    val latestPrice: Double? = null,
    val latestPriceDate: String = "",
    val priceChangePct: Double? = null,
    val minEquivValue: Double? = null,
    val maxEquivValue: Double? = null
)

internal data class MonthlyPriceSeries(
    val year: Int,
    val points: List<PriceOverlayPoint>,
    val monthEndPrices: Map<Int, Double>
)

internal fun parseIsoDateToDayNumber(dateStr: String): Long? {
    val clean = dateStr.trim().take(10).replace('/', '-')
    val parts = clean.split('-')
    if (parts.size < 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (y !in 1900..2200 || m !in 1..12 || d !in 1..31) return null
    return civilDateToEpochDay(y, m, d)
}

private fun civilDateToEpochDay(year: Int, month: Int, day: Int): Long {
    val y = if (month <= 2) year - 1L else year.toLong()
    val era = if (y >= 0L) y / 400L else (y - 399L) / 400L
    val yoe = y - era * 400L
    val mPrime = month + if (month > 2) -3 else 9
    val doy = (153L * mPrime + 2L) / 5L + day - 1L
    val doe = yoe * 365L + yoe / 4L - yoe / 100L + doy
    return era * 146097L + doe - 719468L
}

private fun parseIsoYearMonthDay(dateStr: String): Triple<Int, Int, Int>? {
    val clean = dateStr.trim().take(10).replace('/', '-')
    val parts = clean.split('-')
    if (parts.size < 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (y !in 1900..2200 || m !in 1..12 || d !in 1..31) return null
    return Triple(y, m, d)
}

internal fun mapPricesToMetricAxis(
    metricPoints: List<FundamentalMetricPoint>,
    pricePoints: List<TechnicalPoint>
): List<PriceOverlayPoint> {
    if (metricPoints.size < 2 || pricePoints.size < 2) return emptyList()

    val anchors = metricPoints.mapIndexedNotNull { idx, pt ->
        parseIsoDateToDayNumber(pt.periodDate)?.let { day -> idx to day }
    }.sortedBy { it.second }
    if (anchors.size < 2) return emptyList()

    val firstDay = anchors.first().second
    val lastDay = anchors.last().second
    if (lastDay <= firstDay) return emptyList()

    val validPrices = pricePoints.mapNotNull { pt ->
        if (pt.close <= 0.0) return@mapNotNull null
        val day = parseIsoDateToDayNumber(pt.date) ?: return@mapNotNull null
        if (day in firstDay..lastDay) Triple(day, pt.close, pt.date) else null
    }.sortedBy { it.first }
    if (validPrices.size < 2) return emptyList()

    val denomIdx = (metricPoints.size - 1).coerceAtLeast(1).toDouble()
    var seg = 0
    val mapped = ArrayList<PriceOverlayPoint>(validPrices.size)
    for ((day, close, date) in validPrices) {
        while (seg + 1 < anchors.lastIndex && anchors[seg + 1].second < day) {
            seg++
        }
        val (idx0, day0) = anchors[seg]
        val (idx1, day1) = anchors[seg + 1]
        val span = (day1 - day0).coerceAtLeast(1L).toDouble()
        val fracInSeg = ((day - day0).toDouble() / span).coerceIn(0.0, 1.0)
        val idxPos = idx0 + fracInSeg * (idx1 - idx0)
        val xFrac = (idxPos / denomIdx).toFloat().coerceIn(0f, 1f)
        mapped.add(PriceOverlayPoint(xFrac = xFrac, price = close, date = date))
    }

    return downsampleOverlayPoints(mapped)
}

internal fun buildMetricPriceOverlay(
    metricPoints: List<FundamentalMetricPoint>,
    pricePoints: List<TechnicalPoint>,
    useIndexedScale: Boolean = true,
    extendToLatestPrice: Boolean = true
): MetricPriceOverlayData {
    val baseSpan = (metricPoints.size - 1).coerceAtLeast(1).toDouble()
    if (metricPoints.size < 2 || pricePoints.size < 2) {
        return MetricPriceOverlayData(totalXSpan = baseSpan)
    }

    val anchors = metricPoints.mapIndexedNotNull { idx, pt ->
        parseIsoDateToDayNumber(pt.periodDate)?.let { day -> idx to day }
    }.sortedBy { it.second }
    if (anchors.size < 2) return MetricPriceOverlayData(totalXSpan = baseSpan)

    val firstDay = anchors.first().second
    val lastAnchorDay = anchors.last().second
    if (lastAnchorDay <= firstDay) return MetricPriceOverlayData(totalXSpan = baseSpan)

    val allValidPrices = pricePoints.mapNotNull { pt ->
        if (!pt.close.isFinite() || pt.close <= 0.0) return@mapNotNull null
        val day = parseIsoDateToDayNumber(pt.date) ?: return@mapNotNull null
        if (day >= firstDay) Triple(day, pt.close, pt.date) else null
    }.sortedBy { it.first }

    val filteredPrices = if (extendToLatestPrice) {
        allValidPrices
    } else {
        allValidPrices.filter { it.first <= lastAnchorDay }
    }
    if (filteredPrices.size < 2) return MetricPriceOverlayData(totalXSpan = baseSpan)

    val latestPriceDay = filteredPrices.last().first
    val avgStepDays = ((lastAnchorDay - firstDay).toDouble() /
        (anchors.last().first - anchors.first().first).coerceAtLeast(1)).coerceIn(28.0, 400.0)
    val extraSteps = if (extendToLatestPrice && latestPriceDay > lastAnchorDay) {
        ((latestPriceDay - lastAnchorDay).toDouble() / avgStepDays).coerceIn(0.2, 1.4)
    } else {
        0.0
    }
    val totalXSpan = baseSpan + extraSteps

    var seg = 0
    val mapped = ArrayList<PriceOverlayPoint>(filteredPrices.size)
    for ((day, close, date) in filteredPrices) {
        val idxPos = if (day <= lastAnchorDay) {
            while (seg + 1 < anchors.lastIndex && anchors[seg + 1].second < day) {
                seg++
            }
            val (idx0, day0) = anchors[seg]
            val (idx1, day1) = anchors[seg + 1]
            val span = (day1 - day0).coerceAtLeast(1L).toDouble()
            val fracInSeg = ((day - day0).toDouble() / span).coerceIn(0.0, 1.0)
            idx0 + fracInSeg * (idx1 - idx0)
        } else {
            val tailSpan = (latestPriceDay - lastAnchorDay).coerceAtLeast(1L).toDouble()
            val tailFrac = ((day - lastAnchorDay).toDouble() / tailSpan).coerceIn(0.0, 1.0)
            anchors.last().first.toDouble() + tailFrac * extraSteps
        }
        val xFrac = (idxPos / totalXSpan).toFloat().coerceIn(0f, 1f)
        mapped.add(PriceOverlayPoint(xFrac = xFrac, price = close, date = date))
    }

    val downsampled = downsampleOverlayPoints(mapped)
    val firstPriceEntry = filteredPrices.first()
    val latestPriceEntry = filteredPrices.last()
    val basePrice = firstPriceEntry.second
    val latestPrice = latestPriceEntry.second
    val priceChangePct = if (basePrice > 0.0) ((latestPrice - basePrice) / basePrice) * 100.0 else null

    // Interpolate baseline metric value at first overlapping price date so proportional line starts on the metric curve
    val firstOverlapDay = firstPriceEntry.first
    var baseSeg = 0
    while (baseSeg + 1 < anchors.lastIndex && anchors[baseSeg + 1].second < firstOverlapDay) {
        baseSeg++
    }
    val (bIdx0, bDay0) = anchors[baseSeg]
    val (bIdx1, bDay1) = anchors[(baseSeg + 1).coerceAtMost(anchors.lastIndex)]
    val bFrac = if (bDay1 > bDay0) {
        ((firstOverlapDay - bDay0).toDouble() / (bDay1 - bDay0).toDouble()).coerceIn(0.0, 1.0)
    } else 0.0
    val m0 = metricPoints[bIdx0].value + bFrac * (metricPoints[bIdx1].value - metricPoints[bIdx0].value)
    val nearestAnchorIdx = if (bFrac < 0.5) bIdx0 else bIdx1
    val baseLabel = metricPoints.getOrNull(nearestAnchorIdx)?.label.orEmpty()

    val maxMetric = metricPoints.maxOfOrNull { it.value } ?: 0.0
    val allNonNegative = metricPoints.all { it.value >= 0.0 }
    var isProportional = false
    var minEquiv: Double? = null
    var maxEquiv: Double? = null

    if (useIndexedScale && allNonNegative && m0 > 0.0 && basePrice > 0.0 && maxMetric > 0.0) {
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        for (pt in downsampled) {
            val eq = m0 * (pt.price / basePrice)
            if (eq < lo) lo = eq
            if (eq > hi) hi = eq
        }
        if (lo.isFinite() && hi.isFinite() && hi <= maxMetric * 3.5 && maxMetric <= hi * 3.5) {
            isProportional = true
            minEquiv = lo
            maxEquiv = hi
        }
    }

    return MetricPriceOverlayData(
        points = downsampled,
        totalXSpan = totalXSpan,
        isProportional = isProportional,
        baseMetricValue = if (isProportional) m0 else null,
        basePrice = basePrice,
        baseLabel = baseLabel,
        latestPrice = latestPrice,
        latestPriceDate = latestPriceEntry.third,
        priceChangePct = priceChangePct,
        minEquivValue = minEquiv,
        maxEquivValue = maxEquiv
    )
}

internal fun findNearestPriceOnOrBefore(
    targetDate: String,
    pricePoints: List<TechnicalPoint>
): Double? {
    if (pricePoints.isEmpty()) return null
    val targetDay = parseIsoDateToDayNumber(targetDate) ?: return null

    var bestPriorDay = Long.MIN_VALUE
    var bestPriorPrice: Double? = null
    var bestAfterDay = Long.MAX_VALUE
    var bestAfterPrice: Double? = null

    for (pt in pricePoints) {
        if (pt.close <= 0.0) continue
        val day = parseIsoDateToDayNumber(pt.date) ?: continue
        if (day <= targetDay) {
            if (targetDay - day <= 30L && day > bestPriorDay) {
                bestPriorDay = day
                bestPriorPrice = pt.close
            }
        } else if (day - targetDay <= 15L && day < bestAfterDay) {
            bestAfterDay = day
            bestAfterPrice = pt.close
        }
    }
    return bestPriorPrice ?: bestAfterPrice
}

internal fun buildLatestYearMonthlyPriceSeries(
    revenues: List<MonthlyRevenuePoint>,
    pricePoints: List<TechnicalPoint>
): MonthlyPriceSeries? {
    if (pricePoints.size < 2) return null

    data class ParsedPrice(val year: Int, val month: Int, val day: Int, val epochDay: Long, val close: Double, val date: String)

    val byYear = pricePoints.mapNotNull { pt ->
        if (pt.close <= 0.0) return@mapNotNull null
        val (y, m, d) = parseIsoYearMonthDay(pt.date) ?: return@mapNotNull null
        ParsedPrice(y, m, d, civilDateToEpochDay(y, m, d), pt.close, pt.date)
    }.groupBy { it.year }
    if (byYear.isEmpty()) return null

    val revenueYearsDesc = revenues.map { it.year }.distinct().sortedDescending()
    val chosenYear = revenueYearsDesc.firstOrNull { yr ->
        val list = byYear[yr]
        list != null && list.map { it.month }.distinct().size >= 2
    } ?: revenueYearsDesc.firstOrNull { yr ->
        (byYear[yr]?.size ?: 0) >= 2
    } ?: byYear.entries
        .filter { it.value.size >= 2 }
        .maxByOrNull { it.key }
        ?.key
        ?: return null

    val yearPrices = byYear[chosenYear]?.sortedBy { it.epochDay } ?: return null
    if (yearPrices.size < 2) return null

    val jan1 = civilDateToEpochDay(chosenYear, 1, 1)
    val dec31 = civilDateToEpochDay(chosenYear, 12, 31)
    val yearSpan = (dec31 - jan1).coerceAtLeast(1L).toDouble()

    val mapped = yearPrices.map { p ->
        val xFrac = ((p.epochDay - jan1).toDouble() / yearSpan).toFloat().coerceIn(0f, 1f)
        PriceOverlayPoint(xFrac = xFrac, price = p.close, date = p.date)
    }

    val monthEndPrices = yearPrices
        .groupBy { it.month }
        .mapValues { (_, list) -> list.last().close }

    return MonthlyPriceSeries(
        year = chosenYear,
        points = downsampleOverlayPoints(mapped),
        monthEndPrices = monthEndPrices
    )
}

private fun downsampleOverlayPoints(
    points: List<PriceOverlayPoint>
): List<PriceOverlayPoint> {
    val maxPoints = 180
    if (points.size <= maxPoints) return points
    val step = (points.size - 1).toDouble() / (maxPoints - 1).toDouble()
    val result = ArrayList<PriceOverlayPoint>(maxPoints)
    for (i in 0 until maxPoints) {
        val idx = (i * step).roundToInt().coerceIn(0, points.lastIndex)
        result.add(points[idx])
    }
    return result
}

private fun DrawScope.drawProportionalPriceSeries(
    overlayPoints: List<PriceOverlayPoint>,
    baseMetricValue: Double,
    basePrice: Double,
    padX: Float,
    usableW: Float,
    chartHeight: Float,
    yOfMetric: (Double) -> Float
) {
    if (overlayPoints.size < 2 || basePrice <= 0.0) return
    fun xOf(frac: Float): Float = padX + frac.coerceIn(0f, 1f) * usableW
    fun yOfPrice(price: Double): Float = yOfMetric(baseMetricValue * (price / basePrice))

    val linePath = Path()
    val fillPath = Path()
    val firstX = xOf(overlayPoints.first().xFrac)
    val firstY = yOfPrice(overlayPoints.first().price)
    linePath.moveTo(firstX, firstY)
    fillPath.moveTo(firstX, chartHeight)
    fillPath.lineTo(firstX, firstY)

    for (i in 1 until overlayPoints.size) {
        val pt = overlayPoints[i]
        val x = xOf(pt.xFrac)
        val y = yOfPrice(pt.price)
        linePath.lineTo(x, y)
        fillPath.lineTo(x, y)
    }
    val lastX = xOf(overlayPoints.last().xFrac)
    val lastY = yOfPrice(overlayPoints.last().price)
    fillPath.lineTo(lastX, chartHeight)
    fillPath.close()

    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                PriceOverlayColor.copy(alpha = 0.14f),
                PriceOverlayColor.copy(alpha = 0.01f)
            ),
            startY = 6.dp.toPx(),
            endY = chartHeight
        )
    )
    drawPath(
        path = linePath,
        color = PriceOverlayColor.copy(alpha = 0.88f),
        style = Stroke(width = 1.9.dp.toPx())
    )
    // Highlighted live/latest price endpoint dot
    drawCircle(PriceOverlayColor.copy(alpha = 0.22f), radius = 7.dp.toPx(), center = Offset(lastX, lastY))
    drawCircle(Color.White, radius = 4.6.dp.toPx(), center = Offset(lastX, lastY))
    drawCircle(PriceOverlayColor, radius = 3.2.dp.toPx(), center = Offset(lastX, lastY))
}

private fun DrawScope.drawBackgroundPriceSeries(
    overlayPoints: List<PriceOverlayPoint>,
    padX: Float,
    usableW: Float,
    chartHeight: Float
) {
    if (overlayPoints.size < 2) return
    val rawMin = overlayPoints.minOf { it.price }
    val rawMax = overlayPoints.maxOf { it.price }
    val span = rawMax - rawMin
    val pad = if (span > 1e-6) span * 0.12 else (rawMax * 0.05).coerceAtLeast(1.0)
    val yMin = rawMin - pad
    val yMax = rawMax + pad
    val yRange = (yMax - yMin).coerceAtLeast(1e-6)

    val topMargin = 6.dp.toPx()
    val bottomMargin = 4.dp.toPx()
    val usableH = (chartHeight - topMargin - bottomMargin).coerceAtLeast(1f)

    fun xOf(frac: Float): Float = padX + frac.coerceIn(0f, 1f) * usableW
    fun yOf(price: Double): Float =
        (topMargin + (1.0 - ((price - yMin) / yRange)).toFloat() * usableH)
            .coerceIn(topMargin, chartHeight - bottomMargin)

    val linePath = Path()
    val fillPath = Path()
    val firstX = xOf(overlayPoints.first().xFrac)
    val firstY = yOf(overlayPoints.first().price)
    linePath.moveTo(firstX, firstY)
    fillPath.moveTo(firstX, chartHeight)
    fillPath.lineTo(firstX, firstY)

    for (i in 1 until overlayPoints.size) {
        val pt = overlayPoints[i]
        val x = xOf(pt.xFrac)
        val y = yOf(pt.price)
        linePath.lineTo(x, y)
        fillPath.lineTo(x, y)
    }
    val lastX = xOf(overlayPoints.last().xFrac)
    val lastY = yOf(overlayPoints.last().price)
    fillPath.lineTo(lastX, chartHeight)
    fillPath.close()

    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                PriceOverlayColor.copy(alpha = 0.16f),
                PriceOverlayColor.copy(alpha = 0.02f)
            ),
            startY = topMargin,
            endY = chartHeight
        )
    )
    drawPath(
        path = linePath,
        color = PriceOverlayColor.copy(alpha = 0.78f),
        style = Stroke(width = 1.7.dp.toPx())
    )
    // Highlighted live/latest price endpoint dot
    drawCircle(PriceOverlayColor.copy(alpha = 0.22f), radius = 6.5.dp.toPx(), center = Offset(lastX, lastY))
    drawCircle(Color.White, radius = 4.2.dp.toPx(), center = Offset(lastX, lastY))
    drawCircle(PriceOverlayColor, radius = 3.0.dp.toPx(), center = Offset(lastX, lastY))
}

internal enum class ArHealthLevel {
    HEALTHY,
    CAUTION,
    WARNING
}

internal data class AccountsReceivableQuarterDetail(
    val periodDate: String,
    val dsoDays: Double?,
    val arYoYPct: Double?,
    val arQoQPct: Double?,
    val revYoYPct: Double?
)

internal data class AccountsReceivableHealth(
    val latestLabel: String,
    val latestPeriodDate: String,
    val latestDsoDays: Double?,
    val prevYearDsoDays: Double?,
    val dsoYoYDeltaDays: Double?,
    val arYoYPct: Double?,
    val arQoQPct: Double?,
    val revYoYPct: Double?,
    val growthSpreadPct: Double?,
    val arToRevPct: Double?,
    val level: ArHealthLevel,
    val badgeText: String,
    val summaryText: String,
    val perQuarterDetails: Map<String, AccountsReceivableQuarterDetail> = emptyMap()
)

internal fun computeAccountsReceivableHealth(
    accountsReceivables: List<FundamentalMetricPoint>,
    quarterlyRevenues: List<FundamentalMetricPoint>
): AccountsReceivableHealth? {
    val actualAr = accountsReceivables
        .filter { !it.isEstimate && it.value.isFinite() && it.value > 0.0 }
        .sortedBy { it.periodDate }
    if (actualAr.isEmpty()) return null

    val actualRevs = quarterlyRevenues
        .filter { !it.isEstimate && it.value.isFinite() && it.value > 0.0 }
        .sortedBy { it.periodDate }

    fun findClosestWithin(
        targetDay: Long,
        candidates: List<Pair<Long, FundamentalMetricPoint>>,
        minDelta: Long,
        maxDelta: Long,
        idealDelta: Long
    ): FundamentalMetricPoint? {
        var best: FundamentalMetricPoint? = null
        var bestDist = Long.MAX_VALUE
        for ((day, pt) in candidates) {
            val delta = targetDay - day
            if (delta in minDelta..maxDelta) {
                val dist = abs(delta - idealDelta)
                if (dist < bestDist) {
                    bestDist = dist
                    best = pt
                }
            }
        }
        return best
    }

    val arDated = actualAr.mapNotNull { pt -> parseIsoDateToDayNumber(pt.periodDate)?.let { it to pt } }
    val revDated = actualRevs.mapNotNull { pt -> parseIsoDateToDayNumber(pt.periodDate)?.let { it to pt } }

    fun matchRevenue(arPt: FundamentalMetricPoint): FundamentalMetricPoint? {
        val day = parseIsoDateToDayNumber(arPt.periodDate)
        if (day != null) {
            findClosestWithin(day, revDated, -14L, 14L, 0L)?.let { return it }
        }
        return actualRevs.firstOrNull { it.label == arPt.label }
    }

    fun findYearAgo(pt: FundamentalMetricPoint, list: List<Pair<Long, FundamentalMetricPoint>>): FundamentalMetricPoint? {
        val day = parseIsoDateToDayNumber(pt.periodDate) ?: return null
        return findClosestWithin(day, list, 330L, 400L, 365L)
    }

    fun findPrevQuarter(pt: FundamentalMetricPoint, list: List<Pair<Long, FundamentalMetricPoint>>): FundamentalMetricPoint? {
        val day = parseIsoDateToDayNumber(pt.periodDate) ?: return null
        return findClosestWithin(day, list, 65L, 120L, 91L)
    }

    val perQuarter = LinkedHashMap<String, AccountsReceivableQuarterDetail>(actualAr.size)
    for (ar in actualAr) {
        val rev = matchRevenue(ar)
        val dso = rev?.let { (ar.value / it.value) * 91.25 }?.takeIf { it.isFinite() && it > 0.0 }
        val prevYearAr = findYearAgo(ar, arDated)
        val arYoY = prevYearAr?.takeIf { it.value > 0.0 }?.let { ((ar.value - it.value) / it.value) * 100.0 }
        val prevQAr = findPrevQuarter(ar, arDated)
        val arQoQ = prevQAr?.takeIf { it.value > 0.0 }?.let { ((ar.value - it.value) / it.value) * 100.0 }
        val prevYearRev = rev?.let { findYearAgo(it, revDated) }
        val revYoY = if (rev != null && prevYearRev != null && prevYearRev.value > 0.0) {
            ((rev.value - prevYearRev.value) / prevYearRev.value) * 100.0
        } else null
        perQuarter[ar.periodDate] = AccountsReceivableQuarterDetail(
            periodDate = ar.periodDate,
            dsoDays = dso,
            arYoYPct = arYoY,
            arQoQPct = arQoQ,
            revYoYPct = revYoY
        )
    }

    val latest = actualAr.last()
    val latestDetail = perQuarter[latest.periodDate]
    val latestRev = matchRevenue(latest)
    val latestDso = latestDetail?.dsoDays
    val prevYearAr = findYearAgo(latest, arDated)
    val prevYearDso = prevYearAr?.let { pAr ->
        val pRev = matchRevenue(pAr)
        pRev?.let { (pAr.value / it.value) * 91.25 }?.takeIf { it.isFinite() && it > 0.0 }
    }
    val dsoYoYDelta = if (latestDso != null && prevYearDso != null) latestDso - prevYearDso else null
    val arYoY = latestDetail?.arYoYPct
    val arQoQ = latestDetail?.arQoQPct
    val revYoY = latestDetail?.revYoYPct
    val spread = if (arYoY != null && revYoY != null) arYoY - revYoY else null
    val arToRev = latestRev?.let { (latest.value / it.value) * 100.0 }?.takeIf { it.isFinite() }

    val level = when {
        (spread != null && spread >= 25.0) ||
            (dsoYoYDelta != null && dsoYoYDelta >= 15.0 && (spread == null || spread >= 10.0)) ||
            (arYoY != null && revYoY != null && arYoY >= 15.0 && revYoY <= 0.0) -> ArHealthLevel.WARNING
        (spread != null && spread >= 10.0) ||
            (dsoYoYDelta != null && dsoYoYDelta >= 8.0) -> ArHealthLevel.CAUTION
        else -> ArHealthLevel.HEALTHY
    }

    val badgeText = when (level) {
        ArHealthLevel.WARNING -> "留意應收膨脹"
        ArHealthLevel.CAUTION -> "應收增速偏快"
        ArHealthLevel.HEALTHY -> "收款節奏穩健"
    }

    val summaryText = when (level) {
        ArHealthLevel.WARNING -> when {
            arYoY != null && revYoY != null && revYoY <= 0.0 && arYoY >= 15.0 ->
                "營收轉弱但應收帳款年增 +${formatOneDecimal(arYoY)}%，回款風險升溫，建議對照股價是否已提前反映。"
            spread != null && dsoYoYDelta != null && dsoYoYDelta > 0.0 ->
                "應收年增高於營收 ${formatOneDecimal(spread)} 個百分點，收現天數拉長 ${formatOneDecimal(dsoYoYDelta)} 天，建議留意收款進度與股價背離風險。"
            spread != null ->
                "應收年增高於營收 ${formatOneDecimal(spread)} 個百分點，擴張明顯快於營收，建議追蹤後續現金流與回款節奏。"
            else ->
                "收現天數較去年同期顯著拉長，建議留意應收帳款回款與現金流品質。"
        }
        ArHealthLevel.CAUTION -> when {
            spread != null ->
                "應收年增高於營收 ${formatOneDecimal(spread)} 個百分點，建議持續觀察下季收現天數（DSO）與營收轉現情況。"
            else ->
                "收現天數（DSO）較去年同期拉長，建議追蹤後續季度收款速度。"
        }
        ArHealthLevel.HEALTHY -> when {
            spread != null && spread <= -5.0 ->
                "應收增速低於營收（差 ${formatOneDecimal(spread)} 個百分點），回款效率佳，可對照股價走勢檢視評價位置。"
            latestDso != null ->
                "應收帳款與營收擴張節奏大致相符，收現天數維持穩健，可點擊各季柱狀比對同期股價。"
            else ->
                "已等比疊加股價走勢，點擊或長按各季柱狀可檢視應收帳款與同期股價變化。"
        }
    }

    return AccountsReceivableHealth(
        latestLabel = latest.label,
        latestPeriodDate = latest.periodDate,
        latestDsoDays = latestDso,
        prevYearDsoDays = prevYearDso,
        dsoYoYDeltaDays = dsoYoYDelta,
        arYoYPct = arYoY,
        arQoQPct = arQoQ,
        revYoYPct = revYoY,
        growthSpreadPct = spread,
        arToRevPct = arToRev,
        level = level,
        badgeText = badgeText,
        summaryText = summaryText,
        perQuarterDetails = perQuarter
    )
}
