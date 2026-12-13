package com.tendchen.stockpricepred

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val Ma1Color = Color(0xFF1E88E5)
private val Ma5Color = Color(0xFFFB8C00)
private val Ma20Color = Color(0xFF8E24AA)
private val RsiLineColor = Color(0xFF00897B)
private val KdKColor = Color(0xFF1E88E5)
private val KdDColor = Color(0xFFFB8C00)
private val CrosshairColor = Color(0xFF546E7A)

private enum class TechnicalOscillator {
    RSI,
    KD
}

@Composable
fun TechnicalTabContent(
    technicalData: TechnicalData?,
    isTwMarket: Boolean
) {
    val effectiveIsTw = technicalData?.isTwMarket ?: isTwMarket

    if (technicalData == null || (technicalData.isLoading && technicalData.points.isEmpty())) {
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

    if (technicalData.points.isEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Text(
                text = technicalData.errorMessage ?: "目前無技術面歷史資料",
                fontSize = 14.sp,
                color = Color.Gray,
                modifier = Modifier.padding(20.dp)
            )
        }
        return
    }

    // Range selection: 3M (~65), 6M (~130), 1Y (~252), 3Y (~756), 5Y (all)
    var selectedRange by remember(technicalData.symbol) { mutableStateOf(65) }
    val allPoints = technicalData.points
    val visiblePoints = remember(allPoints, selectedRange) {
        if (selectedRange <= 0 || allPoints.size <= selectedRange) allPoints
        else allPoints.takeLast(selectedRange)
    }

    var selectedIndex by remember(technicalData.symbol) { mutableStateOf<Int?>(null) }
    var isDraggingCrosshair by remember(technicalData.symbol) { mutableStateOf(false) }
    var selectedOscillator by remember(technicalData.symbol) { mutableStateOf(TechnicalOscillator.RSI) }
    var chartAreaWidthPx by remember { mutableStateOf(1f) }

    val activeIndex = (selectedIndex ?: (visiblePoints.size - 1)).coerceIn(0, (visiblePoints.size - 1).coerceAtLeast(0))
    val activePoint = visiblePoints[activeIndex]
    val pointCountState = rememberUpdatedState(visiblePoints.size)

    fun mapXToIndex(x: Float, widthPx: Float, count: Int): Int {
        if (count <= 1 || widthPx <= 0f) return 0
        val pad = widthPx * 0.02f
        val usable = (widthPx - 2f * pad).coerceAtLeast(1f)
        val ratio = ((x - pad) / usable).coerceIn(0f, 1f)
        return (ratio * (count - 1)).roundToInt().coerceIn(0, count - 1)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Range selector chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val ranges = listOf(
                    65 to "3個月",
                    130 to "6個月",
                    252 to "1年",
                    756 to "3年",
                    0 to "5年"
                )
                ranges.forEach { (days, label) ->
                    FilterChip(
                        selected = selectedRange == days,
                        onClick = {
                            selectedRange = days
                            selectedIndex = null
                            isDraggingCrosshair = false
                        },
                        label = { Text(label, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                    )
                }
            }
            if (selectedIndex != null) {
                TextButton(
                    onClick = { selectedIndex = null },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("回到最新", fontSize = 12.sp, maxLines = 1)
                }
            }
        }

        // Selected Date Readout Card
        TechnicalReadoutCard(
            point = activePoint,
            isSelected = selectedIndex != null,
            isDragging = isDraggingCrosshair,
            isTwMarket = effectiveIsTw,
            oscillator = selectedOscillator
        )

        // Interactive Synchronized 3-Panel Chart Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .onSizeChanged { size ->
                        if (size.width > 0) chartAreaWidthPx = size.width.toFloat()
                    }
                    .pointerInput(technicalData.symbol, selectedRange) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                isDraggingCrosshair = true
                                selectedIndex = mapXToIndex(offset.x, chartAreaWidthPx, pointCountState.value)
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                selectedIndex = mapXToIndex(change.position.x, chartAreaWidthPx, pointCountState.value)
                            },
                            onDragEnd = {
                                isDraggingCrosshair = false
                            },
                            onDragCancel = {
                                isDraggingCrosshair = false
                            }
                        )
                    }
                    .pointerInput(technicalData.symbol, selectedRange) {
                        detectTapGestures { offset ->
                            selectedIndex = mapXToIndex(offset.x, chartAreaWidthPx, pointCountState.value)
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Panel 1: Daily Candlesticks + Daily / Weekly / Monthly MA
                MaChartSection(
                    points = visiblePoints,
                    isTwMarket = effectiveIsTw,
                    highlightIndex = if (selectedIndex != null) activeIndex else null
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Panel 2: Volume
                VolumeChartSection(
                    points = visiblePoints,
                    isTwMarket = effectiveIsTw,
                    highlightIndex = if (selectedIndex != null) activeIndex else null
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Panel 3: RSI (14) / KD (9,3,3)
                OscillatorChartSection(
                    points = visiblePoints,
                    oscillator = selectedOscillator,
                    onSelectOscillator = { selectedOscillator = it },
                    highlightIndex = if (selectedIndex != null) activeIndex else null
                )

                // Shared X-Axis Date Labels
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = visiblePoints.first().date,
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                    if (visiblePoints.size >= 3) {
                        Text(
                            text = visiblePoints[visiblePoints.size / 2].date,
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                    Text(
                        text = visiblePoints.last().date,
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }

                Text(
                    text = "提示：點擊或長按並左右移動圖表可選取日期查看開高低收、均線、成交量與 RSI／KD",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
        }
    }
}

@Composable
private fun TechnicalReadoutCard(
    point: TechnicalPoint,
    isSelected: Boolean,
    isDragging: Boolean,
    isTwMarket: Boolean,
    oscillator: TechnicalOscillator
) {
    val unitLabel = if (isTwMarket) "張" else "股"
    val rsiValue = point.rsi14
    val rsiColor = when {
        rsiValue == null -> Color.Gray
        rsiValue >= 70.0 -> Color(0xFFE53935)
        rsiValue <= 30.0 -> Color(0xFF43A047)
        else -> RsiLineColor
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 6.dp else 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDragging) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = point.date,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            text = if (isDragging) "選取中" else if (isSelected) "已選取日期" else "最新交易日",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Row 0: Daily K-bar OHLC
            val candleBullish = point.close >= point.open
            val candleColor = if (isTwMarket) {
                if (candleBullish) Color(0xFFE53935) else Color(0xFF43A047)
            } else {
                if (candleBullish) Color(0xFF4CAF50) else Color(0xFFF44336)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OhlcValueItem("開", formatPriceText(point.open), modifier = Modifier.weight(1f))
                OhlcValueItem("高", formatPriceText(point.high), modifier = Modifier.weight(1f))
                OhlcValueItem("低", formatPriceText(point.low), modifier = Modifier.weight(1f))
                OhlcValueItem("收", formatPriceText(point.close), valueColor = candleColor, modifier = Modifier.weight(1f))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // Row 1: Daily / Weekly / Monthly MA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricValueItem(
                    dotColor = Ma1Color,
                    label = "日線 (1MA)",
                    value = formatPriceText(point.close),
                    modifier = Modifier.weight(1f)
                )
                MetricValueItem(
                    dotColor = Ma5Color,
                    label = "周線 (5MA)",
                    value = point.ma5?.let { formatPriceText(it) } ?: "-",
                    modifier = Modifier.weight(1f)
                )
                MetricValueItem(
                    dotColor = Ma20Color,
                    label = "月線 (20MA)",
                    value = point.ma20?.let { formatPriceText(it) } ?: "-",
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            // Row 2: Volume & RSI / KD
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricValueItem(
                    dotColor = Color(0xFF78909C),
                    label = "成交量",
                    value = "${formatCompactVolume(point.volume, isTwMarket)} $unitLabel",
                    modifier = Modifier.weight(1.2f)
                )
                if (oscillator == TechnicalOscillator.RSI) {
                    MetricValueItem(
                        dotColor = rsiColor,
                        label = "RSI (14)",
                        value = rsiValue?.let { formatOneDecimal(it) } ?: "-",
                        valueColor = rsiColor,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    MetricValueItem(
                        dotColor = KdKColor,
                        label = "K (9)",
                        value = point.k9?.let { formatOneDecimal(it) } ?: "-",
                        valueColor = KdKColor,
                        modifier = Modifier.weight(0.75f)
                    )
                    MetricValueItem(
                        dotColor = KdDColor,
                        label = "D (9)",
                        value = point.d9?.let { formatOneDecimal(it) } ?: "-",
                        valueColor = KdDColor,
                        modifier = Modifier.weight(0.75f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricValueItem(
    dotColor: Color,
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(text = label, fontSize = 11.sp, color = Color.Gray)
        }
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

@Composable
private fun OhlcValueItem(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = label, fontSize = 11.sp, color = Color.Gray, maxLines = 1, softWrap = false)
        Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = valueColor, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun MaChartSection(
    points: List<TechnicalPoint>,
    isTwMarket: Boolean,
    highlightIndex: Int?
) {
    val allValues = points.flatMap { p -> listOfNotNull(p.high, p.low, p.open, p.close, p.ma5, p.ma20) }
    val minVal = allValues.minOrNull() ?: 0.0
    val maxVal = allValues.maxOrNull() ?: 1.0
    val padVal = ((maxVal - minVal) * 0.08).coerceAtLeast(0.01)
    val yMin = minVal - padVal
    val yMax = maxVal + padVal
    val yRange = (yMax - yMin).coerceAtLeast(0.01)

    val bullColor = if (isTwMarket) Color(0xFFE53935) else Color(0xFF4CAF50)
    val bearColor = if (isTwMarket) Color(0xFF43A047) else Color(0xFFF44336)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("日K線與日周月均線", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text(
                text = "高 ${formatPriceText(maxVal)} / 低 ${formatPriceText(minVal)}",
                fontSize = 11.sp,
                color = Color.Gray,
                maxLines = 1,
                softWrap = false
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot("日K", bullColor)
            LegendDot("1MA", Ma1Color)
            LegendDot("5MA", Ma5Color)
            LegendDot("20MA", Ma20Color)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(195.dp)
        ) {
            val w = size.width
            val h = size.height
            val padX = w * 0.02f
            val usableW = (w - 2f * padX).coerceAtLeast(1f)
            val count = points.size

            fun xOf(i: Int): Float = if (count <= 1) w / 2f else padX + (i.toFloat() / (count - 1)) * usableW
            fun yOf(v: Double): Float = (h - ((v - yMin) / yRange).toFloat() * h).coerceIn(0f, h)

            // Horizontal guide lines
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            listOf(0.1f, 0.5f, 0.9f).forEach { frac ->
                val y = h * frac
                drawLine(
                    color = Color.Gray.copy(alpha = 0.2f),
                    start = Offset(padX, y),
                    end = Offset(w - padX, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            // Draw daily candlesticks behind MAs for easy comparison
            val step = if (count > 1) usableW / count else usableW
            val candleW = (step * 0.64f).coerceIn(1.dp.toPx(), 7.dp.toPx())
            val wickStroke = (step * 0.25f).coerceIn(0.7.dp.toPx(), 1.2.dp.toPx())

            points.forEachIndexed { idx, p ->
                val cx = xOf(idx)
                val isBull = p.close >= p.open
                val baseColor = if (isBull) bullColor else bearColor
                val alpha = when {
                    highlightIndex == null -> 0.55f
                    highlightIndex == idx -> 0.95f
                    else -> 0.30f
                }
                val wickAlpha = if (highlightIndex == idx) 0.95f else 0.60f

                val yHigh = yOf(p.high)
                val yLow = yOf(p.low)
                val yOpen = yOf(p.open)
                val yClose = yOf(p.close)

                // High-low wick
                drawLine(
                    color = baseColor.copy(alpha = wickAlpha),
                    start = Offset(cx, yHigh),
                    end = Offset(cx, yLow),
                    strokeWidth = wickStroke
                )

                // Open-close body
                val bodyTop = minOf(yOpen, yClose)
                val bodyHeight = abs(yClose - yOpen).coerceAtLeast(1.dp.toPx())
                drawRect(
                    color = baseColor.copy(alpha = alpha),
                    topLeft = Offset(cx - candleW / 2f, bodyTop),
                    size = Size(candleW, bodyHeight)
                )
            }

            // Draw 20MA, 5MA, 1MA on top of candlesticks
            drawSeriesPath(points.map { it.ma20 }, Ma20Color, 1.8.dp.toPx(), ::xOf, ::yOf)
            drawSeriesPath(points.map { it.ma5 }, Ma5Color, 1.8.dp.toPx(), ::xOf, ::yOf)
            drawSeriesPath(points.map { it.close }, Ma1Color, 1.6.dp.toPx(), ::xOf, ::yOf)

            // Crosshair
            if (highlightIndex != null && highlightIndex in points.indices) {
                val cx = xOf(highlightIndex)
                drawLine(
                    color = CrosshairColor.copy(alpha = 0.85f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, h),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = dashEffect
                )
                val p = points[highlightIndex]
                p.ma20?.let { drawCircle(Ma20Color, radius = 4.dp.toPx(), center = Offset(cx, yOf(it))) }
                p.ma5?.let { drawCircle(Ma5Color, radius = 4.dp.toPx(), center = Offset(cx, yOf(it))) }
                drawCircle(Color.White, radius = 5.5.dp.toPx(), center = Offset(cx, yOf(p.close)))
                drawCircle(Ma1Color, radius = 4.dp.toPx(), center = Offset(cx, yOf(p.close)))
            }
        }
    }
}

@Composable
private fun VolumeChartSection(
    points: List<TechnicalPoint>,
    isTwMarket: Boolean,
    highlightIndex: Int?
) {
    val maxVol = points.maxOfOrNull { it.volume }?.coerceAtLeast(1.0) ?: 1.0
    val unitLabel = if (isTwMarket) "張" else "股"

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("成交量 ($unitLabel)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "最大 ${formatCompactVolume(maxVol, isTwMarket)}",
                fontSize = 11.sp,
                color = Color.Gray
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
        ) {
            val w = size.width
            val h = size.height
            val padX = w * 0.02f
            val usableW = (w - 2f * padX).coerceAtLeast(1f)
            val count = points.size

            fun xOf(i: Int): Float = if (count <= 1) w / 2f else padX + (i.toFloat() / (count - 1)) * usableW

            val step = if (count > 1) usableW / count else usableW
            val barWidth = (step * 0.68f).coerceIn(1.5.dp.toPx(), 10.dp.toPx())

            points.forEachIndexed { idx, pt ->
                val baseColor = if (isTwMarket) {
                    if (pt.isUp) Color(0xFFE53935) else Color(0xFF43A047)
                } else {
                    if (pt.isUp) Color(0xFF4CAF50) else Color(0xFFF44336)
                }
                val alpha = when {
                    highlightIndex == null -> 0.72f
                    highlightIndex == idx -> 1.0f
                    else -> 0.32f
                }
                val barH = ((pt.volume / maxVol) * (h * 0.92f)).toFloat().coerceAtLeast(if (pt.volume > 0) 1.dp.toPx() else 0f)
                val cx = xOf(idx)
                drawRect(
                    color = baseColor.copy(alpha = alpha),
                    topLeft = Offset(cx - barWidth / 2f, h - barH),
                    size = Size(barWidth, barH)
                )
            }

            if (highlightIndex != null && highlightIndex in points.indices) {
                val cx = xOf(highlightIndex)
                drawLine(
                    color = CrosshairColor.copy(alpha = 0.85f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, h),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                )
            }
        }
    }
}

@Composable
private fun OscillatorChartSection(
    points: List<TechnicalPoint>,
    oscillator: TechnicalOscillator,
    onSelectOscillator: (TechnicalOscillator) -> Unit,
    highlightIndex: Int?
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Compact RSI / KD toggle pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OscillatorTogglePill(
                    label = "RSI (14)",
                    selected = oscillator == TechnicalOscillator.RSI,
                    onClick = { onSelectOscillator(TechnicalOscillator.RSI) }
                )
                OscillatorTogglePill(
                    label = "KD (9,3,3)",
                    selected = oscillator == TechnicalOscillator.KD,
                    onClick = { onSelectOscillator(TechnicalOscillator.KD) }
                )
            }

            Text(
                text = if (oscillator == TechnicalOscillator.RSI) "超買 70 / 超賣 30" else "超買 80 / 超賣 20",
                fontSize = 11.sp,
                color = Color.Gray,
                maxLines = 1,
                softWrap = false
            )
        }

        if (oscillator == TechnicalOscillator.KD) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot("K(9)", KdKColor)
                LegendDot("D(9)", KdDColor)
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
        ) {
            val w = size.width
            val h = size.height
            val padX = w * 0.02f
            val usableW = (w - 2f * padX).coerceAtLeast(1f)
            val count = points.size

            fun xOf(i: Int): Float = if (count <= 1) w / 2f else padX + (i.toFloat() / (count - 1)) * usableW
            fun yOf(v: Double): Float = (h - (v.coerceIn(0.0, 100.0) / 100.0).toFloat() * h).coerceIn(0f, h)

            val upperLevel = if (oscillator == TechnicalOscillator.RSI) 70.0 else 80.0
            val lowerLevel = if (oscillator == TechnicalOscillator.RSI) 30.0 else 20.0
            val yUpper = yOf(upperLevel)
            val yMid = yOf(50.0)
            val yLower = yOf(lowerLevel)

            // Shaded neutral band (30..70 for RSI, 20..80 for KD)
            val bandColor = if (oscillator == TechnicalOscillator.RSI) RsiLineColor else KdKColor
            drawRect(
                color = bandColor.copy(alpha = 0.07f),
                topLeft = Offset(padX, yUpper),
                size = Size(usableW, yLower - yUpper)
            )

            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            drawLine(Color(0xFFE53935).copy(alpha = 0.55f), Offset(padX, yUpper), Offset(w - padX, yUpper), 1.dp.toPx(), pathEffect = dash)
            drawLine(Color.Gray.copy(alpha = 0.25f), Offset(padX, yMid), Offset(w - padX, yMid), 1.dp.toPx(), pathEffect = dash)
            drawLine(Color(0xFF43A047).copy(alpha = 0.55f), Offset(padX, yLower), Offset(w - padX, yLower), 1.dp.toPx(), pathEffect = dash)

            if (oscillator == TechnicalOscillator.RSI) {
                drawSeriesPath(points.map { it.rsi14 }, RsiLineColor, 2.dp.toPx(), ::xOf, ::yOf)
            } else {
                drawSeriesPath(points.map { it.d9 }, KdDColor, 1.8.dp.toPx(), ::xOf, ::yOf)
                drawSeriesPath(points.map { it.k9 }, KdKColor, 2.dp.toPx(), ::xOf, ::yOf)
            }

            if (highlightIndex != null && highlightIndex in points.indices) {
                val cx = xOf(highlightIndex)
                drawLine(
                    color = CrosshairColor.copy(alpha = 0.85f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, h),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                )
                val pt = points[highlightIndex]
                if (oscillator == TechnicalOscillator.RSI) {
                    pt.rsi14?.let { r ->
                        drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(cx, yOf(r)))
                        drawCircle(RsiLineColor, radius = 3.6.dp.toPx(), center = Offset(cx, yOf(r)))
                    }
                } else {
                    pt.d9?.let { d ->
                        drawCircle(Color.White, radius = 4.6.dp.toPx(), center = Offset(cx, yOf(d)))
                        drawCircle(KdDColor, radius = 3.4.dp.toPx(), center = Offset(cx, yOf(d)))
                    }
                    pt.k9?.let { k ->
                        drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(cx, yOf(k)))
                        drawCircle(KdKColor, radius = 3.6.dp.toPx(), center = Offset(cx, yOf(k)))
                    }
                }
            }
        }
    }
}

@Composable
private fun OscillatorTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

private fun DrawScope.drawSeriesPath(
    values: List<Double?>,
    color: Color,
    strokeWidthPx: Float,
    xOf: (Int) -> Float,
    yOf: (Double) -> Float
) {
    val path = Path()
    var started = false
    values.forEachIndexed { idx, v ->
        if (v != null && v.isFinite()) {
            val x = xOf(idx)
            val y = yOf(v)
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
        drawPath(path = path, color = color, style = Stroke(width = strokeWidthPx))
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, fontSize = 11.sp, color = Color.Gray)
    }
}

internal fun formatOneDecimal(value: Double): String {
    val scaled = (value * 10.0).roundToLong()
    val neg = scaled < 0
    val absVal = abs(scaled)
    return "${if (neg) "-" else ""}${absVal / 10}.${absVal % 10}"
}

internal fun formatCompactVolume(volume: Double, isTwMarket: Boolean): String {
    if (volume <= 0.0) return "0"
    return if (isTwMarket) {
        when {
            volume >= 100_000.0 -> "${formatOneDecimal(volume / 10_000.0)}萬"
            volume < 1.0 -> formatOneDecimal(volume)
            else -> formatWithCommas(volume.roundToLong())
        }
    } else {
        when {
            volume >= 1_000_000_000.0 -> "${formatOneDecimal(volume / 1_000_000_000.0)}B"
            volume >= 1_000_000.0 -> "${formatOneDecimal(volume / 1_000_000.0)}M"
            volume >= 10_000.0 -> "${formatOneDecimal(volume / 1_000.0)}K"
            else -> formatWithCommas(volume.roundToLong())
        }
    }
}
