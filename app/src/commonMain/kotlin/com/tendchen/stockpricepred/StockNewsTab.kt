package com.tendchen.stockpricepred

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun NewsTabContent(
    newsData: StockNewsData?,
    analystData: AnalystInsightsData? = null,
    currentPrice: Double? = null,
    isTwMarket: Boolean = false,
    isMarketIndex: Boolean = false,
    onOpenArticle: (StockNewsItem) -> Unit,
    onRefresh: () -> Unit
) {
    val settingsStorage = remember { SettingsStorage() }
    var analystExpanded by remember(analystData?.symbol, newsData?.symbol) { mutableStateOf(true) }
    var showAllAnalyst by remember(newsData?.symbol) { mutableStateOf(false) }
    var newsExpanded by remember(newsData?.symbol) { mutableStateOf(true) }
    var showAllNews by remember {
        mutableStateOf(settingsStorage.getString("news_display_all", "false") == "true")
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (isMarketIndex) {
            // 1. Market Index Analyst / Research Commentary Card (大盤分析師與研究觀點)
            MarketAnalystArticlesCard(
                newsData = newsData,
                isTwMarket = isTwMarket,
                isExpanded = analystExpanded,
                onToggleExpanded = { analystExpanded = !analystExpanded },
                showAll = showAllAnalyst,
                onSetShowAll = { showAllAnalyst = it },
                onOpenArticle = onOpenArticle,
                onRefresh = onRefresh
            )
        } else {
            // 1. Stock Analyst Insights Card (推薦走勢 / 目標價 vs 目前價位 / 近期評級) - Collapsible
            AnalystInsightsCard(
                analystData = analystData,
                liveCurrentPrice = currentPrice,
                isTwMarket = isTwMarket,
                isExpanded = analystExpanded,
                onToggleExpanded = { analystExpanded = !analystExpanded }
            )
        }

        // 2. News Card (最新個股新聞 / 最新大盤新聞 - 可展開/收折 + 切換最近5則/全部)
        StockNewsSectionCard(
            newsData = newsData,
            isMarketIndex = isMarketIndex,
            isExpanded = newsExpanded,
            onToggleExpanded = { newsExpanded = !newsExpanded },
            showAllNews = showAllNews,
            onSetShowAllNews = { all ->
                showAllNews = all
                settingsStorage.putString("news_display_all", all.toString())
            },
            onOpenArticle = onOpenArticle,
            onRefresh = onRefresh
        )
    }
}

@Composable
private fun MarketAnalystArticlesCard(
    newsData: StockNewsData?,
    isTwMarket: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    showAll: Boolean,
    onSetShowAll: (Boolean) -> Unit,
    onOpenArticle: (StockNewsItem) -> Unit,
    onRefresh: () -> Unit
) {
    val articles = newsData?.analystArticles.orEmpty()
    val totalCount = articles.size
    val cardTitle = if (isTwMarket) "大盤分析師／研究觀點" else "華爾街大盤觀點與分析"

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = cardTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (totalCount > 0) {
                        Text(
                            text = "($totalCount 則)",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "重新整理分析師觀點",
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "收折分析師觀點" else "展開分析師觀點",
                        tint = Color.Gray
                    )
                }
            }

            if (isExpanded) {
                when {
                    newsData == null || newsData.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                Text(text = "正在載入大盤分析師觀點...", fontSize = 13.sp, color = Color.Gray)
                            }
                        }
                    }

                    articles.isEmpty() -> {
                        Text(
                            text = "目前尚無最新大盤分析師／研究機構觀點文章。",
                            fontSize = 12.5.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    }

                    else -> {
                        if (totalCount > 5) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (showAll) "顯示全部 $totalCount 則" else "顯示最近 5 則",
                                    fontSize = 11.sp,
                                    color = Color.Gray,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                ) {
                                    Row(modifier = Modifier.padding(2.dp)) {
                                        NewsLimitChip(
                                            text = "最近5則",
                                            selected = !showAll,
                                            onClick = { onSetShowAll(false) }
                                        )
                                        NewsLimitChip(
                                            text = "全部",
                                            selected = showAll,
                                            onClick = { onSetShowAll(true) }
                                        )
                                    }
                                }
                            }
                        }

                        val visible = if (showAll) articles else articles.take(5)
                        visible.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                            NewsListItemRow(
                                item = item,
                                onClick = { onOpenArticle(item) }
                            )
                        }

                        if (!showAll && totalCount > 5) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            TextButton(
                                onClick = { onSetShowAll(true) },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                Text(
                                    text = "顯示全部 $totalCount 則分析觀點",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockNewsSectionCard(
    newsData: StockNewsData?,
    isMarketIndex: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    showAllNews: Boolean,
    onSetShowAllNews: (Boolean) -> Unit,
    onOpenArticle: (StockNewsItem) -> Unit,
    onRefresh: () -> Unit
) {
    val totalCount = newsData?.items?.size ?: 0
    val titleText = if (isMarketIndex) "最新大盤新聞" else "最新個股新聞"
    val loadingText = if (isMarketIndex) "正在載入大盤新聞..." else "正在載入個股新聞..."
    val emptyText = if (isMarketIndex) "目前查無最新大盤新聞" else "目前查無此個股之相關新聞"

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header (collapsible) + Refresh
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = titleText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (totalCount > 0) {
                        Text(
                            text = "($totalCount 則)",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "重新整理消息面",
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "收折新聞" else "展開新聞",
                        tint = Color.Gray
                    )
                }
            }

            if (isExpanded) {
                when {
                    newsData == null || newsData.isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                Text(text = loadingText, fontSize = 13.sp, color = Color.Gray)
                            }
                        }
                    }

                    newsData.items.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = newsData.errorMessage ?: emptyText,
                                fontSize = 13.sp,
                                color = Color.Gray
                            )
                            OutlinedButton(onClick = onRefresh) {
                                Text("重試")
                            }
                        }
                    }

                    else -> {
                        // Segmented toggle: 最近5則 | 全部
                        if (totalCount > 5) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (showAllNews) "顯示全部 $totalCount 則" else "顯示最近 5 則",
                                    fontSize = 11.sp,
                                    color = Color.Gray,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                ) {
                                    Row(modifier = Modifier.padding(2.dp)) {
                                        NewsLimitChip(
                                            text = "最近5則",
                                            selected = !showAllNews,
                                            onClick = { onSetShowAllNews(false) }
                                        )
                                        NewsLimitChip(
                                            text = "全部",
                                            selected = showAllNews,
                                            onClick = { onSetShowAllNews(true) }
                                        )
                                    }
                                }
                            }
                        }

                        val visibleItems = if (showAllNews) newsData.items else newsData.items.take(5)
                        visibleItems.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                            NewsListItemRow(
                                item = item,
                                onClick = { onOpenArticle(item) }
                            )
                        }

                        if (!showAllNews && totalCount > 5) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            TextButton(
                                onClick = { onSetShowAllNews(true) },
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(vertical = 2.dp)
                            ) {
                                Text(
                                    text = "顯示全部 $totalCount 則新聞",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsLimitChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun NewsListItemRow(
    item: StockNewsItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (item.source.isNotBlank()) {
                    Surface(
                        modifier = Modifier.weight(1f, fill = false),
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = item.source,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (item.publishedAt.isNotBlank()) {
                    Text(
                        text = item.publishedAt,
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Text(
                text = "全文 ›",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false
            )
        }

        Text(
            text = item.title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 21.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        if (item.summary.isNotBlank()) {
            Text(
                text = item.summary,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun NewsArticleReaderScreen(
    symbol: String,
    displayName: String,
    article: NewsArticleContent,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val uriHandler = LocalUriHandler.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    var largeFont by remember { mutableStateOf(false) }
    var copiedAll by remember(article.url) { mutableStateOf(false) }

    LaunchedEffect(copiedAll) {
        if (copiedAll) {
            delay(2000L)
            copiedAll = false
        }
    }

    PlatformBackHandler(enabled = true, onBack = onBack)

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
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回新聞列表"
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    val headerName = if (displayName != symbol) "$displayName ($symbol)" else symbol
                    Text(
                        text = "新聞內文",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = headerName,
                        fontSize = 12.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!article.isLoading && article.paragraphs.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            val fullText = buildString {
                                append(article.title)
                                append("\n\n")
                                append(article.paragraphs.joinToString("\n\n"))
                            }
                            clipboardManager.setText(AnnotatedString(fullText))
                            copiedAll = true
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (copiedAll) "已複製" else "複製全文",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                TextButton(
                    onClick = { largeFont = !largeFont },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (largeFont) "標準字" else "放大字",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                SelectionContainer {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = article.title,
                            fontSize = if (largeFont) 22.sp else 19.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = if (largeFont) 31.sp else 27.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        DisableSelection {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (article.source.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Text(
                                                text = article.source,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                    if (article.publishedAt.isNotBlank()) {
                                        Text(
                                            text = article.publishedAt,
                                            fontSize = 12.sp,
                                            color = Color.Gray,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }

                        if (!article.isLoading) {
                            if (!article.errorMessage.isNullOrBlank()) {
                                DisableSelection {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = article.errorMessage,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }

                            val bodyFontSize = if (largeFont) 18.sp else 15.sp
                            val bodyLineHeight = if (largeFont) 30.sp else 25.sp
                            article.paragraphs.forEach { paragraph ->
                                Text(
                                    text = paragraph,
                                    fontSize = bodyFontSize,
                                    lineHeight = bodyLineHeight,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (article.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(30.dp))
                            Text(text = "正在抓取新聞全文...", fontSize = 13.sp, color = Color.Gray)
                        }
                    }
                } else if (article.url.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching { uriHandler.openUri(article.url) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = "在瀏覽器開啟原文", fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

private val RatingStrongBuyColor = Color(0xFF1B5E20)
private val RatingBuyColor = Color(0xFF43A047)
private val RatingHoldColor = Color(0xFFF9A825)
private val RatingSellColor = Color(0xFFFB8C00)
private val RatingStrongSellColor = Color(0xFFE53935)
private val CurrentPricePinColor = Color(0xFFFF6F00)
private val TargetMeanColor = Color(0xFF1565C0)

@Composable
private fun AnalystInsightsCard(
    analystData: AnalystInsightsData?,
    liveCurrentPrice: Double?,
    isTwMarket: Boolean,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit
) {
    val summary = analystData?.targetSummary
    val consensusInfo = remember(summary?.recommendationKey, summary?.recommendationMean) {
        consensusLabelAndColor(summary?.recommendationKey.orEmpty(), summary?.recommendationMean)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Card Header (collapsible)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "分析師看法",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (consensusInfo != null) {
                        val (label, badgeColor) = consensusInfo
                        val scoreText = summary?.recommendationMean?.let { mean ->
                            " ${((mean * 10.0).roundToInt() / 10.0)}"
                        }.orEmpty()
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$label$scoreText",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = badgeColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "收折分析師看法" else "展開分析師看法",
                    tint = Color.Gray
                )
            }

            if (isExpanded) {
                when {
                    analystData == null || analystData.isLoading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "正在載入分析師目標價與評級...", fontSize = 12.sp, color = Color.Gray)
                        }
                    }

                    !analystData.hasAnyData -> {
                        Text(
                            text = analystData.errorMessage ?: "目前查無此標的之分析師評級資料",
                            fontSize = 13.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }

                    else -> {
                        val effectiveCurrent = liveCurrentPrice ?: summary?.currentPrice

                        // Section A: Target Price Range vs Current Price
                        if (summary != null && (summary.targetLow != null || summary.targetMean != null || summary.targetHigh != null)) {
                            AnalystTargetPriceSection(
                                summary = summary,
                                currentPrice = effectiveCurrent,
                                isTwMarket = isTwMarket
                            )
                        }

                        // Section B: Recommendation Trend (4 months stacked bar)
                        val validTrends = analystData.trendPeriods.filter { it.total > 0 }
                        if (validTrends.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            AnalystRecommendationTrendSection(trends = validTrends)
                        }

                        // Section C: Recent Upgrade/Downgrade History
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        AnalystRecentRatingsSection(
                            ratings = analystData.recentRatings,
                            isTwMarket = isTwMarket
                        )
                    }
                }
            }
        }
    }
}

private fun consensusLabelAndColor(key: String, mean: Double?): Pair<String, Color>? {
    return when (key.lowercase()) {
        "strong_buy", "strongbuy" -> "積極買進" to RatingStrongBuyColor
        "buy" -> "買進" to RatingBuyColor
        "hold" -> "持有" to RatingHoldColor
        "underperform", "sell" -> "賣出" to RatingSellColor
        "strong_sell", "strongsell" -> "積極賣出" to RatingStrongSellColor
        else -> when {
            mean == null -> null
            mean <= 1.5 -> "積極買進" to RatingStrongBuyColor
            mean <= 2.5 -> "買進" to RatingBuyColor
            mean <= 3.5 -> "持有" to RatingHoldColor
            mean <= 4.3 -> "賣出" to RatingSellColor
            else -> "積極賣出" to RatingStrongSellColor
        }
    }
}

private fun analystTrendColor(isPositive: Boolean, isTwMarket: Boolean): Color {
    return if (isTwMarket) {
        if (isPositive) Color(0xFFE53935) else Color(0xFF43A047)
    } else {
        if (isPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
    }
}

private fun formatDiffPct(target: Double, current: Double?): Pair<String, Boolean>? {
    if (current == null || current <= 0.0) return null
    val pct = (target - current) / current * 100.0
    val rounded = (abs(pct) * 10.0).roundToInt() / 10.0
    val sign = if (pct >= 0.0) "+" else "-"
    return "$sign$rounded%" to (pct >= 0.0)
}

@Composable
private fun AnalystTargetPriceSection(
    summary: AnalystTargetSummary,
    currentPrice: Double?,
    isTwMarket: Boolean
) {
    val low = summary.targetLow
    val mean = summary.targetMean
    val high = summary.targetHigh
    val pricePrefix = if (isTwMarket) "" else "$"

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "分析師目標價 vs 目前價位",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (summary.numberOfAnalysts != null) {
                Text(
                    text = "共 ${summary.numberOfAnalysts} 位分析師",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Visual Price Target Range Gauge
        val allPoints = listOfNotNull(low, mean, high, currentPrice)
        if (allPoints.size >= 2) {
            val minVal = allPoints.min()
            val maxVal = allPoints.max()
            val span = (maxVal - minVal).takeIf { it > 0.0 } ?: 1.0
            val padMin = minVal - span * 0.06
            val padMax = maxVal + span * 0.06
            val padSpan = (padMax - padMin).coerceAtLeast(1e-6)
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            val surfaceColor = MaterialTheme.colorScheme.surface

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
            ) {
                val hPad = 14.dp.toPx()
                val usableW = (size.width - hPad * 2f).coerceAtLeast(1f)
                val centerY = size.height / 2f
                val trackH = 7.dp.toPx()

                fun xFor(v: Double): Float {
                    val ratio = ((v - padMin) / padSpan).toFloat().coerceIn(0f, 1f)
                    return hPad + usableW * ratio
                }

                // Full background track
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(hPad, centerY - trackH / 2f),
                    size = Size(usableW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )

                // Target [Low..High] range fill
                if (low != null && high != null && high >= low) {
                    val xLow = xFor(low)
                    val xHigh = xFor(high)
                    drawRoundRect(
                        color = TargetMeanColor.copy(alpha = 0.28f),
                        topLeft = Offset(xLow, centerY - trackH / 2f),
                        size = Size((xHigh - xLow).coerceAtLeast(4f), trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    )
                    // Low & High end ticks
                    drawCircle(color = TargetMeanColor.copy(alpha = 0.7f), radius = 4.dp.toPx(), center = Offset(xLow, centerY))
                    drawCircle(color = TargetMeanColor.copy(alpha = 0.7f), radius = 4.dp.toPx(), center = Offset(xHigh, centerY))
                }

                // Average Target marker (blue vertical tick + circle)
                if (mean != null) {
                    val xMean = xFor(mean)
                    drawLine(
                        color = TargetMeanColor,
                        start = Offset(xMean, centerY - 11.dp.toPx()),
                        end = Offset(xMean, centerY + 11.dp.toPx()),
                        strokeWidth = 2.5.dp.toPx()
                    )
                    drawCircle(color = surfaceColor, radius = 5.5.dp.toPx(), center = Offset(xMean, centerY))
                    drawCircle(color = TargetMeanColor, radius = 4.dp.toPx(), center = Offset(xMean, centerY))
                }

                // Current Price marker (prominent amber-orange pin)
                if (currentPrice != null) {
                    val xCur = xFor(currentPrice)
                    drawCircle(color = surfaceColor, radius = 7.5.dp.toPx(), center = Offset(xCur, centerY))
                    drawCircle(color = CurrentPricePinColor, radius = 5.5.dp.toPx(), center = Offset(xCur, centerY))
                }
            }
        }

        // 4 Summary Columns: 最低 / 平均 / 最高 / 目前
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TargetPriceMetricTile(
                label = "最低",
                priceText = low?.let { "$pricePrefix${formatPriceText(it)}" } ?: "--",
                diffInfo = low?.let { formatDiffPct(it, currentPrice) },
                isTwMarket = isTwMarket,
                accentColor = null,
                modifier = Modifier.weight(1f)
            )
            TargetPriceMetricTile(
                label = "平均",
                priceText = mean?.let { "$pricePrefix${formatPriceText(it)}" } ?: "--",
                diffInfo = mean?.let { formatDiffPct(it, currentPrice) },
                isTwMarket = isTwMarket,
                accentColor = TargetMeanColor,
                modifier = Modifier.weight(1f)
            )
            TargetPriceMetricTile(
                label = "最高",
                priceText = high?.let { "$pricePrefix${formatPriceText(it)}" } ?: "--",
                diffInfo = high?.let { formatDiffPct(it, currentPrice) },
                isTwMarket = isTwMarket,
                accentColor = null,
                modifier = Modifier.weight(1f)
            )
            TargetPriceMetricTile(
                label = "目前",
                priceText = currentPrice?.let { "$pricePrefix${formatPriceText(it)}" } ?: "--",
                diffInfo = null,
                isTwMarket = isTwMarket,
                accentColor = CurrentPricePinColor,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TargetPriceMetricTile(
    label: String,
    priceText: String,
    diffInfo: Pair<String, Boolean>?,
    isTwMarket: Boolean,
    accentColor: Color?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (accentColor != null) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
                Text(
                    text = label,
                    fontSize = 11.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Text(
                text = priceText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (diffInfo != null) {
                Text(
                    text = diffInfo.first,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = analystTrendColor(diffInfo.second, isTwMarket),
                    maxLines = 1,
                    softWrap = false
                )
            } else {
                Text(
                    text = if (label == "目前") "現價" else " ",
                    fontSize = 10.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun AnalystRecommendationTrendSection(
    trends: List<AnalystTrendPeriod>
) {
    val maxTotal = (trends.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1)
    val latest = trends.last()
    val maxBarHeight = 88.dp

    fun periodLabel(period: String): String = when (period) {
        "-3m" -> "3個月前"
        "-2m" -> "2個月前"
        "-1m" -> "上個月"
        "0m" -> "本月"
        else -> period
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "推薦走勢 (近 ${trends.size} 個月)",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "本月共 ${latest.total} 位",
                fontSize = 11.sp,
                color = Color.Gray,
                maxLines = 1,
                softWrap = false
            )
        }

        // Stacked vertical bars
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            trends.forEach { item ->
                val barTotalHeight = maxBarHeight * (item.total.toFloat() / maxTotal.toFloat()).coerceIn(0.12f, 1f)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = item.total.toString(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Box(
                        modifier = Modifier
                            .height(maxBarHeight)
                            .width(30.dp),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Column(
                            modifier = Modifier
                                .width(26.dp)
                                .height(barTotalHeight)
                                .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                        ) {
                            // Top to bottom: StrongSell -> Sell -> Hold -> Buy -> StrongBuy
                            val segments = listOf(
                                item.strongSell to RatingStrongSellColor,
                                item.sell to RatingSellColor,
                                item.hold to RatingHoldColor,
                                item.buy to RatingBuyColor,
                                item.strongBuy to RatingStrongBuyColor
                            )
                            segments.forEach { (count, segColor) ->
                                if (count > 0) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(count.toFloat())
                                            .background(segColor)
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = periodLabel(item.period),
                        fontSize = 11.sp,
                        fontWeight = if (item.period == "0m") FontWeight.Bold else FontWeight.Normal,
                        color = if (item.period == "0m") MaterialTheme.colorScheme.onSurface else Color.Gray,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Compact 2-row legend with latest month counts
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                RatingLegendChip("積極買進", latest.strongBuy, RatingStrongBuyColor)
                RatingLegendChip("買進", latest.buy, RatingBuyColor)
                RatingLegendChip("持有", latest.hold, RatingHoldColor)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                RatingLegendChip("賣出", latest.sell, RatingSellColor)
                RatingLegendChip("積極賣出", latest.strongSell, RatingStrongSellColor)
            }
        }
    }
}

@Composable
private fun RatingLegendChip(
    label: String,
    count: Int,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = "$label $count",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun AnalystRecentRatingsSection(
    ratings: List<AnalystRatingEvent>,
    isTwMarket: Boolean
) {
    var showAll by remember(ratings) { mutableStateOf(false) }
    val pricePrefix = if (isTwMarket) "" else "$"

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "近期機構評級",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (ratings.isNotEmpty()) {
                Text(
                    text = "近 ${ratings.size} 筆",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (ratings.isEmpty()) {
            Text(
                text = "暫無近期機構個別評級異動紀錄",
                fontSize = 12.sp,
                color = Color.Gray
            )
        } else {
            val visibleRatings = if (showAll) ratings else ratings.take(5)
            visibleRatings.forEachIndexed { idx, event ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                }
                AnalystRatingEventRow(
                    event = event,
                    pricePrefix = pricePrefix,
                    isTwMarket = isTwMarket
                )
            }

            if (ratings.size > 5) {
                TextButton(
                    onClick = { showAll = !showAll },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    Text(
                        text = if (showAll) "收折評級列表" else "展開更多 (共 ${ratings.size} 筆)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun AnalystRatingEventRow(
    event: AnalystRatingEvent,
    pricePrefix: String,
    isTwMarket: Boolean
) {
    val (actionLabel, actionColor) = when (event.action) {
        "init" -> "首次評級" to Color(0xFF1565C0)
        "up" -> "升評" to analystTrendColor(isPositive = true, isTwMarket = isTwMarket)
        "down" -> "降評" to analystTrendColor(isPositive = false, isTwMarket = isTwMarket)
        "reit" -> "重申" to Color(0xFF607D8B)
        "main" -> "持平" to Color(0xFF607D8B)
        else -> "評級" to Color.Gray
    }

    val gradeText = when {
        event.fromGrade.isNotBlank() && event.toGrade.isNotBlank() && event.fromGrade != event.toGrade ->
            "${event.fromGrade} → ${event.toGrade}"
        event.toGrade.isNotBlank() -> event.toGrade
        else -> event.fromGrade
    }

    val ptCurr = event.currentPriceTarget
    val ptPrior = event.priorPriceTarget
    val ptText = when {
        ptCurr != null && ptPrior != null && abs(ptCurr - ptPrior) > 0.001 ->
            "目標價 $pricePrefix${formatPriceText(ptPrior)} → $pricePrefix${formatPriceText(ptCurr)}"
        ptCurr != null ->
            "目標價 $pricePrefix${formatPriceText(ptCurr)}"
        else -> ""
    }
    val ptColor = when {
        ptCurr != null && ptPrior != null && ptCurr > ptPrior ->
            analystTrendColor(isPositive = true, isTwMarket = isTwMarket)
        ptCurr != null && ptPrior != null && ptCurr < ptPrior ->
            analystTrendColor(isPositive = false, isTwMarket = isTwMarket)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = actionColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = actionLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = actionColor,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = event.firm,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (event.date.isNotBlank()) {
                Text(
                    text = event.date,
                    fontSize = 11.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        if (gradeText.isNotBlank() || ptText.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = gradeText,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                )
                if (ptText.isNotBlank()) {
                    Text(
                        text = ptText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = ptColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
