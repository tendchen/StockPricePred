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
import kotlin.math.abs
import stockpricepred.app.generated.resources.Res
import stockpricepred.app.generated.resources.noto_sans_tc
import org.jetbrains.compose.resources.Font

@Composable
fun StockAppTheme(content: @Composable () -> Unit) {
    val fontFamily = FontFamily(Font(Res.font.noto_sans_tc))
    val defaultTypography = Typography()
    val typography = Typography(
        bodyLarge = defaultTypography.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = defaultTypography.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = defaultTypography.bodySmall.copy(fontFamily = fontFamily),
        titleLarge = defaultTypography.titleLarge.copy(fontFamily = fontFamily),
        titleMedium = defaultTypography.titleMedium.copy(fontFamily = fontFamily),
        titleSmall = defaultTypography.titleSmall.copy(fontFamily = fontFamily),
        labelLarge = defaultTypography.labelLarge.copy(fontFamily = fontFamily),
        labelMedium = defaultTypography.labelMedium.copy(fontFamily = fontFamily),
        labelSmall = defaultTypography.labelSmall.copy(fontFamily = fontFamily)
    )
    MaterialTheme(typography = typography, content = content)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StockScreen(modifier: Modifier = Modifier, viewModel: StockViewModel = remember { StockViewModel() }) {
    StockAppTheme {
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

    var searchQuery by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var showNoResults by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 850.dp)
                .align(Alignment.TopCenter)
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
                        textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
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

                Spacer(modifier = Modifier.width(4.dp))

                IconButton(onClick = { showSettingsDialog = true }, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = Color.Gray,
                        modifier = Modifier.size(24.dp)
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
                        itemModifier = itemModifier.animateItemPlacement()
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
                        onRemove = { viewModel.removeSymbol(symbol) }
                    )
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
        1 to "策略 1: 歷史股價回溯預測",
        2 to "策略 2: 布林通道相對位置預測",
        3 to "策略 3: 日周月均線預測 (48狀態模型)",
        4 to "策略 4: 日周月均線排列預測 (6狀態)",
        5 to "策略 5: 日周月均線斜率預測 (8狀態)"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Select Trading Strategy:", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                ExposedDropdownMenuBox(
                    expanded = expandedStrategy,
                    onExpandedChange = { expandedStrategy = it }
                ) {
                    OutlinedTextField(
                        value = strategyNames[selectedStrategy] ?: "策略 1",
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedStrategy) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = expandedStrategy,
                        onDismissRequest = { expandedStrategy = false }
                    ) {
                        strategyNames.forEach { (id, name) ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                onClick = {
                                    selectedStrategy = id
                                    expandedStrategy = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text("Strategy Parameters:", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = historyInput,
                    onValueChange = { historyInput = it },
                    label = { Text("Historical Days (e.g. 60)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = forecastInput,
                    onValueChange = { forecastInput = it },
                    label = { Text("Forecast Trading Days (e.g. 5)") },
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
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun StockSparkline(
    points: List<Float>,
    timestamps: List<Long>,
    previousClose: Float,
    isPositive: Boolean,
    isTwMarket: Boolean,
    modifier: Modifier = Modifier
) {
    if (points.size < 2 || points.size != timestamps.size) {
        StockSparklineEqual(points, previousClose, isPositive, isTwMarket, modifier)
        return
    }

    val lineColor = if (isTwMarket) {
        if (isPositive) Color(0xFFE53935) else Color(0xFF43A047)
    } else {
        if (isPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
    }

    Canvas(modifier = modifier) {
        val allValues = points + previousClose
        val min = allValues.minOrNull() ?: 0f
        val max = allValues.maxOrNull() ?: 1f
        val range = (max - min).coerceAtLeast(0.001f)

        val width = size.width
        val height = size.height

        val flatY = height - ((previousClose - min) / range) * height
        drawDashedLine(y = flatY, width = width, color = Color.Gray.copy(alpha = 0.7f))

        val startTime = timestamps.first().toDouble()
        val sessionSeconds = if (isTwMarket) 16200.0 else 23400.0
        val endTime = maxOf(timestamps.last().toDouble(), startTime + sessionSeconds)
        val timeSpan = (endTime - startTime).coerceAtLeast(1.0)

        val path = Path()
        points.forEachIndexed { index, value ->
            val t = timestamps[index].toDouble()
            val x = ((t - startTime) / timeSpan * width).toFloat().coerceIn(0f, width)
            val y = height - ((value - min) / range) * height
            if (index == 0) {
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
    }
}

@Composable
fun StockSparklineEqual(
    points: List<Float>,
    previousClose: Float,
    isPositive: Boolean,
    isTwMarket: Boolean,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return
    val lineColor = if (isTwMarket) {
        if (isPositive) Color(0xFFE53935) else Color(0xFF43A047)
    } else {
        if (isPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
    }

    Canvas(modifier = modifier) {
        val allValues = points + previousClose
        val min = allValues.minOrNull() ?: 0f
        val max = allValues.maxOrNull() ?: 1f
        val range = (max - min).coerceAtLeast(0.001f)

        val width = size.width
        val height = size.height

        val flatY = height - ((previousClose - min) / range) * height
        drawDashedLine(y = flatY, width = width, color = Color.Gray.copy(alpha = 0.7f))

        val path = Path()
        points.forEachIndexed { index, value ->
            val x = index * (width / (points.size - 1))
            val y = height - ((value - min) / range) * height
            if (index == 0) {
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
    }
}

@Composable
fun StockVolumeChart(
    volumes: List<Float>,
    isTwMarket: Boolean,
    modifier: Modifier = Modifier
) {
    if (volumes.isEmpty()) return
    val maxVol = volumes.maxOrNull() ?: 1f

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val barWidth = if (volumes.isNotEmpty()) width / volumes.size else 1f

        volumes.forEachIndexed { index, vol ->
            val barHeight = if (maxVol > 0f) (vol / maxVol) * height else 0f
            val x = index * barWidth
            val y = height - barHeight

            val color = if (isTwMarket) Color(0xFFE53935).copy(alpha = 0.5f) else Color(0xFF4CAF50).copy(alpha = 0.5f)

            drawRect(
                color = color,
                topLeft = Offset(x, y),
                size = androidx.compose.ui.geometry.Size(width = (barWidth - 1f).coerceAtLeast(1f), height = barHeight)
            )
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
    onRemove: () -> Unit
) {
    Card(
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
                            val truncatedName = if (subName.length > 25) subName.take(25) else subName
                            Text(
                                text = truncatedName,
                                fontSize = 11.sp,
                                color = Color.Gray
                            )
                        }
                    }
                    if (quote != null && quote.chartPoints.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        StockSparkline(
                            points = quote.chartPoints,
                            timestamps = quote.chartTimestamps,
                            previousClose = quote.previousClose,
                            isPositive = quote.change >= 0,
                            isTwMarket = isTwMarket,
                            modifier = Modifier.width(if (isLandscape) 340.dp else 80.dp).height(if (isLandscape) 28.dp else 24.dp)
                        )
                        if (quote.chartVolumes.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            StockVolumeChart(
                                volumes = quote.chartVolumes,
                                isTwMarket = isTwMarket,
                                modifier = Modifier.width(if (isLandscape) 340.dp else 80.dp).height(if (isLandscape) 16.dp else 12.dp)
                            )
                        }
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
                    if (strategy in 1..5) {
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
