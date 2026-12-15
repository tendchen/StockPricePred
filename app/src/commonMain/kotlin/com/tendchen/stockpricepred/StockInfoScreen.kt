package com.tendchen.stockpricepred

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StockInfoScreen(
    visitStats: VisitStats,
    onRefreshStats: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlatformBackHandler(enabled = true, onBack = onBack)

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
            // Top Header Bar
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
                        text = "資訊 Info",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "台美股票報價與歷史回測 · ${platformDisplayName()} · ${AppVersionInfo.DISPLAY_VERSION}",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
                IconButton(onClick = onRefreshStats) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "重新整理統計",
                        tint = Color.Gray
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Visitor & Live Online Statistics Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "使用人數與在線統計",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (visitStats.isLoading && visitStats.totalCount > 0L) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                                if (visitStats.date.isNotBlank()) {
                                    Text(
                                        text = visitStats.date,
                                        fontSize = 12.sp,
                                        color = Color.Gray
                                    )
                                }
                            }
                        }

                        if (visitStats.isLoading && visitStats.totalCount == 0L && visitStats.errorMessage == null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            }
                        } else if (visitStats.errorMessage != null && visitStats.totalCount == 0L) {
                            Text(
                                text = visitStats.errorMessage,
                                fontSize = 13.sp,
                                color = Color.Gray
                            )
                        } else {
                            // Live online status banner
                            val onlineColor = Color(0xFF2E7D32)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = if (visitStats.onlineCount != null) {
                                    onlineColor.copy(alpha = 0.08f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .background(
                                                    color = if (visitStats.onlineCount != null) Color(0xFF43A047) else Color.Gray,
                                                    shape = CircleShape
                                                )
                                        )
                                        if (visitStats.onlineCount != null) {
                                            Text(
                                                text = "目前在線",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = "${formatWithCommas(visitStats.onlineCount)} 人",
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = onlineColor
                                            )
                                        } else {
                                            Text(
                                                text = "目前在線（需更新並部署 Worker 後啟用）",
                                                fontSize = 12.sp,
                                                color = Color.Gray
                                            )
                                        }
                                    }
                                    if (visitStats.onlineCount != null) {
                                        Text(
                                            text = "網頁 ${formatWithCommas(visitStats.webOnlineCount)} ｜ App ${formatWithCommas(visitStats.appOnlineCount)}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // Combined total daily & cumulative
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                StatCounterTile(
                                    label = "今日造訪合計",
                                    value = formatWithCommas(visitStats.dailyCount),
                                    accentColor = Color(0xFF1E88E5),
                                    modifier = Modifier.weight(1f)
                                )
                                StatCounterTile(
                                    label = "累積造訪合計",
                                    value = formatWithCommas(visitStats.totalCount),
                                    accentColor = Color(0xFF00897B),
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Platform breakdown (Web vs Android App)
                            if (visitStats.hasPlatformBreakdown) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    PlatformStatTile(
                                        title = "網頁版 (Web)",
                                        dailyValue = formatWithCommas(visitStats.webDailyCount),
                                        totalValue = formatWithCommas(visitStats.webTotalCount),
                                        accentColor = Color(0xFF3949AB),
                                        modifier = Modifier.weight(1f)
                                    )
                                    PlatformStatTile(
                                        title = "手機 App",
                                        dailyValue = formatWithCommas(visitStats.appDailyCount),
                                        totalValue = formatWithCommas(visitStats.appTotalCount),
                                        accentColor = Color(0xFF8E24AA),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "計算規則：以台灣時間（UTC+8）為準，同裝置每日於各平台僅計 1 次；目前在線為近 4 分鐘內活躍裝置數（區分網頁版與手機 App）。",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            lineHeight = 16.sp
                        )
                    }
                }

                // 2. Strategy Overview Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "內建預測策略簡介",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        InfoBullet("策略 0（預設）", "歷史股價區間回溯配合 5MA／20MA 走勢與 ±1% 平盤區間（含真實創高／破底回測與即時價校正）。")
                        InfoBullet("策略 1", "原始歷史股價區間回溯預測（含創高／破底回測，不限均線斜率方向）。")
                        InfoBullet("策略 2", "20 日布林通道相對位置（4 區間）回溯預測，採逐筆百分比報酬。")
                        InfoBullet("策略 3 ~ 5", "1MA／5MA／20MA 日周月均線排列與斜率狀態回溯模型（48／6／8 狀態）。")
                        InfoBullet("策略 6（KNN 形態相似）", "萃取近 5 日標準化漲跌幅、5MA／20MA 乖離、RSI14 與相對量能 9 維特徵，以 KNN 尋找歷史最相似 K 線形態並依相似度與時間衰減加權。")
                        InfoBullet("策略 7（量價動能複合）", "結合 20MA 趨勢、RSI14／KD9 動能超買超賣與交叉、以及 5 日相對量能變化進行近期加權回測。")
                        InfoBullet("策略 8（多策略綜合集成・推薦）", "整合 KNN (35%)、量價動能 (25%)、布林通道 (20%) 與區間均線 (20%)，依樣本可靠度與多因子共識動態加權。")
                        Text(
                            text = "卡片輔助指標：顯示歷史命中「樣本數」、平均獲利／平均虧損之「盈虧比 (R/R)」，以及依樣本數與模型共識度評估的「信心高／中／低」。",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            lineHeight = 16.sp
                        )
                    }
                }

                // 3. Data Sources & Disclaimer Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "資料來源與免責聲明",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "• 行情與技術線圖：Yahoo Finance、臺灣證券交易所、櫃買中心\n" +
                                "• 美股夜盤 5 分鐘走勢：Robinhood 公開 24/5 市場介面（20:00–04:00 ET）\n" +
                                "• 台股月營收、財報與盤後籌碼：FinMind 公開資料集、Yahoo 奇摩股市",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 20.sp
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Text(
                            text = "本工具所顯示之勝率、期望報酬與技術／基本面圖表均為歷史資料統計回測結果，僅供研究參考，不構成任何投資建議，投資人應自行審慎評估風險。",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCounterTile(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = accentColor.copy(alpha = 0.08f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                fontSize = 12.sp,
                color = Color.Gray
            )
            Text(
                text = value,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = "人",
                fontSize = 11.sp,
                color = Color.Gray
            )
        }
    }
}

@Composable
private fun PlatformStatTile(
    title: String,
    dailyValue: String,
    totalValue: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = accentColor.copy(alpha = 0.07f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accentColor
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "今日", fontSize = 11.sp, color = Color.Gray)
                Text(
                    text = "$dailyValue 人",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "累積", fontSize = 11.sp, color = Color.Gray)
                Text(
                    text = "$totalValue 人",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun InfoBullet(title: String, desc: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(text = desc, fontSize = 12.sp, color = Color.Gray, lineHeight = 17.sp)
    }
}
