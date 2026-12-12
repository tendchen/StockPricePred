package com.tendchen.stockpricepred

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import kotlin.math.abs
import org.jetbrains.compose.resources.Font
import stockpricepred.app.generated.resources.Res
import stockpricepred.app.generated.resources.noto_sans_tc
import androidx.compose.ui.text.TextStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StockScreen(modifier: Modifier = Modifier, viewModel: StockViewModel = remember { StockViewModel() }) {
    val cjkFont = FontFamily(Font(Res.font.noto_sans_tc))
    val cjkTypography = Typography(
        displayLarge = TextStyle(fontFamily = cjkFont),
        displayMedium = TextStyle(fontFamily = cjkFont),
        displaySmall = TextStyle(fontFamily = cjkFont),
        headlineLarge = TextStyle(fontFamily = cjkFont),
        headlineMedium = TextStyle(fontFamily = cjkFont),
        headlineSmall = TextStyle(fontFamily = cjkFont),
        titleLarge = TextStyle(fontFamily = cjkFont),
        titleMedium = TextStyle(fontFamily = cjkFont),
        titleSmall = TextStyle(fontFamily = cjkFont),
        bodyLarge = TextStyle(fontFamily = cjkFont),
        bodyMedium = TextStyle(fontFamily = cjkFont),
        bodySmall = TextStyle(fontFamily = cjkFont),
        labelLarge = TextStyle(fontFamily = cjkFont),
        labelMedium = TextStyle(fontFamily = cjkFont),
        labelSmall = TextStyle(fontFamily = cjkFont)
    )

    MaterialTheme(typography = cjkTypography) {
        StockScreenContent(modifier = modifier, viewModel = viewModel, cjkFont = cjkFont)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun StockScreenContent(modifier: Modifier, viewModel: StockViewModel, cjkFont: FontFamily) {
    val cjkTextStyle = TextStyle(fontFamily = cjkFont)

    CompositionLocalProvider(LocalTextStyle provides cjkTextStyle) {
        DisposableEffect(viewModel) {
            onDispose {
                viewModel.onCleared()
            }
        }

    val uiState by viewModel.uiState.collectAsState()
    val symbols by viewModel.symbols.collectAsState()
    val market by viewModel.market.collectAsState()
    val historyDays by viewModel.historyDays.collectAsState()
    val forecastDays by viewModel.forecastDays.collectAsState()
    val strategy by viewModel.strategy.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearching.collectAsState()
    val selectedSymbol by viewModel.selectedSymbol.collectAsState()
    val selectedStockDetail by viewModel.selectedStockDetail.collectAsState()
    val selectedDetailTab by viewModel.selectedDetailTab.collectAsState()
    val selectedTechnicalData by viewModel.selectedTechnicalData.collectAsState()
    val selectedFundamentalData by viewModel.selectedFundamentalData.collectAsState()
    val visitStats by viewModel.visitStats.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var showNoResults by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showInfoScreen by remember { mutableStateOf(false) }

    if (showSettingsDialog) {
        SettingsDialog(
            currentHistoryDays = historyDays,
            currentForecastDays = forecastDays,
            currentStrategy = strategy,
            onDismiss = { showSettingsDialog = false },
            onSave = { h, f, s ->
                viewModel.updateSettings(h, f, s)
                showSettingsDialog = false
            }
        )
    }

    LaunchedEffect(searchResults, isSearching) {
        if (searchQuery.isNotBlank() && !isSearching && searchResults.isEmpty()) {
            showNoResults = true
            expanded = true
            delay(3000)
            showNoResults = false
            expanded = false
        } else if (searchResults.isNotEmpty()) {
            showNoResults = false
            expanded = searchQuery.isNotBlank()
        } else {
            expanded = searchQuery.isNotBlank() && isSearching
        }
    }

    val listState = rememberLazyListState()
    val dragDropState = rememberDragDropState(
        symbols = symbols,
        onCommit = { newList ->
            viewModel.updateSymbols(newList)
        }
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isLandscape = maxWidth > 600.dp
        val maxChineseChars = if (isLandscape) 16 else 6

        val activeSymbol = selectedSymbol
        if (showInfoScreen) {
            StockInfoScreen(
                visitStats = visitStats,
                onRefreshStats = { viewModel.refreshVisitStats() },
                onBack = { showInfoScreen = false }
            )
        } else if (activeSymbol != null) {
            StockDetailScreen(
                symbol = activeSymbol,
                displayName = viewModel.getDisplayName(activeSymbol, 16),
                quote = uiState[activeSymbol],
                detail = selectedStockDetail,
                technicalData = selectedTechnicalData,
                fundamentalData = selectedFundamentalData,
                selectedTab = selectedDetailTab,
                onSelectTab = { viewModel.selectDetailTab(it) },
                isTwMarket = market == "TW",
                onBack = { viewModel.closeStockDetail() }
            )
        } else {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 850.dp)
            ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Market Switch (US / TW)
                Row(
                    modifier = Modifier.height(44.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = { viewModel.setMarket("US") },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (market == "US") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (market == "US") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.width(42.dp).fillMaxHeight(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("US", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Button(
                        onClick = { viewModel.setMarket("TW") },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (market == "TW") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (market == "TW") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.width(42.dp).fillMaxHeight(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("TW", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            if (it.isBlank()) {
                                expanded = false
                                showNoResults = false
                            }
                            viewModel.search(it)
                        },
                        label = { Text("Search", maxLines = 1) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, fontFamily = cjkFont),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Text
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = {
                                    searchQuery = ""
                                    expanded = false
                                    showNoResults = false
                                    viewModel.clearSearch()
                                }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    )

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.fillMaxWidth(0.75f),
                        properties = androidx.compose.ui.window.PopupProperties(focusable = false)
                    ) {
                        if (isSearching) {
                            DropdownMenuItem(
                                text = { Text("Searching...") },
                                onClick = { }
                            )
                        } else if (searchResults.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text("No results found") },
                                onClick = { }
                            )
                        } else {
                            searchResults.forEach { quote ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(text = quote.symbol, fontWeight = FontWeight.Bold)
                                            if (!quote.shortname.isNullOrBlank()) {
                                                Text(text = quote.shortname, fontSize = 12.sp, color = Color.Gray)
                                            }
                                        }
                                    },
                                    onClick = {
                                        viewModel.addSymbol(quote.symbol)
                                        searchQuery = ""
                                        expanded = false
                                        showNoResults = false
                                        viewModel.clearSearch()
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                IconButton(onClick = { showSettingsDialog = true }, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = Color.Gray,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = {
                        viewModel.refreshVisitStats()
                        showInfoScreen = true
                    },
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Info",
                        tint = Color.Gray,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
                    .graphicsLayer { clip = false }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                listState.layoutInfo.visibleItemsInfo
                                    .firstOrNull { item ->
                                        offset.y.toInt() in item.offset..(item.offset + item.size)
                                    }?.let { item ->
                                        dragDropState.displaySymbols.getOrNull(item.index)?.let { symbol ->
                                            dragDropState.startDrag(item.index, symbol)
                                        }
                                    }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragDropState.onDrag(dragAmount.y)
                            },
                            onDragEnd = {
                                dragDropState.endDrag()
                            },
                            onDragCancel = {
                                dragDropState.endDrag()
                            }
                        )
                    },
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                itemsIndexed(dragDropState.displaySymbols, key = { _, it -> it }) { _, symbol ->
                    val isDragging = symbol == dragDropState.draggingItemKey
                    val zIndex = if (isDragging) 1f else 0f
                    val offset = if (isDragging) dragDropState.clampedDraggingItemOffset else 0f

                    var itemModifier: Modifier = Modifier
                        .zIndex(zIndex)
                        .graphicsLayer {
                            translationY = offset
                            clip = false
                        }

                    if (!isDragging) {
                        itemModifier = itemModifier.animateItem()
                    }

                    StockItem(
                        modifier = itemModifier,
                        symbol = symbol,
                        displayName = viewModel.getDisplayName(symbol, maxChineseChars),
                        quote = uiState[symbol],
                        isDragging = isDragging,
                        isTwMarket = market == "TW",
                        forecastDays = forecastDays,
                        strategy = strategy,
                        isLandscape = isLandscape,
                        onClick = {
                            if (dragDropState.draggingItemKey == null) {
                                viewModel.openStockDetail(symbol)
                            }
                        },
                        onRemove = { viewModel.removeSymbol(symbol) }
                    )
                }
            }
        }
        }
        }
    }
}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
    currentHistoryDays: Int,
    currentForecastDays: Int,
    currentStrategy: Int,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int) -> Unit
) {
    var historyInput by remember { mutableStateOf(currentHistoryDays.toString()) }
    var forecastInput by remember { mutableStateOf(currentForecastDays.toString()) }
    var selectedStrategy by remember { mutableStateOf(currentStrategy) }
    var expandedStrategy by remember { mutableStateOf(false) }

    val strategyNames = mapOf(
        0 to "策略 0: 歷史股價回溯配合均線走勢預測",
        1 to "策略 1: 歷史股價回溯預測",
        2 to "策略 2: 布林通道相對位置預測",
        3 to "策略 3: 日周月均線預測 (48狀態模型)",
        4 to "策略 4: 日周月均線排列預測 (6狀態)",
        5 to "策略 5: 日周月均線斜率預測 (8狀態)"
    )

    val cjkFont = FontFamily(Font(Res.font.noto_sans_tc))
    val textStyle = LocalTextStyle.current.copy(fontFamily = cjkFont)

    CompositionLocalProvider(LocalTextStyle provides textStyle) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Settings", style = textStyle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Select Trading Strategy:", fontSize = 14.sp, fontWeight = FontWeight.Bold, style = textStyle)
                    ExposedDropdownMenuBox(
                        expanded = expandedStrategy,
                        onExpandedChange = { expandedStrategy = it }
                    ) {
                        OutlinedTextField(
                            value = strategyNames[selectedStrategy] ?: strategyNames[0]!!,
                            onValueChange = {},
                            readOnly = true,
                            textStyle = textStyle,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedStrategy) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expandedStrategy,
                            onDismissRequest = { expandedStrategy = false }
                        ) {
                            strategyNames.forEach { (id, name) ->
                                DropdownMenuItem(
                                    text = { Text(name, style = textStyle) },
                                    onClick = {
                                        selectedStrategy = id
                                        expandedStrategy = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Strategy Parameters:", fontSize = 14.sp, fontWeight = FontWeight.Bold, style = textStyle)
                    OutlinedTextField(
                        value = historyInput,
                        onValueChange = { historyInput = it },
                        label = { Text("Historical Days (e.g. 60)", style = textStyle) },
                        textStyle = textStyle,
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = forecastInput,
                        onValueChange = { forecastInput = it },
                        label = { Text("Forecast Trading Days (e.g. 5)", style = textStyle) },
                        textStyle = textStyle,
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val h = historyInput.toIntOrNull() ?: currentHistoryDays
                    val f = forecastInput.toIntOrNull() ?: currentForecastDays
                    onSave(h, f, selectedStrategy)
                }) {
                    Text("Save", style = textStyle)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", style = textStyle)
                }
            }
        )
    }
}

@Composable
fun StockSparklineWithVolume(
    points: List<Float>,
    timestamps: List<Long>,
    volumes: List<Float>,
    previousClose: Float,
    isPositive: Boolean,
    isTwMarket: Boolean,
    modifier: Modifier = Modifier
) {
    val validIndices = points.indices.filter { i ->
        i < timestamps.size && i < volumes.size && points[i].isFinite() && points[i] > 0f
    }

    if (validIndices.size < 2) return

    val validPoints = validIndices.map { points[it] }
    val validTimestamps = validIndices.map { timestamps[it] }
    val validVolumes = validIndices.map { volumes[it] }

    val lineColor = if (isTwMarket) {
        if (isPositive) Color(0xFFE53935) else Color(0xFF43A047)
    } else {
        if (isPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
    }
    val volumeColor = if (isTwMarket) Color(0xFFE53935).copy(alpha = 0.4f) else Color(0xFF4CAF50).copy(alpha = 0.4f)

    Canvas(modifier = modifier) {
        try {
            val safeClose = if (previousClose.isFinite()) previousClose else validPoints.first()
            val allValues = validPoints + safeClose
            val minPrice = allValues.minOrNull() ?: 0f
            val maxPrice = allValues.maxOrNull() ?: 1f
            val priceRange = (maxPrice - minPrice).coerceAtLeast(0.001f)

            val maxVol = validVolumes.maxOrNull() ?: 1f

            val width = size.width
            val totalHeight = size.height
            val priceHeight = totalHeight * 0.7f
            val volumeHeight = totalHeight * 0.28f
            val volumeBottom = totalHeight

            val startTime = validTimestamps.first().toDouble()
            val sessionSeconds = if (isTwMarket) 16200.0 else 23400.0
            val endTime = maxOf(validTimestamps.last().toDouble(), startTime + sessionSeconds)
            val timeSpan = (endTime - startTime).coerceAtLeast(1.0)

            val currentTradingX = (((validTimestamps.last().toDouble() - startTime) / timeSpan) * width)
                .toFloat().coerceIn(0f, width)

            val flatY = priceHeight - ((safeClose - minPrice) / priceRange) * priceHeight
            drawDashedLine(y = flatY, width = currentTradingX, color = Color.Gray.copy(alpha = 0.7f))

            val barWidth = ((width / timeSpan) * 300.0).toFloat().coerceIn(1.5f, 6f)

            // 1. Draw Volume Bars
            validIndices.forEachIndexed { idx, _ ->
                val t = validTimestamps[idx].toDouble()
                val vol = validVolumes[idx]
                val x = (((t - startTime) / timeSpan) * width).toFloat().coerceIn(0f, width)

                val barH = if (maxVol > 0f) (vol / maxVol) * volumeHeight else 0f
                val y = volumeBottom - barH

                drawRect(
                    color = volumeColor,
                    topLeft = Offset(x, y),
                    size = androidx.compose.ui.geometry.Size(width = barWidth, height = barH)
                )
            }

            // 2. Draw Price Path
            val path = Path()
            validIndices.forEachIndexed { idx, _ ->
                val t = validTimestamps[idx].toDouble()
                val price = validPoints[idx]
                val x = (((t - startTime) / timeSpan) * width).toFloat().coerceIn(0f, width)
                val y = priceHeight - ((price - minPrice) / priceRange) * priceHeight

                if (idx == 0) {
                    path.moveTo(x, y)
                } else {
                    path.lineTo(x, y)
                }
            }

            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 2.dp.toPx())
            )
        } catch (e: Throwable) {
            // Ignore render error safely
        }
    }
}

private fun DrawScope.drawDashedLine(y: Float, width: Float, color: Color) {
    val dashWidth = 3.dp.toPx()
    val dashInterval = 3.dp.toPx()
    var currentX = 0f
    while (currentX < width) {
        drawLine(
            color = color,
            start = Offset(currentX, y),
            end = Offset((currentX + dashWidth).coerceAtMost(width), y),
            strokeWidth = 1.dp.toPx()
        )
        currentX += dashWidth + dashInterval
    }
}

@Composable
fun StockItem(
    modifier: Modifier = Modifier,
    symbol: String,
    displayName: String,
    quote: StockQuote?,
    isDragging: Boolean,
    isTwMarket: Boolean,
    forecastDays: Int,
    strategy: Int,
    isLandscape: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 8.dp else 4.dp),
        colors = CardDefaults.cardColors(containerColor = if (isDragging) Color(0xFFF5F5F5) else MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Remove",
                        tint = Color.Gray
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))

                Column {
                    if (isTwMarket) {
                        // TW Market: Title = Chinese Name, Subtitle = Symbol
                        val isNameFound = displayName != symbol
                        Text(
                            text = if (isNameFound) displayName else symbol,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isNameFound) symbol else "台股",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    } else {
                        // US Market: Title = Symbol (VIR), Subtitle = Company Name (Vir Biotechnology, Inc.)
                        Text(
                            text = symbol,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val subName = quote?.companyName
                        if (!subName.isNullOrBlank() && subName.uppercase().trim() != symbol.uppercase().trim()) {
                            val truncatedName = if (subName.length > 20) subName.take(20) else subName
                            Text(
                                text = truncatedName,
                                fontSize = 11.sp,
                                color = Color.Gray
                            )
                        }
                    }
                    if (quote != null && quote.chartPoints.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        StockSparklineWithVolume(
                            points = quote.chartPoints,
                            timestamps = quote.chartTimestamps,
                            volumes = quote.chartVolumes,
                            previousClose = quote.previousClose,
                            isPositive = quote.change >= 0,
                            isTwMarket = isTwMarket,
                            modifier = Modifier.width(if (isLandscape) 340.dp else 80.dp).height(if (isLandscape) 44.dp else 36.dp)
                        )
                    }
                }
            }

            if (quote == null) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            } else if (quote.currentPrice < 0.0) {
                Text(
                    text = "Load Failed",
                    fontSize = 13.sp,
                    color = Color.Red
                )
            } else {
                val isPositive = quote.change >= 0
                val color = if (isTwMarket) {
                    if (isPositive) Color(0xFFE53935) else Color(0xFF43A047)
                } else {
                    if (isPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
                }
                val sign = if (isPositive) "+" else ""

                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$${quote.currentPrice}",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (quote.lastUpdated.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "(${quote.lastUpdated})",
                                fontSize = 11.sp,
                                color = Color.Gray,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "$sign${quote.change} ($sign${quote.percentChange}%)",
                        fontSize = 14.sp,
                        color = color
                    )

                    if (quote.dayHigh != null && quote.dayLow != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "H: $${quote.dayHigh}  L: $${quote.dayLow}",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }

                    if (quote.afterHoursPrice != null && quote.afterHoursChange != null && quote.afterHoursPercentChange != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val isAfterHoursPositive = quote.afterHoursChange >= 0
                        val afterHoursColor = if (isTwMarket) {
                            if (isAfterHoursPositive) Color(0xFFE53935) else Color(0xFF43A047)
                        } else {
                            if (isAfterHoursPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
                        }
                        val afterHoursSign = if (isAfterHoursPositive) "+" else ""

                        val nightTimeLabel = if (!quote.afterHoursTime.isNullOrBlank()) " (${quote.afterHoursTime})" else ""

                        Text(
                            text = "Night: $${quote.afterHoursPrice}$nightTimeLabel",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Gray
                        )
                        Text(
                            text = "$afterHoursSign${quote.afterHoursChange} ($afterHoursSign${quote.afterHoursPercentChange}%)",
                            fontSize = 13.sp,
                            color = afterHoursColor
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    if (strategy in 0..5) {
                        if (!quote.hasBacktestData) {
                            Text(
                                text = "No matched data to predict.",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.Gray
                            )
                        } else {
                            val isWin = quote.backtestProbability >= 0.5f
                            val label = if (isWin) "Win" else "Loss"
                            val probPercent = if (isWin) (quote.backtestProbability * 100).toInt() else ((1f - quote.backtestProbability) * 100).toInt()
                            val returnPercent = ((abs(quote.backtestReturn) * 100 * 10).toInt()) / 10.0
                            val returnSign = if (quote.backtestReturn >= 0) "+" else "-"
                            val probColor = if (isWin) {
                                if (isTwMarket) Color(0xFFE53935) else Color(0xFF4CAF50)
                            } else {
                                if (isTwMarket) Color(0xFF43A047) else Color(0xFFF44336)
                            }

                            val prefix = when (strategy) {
                                0 -> "Trend "
                                2 -> "BB "
                                3 -> "MA48 "
                                4 -> "Align "
                                5 -> "Slope "
                                else -> ""
                            }
                            Text(
                                text = "$prefix${forecastDays}d $label: $probPercent% | Exp: $returnSign$returnPercent%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = probColor
                            )
                        }
                    } else {
                        Text(
                            text = "Strategy $strategy (Reserved)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Gray
                        )
                    }
                }
            }
        }
    }
}

class DragDropState(
    private val symbolsProvider: () -> List<String>,
    private val onCommit: (List<String>) -> Unit
) {
    val symbols: List<String> get() = symbolsProvider()

    var draggingItemKey by mutableStateOf<String?>(null)
        private set
    var startIndex by mutableStateOf<Int?>(null)
        private set
    var liveIndex by mutableStateOf<Int?>(null)
        private set
    var draggingItemOffset by mutableFloatStateOf(0f)
        private set

    val displaySymbols: List<String>
        get() {
            val start = startIndex
            val live = liveIndex
            val key = draggingItemKey
            val currentSymbols = symbols
            if (key != null && start != null && live != null) {
                val mutable = currentSymbols.toMutableList()
                if (start in mutable.indices) {
                    val item = mutable.removeAt(start)
                    mutable.add(live.coerceIn(0, mutable.size), item)
                    return mutable
                }
            }
            return currentSymbols
        }

    val clampedDraggingItemOffset: Float
        get() = draggingItemOffset

    fun startDrag(itemIndex: Int, symbol: String) {
        startIndex = itemIndex
        liveIndex = itemIndex
        draggingItemKey = symbol
        draggingItemOffset = 0f
    }

    fun onDrag(dragAmountY: Float) {
        draggingItemOffset += dragAmountY

        val live = liveIndex ?: return
        val currentSymbols = symbols
        val itemHeight = 140f

        if (draggingItemOffset < -itemHeight / 2f && live > 0) {
            draggingItemOffset += itemHeight
            liveIndex = live - 1
        } else if (draggingItemOffset > itemHeight / 2f && live < currentSymbols.size - 1) {
            draggingItemOffset -= itemHeight
            liveIndex = live + 1
        }
    }

    fun endDrag() {
        val start = startIndex
        val live = liveIndex
        if (start != null && live != null && start != live) {
            onCommit(displaySymbols)
        }
        draggingItemKey = null
        startIndex = null
        liveIndex = null
        draggingItemOffset = 0f
    }
}

@Composable
fun rememberDragDropState(
    symbols: List<String>,
    onCommit: (List<String>) -> Unit
): DragDropState {
    val symbolsState = rememberUpdatedState(symbols)
    return remember {
        DragDropState({ symbolsState.value }, onCommit)
    }
}
