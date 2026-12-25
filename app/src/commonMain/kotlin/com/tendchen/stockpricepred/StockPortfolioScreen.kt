package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val PortfolioCostLineColor = Color(0xFF78909C)
private val PortfolioNeutralLineColor = Color(0xFF1976D2)

private val PortfolioAllocationPalette = listOf(
    Color(0xFF3949AB),
    Color(0xFF00897B),
    Color(0xFFF4511E),
    Color(0xFF8E24AA),
    Color(0xFF1E88E5),
    Color(0xFF43A047),
    Color(0xFFFB8C00),
    Color(0xFF6D4C41)
)

@Composable
internal fun portfolioPnlColor(value: Double, isTwMarket: Boolean): Color {
    if (abs(value) < 1e-6) return MaterialTheme.colorScheme.onSurfaceVariant
    return if (isTwMarket) {
        if (value > 0.0) Color(0xFFD32F2F) else Color(0xFF2E7D32)
    } else {
        if (value > 0.0) Color(0xFF2E7D32) else Color(0xFFD32F2F)
    }
}

internal enum class PortfolioTab(val title: String) {
    HOLDINGS("持股明細"),
    TRANSACTIONS("交易紀錄")
}

@Composable
internal fun HomePortfolioSection(
    summary: PortfolioSummary,
    isTwMarket: Boolean,
    mode: TaiexDisplayMode,
    onSelectMode: (TaiexDisplayMode) -> Unit,
    onOpenPortfolio: () -> Unit,
    onAddTrade: () -> Unit,
    valueHistory: PortfolioValueHistoryState = PortfolioValueHistoryState(),
    onSelectChartRange: (PortfolioChartRange) -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header selector bar matching MarketIndicesModeSelectorBar visual style
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isTwMarket) "台股持股" else "美股持股",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Gray
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.clickable { onAddTrade() }
                ) {
                    Text(
                        text = "+ 記一筆",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (summary.hasAnyTransactions) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onOpenPortfolio() }
                    ) {
                        Text(
                            text = "明細 (${summary.openPositions.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TaiexDisplayMode.entries.forEach { option ->
                    val selected = option == mode
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onSelectMode(option) }
                    ) {
                        Text(
                            text = option.shortLabel,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (mode == TaiexDisplayMode.HIDDEN) return@Column

        if (!summary.hasAnyTransactions) {
            Card(
                onClick = onAddTrade,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "尚未輸入${if (isTwMarket) "台股" else "美股"}持股紀錄",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "記錄買進／賣出日期、價位與股數，即可追蹤總資產、均價與當日／累積損益",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onAddTrade,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("+ 新增", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            return@Column
        }

        when (mode) {
            TaiexDisplayMode.TEXT -> {
                val cumColor = portfolioPnlColor(summary.totalCumulativePnl, isTwMarket)
                val dayColor = portfolioPnlColor(summary.totalDailyPnl, isTwMarket)
                Card(
                    onClick = onOpenPortfolio,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("目前總價值", fontSize = 10.sp, color = Color.Gray)
                            Text(
                                text = formatPortfolioCurrency(summary.totalMarketValue, isTwMarket),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("累積損益", fontSize = 10.sp, color = Color.Gray)
                            Text(
                                text = "${formatPortfolioCurrency(summary.totalCumulativePnl, isTwMarket, signed = true)} (${formatPortfolioSignedPercent(summary.totalCumulativeReturnPct)})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = cumColor
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("今日損益", fontSize = 10.sp, color = Color.Gray)
                            Text(
                                text = "${formatPortfolioCurrency(summary.totalDailyPnl, isTwMarket, signed = true)} (${formatPortfolioSignedPercent(summary.totalDailyReturnPct)})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = dayColor
                            )
                        }
                    }
                }
            }

            TaiexDisplayMode.CARD -> {
                PortfolioOverviewCard(
                    summary = summary,
                    isTwMarket = isTwMarket,
                    showManageAction = true,
                    valueHistory = valueHistory,
                    showMiniChart = true,
                    onSelectChartRange = onSelectChartRange,
                    onOpenPortfolio = onOpenPortfolio,
                    onAddTrade = onAddTrade
                )
            }

            TaiexDisplayMode.HIDDEN -> Unit
        }
    }
}

@Composable
internal fun PortfolioOverviewCard(
    summary: PortfolioSummary,
    isTwMarket: Boolean,
    showManageAction: Boolean = false,
    valueHistory: PortfolioValueHistoryState = PortfolioValueHistoryState(),
    showMiniChart: Boolean = false,
    onSelectChartRange: (PortfolioChartRange) -> Unit = {},
    onOpenPortfolio: (() -> Unit)? = null,
    onAddTrade: (() -> Unit)? = null
) {
    val cumColor = portfolioPnlColor(summary.totalCumulativePnl, isTwMarket)
    val dayColor = portfolioPnlColor(summary.totalDailyPnl, isTwMarket)
    val unrealColor = portfolioPnlColor(summary.totalUnrealizedPnl, isTwMarket)
    val realizedColor = portfolioPnlColor(summary.totalRealizedPnl, isTwMarket)
    val hasRealized = abs(summary.totalRealizedPnl) >= (if (isTwMarket) 0.5 else 0.005)
    val isNetCost = summary.costMethod == PortfolioCostMethod.NET_BREAKEVEN
    val totalSoldProceeds = remember(summary) {
        summary.positionsBySymbol.values.sumOf { it.totalSoldProceeds }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onOpenPortfolio != null) Modifier.clickable { onOpenPortfolio() } else Modifier),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top headline: Total Market Value + Currency/Loading status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isTwMarket) "台股目前總價值 (TWD)" else "美股目前總價值 (USD)",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = summary.costMethod.shortLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (!summary.allQuotesLoaded) {
                            Text(
                                text = "報價更新中…",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Text(
                        text = formatPortfolioCurrency(summary.totalMarketValue, isTwMarket),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "總投資報酬率",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                    Text(
                        text = formatPortfolioSignedPercent(summary.totalCumulativeReturnPct),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = cumColor
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Row 1: Invested Cost + Daily P&L
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PortfolioMetricCell(
                    label = if (isNetCost) "投資淨金額（攤平成本）" else "投資總金額（帳面成本）",
                    primaryValue = formatPortfolioCurrency(summary.totalInvestedCost, isTwMarket),
                    secondaryValue = if (abs(summary.totalCumulativeBoughtCost - summary.totalInvestedCost) >= 1.0) {
                        "累積買入 ${formatPortfolioCurrency(summary.totalCumulativeBoughtCost, isTwMarket)}"
                    } else {
                        "持有 ${summary.openPositions.size} 檔"
                    },
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                PortfolioMetricCell(
                    label = "當日獲利／虧損",
                    primaryValue = formatPortfolioCurrency(summary.totalDailyPnl, isTwMarket, signed = true),
                    secondaryValue = formatPortfolioSignedPercent(summary.totalDailyReturnPct),
                    valueColor = dayColor,
                    secondaryColor = dayColor,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 2: Cumulative P&L + Holding Unrealized P&L
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PortfolioMetricCell(
                    label = "累積總損益（含已實現）",
                    primaryValue = formatPortfolioCurrency(summary.totalCumulativePnl, isTwMarket, signed = true),
                    secondaryValue = "總報酬 ${formatPortfolioSignedPercent(summary.totalCumulativeReturnPct)}",
                    valueColor = cumColor,
                    secondaryColor = cumColor,
                    modifier = Modifier.weight(1f)
                )
                PortfolioMetricCell(
                    label = if (isNetCost) "持倉損益（淨投入基準）" else "持倉未實現損益",
                    primaryValue = formatPortfolioCurrency(summary.totalUnrealizedPnl, isTwMarket, signed = true),
                    secondaryValue = formatPortfolioSignedPercent(summary.totalUnrealizedReturnPct),
                    valueColor = unrealColor,
                    secondaryColor = unrealColor,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 3: Dedicated Prominent Realized P&L Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PortfolioMetricCell(
                    label = "已實現損益（賣出累計結算）",
                    primaryValue = if (hasRealized) {
                        formatPortfolioCurrency(summary.totalRealizedPnl, isTwMarket, signed = true)
                    } else {
                        formatPortfolioCurrency(0.0, isTwMarket)
                    },
                    secondaryValue = when {
                        !hasRealized -> "尚無賣出已實現紀錄"
                        isNetCost && summary.openPositions.any { it.totalSoldProceeds > PORTFOLIO_EPSILON } ->
                            "部分賣出差額已攤入現有均價"
                        else -> "已依賣出當下均價結算"
                    },
                    valueColor = if (hasRealized) realizedColor else Color.Gray,
                    secondaryColor = Color.Gray,
                    modifier = Modifier.weight(1f)
                )
                PortfolioMetricCell(
                    label = "賣出總回收／已清倉",
                    primaryValue = formatPortfolioCurrency(totalSoldProceeds, isTwMarket),
                    secondaryValue = "持有 ${summary.openPositions.size} 檔｜已清倉 ${summary.closedPositions.size} 檔",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            // Interactive portfolio value trend chart (shown in Home CARD mode)
            if (showMiniChart && (valueHistory.points.isNotEmpty() || valueHistory.isLoading || valueHistory.errorMessage != null)) {
                PortfolioMiniValueChart(
                    historyState = valueHistory,
                    isTwMarket = isTwMarket,
                    onSelectRange = onSelectChartRange
                )
            }

            // Allocation bar for open holdings
            if (summary.openPositions.isNotEmpty() && summary.totalMarketValue > PORTFOLIO_EPSILON) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                    ) {
                        summary.openPositions.forEachIndexed { idx, pos ->
                            val frac = (pos.weightPct / 100.0).toFloat().coerceAtLeast(0.01f)
                            Box(
                                modifier = Modifier
                                    .weight(frac)
                                    .fillMaxHeight()
                                    .background(PortfolioAllocationPalette[idx % PortfolioAllocationPalette.size])
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        summary.openPositions.take(6).forEachIndexed { idx, pos ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(PortfolioAllocationPalette[idx % PortfolioAllocationPalette.size])
                                )
                                Text(
                                    text = "${pos.symbol.removeSuffix(".TW").removeSuffix(".TWO")} ${formatWithCommas(pos.weightPct, 1)}%",
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                }
            }

            if (showManageAction && (onOpenPortfolio != null || onAddTrade != null)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onAddTrade != null) {
                        TextButton(
                            onClick = onAddTrade,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("+ 記錄買進／賣出", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (onOpenPortfolio != null) {
                        TextButton(
                            onClick = onOpenPortfolio,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("查看個股持股與交易明細 →", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

private fun formatPortfolioAxisDate(date: String, includeYear: Boolean): String {
    if (date.length < 10) return date
    return if (includeYear) {
        "${date.substring(2, 4)}/${date.substring(5, 7)}/${date.substring(8, 10)}"
    } else {
        "${date.substring(5, 7)}/${date.substring(8, 10)}"
    }
}

private fun formatPortfolioPointAxisLabel(point: PortfolioValuePoint, spansYears: Boolean): String {
    if (point.axisLabel.isNotBlank()) return point.axisLabel
    return formatPortfolioAxisDate(point.date, spansYears)
}

@Composable
private fun PortfolioMiniValueChart(
    historyState: PortfolioValueHistoryState,
    isTwMarket: Boolean,
    onSelectRange: (PortfolioChartRange) -> Unit
) {
    val points = historyState.points
    val selectedRange = historyState.selectedRange
    var selectedIndex by remember(historyState.market, selectedRange, points.size) {
        mutableStateOf<Int?>(null)
    }
    var chartWidthPx by remember { mutableStateOf(0f) }

    val activeIdx = if (points.isEmpty()) -1 else {
        (selectedIndex ?: points.lastIndex).coerceIn(0, points.lastIndex)
    }
    val activePoint = points.getOrNull(activeIdx)
    val latest = points.lastOrNull()
    val isLockedHistorical = selectedIndex != null && activeIdx != points.lastIndex

    val lineColor = if (latest != null && abs(latest.cumulativePnl) >= 1e-6) {
        portfolioPnlColor(latest.cumulativePnl, isTwMarket)
    } else {
        PortfolioNeutralLineColor
    }
    val activePnlColor = if (activePoint != null) {
        portfolioPnlColor(activePoint.cumulativePnl, isTwMarket)
    } else {
        Color.Gray
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val latestPointsState = rememberUpdatedState(points)

    fun pickIndexForX(xPx: Float) {
        val pts = latestPointsState.value
        if (pts.isEmpty() || chartWidthPx <= 0f) return
        if (pts.size == 1) {
            selectedIndex = 0
            return
        }
        val frac = (xPx / chartWidthPx).coerceIn(0f, 1f)
        selectedIndex = (frac * (pts.size - 1)).roundToInt().coerceIn(0, pts.lastIndex)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            // Consume taps inside the chart container so inspecting the chart doesn't navigate away
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Title + Legend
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
                    text = "總價值走勢",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "點選／拖曳查價",
                    fontSize = 9.sp,
                    color = Color.Gray
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(2.dp)
                            .background(lineColor, RoundedCornerShape(1.dp))
                    )
                    Text("總值", fontSize = 9.sp, color = Color.Gray)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(1.5.dp)
                            .background(PortfolioCostLineColor.copy(alpha = 0.8f), RoundedCornerShape(1.dp))
                    )
                    Text("成本", fontSize = 9.sp, color = Color.Gray)
                }
            }
        }

        // Timeframe selector pills: 當天 / 當周 / 當月 / 半年 / 一年 / 全部
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PortfolioChartRange.entries.forEach { range ->
                val isSelected = range == selectedRange
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            selectedIndex = null
                            onSelectRange(range)
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = range.label,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Interactive readout showing selected time & value
        if (activePoint != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = activePoint.displayTime,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isLockedHistorical) {
                        Surface(
                            shape = RoundedCornerShape(5.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.clickable { selectedIndex = null }
                        ) {
                            Text(
                                text = "最新",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = formatPortfolioCurrency(activePoint.marketValue, isTwMarket),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = formatPortfolioCurrency(activePoint.cumulativePnl, isTwMarket, signed = true),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = activePnlColor
                    )
                }
            }
        }

        if (historyState.isLoading && points.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (selectedRange.isIntraday) "載入${selectedRange.label}分時總價值…" else "載入${selectedRange.label}總價值曲線…",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
        } else if (points.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = historyState.errorMessage ?: "暫無${selectedRange.label}總價值資料",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .onSizeChanged { sz ->
                        if (sz.width > 0) chartWidthPx = sz.width.toFloat()
                    }
                    .pointerInput(historyState.market, selectedRange) {
                        detectTapGestures { offset ->
                            pickIndexForX(offset.x)
                        }
                    }
                    .pointerInput(historyState.market, selectedRange) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset -> pickIndexForX(offset.x) },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                pickIndexForX(change.position.x)
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                if (w <= 1f || h <= 1f) return@Canvas

                var rawMin = Double.POSITIVE_INFINITY
                var rawMax = Double.NEGATIVE_INFINITY
                for (pt in points) {
                    rawMin = min(rawMin, min(pt.marketValue, pt.investedCost))
                    rawMax = max(rawMax, max(pt.marketValue, pt.investedCost))
                }
                val pad = if (rawMax - rawMin < 1e-6) max(abs(rawMax) * 0.05, 1.0) else (rawMax - rawMin) * 0.12
                val minY = rawMin - pad
                val maxY = rawMax + pad
                val spanY = (maxY - minY).coerceAtLeast(1e-6)

                val padTop = 6.dp.toPx()
                val padBottom = 6.dp.toPx()
                val plotH = (h - padTop - padBottom).coerceAtLeast(1f)

                fun yFor(v: Double): Float {
                    val frac = ((v - minY) / spanY).toFloat().coerceIn(0f, 1f)
                    return padTop + (1f - frac) * plotH
                }

                // Subtle middle grid line
                val midY = padTop + plotH * 0.5f
                drawLine(
                    color = gridColor,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                )

                if (points.size == 1) {
                    val pt = points.first()
                    val vy = yFor(pt.marketValue)
                    val cy = yFor(pt.investedCost)
                    val cx = w * 0.5f
                    drawLine(
                        color = PortfolioCostLineColor.copy(alpha = 0.8f),
                        start = Offset(0f, cy),
                        end = Offset(w, cy),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    )
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, vy),
                        end = Offset(w, vy),
                        strokeWidth = 1.8.dp.toPx()
                    )
                    drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(cx, vy))
                    drawCircle(color = lineColor, radius = 2.8.dp.toPx(), center = Offset(cx, vy))
                } else {
                    val stepX = w / (points.size - 1).coerceAtLeast(1)
                    val costPath = Path()
                    val valuePath = Path()
                    val fillPath = Path()

                    points.forEachIndexed { idx, pt ->
                        val x = idx * stepX
                        val vy = yFor(pt.marketValue)
                        val cy = yFor(pt.investedCost)
                        if (idx == 0) {
                            valuePath.moveTo(x, vy)
                            costPath.moveTo(x, cy)
                            fillPath.moveTo(x, padTop + plotH)
                            fillPath.lineTo(x, vy)
                        } else {
                            valuePath.lineTo(x, vy)
                            costPath.lineTo(x, cy)
                            fillPath.lineTo(x, vy)
                        }
                    }
                    fillPath.lineTo((points.size - 1) * stepX, padTop + plotH)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.2f), Color.Transparent),
                            startY = padTop,
                            endY = padTop + plotH
                        )
                    )
                    drawPath(
                        path = costPath,
                        color = PortfolioCostLineColor.copy(alpha = 0.8f),
                        style = Stroke(
                            width = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                        )
                    )
                    drawPath(
                        path = valuePath,
                        color = lineColor,
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )

                    if (activeIdx in points.indices) {
                        val ax = activeIdx * stepX
                        val pt = points[activeIdx]
                        val avy = yFor(pt.marketValue)
                        val acy = yFor(pt.investedCost)
                        drawLine(
                            color = crosshairColor,
                            start = Offset(ax, padTop),
                            end = Offset(ax, padTop + plotH),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                        )
                        drawCircle(color = Color.White, radius = 3.2.dp.toPx(), center = Offset(ax, acy))
                        drawCircle(color = PortfolioCostLineColor, radius = 2.dp.toPx(), center = Offset(ax, acy))
                        drawCircle(color = Color.White, radius = 4.2.dp.toPx(), center = Offset(ax, avy))
                        drawCircle(color = lineColor, radius = 2.8.dp.toPx(), center = Offset(ax, avy))
                    }
                }
            }

            // Compact X-axis labels
            val spansYears = points.first().date.take(4) != points.last().date.take(4)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatPortfolioPointAxisLabel(points.first(), spansYears),
                    fontSize = 9.sp,
                    color = Color.Gray
                )
                if (points.size >= 3) {
                    Text(
                        text = formatPortfolioPointAxisLabel(points[points.size / 2], spansYears),
                        fontSize = 9.sp,
                        color = Color.Gray
                    )
                }
                if (points.size >= 2) {
                    Text(
                        text = formatPortfolioPointAxisLabel(points.last(), spansYears),
                        fontSize = 9.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }
}

@Composable
internal fun PortfolioValueChartCard(
    historyState: PortfolioValueHistoryState,
    isTwMarket: Boolean,
    costMethod: PortfolioCostMethod,
    onSelectRange: (PortfolioChartRange) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(true) }
    val selectedRange = historyState.selectedRange
    val filteredPoints = historyState.points
    var selectedIndex by remember(historyState.market, selectedRange, filteredPoints.size) {
        mutableStateOf<Int?>(null)
    }
    var chartWidthPx by remember { mutableStateOf(0f) }

    val activeIdx = if (filteredPoints.isEmpty()) -1 else {
        (selectedIndex ?: filteredPoints.lastIndex).coerceIn(0, filteredPoints.lastIndex)
    }
    val activePoint = filteredPoints.getOrNull(activeIdx)
    val firstPoint = filteredPoints.firstOrNull()
    val latestPoint = filteredPoints.lastOrNull()
    val isLockedHistorical = selectedIndex != null && activeIdx != filteredPoints.lastIndex

    val lineColor = if (latestPoint != null && abs(latestPoint.cumulativePnl) >= 1e-6) {
        portfolioPnlColor(latestPoint.cumulativePnl, isTwMarket)
    } else {
        PortfolioNeutralLineColor
    }
    val activePnlColor = if (activePoint != null) {
        portfolioPnlColor(activePoint.cumulativePnl, isTwMarket)
    } else {
        Color.Gray
    }
    val isNetCost = costMethod == PortfolioCostMethod.NET_BREAKEVEN
    val costLabel = if (isNetCost) "淨投入成本" else "投入成本"

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "持股總價值走勢",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = when {
                                historyState.isLoading -> "載入中…"
                                filteredPoints.isEmpty() -> "無資料"
                                selectedRange.isIntraday -> "${filteredPoints.size} 筆"
                                else -> "${filteredPoints.size} 日"
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (!isExpanded && latestPoint != null) {
                        Text(
                            text = formatPortfolioCurrency(latestPoint.marketValue, isTwMarket),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lineColor
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "重新載入走勢",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "收折" else "展開",
                        tint = Color.Gray,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Range selector chips: 當天 / 當周 / 當月 / 半年 / 一年 / 全部
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PortfolioChartRange.entries.forEach { range ->
                            val isSelected = range == selectedRange
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        selectedIndex = null
                                        onSelectRange(range)
                                    }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 5.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = range.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (historyState.isLoading && filteredPoints.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(26.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Text(
                                    text = if (selectedRange.isIntraday) {
                                        "正在載入${selectedRange.label}分時股價並重建總價值…"
                                    } else {
                                        "正在載入歷史股價並重建每日總價值…"
                                    },
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    } else if (filteredPoints.isEmpty() || activePoint == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = historyState.errorMessage ?: "尚無可繪製的持股價值資料",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        }
                    } else {
                        // Selected / Latest readout header
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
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
                                        text = activePoint.displayTime,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (isLockedHistorical) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.clickable { selectedIndex = null }
                                        ) {
                                            Text(
                                                text = "回到最新",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = "最新",
                                            fontSize = 10.sp,
                                            color = Color.Gray
                                        )
                                    }
                                }

                                if (firstPoint != null && filteredPoints.size >= 2) {
                                    val deltaVal = activePoint.marketValue - firstPoint.marketValue
                                    val deltaPct = if (firstPoint.marketValue > PORTFOLIO_EPSILON) {
                                        (deltaVal / firstPoint.marketValue) * 100.0
                                    } else null
                                    val deltaColor = portfolioPnlColor(deltaVal, isTwMarket)
                                    Text(
                                        text = buildString {
                                            append("區間 ")
                                            append(formatPortfolioCurrency(deltaVal, isTwMarket, signed = true))
                                            if (deltaPct != null) {
                                                append(" (${formatPortfolioSignedPercent(deltaPct)})")
                                            }
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = deltaColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("持股總價值", fontSize = 10.sp, color = Color.Gray)
                                    Text(
                                        text = formatPortfolioCurrency(activePoint.marketValue, isTwMarket),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(costLabel, fontSize = 10.sp, color = Color.Gray)
                                    Text(
                                        text = formatPortfolioCurrency(activePoint.investedCost, isTwMarket),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PortfolioCostLineColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text("累積損益", fontSize = 10.sp, color = Color.Gray)
                                    Text(
                                        text = formatPortfolioCurrency(activePoint.cumulativePnl, isTwMarket, signed = true),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = activePnlColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatPortfolioSignedPercent(activePoint.returnPct),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = activePnlColor
                                    )
                                }
                            }
                        }

                        // Legend row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(14.dp)
                                            .height(2.5.dp)
                                            .background(lineColor, RoundedCornerShape(2.dp))
                                    )
                                    Text("持股總價值", fontSize = 10.sp, color = Color.Gray)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(14.dp)
                                            .height(2.dp)
                                            .background(PortfolioCostLineColor, RoundedCornerShape(2.dp))
                                    )
                                    Text("$costLabel（虛線）", fontSize = 10.sp, color = Color.Gray)
                                }
                            }
                            if (filteredPoints.size >= 2) {
                                Text(
                                    text = "點選／拖曳查看",
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                            }
                        }

                        // Compute Y bounds for labels & canvas
                        val yBounds = remember(filteredPoints) {
                            var rawMin = Double.POSITIVE_INFINITY
                            var rawMax = Double.NEGATIVE_INFINITY
                            for (pt in filteredPoints) {
                                rawMin = min(rawMin, min(pt.marketValue, pt.investedCost))
                                rawMax = max(rawMax, max(pt.marketValue, pt.investedCost))
                            }
                            val pad = if (rawMax - rawMin < 1e-6) {
                                max(abs(rawMax) * 0.08, 100.0)
                            } else {
                                (rawMax - rawMin) * 0.12
                            }
                            (rawMin - pad) to (rawMax + pad)
                        }
                        val minY = yBounds.first
                        val maxY = yBounds.second
                        val midY = (minY + maxY) * 0.5
                        val spanY = (maxY - minY).coerceAtLeast(1e-6)

                        val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        val latestPointsState = rememberUpdatedState(filteredPoints)

                        fun pickIndexForX(xPx: Float) {
                            val pts = latestPointsState.value
                            if (pts.isEmpty() || chartWidthPx <= 0f) return
                            if (pts.size == 1) {
                                selectedIndex = 0
                                return
                            }
                            val frac = (xPx / chartWidthPx).coerceIn(0f, 1f)
                            selectedIndex = (frac * (pts.size - 1)).roundToInt().coerceIn(0, pts.lastIndex)
                        }

                        // Interactive Canvas with overlaid Y-axis labels
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(185.dp)
                                .onSizeChanged { sz ->
                                    if (sz.width > 0) chartWidthPx = sz.width.toFloat()
                                }
                                .pointerInput(historyState.market, selectedRange) {
                                    detectTapGestures { offset ->
                                        pickIndexForX(offset.x)
                                    }
                                }
                                .pointerInput(historyState.market, selectedRange) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { offset -> pickIndexForX(offset.x) },
                                        onHorizontalDrag = { change, _ ->
                                            change.consume()
                                            pickIndexForX(change.position.x)
                                        }
                                    )
                                }
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                if (w <= 1f || h <= 1f) return@Canvas

                                val padTop = 10.dp.toPx()
                                val padBottom = 10.dp.toPx()
                                val plotH = (h - padTop - padBottom).coerceAtLeast(1f)

                                fun yFor(v: Double): Float {
                                    val frac = ((v - minY) / spanY).toFloat().coerceIn(0f, 1f)
                                    return padTop + (1f - frac) * plotH
                                }

                                // 3 horizontal grid lines (top / mid / bottom)
                                listOf(0f, 0.5f, 1f).forEach { frac ->
                                    val gy = padTop + frac * plotH
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(0f, gy),
                                        end = Offset(w, gy),
                                        strokeWidth = 1f,
                                        pathEffect = if (frac == 0.5f) {
                                            PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                        } else null
                                    )
                                }

                                if (filteredPoints.size == 1) {
                                    val pt = filteredPoints.first()
                                    val vy = yFor(pt.marketValue)
                                    val cy = yFor(pt.investedCost)
                                    val cx = w * 0.5f
                                    drawLine(
                                        color = PortfolioCostLineColor.copy(alpha = 0.8f),
                                        start = Offset(0f, cy),
                                        end = Offset(w, cy),
                                        strokeWidth = 1.6.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                    )
                                    drawLine(
                                        color = lineColor,
                                        start = Offset(0f, vy),
                                        end = Offset(w, vy),
                                        strokeWidth = 2.2.dp.toPx()
                                    )
                                    drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = Offset(cx, vy))
                                    drawCircle(color = lineColor, radius = 4.dp.toPx(), center = Offset(cx, vy))
                                    drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(cx, cy))
                                    drawCircle(color = PortfolioCostLineColor, radius = 2.8.dp.toPx(), center = Offset(cx, cy))
                                } else {
                                    val stepX = w / (filteredPoints.size - 1).coerceAtLeast(1)
                                    val costPath = Path()
                                    val valuePath = Path()
                                    val fillPath = Path()

                                    filteredPoints.forEachIndexed { idx, pt ->
                                        val x = idx * stepX
                                        val vy = yFor(pt.marketValue)
                                        val cy = yFor(pt.investedCost)
                                        if (idx == 0) {
                                            valuePath.moveTo(x, vy)
                                            costPath.moveTo(x, cy)
                                            fillPath.moveTo(x, padTop + plotH)
                                            fillPath.lineTo(x, vy)
                                        } else {
                                            valuePath.lineTo(x, vy)
                                            costPath.lineTo(x, cy)
                                            fillPath.lineTo(x, vy)
                                        }
                                    }
                                    fillPath.lineTo((filteredPoints.size - 1) * stepX, padTop + plotH)
                                    fillPath.close()

                                    drawPath(
                                        path = fillPath,
                                        brush = Brush.verticalGradient(
                                            colors = listOf(lineColor.copy(alpha = 0.22f), Color.Transparent),
                                            startY = padTop,
                                            endY = padTop + plotH
                                        )
                                    )
                                    drawPath(
                                        path = costPath,
                                        color = PortfolioCostLineColor.copy(alpha = 0.85f),
                                        style = Stroke(
                                            width = 1.6.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                        )
                                    )
                                    drawPath(
                                        path = valuePath,
                                        color = lineColor,
                                        style = Stroke(
                                            width = 2.2.dp.toPx(),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )

                                    // Crosshair & active dots
                                    if (activeIdx in filteredPoints.indices) {
                                        val ax = activeIdx * stepX
                                        val pt = filteredPoints[activeIdx]
                                        val avy = yFor(pt.marketValue)
                                        val acy = yFor(pt.investedCost)

                                        drawLine(
                                            color = crosshairColor,
                                            start = Offset(ax, padTop),
                                            end = Offset(ax, padTop + plotH),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                        )
                                        drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(ax, acy))
                                        drawCircle(color = PortfolioCostLineColor, radius = 2.6.dp.toPx(), center = Offset(ax, acy))
                                        drawCircle(color = Color.White, radius = 5.5.dp.toPx(), center = Offset(ax, avy))
                                        drawCircle(color = lineColor, radius = 3.8.dp.toPx(), center = Offset(ax, avy))
                                    }
                                }
                            }

                            // Y-axis compact currency labels
                            Column(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .padding(vertical = 2.dp, horizontal = 2.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                listOf(maxY, midY, minY).forEach { yVal ->
                                    Text(
                                        text = formatPortfolioCompactCurrency(yVal, isTwMarket),
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .background(
                                                MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                                RoundedCornerShape(3.dp)
                                            )
                                            .padding(horizontal = 3.dp)
                                    )
                                }
                            }
                        }

                        // X-axis time/date labels
                        val spansYears = filteredPoints.first().date.take(4) != filteredPoints.last().date.take(4)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatPortfolioPointAxisLabel(filteredPoints.first(), spansYears),
                                fontSize = 10.sp,
                                color = Color.Gray
                            )
                            if (filteredPoints.size >= 3) {
                                val midPt = filteredPoints[filteredPoints.size / 2]
                                Text(
                                    text = formatPortfolioPointAxisLabel(midPt, spansYears),
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                            }
                            if (filteredPoints.size >= 2) {
                                Text(
                                    text = formatPortfolioPointAxisLabel(filteredPoints.last(), spansYears),
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                            }
                        }

                        if (filteredPoints.size == 1) {
                            Text(
                                text = if (selectedRange.isIntraday) {
                                    "尚無足夠分時筆數，可切換其他時長檢視歷史走勢"
                                } else {
                                    "累積 2 個交易日以上即可繪製連續總價值走勢曲線"
                                },
                                fontSize = 10.sp,
                                color = Color.Gray
                            )
                        }
                        if (historyState.errorMessage != null) {
                            Text(
                                text = historyState.errorMessage,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PortfolioMetricCell(
    label: String,
    primaryValue: String,
    secondaryValue: String,
    valueColor: Color,
    secondaryColor: Color = Color.Gray,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            color = Color.Gray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = primaryValue,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = secondaryValue,
            fontSize = 10.sp,
            color = secondaryColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun StockItemHoldingStrip(
    position: StockPositionSummary,
    isTwMarket: Boolean
) {
    val cumColor = portfolioPnlColor(position.cumulativePnl, isTwMarket)
    val dayColor = portfolioPnlColor(position.dailyPnl, isTwMarket)
    val realizedColor = portfolioPnlColor(position.realizedPnl, isTwMarket)
    val hasRealized = abs(position.realizedPnl) >= (if (isTwMarket) 0.5 else 0.005)
    val costText = if (position.averageCost <= PORTFOLIO_EPSILON) {
        "零成本 (${formatPortfolioCostPrice(position.averageCost, isTwMarket)})"
    } else {
        formatPortfolioCostPrice(position.averageCost, isTwMarket)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "持股 ${formatPortfolioShares(position.holdingShares)} 股｜均價 $costText",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "現值 ${formatPortfolioCurrency(position.marketValue, isTwMarket)}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "累積 ${formatPortfolioCurrency(position.cumulativePnl, isTwMarket, signed = true)} (${formatPortfolioSignedPercent(position.cumulativeReturnPct)})",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = cumColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "今日 ${formatPortfolioCurrency(position.dailyPnl, isTwMarket, signed = true)}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = dayColor,
                maxLines = 1
            )
        }
        if (hasRealized) {
            Text(
                text = "已實現 ${formatPortfolioCurrency(position.realizedPnl, isTwMarket, signed = true)}",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = realizedColor,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun DetailTradingHoldingCard(
    symbol: String,
    position: StockPositionSummary?,
    isTwMarket: Boolean,
    costMethod: PortfolioCostMethod = PortfolioCostMethod.NET_BREAKEVEN,
    onSelectCostMethod: ((PortfolioCostMethod) -> Unit)? = null,
    isExpanded: Boolean = true,
    onToggleExpanded: () -> Unit = {},
    onAddTrade: (TradeType) -> Unit,
    onOpenPortfolio: () -> Unit
) {
    val hasRecord = position != null && (position.isOpen || abs(position.realizedPnl) >= 1e-6)
    val cumColor = if (hasRecord) portfolioPnlColor(position.cumulativePnl, isTwMarket) else Color.Gray
    val dayColor = if (hasRecord) portfolioPnlColor(position.dailyPnl, isTwMarket) else Color.Gray
    val unrealColor = if (hasRecord) portfolioPnlColor(position.unrealizedPnl, isTwMarket) else Color.Gray
    val realizedColor = if (hasRecord) portfolioPnlColor(position.realizedPnl, isTwMarket) else Color.Gray
    val hasRealized = hasRecord && abs(position.realizedPnl) >= (if (isTwMarket) 0.5 else 0.005)
    val isNetCost = costMethod == PortfolioCostMethod.NET_BREAKEVEN

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            // Collapsible header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "我的持股",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (hasRecord) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = when {
                                !hasRecord -> "無紀錄"
                                position.isOpen -> "${formatPortfolioShares(position.holdingShares)} 股"
                                else -> "已清倉"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasRecord) MaterialTheme.colorScheme.onSecondaryContainer else Color.Gray,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!isExpanded && hasRecord) {
                        Text(
                            text = "${formatPortfolioCurrency(position.cumulativePnl, isTwMarket, signed = true)} (${formatPortfolioSignedPercent(position.cumulativeReturnPct)})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = cumColor,
                            maxLines = 1
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "收折" else "展開",
                        tint = Color.Gray,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                if (!hasRecord) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "尚無 $symbol 持股紀錄",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                        FilledTonalButton(
                            onClick = { onAddTrade(TradeType.BUY) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("+ 記錄買進", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (onSelectCostMethod != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                                    modifier = Modifier.clickable {
                                        val next = if (costMethod == PortfolioCostMethod.NET_BREAKEVEN) {
                                            PortfolioCostMethod.WEIGHTED_AVERAGE
                                        } else {
                                            PortfolioCostMethod.NET_BREAKEVEN
                                        }
                                        onSelectCostMethod(next)
                                    }
                                ) {
                                    Text(
                                        text = "${costMethod.shortLabel} ⇄",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.clickable { onAddTrade(TradeType.BUY) }
                                ) {
                                    Text(
                                        text = "+ 買進",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                                if (position.isOpen) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                                        modifier = Modifier.clickable { onAddTrade(TradeType.SELL) }
                                    ) {
                                        Text(
                                            text = "- 賣出",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable { onOpenPortfolio() }
                                ) {
                                    Text(
                                        text = "總覽",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        val hasAltCostDiff = position.isOpen &&
                            abs(position.breakevenAverageCost - position.bookAverageCost) >= 0.005
                        val avgPrimary = when {
                            !position.isOpen -> "--"
                            position.averageCost <= PORTFOLIO_EPSILON -> "零成本 (${formatPortfolioCostPrice(position.averageCost, isTwMarket)})"
                            else -> formatPortfolioCostPrice(position.averageCost, isTwMarket)
                        }
                        val avgSecondary = buildString {
                            append(if (isNetCost) "淨投入 " else "成本 ")
                            append(formatPortfolioCurrency(position.investedCost, isTwMarket))
                            if (hasAltCostDiff) {
                                if (isNetCost) {
                                    append("｜帳面 ${formatPortfolioCostPrice(position.bookAverageCost, isTwMarket)}")
                                } else {
                                    append("｜回本 ${formatPortfolioCostPrice(position.breakevenAverageCost, isTwMarket)}")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PortfolioMetricCell(
                                label = if (isNetCost) "淨投入均價 / 成本" else "加權均價 / 成本",
                                primaryValue = avgPrimary,
                                secondaryValue = avgSecondary,
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            PortfolioMetricCell(
                                label = "目前個股總價值",
                                primaryValue = formatPortfolioCurrency(position.marketValue, isTwMarket),
                                secondaryValue = if (position.isOpen) "佔總資產 ${formatWithCommas(position.weightPct, 1)}%" else "已全數出清",
                                valueColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PortfolioMetricCell(
                                label = "累積總損益（含已實現）",
                                primaryValue = formatPortfolioCurrency(position.cumulativePnl, isTwMarket, signed = true),
                                secondaryValue = "總報酬 ${formatPortfolioSignedPercent(position.cumulativeReturnPct)}",
                                valueColor = cumColor,
                                secondaryColor = cumColor,
                                modifier = Modifier.weight(1f)
                            )
                            PortfolioMetricCell(
                                label = "當日獲利／虧損",
                                primaryValue = formatPortfolioCurrency(position.dailyPnl, isTwMarket, signed = true),
                                secondaryValue = formatPortfolioSignedPercent(position.dailyReturnPct),
                                valueColor = dayColor,
                                secondaryColor = dayColor,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PortfolioMetricCell(
                                label = if (isNetCost) "持倉損益（淨投入）" else "持倉未實現損益",
                                primaryValue = if (position.isOpen) {
                                    formatPortfolioCurrency(position.unrealizedPnl, isTwMarket, signed = true)
                                } else "--",
                                secondaryValue = if (position.isOpen) {
                                    formatPortfolioSignedPercent(position.unrealizedReturnPct)
                                } else "已清倉",
                                valueColor = if (position.isOpen) unrealColor else Color.Gray,
                                secondaryColor = if (position.isOpen) unrealColor else Color.Gray,
                                modifier = Modifier.weight(1f)
                            )
                            PortfolioMetricCell(
                                label = "已實現損益",
                                primaryValue = if (hasRealized) {
                                    formatPortfolioCurrency(position.realizedPnl, isTwMarket, signed = true)
                                } else formatPortfolioCurrency(0.0, isTwMarket),
                                secondaryValue = when {
                                    !hasRealized -> "尚無賣出紀錄"
                                    isNetCost && position.isOpen -> "已攤入目前均價"
                                    else -> "賣出累計結算"
                                },
                                valueColor = if (hasRealized) realizedColor else Color.Gray,
                                secondaryColor = Color.Gray,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StockPortfolioScreen(
    market: String,
    summary: PortfolioSummary,
    transactions: List<TradeTransaction>,
    watchlistSymbols: List<String>,
    quotes: Map<String, StockQuote?>,
    isRefreshing: Boolean,
    costMethod: PortfolioCostMethod = PortfolioCostMethod.NET_BREAKEVEN,
    onSelectCostMethod: (PortfolioCostMethod) -> Unit = {},
    valueHistory: PortfolioValueHistoryState = PortfolioValueHistoryState(),
    onSelectChartRange: (PortfolioChartRange) -> Unit = {},
    onRefreshValueHistory: () -> Unit = {},
    getDisplayName: (String) -> String,
    onRefresh: () -> Unit,
    onOpenStockDetail: (String) -> Unit,
    onAddTrade: (symbol: String, type: TradeType, date: String, price: Double, shares: Double, fee: Double, note: String) -> Boolean,
    onUpdateTrade: (TradeTransaction) -> Boolean,
    onDeleteTrade: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTwMarket = market == "TW"
    var selectedTab by remember { mutableStateOf(PortfolioTab.HOLDINGS) }
    var filterSymbol by remember { mutableStateOf<String?>(null) }

    var showTradeDialog by remember { mutableStateOf(false) }
    var dialogInitialSymbol by remember { mutableStateOf("") }
    var dialogInitialType by remember { mutableStateOf(TradeType.BUY) }
    var editingTransaction by remember { mutableStateOf<TradeTransaction?>(null) }
    var pendingDeleteTx by remember { mutableStateOf<TradeTransaction?>(null) }

    val marketTransactions = remember(transactions, market) {
        transactions
            .filter { it.market.equals(market, ignoreCase = true) }
            .sortedWith(
                compareByDescending<TradeTransaction> { it.date }
                    .thenByDescending { it.createdAtEpochSec }
                    .thenByDescending { it.id }
            )
    }

    val txSymbols = remember(marketTransactions) {
        marketTransactions.map { normalizePortfolioSymbol(it.symbol, market) }.distinct()
    }

    val filteredTransactions = remember(marketTransactions, filterSymbol) {
        if (filterSymbol == null) marketTransactions
        else marketTransactions.filter { normalizePortfolioSymbol(it.symbol, market) == filterSymbol }
    }

    PlatformBackHandler(enabled = true, onBack = onBack)

    if (showTradeDialog) {
        val prefillSymbol = editingTransaction?.symbol ?: dialogInitialSymbol
        val prefillHolding = summary.positionsBySymbol[normalizePortfolioSymbol(prefillSymbol, market)]?.holdingShares ?: 0.0
        TradeTransactionDialog(
            market = market,
            editingTransaction = editingTransaction,
            initialSymbol = dialogInitialSymbol,
            initialType = dialogInitialType,
            suggestedSymbols = (watchlistSymbols + txSymbols).distinct(),
            quotes = quotes,
            positionsBySymbol = summary.positionsBySymbol,
            getDisplayName = getDisplayName,
            initialHoldingShares = prefillHolding,
            onDismiss = {
                showTradeDialog = false
                editingTransaction = null
            },
            onConfirm = { symbol, type, date, price, shares, fee, note ->
                val ok = if (editingTransaction != null) {
                    onUpdateTrade(
                        editingTransaction!!.copy(
                            symbol = symbol,
                            type = type,
                            date = date,
                            price = price,
                            shares = shares,
                            fee = fee,
                            note = note
                        )
                    )
                } else {
                    onAddTrade(symbol, type, date, price, shares, fee, note)
                }
                if (ok) {
                    showTradeDialog = false
                    editingTransaction = null
                }
            }
        )
    }

    val deleteTarget = pendingDeleteTx
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteTx = null },
            title = { Text("刪除交易紀錄", fontWeight = FontWeight.Bold) },
            text = {
                val typeLabel = if (deleteTarget.type == TradeType.BUY) "買進" else "賣出"
                Text("確定要刪除 ${deleteTarget.date} $typeLabel ${deleteTarget.symbol} ${formatPortfolioShares(deleteTarget.shares)} 股（單價 ${formatPortfolioUnitPrice(deleteTarget.price, isTwMarket)}）嗎？")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTrade(deleteTarget.id)
                        pendingDeleteTx = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("刪除")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTx = null }) {
                    Text("取消")
                }
            }
        )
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
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isTwMarket) "台股持股與資產" else "美股持股與資產",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "持有 ${summary.openPositions.size} 檔｜共 ${marketTransactions.size} 筆交易紀錄",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }
                Button(
                    onClick = {
                        editingTransaction = null
                        dialogInitialSymbol = watchlistSymbols.firstOrNull().orEmpty()
                        dialogInitialType = TradeType.BUY
                        showTradeDialog = true
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("記一筆", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Tabs
            val tabs = PortfolioTab.entries
            PrimaryTabRow(
                selectedTabIndex = tabs.indexOf(selectedTab),
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = {
                            val badge = if (tab == PortfolioTab.HOLDINGS) {
                                "${tab.title} (${summary.openPositions.size})"
                            } else {
                                "${tab.title} (${marketTransactions.size})"
                            }
                            Text(
                                text = badge,
                                fontSize = 13.sp,
                                fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (selectedTab) {
                    PortfolioTab.HOLDINGS -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "__cost_method_selector__") {
                                CostMethodSelectorCard(
                                    selectedMethod = costMethod,
                                    onSelectMethod = onSelectCostMethod
                                )
                            }

                            item(key = "__portfolio_overview__") {
                                if (summary.hasAnyTransactions) {
                                    PortfolioOverviewCard(
                                        summary = summary,
                                        isTwMarket = isTwMarket
                                    )
                                } else {
                                    EmptyPortfolioCard(
                                        isTwMarket = isTwMarket,
                                        onAddClick = {
                                            editingTransaction = null
                                            dialogInitialSymbol = watchlistSymbols.firstOrNull().orEmpty()
                                            dialogInitialType = TradeType.BUY
                                            showTradeDialog = true
                                        }
                                    )
                                }
                            }

                            if (summary.hasAnyTransactions) {
                                item(key = "__portfolio_value_chart__") {
                                    PortfolioValueChartCard(
                                        historyState = valueHistory,
                                        isTwMarket = isTwMarket,
                                        costMethod = costMethod,
                                        onSelectRange = onSelectChartRange,
                                        onRefresh = onRefreshValueHistory
                                    )
                                }
                            }

                            if (summary.openPositions.isNotEmpty()) {
                                item(key = "__open_header__") {
                                    Text(
                                        text = "目前持有個股（${summary.openPositions.size} 檔）",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Gray,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                                items(summary.openPositions, key = { "open_${it.symbol}" }) { pos ->
                                    HoldingPositionCard(
                                        position = pos,
                                        displayName = getDisplayName(pos.symbol),
                                        companyName = quotes[pos.symbol]?.companyName,
                                        isTwMarket = isTwMarket,
                                        costMethod = costMethod,
                                        onClick = { onOpenStockDetail(pos.symbol) },
                                        onQuickTrade = { type ->
                                            editingTransaction = null
                                            dialogInitialSymbol = pos.symbol
                                            dialogInitialType = type
                                            showTradeDialog = true
                                        }
                                    )
                                }
                            }

                            if (summary.closedPositions.isNotEmpty()) {
                                item(key = "__closed_header__") {
                                    Text(
                                        text = "已清倉標的（歷史已實現損益）",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Gray,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )
                                }
                                items(summary.closedPositions, key = { "closed_${it.symbol}" }) { pos ->
                                    ClosedPositionCard(
                                        position = pos,
                                        displayName = getDisplayName(pos.symbol),
                                        isTwMarket = isTwMarket,
                                        onClick = { onOpenStockDetail(pos.symbol) },
                                        onBuyAgain = {
                                            editingTransaction = null
                                            dialogInitialSymbol = pos.symbol
                                            dialogInitialType = TradeType.BUY
                                            showTradeDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }

                    PortfolioTab.TRANSACTIONS -> {
                        val filteredSellOutcomes = remember(filteredTransactions, summary.sellOutcomesByTxId) {
                            filteredTransactions.mapNotNull { summary.sellOutcomesByTxId[it.id] }
                        }
                        val filteredRealizedPnl = remember(filteredSellOutcomes) {
                            filteredSellOutcomes.sumOf { it.realizedPnl }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (txSymbols.size > 1) {
                                item(key = "__tx_filter_row__") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FilterChip(
                                            selected = filterSymbol == null,
                                            onClick = { filterSymbol = null },
                                            label = { Text("全部 (${marketTransactions.size})", fontSize = 12.sp) }
                                        )
                                        txSymbols.forEach { sym ->
                                            val label = if (isTwMarket) {
                                                val dn = getDisplayName(sym)
                                                if (dn != sym) "$dn ($sym)" else sym
                                            } else {
                                                sym
                                            }
                                            FilterChip(
                                                selected = filterSymbol == sym,
                                                onClick = { filterSymbol = if (filterSymbol == sym) null else sym },
                                                label = { Text(label, fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                            }

                            if (filteredSellOutcomes.isNotEmpty()) {
                                item(key = "__tx_realized_summary__") {
                                    val rColor = portfolioPnlColor(filteredRealizedPnl, isTwMarket)
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = if (filterSymbol == null) "賣出累計已實現損益" else "${getDisplayName(filterSymbol!!)} 已實現損益",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "共 ${filteredSellOutcomes.size} 筆賣出交易（依賣出當下加權均價結算）",
                                                    fontSize = 10.sp,
                                                    color = Color.Gray
                                                )
                                            }
                                            Text(
                                                text = formatPortfolioCurrency(filteredRealizedPnl, isTwMarket, signed = true),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = rColor
                                            )
                                        }
                                    }
                                }
                            }

                            if (filteredTransactions.isEmpty()) {
                                item(key = "__tx_empty__") {
                                    EmptyPortfolioCard(
                                        isTwMarket = isTwMarket,
                                        onAddClick = {
                                            editingTransaction = null
                                            dialogInitialSymbol = watchlistSymbols.firstOrNull().orEmpty()
                                            dialogInitialType = TradeType.BUY
                                            showTradeDialog = true
                                        }
                                    )
                                }
                            } else {
                                items(filteredTransactions, key = { it.id }) { tx ->
                                    TradeTransactionRowCard(
                                        tx = tx,
                                        displayName = getDisplayName(tx.symbol),
                                        isTwMarket = isTwMarket,
                                        sellOutcome = summary.sellOutcomesByTxId[tx.id],
                                        onEdit = {
                                            editingTransaction = tx
                                            dialogInitialSymbol = tx.symbol
                                            dialogInitialType = tx.type
                                            showTradeDialog = true
                                        },
                                        onDelete = { pendingDeleteTx = tx }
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
private fun CostMethodSelectorCard(
    selectedMethod: PortfolioCostMethod,
    onSelectMethod: (PortfolioCostMethod) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "成本計算方式",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PortfolioCostMethod.entries.forEach { method ->
                        val selected = method == selectedMethod
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            modifier = Modifier.clickable { onSelectMethod(method) }
                        ) {
                            Text(
                                text = method.shortLabel,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            Text(
                text = if (selectedMethod == PortfolioCostMethod.NET_BREAKEVEN) {
                    "攤平／回本法：(買進總額 − 賣出回收) ÷ 剩餘股數，反映整體回本價；清倉後重算"
                } else {
                    "移動加權平均：券商帳面均價，部分賣出不變動剩餘均價，已實現損益獨立計算"
                },
                fontSize = 10.sp,
                color = Color.Gray
            )
        }
    }
}

@Composable
private fun EmptyPortfolioCard(
    isTwMarket: Boolean,
    onAddClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "尚無${if (isTwMarket) "台股" else "美股"}交易紀錄",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "新增你的買進或賣出紀錄，系統會自動計算淨投入均價（可切換移動加權平均）、個股現值、已實現／未實現損益與當日獲利／虧損。",
                fontSize = 12.sp,
                color = Color.Gray
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = onAddClick) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("新增第一筆交易")
            }
        }
    }
}

@Composable
private fun HoldingPositionCard(
    position: StockPositionSummary,
    displayName: String,
    companyName: String?,
    isTwMarket: Boolean,
    costMethod: PortfolioCostMethod = PortfolioCostMethod.NET_BREAKEVEN,
    onClick: () -> Unit,
    onQuickTrade: (TradeType) -> Unit
) {
    val cumColor = portfolioPnlColor(position.cumulativePnl, isTwMarket)
    val dayColor = portfolioPnlColor(position.dailyPnl, isTwMarket)
    val unrealColor = portfolioPnlColor(position.unrealizedPnl, isTwMarket)
    val realizedColor = portfolioPnlColor(position.realizedPnl, isTwMarket)
    val hasRealized = abs(position.realizedPnl) >= (if (isTwMarket) 0.5 else 0.005)
    val isNetCost = costMethod == PortfolioCostMethod.NET_BREAKEVEN
    val hasAltCostDiff = abs(position.breakevenAverageCost - position.bookAverageCost) >= 0.005
    val costText = if (position.averageCost <= PORTFOLIO_EPSILON) {
        "零成本 (${formatPortfolioCostPrice(position.averageCost, isTwMarket)})"
    } else {
        formatPortfolioCostPrice(position.averageCost, isTwMarket)
    }

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: Stock name + shares + live price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isTwMarket && displayName != position.symbol) displayName else position.symbol,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "佔比 ${formatWithCommas(position.weightPct, 1)}%",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    val subtitle = if (isTwMarket) {
                        "${position.symbol}｜持有 ${formatPortfolioShares(position.holdingShares)} 股"
                    } else {
                        val comp = companyName?.takeIf { it.isNotBlank() && !it.equals(position.symbol, ignoreCase = true) }
                        if (comp != null) "${comp.take(24)}｜${formatPortfolioShares(position.holdingShares)} 股"
                        else "持有 ${formatPortfolioShares(position.holdingShares)} 股"
                    }
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (position.hasLiveQuote) formatPortfolioUnitPrice(position.currentPrice, isTwMarket) else "報價載入中",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (position.hasLiveQuote) MaterialTheme.colorScheme.onSurface else Color.Gray
                    )
                    Text(
                        text = "${if (isNetCost) "均價" else "帳面均價"} $costText",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (hasAltCostDiff) {
                        Text(
                            text = if (isNetCost) {
                                "帳面均價 ${formatPortfolioCostPrice(position.bookAverageCost, isTwMarket)}"
                            } else {
                                "回本均價 ${formatPortfolioCostPrice(position.breakevenAverageCost, isTwMarket)}"
                            },
                            fontSize = 10.sp,
                            color = Color.Gray
                        )
                    }
                }
            }

            // Metrics grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PortfolioMetricCell(
                    label = "個股總價值",
                    primaryValue = formatPortfolioCurrency(position.marketValue, isTwMarket),
                    secondaryValue = "${if (isNetCost) "淨投入成本" else "帳面成本"} ${formatPortfolioCurrency(position.investedCost, isTwMarket)}",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                PortfolioMetricCell(
                    label = "個股當日獲利／虧損",
                    primaryValue = formatPortfolioCurrency(position.dailyPnl, isTwMarket, signed = true),
                    secondaryValue = formatPortfolioSignedPercent(position.dailyReturnPct),
                    valueColor = dayColor,
                    secondaryColor = dayColor,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PortfolioMetricCell(
                    label = if (isNetCost) "持倉損益（淨投入基準）" else "個股持倉未實現",
                    primaryValue = formatPortfolioCurrency(position.unrealizedPnl, isTwMarket, signed = true),
                    secondaryValue = formatPortfolioSignedPercent(position.unrealizedReturnPct),
                    valueColor = unrealColor,
                    secondaryColor = unrealColor,
                    modifier = Modifier.weight(1f)
                )
                PortfolioMetricCell(
                    label = "已實現損益",
                    primaryValue = if (hasRealized) {
                        formatPortfolioCurrency(position.realizedPnl, isTwMarket, signed = true)
                    } else formatPortfolioCurrency(0.0, isTwMarket),
                    secondaryValue = when {
                        !hasRealized -> "尚無賣出紀錄"
                        isNetCost -> "已攤入目前均價"
                        else -> "賣出累計結算"
                    },
                    valueColor = if (hasRealized) realizedColor else Color.Gray,
                    secondaryColor = Color.Gray,
                    modifier = Modifier.weight(1f)
                )
            }

            if (hasRealized) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "個股累積總損益（含已實現）",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                    Text(
                        text = "${formatPortfolioCurrency(position.cumulativePnl, isTwMarket, signed = true)} (${formatPortfolioSignedPercent(position.cumulativeReturnPct)})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = cumColor
                    )
                }
            }

            // Quick Buy / Sell actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onQuickTrade(TradeType.BUY) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("+ 加碼買進", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { onQuickTrade(TradeType.SELL) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Text("- 記錄賣出", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ClosedPositionCard(
    position: StockPositionSummary,
    displayName: String,
    isTwMarket: Boolean,
    onClick: () -> Unit,
    onBuyAgain: () -> Unit
) {
    val realizedColor = portfolioPnlColor(position.realizedPnl, isTwMarket)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isTwMarket && displayName != position.symbol) "$displayName (${position.symbol})" else position.symbol,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "累積買入 ${formatPortfolioCurrency(position.totalBoughtCost, isTwMarket)}｜賣出 ${formatPortfolioCurrency(position.totalSoldProceeds, isTwMarket)}",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatPortfolioCurrency(position.realizedPnl, isTwMarket, signed = true),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = realizedColor
                )
                Text(
                    text = "已實現 (${formatPortfolioSignedPercent(position.cumulativeReturnPct)})",
                    fontSize = 11.sp,
                    color = realizedColor
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onBuyAgain,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Text("+ 買進", fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun TradeTransactionRowCard(
    tx: TradeTransaction,
    displayName: String,
    isTwMarket: Boolean,
    sellOutcome: SellTransactionOutcome? = null,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isBuy = tx.type == TradeType.BUY
    val badgeBg = if (isBuy) {
        if (isTwMarket) Color(0xFFFFEBEE) else Color(0xFFE8F5E9)
    } else {
        if (isTwMarket) Color(0xFFE8F5E9) else Color(0xFFFFEBEE)
    }
    val badgeFg = if (isBuy) {
        if (isTwMarket) Color(0xFFC62828) else Color(0xFF2E7D32)
    } else {
        if (isTwMarket) Color(0xFF2E7D32) else Color(0xFFC62828)
    }
    val grossAmount = tx.price * tx.shares
    val netAmount = if (isBuy) grossAmount + tx.fee else grossAmount - tx.fee

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = badgeBg
            ) {
                Text(
                    text = if (isBuy) "買進" else "賣出",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (isTwMarket && displayName != tx.symbol) "$displayName (${tx.symbol})" else tx.symbol,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = tx.date,
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                }
                Text(
                    text = "價位 ${formatPortfolioUnitPrice(tx.price, isTwMarket)} × ${formatPortfolioShares(tx.shares)} 股 = ${formatPortfolioCurrency(netAmount, isTwMarket)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isBuy && sellOutcome != null) {
                    val outcomeColor = portfolioPnlColor(sellOutcome.realizedPnl, isTwMarket)
                    Text(
                        text = "已實現 ${formatPortfolioCurrency(sellOutcome.realizedPnl, isTwMarket, signed = true)} (${formatPortfolioSignedPercent(sellOutcome.realizedReturnPct)})｜賣出均價 ${formatPortfolioCostPrice(sellOutcome.avgCostAtSell, isTwMarket)}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = outcomeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (tx.fee > 0.0 || tx.note.isNotBlank()) {
                    val extras = buildList {
                        if (tx.fee > 0.0) add("手續費/稅 ${formatPortfolioCurrency(tx.fee, isTwMarket)}")
                        if (tx.note.isNotBlank()) add(tx.note)
                    }.joinToString("｜")
                    Text(
                        text = extras,
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "編輯",
                    tint = Color.Gray,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "刪除",
                    tint = Color.Gray,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun TradeTransactionDialog(
    market: String,
    editingTransaction: TradeTransaction? = null,
    initialSymbol: String = "",
    initialType: TradeType = TradeType.BUY,
    suggestedSymbols: List<String> = emptyList(),
    quotes: Map<String, StockQuote?> = emptyMap(),
    positionsBySymbol: Map<String, StockPositionSummary> = emptyMap(),
    getDisplayName: (String) -> String = { it },
    initialHoldingShares: Double = 0.0,
    onDismiss: () -> Unit,
    onConfirm: (symbol: String, type: TradeType, date: String, price: Double, shares: Double, fee: Double, note: String) -> Unit
) {
    val isTwMarket = market == "TW"
    var tradeType by remember { mutableStateOf(editingTransaction?.type ?: initialType) }
    var symbolInput by remember { mutableStateOf(editingTransaction?.symbol ?: initialSymbol) }
    var dateInput by remember { mutableStateOf(editingTransaction?.date ?: todayPortfolioDate()) }
    val normalizedSym = normalizePortfolioSymbol(symbolInput, market)
    val livePrice = quotes[normalizedSym]?.currentPrice?.takeIf { it > 0.0 }
    val currentHolding = positionsBySymbol[normalizedSym]?.holdingShares ?: initialHoldingShares

    var priceInput by remember {
        mutableStateOf(
            when {
                editingTransaction != null -> formatWithCommas(editingTransaction.price, 2).replace(",", "")
                livePrice != null -> formatWithCommas(livePrice, 2).replace(",", "")
                else -> ""
            }
        )
    }
    var sharesInput by remember {
        mutableStateOf(
            editingTransaction?.let { formatPortfolioShares(it.shares).replace(",", "") } ?: ""
        )
    }
    var feeInput by remember {
        mutableStateOf(
            editingTransaction?.takeIf { it.fee > 0.0 }?.let { formatWithCommas(it.fee, if (isTwMarket) 0 else 2).replace(",", "") } ?: ""
        )
    }
    var noteInput by remember { mutableStateOf(editingTransaction?.note ?: "") }
    var showSymbolDropdown by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val parsedPrice = priceInput.trim().replace(",", "").toDoubleOrNull()
    val parsedShares = sharesInput.trim().replace(",", "").toDoubleOrNull()
    val parsedFee = feeInput.trim().replace(",", "").toDoubleOrNull() ?: 0.0
    val previewTotal = if (parsedPrice != null && parsedPrice > 0.0 && parsedShares != null && parsedShares > 0.0) {
        val gross = parsedPrice * parsedShares
        if (tradeType == TradeType.BUY) gross + parsedFee.coerceAtLeast(0.0)
        else (gross - parsedFee.coerceAtLeast(0.0)).coerceAtLeast(0.0)
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingTransaction != null) "編輯交易紀錄" else "新增${if (isTwMarket) "台股" else "美股"}交易紀錄",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Buy / Sell toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val buySelected = tradeType == TradeType.BUY
                    val sellSelected = tradeType == TradeType.SELL
                    val buyColor = if (isTwMarket) Color(0xFFD32F2F) else Color(0xFF2E7D32)
                    val sellColor = if (isTwMarket) Color(0xFF2E7D32) else Color(0xFFD32F2F)

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (buySelected) buyColor else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                tradeType = TradeType.BUY
                                errorMsg = null
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "買進 (BUY)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (buySelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (sellSelected) sellColor else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                tradeType = TradeType.SELL
                                errorMsg = null
                            }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "賣出 (SELL)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (sellSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Stock symbol + quick dropdown
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = symbolInput,
                        onValueChange = {
                            symbolInput = it.uppercase()
                            errorMsg = null
                        },
                        label = { Text(if (isTwMarket) "股票代號（如 2330 或 2330.TW）" else "股票代號（如 NVDA）", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        trailingIcon = {
                            if (suggestedSymbols.isNotEmpty()) {
                                IconButton(onClick = { showSymbolDropdown = true }) {
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "選擇標的")
                                }
                            }
                        }
                    )
                    DropdownMenu(
                        expanded = showSymbolDropdown,
                        onDismissRequest = { showSymbolDropdown = false }
                    ) {
                        suggestedSymbols.forEach { sym ->
                            val dn = getDisplayName(sym)
                            val label = if (isTwMarket && dn != sym) "$dn ($sym)" else sym
                            val symPrice = quotes[sym]?.currentPrice?.takeIf { it > 0.0 }
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(label, fontWeight = FontWeight.Medium)
                                        if (symPrice != null) {
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(formatPortfolioUnitPrice(symPrice, isTwMarket), color = Color.Gray, fontSize = 12.sp)
                                        }
                                    }
                                },
                                onClick = {
                                    symbolInput = sym
                                    if (priceInput.isBlank() && symPrice != null) {
                                        priceInput = formatWithCommas(symPrice, 2).replace(",", "")
                                    }
                                    showSymbolDropdown = false
                                    errorMsg = null
                                }
                            )
                        }
                    }
                }

                // Trade Date + quick Today / Yesterday buttons
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = dateInput,
                        onValueChange = {
                            dateInput = it
                            errorMsg = null
                        },
                        label = { Text("交易日期 (YYYY-MM-DD)", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickChipButton("今天") { dateInput = todayPortfolioDate(0) }
                        QuickChipButton("昨天") { dateInput = todayPortfolioDate(-1) }
                    }
                }

                // Price + Live Price shortcut
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = priceInput,
                        onValueChange = {
                            priceInput = it
                            errorMsg = null
                        },
                        label = { Text(if (isTwMarket) "成交單價 (TWD)" else "成交單價 (USD)", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    if (livePrice != null) {
                        QuickChipButton("帶入現價 ${formatPortfolioUnitPrice(livePrice, isTwMarket)}") {
                            priceInput = formatWithCommas(livePrice, 2).replace(",", "")
                        }
                    }
                }

                // Shares + TW lot / Sell-all shortcuts
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = sharesInput,
                        onValueChange = {
                            sharesInput = it
                            errorMsg = null
                        },
                        label = { Text("成交股數（支援零股／小數股）", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isTwMarket) {
                            QuickChipButton("1張 (1000股)") { sharesInput = "1000" }
                            QuickChipButton("+1張") {
                                val cur = sharesInput.trim().replace(",", "").toDoubleOrNull() ?: 0.0
                                sharesInput = formatPortfolioShares(cur + 1000.0).replace(",", "")
                            }
                        }
                        if (tradeType == TradeType.SELL && currentHolding > PORTFOLIO_EPSILON) {
                            QuickChipButton("全部賣出 (${formatPortfolioShares(currentHolding)} 股)") {
                                sharesInput = formatPortfolioShares(currentHolding).replace(",", "")
                            }
                        }
                    }
                    if (tradeType == TradeType.SELL) {
                        Text(
                            text = "目前持有：${formatPortfolioShares(currentHolding)} 股",
                            fontSize = 11.sp,
                            color = if (currentHolding > PORTFOLIO_EPSILON) Color.Gray else MaterialTheme.colorScheme.error
                        )
                    }
                }

                // Optional Fee & Note
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = feeInput,
                        onValueChange = { feeInput = it },
                        label = { Text("手續費/稅 (選填)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("備註 (選填)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (previewTotal != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (tradeType == TradeType.BUY) "預估買進總成本" else "預估賣出淨入帳",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                            Text(
                                text = formatPortfolioCurrency(previewTotal, isTwMarket),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                val err = errorMsg
                if (err != null) {
                    Text(
                        text = err,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sym = normalizePortfolioSymbol(symbolInput, market)
                    val date = dateInput.trim()
                    val price = priceInput.trim().replace(",", "").toDoubleOrNull()
                    val shares = sharesInput.trim().replace(",", "").toDoubleOrNull()
                    val fee = feeInput.trim().replace(",", "").toDoubleOrNull() ?: 0.0

                    when {
                        sym.isBlank() -> errorMsg = "請輸入股票代號"
                        !isValidTradeDate(date) -> errorMsg = "日期格式請輸入 YYYY-MM-DD（例如 2026-12-15）"
                        price == null || price <= 0.0 -> errorMsg = "請輸入有效的成交價位（大於 0）"
                        shares == null || shares <= 0.0 -> errorMsg = "請輸入有效的成交股數（大於 0）"
                        fee < 0.0 -> errorMsg = "手續費／稅不可為負數"
                        tradeType == TradeType.SELL && editingTransaction == null && shares > currentHolding + PORTFOLIO_EPSILON -> {
                            errorMsg = "賣出股數超過目前持有股數（目前持有 ${formatPortfolioShares(currentHolding)} 股）"
                        }
                        else -> onConfirm(sym, tradeType, date, price, shares, fee, noteInput.trim())
                    }
                }
            ) {
                Text(if (editingTransaction != null) "儲存變更" else "儲存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun QuickChipButton(
    label: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1,
            softWrap = false
        )
    }
}
