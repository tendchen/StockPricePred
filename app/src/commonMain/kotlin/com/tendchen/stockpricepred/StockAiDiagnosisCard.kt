package com.tendchen.stockpricepred

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Compact key-info summary card displayed in the Trading tab.
 * Tapping the card opens the 3-tab Trading Analysis Detail Screen on the AI 診斷 tab.
 */
@Composable
internal fun DetailAiDiagnosisSummaryCard(
    diagnosis: AiDiagnosisResult?,
    newsCount: Int,
    maxNewsCount: Int = AI_DIAGNOSIS_MAX_NEWS_COUNT,
    hasHolding: Boolean,
    onRunDiagnosis: (forceRefresh: Boolean) -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentPurple = Color(0xFF6A1B9A)
    val effectiveMaxNews = sanitizeAiDiagnosisNewsCount(maxNewsCount)
    val sentNewsCount = if (effectiveMaxNews == 0) 0 else newsCount.coerceAtMost(effectiveMaxNews)
    val newsSummaryPhrase = if (effectiveMaxNews == 0) "不帶新聞" else "新聞 ${sentNewsCount}則"

    val verdictColor = when {
        diagnosis == null || !diagnosis.hasContent -> accentPurple
        diagnosis.verdict.contains("偏多") || diagnosis.verdict.contains("分批") -> Color(0xFF00796B)
        diagnosis.verdict.contains("減碼") || diagnosis.verdict.contains("警戒") || diagnosis.verdict.contains("偏空") -> Color(0xFFD84315)
        else -> Color(0xFF1E88E5)
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenDetail),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row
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
                    Text(
                        text = "Gemini AI 深度診斷",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (diagnosis != null && diagnosis.hasContent && !diagnosis.isLoading) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = verdictColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = diagnosis.verdict,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = verdictColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentPurple.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "方案B",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentPurple,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "詳細",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "查看 AI 深度診斷詳細頁面",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Key-info body
            when {
                diagnosis?.isLoading == true -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(accentPurple.copy(alpha = 0.07f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = accentPurple
                        )
                        Text(
                            text = diagnosis.statusMessage.ifBlank { "Gemini 深度診斷分析中…" },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = accentPurple,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                diagnosis?.errorMessage != null -> {
                    Text(
                        text = diagnosis.errorMessage,
                        fontSize = 11.5.sp,
                        color = Color(0xFFC62828),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp
                    )
                }

                diagnosis != null && diagnosis.hasContent -> {
                    val sentimentColor = when {
                        diagnosis.newsSentiment.contains("利多") || diagnosis.newsSentiment.contains("偏多") -> Color(0xFF00796B)
                        diagnosis.newsSentiment.contains("利空") || diagnosis.newsSentiment.contains("偏空") -> Color(0xFFD84315)
                        else -> Color(0xFF546E7A)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (diagnosis.confidence.isNotBlank()) {
                                AiMetaChip(label = "信心 ${diagnosis.confidence}", color = verdictColor)
                            }
                            if (diagnosis.newsSentiment.isNotBlank()) {
                                AiMetaChip(label = "消息 ${diagnosis.newsSentiment}", color = sentimentColor)
                            }
                        }
                        if (diagnosis.generatedAt.isNotBlank()) {
                            Text(
                                text = diagnosis.generatedAt,
                                fontSize = 10.5.sp,
                                color = Color.Gray
                            )
                        }
                    }
                    val digest = diagnosis.summary.ifBlank { diagnosis.rawFallbackText.orEmpty() }
                    if (digest.isNotBlank()) {
                        Text(
                            text = digest,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(accentPurple.copy(alpha = 0.06f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "整合量價、財報、$newsSummaryPhrase${if (hasHolding) "＋持股" else ""}，點擊查看詳細或立即執行",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        )
                        Button(
                            onClick = { onRunDiagnosis(false) },
                            colors = ButtonDefaults.buttonColors(containerColor = accentPurple),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = "執行診斷",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full detailed AI 診斷 tab content displayed inside StockTradingAnalysisDetailScreen.
 */
@Composable
internal fun AiDiagnosisDetailTabContent(
    diagnosis: AiDiagnosisResult?,
    geminiModelId: String,
    hasUserApiKey: Boolean,
    newsCount: Int,
    maxNewsCount: Int = AI_DIAGNOSIS_MAX_NEWS_COUNT,
    onSelectMaxNewsCount: ((Int) -> Unit)? = null,
    hasHolding: Boolean,
    onRunDiagnosis: (forceRefresh: Boolean) -> Unit,
    onOpenGeminiSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentPurple = Color(0xFF6A1B9A)
    val effectiveMaxNews = sanitizeAiDiagnosisNewsCount(maxNewsCount)
    val sentNewsCount = if (effectiveMaxNews == 0) 0 else newsCount.coerceAtMost(effectiveMaxNews)
    val newsSummaryPhrase = if (effectiveMaxNews == 0) "不帶入新聞" else "最新 $sentNewsCount 則新聞"

    val verdictColor = when {
        diagnosis == null || !diagnosis.hasContent -> accentPurple
        diagnosis.verdict.contains("偏多") || diagnosis.verdict.contains("分批") -> Color(0xFF00796B)
        diagnosis.verdict.contains("減碼") || diagnosis.verdict.contains("警戒") || diagnosis.verdict.contains("偏空") -> Color(0xFFD84315)
        else -> Color(0xFF1E88E5)
    }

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Gemini AI 深度診斷",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (diagnosis != null && diagnosis.hasContent && !diagnosis.isLoading) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = verdictColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = diagnosis.verdict,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = verdictColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = accentPurple.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "方案B",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentPurple,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onOpenGeminiSettings,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "設定 Gemini API Key 與模型",
                        tint = Color.Gray,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (onSelectMaxNewsCount != null) {
                AiNewsCountSelectorRow(
                    selectedCount = effectiveMaxNews,
                    availableNewsCount = newsCount,
                    accentColor = accentPurple,
                    onSelectCount = onSelectMaxNewsCount
                )
            }

            // Status / Action Strip
            when {
                diagnosis?.isLoading == true -> {
                    val activeLoadingModel = diagnosis.modelUsed
                        .takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = accentPurple.copy(alpha = 0.07f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = accentPurple
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = diagnosis.statusMessage.ifBlank { "Gemini 正在整合新聞、基本面與買賣位階分析中…" },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentPurple
                                )
                                Text(
                                    text = "目前模型：${activeLoadingModel ?: "自動偵測中…"} · $newsSummaryPhrase${if (hasHolding) "＋個人持股" else ""}",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                    }
                }

                diagnosis?.errorMessage != null -> {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFC62828).copy(alpha = 0.08f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val failedModel = diagnosis.modelUsed
                                .takeIf { it.isNotBlank() && !it.equals("auto", ignoreCase = true) }
                            if (failedModel != null) {
                                AiMetaChip(
                                    label = "使用模型：$failedModel",
                                    color = Color(0xFFC62828)
                                )
                            }
                            Text(
                                text = diagnosis.errorMessage,
                                fontSize = 12.sp,
                                color = Color(0xFFC62828),
                                lineHeight = 17.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onOpenGeminiSettings,
                                    colors = ButtonDefaults.buttonColors(containerColor = accentPurple),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text(
                                        text = if (diagnosis.needsApiKeyConfig || !hasUserApiKey) {
                                            "設定免費 Gemini Key"
                                        } else {
                                            "偵測／切換模型"
                                        },
                                        fontSize = 12.sp
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onRunDiagnosis(true) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("重試診斷", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                diagnosis != null && diagnosis.hasContent -> {
                    AiDiagnosisContentBody(
                        diagnosis = diagnosis,
                        verdictColor = verdictColor,
                        onRefresh = { onRunDiagnosis(true) }
                    )
                }

                else -> {
                    // Idle state: ready to run on demand
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = accentPurple.copy(alpha = 0.06f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "結合方案 A 買賣區間、K線技術面、基本面財報、籌碼／分析師共識、$newsSummaryPhrase${if (hasHolding) "與你的持股成本" else ""}，由 Gemini 生成深度買賣策略與新聞利多空解讀。",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 17.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val cleanSelected = normalizeGeminiModelId(geminiModelId)
                                Text(
                                    text = if (hasUserApiKey) {
                                        val displayModel = if (cleanSelected == GeminiModelOption.AUTO.modelId) "自動選擇最佳可用模型" else cleanSelected
                                        "已設定本機 Key · $displayModel"
                                    } else {
                                        "未填本機 Key（可點右上角設定免費 Key）"
                                    },
                                    fontSize = 10.5.sp,
                                    color = Color.Gray,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                Button(
                                    onClick = { onRunDiagnosis(false) },
                                    colors = ButtonDefaults.buttonColors(containerColor = accentPurple),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text(
                                        text = "執行 AI 診斷",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "※ AI 診斷僅於點擊時按需觸發（同條件快取 15 分鐘以節省額度）；內容由生成式 AI 依據即時數據統整，僅供研究參考，不構成投資建議。",
                fontSize = 10.5.sp,
                color = Color.Gray,
                lineHeight = 14.sp
            )
        }
    }
}

@Composable
private fun AiDiagnosisContentBody(
    diagnosis: AiDiagnosisResult,
    verdictColor: Color,
    onRefresh: () -> Unit
) {
    val sentimentColor = when {
        diagnosis.newsSentiment.contains("利多") || diagnosis.newsSentiment.contains("偏多") -> Color(0xFF00796B)
        diagnosis.newsSentiment.contains("利空") || diagnosis.newsSentiment.contains("偏空") -> Color(0xFFD84315)
        else -> Color(0xFF546E7A)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Metadata + Badges Row (explicitly shows actual model used)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                if (diagnosis.confidence.isNotBlank()) {
                    AiMetaChip(label = "信心 ${diagnosis.confidence}", color = verdictColor)
                }
                if (diagnosis.newsSentiment.isNotBlank()) {
                    AiMetaChip(label = "消息 ${diagnosis.newsSentiment}", color = sentimentColor)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = diagnosis.generatedAt,
                    fontSize = 10.5.sp,
                    color = Color.Gray
                )
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "重新執行 AI 診斷",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (diagnosis.modelUsed.isNotBlank()) {
            AiMetaChip(
                label = "本次使用模型：${diagnosis.modelUsed}",
                color = Color(0xFF6A1B9A)
            )
        }

        if (diagnosis.rawFallbackText != null && diagnosis.summary.isBlank()) {
            AiSectionBlock(
                title = "AI 分析內容",
                body = diagnosis.rawFallbackText,
                accentColor = verdictColor
            )
            return
        }

        // 1. Summary
        if (diagnosis.summary.isNotBlank()) {
            AiSectionBlock(
                title = "核心結論",
                body = diagnosis.summary,
                accentColor = verdictColor
            )
        }

        // 2. News & Fundamental Impact
        if (diagnosis.newsAnalysis.isNotBlank()) {
            AiSectionBlock(
                title = "新聞與消息面解讀",
                body = diagnosis.newsAnalysis,
                accentColor = sentimentColor
            )
        }

        // 3. Buy & Sell Plans
        if (diagnosis.buyPlan.isNotBlank()) {
            AiSectionBlock(
                title = "買進策略建議",
                body = diagnosis.buyPlan,
                accentColor = Color(0xFF00897B)
            )
        }
        if (diagnosis.sellPlan.isNotBlank()) {
            AiSectionBlock(
                title = "賣出／停利與停損紀律",
                body = diagnosis.sellPlan,
                accentColor = Color(0xFFD84315)
            )
        }

        // 4. Holding Advice
        if (diagnosis.holdingAdvice.isNotBlank()) {
            AiSectionBlock(
                title = "個人持股／空手操作建議",
                body = diagnosis.holdingAdvice,
                accentColor = Color(0xFF1E88E5)
            )
        }

        // 5. Catalysts & Risks
        if (diagnosis.catalysts.isNotEmpty() || diagnosis.risks.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (diagnosis.catalysts.isNotEmpty()) {
                    Text(
                        text = "正向催化因子",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00796B)
                    )
                    diagnosis.catalysts.forEach { item ->
                        Text(
                            text = "• $item",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }
                if (diagnosis.risks.isNotEmpty()) {
                    if (diagnosis.catalysts.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    }
                    Text(
                        text = "主要風險警示",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFC62828)
                    )
                    diagnosis.risks.forEach { item ->
                        Text(
                            text = "• $item",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiMetaChip(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = color.copy(alpha = 0.12f)
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun AiSectionBlock(
    title: String,
    body: String,
    accentColor: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = accentColor.copy(alpha = 0.07f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor
            )
            Text(
                text = body,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
internal fun GeminiConfigDialog(
    currentApiKey: String,
    currentModelId: String,
    currentNewsCount: Int = AI_DIAGNOSIS_MAX_NEWS_COUNT,
    discoveredModels: List<String> = emptyList(),
    isDiscoveringModels: Boolean = false,
    discoverError: String? = null,
    onDiscoverModels: (apiKey: String) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (apiKey: String, modelId: String, newsCount: Int) -> Unit
) {
    var apiKeyInput by remember(currentApiKey) { mutableStateOf(currentApiKey) }
    var showKeyPlain by remember { mutableStateOf(false) }
    var selectedModelId by remember(currentModelId) {
        mutableStateOf(normalizeGeminiModelId(currentModelId))
    }
    var selectedNewsCount by remember(currentNewsCount) {
        mutableStateOf(sanitizeAiDiagnosisNewsCount(currentNewsCount))
    }
    var quickGuideNotice by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val uriHandler = LocalUriHandler.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val accentPurple = Color(0xFF6A1B9A)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Gemini AI 診斷設定",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick 3-step guide + one-click signup & clipboard paste
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = accentPurple.copy(alpha = 0.06f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "15 秒免費取得個人 Gemini API Key",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentPurple
                        )
                        Text(
                            text = "① 點下方開啟 Google AI Studio 並登入 Google 帳號\n② 點「Create API key」並複製（免費方案、免綁卡）\n③ 回到這裡點「一鍵貼上並偵測」即可完成",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.5.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val opened = runCatching {
                                        uriHandler.openUri(GEMINI_API_KEY_SIGNUP_URL)
                                    }.isSuccess
                                    quickGuideNotice = if (opened) {
                                        "已開啟 Google AI Studio，複製金鑰後回來點「一鍵貼上」即可！" to true
                                    } else {
                                        "無法自動開啟瀏覽器，請手動前往 aistudio.google.com/apikey" to false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accentPurple),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                            ) {
                                Text(
                                    text = "前往申請免費 Key",
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val clipText = runCatching {
                                        clipboardManager.getText()?.text.orEmpty()
                                    }.getOrNull()
                                    val extracted = clipText?.let { extractGeminiApiKeyFromClipboard(it) }
                                    if (extracted != null) {
                                        apiKeyInput = extracted
                                        quickGuideNotice = "已自動貼上金鑰並開始偵測可用模型…" to true
                                        onDiscoverModels(extracted)
                                    } else {
                                        quickGuideNotice = "未在剪貼簿偵測到 Gemini Key（AIza 開頭），請先複製或在下方輸入欄長按貼上。" to false
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                            ) {
                                Text(
                                    text = "一鍵貼上並偵測",
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        quickGuideNotice?.let { (msg, isOk) ->
                            Text(
                                text = msg,
                                fontSize = 11.sp,
                                color = if (isOk) Color(0xFF00796B) else Color(0xFFE65100),
                                lineHeight = 15.sp
                            )
                        }
                        Text(
                            text = "金鑰僅保存在你的本機裝置，不會上傳至 GitHub。",
                            fontSize = 10.5.sp,
                            color = Color.Gray
                        )
                    }
                }

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = {
                        apiKeyInput = it
                        quickGuideNotice = null
                    },
                    label = { Text("Gemini API Key（選填）", fontSize = 12.sp) },
                    placeholder = { Text("AIzaSy...", fontSize = 12.sp) },
                    singleLine = true,
                    visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        TextButton(onClick = { showKeyPlain = !showKeyPlain }) {
                            Text(if (showKeyPlain) "隱藏" else "顯示", fontSize = 11.sp)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onDiscoverModels(apiKeyInput) },
                        enabled = apiKeyInput.isNotBlank() && !isDiscoveringModels,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        if (isDiscoveringModels) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("偵測中…", fontSize = 11.5.sp)
                        } else {
                            Text("偵測我的 Key 可用模型", fontSize = 11.5.sp)
                        }
                    }
                    if (apiKeyInput.isNotBlank()) {
                        TextButton(
                            onClick = {
                                apiKeyInput = ""
                                quickGuideNotice = null
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("清除金鑰", fontSize = 11.5.sp, color = Color(0xFFC62828))
                        }
                    }
                }

                if (!discoverError.isNullOrBlank()) {
                    Text(
                        text = discoverError,
                        fontSize = 11.sp,
                        color = Color(0xFFC62828),
                        lineHeight = 15.sp
                    )
                }

                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "送出給 AI 的新聞則數（預設 $AI_DIAGNOSIS_MAX_NEWS_COUNT 則）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    AiNewsCountSelectorRow(
                        selectedCount = selectedNewsCount,
                        availableNewsCount = null,
                        accentColor = accentPurple,
                        showLabel = false,
                        onSelectCount = { selectedNewsCount = it }
                    )
                    Text(
                        text = "新聞則數愈少回應愈快且較不易逾時；設為 0 則可純做技術／基本面診斷。",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        lineHeight = 15.sp
                    )
                }

                HorizontalDivider()

                Text(
                    text = if (discoveredModels.isNotEmpty()) {
                        "選擇 Gemini 模型（已偵測到 ${discoveredModels.size} 個可用模型）"
                    } else {
                        "選擇 Gemini 模型"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Always show AUTO first
                    val autoOption = GeminiModelOption.AUTO
                    GeminiModelRadioRow(
                        label = autoOption.label,
                        desc = autoOption.desc,
                        selected = selectedModelId.equals(autoOption.modelId, ignoreCase = true),
                        onClick = { selectedModelId = autoOption.modelId }
                    )

                    if (discoveredModels.isNotEmpty()) {
                        // Show exact live models returned by Google for this user's API key
                        discoveredModels.forEach { liveModelId ->
                            val preset = GeminiModelOption.entries.firstOrNull {
                                it.modelId.equals(liveModelId, ignoreCase = true)
                            }
                            GeminiModelRadioRow(
                                label = preset?.label ?: liveModelId,
                                desc = preset?.desc ?: "API Key 實測可用模型 ($liveModelId)",
                                selected = selectedModelId.equals(liveModelId, ignoreCase = true),
                                onClick = { selectedModelId = liveModelId }
                            )
                        }
                    } else {
                        GeminiModelOption.entries
                            .filterNot { it == GeminiModelOption.AUTO }
                            .forEach { option ->
                                GeminiModelRadioRow(
                                    label = option.label,
                                    desc = option.desc,
                                    selected = selectedModelId.equals(option.modelId, ignoreCase = true),
                                    onClick = { selectedModelId = option.modelId }
                                )
                            }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(apiKeyInput.trim(), selectedModelId, selectedNewsCount)
                    onDismiss()
                }
            ) {
                Text("儲存設定")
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
private fun GeminiModelRadioRow(
    label: String,
    desc: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = desc,
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }
        }
    }
}

@Composable
private fun AiNewsCountSelectorRow(
    selectedCount: Int,
    availableNewsCount: Int?,
    accentColor: Color,
    showLabel: Boolean = true,
    onSelectCount: (Int) -> Unit
) {
    val safeSelected = sanitizeAiDiagnosisNewsCount(selectedCount)
    var textValue by remember { mutableStateOf(safeSelected.toString()) }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(safeSelected, isFocused) {
        if (!isFocused) {
            textValue = safeSelected.toString()
        } else if (textValue.isNotEmpty() && textValue.toIntOrNull() != safeSelected) {
            textValue = safeSelected.toString()
        }
    }

    val canDecrement = safeSelected > AI_DIAGNOSIS_NEWS_COUNT_MIN
    val canIncrement = safeSelected < AI_DIAGNOSIS_NEWS_COUNT_MAX
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (showLabel) Arrangement.SpaceBetween else Arrangement.spacedBy(10.dp)
    ) {
        if (showLabel) {
            val hintText = when {
                safeSelected == 0 -> "不帶入新聞"
                availableNewsCount != null -> "實送 ${availableNewsCount.coerceAtMost(safeSelected)} 則"
                else -> "0~$AI_DIAGNOSIS_NEWS_COUNT_MAX 則"
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "送出新聞則數",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = onSurfaceColor,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "($hintText)",
                    fontSize = 10.5.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Decrement (-) button
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = if (canDecrement) {
                    accentColor.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(enabled = canDecrement) {
                        val next = sanitizeAiDiagnosisNewsCount(safeSelected - 1)
                        textValue = next.toString()
                        onSelectCount(next)
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "−",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (canDecrement) accentColor else Color.Gray
                    )
                }
            }

            // Direct numeric input field
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isFocused) accentColor else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .width(48.dp)
                    .height(30.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    BasicTextField(
                        value = textValue,
                        onValueChange = { raw ->
                            val digits = raw.filter { it.isDigit() }.take(2)
                            textValue = digits
                            val parsed = digits.toIntOrNull()
                            if (parsed != null) {
                                val clamped = sanitizeAiDiagnosisNewsCount(parsed)
                                if (clamped != parsed) {
                                    textValue = clamped.toString()
                                }
                                onSelectCount(clamped)
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = TextStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = onSurfaceColor,
                            textAlign = TextAlign.Center
                        ),
                        cursorBrush = SolidColor(accentColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .onFocusChanged { state ->
                                isFocused = state.isFocused
                                if (!state.isFocused) {
                                    val parsed = textValue.toIntOrNull()
                                    val finalVal = sanitizeAiDiagnosisNewsCount(parsed ?: safeSelected)
                                    textValue = finalVal.toString()
                                    if (finalVal != safeSelected) {
                                        onSelectCount(finalVal)
                                    }
                                }
                            }
                    )
                }
            }

            // Increment (+) button
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = if (canIncrement) {
                    accentColor.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(enabled = canIncrement) {
                        val next = sanitizeAiDiagnosisNewsCount(safeSelected + 1)
                        textValue = next.toString()
                        onSelectCount(next)
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "+",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (canIncrement) accentColor else Color.Gray
                    )
                }
            }

            Text(
                text = "則",
                fontSize = 12.sp,
                color = Color.Gray,
                maxLines = 1,
                softWrap = false
            )
        }

        if (!showLabel) {
            Text(
                text = "(0~$AI_DIAGNOSIS_NEWS_COUNT_MAX)",
                fontSize = 11.sp,
                color = Color.Gray,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
