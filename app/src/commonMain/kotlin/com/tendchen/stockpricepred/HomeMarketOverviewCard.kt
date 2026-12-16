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
import kotlin.math.roundToInt

enum class MarketOverviewStance(val label: String) {
    STRONG_BULL("強勢普漲"),
    BULL_ROTATION("偏多輪動"),
    MIXED("震盪分化"),
    WEAK_PULLBACK("偏弱整理"),
    BROAD_BEAR("普遍走弱")
}

data class MarketOverviewAnalysis(
    val board: SectorBoard,
    val stance: MarketOverviewStance,
    val upCount: Int,
    val flatCount: Int,
    val downCount: Int,
    val totalCount: Int,
    val breadthPct: Int,
    val headline: String,
    val insights: List<String>,
    val topGainers: List<SectorPerformanceItem>,
    val topLosers: List<SectorPerformanceItem>
)

internal fun analyzeMarketOverview(
    board: SectorBoard,
    sectors: List<SectorPerformanceItem>,
    twQuotes: Map<TwMarketIndex, StockQuote> = emptyMap(),
    usQuotes: Map<UsMarketIndex, StockQuote> = emptyMap()
): MarketOverviewAnalysis? {
    val isTw = board.isTwMarket
    val hasIndexData = if (isTw) twQuotes.isNotEmpty() else usQuotes.isNotEmpty()
    if (sectors.isEmpty() && !hasIndexData) return null

    val flatThreshold = 0.005
    val upCount = sectors.count { it.percentChange > flatThreshold }
    val downCount = sectors.count { it.percentChange < -flatThreshold }
    val flatCount = sectors.size - upCount - downCount
    val totalCount = sectors.size
    val breadthPct = if (totalCount > 0) ((upCount.toDouble() / totalCount) * 100.0).roundToInt() else 50

    val sortedDesc = sectors.sortedByDescending { it.percentChange }
    val topGainers = sortedDesc.take(3)
    val topLosers = sortedDesc.reversed().take(3)

    // Primary index quote representing this board
    val primaryQuote: StockQuote? = when (board) {
        SectorBoard.TW_LISTED -> twQuotes[TwMarketIndex.TAIEX] ?: twQuotes.values.firstOrNull()
        SectorBoard.TW_OTC -> twQuotes[TwMarketIndex.TPEX] ?: twQuotes.values.firstOrNull()
        SectorBoard.US_SECTORS -> usQuotes[UsMarketIndex.SP500] ?: usQuotes[UsMarketIndex.NASDAQ] ?: usQuotes.values.firstOrNull()
    }
    val primaryPct = primaryQuote?.percentChange ?: sectors.map { it.percentChange }.takeIf { it.isNotEmpty() }?.average() ?: 0.0

    val stance = when {
        totalCount > 0 -> when {
            primaryPct >= 0.8 && breadthPct >= 70 -> MarketOverviewStance.STRONG_BULL
            primaryPct <= -0.8 && breadthPct <= 30 -> MarketOverviewStance.BROAD_BEAR
            primaryPct >= 0.2 && breadthPct >= 52 -> MarketOverviewStance.BULL_ROTATION
            primaryPct <= -0.2 && breadthPct <= 48 -> MarketOverviewStance.WEAK_PULLBACK
            breadthPct >= 68 -> MarketOverviewStance.BULL_ROTATION
            breadthPct <= 32 -> MarketOverviewStance.WEAK_PULLBACK
            else -> MarketOverviewStance.MIXED
        }
        else -> when {
            primaryPct >= 1.0 -> MarketOverviewStance.STRONG_BULL
            primaryPct >= 0.25 -> MarketOverviewStance.BULL_ROTATION
            primaryPct <= -1.0 -> MarketOverviewStance.BROAD_BEAR
            primaryPct <= -0.25 -> MarketOverviewStance.WEAK_PULLBACK
            else -> MarketOverviewStance.MIXED
        }
    }

    val insights = mutableListOf<String>()

    // 1. Cross-index style / capital rotation analysis
    val styleInsight: String? = if (isTw) {
        val taiex = twQuotes[TwMarketIndex.TAIEX]
        val tpex = twQuotes[TwMarketIndex.TPEX]
        if (taiex != null && tpex != null) {
            val tPct = taiex.percentChange
            val oPct = tpex.percentChange
            val diff = tPct - oPct
            when {
                tPct > 0.15 && oPct > 0.15 && diff >= 0.45 ->
                    "大型權值領漲加權(${formatSignedPct(tPct)})，漲勢明顯強於上櫃中小型(${formatSignedPct(oPct)})。"
                tPct > 0.15 && oPct > 0.15 && diff <= -0.45 ->
                    "櫃買(${formatSignedPct(oPct)})表現強於加權(${formatSignedPct(tPct)})，上櫃中小型股相對更加強勢。"
                tPct > 0.15 && oPct < -0.15 ->
                    "加權(${formatSignedPct(tPct)})走揚、櫃買(${formatSignedPct(oPct)})偏弱，上市大型股與上櫃中小型股呈現分歧。"
                tPct < -0.15 && oPct > 0.15 ->
                    "加權(${formatSignedPct(tPct)})拉回，櫃買(${formatSignedPct(oPct)})逆勢走揚，上櫃中小型股相對抗跌。"
                tPct > 0.15 && oPct > 0.15 ->
                    "加權(${formatSignedPct(tPct)})與櫃買(${formatSignedPct(oPct)})同步走揚，上市與上櫃動能均衡。"
                tPct < -0.15 && oPct < -0.15 ->
                    "加權(${formatSignedPct(tPct)})與櫃買(${formatSignedPct(oPct)})同步回檔，盤面賣壓偏重宜控管風險。"
                else ->
                    "加權(${formatSignedPct(tPct)})與櫃買(${formatSignedPct(oPct)})於平盤附近狹幅震盪整理。"
            }
        } else {
            primaryQuote?.let {
                val idxName = if (board == SectorBoard.TW_OTC) "櫃買指數" else "加權指數"
                "$idxName 變動 ${formatSignedPct(it.percentChange)}，觀察盤面類股輪動節奏。"
            }
        }
    } else {
        val sp = usQuotes[UsMarketIndex.SP500]
        val ndq = usQuotes[UsMarketIndex.NASDAQ]
        val dow = usQuotes[UsMarketIndex.DOW]
        val sox = usQuotes[UsMarketIndex.SOX]
        val techAvg = listOfNotNull(ndq?.percentChange, sox?.percentChange).takeIf { it.isNotEmpty() }?.average()
        val dowPct = dow?.percentChange
        val spPct = sp?.percentChange
        when {
            techAvg != null && dowPct != null && techAvg >= 0.4 && (techAvg - dowPct) >= 0.45 ->
                "科技與費半領軍上攻（科技均 ${formatSignedPct(techAvg)} vs 道瓊 ${formatSignedPct(dowPct)}），市場風險偏好偏高（Risk-On）。"
            techAvg != null && dowPct != null && dowPct >= 0.2 && (dowPct - techAvg) >= 0.45 ->
                "道瓊價值股(${formatSignedPct(dowPct)})表現優於科技／費半(${formatSignedPct(techAvg)})，資金偏向防禦與價值輪動。"
            techAvg != null && dowPct != null && techAvg <= -0.5 && dowPct <= -0.3 ->
                "科技與傳統藍籌同步承壓，市場風險偏好降溫（Risk-Off），留意高檔波動。"
            spPct != null && ndq != null && spPct >= 0.3 && ndq.percentChange >= 0.3 ->
                "標普(${formatSignedPct(spPct)})與那指(${formatSignedPct(ndq.percentChange)})同步走揚，美股多頭氣氛穩健。"
            spPct != null && dowPct != null && spPct <= -0.3 && dowPct <= -0.3 ->
                "美股主要指數普遍拉回（標普 ${formatSignedPct(spPct)}），短線偏向保守整理。"
            spPct != null ->
                "標普 500 變動 ${formatSignedPct(spPct)}，主要指數維持區間震盪整理。"
            else -> null
        }
    }
    if (styleInsight != null) insights += styleInsight

    // 2. Sector breadth & leadership insight
    if (totalCount > 0) {
        val boardShort = when (board) {
            SectorBoard.TW_LISTED -> "上市"
            SectorBoard.TW_OTC -> "上櫃"
            SectorBoard.US_SECTORS -> "美股"
        }
        val leadersText = topGainers.take(2).joinToString("、") { "${it.name}(${formatSignedPct(it.percentChange)})" }
        val laggardsText = topLosers.take(2).joinToString("、") { "${it.name}(${formatSignedPct(it.percentChange)})" }

        val defensiveNote = if (!isTw) {
            val defCodes = setOf("XLP", "XLU", "XLV")
            val growthCodes = setOf("XLK", "SMH", "XLY", "XLC")
            val defAvg = sectors.filter { it.code in defCodes }.map { it.percentChange }.takeIf { it.isNotEmpty() }?.average()
            val growthAvg = sectors.filter { it.code in growthCodes }.map { it.percentChange }.takeIf { it.isNotEmpty() }?.average()
            when {
                defAvg != null && growthAvg != null && defAvg > 0.1 && (defAvg - growthAvg) >= 0.5 ->
                    "；防禦型類股相對抗跌。"
                defAvg != null && growthAvg != null && growthAvg > 0.2 && (growthAvg - defAvg) >= 0.6 ->
                    "；成長／科技類股主導攻勢。"
                else -> "。"
            }
        } else {
            "。"
        }
        insights += "${boardShort}類股上漲 $upCount / 下跌 $downCount 類（廣度 ${breadthPct}%），領漲：$leadersText；相對弱勢：$laggardsText$defensiveNote"
    }

    // 3. Intraday high/low range position of the active board index
    if (primaryQuote != null && primaryQuote.dayHigh != null && primaryQuote.dayLow != null) {
        val hi = primaryQuote.dayHigh
        val lo = primaryQuote.dayLow
        val cur = primaryQuote.currentPrice
        val span = hi - lo
        if (cur > 0.0 && span / cur >= 0.004) {
            val pos = ((cur - lo) / span).coerceIn(0.0, 1.0)
            val idxName = when (board) {
                SectorBoard.TW_LISTED -> "加權指數"
                SectorBoard.TW_OTC -> "櫃買指數"
                SectorBoard.US_SECTORS -> "美股大盤"
            }
            val posNote = when {
                pos >= 0.78 -> "${idxName}維持當日相對高檔區，盤中承接買盤力道穩健。"
                pos <= 0.25 -> "${idxName}落於當日相對低檔區，上方壓力尚待消化。"
                else -> "${idxName}目前處於當日高低區間中段，呈現震盪換手。"
            }
            insights += posNote
        }
    }

    val headline = styleInsight
        ?: if (totalCount > 0) {
            val top1 = topGainers.firstOrNull()
            val leadPart = top1?.let { "，領漲 ${it.name} ${formatSignedPct(it.percentChange)}" }.orEmpty()
            "上漲 $upCount / 下跌 $downCount 類（廣度 ${breadthPct}%）$leadPart"
        } else {
            "目前大盤呈現${stance.label}格局"
        }

    return MarketOverviewAnalysis(
        board = board,
        stance = stance,
        upCount = upCount,
        flatCount = flatCount,
        downCount = downCount,
        totalCount = totalCount,
        breadthPct = breadthPct,
        headline = headline,
        insights = insights,
        topGainers = topGainers,
        topLosers = topLosers
    )
}

private fun formatSignedPct(pct: Double): String {
    if (abs(pct) < 0.005) return "0.00%"
    val sign = if (pct > 0.0) "+" else ""
    return "$sign${formatPriceText(pct)}%"
}

@Composable
internal fun HomeMarketOverviewCard(
    isTwMarket: Boolean,
    selectedBoard: SectorBoard,
    sectorsData: MarketSectorsData?,
    twQuotes: Map<TwMarketIndex, StockQuote>,
    usQuotes: Map<UsMarketIndex, StockQuote>,
    isExpanded: Boolean,
    isDetailed: Boolean,
    onToggleExpanded: () -> Unit,
    onSetDetailed: (Boolean) -> Unit = {},
    onSelectTwBoard: (SectorBoard) -> Unit = {},
    allowDetailToggle: Boolean = true,
    onOpenDetail: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var sortDescending by remember(selectedBoard) { mutableStateOf(true) }
    var showAll by remember(selectedBoard) { mutableStateOf(false) }

    val sectors = sectorsData?.sectors.orEmpty()
    val analysis = remember(selectedBoard, sectors, twQuotes, usQuotes) {
        analyzeMarketOverview(
            board = selectedBoard,
            sectors = sectors,
            twQuotes = twQuotes,
            usQuotes = usQuotes
        )
    }

    val upColor = trendColor(isPositive = true, isTwMarket = isTwMarket)
    val downColor = trendColor(isPositive = false, isTwMarket = isTwMarket)
    val stanceColor = when (analysis?.stance) {
        MarketOverviewStance.STRONG_BULL, MarketOverviewStance.BULL_ROTATION -> upColor
        MarketOverviewStance.BROAD_BEAR, MarketOverviewStance.WEAK_PULLBACK -> downColor
        MarketOverviewStance.MIXED, null -> MaterialTheme.colorScheme.primary
    }

    val title = if (isTwMarket) "台股大盤分析與類股" else "美股大盤分析與類股"
    val collapsedSubtitle = remember(analysis, selectedBoard, sectorsData?.isLoading) {
        when {
            sectorsData?.isLoading == true && sectors.isEmpty() -> "載入類股漲跌中…"
            analysis != null && analysis.totalCount > 0 -> {
                val boardTag = if (isTwMarket) "${if (selectedBoard == SectorBoard.TW_OTC) "上櫃" else "上市"} " else ""
                val top1 = analysis.topGainers.firstOrNull()
                val topPart = top1?.let { " · 領漲 ${it.name} ${formatSignedPct(it.percentChange)}" }.orEmpty()
                "${boardTag}漲${analysis.upCount}/跌${analysis.downCount}$topPart"
            }
            analysis != null -> analysis.headline
            else -> "點擊展開大盤分析與類股漲跌"
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Header row: clickable to expand / collapse
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = title,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (analysis != null) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = stanceColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = analysis.stance.label,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = stanceColor,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    if (!isExpanded) {
                        Text(
                            text = collapsedSubtitle,
                            fontSize = 11.5.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (onOpenDetail != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onOpenDetail)
                        ) {
                            Text(
                                text = "詳細 ›",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "收合大盤分析與類股" else "展開大盤分析與類股",
                        tint = Color.Gray
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    // Control strip: Board switcher (TW 上市/上櫃) or US meta + optional 精簡/詳細 toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isTwMarket) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf(SectorBoard.TW_LISTED, SectorBoard.TW_OTC).forEach { boardOpt ->
                                    val selected = selectedBoard == boardOpt
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable { onSelectTwBoard(boardOpt) }
                                            .padding(horizontal = 10.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = boardOpt.label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        } else {
                            val updatedLabel = sectorsData?.lastUpdated?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                            Text(
                                text = "美股 12 大類股 ETF$updatedLabel",
                                fontSize = 11.5.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (allowDetailToggle) {
                            // 精簡 / 詳細 segmented toggle
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                listOf(false to "精簡", true to "詳細").forEach { (detailedOpt, label) ->
                                    val selected = isDetailed == detailedOpt
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable { onSetDetailed(detailedOpt) }
                                            .padding(horizontal = 9.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 1. Market Overview Analysis Block
                    if (analysis != null) {
                        MarketAnalysisSummaryBox(
                            analysis = analysis,
                            isTwMarket = isTwMarket,
                            isDetailed = isDetailed,
                            stanceColor = stanceColor,
                            upColor = upColor,
                            downColor = downColor
                        )
                    }

                    // 2. Sector Performance Content (精簡 = Top 3 Gainers & Losers; 詳細 = Full Sortable Grid)
                    if (sectorsData?.isLoading == true && sectors.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        }
                    } else if (sectors.isEmpty()) {
                        Text(
                            text = sectorsData?.errorMessage ?: "目前無${selectedBoard.label}漲跌資料",
                            fontSize = 12.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )
                    } else if (!isDetailed) {
                        // Compact mode: Top 3 Gainers + Top 3 Losers
                        val gainers = analysis?.topGainers ?: sectors.sortedByDescending { it.percentChange }.take(3)
                        val losers = analysis?.topLosers ?: sectors.sortedBy { it.percentChange }.take(3)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            CompactSectorRankRow(
                                label = "領漲",
                                labelColor = upColor,
                                items = gainers,
                                isTwMarket = isTwMarket
                            )
                            CompactSectorRankRow(
                                label = "弱勢",
                                labelColor = downColor,
                                items = losers,
                                isTwMarket = isTwMarket
                            )
                            if (onOpenDetail != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                        .clickable(onClick = onOpenDetail)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "進入大盤詳細頁（全部類股・技術支撐壓力・大盤消息） ›",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    } else {
                        // Detailed mode: Sort toggle + Top 10 / All toggle + 2-column heatmap grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                listOf(true to "漲幅排行", false to "跌幅排行").forEach { (descOpt, label) ->
                                    val selected = sortDescending == descOpt
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                            .clickable { sortDescending = descOpt }
                                            .padding(horizontal = 10.dp, vertical = 3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }

                            if (sectors.size > 10) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(false to "前10", true to "全部(${sectors.size})").forEach { (allOpt, label) ->
                                        val selected = showAll == allOpt
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                                                .clickable { showAll = allOpt }
                                                .padding(horizontal = 9.dp, vertical = 3.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 11.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val ordered = remember(sectors, sortDescending) {
                            if (sortDescending) {
                                sectors.sortedByDescending { it.percentChange }
                            } else {
                                sectors.sortedBy { it.percentChange }
                            }
                        }
                        val displayed = if (showAll || ordered.size <= 10) ordered else ordered.take(10)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            displayed.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    pair.forEach { item ->
                                        HomeSectorPerformanceTile(
                                            item = item,
                                            isTwMarket = isTwMarket,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        val updatedText = sectorsData?.lastUpdated?.takeIf { it.isNotBlank() }?.let { " · 更新 $it" }.orEmpty()
                        val sourceNote = when (selectedBoard) {
                            SectorBoard.TW_LISTED -> "資料來源：臺灣證券交易所上市類股即時指數$updatedText"
                            SectorBoard.TW_OTC -> "資料來源：證券櫃檯買賣中心上櫃類股即時指數$updatedText"
                            SectorBoard.US_SECTORS -> "資料來源：Yahoo Finance 美股主要類股 ETF$updatedText"
                        }
                        Text(
                            text = sourceNote,
                            fontSize = 10.5.sp,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketAnalysisSummaryBox(
    analysis: MarketOverviewAnalysis,
    isTwMarket: Boolean,
    isDetailed: Boolean,
    stanceColor: Color,
    upColor: Color,
    downColor: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = stanceColor.copy(alpha = 0.07f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Breadth bar + counts (shown when sector breadth is available)
            if (analysis.totalCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isTwMarket) {
                            "${if (analysis.board == SectorBoard.TW_OTC) "上櫃" else "上市"}廣度 ${analysis.breadthPct}%"
                        } else {
                            "類股廣度 ${analysis.breadthPct}%"
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = stanceColor
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "漲 ${analysis.upCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = upColor
                        )
                        if (analysis.flatCount > 0) {
                            Text(
                                text = "平 ${analysis.flatCount}",
                                fontSize = 11.sp,
                                color = Color.Gray
                            )
                        }
                        Text(
                            text = "跌 ${analysis.downCount}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = downColor
                        )
                    }
                }

                // Visual breadth progress bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    val total = analysis.totalCount.coerceAtLeast(1).toFloat()
                    if (analysis.upCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(analysis.upCount / total)
                                .fillMaxHeight()
                                .background(upColor)
                        )
                    }
                    if (analysis.flatCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(analysis.flatCount / total)
                                .fillMaxHeight()
                                .background(Color.Gray.copy(alpha = 0.45f))
                        )
                    }
                    if (analysis.downCount > 0) {
                        Box(
                            modifier = Modifier
                                .weight(analysis.downCount / total)
                                .fillMaxHeight()
                                .background(downColor)
                        )
                    }
                }
            }

            if (!isDetailed) {
                Text(
                    text = analysis.headline,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    analysis.insights.forEach { bullet ->
                        Text(
                            text = "• $bullet",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSectorRankRow(
    label: String,
    labelColor: Color,
    items: List<SectorPerformanceItem>,
    isTwMarket: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = labelColor.copy(alpha = 0.14f)
        ) {
            Text(
                text = label,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = labelColor,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                maxLines = 1,
                softWrap = false
            )
        }
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            items.forEach { item ->
                val isFlat = abs(item.percentChange) < 0.005
                val accent = if (isFlat) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    trendColor(isPositive = item.percentChange >= 0.0, isTwMarket = isTwMarket)
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.09f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = item.name,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatSignedPct(item.percentChange),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
            if (items.size < 3) {
                repeat(3 - items.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeSectorPerformanceTile(
    item: SectorPerformanceItem,
    isTwMarket: Boolean,
    modifier: Modifier = Modifier
) {
    val isFlat = abs(item.percentChange) < 0.005
    val isPositive = item.percentChange >= 0.0
    val accentColor = if (isFlat) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        trendColor(isPositive = isPositive, isTwMarket = isTwMarket)
    }
    val heatRatio = (abs(item.percentChange) / 4.0).coerceIn(0.0, 1.0).toFloat()
    val tileBg = if (isFlat) {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    } else {
        accentColor.copy(alpha = 0.07f + heatRatio * 0.13f)
    }
    val pctText = formatSignedPct(item.percentChange)
    val subText = if (isTwMarket) {
        formatPriceText(item.price)
    } else {
        "${item.code} · ${formatPriceText(item.price)}"
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(tileBg)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 6.dp)
        ) {
            Text(
                text = item.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subText,
                fontSize = 10.sp,
                color = Color.Gray,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = pctText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.End
        )
    }
}
