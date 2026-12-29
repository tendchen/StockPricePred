package com.tendchen.stockpricepred

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val ChartRed = Color(0xFFE53935)
private val ChartGreen = Color(0xFF43A047)
private val ChartPriceAmber = Color(0xFFFFA726)
private val ChartChangeCyan = Color(0xFF29B6F6)

private enum class InstitutionalSeriesFilter(val label: String) {
    TOTAL("三大法人合計"),
    FOREIGN("外資"),
    TRUST("投信"),
    DEALER("自營商")
}

private enum class MarginShortSeriesFilter(val label: String) {
    MARGIN("融資（增減／餘額）"),
    SHORT("融券（增減／餘額）")
}

@Composable
fun StockAfterHoursDetailScreen(
    symbol: String,
    displayName: String,
    detailType: AfterHoursDetailType,
    afterHoursData: AfterHoursData?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlatformBackHandler(enabled = true, onBack = onBack)

    val title = when (detailType) {
        AfterHoursDetailType.INSTITUTIONAL -> "三大法人進出圖表"
        AfterHoursDetailType.MAIN_FORCE -> "主力進出圖表"
        AfterHoursDetailType.MARGIN_SHORT -> "融資／融券進出圖表"
        AfterHoursDetailType.BROKERS -> "券商進出（前 20 大）"
        AfterHoursDetailType.CALENDAR -> "個股行事曆"
    }
    val stockLabel = if (displayName != symbol) "$displayName ($symbol)" else symbol
    val scrollState = rememberScrollState()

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
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stockLabel,
                        fontSize = 12.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (afterHoursData == null || afterHoursData.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    when (detailType) {
                        AfterHoursDetailType.INSTITUTIONAL -> {
                            InstitutionalDetailContent(days = afterHoursData.institutionalDays.take(20))
                        }
                        AfterHoursDetailType.MAIN_FORCE -> {
                            MainForceDetailContent(
                                days = afterHoursData.mainForceDays.take(20),
                                sum20Days = afterHoursData.mainForce20DaySum
                            )
                        }
                        AfterHoursDetailType.MARGIN_SHORT -> {
                            MarginShortDetailContent(days = afterHoursData.marginShortDays.take(20))
                        }
                        AfterHoursDetailType.BROKERS -> {
                            BrokersTop20Content(
                                brokerDate = afterHoursData.brokerDate,
                                totalVolumeLots = afterHoursData.brokerTotalVolumeLots,
                                brokers = afterHoursData.topBrokers,
                                overnightFlipperSummary = afterHoursData.overnightFlipperSummary
                            )
                        }
                        AfterHoursDetailType.CALENDAR -> {
                            CalendarDetailContent(events = afterHoursData.calendarEvents)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstitutionalDetailContent(days: List<InstitutionalDayRecord>) {
    if (days.isEmpty()) {
        Text(
            text = "目前無三大法人歷史資料",
            fontSize = 14.sp,
            color = Color.Gray
        )
        return
    }

    // Chronological order (oldest -> newest) for chart X-axis
    val chartDays = remember(days) { days.reversed() }
    var activeFilter by remember { mutableStateOf(InstitutionalSeriesFilter.TOTAL) }
    var selectedChartIdx by remember(chartDays) { mutableStateOf(chartDays.lastIndex) }

    val selectedRec = chartDays.getOrNull(selectedChartIdx.coerceIn(0, chartDays.lastIndex)) ?: chartDays.last()

    fun InstitutionalDayRecord.valueForFilter(filter: InstitutionalSeriesFilter): Long = when (filter) {
        InstitutionalSeriesFilter.TOTAL -> totalNetLots
        InstitutionalSeriesFilter.FOREIGN -> foreignNetLots
        InstitutionalSeriesFilter.TRUST -> trustNetLots
        InstitutionalSeriesFilter.DEALER -> dealerNetLots
    }

    // Series selector chips
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        InstitutionalSeriesFilter.entries.forEach { filter ->
            val selected = activeFilter == filter
            FilterChip(
                selected = selected,
                onClick = { activeFilter = filter },
                label = {
                    Text(
                        text = filter.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                },
                modifier = Modifier.height(32.dp)
            )
        }
    }

    // 20-day cumulative summary card
    val foreignSum = days.sumOf { it.foreignNetLots }
    val trustSum = days.sumOf { it.trustNetLots }
    val dealerSum = days.sumOf { it.dealerNetLots }
    val totalSum = days.sumOf { it.totalNetLots }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "近 ${days.size} 個交易日累計（張）",
                fontSize = 12.sp,
                color = Color.Gray
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SummaryStatColumn("外資", formatSignedLots(foreignSum), signedTwColor(foreignSum), Modifier.weight(1f))
                SummaryStatColumn("投信", formatSignedLots(trustSum), signedTwColor(trustSum), Modifier.weight(1f))
                SummaryStatColumn("自營商", formatSignedLots(dealerSum), signedTwColor(dealerSum), Modifier.weight(1f))
                SummaryStatColumn("合計", formatSignedLots(totalSum), signedTwColor(totalSum), Modifier.weight(1f))
            }
        }
    }

    // Chart Card with interactive inspection header
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Selected day detail banner
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedRec.displayDate,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        selectedRec.closePrice?.let { price ->
                            Text(
                                text = "收盤 ${formatPriceText(price)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ChartPriceAmber,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        selectedRec.changePercent?.let { pct ->
                            Text(
                                text = formatSignedPercent(pct),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = signedDoubleTwColor(pct),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "外資 ${formatSignedLots(selectedRec.foreignNetLots)} · 投信 ${formatSignedLots(selectedRec.trustNetLots)} · 自營 ${formatSignedLots(selectedRec.dealerNetLots)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "合計買 ${formatWithCommas(selectedRec.totalBuyLots)} / 賣 ${formatWithCommas(selectedRec.totalSellLots)} / 淨 ${formatSignedLots(selectedRec.totalNetLots)} 張",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = signedTwColor(selectedRec.totalNetLots)
                    )
                    selectedRec.foreignHoldPercent?.let { hold ->
                        Text(
                            text = "外資持股 ${formatAfterHoursDecimal1(hold)}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartLegendDot(ChartRed, "${activeFilter.label}買超")
                    ChartLegendDot(ChartGreen, "賣超")
                    ChartLegendDot(ChartPriceAmber, "當日收盤價")
                }
                Text(
                    text = "左軸：張 / 右軸：元",
                    fontSize = 10.sp,
                    color = Color.Gray
                )
            }

            // Dual-axis Bar + Close Price Line Chart
            val barValues = remember(chartDays, activeFilter) {
                chartDays.map { it.valueForFilter(activeFilter).toDouble() }
            }
            val lineValues = remember(chartDays) {
                chartDays.map { it.closePrice }
            }
            val dateLabels = remember(chartDays) {
                chartDays.map { formatShortDate(it.date) }
            }

            DualAxisBarAndLineChart(
                barValues = barValues,
                lineValues = lineValues,
                dateLabels = dateLabels,
                selectedIndex = selectedChartIdx,
                onSelectIndex = { selectedChartIdx = it },
                lineColor = ChartPriceAmber,
                formatBarAxis = { formatAxisLots(it) },
                formatLineAxis = { formatPriceText(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
            )
        }
    }

    // Complete 20-day table (newest first)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "近 ${days.size} 日三大法人進出與持股明細（單位：張）",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DetailHeaderCell("日期", Modifier.weight(0.95f), TextAlign.Start)
                DetailHeaderCell("外資", Modifier.weight(1f), TextAlign.End)
                DetailHeaderCell("投信", Modifier.weight(0.85f), TextAlign.End)
                DetailHeaderCell("自營", Modifier.weight(0.85f), TextAlign.End)
                DetailHeaderCell("合計", Modifier.weight(1f), TextAlign.End)
                DetailHeaderCell("持股%", Modifier.weight(0.85f), TextAlign.End)
                DetailHeaderCell("收盤", Modifier.weight(0.95f), TextAlign.End)
            }

            days.forEachIndexed { idx, rec ->
                val correspondingChartIdx = (chartDays.lastIndex - idx).coerceAtLeast(0)
                val isSelected = correspondingChartIdx == selectedChartIdx
                val rowBg = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                } else Color.Transparent

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(rowBg)
                        .clickable { selectedChartIdx = correspondingChartIdx }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatShortDate(rec.date),
                        fontSize = 11.sp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(0.95f)
                    )
                    DetailSignedCell(rec.foreignNetLots, Modifier.weight(1f))
                    DetailSignedCell(rec.trustNetLots, Modifier.weight(0.85f))
                    DetailSignedCell(rec.dealerNetLots, Modifier.weight(0.85f))
                    DetailSignedCell(rec.totalNetLots, Modifier.weight(1f), bold = true)
                    Text(
                        text = rec.foreignHoldPercent?.let { "${formatAfterHoursDecimal1(it)}%" } ?: "-",
                        fontSize = 10.sp,
                        textAlign = TextAlign.End,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.85f)
                    )
                    Text(
                        text = rec.closePrice?.let { formatPriceText(it) } ?: "-",
                        fontSize = 11.sp,
                        textAlign = TextAlign.End,
                        fontWeight = FontWeight.Medium,
                        color = ChartPriceAmber,
                        modifier = Modifier.weight(0.95f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MainForceDetailContent(
    days: List<MainForceDayRecord>,
    sum20Days: Long
) {
    if (days.isEmpty()) {
        Text(
            text = "目前無主力進出歷史資料",
            fontSize = 14.sp,
            color = Color.Gray
        )
        return
    }

    val chartDays = remember(days) { days.reversed() }
    var selectedChartIdx by remember(chartDays) { mutableStateOf(chartDays.lastIndex) }
    val selectedRec = chartDays.getOrNull(selectedChartIdx.coerceIn(0, chartDays.lastIndex)) ?: chartDays.last()

    val sum5Days = days.take(5).sumOf { it.netLots }
    val buyDays = days.count { it.netLots > 0L }
    val sellDays = days.count { it.netLots < 0L }

    // Summary KPI card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SummaryStatColumn("近 5 日累計", "${formatSignedLots(sum5Days)} 張", signedTwColor(sum5Days), Modifier.weight(1f))
            SummaryStatColumn("近 ${days.size} 日累計", "${formatSignedLots(sum20Days)} 張", signedTwColor(sum20Days), Modifier.weight(1f))
            SummaryStatColumn("買超 / 賣超天數", "$buyDays 買 / $sellDays 賣", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
        }
    }

    // Dual-axis Bar (主力增減) + Line (當日漲跌幅 %) Chart Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedRec.displayDate,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        selectedRec.closePrice?.let { price ->
                            Text(
                                text = "收盤 ${formatPriceText(price)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ChartPriceAmber,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        selectedRec.changePercent?.let { pct ->
                            Text(
                                text = formatSignedPercent(pct),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = signedDoubleTwColor(pct),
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
                        text = "主力增減 ${formatSignedLots(selectedRec.netLots)} 張",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = signedTwColor(selectedRec.netLots),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "買15: ${formatWithCommas(selectedRec.overbuyLots)} / 賣15: ${formatWithCommas(selectedRec.oversellLots)}",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartLegendDot(ChartRed, "主力買超")
                    ChartLegendDot(ChartGreen, "主力賣超")
                    ChartLegendDot(ChartChangeCyan, "當日漲跌幅%")
                }
                Text(
                    text = "左軸：張 / 右軸：%",
                    fontSize = 10.sp,
                    color = Color.Gray
                )
            }

            val barValues = remember(chartDays) { chartDays.map { it.netLots.toDouble() } }
            val lineValues = remember(chartDays) { chartDays.map { it.changePercent } }
            val dateLabels = remember(chartDays) { chartDays.map { formatShortDate(it.date) } }

            DualAxisBarAndLineChart(
                barValues = barValues,
                lineValues = lineValues,
                dateLabels = dateLabels,
                selectedIndex = selectedChartIdx,
                onSelectIndex = { selectedChartIdx = it },
                lineColor = ChartChangeCyan,
                formatBarAxis = { formatAxisLots(it) },
                formatLineAxis = { "${if (it > 0.001) "+" else ""}${formatAfterHoursDecimal1(it)}%" },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
            )
        }
    }

    // Complete 20-day table (newest first)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "近 ${days.size} 日主力進出明細（單位：張）",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DetailHeaderCell("日期", Modifier.weight(0.95f), TextAlign.Start)
                DetailHeaderCell("主力增減", Modifier.weight(1.05f), TextAlign.End)
                DetailHeaderCell("前15買超", Modifier.weight(0.9f), TextAlign.End)
                DetailHeaderCell("前15賣超", Modifier.weight(0.9f), TextAlign.End)
                DetailHeaderCell("收盤", Modifier.weight(0.95f), TextAlign.End)
                DetailHeaderCell("漲跌幅", Modifier.weight(1f), TextAlign.End)
            }

            days.forEachIndexed { idx, rec ->
                val correspondingChartIdx = (chartDays.lastIndex - idx).coerceAtLeast(0)
                val isSelected = correspondingChartIdx == selectedChartIdx
                val rowBg = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                } else Color.Transparent

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(rowBg)
                        .clickable { selectedChartIdx = correspondingChartIdx }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatShortDate(rec.date),
                        fontSize = 11.sp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.95f)
                    )
                    DetailSignedCell(rec.netLots, Modifier.weight(1.05f), bold = true)
                    Text(
                        text = formatWithCommas(rec.overbuyLots),
                        fontSize = 11.sp,
                        color = ChartRed,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.9f)
                    )
                    Text(
                        text = formatWithCommas(rec.oversellLots),
                        fontSize = 11.sp,
                        color = ChartGreen,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.9f)
                    )
                    Text(
                        text = rec.closePrice?.let { formatPriceText(it) } ?: "-",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = ChartPriceAmber,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.95f)
                    )
                    Text(
                        text = rec.changePercent?.let { formatSignedPercent(it) } ?: "-",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = rec.changePercent?.let { signedDoubleTwColor(it) } ?: Color.Gray,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MarginShortDetailContent(days: List<MarginShortDayRecord>) {
    if (days.isEmpty()) {
        Text(
            text = "目前無融資融券歷史資料",
            fontSize = 14.sp,
            color = Color.Gray
        )
        return
    }

    val chartDays = remember(days) { days.reversed() }
    var activeFilter by remember { mutableStateOf(MarginShortSeriesFilter.MARGIN) }
    var selectedChartIdx by remember(chartDays) { mutableStateOf(chartDays.lastIndex) }
    val selectedRec = chartDays.getOrNull(selectedChartIdx.coerceIn(0, chartDays.lastIndex)) ?: chartDays.last()

    val latest = days.first()
    val marginSum5 = days.take(5).sumOf { it.marginChangeLots }
    val shortSum5 = days.take(5).sumOf { it.shortChangeLots }
    val marginSumAll = days.sumOf { it.marginChangeLots }
    val shortSumAll = days.sumOf { it.shortChangeLots }

    // Series selector chips
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MarginShortSeriesFilter.entries.forEach { filter ->
            val selected = activeFilter == filter
            FilterChip(
                selected = selected,
                onClick = { activeFilter = filter },
                label = {
                    Text(
                        text = filter.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            )
        }
    }

    // Summary KPI card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SummaryStatColumn(
                    label = "融資餘額",
                    value = "${formatWithCommas(latest.marginBalanceLots)} 張",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatColumn(
                    label = "融券餘額",
                    value = "${formatWithCommas(latest.shortBalanceLots)} 張",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatColumn(
                    label = "券資比",
                    value = latest.shortMarginRatioPercent?.let { "${formatAfterHoursDecimal1(it)}%" } ?: "-",
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SummaryStatColumn(
                    label = "近 5 / ${days.size} 日融資",
                    value = "${formatSignedLots(marginSum5)} / ${formatSignedLots(marginSumAll)}",
                    valueColor = signedTwColor(marginSum5),
                    modifier = Modifier.weight(1f)
                )
                SummaryStatColumn(
                    label = "近 5 / ${days.size} 日融券",
                    value = "${formatSignedLots(shortSum5)} / ${formatSignedLots(shortSumAll)}",
                    valueColor = signedTwColor(shortSum5),
                    modifier = Modifier.weight(1f)
                )
                SummaryStatColumn(
                    label = "融資使用率",
                    value = latest.marginUsagePercent?.let { "${formatAfterHoursDecimal1(it)}%" } ?: "-",
                    valueColor = Color.Gray,
                    modifier = Modifier.weight(0.85f)
                )
            }
        }
    }

    // Dual-axis Bar (單日增減) + Line (餘額) Chart Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = selectedRec.displayDate,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        selectedRec.closePrice?.let { price ->
                            Text(
                                text = "收盤 ${formatPriceText(price)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ChartPriceAmber,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        selectedRec.shortMarginRatioPercent?.let { ratio ->
                            Text(
                                text = "券資比 ${formatAfterHoursDecimal1(ratio)}%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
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
                        text = "融資 ${formatSignedLots(selectedRec.marginChangeLots)}張 · 餘額 ${formatWithCommas(selectedRec.marginBalanceLots)}張",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = signedTwColor(selectedRec.marginChangeLots),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "融券 ${formatSignedLots(selectedRec.shortChangeLots)}張 · 餘額 ${formatWithCommas(selectedRec.shortBalanceLots)}張",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = signedTwColor(selectedRec.shortChangeLots),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (selectedRec.offsetLots > 0L) {
                        Text(
                            text = "資券互抵 ${formatWithCommas(selectedRec.offsetLots)}張",
                            fontSize = 10.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                val breakdownText = if (activeFilter == MarginShortSeriesFilter.MARGIN) {
                    "融資買進 ${formatWithCommas(selectedRec.marginBuyLots)} / 賣出 ${formatWithCommas(selectedRec.marginSellLots)} / 現償 ${formatWithCommas(selectedRec.marginCashRepaymentLots)} 張"
                } else {
                    "融券賣出 ${formatWithCommas(selectedRec.shortSellLots)} / 買回 ${formatWithCommas(selectedRec.shortBuyLots)} / 現償 ${formatWithCommas(selectedRec.shortCashRepaymentLots)} 張"
                }
                Text(
                    text = breakdownText,
                    fontSize = 11.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val lineColor = if (activeFilter == MarginShortSeriesFilter.MARGIN) ChartPriceAmber else ChartChangeCyan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartLegendDot(ChartRed, if (activeFilter == MarginShortSeriesFilter.MARGIN) "融資增加" else "融券增加")
                    ChartLegendDot(ChartGreen, if (activeFilter == MarginShortSeriesFilter.MARGIN) "融資減少" else "融券減少")
                    ChartLegendDot(lineColor, if (activeFilter == MarginShortSeriesFilter.MARGIN) "融資餘額" else "融券餘額")
                }
                Text(
                    text = "左軸：增減張 / 右軸：餘額張",
                    fontSize = 10.sp,
                    color = Color.Gray
                )
            }

            val barValues = remember(chartDays, activeFilter) {
                chartDays.map { rec ->
                    if (activeFilter == MarginShortSeriesFilter.MARGIN) rec.marginChangeLots.toDouble()
                    else rec.shortChangeLots.toDouble()
                }
            }
            val lineValues = remember(chartDays, activeFilter) {
                chartDays.map { rec ->
                    if (activeFilter == MarginShortSeriesFilter.MARGIN) rec.marginBalanceLots.toDouble()
                    else rec.shortBalanceLots.toDouble()
                }
            }
            val dateLabels = remember(chartDays) { chartDays.map { formatShortDate(it.date) } }

            DualAxisBarAndLineChart(
                barValues = barValues,
                lineValues = lineValues,
                dateLabels = dateLabels,
                selectedIndex = selectedChartIdx,
                onSelectIndex = { selectedChartIdx = it },
                lineColor = lineColor,
                formatBarAxis = { formatAxisLots(it) },
                formatLineAxis = { formatAxisLots(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
            )
        }
    }

    // Complete 20-day table (newest first)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "近 ${days.size} 日融資／融券明細（單位：張）",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DetailHeaderCell("日期", Modifier.weight(0.85f), TextAlign.Start)
                DetailHeaderCell("融資增減", Modifier.weight(0.95f), TextAlign.End)
                DetailHeaderCell("融資餘額", Modifier.weight(1.05f), TextAlign.End)
                DetailHeaderCell("融券增減", Modifier.weight(0.85f), TextAlign.End)
                DetailHeaderCell("融券餘額", Modifier.weight(0.9f), TextAlign.End)
                DetailHeaderCell("券資比", Modifier.weight(0.85f), TextAlign.End)
            }

            days.forEachIndexed { idx, rec ->
                val correspondingChartIdx = (chartDays.lastIndex - idx).coerceAtLeast(0)
                val isSelected = correspondingChartIdx == selectedChartIdx
                val rowBg = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                } else Color.Transparent

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(rowBg)
                        .clickable { selectedChartIdx = correspondingChartIdx }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatShortDate(rec.date),
                        fontSize = 11.sp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.85f)
                    )
                    DetailSignedCell(rec.marginChangeLots, Modifier.weight(0.95f), bold = true)
                    Text(
                        text = formatWithCommas(rec.marginBalanceLots),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(1.05f)
                    )
                    DetailSignedCell(rec.shortChangeLots, Modifier.weight(0.85f), bold = true)
                    Text(
                        text = formatWithCommas(rec.shortBalanceLots),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.9f)
                    )
                    Text(
                        text = rec.shortMarginRatioPercent?.let { "${formatAfterHoursDecimal1(it)}%" } ?: "-",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.weight(0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BrokersTop20Content(
    brokerDate: String,
    totalVolumeLots: Long,
    brokers: List<BrokerTradeRecord>,
    overnightFlipperSummary: OvernightFlipperSummary? = null
) {
    if (brokers.isEmpty()) {
        Text(
            text = "目前無券商進出資料",
            fontSize = 14.sp,
            color = Color.Gray
        )
        return
    }

    // Header summary banner
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (brokerDate.isNotBlank()) "交易日期：$brokerDate" else "最新交易日",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "依佔成交比重由高至低排序（單位：張）",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
            if (totalVolumeLots > 0L) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "當日總成交量",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                    Text(
                        text = "${formatWithCommas(totalVolumeLots)} 張",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    if (overnightFlipperSummary != null) {
        val riskTint = when (overnightFlipperSummary.riskLevel) {
            FlipperRiskLevel.HIGH -> Color(0xFFC62828)
            FlipperRiskLevel.MODERATE -> Color(0xFFEF6C00)
            FlipperRiskLevel.LOW -> Color(0xFF00796B)
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = riskTint.copy(alpha = 0.08f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "隔日沖分點統計（純數據近 ${overnightFlipperSummary.analyzedDays} 日）",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = overnightFlipperSummary.riskLevel.label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = riskTint
                    )
                }
                Text(
                    text = overnightFlipperSummary.summary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DetailHeaderCell("# / 券商", Modifier.weight(1.55f), TextAlign.Start)
                DetailHeaderCell("買進", Modifier.weight(0.85f), TextAlign.End)
                DetailHeaderCell("賣出", Modifier.weight(0.85f), TextAlign.End)
                DetailHeaderCell("買賣超", Modifier.weight(0.95f), TextAlign.End)
                DetailHeaderCell("佔比重", Modifier.weight(0.95f), TextAlign.End)
            }

            val maxShare = brokers.maxOfOrNull { it.volumeSharePercent }?.coerceAtLeast(0.01) ?: 1.0
            brokers.take(20).forEach { broker ->
                val shareFrac = (broker.volumeSharePercent / maxShare).toFloat().coerceIn(0.04f, 1f)
                val netColor = signedTwColor(broker.netLots)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1.55f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${broker.rank}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (broker.rank <= 5) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .width(22.dp)
                                    .background(
                                        if (broker.rank <= 5) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .padding(vertical = 1.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = broker.brokerName,
                                    fontSize = 12.sp,
                                    fontWeight = if (broker.rank <= 5) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (broker.isDetectedShortFlipper) {
                                    Text(
                                        text = "短沖 ${broker.nextDayFlipCount}/${broker.buyAppearances}",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFEF6C00),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                        Text(
                            text = formatWithCommas(broker.buyLots),
                            fontSize = 12.sp,
                            color = ChartRed,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.85f)
                        )
                        Text(
                            text = formatWithCommas(broker.sellLots),
                            fontSize = 12.sp,
                            color = ChartGreen,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.85f)
                        )
                        Text(
                            text = formatSignedLots(broker.netLots),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = netColor,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.95f)
                        )
                        Text(
                            text = "${formatTwoDecimals(broker.volumeSharePercent)}%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.95f)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(shareFrac)
                                .fillMaxHeight()
                                .background(netColor.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                        )
                    }
                }
            }

            Text(
                text = "佔成交比重公式：(買進張數 + 賣出張數) ÷ (2 × 當日總成交張數)",
                fontSize = 11.sp,
                color = Color.Gray,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun DualAxisBarAndLineChart(
    barValues: List<Double>,
    lineValues: List<Double?>,
    dateLabels: List<String>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    lineColor: Color,
    formatBarAxis: (Double) -> String,
    formatLineAxis: (Double) -> String,
    modifier: Modifier = Modifier
) {
    if (barValues.isEmpty()) return

    val maxBarAbs = barValues.maxOfOrNull { abs(it) }?.takeIf { it > 0.0 } ?: 1.0
    val validLine = lineValues.filterNotNull()
    val rawLineMin = validLine.minOrNull() ?: 0.0
    val rawLineMax = validLine.maxOrNull() ?: 1.0
    val linePad = if (abs(rawLineMax - rawLineMin) < 0.0001) max(abs(rawLineMax) * 0.05, 1.0) else (rawLineMax - rawLineMin) * 0.12
    val lineMin = rawLineMin - linePad
    val lineMax = rawLineMax + linePad
    val lineSpan = (lineMax - lineMin).coerceAtLeast(0.0001)

    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val zeroLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val highlightColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)

    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Y-Axis (Bar values)
            Column(
                modifier = Modifier
                    .width(46.dp)
                    .fillMaxHeight()
                    .padding(end = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(text = "+${formatBarAxis(maxBarAbs)}", fontSize = 9.sp, color = ChartRed, maxLines = 1)
                Text(text = "0", fontSize = 9.sp, color = Color.Gray, maxLines = 1)
                Text(text = "-${formatBarAxis(maxBarAbs)}", fontSize = 9.sp, color = ChartGreen, maxLines = 1)
            }

            // Interactive Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(barValues.size) {
                        detectTapGestures { offset ->
                            if (size.width > 0 && barValues.isNotEmpty()) {
                                val slotW = size.width.toFloat() / barValues.size.toFloat()
                                val idx = (offset.x / slotW).toInt().coerceIn(0, barValues.lastIndex)
                                onSelectIndex(idx)
                            }
                        }
                    }
                    .pointerInput(barValues.size) {
                        detectHorizontalDragGestures { change, _ ->
                            if (size.width > 0 && barValues.isNotEmpty()) {
                                val slotW = size.width.toFloat() / barValues.size.toFloat()
                                val idx = (change.position.x / slotW).toInt().coerceIn(0, barValues.lastIndex)
                                onSelectIndex(idx)
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val topPad = 8.dp.toPx()
                    val bottomPad = 8.dp.toPx()
                    val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)
                    val zeroY = topPad + plotH / 2f
                    val halfPlotH = plotH / 2f

                    // Horizontal grid lines (top, mid/zero, bottom)
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    drawLine(gridColor, Offset(0f, topPad), Offset(w, topPad), strokeWidth = 1f, pathEffect = dashEffect)
                    drawLine(zeroLineColor, Offset(0f, zeroY), Offset(w, zeroY), strokeWidth = 1.5f)
                    drawLine(gridColor, Offset(0f, topPad + plotH), Offset(w, topPad + plotH), strokeWidth = 1f, pathEffect = dashEffect)

                    val count = barValues.size
                    val slotW = w / count.toFloat()
                    val barW = (slotW * 0.56f).coerceIn(3f, 24f)

                    // Highlight selected slot
                    val safeSel = selectedIndex.coerceIn(0, count - 1)
                    val selLeft = safeSel * slotW
                    drawRect(
                        color = highlightColor,
                        topLeft = Offset(selLeft, topPad),
                        size = Size(slotW, plotH)
                    )

                    // Draw bars
                    barValues.forEachIndexed { idx, value ->
                        val cx = idx * slotW + slotW / 2f
                        val frac = (abs(value) / maxBarAbs).toFloat().coerceIn(0f, 1f)
                        val barH = (frac * (halfPlotH - 2f)).coerceAtLeast(if (value != 0.0) 2f else 0f)
                        val color = if (value >= 0.0) ChartRed else ChartGreen
                        val topY = if (value >= 0.0) zeroY - barH else zeroY
                        drawRect(
                            color = color.copy(alpha = if (idx == safeSel) 1f else 0.78f),
                            topLeft = Offset(cx - barW / 2f, topY),
                            size = Size(barW, barH)
                        )
                    }

                    // Draw overlaid line
                    if (validLine.isNotEmpty()) {
                        val path = Path()
                        var started = false
                        val points = mutableListOf<Pair<Int, Offset>>()
                        lineValues.forEachIndexed { idx, v ->
                            if (v != null) {
                                val cx = idx * slotW + slotW / 2f
                                val norm = ((v - lineMin) / lineSpan).toFloat().coerceIn(0f, 1f)
                                val py = topPad + plotH * (1f - norm)
                                val pt = Offset(cx, py)
                                points.add(idx to pt)
                                if (!started) {
                                    path.moveTo(pt.x, pt.y)
                                    started = true
                                } else {
                                    path.lineTo(pt.x, pt.y)
                                }
                            }
                        }
                        if (points.size >= 2) {
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(
                                    width = 2.4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                        points.forEach { (idx, pt) ->
                            val isSel = idx == safeSel
                            drawCircle(
                                color = lineColor,
                                radius = if (isSel) 4.5.dp.toPx() else 2.5.dp.toPx(),
                                center = pt
                            )
                            if (isSel) {
                                drawCircle(
                                    color = Color.White,
                                    radius = 2.dp.toPx(),
                                    center = pt
                                )
                            }
                        }
                    }
                }
            }

            // Right Y-Axis (Line values: close price or change %)
            Column(
                modifier = Modifier
                    .width(52.dp)
                    .fillMaxHeight()
                    .padding(start = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start
            ) {
                if (validLine.isNotEmpty()) {
                    val midLine = (lineMin + lineMax) / 2.0
                    Text(text = formatLineAxis(lineMax), fontSize = 9.sp, color = lineColor, maxLines = 1)
                    Text(text = formatLineAxis(midLine), fontSize = 9.sp, color = lineColor.copy(alpha = 0.75f), maxLines = 1)
                    Text(text = formatLineAxis(lineMin), fontSize = 9.sp, color = lineColor, maxLines = 1)
                } else {
                    Text(text = "", fontSize = 9.sp)
                }
            }
        }

        // X-Axis date labels (first, middle, last)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 46.dp, end = 52.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = dateLabels.firstOrNull().orEmpty(), fontSize = 10.sp, color = Color.Gray)
            if (dateLabels.size >= 3) {
                Text(text = dateLabels[dateLabels.size / 2], fontSize = 10.sp, color = Color.Gray)
            }
            if (dateLabels.size >= 2) {
                Text(text = dateLabels.last(), fontSize = 10.sp, color = Color.Gray)
            }
        }
    }
}

private enum class CalendarFilterGroup(val label: String) {
    ALL("全部"),
    MEETING("股東會"),
    DIVIDEND("除權息"),
    CAPITAL_INCREASE("現金增資"),
    LISTING("增資上市")
}

@Composable
private fun CalendarDetailContent(events: List<StockCalendarEvent>) {
    if (events.isEmpty()) {
        Text(
            text = "目前無股東會／除權息／現金增資行事曆紀錄",
            fontSize = 14.sp,
            color = Color.Gray
        )
        return
    }

    var activeFilter by remember { mutableStateOf(CalendarFilterGroup.ALL) }

    val filteredEvents = remember(events, activeFilter) {
        when (activeFilter) {
            CalendarFilterGroup.ALL -> events
            CalendarFilterGroup.MEETING -> events.filter { it.category == CalendarEventCategory.SHAREHOLDERS_MEETING }
            CalendarFilterGroup.DIVIDEND -> events.filter {
                it.category == CalendarEventCategory.EX_DIVIDEND || it.category == CalendarEventCategory.EX_RIGHTS
            }
            CalendarFilterGroup.CAPITAL_INCREASE -> events.filter {
                it.category == CalendarEventCategory.CASH_INCREASE_EX_RIGHTS ||
                    it.category == CalendarEventCategory.CASH_INCREASE_PAYMENT
            }
            CalendarFilterGroup.LISTING -> events.filter {
                it.category == CalendarEventCategory.CASH_INCREASE_LISTING ||
                    it.category == CalendarEventCategory.EX_RIGHTS_LISTING
            }
        }
    }

    // Category filter chips
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CalendarFilterGroup.entries.forEach { group ->
            val selected = activeFilter == group
            val count = when (group) {
                CalendarFilterGroup.ALL -> events.size
                CalendarFilterGroup.MEETING -> events.count { it.category == CalendarEventCategory.SHAREHOLDERS_MEETING }
                CalendarFilterGroup.DIVIDEND -> events.count {
                    it.category == CalendarEventCategory.EX_DIVIDEND || it.category == CalendarEventCategory.EX_RIGHTS
                }
                CalendarFilterGroup.CAPITAL_INCREASE -> events.count {
                    it.category == CalendarEventCategory.CASH_INCREASE_EX_RIGHTS ||
                        it.category == CalendarEventCategory.CASH_INCREASE_PAYMENT
                }
                CalendarFilterGroup.LISTING -> events.count {
                    it.category == CalendarEventCategory.CASH_INCREASE_LISTING ||
                        it.category == CalendarEventCategory.EX_RIGHTS_LISTING
                }
            }
            FilterChip(
                selected = selected,
                onClick = { activeFilter = group },
                label = {
                    Text(
                        text = "${group.label} ($count)",
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1
                    )
                },
                modifier = Modifier.height(32.dp)
            )
        }
    }

    // Summary key dates banner
    val latestMeeting = events.firstOrNull { it.category == CalendarEventCategory.SHAREHOLDERS_MEETING }
    val latestExDiv = events.firstOrNull { it.category == CalendarEventCategory.EX_DIVIDEND }
    val latestExRights = events.firstOrNull { it.category == CalendarEventCategory.EX_RIGHTS }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SummaryStatColumn(
                label = "最新股東會",
                value = latestMeeting?.date?.replace("-", "/") ?: "-",
                valueColor = calendarBadgeColor(CalendarEventCategory.SHAREHOLDERS_MEETING),
                modifier = Modifier.weight(1f)
            )
            SummaryStatColumn(
                label = "最新除息日",
                value = latestExDiv?.date?.replace("-", "/") ?: "-",
                valueColor = calendarBadgeColor(CalendarEventCategory.EX_DIVIDEND),
                modifier = Modifier.weight(1f)
            )
            SummaryStatColumn(
                label = "最新除權日",
                value = latestExRights?.date?.replace("-", "/") ?: "-",
                valueColor = calendarBadgeColor(CalendarEventCategory.EX_RIGHTS),
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (filteredEvents.isEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Text(
                text = "此分類目前無行事曆紀錄",
                fontSize = 13.sp,
                color = Color.Gray,
                modifier = Modifier.padding(16.dp)
            )
        }
    } else {
        // Grouped by year (newest year first)
        val byYear = remember(filteredEvents) {
            filteredEvents.groupBy { if (it.date.length >= 4) it.date.substring(0, 4) else "其他" }
        }
        byYear.forEach { (year, yearEvents) ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                        Text(
                            text = if (year != "其他") "$year 年" else year,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${yearEvents.size} 筆",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                    yearEvents.forEach { ev ->
                        CalendarEventRowCard(ev)
                    }
                }
            }
        }
    }

    Text(
        text = "資料來源：Yahoo 奇摩股市行事曆、FinMind（涵蓋近 5 年除權息與現金增資紀錄）",
        fontSize = 11.sp,
        color = Color.Gray
    )
}

@Composable
private fun SummaryStatColumn(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color.Gray,
            maxLines = 1
        )
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DetailHeaderCell(
    text: String,
    modifier: Modifier,
    align: TextAlign
) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.Gray,
        textAlign = align,
        maxLines = 1,
        modifier = modifier
    )
}

@Composable
private fun DetailSignedCell(
    lots: Long,
    modifier: Modifier,
    bold: Boolean = false
) {
    Text(
        text = formatSignedLots(lots),
        fontSize = 11.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        color = signedTwColor(lots),
        textAlign = TextAlign.End,
        maxLines = 1,
        modifier = modifier
    )
}

private fun formatAxisLots(value: Double): String {
    val a = abs(value)
    return when {
        a >= 10000.0 -> "${formatAfterHoursDecimal1(a / 10000.0)}萬"
        a >= 1000.0 -> "${formatAfterHoursDecimal1(a / 1000.0)}K"
        else -> a.roundToInt().toString()
    }
}
