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
private val PriceOverlayColor = Color(0xFF78909C)

@Composable
fun FundamentalTabContent(
    fundamentalData: FundamentalData?,
    isTwMarket: Boolean,
    pricePoints: List<TechnicalPoint> = emptyList()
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

    val activePricePoints = if (showPriceBg) pricePoints else emptyList()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Price Background Overlay Toggle Bar
        if (pricePoints.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(PriceOverlayColor)
                    )
                    Text(
                        text = "圖表背景對照股價走勢",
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
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val tint = if (showPriceBg) MaterialTheme.colorScheme.primary else Color.Gray
                        Text(
                            text = if (showPriceBg) "股價背景 開" else "股價背景 關",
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

        // 1. Revenue Chart: 5-Year Monthly (1~12月) for TW, or Quarterly Revenue for US
        if (fundamentalData.monthlyRevenues.isNotEmpty()) {
            MonthlyRevenue5YearCard(
                revenues = fundamentalData.monthlyRevenues,
                currency = fundamentalData.currency,
                pricePoints = activePricePoints,
                isTwMarket = effectiveIsTw
            )
        } else if (fundamentalData.quarterlyRevenues.isNotEmpty()) {
            MetricTrendCard(
                title = if (effectiveIsTw) "近五年季營收走勢圖" else "營收走勢圖（季報）",
                subtitle = if (!effectiveIsTw) "美股採季報制" else null,
                points = fundamentalData.quarterlyRevenues,
                lineColor = YearPaletteLatest,
                isBarChart = true,
                pricePoints = activePricePoints,
                isTwMarket = effectiveIsTw,
                valueFormatter = { formatRevenueValue(it, fundamentalData.currency) }
            )
        } else {
            EmptyFundamentalCard(
                title = "近五年月營收走勢圖 (1~12月)",
                message = "目前無月營收資料"
            )
        }

        // 2. Gross Margin Chart (%)
        if (fundamentalData.grossMargins.isNotEmpty()) {
            MetricTrendCard(
                title = "近五年毛利率走勢圖 (%)",
                subtitle = "逐季毛利率",
                points = fundamentalData.grossMargins,
                lineColor = GrossMarginColor,
                isBarChart = false,
                pricePoints = activePricePoints,
                isTwMarket = effectiveIsTw,
                valueFormatter = { "${formatOneDecimal(it)}%" }
            )
        } else {
            EmptyFundamentalCard(
                title = "近五年毛利率走勢圖 (%)",
                message = "目前無毛利率資料"
            )
        }

        // 3. EPS Chart + 5-Year Annual Summary
        if (fundamentalData.epsSeries.isNotEmpty() || fundamentalData.annualEpsSummaries.isNotEmpty()) {
            EpsTrendCard(
                epsSeries = fundamentalData.epsSeries,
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

        Text(
            text = if (effectiveIsTw) {
                "資料來源：FinMind 公開財報／月營收／股利資料（點擊或長按圖表可檢視各期數值與對應股價）"
            } else {
                "資料來源：Yahoo Finance 公開財報與股利資料（點擊或長按圖表可檢視各期數值與對應股價）"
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
    isTwMarket: Boolean = true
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
    valueFormatter: (Double) -> String
) {
    var selectedIdx by remember(points) { mutableStateOf(points.lastIndex.coerceAtLeast(0)) }
    var chartWidthPx by remember { mutableStateOf(1f) }
    val countState = rememberUpdatedState(points.size)

    val priceOverlay = remember(points, pricePoints) {
        mapPricesToMetricAxis(points, pricePoints)
    }
    val pricePrefix = if (isTwMarket) "" else "$"

    fun mapXToIdx(x: Float, widthPx: Float, count: Int): Int {
        if (count <= 1 || widthPx <= 0f) return 0
        val pad = widthPx * 0.05f
        val usable = (widthPx - 2f * pad).coerceAtLeast(1f)
        val ratio = ((x - pad) / usable).coerceIn(0f, 1f)
        return (ratio * (count - 1)).roundToInt().coerceIn(0, count - 1)
    }

    val safeIdx = selectedIdx.coerceIn(0, (points.size - 1).coerceAtLeast(0))
    val activePoint = points[safeIdx]
    val activePeriodPrice = remember(activePoint.periodDate, pricePoints) {
        findNearestPriceOnOrBefore(activePoint.periodDate, pricePoints)
    }
    val minVal = points.minOfOrNull { it.value } ?: 0.0
    val maxVal = points.maxOfOrNull { it.value } ?: 1.0
    val padVal = ((maxVal - minVal) * 0.15).coerceAtLeast(0.5)
    val yMin = if (isBarChart) minOf(0.0, minVal - padVal) else minVal - padVal
    val yMax = if (isBarChart) maxOf(0.0, maxVal + padVal) else maxVal + padVal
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

            // Active point readout (+ corresponding stock price)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${activePoint.label} (${activePoint.periodDate})",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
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
                }
                Text(
                    text = valueFormatter(activePoint.value),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = lineColor,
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
                            selectedIdx = mapXToIdx(offset.x, chartWidthPx, countState.value)
                        }
                    }
                    .pointerInput(points) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                selectedIdx = mapXToIdx(offset.x, chartWidthPx, countState.value)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                selectedIdx = mapXToIdx(change.position.x, chartWidthPx, countState.value)
                            }
                        )
                    }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (priceOverlay.size >= 2) {
                        val pMin = priceOverlay.minOf { it.price }
                        val pMax = priceOverlay.maxOf { it.price }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(9.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(PriceOverlayColor)
                            )
                            Text(
                                text = "股價 $pricePrefix${formatPriceText(pMin)} ~ $pricePrefix${formatPriceText(pMax)}",
                                fontSize = 10.sp,
                                color = PriceOverlayColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    Text(
                        text = "高 ${valueFormatter(maxVal)} / 低 ${valueFormatter(minVal)}",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val padX = w * 0.05f
                    val usableW = (w - 2f * padX).coerceAtLeast(1f)
                    val count = points.size

                    fun xOf(i: Int): Float = if (count <= 1) w / 2f else padX + (i.toFloat() / (count - 1)) * usableW
                    fun yOf(v: Double): Float = (h - ((v - yMin) / yRange).toFloat() * h).coerceIn(6.dp.toPx(), h - 6.dp.toPx())

                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    listOf(0.15f, 0.5f, 0.85f).forEach { frac ->
                        val y = h * frac
                        drawLine(Color.Gray.copy(alpha = 0.2f), Offset(padX, y), Offset(w - padX, y), 1.dp.toPx(), pathEffect = dash)
                    }

                    // Background Stock Price Area & Line (aligned chronologically to period dates)
                    if (priceOverlay.size >= 2) {
                        drawBackgroundPriceSeries(
                            overlayPoints = priceOverlay,
                            padX = padX,
                            usableW = usableW,
                            chartHeight = h
                        )
                    }

                    // Selected vertical guide
                    val selX = xOf(safeIdx)
                    drawLine(
                        color = Color(0xFF546E7A).copy(alpha = 0.65f),
                        start = Offset(selX, 0f),
                        end = Offset(selX, h),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dash
                    )

                    if (isBarChart) {
                        val zeroY = yOf(0.0)
                        drawLine(Color.Gray.copy(alpha = 0.5f), Offset(padX, zeroY), Offset(w - padX, zeroY), 1.dp.toPx())
                        val step = if (count > 1) usableW / count else usableW * 0.35f
                        val barW = (step * 0.55f).coerceIn(6.dp.toPx(), 24.dp.toPx())

                        points.forEachIndexed { idx, pt ->
                            val cx = xOf(idx)
                            val vy = yOf(pt.value)
                            val top = minOf(zeroY, vy)
                            val barH = abs(vy - zeroY).coerceAtLeast(2.dp.toPx())
                            val barColor = if (pt.value >= 0.0) lineColor else EpsNegativeColor
                            val alpha = if (idx == safeIdx) 0.95f else 0.5f
                            drawRect(
                                color = barColor.copy(alpha = alpha),
                                topLeft = Offset(cx - barW / 2f, top),
                                size = Size(barW, barH)
                            )
                        }
                    }

                    // Connecting trend line
                    val path = Path()
                    points.forEachIndexed { idx, pt ->
                        val x = xOf(idx)
                        val y = yOf(pt.value)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path = path, color = lineColor, style = Stroke(width = 2.2.dp.toPx()))

                    // Data points
                    points.forEachIndexed { idx, pt ->
                        val x = xOf(idx)
                        val y = yOf(pt.value)
                        val dotColor = if (isBarChart && pt.value < 0.0) EpsNegativeColor else lineColor
                        if (idx == safeIdx) {
                            drawCircle(Color.White, radius = 6.dp.toPx(), center = Offset(x, y))
                            drawCircle(dotColor, radius = 4.4.dp.toPx(), center = Offset(x, y))
                        } else {
                            drawCircle(dotColor, radius = 3.dp.toPx(), center = Offset(x, y))
                        }
                    }
                }

                // Period Labels (show first, middle, last or all if <= 6)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (points.size <= 6) {
                        points.forEachIndexed { idx, pt ->
                            Text(
                                text = pt.label,
                                fontSize = 10.sp,
                                fontWeight = if (idx == safeIdx) FontWeight.Bold else FontWeight.Normal,
                                color = if (idx == safeIdx) MaterialTheme.colorScheme.primary else Color.Gray,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        val indices = listOf(0, points.size / 3, (points.size * 2) / 3, points.lastIndex).distinct()
                        indices.forEach { idx ->
                            Text(
                                text = points[idx].label,
                                fontSize = 10.sp,
                                color = Color.Gray
                            )
                        }
                    }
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
                title = "近五年 EPS 走勢圖",
                subtitle = "單位：$currency / 股",
                points = epsSeries,
                lineColor = EpsPositiveColor,
                isBarChart = true,
                pricePoints = pricePoints,
                isTwMarket = isTwMarket,
                valueFormatter = { formatPriceText(it) }
            )
        }

        if (annualSummaries.isNotEmpty()) {
            val summaryRows = remember(annualSummaries) { annualSummaries.takeLast(5).chunked(3) }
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
                        text = "近五年年度 EPS 累計",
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
                                val sub = if (summary.quarterCount < 4) "(${summary.quarterCount}季)" else "(全年)"
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${summary.year} $sub",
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

internal data class PriceOverlayPoint(
    val xFrac: Float,
    val price: Double,
    val date: String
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
    fillPath.lineTo(xOf(overlayPoints.last().xFrac), chartHeight)
    fillPath.close()

    drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
            colors = listOf(
                PriceOverlayColor.copy(alpha = 0.20f),
                PriceOverlayColor.copy(alpha = 0.03f)
            ),
            startY = topMargin,
            endY = chartHeight
        )
    )
    drawPath(
        path = linePath,
        color = PriceOverlayColor.copy(alpha = 0.62f),
        style = Stroke(width = 1.5.dp.toPx())
    )
}
