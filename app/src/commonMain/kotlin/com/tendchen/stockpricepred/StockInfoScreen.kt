package com.tendchen.stockpricepred

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
                // 1. Web Visitor Statistics Card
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
                                text = "網頁版造訪人數統計",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (visitStats.date.isNotBlank()) {
                                Text(
                                    text = visitStats.date,
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                StatCounterTile(
                                    label = "單日造訪人數",
                                    value = formatWithCommas(visitStats.dailyCount),
                                    accentColor = Color(0xFF1E88E5),
                                    modifier = Modifier.weight(1f)
                                )
                                StatCounterTile(
                                    label = "累積造訪人數",
                                    value = formatWithCommas(visitStats.totalCount),
                                    accentColor = Color(0xFF00897B),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text(
                            text = "計算規則：以台灣時間（UTC+8）為準，同裝置每日僅計 1 次；Android 端僅唯讀顯示網頁版統計。",
                            fontSize = 11.sp,
                            color = Color.Gray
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
                        InfoBullet("策略 0（預設）", "歷史股價區間回溯配合均線（5MA／20MA）走勢與 ±1% 平盤模糊區間。")
                        InfoBullet("策略 1", "原始歷史股價區間回溯預測（不限均線斜率方向）。")
                        InfoBullet("策略 2", "20 日布林通道相對位置（4 區間）回溯預測。")
                        InfoBullet("策略 3 ~ 5", "1MA／5MA／20MA 日周月均線排列與斜率狀態回溯模型。")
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
                            text = "• 行情與技術線圖：Yahoo Finance、臺灣證券交易所、櫃買中心\n• 台股月營收與財報：FinMind 公開資料集",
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
private fun InfoBullet(title: String, desc: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(text = desc, fontSize = 12.sp, color = Color.Gray, lineHeight = 17.sp)
    }
}
