package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val PriceYearPalette5 = listOf(
    Color(0xFF90A4AE), // oldest
    Color(0xFF8E24AA),
    Color(0xFF00897B),
    Color(0xFFFB8C00),
    Color(0xFF1E88E5)  // latest
)
private val PriceYearPaletteLatest = Color(0xFF1E88E5)

data class MonthlyPriceSeasonalityPoint(
    val year: Int,
    val month: Int,
    val openPrice: Double,
    val closePrice: Double,
    val highPrice: Double,
    val lowPrice: Double,
    val baselinePrice: Double,
    val monthlyReturnPercent: Double
)

data class MonthlySeasonalityStat(
    val month: Int,
    val sampleCount: Int,
    val upCount: Int,
    val downCount: Int,
    val winRatePercent: Double,
    val avgReturnPercent: Double,
    val minReturnPercent: Double,
    val maxReturnPercent: Double
)

data class FiveYearMonthlyPriceSeasonality(
    val years: List<Int>,
    val pointsByYearMonth: Map<Pair<Int, Int>, MonthlyPriceSeasonalityPoint>,
    val monthStats: Map<Int, MonthlySeasonalityStat>,
    val latestYear: Int,
    val latestMonth: Int
)

private enum class MonthlyPriceChartMode(val label: String) {
    RETURN_PCT("同月漲跌幅 (%)"),
    CLOSE_PRICE("月收盤價")
}

internal fun computeFiveYearMonthlyPriceSeasonality(
    points: List<TechnicalPoint>,
    maxYears: Int = 5
): FiveYearMonthlyPriceSeasonality? {
    if (points.isEmpty()) return null

    data class DatedPoint(
        val year: Int,
        val month: Int,
        val point: TechnicalPoint
    )

    val validDated = points.mapNotNull { pt ->
        if (pt.close <= 0.0 || pt.date.length < 7) return@mapNotNull null
        val yr = pt.date.substring(0, 4).toIntOrNull() ?: return@mapNotNull null
        val mo = pt.date.substring(5, 7).toIntOrNull() ?: return@mapNotNull null
        if (mo !in 1..12) return@mapNotNull null
        DatedPoint(yr, mo, pt)
    }.sortedBy { it.point.date }

    if (validDated.isEmpty()) return null

    val groupedByYm = LinkedHashMap<Pair<Int, Int>, MutableList<TechnicalPoint>>()
    for (item in validDated) {
        groupedByYm.getOrPut(item.year to item.month) { mutableListOf() }.add(item.point)
    }

    val allMonthlyPoints = mutableListOf<MonthlyPriceSeasonalityPoint>()
    var prevMonthClose: Double? = null
    for ((ym, bucket) in groupedByYm) {
        val first = bucket.first()
        val last = bucket.last()
        val monthOpen = first.open.takeIf { it > 0.0 } ?: first.close
        val monthClose = last.close
        val monthHigh = bucket.maxOf { if (it.high > 0.0) it.high else it.close }
        val monthLow = bucket.minOf { if (it.low > 0.0) it.low else it.close }
        val baseline = prevMonthClose?.takeIf { it > 0.0 } ?: monthOpen
        val returnPct = if (baseline > 0.0) ((monthClose - baseline) / baseline) * 100.0 else 0.0

        allMonthlyPoints.add(
            MonthlyPriceSeasonalityPoint(
                year = ym.first,
                month = ym.second,
                openPrice = monthOpen,
                closePrice = monthClose,
                highPrice = monthHigh,
                lowPrice = monthLow,
                baselinePrice = baseline,
                monthlyReturnPercent = returnPct
            )
        )
        prevMonthClose = monthClose
    }

    val years = allMonthlyPoints.map { it.year }.distinct().sorted().takeLast(maxYears.coerceAtLeast(1))
    if (years.isEmpty()) return null
    val yearSet = years.toSet()

    val filteredPoints = allMonthlyPoints.filter { it.year in yearSet }
    if (filteredPoints.size < 2) return null

    val byYm = filteredPoints.associateBy { it.year to it.month }
    val stats = LinkedHashMap<Int, MonthlySeasonalityStat>()
    for (m in 1..12) {
        val monthEntries = years.mapNotNull { yr -> byYm[yr to m] }
        if (monthEntries.isNotEmpty()) {
            val returns = monthEntries.map { it.monthlyReturnPercent }
            val upCount = returns.count { it > 0.0 }
            val downCount = returns.count { it < 0.0 }
            val sampleCount = returns.size
            stats[m] = MonthlySeasonalityStat(
                month = m,
                sampleCount = sampleCount,
                upCount = upCount,
                downCount = downCount,
                winRatePercent = (upCount.toDouble() / sampleCount.toDouble()) * 100.0,
                avgReturnPercent = returns.average(),
                minReturnPercent = returns.minOrNull() ?: 0.0,
                maxReturnPercent = returns.maxOrNull() ?: 0.0
            )
        }
    }

    val latest = filteredPoints.last()
    return FiveYearMonthlyPriceSeasonality(
        years = years,
        pointsByYearMonth = byYm,
        monthStats = stats,
        latestYear = latest.year,
        latestMonth = latest.month
    )
}

@Composable
internal fun FiveYearMonthlyPriceCard(
    pricePoints: List<TechnicalPoint>,
    isTwMarket: Boolean,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = true,
    collapsible: Boolean = true
) {
    val seasonality = remember(pricePoints) {
        computeFiveYearMonthlyPriceSeasonality(pricePoints, maxYears = 5)
    } ?: return

    val years = seasonality.years
    val byYearMonth = seasonality.pointsByYearMonth
    val yearColors = remember(years) {
        val palette = PriceYearPalette5.takeLast(years.size)
        years.mapIndexed { idx, yr -> yr to (palette.getOrNull(idx) ?: PriceYearPaletteLatest) }.toMap()
    }
    val pricePrefix = if (isTwMarket) "" else "$"
    val bullColor = tradeBullColor(isTwMarket)
    val bearColor = tradeBearColor(isTwMarket)

    var isExpanded by remember(seasonality.latestYear, seasonality.latestMonth, initiallyExpanded) {
        mutableStateOf(initiallyExpanded)
    }
    var chartMode by remember { mutableStateOf(MonthlyPriceChartMode.RETURN_PCT) }
    var selectedMonth by remember(seasonality.latestYear, seasonality.latestMonth) {
        mutableStateOf(seasonality.latestMonth)
    }
    var chartWidthPx by remember { mutableStateOf(1f) }

    fun mapXToMonth(x: Float, widthPx: Float): Int {
        if (widthPx <= 0f) return 1
        val pad = widthPx * 0.04f
        val usable = (widthPx - 2f * pad).coerceAtLeast(1f)
        val ratio = ((x - pad) / usable).coerceIn(0f, 1f)
        return (ratio * 11f).roundToInt().coerceIn(0, 11) + 1
    }

    val allPts = remember(byYearMonth) { byYearMonth.values.toList() }
    val (yMin, yMax) = remember(allPts, chartMode) {
        if (chartMode == MonthlyPriceChartMode.RETURN_PCT) {
            val rawMin = allPts.minOfOrNull { it.monthlyReturnPercent } ?: -5.0
            val rawMax = allPts.maxOfOrNull { it.monthlyReturnPercent } ?: 5.0
            val paddedMin = minOf(rawMin, 0.0) - maxOf(abs(rawMax - rawMin) * 0.12, 1.5)
            val paddedMax = maxOf(rawMax, 0.0) + maxOf(abs(rawMax - rawMin) * 0.12, 1.5)
            paddedMin to paddedMax
        } else {
            val rawMin = allPts.minOfOrNull { it.closePrice } ?: 0.0
            val rawMax = allPts.maxOfOrNull { it.closePrice } ?: 1.0
            val span = (rawMax - rawMin).coerceAtLeast(rawMax * 0.05).coerceAtLeast(0.01)
            (rawMin - span * 0.1).coerceAtLeast(0.0) to (rawMax + span * 0.1)
        }
    }
    val yRange = (yMax - yMin).coerceAtLeast(0.01)

    val selectedStat = seasonality.monthStats[selectedMonth]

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
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (collapsible) {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { isExpanded = !isExpanded }
                        } else Modifier
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "近五年股價與同月漲跌幅 (1~12月)",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    val curStat = seasonality.monthStats[seasonality.latestMonth]
                    val subtitle = if (curStat != null) {
                        "${seasonality.latestMonth}月近${curStat.sampleCount}年上漲機率 ${curStat.winRatePercent.roundToInt()}% · 均 ${formatSeasonalitySignedPct(curStat.avgReturnPercent)}"
                    } else {
                        "比較近 ${years.size} 年相同月份股價走勢與季節性漲跌幅"
                    }
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = if (curStat != null && curStat.avgReturnPercent > 0.0) bullColor
                        else if (curStat != null && curStat.avgReturnPercent < 0.0) bearColor
                        else Color.Gray,
                        maxLines = 1
                    )
                }
                if (collapsible) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "收折" else "展開",
                        tint = Color.Gray
                    )
                }
            }

            AnimatedVisibility(visible = !collapsible || isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Chart Mode Toggle + Year Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MonthlyPriceChartMode.entries.forEach { mode ->
                            val selected = chartMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { chartMode = mode },
                                label = {
                                    Text(
                                        text = mode.label,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                    }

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
                                        .background(yearColors[yr] ?: PriceYearPaletteLatest)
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
                    }

                    // Selected Month Comparison Readout Box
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${selectedMonth}月同月比較",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (selectedStat != null && selectedStat.sampleCount >= 3) {
                                        val (biasLabel, biasColor) = when {
                                            selectedStat.winRatePercent >= 66.0 && selectedStat.avgReturnPercent > 1.0 ->
                                                "歷年偏多" to bullColor
                                            selectedStat.winRatePercent <= 34.0 && selectedStat.avgReturnPercent < -1.0 ->
                                                "歷年偏空" to bearColor
                                            else -> "歷年震盪" to tradeNeutralColor
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = biasColor.copy(alpha = 0.14f)
                                        ) {
                                            Text(
                                                text = biasLabel,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = biasColor,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                if (selectedStat != null) {
                                    val statColor = when {
                                        selectedStat.avgReturnPercent > 0.05 -> bullColor
                                        selectedStat.avgReturnPercent < -0.05 -> bearColor
                                        else -> Color.Gray
                                    }
                                    Text(
                                        text = "勝率 ${selectedStat.winRatePercent.roundToInt()}%(${selectedStat.upCount}/${selectedStat.sampleCount}) · 均 ${formatSeasonalitySignedPct(selectedStat.avgReturnPercent)}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = statColor,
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
                                        val pt = byYearMonth[yr to selectedMonth]
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(yearColors[yr] ?: PriceYearPaletteLatest)
                                                )
                                                Text(
                                                    text = "${yr}年",
                                                    fontSize = 11.sp,
                                                    color = Color.Gray,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                            if (pt != null) {
                                                val retColor = when {
                                                    pt.monthlyReturnPercent > 0.001 -> bullColor
                                                    pt.monthlyReturnPercent < -0.001 -> bearColor
                                                    else -> Color.Gray
                                                }
                                                Text(
                                                    text = formatSeasonalitySignedPct(pt.monthlyReturnPercent),
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = retColor,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                                Text(
                                                    text = "收 $pricePrefix${formatPriceText(pt.closePrice)}",
                                                    fontSize = 10.sp,
                                                    color = Color.Gray,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            } else {
                                                Text(
                                                    text = "-",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.Gray
                                                )
                                            }
                                        }
                                    }
                                    repeat(3 - rowYears.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // 1~12 Month Multi-Year Interactive Line Chart
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { if (it.width > 0) chartWidthPx = it.width.toFloat() }
                            .pointerInput(seasonality, chartMode) {
                                detectTapGestures { offset ->
                                    selectedMonth = mapXToMonth(offset.x, chartWidthPx)
                                }
                            }
                            .pointerInput(seasonality, chartMode) {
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
                        val topAxisLabel = if (chartMode == MonthlyPriceChartMode.RETURN_PCT) {
                            val hi = allPts.maxOfOrNull { it.monthlyReturnPercent } ?: 0.0
                            val lo = allPts.minOfOrNull { it.monthlyReturnPercent } ?: 0.0
                            "區間 ${formatSeasonalitySignedPct(lo)} ~ ${formatSeasonalitySignedPct(hi)}"
                        } else {
                            val hi = allPts.maxOfOrNull { it.closePrice } ?: 0.0
                            val lo = allPts.minOfOrNull { it.closePrice } ?: 0.0
                            "股價 $pricePrefix${formatPriceText(lo)} ~ $pricePrefix${formatPriceText(hi)}"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (chartMode == MonthlyPriceChartMode.RETURN_PCT) "單月漲跌幅（相對上月收盤）" else "每月月底收盤價",
                                fontSize = 10.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = topAxisLabel,
                                fontSize = 11.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(175.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            val padX = w * 0.04f
                            val usableW = (w - 2f * padX).coerceAtLeast(1f)

                            fun xOfMonth(m: Int): Float = padX + ((m - 1).toFloat() / 11f) * usableW
                            fun yOfVal(v: Double): Float =
                                (h - ((v - yMin) / yRange).toFloat() * h).coerceIn(5.dp.toPx(), h - 5.dp.toPx())

                            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                            listOf(0.15f, 0.5f, 0.85f).forEach { frac ->
                                val y = h * frac
                                drawLine(
                                    Color.Gray.copy(alpha = 0.18f),
                                    Offset(padX, y),
                                    Offset(w - padX, y),
                                    1.dp.toPx(),
                                    pathEffect = dash
                                )
                            }

                            // Highlight 0% baseline in Return % mode
                            if (chartMode == MonthlyPriceChartMode.RETURN_PCT && yMin < 0.0 && yMax > 0.0) {
                                val zeroY = yOfVal(0.0)
                                drawLine(
                                    color = Color(0xFF546E7A).copy(alpha = 0.65f),
                                    start = Offset(padX, zeroY),
                                    end = Offset(w - padX, zeroY),
                                    strokeWidth = 1.2.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 4f), 0f)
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
                                val color = yearColors[yr] ?: PriceYearPaletteLatest
                                val isLatestYear = yrIdx == years.lastIndex
                                val strokePx = if (isLatestYear) 2.5.dp.toPx() else 1.7.dp.toPx()
                                val path = Path()
                                var started = false
                                for (m in 1..12) {
                                    val pt = byYearMonth[yr to m]
                                    if (pt != null) {
                                        val v = if (chartMode == MonthlyPriceChartMode.RETURN_PCT) pt.monthlyReturnPercent else pt.closePrice
                                        val x = xOfMonth(m)
                                        val y = yOfVal(v)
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
                                    val v = if (chartMode == MonthlyPriceChartMode.RETURN_PCT) pt.monthlyReturnPercent else pt.closePrice
                                    val x = xOfMonth(m)
                                    val y = yOfVal(v)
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
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedMonth = m }
                                )
                            }
                        }
                    }

                    // 1~12 Month Seasonality Quick-Scan Heatmap (2 rows of 6 months, tappable)
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "各月近 ${years.size} 年平均漲跌幅與勝率（點選月份查看各年明細）",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                        listOf(1..6, 7..12).forEach { range ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (m in range) {
                                    val st = seasonality.monthStats[m]
                                    val isSel = m == selectedMonth
                                    val tileColor = when {
                                        st == null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                        st.avgReturnPercent > 0.05 -> bullColor.copy(alpha = (0.10f + (abs(st.avgReturnPercent).toFloat() / 18f).coerceIn(0f, 0.22f)))
                                        st.avgReturnPercent < -0.05 -> bearColor.copy(alpha = (0.10f + (abs(st.avgReturnPercent).toFloat() / 18f).coerceIn(0f, 0.22f)))
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    }
                                    val textColor = when {
                                        st == null -> Color.Gray
                                        st.avgReturnPercent > 0.05 -> bullColor
                                        st.avgReturnPercent < -0.05 -> bearColor
                                        else -> Color.Gray
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(tileColor)
                                            .then(
                                                if (isSel) Modifier.border(
                                                    width = 1.4.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) else Modifier
                                            )
                                            .clickable { selectedMonth = m }
                                            .padding(vertical = 4.dp, horizontal = 2.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "${m}月",
                                            fontSize = 10.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = st?.let { formatSeasonalityCompactPct(it.avgReturnPercent) } ?: "-",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = textColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = st?.let { "${it.winRatePercent.roundToInt()}%" } ?: "",
                                            fontSize = 9.sp,
                                            color = Color.Gray,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "提示：點擊或長按拖曳走勢圖可比較近五年同月漲跌幅與收盤價，輔助判斷季節性強弱月份",
                        fontSize = 10.5.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }
}

private fun formatSeasonalitySignedPct(value: Double): String {
    val scaled = (value * 10.0).roundToLong()
    val sign = if (scaled > 0L) "+" else if (scaled < 0L) "-" else ""
    val a = abs(scaled)
    return "$sign${a / 10}.${a % 10}%"
}

private fun formatSeasonalityCompactPct(value: Double): String {
    val scaled = (value * 10.0).roundToLong()
    val sign = if (scaled > 0L) "+" else if (scaled < 0L) "-" else ""
    val a = abs(scaled)
    return if (a >= 100L) "$sign${a / 10}%" else "$sign${a / 10}.${a % 10}%"
}
