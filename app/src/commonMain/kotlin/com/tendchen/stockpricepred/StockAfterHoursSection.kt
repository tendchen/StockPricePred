package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToLong

private val TwRed = Color(0xFFE53935)
private val TwGreen = Color(0xFF43A047)

@Composable
fun TwAfterHoursCard(
    afterHoursData: AfterHoursData?,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onOpenDetail: (AfterHoursDetailType) -> Unit
) {
    var instExpanded by remember { mutableStateOf(true) }
    var mainForceExpanded by remember { mutableStateOf(true) }
    var marginShortExpanded by remember { mutableStateOf(true) }
    var brokersExpanded by remember { mutableStateOf(true) }
    var calendarExpanded by remember { mutableStateOf(true) }

    val latestDateLabel = afterHoursData?.institutionalDays?.firstOrNull()?.displayDate
        ?: afterHoursData?.marginShortDays?.firstOrNull()?.displayDate
        ?: afterHoursData?.brokerDate?.takeIf { it.isNotBlank() }
        ?: ""
    val subtitle = if (latestDateLabel.isNotBlank()) "最新資料：$latestDateLabel" else "三大法人／主力／資券／券商／行事曆"

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            CollapsibleSectionHeader(
                title = "盤後資訊",
                subtitle = subtitle,
                isExpanded = isExpanded,
                onToggle = onToggleExpanded
            )

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (afterHoursData == null || afterHoursData.isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    } else if (afterHoursData.errorMessage != null &&
                        afterHoursData.institutionalDays.isEmpty() &&
                        afterHoursData.mainForceDays.isEmpty() &&
                        afterHoursData.marginShortDays.isEmpty() &&
                        afterHoursData.topBrokers.isEmpty() &&
                        afterHoursData.calendarEvents.isEmpty()
                    ) {
                        Text(
                            text = afterHoursData.errorMessage,
                            fontSize = 13.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        // 1. 三大法人（與合計）
                        AfterHoursSubSection(
                            title = "三大法人（與合計）",
                            badge = "近5日 · 單位：張",
                            isExpanded = instExpanded,
                            onToggle = { instExpanded = !instExpanded },
                            onMoreClick = if (afterHoursData.institutionalDays.isNotEmpty()) {
                                { onOpenDetail(AfterHoursDetailType.INSTITUTIONAL) }
                            } else null
                        ) {
                            InstitutionalInlineContent(days = afterHoursData.institutionalDays.take(5))
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        // 2. 主力進出
                        AfterHoursSubSection(
                            title = "主力進出",
                            badge = "近5日 / 20日累計",
                            isExpanded = mainForceExpanded,
                            onToggle = { mainForceExpanded = !mainForceExpanded },
                            onMoreClick = if (afterHoursData.mainForceDays.isNotEmpty()) {
                                { onOpenDetail(AfterHoursDetailType.MAIN_FORCE) }
                            } else null
                        ) {
                            MainForceInlineContent(
                                days = afterHoursData.mainForceDays.take(5),
                                sum20Days = afterHoursData.mainForce20DaySum,
                                totalDaysCount = afterHoursData.mainForceDays.take(20).size
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        // 3. 融資／融券（增減與餘額）
                        AfterHoursSubSection(
                            title = "融資／融券（增減與餘額）",
                            badge = "近5日 · 單位：張",
                            isExpanded = marginShortExpanded,
                            onToggle = { marginShortExpanded = !marginShortExpanded },
                            onMoreClick = if (afterHoursData.marginShortDays.isNotEmpty()) {
                                { onOpenDetail(AfterHoursDetailType.MARGIN_SHORT) }
                            } else null
                        ) {
                            MarginShortInlineContent(days = afterHoursData.marginShortDays.take(5))
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        // 4. 券商進出
                        AfterHoursSubSection(
                            title = "券商進出（前 5 大）",
                            badge = if (afterHoursData.brokerDate.isNotBlank()) {
                                "${afterHoursData.brokerDate} · 依比重排序"
                            } else "依佔成交比重排序",
                            isExpanded = brokersExpanded,
                            onToggle = { brokersExpanded = !brokersExpanded },
                            onMoreClick = if (afterHoursData.topBrokers.isNotEmpty()) {
                                { onOpenDetail(AfterHoursDetailType.BROKERS) }
                            } else null
                        ) {
                            BrokersInlineContent(
                                brokers = afterHoursData.topBrokers.take(5),
                                totalVolumeLots = afterHoursData.brokerTotalVolumeLots
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                        // 4. 行事曆
                        AfterHoursSubSection(
                            title = "個股行事曆",
                            badge = if (afterHoursData.calendarEvents.isNotEmpty()) {
                                "近 5 筆 · 共 ${afterHoursData.calendarEvents.size} 筆"
                            } else "股東會／除權息／現增",
                            isExpanded = calendarExpanded,
                            onToggle = { calendarExpanded = !calendarExpanded },
                            onMoreClick = if (afterHoursData.calendarEvents.isNotEmpty()) {
                                { onOpenDetail(AfterHoursDetailType.CALENDAR) }
                            } else null
                        ) {
                            CalendarInlineContent(events = afterHoursData.calendarEvents.take(5))
                        }

                        Text(
                            text = "資料來源：Yahoo 奇摩股市盤後籌碼與行事曆、FinMind",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AfterHoursSubSection(
    title: String,
    badge: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onMoreClick: (() -> Unit)?,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggle)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "收折" else "展開",
                    tint = Color.Gray,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (badge.isNotBlank()) {
                        Text(
                            text = badge,
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                }
            }

            if (onMoreClick != null) {
                TextButton(
                    onClick = onMoreClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = "更多 ›",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content
            )
        }
    }
}

@Composable
private fun InstitutionalInlineContent(days: List<InstitutionalDayRecord>) {
    if (days.isEmpty()) {
        Text(
            text = "目前無三大法人進出資料",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        return
    }

    val latest = days.first()
    // Latest day buy/sell & foreign holding highlight
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "最新 (${formatShortDate(latest.date)}) 買進 / 賣出",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (latest.foreignHoldPercent != null) {
                Text(
                    text = "外資持股 ${formatAfterHoursDecimal1(latest.foreignHoldPercent)}%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "合計買 ${formatCompactLots(latest.totalBuyLots)} / 賣 ${formatCompactLots(latest.totalSellLots)}",
                fontSize = 11.sp,
                color = Color.Gray
            )
            Text(
                text = "淨額 ${formatSignedLots(latest.totalNetLots)} 張",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = signedTwColor(latest.totalNetLots)
            )
        }
    }

    // Table header
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TableHeaderCell("日期", Modifier.weight(0.95f), TextAlign.Start)
        TableHeaderCell("外資", Modifier.weight(1f), TextAlign.End)
        TableHeaderCell("投信", Modifier.weight(0.9f), TextAlign.End)
        TableHeaderCell("自營", Modifier.weight(0.9f), TextAlign.End)
        TableHeaderCell("合計", Modifier.weight(1.05f), TextAlign.End)
        TableHeaderCell("持股%", Modifier.weight(0.9f), TextAlign.End)
    }

    days.forEach { rec ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatShortDate(rec.date),
                fontSize = 12.sp,
                color = Color.Gray,
                modifier = Modifier.weight(0.95f)
            )
            SignedLotsCell(rec.foreignNetLots, Modifier.weight(1f))
            SignedLotsCell(rec.trustNetLots, Modifier.weight(0.9f))
            SignedLotsCell(rec.dealerNetLots, Modifier.weight(0.9f))
            SignedLotsCell(rec.totalNetLots, Modifier.weight(1.05f), bold = true)
            Text(
                text = rec.foreignHoldPercent?.let { "${formatAfterHoursDecimal1(it)}%" } ?: "-",
                fontSize = 11.sp,
                textAlign = TextAlign.End,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(0.9f)
            )
        }
    }
}

@Composable
private fun MainForceInlineContent(
    days: List<MainForceDayRecord>,
    sum20Days: Long,
    totalDaysCount: Int
) {
    if (days.isEmpty()) {
        Text(
            text = "目前無主力進出資料",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        return
    }

    val sum5Days = days.sumOf { it.netLots }

    // 5-day & 20-day cumulative summary strip
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "近 5 日主力累計",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${formatSignedLots(sum5Days)} 張",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = signedTwColor(sum5Days)
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "近 ${totalDaysCount.coerceAtLeast(1)} 日主力累計",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${formatSignedLots(sum20Days)} 張",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = signedTwColor(sum20Days)
            )
        }
    }

    // Table header
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TableHeaderCell("日期", Modifier.weight(0.9f), TextAlign.Start)
        TableHeaderCell("主力增減（張）", Modifier.weight(1.4f), TextAlign.End)
        TableHeaderCell("收盤", Modifier.weight(0.9f), TextAlign.End)
        TableHeaderCell("漲跌幅", Modifier.weight(1f), TextAlign.End)
    }

    val maxAbs = days.maxOfOrNull { abs(it.netLots) }?.coerceAtLeast(1L) ?: 1L
    days.forEach { rec ->
        val barFrac = (abs(rec.netLots).toFloat() / maxAbs.toFloat()).coerceIn(0.04f, 1f)
        val barColor = signedTwColor(rec.netLots)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatShortDate(rec.date),
                fontSize = 12.sp,
                color = Color.Gray,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.9f)
            )
            Box(
                modifier = Modifier
                    .weight(1.4f)
                    .height(22.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barFrac * 0.85f)
                        .fillMaxHeight()
                        .background(barColor.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                )
                Text(
                    text = formatSignedLots(rec.netLots),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = barColor,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            Text(
                text = rec.closePrice?.let { formatPriceText(it) } ?: "-",
                fontSize = 12.sp,
                textAlign = TextAlign.End,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.9f)
            )
            Text(
                text = rec.changePercent?.let { formatSignedPercent(it) } ?: "-",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.End,
                color = rec.changePercent?.let { signedDoubleTwColor(it) } ?: Color.Gray,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MarginShortInlineContent(days: List<MarginShortDayRecord>) {
    if (days.isEmpty()) {
        Text(
            text = "目前無融資融券資料（可能為不開放信用交易或暫無更新）",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        return
    }

    val latest = days.first()
    val marginSum5 = days.sumOf { it.marginChangeLots }
    val shortSum5 = days.sumOf { it.shortChangeLots }

    // Latest balance & 5-day change highlight strip
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "最新 (${formatShortDate(latest.date)}) 資券餘額",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val ratioParts = buildList {
                latest.shortMarginRatioPercent?.let { add("券資比 ${formatAfterHoursDecimal1(it)}%") }
                latest.marginUsagePercent?.let { add("使用率 ${formatAfterHoursDecimal1(it)}%") }
            }
            if (ratioParts.isNotEmpty()) {
                Text(
                    text = ratioParts.joinToString(" · "),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "融資餘額 / 增減",
                    fontSize = 10.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "${formatWithCommas(latest.marginBalanceLots)}張",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "(${formatSignedLots(latest.marginChangeLots)})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = signedTwColor(latest.marginChangeLots),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = "近${days.size}日 ${formatSignedLots(marginSum5)}張",
                    fontSize = 10.sp,
                    color = signedTwColor(marginSum5),
                    maxLines = 1,
                    softWrap = false
                )
            }
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    text = "融券餘額 / 增減",
                    fontSize = 10.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "${formatWithCommas(latest.shortBalanceLots)}張",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "(${formatSignedLots(latest.shortChangeLots)})",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = signedTwColor(latest.shortChangeLots),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = "近${days.size}日 ${formatSignedLots(shortSum5)}張",
                    fontSize = 10.sp,
                    color = signedTwColor(shortSum5),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    // Compact 5-day table header
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TableHeaderCell("日期", Modifier.weight(0.85f), TextAlign.Start)
        TableHeaderCell("融資增減", Modifier.weight(0.95f), TextAlign.End)
        TableHeaderCell("融資餘額", Modifier.weight(1.05f), TextAlign.End)
        TableHeaderCell("融券增減", Modifier.weight(0.9f), TextAlign.End)
        TableHeaderCell("融券餘額", Modifier.weight(0.95f), TextAlign.End)
    }

    days.forEach { rec ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatShortDate(rec.date),
                fontSize = 11.sp,
                color = Color.Gray,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.85f)
            )
            SignedLotsCell(rec.marginChangeLots, Modifier.weight(0.95f), bold = true)
            Text(
                text = formatWithCommas(rec.marginBalanceLots),
                fontSize = 11.sp,
                textAlign = TextAlign.End,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1.05f)
            )
            SignedLotsCell(rec.shortChangeLots, Modifier.weight(0.9f), bold = true)
            Text(
                text = formatWithCommas(rec.shortBalanceLots),
                fontSize = 11.sp,
                textAlign = TextAlign.End,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(0.95f)
            )
        }
    }
}

@Composable
private fun BrokersInlineContent(
    brokers: List<BrokerTradeRecord>,
    totalVolumeLots: Long
) {
    if (brokers.isEmpty()) {
        Text(
            text = "目前無券商進出資料",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        return
    }

    if (totalVolumeLots > 0L) {
        Text(
            text = "當日總成交量：${formatWithCommas(totalVolumeLots)} 張（佔比 = (買進+賣出) ÷ (2×總量)）",
            fontSize = 11.sp,
            color = Color.Gray
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TableHeaderCell("券商", Modifier.weight(1.5f), TextAlign.Start)
        TableHeaderCell("買進", Modifier.weight(0.85f), TextAlign.End)
        TableHeaderCell("賣出", Modifier.weight(0.85f), TextAlign.End)
        TableHeaderCell("佔比重", Modifier.weight(0.95f), TextAlign.End)
    }

    val maxShare = brokers.maxOfOrNull { it.volumeSharePercent }?.coerceAtLeast(0.01) ?: 1.0
    brokers.forEach { broker ->
        val shareFrac = (broker.volumeSharePercent / maxShare).toFloat().coerceIn(0.05f, 1f)
        val netColor = signedTwColor(broker.netLots)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1.5f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "${broker.rank}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .width(18.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(4.dp))
                            .padding(vertical = 1.dp)
                    )
                    Text(
                        text = broker.brokerName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatWithCommas(broker.buyLots),
                    fontSize = 12.sp,
                    color = TwRed,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.85f)
                )
                Text(
                    text = formatWithCommas(broker.sellLots),
                    fontSize = 12.sp,
                    color = TwGreen,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.85f)
                )
                Text(
                    text = "${formatTwoDecimals(broker.volumeSharePercent)}%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.95f)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(shareFrac)
                        .fillMaxHeight()
                        .background(netColor.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                )
            }
        }
    }
}

@Composable
private fun CalendarInlineContent(events: List<StockCalendarEvent>) {
    if (events.isEmpty()) {
        Text(
            text = "目前無股東會／除權息／現金增資行事曆紀錄",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(vertical = 6.dp)
        )
        return
    }

    events.forEach { ev ->
        CalendarEventRowCard(ev)
    }
}

@Composable
internal fun CalendarEventRowCard(ev: StockCalendarEvent) {
    val badgeColor = calendarBadgeColor(ev.category)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .background(badgeColor.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Text(
                text = ev.category.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = badgeColor
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = ev.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = ev.date.replace("-", "/"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (ev.detail.isNotBlank()) {
                Text(
                    text = ev.detail,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun TableHeaderCell(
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
private fun SignedLotsCell(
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

internal fun calendarBadgeColor(category: CalendarEventCategory): Color = when (category) {
    CalendarEventCategory.SHAREHOLDERS_MEETING -> Color(0xFF1E88E5)
    CalendarEventCategory.EX_DIVIDEND -> Color(0xFFE53935)
    CalendarEventCategory.EX_RIGHTS -> Color(0xFFFB8C00)
    CalendarEventCategory.CASH_INCREASE_EX_RIGHTS -> Color(0xFF8E24AA)
    CalendarEventCategory.CASH_INCREASE_PAYMENT -> Color(0xFF00897B)
    CalendarEventCategory.CASH_INCREASE_LISTING -> Color(0xFF3949AB)
    CalendarEventCategory.EX_RIGHTS_LISTING -> Color(0xFFD81B60)
}

internal fun signedTwColor(value: Long): Color = when {
    value > 0L -> TwRed
    value < 0L -> TwGreen
    else -> Color.Gray
}

internal fun signedDoubleTwColor(value: Double): Color = when {
    value > 0.0001 -> TwRed
    value < -0.0001 -> TwGreen
    else -> Color.Gray
}

internal fun formatShortDate(isoDate: String): String {
    return if (isoDate.length >= 10) isoDate.substring(5, 10).replace("-", "/") else isoDate
}

internal fun formatSignedLots(value: Long): String {
    return when {
        value > 0L -> "+${formatWithCommas(value)}"
        value < 0L -> formatWithCommas(value)
        else -> "0"
    }
}

internal fun formatCompactLots(value: Long): String = formatWithCommas(value)

internal fun formatAfterHoursDecimal1(value: Double): String {
    val scaled = (value * 10.0).roundToLong()
    val sign = if (scaled < 0) "-" else ""
    val a = abs(scaled)
    return "$sign${a / 10}.${a % 10}"
}

internal fun formatTwoDecimals(value: Double): String {
    val scaled = (value * 100.0).roundToLong()
    val sign = if (scaled < 0) "-" else ""
    val a = abs(scaled)
    val frac = a % 100
    val fracStr = if (frac < 10) "0$frac" else "$frac"
    return "$sign${a / 100}.$fracStr"
}

internal fun formatSignedPercent(value: Double): String {
    val sign = if (value > 0.0001) "+" else ""
    return "$sign${formatTwoDecimals(value)}%"
}
