package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

private val VwapLineColor = Color(0xFFFB8C00)
private val NeutralPriceLineColor = Color(0xFF1976D2)
private val IntradaySupportLineColor = Color(0xFF00897B)
private val IntradayResistanceLineColor = Color(0xFFD84315)
private val OvernightLineColor = Color(0xFF7E57C2)
private val PreMarketShadeColor = Color(0xFF5C6BC0).copy(alpha = 0.07f)
private val PostMarketShadeColor = Color(0xFF7E57C2).copy(alpha = 0.08f)

private const val US_EXTENDED_PRE_END_FRAC = 330f / 960f   // 09:30 on 04:00..20:00
private const val US_EXTENDED_POST_START_FRAC = 720f / 960f // 16:00 on 04:00..20:00

internal const val INTRADAY_SR_NEAR_THRESHOLD_PCT = 5.0

internal enum class IntradaySrDisplayMode(val code: String, val label: String) {
    OFF("off", "關"),
    NEAR("near", "近距"),
    ALL("all", "全顯");

    companion object {
        fun fromCode(code: String?): IntradaySrDisplayMode =
            entries.firstOrNull { it.code == code } ?: NEAR
    }
}

internal data class FilteredIntradaySr(
    val support: NearestSrLevel?,
    val resistance: NearestSrLevel?,
    val hiddenSupportFar: Boolean,
    val hiddenResistanceFar: Boolean
)

internal fun filterIntradaySrLevels(
    nearestSupport: NearestSrLevel?,
    nearestResistance: NearestSrLevel?,
    anchorPrice: Double,
    mode: IntradaySrDisplayMode,
    nearThresholdPct: Double = INTRADAY_SR_NEAR_THRESHOLD_PCT
): FilteredIntradaySr {
    val validSup = nearestSupport?.takeIf { it.zone.center > 0.0 }
    val validRes = nearestResistance?.takeIf { it.zone.center > 0.0 }
    return when (mode) {
        IntradaySrDisplayMode.OFF -> FilteredIntradaySr(
            support = null,
            resistance = null,
            hiddenSupportFar = false,
            hiddenResistanceFar = false
        )
        IntradaySrDisplayMode.ALL -> FilteredIntradaySr(
            support = validSup,
            resistance = validRes,
            hiddenSupportFar = false,
            hiddenResistanceFar = false
        )
        IntradaySrDisplayMode.NEAR -> {
            if (anchorPrice <= 0.0) {
                FilteredIntradaySr(
                    support = validSup,
                    resistance = validRes,
                    hiddenSupportFar = false,
                    hiddenResistanceFar = false
                )
            } else {
                val supPct = validSup?.let { abs((it.zone.center - anchorPrice) / anchorPrice) * 100.0 }
                val resPct = validRes?.let { abs((it.zone.center - anchorPrice) / anchorPrice) * 100.0 }
                val showSup = validSup != null && supPct != null && supPct <= nearThresholdPct
                val showRes = validRes != null && resPct != null && resPct <= nearThresholdPct
                FilteredIntradaySr(
                    support = if (showSup) validSup else null,
                    resistance = if (showRes) validRes else null,
                    hiddenSupportFar = validSup != null && !showSup,
                    hiddenResistanceFar = validRes != null && !showRes
                )
            }
        }
    }
}

@Composable
internal fun IntradayPriceVwapChartCard(
    symbol: String,
    points: List<IntradayPoint>,
    referencePrice: Double?,
    currentPrice: Double? = null,
    officialAvgPrice: Double? = null,
    liveTimeLabel: String? = null,
    nearestSupport: NearestSrLevel? = null,
    nearestResistance: NearestSrLevel? = null,
    srDisplayMode: IntradaySrDisplayMode = IntradaySrDisplayMode.NEAR,
    onSelectSrDisplayMode: (IntradaySrDisplayMode) -> Unit = {},
    showUsExtended: Boolean = true,
    onSelectShowUsExtended: (Boolean) -> Unit = {},
    extendedSessionLabel: String? = null,
    extendedPrice: Double? = null,
    extendedChange: Double? = null,
    extendedPercentChange: Double? = null,
    overnightTrackHigh: Double? = null,
    overnightTrackLow: Double? = null,
    overnightTrackCount: Int = 0,
    isTwMarket: Boolean,
    isLoading: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    val preparedPoints = remember(
        points,
        currentPrice,
        officialAvgPrice,
        liveTimeLabel,
        isTwMarket,
        showUsExtended
    ) {
        if (isTwMarket) {
            syncIntradayPointsWithLiveQuote(
                points = points,
                livePrice = currentPrice,
                officialAvgPrice = officialAvgPrice,
                liveTimeLabel = liveTimeLabel,
                isTwMarket = true
            )
        } else if (!showUsExtended) {
            val regularOnly = points.filter { it.session == IntradaySession.REGULAR }
            val recomputed = recomputeIntradayVwap(regularOnly)
            syncIntradayPointsWithLiveQuote(
                points = recomputed,
                livePrice = currentPrice,
                officialAvgPrice = null,
                liveTimeLabel = liveTimeLabel,
                isTwMarket = false
            )
        } else {
            val hasNonRegular = points.any { it.session != IntradaySession.REGULAR }
            if (hasNonRegular) {
                points
            } else {
                syncIntradayPointsWithLiveQuote(
                    points = points,
                    livePrice = currentPrice,
                    officialAvgPrice = officialAvgPrice,
                    liveTimeLabel = liveTimeLabel,
                    isTwMarket = false
                )
            }
        }
    }
    val hasUsPreOrPostPoints = remember(points, isTwMarket) {
        !isTwMarket && points.any { it.session != IntradaySession.REGULAR }
    }
    IntradayPriceVwapChartCardBody(
        symbol = symbol,
        points = preparedPoints,
        hasAnyRawPoints = points.isNotEmpty(),
        hasUsPreOrPostPoints = hasUsPreOrPostPoints,
        referencePrice = referencePrice,
        nearestSupport = nearestSupport,
        nearestResistance = nearestResistance,
        srDisplayMode = srDisplayMode,
        onSelectSrDisplayMode = onSelectSrDisplayMode,
        showUsExtended = showUsExtended,
        onSelectShowUsExtended = onSelectShowUsExtended,
        extendedSessionLabel = extendedSessionLabel,
        extendedPrice = extendedPrice,
        extendedChange = extendedChange,
        extendedPercentChange = extendedPercentChange,
        overnightTrackHigh = overnightTrackHigh,
        overnightTrackLow = overnightTrackLow,
        overnightTrackCount = overnightTrackCount,
        isTwMarket = isTwMarket,
        isLoading = isLoading,
        isExpanded = isExpanded,
        onToggleExpanded = onToggleExpanded
    )
}

@Composable
private fun IntradayPriceVwapChartCardBody(
    symbol: String,
    points: List<IntradayPoint>,
    hasAnyRawPoints: Boolean,
    hasUsPreOrPostPoints: Boolean,
    referencePrice: Double?,
    nearestSupport: NearestSrLevel?,
    nearestResistance: NearestSrLevel?,
    srDisplayMode: IntradaySrDisplayMode,
    onSelectSrDisplayMode: (IntradaySrDisplayMode) -> Unit,
    showUsExtended: Boolean,
    onSelectShowUsExtended: (Boolean) -> Unit,
    extendedSessionLabel: String?,
    extendedPrice: Double?,
    extendedChange: Double?,
    extendedPercentChange: Double?,
    overnightTrackHigh: Double?,
    overnightTrackLow: Double?,
    overnightTrackCount: Int,
    isTwMarket: Boolean,
    isLoading: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    var selectedIndex by remember(symbol, showUsExtended) { mutableStateOf<Int?>(null) }
    var chartWidthPx by remember { mutableStateOf(1f) }

    // Keep selectedIndex in bounds when new points arrive
    LaunchedEffect(points.size) {
        val sel = selectedIndex
        if (sel != null && sel >= points.size) {
            selectedIndex = null
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val subtitle = when {
                !isExpanded -> "點擊展開"
                points.isNotEmpty() || hasAnyRawPoints -> "收折"
                else -> "今日分時"
            }
            CollapsibleSectionHeader(
                title = "今日走勢與均價",
                subtitle = subtitle,
                isExpanded = isExpanded,
                onToggle = onToggleExpanded
            )

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!isTwMarket && (hasAnyRawPoints || extendedPrice != null)) {
                        // US Trading Session Mode Toggle: 盤中 / 含盤前後
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "美股時段",
                                fontSize = 11.5.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                softWrap = false
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(false to "盤中", true to "含盤前後").forEach { (extOption, label) ->
                                    val selected = showUsExtended == extOption
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                            )
                                            .clickable { onSelectShowUsExtended(extOption) }
                                            .padding(horizontal = 10.dp, vertical = 2.5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Live Overnight Strip (when US market is currently in Overnight 20:00-04:00 ET)
                    if (!isTwMarket &&
                        extendedSessionLabel == UsExtendedSession.OVERNIGHT.label &&
                        extendedPrice != null && extendedPrice > 0.0 &&
                        extendedChange != null && extendedPercentChange != null
                    ) {
                        val isOvernightUp = extendedChange >= 0.0
                        val isOvernightFlat = abs(extendedChange) < 0.005
                        val overnightColor = if (isOvernightFlat) {
                            MaterialTheme.colorScheme.onSurface
                        } else if (isOvernightUp) {
                            Color(0xFF4CAF50)
                        } else {
                            Color(0xFFF44336)
                        }
                        val ovSign = if (extendedChange > 0.0001) "+" else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(OvernightLineColor.copy(alpha = 0.10f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "夜盤即時",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OvernightLineColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "$${formatPriceText(extendedPrice)}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = overnightColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "$ovSign${formatPriceText(extendedChange)} ($ovSign${formatPriceText(extendedPercentChange)}%)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = overnightColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            val trackText = if (overnightTrackCount >= 2 && overnightTrackHigh != null && overnightTrackLow != null) {
                                "區間 ${formatPriceText(overnightTrackLow)}~${formatPriceText(overnightTrackHigh)}"
                            } else {
                                "較收盤"
                            }
                            Text(
                                text = trackText,
                                fontSize = 10.5.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (isLoading && points.isEmpty() && !hasAnyRawPoints) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    } else if (points.isEmpty()) {
                        if (!isTwMarket && !showUsExtended && hasAnyRawPoints) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "美股尚未開盤（09:30 ET），目前僅有盤前走勢",
                                    fontSize = 12.5.sp,
                                    color = Color.Gray,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { onSelectShowUsExtended(true) }) {
                                    Text("切換含盤前後", fontSize = 12.sp)
                                }
                            }
                        } else {
                            Text(
                                text = "目前尚無今日分時走勢資料",
                                fontSize = 13.sp,
                                color = Color.Gray
                            )
                        }
                    } else {
                        val activeIdx = selectedIndex?.coerceIn(0, points.lastIndex) ?: points.lastIndex
                        val activePoint = points[activeIdx]
                        val ref = referencePrice?.takeIf { it > 0.0 }
                        val latestPoint = points.last()
                        val anchorPrice = latestPoint.price.takeIf { it > 0.0 } ?: ref ?: 0.0
                        val filteredSr = filterIntradaySrLevels(
                            nearestSupport = nearestSupport,
                            nearestResistance = nearestResistance,
                            anchorPrice = anchorPrice,
                            mode = srDisplayMode
                        )
                        val nearSupportLevel = filteredSr.support
                        val nearResistanceLevel = filteredSr.resistance
                        val shortSupport = nearSupportLevel?.zone?.center
                        val shortResistance = nearResistanceLevel?.zone?.center
                        val overnightLinePrice = if (!isTwMarket &&
                            showUsExtended &&
                            extendedSessionLabel == UsExtendedSession.OVERNIGHT.label &&
                            extendedPrice != null && extendedPrice > 0.0 &&
                            (anchorPrice <= 0.0 || abs((extendedPrice - anchorPrice) / anchorPrice) * 100.0 <= 8.0)
                        ) {
                            extendedPrice
                        } else {
                            null
                        }

                        // Support/Resistance line display mode selector (關 / 近距 ±5% / 全顯)
                        val farHintText = when {
                            filteredSr.hiddenResistanceFar && filteredSr.hiddenSupportFar -> "支/壓>5%已略"
                            filteredSr.hiddenResistanceFar -> "壓>5%已略"
                            filteredSr.hiddenSupportFar -> "支>5%已略"
                            else -> null
                        }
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
                                    text = "支撐壓力線",
                                    fontSize = 11.5.sp,
                                    color = Color.Gray,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (farHintText != null) {
                                    Text(
                                        text = "($farHintText)",
                                        fontSize = 10.5.sp,
                                        color = Color.Gray.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IntradaySrDisplayMode.entries.forEach { modeOption ->
                                    val selected = srDisplayMode == modeOption
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                                            )
                                            .clickable { onSelectSrDisplayMode(modeOption) }
                                            .padding(horizontal = 9.dp, vertical = 2.5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = modeOption.label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }

                        val upColor = if (isTwMarket) Color(0xFFE53935) else Color(0xFF4CAF50)
                        val downColor = if (isTwMarket) Color(0xFF2E7D32) else Color(0xFFF44336)
                        val priceLineColor = when {
                            ref == null -> NeutralPriceLineColor
                            latestPoint.price > ref + 0.0001 -> upColor
                            latestPoint.price < ref - 0.0001 -> downColor
                            else -> NeutralPriceLineColor
                        }
                        val activePriceColor = when {
                            ref == null -> MaterialTheme.colorScheme.onSurface
                            activePoint.price > ref + 0.0001 -> upColor
                            activePoint.price < ref - 0.0001 -> downColor
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        // Compute X-axis fractions (session-mapped for TW, US Regular, or US Extended 04:00-20:00)
                        val useUsExtendedAxis = !isTwMarket && showUsExtended && hasUsPreOrPostPoints
                        val xFractions = remember(points, isTwMarket, useUsExtendedAxis) {
                            computeIntradayXFractions(
                                points = points,
                                isTwMarket = isTwMarket,
                                extendedUs = useUsExtendedAxis
                            )
                        }
                        val isSessionMapped = xFractions.isSessionMapped
                        val isUsExtendedMapped = xFractions.isUsExtendedMapped
                        val fractions = xFractions.fractions

                        // Interactive Header & Legend Row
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
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (selectedIndex != null) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ) {
                                    val sessionTagPrefix = if (!isTwMarket && showUsExtended) {
                                        "${activePoint.session.label} "
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = if (selectedIndex != null) {
                                            "$sessionTagPrefix${activePoint.timeLabel}"
                                        } else {
                                            "最新 $sessionTagPrefix${activePoint.timeLabel}"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selectedIndex != null) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                if (selectedIndex != null) {
                                    Text(
                                        text = "清除",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable { selectedIndex = null }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IntradayLegendItem(color = priceLineColor, label = "股價")
                                IntradayLegendItem(color = VwapLineColor, label = "均價")
                                if (ref != null) {
                                    IntradayLegendItem(color = Color.Gray, label = "平盤")
                                }
                                if (overnightLinePrice != null) {
                                    IntradayLegendItem(color = OvernightLineColor, label = "夜盤")
                                }
                                if (nearResistanceLevel != null) {
                                    IntradayLegendItem(
                                        color = IntradayResistanceLineColor,
                                        label = "壓(${nearResistanceLevel.shortTag})"
                                    )
                                }
                                if (nearSupportLevel != null) {
                                    IntradayLegendItem(
                                        color = IntradaySupportLineColor,
                                        label = "支(${nearSupportLevel.shortTag})"
                                    )
                                }
                            }
                        }

                        // Compact single-line Readout Strip (股價 / 均價 / 漲跌幅 / 成交量)
                        val activePctText = if (ref != null) {
                            val pct = ((activePoint.price - ref) / ref) * 100.0
                            val sign = if (pct > 0.0001) "+" else ""
                            "$sign${formatIntradayPercent(pct)}"
                        } else {
                            null
                        }
                        val volUnit = if (isTwMarket) "張" else "股"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "價 ${formatPriceText(activePoint.price)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = activePriceColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (activePctText != null) {
                                    Text(
                                        text = activePctText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = activePriceColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Text(
                                text = "均 ${formatPriceText(activePoint.vwap)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = VwapLineColor,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "量 ${formatVolumeText(activePoint.volume, isTwMarket)}$volUnit",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        // Price range calculation (includes price, VWAP, referencePrice, and short-term S1/R1)
                        var minVal = Double.POSITIVE_INFINITY
                        var maxVal = Double.NEGATIVE_INFINITY
                        for (pt in points) {
                            minVal = min(minVal, min(pt.price, pt.vwap))
                            maxVal = max(maxVal, max(pt.price, pt.vwap))
                        }
                        if (ref != null) {
                            minVal = min(minVal, ref)
                            maxVal = max(maxVal, ref)
                        }
                        if (shortSupport != null) {
                            minVal = min(minVal, shortSupport)
                            maxVal = max(maxVal, shortSupport)
                        }
                        if (shortResistance != null) {
                            minVal = min(minVal, shortResistance)
                            maxVal = max(maxVal, shortResistance)
                        }
                        if (overnightLinePrice != null) {
                            minVal = min(minVal, overnightLinePrice)
                            maxVal = max(maxVal, overnightLinePrice)
                        }
                        val rawSpan = maxVal - minVal
                        val pad = if (rawSpan > 0.0001) rawSpan * 0.08 else max(maxVal * 0.005, 0.5)
                        val yMin = minVal - pad
                        val yMax = maxVal + pad
                        val ySpan = (yMax - yMin).coerceAtLeast(0.0001)

                        val maxVolume = points.maxOfOrNull { it.volume }?.coerceAtLeast(1.0) ?: 1.0
                        val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        val crosshairColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)

                        val latestFractionsState = rememberUpdatedState(fractions)

                        // Combined Interactive Chart Area (Price + VWAP on top, Volume bars below)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { size ->
                                    if (size.width > 0) chartWidthPx = size.width.toFloat()
                                }
                                .pointerInput(symbol) {
                                    detectTapGestures { offset ->
                                        val fracs = latestFractionsState.value
                                        if (fracs.isNotEmpty() && chartWidthPx > 0f) {
                                            val touchFrac = (offset.x / chartWidthPx).coerceIn(0f, 1f)
                                            selectedIndex = findNearestIndexByFraction(fracs, touchFrac)
                                        }
                                    }
                                }
                                .pointerInput(symbol) {
                                    detectHorizontalDragGestures(
                                        onDragStart = { offset ->
                                            val fracs = latestFractionsState.value
                                            if (fracs.isNotEmpty() && chartWidthPx > 0f) {
                                                val touchFrac = (offset.x / chartWidthPx).coerceIn(0f, 1f)
                                                selectedIndex = findNearestIndexByFraction(fracs, touchFrac)
                                            }
                                        },
                                        onHorizontalDrag = { change, _ ->
                                            change.consume()
                                            val fracs = latestFractionsState.value
                                            if (fracs.isNotEmpty() && chartWidthPx > 0f) {
                                                val touchFrac = (change.position.x / chartWidthPx).coerceIn(0f, 1f)
                                                selectedIndex = findNearestIndexByFraction(fracs, touchFrac)
                                            }
                                        }
                                    )
                                },
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Upper Panel: Price + VWAP Line Chart
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    val topPad = 8.dp.toPx()
                                    val bottomPad = 8.dp.toPx()
                                    val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)

                                    fun mapY(value: Double): Float {
                                        val norm = ((value - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
                                        return topPad + plotH * (1f - norm)
                                    }

                                    // Shaded Pre-market (04:00-09:30) and Post-market (16:00-20:00) zones for US Extended mode
                                    if (isUsExtendedMapped) {
                                        val preEndX = US_EXTENDED_PRE_END_FRAC * w
                                        val postStartX = US_EXTENDED_POST_START_FRAC * w
                                        drawRect(
                                            color = PreMarketShadeColor,
                                            topLeft = Offset(0f, 0f),
                                            size = Size(preEndX, h)
                                        )
                                        drawRect(
                                            color = PostMarketShadeColor,
                                            topLeft = Offset(postStartX, 0f),
                                            size = Size((w - postStartX).coerceAtLeast(0f), h)
                                        )
                                        val dividerEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                        drawLine(
                                            color = gridColor.copy(alpha = 0.75f),
                                            start = Offset(preEndX, 0f),
                                            end = Offset(preEndX, h),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = dividerEffect
                                        )
                                        drawLine(
                                            color = gridColor.copy(alpha = 0.75f),
                                            start = Offset(postStartX, 0f),
                                            end = Offset(postStartX, h),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = dividerEffect
                                        )
                                    }

                                    // Horizontal subtle grid lines (top, mid, bottom)
                                    listOf(0f, 0.5f, 1f).forEach { ratio ->
                                        val gy = topPad + plotH * ratio
                                        drawLine(
                                            color = gridColor,
                                            start = Offset(0f, gy),
                                            end = Offset(w, gy),
                                            strokeWidth = 1f
                                        )
                                    }

                                    // Reference price (平盤線 / 昨收) dashed line
                                    if (ref != null) {
                                        val refY = mapY(ref)
                                        drawLine(
                                            color = Color.Gray.copy(alpha = 0.75f),
                                            start = Offset(0f, refY),
                                            end = Offset(w, refY),
                                            strokeWidth = 1.2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                        )
                                    }

                                    // Overnight live price reference line (when US overnight is active)
                                    if (overnightLinePrice != null) {
                                        val ovY = mapY(overnightLinePrice)
                                        drawLine(
                                            color = OvernightLineColor.copy(alpha = 0.85f),
                                            start = Offset(0f, ovY),
                                            end = Offset(w, ovY),
                                            strokeWidth = 1.2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                                        )
                                    }

                                    // Short-term Resistance line (短期壓力線 R1)
                                    if (shortResistance != null) {
                                        val resY = mapY(shortResistance)
                                        drawLine(
                                            color = IntradayResistanceLineColor.copy(alpha = 0.80f),
                                            start = Offset(0f, resY),
                                            end = Offset(w, resY),
                                            strokeWidth = 1.2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                                        )
                                    }

                                    // Short-term Support line (短期支撐線 S1)
                                    if (shortSupport != null) {
                                        val supY = mapY(shortSupport)
                                        drawLine(
                                            color = IntradaySupportLineColor.copy(alpha = 0.80f),
                                            start = Offset(0f, supY),
                                            end = Offset(w, supY),
                                            strokeWidth = 1.2.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                                        )
                                    }

                                    // Build Price line, Area fill, and VWAP line
                                    if (points.size == 1) {
                                        val cx = fractions[0] * w
                                        val py = mapY(points[0].price)
                                        val vy = mapY(points[0].vwap)
                                        drawCircle(color = priceLineColor, radius = 3.5.dp.toPx(), center = Offset(cx, py))
                                        drawCircle(color = VwapLineColor, radius = 3.dp.toPx(), center = Offset(cx, vy))
                                    } else {
                                        val pricePath = Path()
                                        val fillPath = Path()
                                        val vwapPath = Path()

                                        points.forEachIndexed { idx, pt ->
                                            val x = fractions[idx] * w
                                            val py = mapY(pt.price)
                                            val vy = mapY(pt.vwap)
                                            if (idx == 0) {
                                                pricePath.moveTo(x, py)
                                                fillPath.moveTo(x, topPad + plotH)
                                                fillPath.lineTo(x, py)
                                                vwapPath.moveTo(x, vy)
                                            } else {
                                                pricePath.lineTo(x, py)
                                                fillPath.lineTo(x, py)
                                                vwapPath.lineTo(x, vy)
                                            }
                                        }
                                        val lastX = fractions.last() * w
                                        fillPath.lineTo(lastX, topPad + plotH)
                                        fillPath.close()

                                        drawPath(
                                            path = fillPath,
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    priceLineColor.copy(alpha = 0.22f),
                                                    priceLineColor.copy(alpha = 0.01f)
                                                ),
                                                startY = topPad,
                                                endY = topPad + plotH
                                            )
                                        )

                                        drawPath(
                                            path = pricePath,
                                            color = priceLineColor,
                                            style = Stroke(
                                                width = 2.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )

                                        drawPath(
                                            path = vwapPath,
                                            color = VwapLineColor,
                                            style = Stroke(
                                                width = 1.6.dp.toPx(),
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    }

                                    // Crosshair & highlight dots when a point is selected
                                    val sel = selectedIndex
                                    if (sel != null && sel in points.indices) {
                                        val cx = fractions[sel] * w
                                        val pt = points[sel]
                                        val py = mapY(pt.price)
                                        val vy = mapY(pt.vwap)
                                        drawLine(
                                            color = crosshairColor,
                                            start = Offset(cx, 0f),
                                            end = Offset(cx, h),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                                        )
                                        drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = Offset(cx, py))
                                        drawCircle(color = priceLineColor, radius = 3.2.dp.toPx(), center = Offset(cx, py))
                                        drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(cx, vy))
                                        drawCircle(color = VwapLineColor, radius = 2.8.dp.toPx(), center = Offset(cx, vy))
                                    }
                                }

                                // Y-axis High / Low labels overlaid subtly on the left
                                Text(
                                    text = formatPriceText(maxVal),
                                    fontSize = 10.sp,
                                    color = Color.Gray,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                                        .padding(horizontal = 3.dp, vertical = 1.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = formatPriceText(minVal),
                                    fontSize = 10.sp,
                                    color = Color.Gray,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                                        .padding(horizontal = 3.dp, vertical = 1.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )

                                // Right-edge inline labels for Resistance, Support, and Overnight lines
                                fun labelTopDpFor(price: Double): Float {
                                    val norm = ((price - yMin) / ySpan).toFloat().coerceIn(0f, 1f)
                                    val centerDp = 8f + 154f * (1f - norm)
                                    return (centerDp - 8f).coerceIn(0f, 152f)
                                }
                                data class RightEdgeTag(
                                    val text: String,
                                    val color: Color,
                                    var topDp: Float
                                )
                                val rightTags = buildList {
                                    if (nearResistanceLevel != null && shortResistance != null) {
                                        add(
                                            RightEdgeTag(
                                                text = "壓(${nearResistanceLevel.shortTag}) ${formatPriceText(shortResistance)}",
                                                color = IntradayResistanceLineColor,
                                                topDp = labelTopDpFor(shortResistance)
                                            )
                                        )
                                    }
                                    if (overnightLinePrice != null) {
                                        add(
                                            RightEdgeTag(
                                                text = "夜盤 ${formatPriceText(overnightLinePrice)}",
                                                color = OvernightLineColor,
                                                topDp = labelTopDpFor(overnightLinePrice)
                                            )
                                        )
                                    }
                                    if (nearSupportLevel != null && shortSupport != null) {
                                        add(
                                            RightEdgeTag(
                                                text = "支(${nearSupportLevel.shortTag}) ${formatPriceText(shortSupport)}",
                                                color = IntradaySupportLineColor,
                                                topDp = labelTopDpFor(shortSupport)
                                            )
                                        )
                                    }
                                }.sortedBy { it.topDp }
                                for (i in 1 until rightTags.size) {
                                    val minTop = rightTags[i - 1].topDp + 17f
                                    if (rightTags[i].topDp < minTop) {
                                        rightTags[i].topDp = minTop.coerceAtMost(152f)
                                    }
                                }
                                rightTags.forEach { tag ->
                                    Text(
                                        text = tag.text,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tag.color,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(y = tag.topDp.dp)
                                            .background(
                                                MaterialTheme.colorScheme.surface.copy(alpha = 0.84f),
                                                RoundedCornerShape(3.dp)
                                            )
                                            .padding(horizontal = 3.dp, vertical = 0.5.dp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                            // Lower Panel: Volume Bars
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    val topPad = 12.dp.toPx()
                                    val plotH = (h - topPad).coerceAtLeast(1f)

                                    if (isUsExtendedMapped) {
                                        val preEndX = US_EXTENDED_PRE_END_FRAC * w
                                        val postStartX = US_EXTENDED_POST_START_FRAC * w
                                        drawRect(color = PreMarketShadeColor, topLeft = Offset(0f, 0f), size = Size(preEndX, h))
                                        drawRect(color = PostMarketShadeColor, topLeft = Offset(postStartX, 0f), size = Size((w - postStartX).coerceAtLeast(0f), h))
                                    }

                                    // Compute bar width proportional to density
                                    val barSlot = if (isSessionMapped) {
                                        val expectedBars = when {
                                            isTwMarket -> 270f
                                            isUsExtendedMapped -> 960f
                                            else -> 390f
                                        }
                                        (w / expectedBars).coerceAtLeast(1.2.dp.toPx())
                                    } else {
                                        (w / points.size.coerceAtLeast(1)).coerceIn(1.5.dp.toPx(), 10.dp.toPx())
                                    }
                                    val barW = (barSlot * 0.72f).coerceIn(1.0.dp.toPx(), 8.dp.toPx())

                                    points.forEachIndexed { idx, pt ->
                                        val vol = pt.volume
                                        if (vol <= 0.0) return@forEachIndexed
                                        val prevPrice = if (idx > 0) points[idx - 1].price else (ref ?: pt.price)
                                        val isBarUp = pt.price >= prevPrice
                                        val baseColor = if (isBarUp) upColor else downColor
                                        val isHighlighted = selectedIndex == idx
                                        val alpha = when {
                                            selectedIndex == null -> 0.65f
                                            isHighlighted -> 1.0f
                                            else -> 0.35f
                                        }
                                        val cx = fractions[idx] * w
                                        val barH = ((vol / maxVolume).toFloat().coerceIn(0f, 1f) * plotH)
                                            .coerceAtLeast(1.5.dp.toPx())
                                        drawRect(
                                            color = baseColor.copy(alpha = alpha),
                                            topLeft = Offset((cx - barW / 2f).coerceIn(0f, w - barW), h - barH),
                                            size = Size(barW, barH)
                                        )
                                    }

                                    // Synced vertical crosshair in Volume Panel
                                    val sel = selectedIndex
                                    if (sel != null && sel in points.indices) {
                                        val cx = fractions[sel] * w
                                        drawLine(
                                            color = crosshairColor,
                                            start = Offset(cx, 0f),
                                            end = Offset(cx, h),
                                            strokeWidth = 1.dp.toPx(),
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                                        )
                                    }
                                }

                                Text(
                                    text = "成交量 (高 ${formatVolumeText(maxVolume, isTwMarket)}$volUnit)",
                                    fontSize = 10.sp,
                                    color = Color.Gray,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(horizontal = 2.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            // X-Axis Time Labels
                            if (isUsExtendedMapped) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "盤前 04:00",
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF5C6BC0),
                                        modifier = Modifier.weight(0.344f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "盤中 09:30",
                                        fontSize = 10.5.sp,
                                        color = Color.Gray,
                                        modifier = Modifier.weight(0.406f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Row(
                                        modifier = Modifier.weight(0.25f),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "16:00",
                                            fontSize = 10.5.sp,
                                            color = OvernightLineColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = "20:00",
                                            fontSize = 10.5.sp,
                                            color = OvernightLineColor,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            } else {
                                val (leftTime, midTime, rightTime) = when {
                                    isSessionMapped && isTwMarket -> Triple("09:00", "11:15", "13:30")
                                    isSessionMapped && !isTwMarket -> Triple("09:30", "12:45", "16:00")
                                    else -> Triple(
                                        points.first().timeLabel,
                                        if (points.size >= 3) points[points.size / 2].timeLabel else "",
                                        points.last().timeLabel
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = leftTime, fontSize = 11.sp, color = Color.Gray, maxLines = 1, softWrap = false)
                                    if (midTime.isNotEmpty()) {
                                        Text(text = midTime, fontSize = 11.sp, color = Color.Gray, maxLines = 1, softWrap = false)
                                    }
                                    Text(text = rightTime, fontSize = 11.sp, color = Color.Gray, maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        Text(
                            text = if (!isTwMarket && isUsExtendedMapped) {
                                "提示：美東時間（ET）顯示盤前 04:00～盤後 20:00；點擊或滑動可查看各分鐘價量"
                            } else {
                                "提示：點擊或左右滑動圖表可查看各分鐘股價、均價與成交量"
                            },
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IntradayLegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            fontSize = 10.5.sp,
            color = Color.Gray,
            maxLines = 1,
            softWrap = false
        )
    }
}

private data class IntradayXMapping(
    val fractions: List<Float>,
    val isSessionMapped: Boolean,
    val isUsExtendedMapped: Boolean = false
)

private fun recomputeIntradayVwap(points: List<IntradayPoint>): List<IntradayPoint> {
    if (points.isEmpty()) return points
    var cumPV = 0.0
    var cumV = 0.0
    var sumPrice = 0.0
    return points.mapIndexed { idx, pt ->
        sumPrice += pt.price
        if (pt.volume > 0.0) {
            cumPV += pt.price * pt.volume
            cumV += pt.volume
        }
        val vwap = if (cumV > 0.0) cumPV / cumV else sumPrice / (idx + 1)
        pt.copy(vwap = vwap)
    }
}

private fun parseHHmmToMinutes(timeLabel: String): Int? {
    val parts = timeLabel.split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h * 60 + m
}

internal fun syncIntradayPointsWithLiveQuote(
    points: List<IntradayPoint>,
    livePrice: Double?,
    officialAvgPrice: Double?,
    liveTimeLabel: String? = null,
    isTwMarket: Boolean = true
): List<IntradayPoint> {
    if (points.isEmpty()) return points
    val mutable = points.toMutableList()

    // 1. Align latest price with the top PriceSummaryCard live quote price
    if (livePrice != null && livePrice.isFinite() && livePrice > 0.0) {
        val last = mutable.last()
        val liveHHmm = liveTimeLabel?.trim()?.takeIf { it.length >= 5 }?.substring(0, 5)
        val liveMin = liveHHmm?.let { parseHHmmToMinutes(it) }
        val lastMin = parseHHmmToMinutes(last.timeLabel)
        val sessionStartMin = if (isTwMarket) 9 * 60 else 9 * 60 + 30
        val sessionEndMin = if (isTwMarket) 13 * 60 + 30 else 16 * 60

        val canAppendNewMinute = liveMin != null &&
            lastMin != null &&
            liveMin > lastMin &&
            liveMin in sessionStartMin..sessionEndMin

        if (canAppendNewMinute) {
            mutable.add(
                IntradayPoint(
                    timestampSec = last.timestampSec + (liveMin - lastMin) * 60L,
                    timeLabel = liveHHmm,
                    price = livePrice,
                    vwap = officialAvgPrice?.takeIf { it > 0.0 } ?: last.vwap,
                    volume = 0.0
                )
            )
        } else if (abs(last.price - livePrice) > 0.0001) {
            mutable[mutable.lastIndex] = last.copy(price = livePrice)
        }
    }

    // 2. Smoothly calibrate VWAP curve so latest VWAP matches official avgPrice in PriceSummaryCard
    if (officialAvgPrice != null && officialAvgPrice.isFinite() && officialAvgPrice > 0.0) {
        val currentLastVwap = mutable.last().vwap
        val delta = officialAvgPrice - currentLastVwap
        if (abs(delta) > 0.0001 && abs(delta) / officialAvgPrice <= 0.05) {
            val n = mutable.size.toDouble()
            for (i in mutable.indices) {
                val progress = (i + 1).toDouble() / n
                val pt = mutable[i]
                mutable[i] = pt.copy(vwap = pt.vwap + delta * progress)
            }
        }
    }

    return mutable
}

private fun computeIntradayXFractions(
    points: List<IntradayPoint>,
    isTwMarket: Boolean,
    extendedUs: Boolean = false
): IntradayXMapping {
    if (points.isEmpty()) return IntradayXMapping(emptyList(), false, false)

    val parsedMins = points.map { parseHHmmToMinutes(it.timeLabel) }

    if (!isTwMarket && extendedUs) {
        val extStartMin = 4 * 60   // 04:00 ET
        val extEndMin = 20 * 60    // 20:00 ET
        val extSpanMin = (extEndMin - extStartMin).toFloat()
        val allWithinExtended = parsedMins.all { minOfDay ->
            minOfDay != null && minOfDay in (extStartMin - 5)..(extEndMin + 5)
        }
        if (allWithinExtended) {
            val fracs = parsedMins.map { minOfDay ->
                (((minOfDay!! - extStartMin).toFloat()) / extSpanMin).coerceIn(0f, 1f)
            }
            return IntradayXMapping(fracs, isSessionMapped = true, isUsExtendedMapped = true)
        }
    }

    val sessionStartMin = if (isTwMarket) 9 * 60 else 9 * 60 + 30
    val sessionEndMin = if (isTwMarket) 13 * 60 + 30 else 16 * 60
    val sessionSpanMin = (sessionEndMin - sessionStartMin).toFloat()

    val allWithinSession = parsedMins.all { minOfDay ->
        minOfDay != null && minOfDay in (sessionStartMin - 5)..(sessionEndMin + 5)
    }

    if (allWithinSession) {
        val fracs = parsedMins.map { minOfDay ->
            (((minOfDay!! - sessionStartMin).toFloat()) / sessionSpanMin).coerceIn(0f, 1f)
        }
        return IntradayXMapping(fracs, isSessionMapped = true, isUsExtendedMapped = false)
    }

    if (points.size == 1) {
        return IntradayXMapping(listOf(0.5f), isSessionMapped = false, isUsExtendedMapped = false)
    }
    val denom = (points.size - 1).toFloat()
    return IntradayXMapping(
        fractions = List(points.size) { idx -> idx / denom },
        isSessionMapped = false,
        isUsExtendedMapped = false
    )
}

private fun findNearestIndexByFraction(fractions: List<Float>, target: Float): Int {
    if (fractions.isEmpty()) return 0
    var bestIdx = 0
    var bestDist = Float.POSITIVE_INFINITY
    for (i in fractions.indices) {
        val d = abs(fractions[i] - target)
        if (d < bestDist) {
            bestDist = d
            bestIdx = i
        }
    }
    return bestIdx
}

private fun formatIntradayPercent(percent: Double): String {
    val scaled = (percent * 100.0).roundToLong()
    val isNeg = scaled < 0
    val absScaled = abs(scaled)
    val whole = absScaled / 100
    val frac = absScaled % 100
    val fracStr = if (frac < 10) "0$frac" else "$frac"
    return "${if (isNeg) "-" else ""}$whole.$fracStr%"
}
