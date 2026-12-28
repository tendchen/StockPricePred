package com.tendchen.stockpricepred

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class SignalRadarTab(val title: String) {
    ALERTS("已到買賣點"),
    HOT("熱門股推薦"),
    WATCHLIST("名片掃描")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StockSignalRadarScreen(
    snapshot: SignalRadarSnapshot,
    isTwMarket: Boolean,
    watchlistSymbols: List<String>,
    notificationsEnabled: Boolean,
    includeHotStocks: Boolean,
    homeBannerMode: HomeRadarBannerMode = HomeRadarBannerMode.EXPANDED,
    onSetNotificationsEnabled: (Boolean) -> Unit,
    onSetIncludeHotStocks: (Boolean) -> Unit,
    onSetHomeBannerMode: (HomeRadarBannerMode) -> Unit = {},
    onRescan: () -> Unit,
    onNotifyNow: () -> Int,
    onOpenStock: (String) -> Unit,
    onAddToWatchlist: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlatformBackHandler(enabled = true, onBack = onBack)

    var selectedTabIndex by rememberSaveable(snapshot.market) { mutableStateOf(0) }
    var permissionRequestTrigger by remember { mutableStateOf(0) }
    var hasPermission by remember { mutableStateOf(hasSystemNotificationPermission()) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val notificationsSupported = remember { areSystemNotificationsSupported() }
    val watchlistSet = remember(watchlistSymbols) { watchlistSymbols.map { it.uppercase().trim() }.toSet() }

    RequestNotificationPermissionEffect(requestTrigger = permissionRequestTrigger) { granted ->
        hasPermission = granted
        if (granted) {
            onSetNotificationsEnabled(true)
            feedbackMessage = "已開啟買賣點通知（含背景每 15 分鐘自動檢查）"
        } else {
            onSetNotificationsEnabled(false)
            feedbackMessage = "未授與系統通知權限，僅顯示 App 內雷達提示"
        }
    }

    val tabs = SignalRadarTab.entries
    val activeTab = tabs.getOrElse(selectedTabIndex) { SignalRadarTab.ALERTS }

    val currentList = when (activeTab) {
        SignalRadarTab.ALERTS -> snapshot.triggeredAlerts
        SignalRadarTab.HOT -> snapshot.hotRecommendations
        SignalRadarTab.WATCHLIST -> snapshot.watchlistItems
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
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回首頁"
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "買賣點雷達與熱門推薦",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val timePart = if (snapshot.scannedAtLabel.isNotBlank()) "上次掃描 ${snapshot.scannedAtLabel}" else "尚未完成掃描"
                    Text(
                        text = "${if (isTwMarket) "台股" else "美股"} · $timePart",
                        fontSize = 11.5.sp,
                        color = Color.Gray,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = onRescan,
                    enabled = !snapshot.isLoading
                ) {
                    if (snapshot.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "立即重新掃描"
                        )
                    }
                }
            }

            // Notification & Scope Control Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (notificationsSupported) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = null,
                                    tint = if (notificationsEnabled && hasPermission) MaterialTheme.colorScheme.primary else Color.Gray,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "到價系統推播通知",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (notificationsEnabled && hasPermission) {
                                            "開啟中 · 每 15 分鐘檢查（名片追蹤買賣點／停損；非名片熱門股僅推播買點與當沖買入）"
                                        } else {
                                            "開啟後名片到買賣點／停損、非名片熱門股出現買點或可當沖買入時發送通知"
                                        },
                                        fontSize = 11.sp,
                                        color = Color.Gray,
                                        lineHeight = 14.sp
                                    )
                                }
                            }
                            Switch(
                                checked = notificationsEnabled && hasPermission,
                                onCheckedChange = { wantEnable ->
                                    feedbackMessage = null
                                    if (wantEnable) {
                                        if (hasSystemNotificationPermission()) {
                                            hasPermission = true
                                            onSetNotificationsEnabled(true)
                                            feedbackMessage = "已開啟買賣點通知"
                                        } else {
                                            permissionRequestTrigger++
                                        }
                                    } else {
                                        onSetNotificationsEnabled(false)
                                        feedbackMessage = "已關閉系統推播通知"
                                    }
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            RadarFilterChip(
                                label = "名片＋熱門股",
                                selected = includeHotStocks,
                                onClick = { onSetIncludeHotStocks(true) }
                            )
                            RadarFilterChip(
                                label = "僅掃描名片",
                                selected = !includeHotStocks,
                                onClick = { onSetIncludeHotStocks(false) }
                            )
                        }
                        if (notificationsSupported && notificationsEnabled && hasPermission && snapshot.triggeredAlerts.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    val count = onNotifyNow()
                                    feedbackMessage = if (count > 0) "已立即推播 $count 則到價通知" else "目前無可推播通知"
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(text = "立即推播", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "首頁快訊卡顯示",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            HomeRadarBannerMode.entries.forEach { option ->
                                RadarFilterChip(
                                    label = option.shortLabel,
                                    selected = option == homeBannerMode,
                                    onClick = { onSetHomeBannerMode(option) }
                                )
                            }
                        }
                    }

                    if (!feedbackMessage.isNullOrBlank()) {
                        Text(
                            text = feedbackMessage!!,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // 3 Tabs
            PrimaryTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val count = when (tab) {
                        SignalRadarTab.ALERTS -> snapshot.triggeredAlerts.size
                        SignalRadarTab.HOT -> snapshot.hotRecommendations.size
                        SignalRadarTab.WATCHLIST -> snapshot.watchlistItems.size
                    }
                    Tab(
                        selected = selectedTabIndex == idx,
                        onClick = { selectedTabIndex = idx },
                        text = {
                            Text(
                                text = "${tab.title} ($count)",
                                fontSize = 13.sp,
                                fontWeight = if (selectedTabIndex == idx) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            if (snapshot.isLoading && snapshot.progressText.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text(
                        text = snapshot.progressText,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = snapshot.isLoading,
                onRefresh = onRescan,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (currentList.isEmpty() && !snapshot.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = when (activeTab) {
                                    SignalRadarTab.ALERTS -> "目前尚未有標的觸及買賣點、當沖買入或停損線"
                                    SignalRadarTab.HOT -> if (includeHotStocks) {
                                        "目前熱門股尚無符合短／中／長線買點或可當沖買入的標的"
                                    } else {
                                        "目前已切換為「僅掃描名片」，可點上方開啟熱門股推薦"
                                    }
                                    SignalRadarTab.WATCHLIST -> "名片清單尚無掃描資料"
                                },
                                fontSize = 13.5.sp,
                                color = Color.Gray
                            )
                            OutlinedButton(onClick = onRescan) {
                                Text("重新掃描")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(currentList, key = { "${activeTab.name}_${it.symbol}" }) { item ->
                            val alreadyInWatchlist = item.symbol.uppercase() in watchlistSet
                            RadarStockItemCard(
                                item = item,
                                alreadyInWatchlist = alreadyInWatchlist,
                                onOpenStock = { onOpenStock(item.symbol) },
                                onAddToWatchlist = { onAddToWatchlist(item.symbol) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RadarFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun RadarStockItemCard(
    item: RadarScanItem,
    alreadyInWatchlist: Boolean,
    onOpenStock: () -> Unit,
    onAddToWatchlist: () -> Unit
) {
    val isTw = item.isTwMarket
    val fmt: (Double) -> String = { p -> formatPortfolioUnitPrice(p, isTw) }
    val alertColor = radarAlertColor(item.alertType, item.stance, isTw)
    val stanceColor = tradeStanceColor(item.stance, isTw)
    val priceColor = when {
        item.changePercent > 0.0 -> tradeBullColor(isTw)
        item.changePercent < 0.0 -> tradeBearColor(isTw)
        else -> MaterialTheme.colorScheme.onSurface
    }
    val sign = if (item.changePercent > 0.0) "+" else ""

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenStock),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (item.alertType != RadarAlertType.NONE) BorderStroke(1.dp, alertColor.copy(alpha = 0.35f)) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: Name + Source tags + Price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (item.displayName != item.symbol) "${item.displayName} ${item.symbol}" else item.symbol,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (item.isHolding) {
                            RadarSmallBadge("持股", Color(0xFF6A1B9A))
                        }
                        if (RadarSource.WATCHLIST in item.sources) {
                            RadarSmallBadge("名片", Color(0xFF1565C0))
                        }
                        if (RadarSource.HOT in item.sources) {
                            RadarSmallBadge(item.hotReason ?: "熱門股", Color(0xFFD84315))
                        }
                        item.opportunityTags.forEach { tag ->
                            val tagColor = if (tag == RadarOpportunityTag.DAY_TRADE_BUY) {
                                Color(0xFFE65100)
                            } else {
                                tradeBullColor(isTw)
                            }
                            RadarSmallBadge(tag.label, tagColor)
                        }
                        RadarSmallBadge("${item.stance.label} · ${item.compositeScore}分", stanceColor)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = fmt(item.currentPrice),
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = priceColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "$sign${formatOneDecimal(item.changePercent)}%",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = priceColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Trigger / Status Banner
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = alertColor.copy(alpha = 0.08f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = alertColor.copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = item.alertType.label,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = alertColor,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Text(
                            text = item.alertHeadline,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = item.alertReason,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                }
            }

            // Key Price Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RadarMiniLevel("買區上緣", fmt(item.buyZoneHigh), tradeBullColor(isTw), Modifier.weight(1f))
                RadarMiniLevel("目標1", fmt(item.target1), tradeBearColor(isTw), Modifier.weight(1f))
                RadarMiniLevel("停損參考", fmt(item.stopLoss), tradeStrongBearColor(isTw), Modifier.weight(1f))
                RadarMiniLevel(
                    "風報比",
                    item.riskReward?.let { "${formatOneDecimal(it)}x" } ?: "--",
                    if ((item.riskReward ?: 0.0) >= 1.5) tradeBullColor(isTw) else MaterialTheme.colorScheme.onSurfaceVariant,
                    Modifier.weight(0.85f)
                )
            }

            // Footer action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!alreadyInWatchlist) {
                    OutlinedButton(
                        onClick = onAddToWatchlist,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(text = "加入名片", fontSize = 11.5.sp)
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color(0xFF00796B),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "已在名片清單",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "查看分析",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RadarSmallBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = 0.13f)
    ) {
        Text(
            text = text,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun RadarMiniLevel(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(text = label, fontSize = 10.sp, color = Color.Gray, maxLines = 1, softWrap = false)
        Text(
            text = value,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Home-screen signal radar section supporting 隱藏 / 精簡 / 完整 modes,
 * matching the visual style of HomePortfolioSection and MarketIndicesModeSelectorBar.
 */
@Composable
internal fun HomeSignalRadarSection(
    snapshot: SignalRadarSnapshot,
    mode: HomeRadarBannerMode,
    notificationsEnabled: Boolean,
    onSelectMode: (HomeRadarBannerMode) -> Unit,
    onOpenRadar: () -> Unit,
    onOpenStock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isTw = snapshot.market.equals("TW", ignoreCase = true)
    val triggered = snapshot.triggeredAlerts
    val stopCount = triggered.count { it.alertType == RadarAlertType.STOP_TRIGGERED }
    val buyCount = triggered.count { it.alertType == RadarAlertType.BUY_TRIGGERED }
    val dayTradeBuyCount = triggered.count { it.alertType == RadarAlertType.DAY_TRADE_BUY }
    val sellCount = triggered.count { it.alertType == RadarAlertType.SELL_TRIGGERED }

    val accent = when {
        stopCount > 0 -> tradeStrongBearColor(isTw)
        buyCount > 0 || dayTradeBuyCount > 0 -> tradeBullColor(isTw)
        sellCount > 0 -> tradeBearColor(isTw)
        else -> tradeNeutralColor
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header selector bar matching HomePortfolioSection & MarketIndicesModeSelectorBar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "買賣點快訊",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (triggered.isNotEmpty()) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable(onClick = onOpenRadar)
                ) {
                    Text(
                        text = if (triggered.isNotEmpty()) "到價 (${triggered.size})" else "雷達",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (triggered.isNotEmpty()) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (notificationsEnabled) {
                    RadarSmallBadge("通知開", Color(0xFF00796B))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                HomeRadarBannerMode.entries.forEach { option ->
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

        if (mode == HomeRadarBannerMode.HIDDEN) return@Column

        val summaryParts = buildList {
            if (stopCount > 0) add("破防守 $stopCount")
            if (buyCount > 0) add("到買點 $buyCount")
            if (dayTradeBuyCount > 0) add("當沖買 $dayTradeBuyCount")
            if (sellCount > 0) add("到賣點 $sellCount")
        }.joinToString(" · ")

        if (mode == HomeRadarBannerMode.COMPACT) {
            // Ultra-compact single-row card
            val compactText = when {
                triggered.isNotEmpty() -> {
                    val topNames = triggered.take(3).joinToString("、") { item ->
                        if (item.displayName != item.symbol && item.isTwMarket) {
                            item.displayName.take(4)
                        } else {
                            item.symbol.removeSuffix(".TW").removeSuffix(".TWO")
                        }
                    }
                    "$summaryParts｜$topNames"
                }
                snapshot.isLoading && snapshot.progressText.isNotBlank() -> snapshot.progressText
                snapshot.hotRecommendations.isNotEmpty() -> {
                    val topHot = snapshot.hotRecommendations.first()
                    val hotName = if (topHot.displayName != topHot.symbol && topHot.isTwMarket) {
                        topHot.displayName.take(4)
                    } else {
                        topHot.symbol.removeSuffix(".TW").removeSuffix(".TWO")
                    }
                    val tagText = topHot.opportunityTags.firstOrNull()?.label ?: topHot.stance.label
                    "熱門買點：$hotName $tagText·${topHot.compositeScore}分 · 共 ${snapshot.hotRecommendations.size} 檔"
                }
                else -> "點此查看熱門股買點與名片買賣點雷達"
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenRadar),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = if (triggered.isNotEmpty()) BorderStroke(1.dp, accent.copy(alpha = 0.28f)) else null
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 11.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = compactText,
                        fontSize = 12.sp,
                        fontWeight = if (triggered.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (snapshot.isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            return@Column
        }

        // EXPANDED mode: full banner card with directly tappable alert chips
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenRadar),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = if (triggered.isNotEmpty()) BorderStroke(1.dp, accent.copy(alpha = 0.32f)) else null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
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
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = if (triggered.isNotEmpty()) {
                                "買賣點到價快訊 (${triggered.size})"
                            } else {
                                "買賣點雷達與熱門推薦"
                            },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (snapshot.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp)
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = "展開",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                if (triggered.isNotEmpty()) {
                    Text(
                        text = "$summaryParts（點擊標的直接看分析）",
                        fontSize = 11.sp,
                        color = Color.Gray
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        triggered.take(3).forEach { item ->
                            val chipColor = radarAlertColor(item.alertType, item.stance, item.isTwMarket)
                            val shortLabel = if (item.displayName != item.symbol && item.isTwMarket) {
                                item.displayName.take(4)
                            } else {
                                item.symbol.removeSuffix(".TW").removeSuffix(".TWO")
                            }
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable { onOpenStock(item.symbol) },
                                shape = RoundedCornerShape(7.dp),
                                color = chipColor.copy(alpha = 0.11f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = "$shortLabel · ${item.alertType.shortLabel}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = chipColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatPortfolioUnitPrice(item.currentPrice, item.isTwMarket),
                                        fontSize = 10.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val topHot = snapshot.hotRecommendations.firstOrNull()
                    val subtitle = when {
                        snapshot.isLoading && snapshot.progressText.isNotBlank() -> snapshot.progressText
                        topHot != null -> "熱門精選：${if (topHot.displayName != topHot.symbol) "${topHot.displayName} (${topHot.symbol})" else topHot.symbol} ${topHot.stance.label}·${topHot.compositeScore}分 · 共 ${snapshot.hotRecommendations.size} 檔推薦"
                        else -> "掃描熱門股與名片清單，自動偵測買賣點並發送到價通知"
                    }
                    Text(
                        text = subtitle,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
