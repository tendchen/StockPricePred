package com.tendchen.stockpricepred

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import kotlin.math.abs
import org.jetbrains.compose.resources.Font
import stockpricepred.app.generated.resources.Res
import stockpricepred.app.generated.resources.noto_sans_tc
import androidx.compose.ui.text.TextStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StockScreen(
    modifier: Modifier = Modifier,
    viewModel: StockViewModel = remember { StockViewModel() },
    manageViewModelLifecycle: Boolean = true
) {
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
        StockScreenContent(
            modifier = modifier,
            viewModel = viewModel,
            manageViewModelLifecycle = manageViewModelLifecycle,
            cjkFont = cjkFont
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun StockScreenContent(
    modifier: Modifier,
    viewModel: StockViewModel,
    manageViewModelLifecycle: Boolean,
    cjkFont: FontFamily
) {
    val cjkTextStyle = TextStyle(fontFamily = cjkFont)

    CompositionLocalProvider(LocalTextStyle provides cjkTextStyle) {
        if (manageViewModelLifecycle) {
            DisposableEffect(viewModel) {
                onDispose {
                    viewModel.onCleared()
                }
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
    val selectedAnalysisTab by viewModel.selectedAnalysisTab.collectAsState()
    val selectedTechnicalData by viewModel.selectedTechnicalData.collectAsState()
    val selectedFundamentalData by viewModel.selectedFundamentalData.collectAsState()
    val selectedAfterHoursData by viewModel.selectedAfterHoursData.collectAsState()
    val twListedSectors by viewModel.twListedSectors.collectAsState()
    val twOtcSectors by viewModel.twOtcSectors.collectAsState()
    val usSectors by viewModel.usSectors.collectAsState()
    val selectedTwSectorBoard by viewModel.selectedTwSectorBoard.collectAsState()
    val homeMarketOverviewExpanded by viewModel.homeMarketOverviewExpanded.collectAsState()
    val selectedNewsData by viewModel.selectedNewsData.collectAsState()
    val selectedAnalystData by viewModel.selectedAnalystData.collectAsState()
    val activeNewsArticle by viewModel.activeNewsArticle.collectAsState()
    val taiexDisplayMode by viewModel.taiexDisplayMode.collectAsState()
    val enabledTwIndices by viewModel.enabledTwIndices.collectAsState()
    val selectedTwCardIndex by viewModel.selectedTwCardIndex.collectAsState()
    val twIndexQuotes by viewModel.twIndexQuotes.collectAsState()
    val usIndexDisplayMode by viewModel.usIndexDisplayMode.collectAsState()
    val enabledUsIndices by viewModel.enabledUsIndices.collectAsState()
    val selectedUsCardIndex by viewModel.selectedUsCardIndex.collectAsState()
    val usIndexQuotes by viewModel.usIndexQuotes.collectAsState()
    val stockCardDetailed by viewModel.stockCardDetailed.collectAsState()
    val visitStats by viewModel.visitStats.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isTradingRefreshing by viewModel.isTradingRefreshing.collectAsState()
    val tradeTransactions by viewModel.tradeTransactions.collectAsState()
    val portfolioCardMode by viewModel.portfolioCardMode.collectAsState()
    val portfolioCostMethod by viewModel.portfolioCostMethod.collectAsState()
    val portfolioValueHistory by viewModel.portfolioValueHistory.collectAsState()
    val geminiApiKey by viewModel.geminiApiKey.collectAsState()
    val geminiModel by viewModel.geminiModel.collectAsState()
    val aiDiagnosisNewsCount by viewModel.aiDiagnosisNewsCount.collectAsState()
    val aiDiagnosisResult by viewModel.aiDiagnosisResult.collectAsState()
    val availableGeminiModels by viewModel.availableGeminiModels.collectAsState()
    val isLoadingGeminiModels by viewModel.isLoadingGeminiModels.collectAsState()
    val geminiModelsError by viewModel.geminiModelsError.collectAsState()
    val signalRadar by viewModel.signalRadar.collectAsState()
    val radarNotificationsEnabled by viewModel.radarNotificationsEnabled.collectAsState()
    val radarIncludeHotStocks by viewModel.radarIncludeHotStocks.collectAsState()
    val homeRadarBannerMode by viewModel.homeRadarBannerMode.collectAsState()

    val portfolioSummary = remember(market, tradeTransactions, uiState, portfolioCostMethod) {
        calculatePortfolioSummary(
            market = market,
            transactions = tradeTransactions,
            quotes = uiState,
            todayDate = todayPortfolioDate(),
            costMethod = portfolioCostMethod
        )
    }

    var searchQuery by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var showNoResults by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showGeminiConfigDialog by remember { mutableStateOf(false) }
    var showInfoScreen by rememberSaveable { mutableStateOf(false) }
    var showPortfolioScreen by rememberSaveable { mutableStateOf(false) }
    var showSignalRadarScreen by rememberSaveable { mutableStateOf(false) }
    var showQuickTradeDialog by remember { mutableStateOf(false) }

    LaunchedEffect(selectedSymbol) {
        if (selectedSymbol != null) {
            showInfoScreen = false
        }
    }
    LaunchedEffect(market, tradeTransactions, showPortfolioScreen, portfolioCardMode) {
        val hasMarketTx = tradeTransactions.any { it.market.equals(market, ignoreCase = true) }
        if (hasMarketTx && (showPortfolioScreen || portfolioCardMode == TaiexDisplayMode.CARD)) {
            viewModel.loadPortfolioValueHistory(forceRefresh = false)
        }
    }
    var quickTradeSymbol by remember { mutableStateOf("") }
    var quickTradeType by remember { mutableStateOf(TradeType.BUY) }
    val coroutineScope = rememberCoroutineScope()
    val isTwMarket = market == "TW"

    fun submitFirstSearchMatch() {
        val q = searchQuery.trim()
        if (q.isEmpty()) return
        coroutineScope.launch {
            val added = viewModel.addFirstMatchingSymbol(q)
            if (added) {
                searchQuery = ""
                expanded = false
                showNoResults = false
            } else {
                showNoResults = true
                expanded = true
            }
        }
    }

    if (showSettingsDialog) {
        SettingsDialog(
            currentHistoryDays = historyDays,
            currentForecastDays = forecastDays,
            currentStrategy = strategy,
            isTwMarket = isTwMarket,
            hasGeminiApiKey = geminiApiKey.isNotBlank(),
            currentGeminiModel = geminiModel,
            onOpenGeminiSettings = {
                showSettingsDialog = false
                showGeminiConfigDialog = true
            },
            onDismiss = { showSettingsDialog = false },
            onSave = { h, f, s ->
                viewModel.updateSettings(h, f, s)
                showSettingsDialog = false
            }
        )
    }

    if (showGeminiConfigDialog) {
        GeminiConfigDialog(
            currentApiKey = geminiApiKey,
            currentModelId = geminiModel,
            currentNewsCount = aiDiagnosisNewsCount,
            discoveredModels = availableGeminiModels,
            isDiscoveringModels = isLoadingGeminiModels,
            discoverError = geminiModelsError,
            onDiscoverModels = { key -> viewModel.discoverGeminiModels(key) },
            onDismiss = { showGeminiConfigDialog = false },
            onSave = { key, modelId, newsCount ->
                viewModel.updateGeminiSettings(key, modelId, newsCount)
            }
        )
    }

    if (showQuickTradeDialog) {
        val suggested = remember(symbols, portfolioSummary) {
            (symbols + portfolioSummary.positionsBySymbol.keys).distinct()
        }
        val prefillHolding = portfolioSummary.positionsBySymbol[normalizePortfolioSymbol(quickTradeSymbol, market)]?.holdingShares ?: 0.0
        TradeTransactionDialog(
            market = market,
            initialSymbol = quickTradeSymbol,
            initialType = quickTradeType,
            suggestedSymbols = suggested,
            quotes = uiState,
            positionsBySymbol = portfolioSummary.positionsBySymbol,
            getDisplayName = { viewModel.getDisplayName(it, 8) },
            initialHoldingShares = prefillHolding,
            onDismiss = { showQuickTradeDialog = false },
            onConfirm = { sym, type, date, price, shares, fee, note ->
                val ok = viewModel.addTradeTransaction(
                    market = market,
                    symbol = sym,
                    type = type,
                    date = date,
                    price = price,
                    shares = shares,
                    fee = fee,
                    note = note
                )
                if (ok) {
                    showQuickTradeDialog = false
                }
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
    var prevMarket by remember { mutableStateOf(market) }
    var prevSymbols by remember { mutableStateOf(symbols) }
    LaunchedEffect(market, symbols) {
        if (market != prevMarket) {
            prevMarket = market
            prevSymbols = symbols
            return@LaunchedEffect
        }
        val prevFirst = prevSymbols.firstOrNull()
        val isPrepended = prevFirst != null &&
            symbols.size == prevSymbols.size + 1 &&
            symbols.drop(1) == prevSymbols
        if (isPrepended) {
            val isPrevFirstVisible = listState.layoutInfo.visibleItemsInfo.any { it.key == prevFirst }
            if (isPrevFirstVisible) {
                withFrameNanos { }
                listState.animateScrollToItem(0)
            }
        }
        prevSymbols = symbols
    }

    var prevTaiexMode by remember { mutableStateOf(taiexDisplayMode) }
    LaunchedEffect(taiexDisplayMode) {
        if (taiexDisplayMode != prevTaiexMode && taiexDisplayMode != TaiexDisplayMode.HIDDEN) {
            withFrameNanos { }
            listState.animateScrollToItem(0)
        }
        prevTaiexMode = taiexDisplayMode
    }

    var prevUsIndexMode by remember { mutableStateOf(usIndexDisplayMode) }
    LaunchedEffect(usIndexDisplayMode) {
        if (usIndexDisplayMode != prevUsIndexMode && usIndexDisplayMode != TaiexDisplayMode.HIDDEN) {
            withFrameNanos { }
            listState.animateScrollToItem(0)
        }
        prevUsIndexMode = usIndexDisplayMode
    }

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
            val activeIsMarketIndex = isMarketIndexSymbol(activeSymbol)
            val activeIsTwMarket = if (activeIsMarketIndex) {
                isTwMarketIndexSymbol(activeSymbol)
            } else {
                market == "TW"
            }
            val activeQuote = TwMarketIndex.fromSymbol(activeSymbol)?.let { twIndexQuotes[it] }
                ?: UsMarketIndex.fromSymbol(activeSymbol)?.let { usIndexQuotes[it] }
                ?: uiState[activeSymbol]
            StockDetailScreen(
                symbol = activeSymbol,
                displayName = viewModel.getDisplayName(activeSymbol, 16),
                quote = activeQuote,
                detail = selectedStockDetail,
                technicalData = selectedTechnicalData,
                fundamentalData = selectedFundamentalData,
                afterHoursData = selectedAfterHoursData,
                newsData = selectedNewsData,
                analystData = selectedAnalystData,
                activeNewsArticle = activeNewsArticle,
                onOpenNewsArticle = { viewModel.openNewsArticle(it) },
                onCloseNewsArticle = { viewModel.closeNewsArticle() },
                onRefreshNews = { viewModel.refreshStockNews() },
                isTradingRefreshing = isTradingRefreshing,
                onRefreshTrading = { viewModel.refreshTradingDetail() },
                holdingPosition = if (activeIsMarketIndex) null else portfolioSummary.positionsBySymbol[activeSymbol],
                costMethod = portfolioCostMethod,
                onSelectCostMethod = { viewModel.setPortfolioCostMethod(it) },
                aiDiagnosis = aiDiagnosisResult?.takeIf { it.symbol == activeSymbol },
                geminiModelId = geminiModel,
                aiDiagnosisNewsCount = aiDiagnosisNewsCount,
                onSelectAiDiagnosisNewsCount = { viewModel.setAiDiagnosisNewsCount(it) },
                hasUserGeminiApiKey = geminiApiKey.isNotBlank(),
                onRequestAiDiagnosis = { signalReport, forceRefresh ->
                    viewModel.requestAiDiagnosis(
                        symbol = activeSymbol,
                        displayName = viewModel.getDisplayName(activeSymbol, 16),
                        isTwMarket = activeIsTwMarket,
                        signalReport = signalReport,
                        holdingPosition = if (activeIsMarketIndex) null else portfolioSummary.positionsBySymbol[activeSymbol],
                        forceRefresh = forceRefresh
                    )
                },
                onOpenGeminiSettings = { showGeminiConfigDialog = true },
                twListedSectors = twListedSectors,
                twOtcSectors = twOtcSectors,
                usSectors = usSectors,
                twIndexQuotes = twIndexQuotes,
                usIndexQuotes = usIndexQuotes,
                selectedTwSectorBoard = selectedTwSectorBoard,
                onSelectTwSectorBoard = { viewModel.selectTwSectorBoard(it) },
                onAddTrade = { tradeType ->
                    quickTradeSymbol = activeSymbol
                    quickTradeType = tradeType
                    showQuickTradeDialog = true
                },
                onOpenPortfolio = {
                    viewModel.closeStockDetail()
                    showPortfolioScreen = true
                },
                selectedTab = selectedDetailTab,
                onSelectTab = { viewModel.selectDetailTab(it) },
                activeAnalysisTab = selectedAnalysisTab,
                onSelectAnalysisTab = { viewModel.selectAnalysisTab(it) },
                onBackFromAnalysis = { viewModel.closeAnalysisScreen() },
                isTwMarket = activeIsTwMarket,
                onBack = { viewModel.closeStockDetail() }
            )
        } else if (showPortfolioScreen) {
            StockPortfolioScreen(
                market = market,
                summary = portfolioSummary,
                transactions = tradeTransactions,
                watchlistSymbols = symbols,
                quotes = uiState,
                isRefreshing = isRefreshing,
                costMethod = portfolioCostMethod,
                onSelectCostMethod = { viewModel.setPortfolioCostMethod(it) },
                valueHistory = portfolioValueHistory,
                onSelectChartRange = { viewModel.setPortfolioChartRange(it) },
                onRefreshValueHistory = { viewModel.loadPortfolioValueHistory(forceRefresh = true) },
                getDisplayName = { viewModel.getDisplayName(it, 12) },
                onRefresh = {
                    viewModel.refreshNow()
                    viewModel.loadPortfolioValueHistory(forceRefresh = true)
                },
                onOpenStockDetail = { sym -> viewModel.openStockDetail(sym) },
                onAddTrade = { sym, type, date, price, shares, fee, note ->
                    viewModel.addTradeTransaction(market, sym, type, date, price, shares, fee, note)
                },
                onUpdateTrade = { tx -> viewModel.updateTradeTransaction(tx) },
                onDeleteTrade = { id -> viewModel.deleteTradeTransaction(id) },
                onBack = { showPortfolioScreen = false }
            )
        } else if (showSignalRadarScreen) {
            StockSignalRadarScreen(
                snapshot = signalRadar,
                isTwMarket = isTwMarket,
                watchlistSymbols = symbols,
                notificationsEnabled = radarNotificationsEnabled,
                includeHotStocks = radarIncludeHotStocks,
                homeBannerMode = homeRadarBannerMode,
                onSetNotificationsEnabled = { viewModel.setRadarNotificationsEnabled(it) },
                onSetIncludeHotStocks = { viewModel.setRadarIncludeHotStocks(it) },
                onSetHomeBannerMode = { viewModel.setHomeRadarBannerMode(it) },
                onRescan = { viewModel.scanSignalRadar(forceRefresh = true) },
                onNotifyNow = { viewModel.notifyTriggeredAlertsNow() },
                onOpenStock = { sym -> viewModel.openStockDetail(sym) },
                onAddToWatchlist = { sym -> viewModel.addSymbol(sym) },
                onBack = { showSignalRadarScreen = false }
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
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Market Switch (US / TW)
                Row(
                    modifier = Modifier.height(44.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            viewModel.setMarket("US")
                            if (searchQuery.isNotBlank()) viewModel.search(searchQuery)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (market == "US") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (market == "US") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.width(38.dp).fillMaxHeight(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("US", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Button(
                        onClick = {
                            viewModel.setMarket("TW")
                            if (searchQuery.isNotBlank()) viewModel.search(searchQuery)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (market == "TW") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (market == "TW") MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.width(38.dp).fillMaxHeight(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("TW", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1, softWrap = false)
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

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
                        label = {
                            Text(
                                text = if (isTwMarket) "搜尋" else "Search",
                                fontSize = 13.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown &&
                                    (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter) &&
                                    searchQuery.isNotBlank()
                                ) {
                                    submitFirstSearchMatch()
                                    true
                                } else {
                                    false
                                }
                            },
                        singleLine = true,
                        textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, fontFamily = cjkFont),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = { submitFirstSearchMatch() },
                            onDone = { submitFirstSearchMatch() }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        ),
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            searchQuery = ""
                                            expanded = false
                                            showNoResults = false
                                            viewModel.clearSearch()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Clear",
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(2.dp))
                                }
                                Button(
                                    onClick = { submitFirstSearchMatch() },
                                    enabled = searchQuery.isNotBlank(),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .height(32.dp)
                                        .widthIn(min = 44.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = if (isTwMarket) "加入" else "Add",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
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
                                text = { Text(if (isTwMarket) "搜尋中..." else "Searching...") },
                                onClick = { }
                            )
                        } else if (searchResults.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text(if (isTwMarket) "查無符合標的" else "No results found") },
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

                val triggeredAlertCount = signalRadar.triggeredAlerts.size
                val hasStopAlert = signalRadar.triggeredAlerts.any { it.alertType == RadarAlertType.STOP_TRIGGERED }
                val hasBuyAlert = signalRadar.triggeredAlerts.any {
                    it.alertType == RadarAlertType.BUY_TRIGGERED || it.alertType == RadarAlertType.DAY_TRADE_BUY
                }
                val bellAccent = when {
                    hasStopAlert -> tradeStrongBearColor(isTwMarket)
                    hasBuyAlert -> tradeBullColor(isTwMarket)
                    triggeredAlertCount > 0 -> tradeBearColor(isTwMarket)
                    radarNotificationsEnabled -> MaterialTheme.colorScheme.primary
                    else -> Color.Gray
                }
                Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = {
                            showSignalRadarScreen = true
                            viewModel.scanSignalRadar(forceRefresh = false)
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "買賣點雷達與通知",
                            tint = bellAccent,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    if (triggeredAlertCount > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 1.dp)
                                .defaultMinSize(minWidth = 15.dp, minHeight = 15.dp)
                                .clip(CircleShape)
                                .background(bellAccent)
                                .padding(horizontal = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (triggeredAlertCount > 9) "9+" else "$triggeredAlertCount",
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 10.sp
                            )
                        }
                    }
                }

                IconButton(onClick = { showSettingsDialog = true }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = if (isTwMarket) "設定" else "Settings",
                        tint = Color.Gray,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = {
                        viewModel.refreshVisitStats()
                        showInfoScreen = true
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Info",
                        tint = Color.Gray,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.refreshNow() },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .graphicsLayer { clip = false }
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                listState.layoutInfo.visibleItemsInfo
                                    .firstOrNull { item ->
                                        offset.y.toInt() in item.offset..(item.offset + item.size)
                                    }?.let { item ->
                                        val symKey = item.key as? String ?: return@let
                                        val symIndex = dragDropState.displaySymbols.indexOf(symKey)
                                        if (symIndex >= 0) {
                                            dragDropState.startDrag(symIndex, symKey)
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
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = if (isTwMarket) "__tw_portfolio_section__" else "__us_portfolio_section__") {
                    HomePortfolioSection(
                        summary = portfolioSummary,
                        isTwMarket = isTwMarket,
                        mode = portfolioCardMode,
                        onSelectMode = { viewModel.setPortfolioCardMode(it) },
                        onOpenPortfolio = { showPortfolioScreen = true },
                        onAddTrade = {
                            quickTradeSymbol = symbols.firstOrNull().orEmpty()
                            quickTradeType = TradeType.BUY
                            showQuickTradeDialog = true
                        },
                        valueHistory = portfolioValueHistory,
                        onSelectChartRange = { viewModel.setPortfolioChartRange(it) }
                    )
                }

                item(key = if (isTwMarket) "__tw_signal_radar_banner__" else "__us_signal_radar_banner__") {
                    HomeSignalRadarSection(
                        snapshot = signalRadar,
                        mode = homeRadarBannerMode,
                        notificationsEnabled = radarNotificationsEnabled,
                        onSelectMode = { viewModel.setHomeRadarBannerMode(it) },
                        onOpenRadar = {
                            showSignalRadarScreen = true
                            viewModel.scanSignalRadar(forceRefresh = false)
                        },
                        onOpenStock = { sym -> viewModel.openStockDetail(sym) }
                    )
                }

                item(key = if (isTwMarket) "__tw_indices_section__" else "__us_indices_section__") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isTwMarket) {
                            MarketIndicesModeSelectorBar(
                                title = "台股指數",
                                currentMode = taiexDisplayMode,
                                allIndices = remember { TwMarketIndex.entries.map { it.toUiItem() } },
                                enabledIds = remember(enabledTwIndices) { enabledTwIndices.map { it.yahooSymbol }.toSet() },
                                onSelectMode = { viewModel.setTaiexDisplayMode(it) },
                                onToggleIndexId = { id ->
                                    TwMarketIndex.fromSymbol(id)?.let { viewModel.toggleTwIndex(it) }
                                }
                            )
                            if (taiexDisplayMode != TaiexDisplayMode.HIDDEN && enabledTwIndices.isNotEmpty()) {
                                val uiItems = remember(enabledTwIndices) { enabledTwIndices.map { it.toUiItem() } }
                                val quoteById = remember(twIndexQuotes) { twIndexQuotes.mapKeys { it.key.yahooSymbol } }
                                when (taiexDisplayMode) {
                                    TaiexDisplayMode.TEXT -> MarketIndicesCompactGridCard(
                                        enabledIndices = uiItems,
                                        quotes = quoteById,
                                        isTwMarket = true,
                                        onSelectIndexAndExpand = { id ->
                                            TwMarketIndex.fromSymbol(id)?.let { viewModel.selectTwCardIndex(it) }
                                            viewModel.openStockDetail(id)
                                        }
                                    )
                                    TaiexDisplayMode.CARD -> MarketIndicesTabbedFullCard(
                                        enabledIndices = uiItems,
                                        selectedId = selectedTwCardIndex.yahooSymbol,
                                        quotes = quoteById,
                                        isTwMarket = true,
                                        isLandscape = isLandscape,
                                        onSelectIndexId = { id ->
                                            TwMarketIndex.fromSymbol(id)?.let { viewModel.selectTwCardIndex(it) }
                                        },
                                        onOpenDetail = { id -> viewModel.openStockDetail(id) }
                                    )
                                    TaiexDisplayMode.HIDDEN -> Unit
                                }
                            }
                            if (taiexDisplayMode != TaiexDisplayMode.HIDDEN) {
                                val activeTwSectors = if (selectedTwSectorBoard == SectorBoard.TW_OTC) {
                                    twOtcSectors
                                } else {
                                    twListedSectors
                                }
                                val targetTwIndexSymbol = if (selectedTwSectorBoard == SectorBoard.TW_OTC) {
                                    TwMarketIndex.TPEX.yahooSymbol
                                } else {
                                    TwMarketIndex.TAIEX.yahooSymbol
                                }
                                HomeMarketOverviewCard(
                                    isTwMarket = true,
                                    selectedBoard = selectedTwSectorBoard,
                                    sectorsData = activeTwSectors,
                                    twQuotes = twIndexQuotes,
                                    usQuotes = emptyMap(),
                                    isExpanded = homeMarketOverviewExpanded,
                                    isDetailed = false,
                                    allowDetailToggle = false,
                                    onToggleExpanded = {
                                        viewModel.setHomeMarketOverviewExpanded(!homeMarketOverviewExpanded)
                                    },
                                    onSelectTwBoard = { viewModel.selectTwSectorBoard(it) },
                                    onOpenDetail = { viewModel.openStockDetail(targetTwIndexSymbol) }
                                )
                            }
                        } else {
                            MarketIndicesModeSelectorBar(
                                title = "美股指數",
                                currentMode = usIndexDisplayMode,
                                allIndices = remember { UsMarketIndex.entries.map { it.toUiItem() } },
                                enabledIds = remember(enabledUsIndices) { enabledUsIndices.map { it.symbol }.toSet() },
                                onSelectMode = { viewModel.setUsIndexDisplayMode(it) },
                                onToggleIndexId = { id ->
                                    UsMarketIndex.fromSymbol(id)?.let { viewModel.toggleUsIndex(it) }
                                }
                            )
                            if (usIndexDisplayMode != TaiexDisplayMode.HIDDEN && enabledUsIndices.isNotEmpty()) {
                                val uiItems = remember(enabledUsIndices) { enabledUsIndices.map { it.toUiItem() } }
                                val quoteById = remember(usIndexQuotes) { usIndexQuotes.mapKeys { it.key.symbol } }
                                when (usIndexDisplayMode) {
                                    TaiexDisplayMode.TEXT -> MarketIndicesCompactGridCard(
                                        enabledIndices = uiItems,
                                        quotes = quoteById,
                                        isTwMarket = false,
                                        onSelectIndexAndExpand = { id ->
                                            UsMarketIndex.fromSymbol(id)?.let { viewModel.selectUsCardIndex(it) }
                                            viewModel.openStockDetail(id)
                                        }
                                    )
                                    TaiexDisplayMode.CARD -> MarketIndicesTabbedFullCard(
                                        enabledIndices = uiItems,
                                        selectedId = selectedUsCardIndex.symbol,
                                        quotes = quoteById,
                                        isTwMarket = false,
                                        isLandscape = isLandscape,
                                        onSelectIndexId = { id ->
                                            UsMarketIndex.fromSymbol(id)?.let { viewModel.selectUsCardIndex(it) }
                                        },
                                        onOpenDetail = { id -> viewModel.openStockDetail(id) }
                                    )
                                    TaiexDisplayMode.HIDDEN -> Unit
                                }
                            }
                            if (usIndexDisplayMode != TaiexDisplayMode.HIDDEN) {
                                HomeMarketOverviewCard(
                                    isTwMarket = false,
                                    selectedBoard = SectorBoard.US_SECTORS,
                                    sectorsData = usSectors,
                                    twQuotes = emptyMap(),
                                    usQuotes = usIndexQuotes,
                                    isExpanded = homeMarketOverviewExpanded,
                                    isDetailed = false,
                                    allowDetailToggle = false,
                                    onToggleExpanded = {
                                        viewModel.setHomeMarketOverviewExpanded(!homeMarketOverviewExpanded)
                                    },
                                    onSelectTwBoard = {},
                                    onOpenDetail = { viewModel.openStockDetail(selectedUsCardIndex.symbol) }
                                )
                            }
                        }
                    }
                }

                if (dragDropState.displaySymbols.isNotEmpty()) {
                    item(key = "__stock_card_mode_bar__") {
                        StockCardModeSelectorBar(
                            count = dragDropState.displaySymbols.size,
                            isDetailed = stockCardDetailed,
                            onSelectDetailed = { viewModel.setStockCardDetailed(it) }
                        )
                    }
                }

                val radarBySymbol = (signalRadar.watchlistItems + signalRadar.hotRecommendations)
                    .associateBy { it.symbol.uppercase().trim() }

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
                        holdingPosition = portfolioSummary.positionsBySymbol[symbol],
                        radarItem = radarBySymbol[symbol.uppercase().trim()],
                        isDragging = isDragging,
                        isTwMarket = market == "TW",
                        forecastDays = forecastDays,
                        strategy = strategy,
                        isLandscape = isLandscape,
                        showDetailedPrediction = stockCardDetailed,
                        onClick = {
                            if (dragDropState.draggingItemKey == null) {
                                viewModel.openStockDetail(symbol)
                            }
                        },
                        onOpenAnalysis = { analysisTab ->
                            if (dragDropState.draggingItemKey == null) {
                                viewModel.openStockDetail(symbol, initialAnalysisTab = analysisTab)
                            }
                        },
                        onRemove = { viewModel.removeSymbol(symbol) }
                    )
                }

                item(key = "__app_version_footer__") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = AppVersionInfo.DISPLAY_VERSION,
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }
                }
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
    isTwMarket: Boolean,
    hasGeminiApiKey: Boolean = false,
    currentGeminiModel: String = GeminiModelOption.AUTO.modelId,
    onOpenGeminiSettings: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int) -> Unit
) {
    var historyInput by remember { mutableStateOf(currentHistoryDays.toString()) }
    var forecastInput by remember { mutableStateOf(currentForecastDays.toString()) }
    var selectedStrategy by remember { mutableStateOf(currentStrategy) }
    var expandedStrategy by remember { mutableStateOf(false) }

    val strategyNames = if (isTwMarket) {
        mapOf(
            0 to "策略 0: 歷史股價回溯配合均線走勢預測",
            1 to "策略 1: 歷史股價回溯預測",
            2 to "策略 2: 布林通道相對位置預測",
            3 to "策略 3: 日周月均線預測 (48狀態模型)",
            4 to "策略 4: 日周月均線排列預測 (6狀態)",
            5 to "策略 5: 日周月均線斜率預測 (8狀態)",
            6 to "策略 6: 形態相似 K 線回測 (KNN)",
            7 to "策略 7: 量價動能複合策略 (RSI/KD＋量能)",
            8 to "策略 8: 多策略綜合集成 (推薦・多因子共識)"
        )
    } else {
        mapOf(
            0 to "Strategy 0: Historical Range + MA Trend",
            1 to "Strategy 1: Historical Price Range Backtest",
            2 to "Strategy 2: Bollinger Bands Position",
            3 to "Strategy 3: 1/5/20 MA Full Model (48 States)",
            4 to "Strategy 4: 1/5/20 MA Alignment (6 States)",
            5 to "Strategy 5: 1/5/20 MA Slope (8 States)",
            6 to "Strategy 6: KNN Pattern Similarity",
            7 to "Strategy 7: Volume + RSI/KD Momentum",
            8 to "Strategy 8: Multi-Factor Ensemble (Recommended)"
        )
    }

    val strategyDescriptions = if (isTwMarket) {
        mapOf(
            0 to "結合盤中即時價、歷史股價區間（含真實創高／破底回測）與 5MA／20MA 均線斜率，以逐筆百分比報酬統計勝率、期望報酬與盈虧比。",
            1 to "結合盤中即時價與歷史股價區間（含真實創高／破底回測，不限均線斜率），以逐筆百分比報酬統計未來 N 日勝率與期望報酬。",
            2 to "即時納入最新價格重算 20 日布林通道 4 區間位置，並以每筆歷史真實百分比報酬計算勝率、期望報酬與盈虧比。",
            3 to "即時納入最新價格重算 1MA／5MA／20MA 排列與斜率（48 種狀態），統計歷史相同狀態之百分比報酬與風險指標。",
            4 to "即時納入最新價格重算 1MA／5MA／20MA 之 6 種相對排列狀態，統計歷史後續百分比報酬與盈虧比。",
            5 to "即時納入最新價格重算 1MA／5MA／20MA 之 8 種上升／下降斜率組合，統計歷史後續百分比報酬與盈虧比。",
            6 to "將近 5 日波動標準化漲跌幅、5MA／20MA 乖離率、RSI14 與對數量能比組合成 9 維特徵向量，以 KNN 搜尋歷史最相似 K 線形態並依相似度與時間衰減加權回測。",
            7 to "整合 20MA 趨勢方向、RSI14／KD9 動能超買超賣與交叉狀態，以及 5 日相對量能放大／縮量結構，依近期加權計算勝率與期望報酬。",
            8 to "綜合集成形態相似 KNN (35%)、量價動能 (25%)、布林通道 (20%) 與區間均線共識 (20%)，依各子模型樣本可靠度與多因子方向一致度動態加權，大幅降低單一指標雜訊。"
        )
    } else {
        mapOf(
            0 to "Combines live price, historical price range (with real breakout/breakdown backtest), and 5MA/20MA slopes using true per-sample percentage returns.",
            1 to "Backtests live price against historical price range buckets (including real breakout/breakdown events) using true per-sample percentage returns.",
            2 to "Evaluates live 20-day Bollinger Band zone (4 zones) using true per-sample percentage forward returns, payoff ratio, and drawdown.",
            3 to "Combines live 1MA, 5MA, and 20MA alignment and slope into 48 states with true percentage returns and risk metrics.",
            4 to "Classifies live 1MA, 5MA, and 20MA ordering into 6 alignment states with true percentage returns and risk metrics.",
            5 to "Classifies live 1MA, 5MA, and 20MA rising/falling slopes into 8 states with true percentage returns and risk metrics.",
            6 to "Builds a 9-feature normalized pattern vector (5-day volatility-scaled returns, 5MA/20MA bias, RSI14, log volume ratio) and backtests top-K nearest historical patterns with similarity & recency decay.",
            7 to "Combines 20MA trend, RSI14/KD9 momentum regime, and 5-day relative volume surge/contraction with recency weighting and graceful fallback.",
            8 to "Ensemble consensus across KNN Pattern (35%), Volume Momentum (25%), Bollinger (20%), and Range/MA (20%), dynamically weighted by sample reliability and cross-model agreement."
        )
    }

    val cjkFont = FontFamily(Font(Res.font.noto_sans_tc))
    val textStyle = LocalTextStyle.current.copy(fontFamily = cjkFont)

    CompositionLocalProvider(LocalTextStyle provides textStyle) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (isTwMarket) "設定" else "Settings", style = textStyle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isTwMarket) "選擇預測策略：" else "Select Trading Strategy:",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        style = textStyle
                    )
                    ExposedDropdownMenuBox(
                        expanded = expandedStrategy,
                        onExpandedChange = { expandedStrategy = it }
                    ) {
                        OutlinedTextField(
                            value = strategyNames[selectedStrategy] ?: strategyNames[0]!!,
                            onValueChange = {},
                            readOnly = true,
                            textStyle = textStyle.copy(fontSize = 13.sp),
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedStrategy) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expandedStrategy,
                            onDismissRequest = { expandedStrategy = false }
                        ) {
                            strategyNames.forEach { (id, name) ->
                                DropdownMenuItem(
                                    text = { Text(name, style = textStyle.copy(fontSize = 13.sp)) },
                                    onClick = {
                                        selectedStrategy = id
                                        expandedStrategy = false
                                    }
                                )
                            }
                        }
                    }

                    Text(
                        text = strategyDescriptions[selectedStrategy] ?: strategyDescriptions[0]!!,
                        fontSize = 12.sp,
                        color = Color.Gray,
                        lineHeight = 17.sp,
                        style = textStyle
                    )

                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isTwMarket) "策略參數：" else "Strategy Parameters:",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        style = textStyle
                    )
                    OutlinedTextField(
                        value = historyInput,
                        onValueChange = { historyInput = it },
                        label = { Text(if (isTwMarket) "歷史回溯天數 (例如 60)" else "Historical Days (e.g. 60)", style = textStyle) },
                        textStyle = textStyle,
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = forecastInput,
                        onValueChange = { forecastInput = it },
                        label = { Text(if (isTwMarket) "預測交易日數 (例如 5)" else "Forecast Trading Days (e.g. 5)", style = textStyle) },
                        textStyle = textStyle,
                        singleLine = true
                    )

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    OutlinedButton(
                        onClick = onOpenGeminiSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.Start
                        ) {
                            Text(
                                text = if (isTwMarket) "Gemini AI 診斷設定（方案 B）" else "Gemini AI Diagnosis Settings",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = textStyle
                            )
                            Text(
                                text = if (hasGeminiApiKey) {
                                    "已設定本機 Key · $currentGeminiModel"
                                } else {
                                    "點此設定免費 Google AI Studio Key / 模型"
                                },
                                fontSize = 11.sp,
                                color = Color.Gray,
                                style = textStyle
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val h = historyInput.toIntOrNull() ?: currentHistoryDays
                    val f = forecastInput.toIntOrNull() ?: currentForecastDays
                    onSave(h, f, selectedStrategy)
                }) {
                    Text(if (isTwMarket) "儲存" else "Save", style = textStyle)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(if (isTwMarket) "取消" else "Cancel", style = textStyle)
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
    modifier: Modifier = Modifier,
    overnightStartTimestamp: Long? = null,
    overnightEndTimestamp: Long? = null,
    sessionStartTimestamp: Long? = null,
    sessionEndTimestamp: Long? = null
) {
    val validIndices = points.indices.filter { i ->
        i < timestamps.size && i < volumes.size && points[i].isFinite() && points[i] > 0f
    }

    if (validIndices.isEmpty()) return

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

            val firstTs = validTimestamps.first().toDouble()
            val lastTs = validTimestamps.last().toDouble()
            val startTime = sessionStartTimestamp?.toDouble()?.let { minOf(it, firstTs) } ?: firstTs
            val sessionSeconds = if (isTwMarket) 16200.0 else 23400.0
            val endTime = sessionEndTimestamp?.toDouble()?.let { maxOf(it, lastTs) }
                ?: maxOf(lastTs, startTime + sessionSeconds)
            val timeSpan = (endTime - startTime).coerceAtLeast(1.0)

            val rawTradingX = (((validTimestamps.last().toDouble() - startTime) / timeSpan) * width)
                .toFloat().coerceIn(0f, width)
            val currentTradingX = if (validPoints.size == 1) maxOf(rawTradingX, 8.dp.toPx().coerceAtMost(width)) else rawTradingX

            val flatY = priceHeight - ((safeClose - minPrice) / priceRange) * priceHeight
            drawDashedLine(y = flatY, width = currentTradingX, color = Color.Gray.copy(alpha = 0.7f))

            val intervalSec = if (validTimestamps.size >= 2) {
                (validTimestamps[1] - validTimestamps[0]).coerceIn(60L, 3600L).toDouble()
            } else {
                60.0
            }
            val barWidth = ((width / timeSpan) * intervalSec).toFloat().coerceIn(1.2f, 6f)

            // 0. Subtle purple zone shading for US Overnight segment
            val ovStart = overnightStartTimestamp
            val ovEnd = overnightEndTimestamp
            val hasOvernightRange = !isTwMarket && ovStart != null && ovEnd != null && ovEnd >= ovStart
            if (hasOvernightRange && ovStart != null && ovEnd != null) {
                val ovStartX = (((ovStart.toDouble() - startTime) / timeSpan) * width)
                    .toFloat().coerceIn(0f, width)
                val ovEndX = (((ovEnd.toDouble() - startTime) / timeSpan) * width)
                    .toFloat().coerceIn(ovStartX, width)
                if (ovEndX > ovStartX) {
                    drawRect(
                        color = Color(0xFF7E57C2).copy(alpha = 0.13f),
                        topLeft = Offset(ovStartX, 0f),
                        size = androidx.compose.ui.geometry.Size(width = ovEndX - ovStartX, height = totalHeight)
                    )
                }
            }

            // 1. Draw Volume Bars
            validIndices.forEachIndexed { idx, _ ->
                val t = validTimestamps[idx].toDouble()
                val vol = validVolumes[idx]
                val x = (((t - startTime) / timeSpan) * width).toFloat().coerceIn(0f, width)

                val barH = if (maxVol > 0f) (vol / maxVol) * volumeHeight else 0f
                val y = volumeBottom - barH
                val isOvVol = hasOvernightRange && ovStart != null && ovEnd != null &&
                    validTimestamps[idx] in ovStart..ovEnd

                drawRect(
                    color = if (isOvVol) Color(0xFF7E57C2).copy(alpha = 0.45f) else volumeColor,
                    topLeft = Offset(x, y),
                    size = androidx.compose.ui.geometry.Size(width = barWidth, height = barH)
                )
            }

            // 2. Draw Price Path (or single opening dot right at 09:00)
            if (validPoints.size == 1) {
                val x = (((validTimestamps[0].toDouble() - startTime) / timeSpan) * width)
                    .toFloat().coerceIn(2.dp.toPx(), width)
                val y = priceHeight - ((validPoints[0] - minPrice) / priceRange) * priceHeight
                drawCircle(
                    color = lineColor,
                    radius = 2.5.dp.toPx(),
                    center = Offset(x, y)
                )
            } else {
                val mainPath = Path()
                val overnightPath = Path()
                var mainStarted = false
                var ovStarted = false
                var prevX = 0f
                var prevY = 0f
                var prevIsOv = false

                validIndices.forEachIndexed { idx, _ ->
                    val tsLong = validTimestamps[idx]
                    val t = tsLong.toDouble()
                    val price = validPoints[idx]
                    val x = (((t - startTime) / timeSpan) * width).toFloat().coerceIn(0f, width)
                    val y = priceHeight - ((price - minPrice) / priceRange) * priceHeight
                    val isOv = hasOvernightRange && ovStart != null && ovEnd != null && tsLong in ovStart..ovEnd

                    if (isOv) {
                        if (!ovStarted) {
                            if (idx > 0 && !prevIsOv) {
                                overnightPath.moveTo(prevX, prevY)
                                overnightPath.lineTo(x, y)
                            } else {
                                overnightPath.moveTo(x, y)
                            }
                            ovStarted = true
                        } else {
                            overnightPath.lineTo(x, y)
                        }
                    } else {
                        if (!mainStarted) {
                            if (idx > 0 && prevIsOv) {
                                mainPath.moveTo(prevX, prevY)
                                mainPath.lineTo(x, y)
                            } else {
                                mainPath.moveTo(x, y)
                            }
                            mainStarted = true
                        } else {
                            mainPath.lineTo(x, y)
                        }
                    }
                    prevX = x
                    prevY = y
                    prevIsOv = isOv
                }

                if (mainStarted) {
                    drawPath(
                        path = mainPath,
                        color = lineColor,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
                if (ovStarted) {
                    drawPath(
                        path = overnightPath,
                        color = Color(0xFF7E57C2),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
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
    holdingPosition: StockPositionSummary? = null,
    radarItem: RadarScanItem? = null,
    isDragging: Boolean,
    isTwMarket: Boolean,
    forecastDays: Int,
    strategy: Int,
    isLandscape: Boolean,
    showDetailedPrediction: Boolean = true,
    onClick: () -> Unit,
    onOpenAnalysis: (TradingAnalysisTab) -> Unit = {},
    onRemove: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 8.dp else 4.dp),
        colors = CardDefaults.cardColors(containerColor = if (isDragging) Color(0xFFF5F5F5) else MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                            modifier = Modifier.width(if (isLandscape) 340.dp else 80.dp).height(if (isLandscape) 44.dp else 36.dp),
                            overnightStartTimestamp = quote.overnightStartTimestamp,
                            overnightEndTimestamp = quote.overnightEndTimestamp,
                            sessionStartTimestamp = quote.chartSessionStartTimestamp,
                            sessionEndTimestamp = quote.chartSessionEndTimestamp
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
                val isFlat = quote.change == 0.0
                val color = if (isFlat) {
                    MaterialTheme.colorScheme.onSurface
                } else if (isTwMarket) {
                    if (isPositive) Color(0xFFE53935) else Color(0xFF43A047)
                } else {
                    if (isPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
                }
                val sign = if (quote.change > 0.0) "+" else ""

                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$${quote.currentPrice}",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Medium,
                            color = color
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
                        text = "$sign${formatPriceText(quote.change)} ($sign${formatPriceText(quote.percentChange)}%)",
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
                        val isAfterHoursFlat = quote.afterHoursChange == 0.0
                        val afterHoursColor = if (isAfterHoursFlat) {
                            MaterialTheme.colorScheme.onSurface
                        } else if (isTwMarket) {
                            if (isAfterHoursPositive) Color(0xFFE53935) else Color(0xFF43A047)
                        } else {
                            if (isAfterHoursPositive) Color(0xFF4CAF50) else Color(0xFFF44336)
                        }
                        val afterHoursSign = if (quote.afterHoursChange > 0.0) "+" else ""

                        val sessionPrefix = quote.afterHoursLabel?.takeIf { it.isNotBlank() } ?: "盤後"
                        val nightTimeLabel = if (!quote.afterHoursTime.isNullOrBlank()) " (${quote.afterHoursTime})" else ""

                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "$sessionPrefix: $${formatPriceText(quote.afterHoursPrice)}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = afterHoursColor
                            )
                            if (nightTimeLabel.isNotEmpty()) {
                                Text(
                                    text = nightTimeLabel,
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                        }
                        Text(
                            text = "$afterHoursSign${formatPriceText(quote.afterHoursChange)} ($afterHoursSign${formatPriceText(quote.afterHoursPercentChange)}%)",
                            fontSize = 13.sp,
                            color = afterHoursColor
                        )
                    }

                    if (showDetailedPrediction) {
                        Spacer(modifier = Modifier.height(4.dp))
                        if (strategy in 0..8) {
                            if (!quote.hasBacktestData) {
                                Text(
                                    text = if (isTwMarket) "歷史無足夠相符樣本可預測" else "No matched data to predict.",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.Gray,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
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
                                    6 -> "KNN "
                                    7 -> if (isTwMarket) "量價 " else "VolMom "
                                    8 -> if (isTwMarket) "綜合 " else "Ens "
                                    else -> ""
                                }
                                Text(
                                    text = "$prefix${forecastDays}d $label: $probPercent% | Exp: $returnSign$returnPercent%",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = probColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (quote.backtestSampleCount > 0) {
                                    val metaParts = mutableListOf<String>()
                                    metaParts.add(if (isTwMarket) "樣本 ${quote.backtestSampleCount}" else "N=${quote.backtestSampleCount}")
                                    val rr = quote.backtestPayoffRatio
                                    if (rr != null) {
                                        val rrStr = if (rr >= 9.95f) ">9.9" else (((rr * 10f).toInt()) / 10.0).toString()
                                        metaParts.add(if (isTwMarket) "盈虧比 $rrStr" else "R/R $rrStr")
                                    }
                                    val worst = quote.backtestMaxDrawdown
                                    if (worst != null && worst < -0.0005f && (rr == null || isLandscape)) {
                                        val worstPct = ((abs(worst) * 100 * 10).toInt()) / 10.0
                                        metaParts.add(if (isTwMarket) "最差 -$worstPct%" else "Worst -$worstPct%")
                                    }
                                    val confText = when (quote.backtestConfidence) {
                                        BacktestConfidence.HIGH -> if (isTwMarket) "信心高" else "High"
                                        BacktestConfidence.MEDIUM -> if (isTwMarket) "信心中" else "Med"
                                        BacktestConfidence.LOW -> if (isTwMarket) "信心低" else "Low"
                                        BacktestConfidence.NONE -> ""
                                    }
                                    val confColor = when (quote.backtestConfidence) {
                                        BacktestConfidence.HIGH -> Color(0xFF1565C0)
                                        BacktestConfidence.MEDIUM -> Color(0xFFEF6C00)
                                        BacktestConfidence.LOW, BacktestConfidence.NONE -> Color.Gray
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = metaParts.joinToString(" · "),
                                            fontSize = 10.sp,
                                            color = Color.Gray,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (confText.isNotEmpty()) {
                                            Text(
                                                text = "· $confText",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = confColor,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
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
        if (holdingPosition != null && holdingPosition.isOpen) {
            StockItemHoldingStrip(
                position = holdingPosition,
                isTwMarket = isTwMarket
            )
        }
        StockItemQuickAnalysisRow(
            radarItem = radarItem,
            isTwMarket = isTwMarket,
            onOpenAnalysis = onOpenAnalysis
        )
        }
    }
}

@Composable
private fun StockItemQuickAnalysisRow(
    radarItem: RadarScanItem?,
    isTwMarket: Boolean,
    onOpenAnalysis: (TradingAnalysisTab) -> Unit
) {
    val signalAccent = if (radarItem != null) {
        radarAlertColor(radarItem.alertType, radarItem.stance, isTwMarket)
    } else {
        tradeNeutralColor
    }
    val signalLabel = when {
        radarItem != null && radarItem.alertType != RadarAlertType.NONE ->
            "${radarItem.alertType.shortLabel}·${radarItem.compositeScore}分"
        radarItem != null ->
            "${tradeStanceShortLabel(radarItem.stance)}·${radarItem.compositeScore}分"
        else -> "買賣點"
    }

    Spacer(modifier = Modifier.height(7.dp))
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StockCardQuickActionChip(
            label = signalLabel,
            accent = signalAccent,
            highlighted = radarItem != null && radarItem.alertType != RadarAlertType.NONE,
            onClick = { onOpenAnalysis(TradingAnalysisTab.TRADE_SIGNAL) },
            modifier = Modifier.weight(1.25f)
        )
        StockCardQuickActionChip(
            label = "當沖",
            accent = Color(0xFFE65100),
            highlighted = false,
            onClick = { onOpenAnalysis(TradingAnalysisTab.DAY_TRADE) },
            modifier = Modifier.weight(0.9f)
        )
        StockCardQuickActionChip(
            label = "AI診斷",
            accent = Color(0xFF6A1B9A),
            highlighted = false,
            onClick = { onOpenAnalysis(TradingAnalysisTab.AI_DIAGNOSIS) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StockCardQuickActionChip(
    label: String,
    accent: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = if (highlighted) 0.16f else 0.09f),
        border = BorderStroke(
            width = if (highlighted) 1.dp else 0.7.dp,
            color = accent.copy(alpha = if (highlighted) 0.45f else 0.24f)
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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

private data class MarketIndexUiItem(
    val id: String,
    val displayName: String,
    val shortName: String,
    val subtitle: String
)

private fun TwMarketIndex.toUiItem(): MarketIndexUiItem =
    MarketIndexUiItem(yahooSymbol, displayName, shortName, subtitle)

private fun UsMarketIndex.toUiItem(): MarketIndexUiItem =
    MarketIndexUiItem(symbol, displayName, shortName, subtitle)

@Composable
private fun marketIndexTrendColor(change: Double, isTwMarket: Boolean): Color = when {
    change > 0.0 -> if (isTwMarket) Color(0xFFE53935) else Color(0xFF4CAF50)
    change < 0.0 -> if (isTwMarket) Color(0xFF43A047) else Color(0xFFF44336)
    else -> MaterialTheme.colorScheme.onSurface
}

@Composable
private fun StockCardModeSelectorBar(
    count: Int,
    isDetailed: Boolean,
    onSelectDetailed: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "個股名片 ($count)",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.Gray,
            maxLines = 1,
            softWrap = false
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(false to "精簡", true to "詳細").forEach { (detailedOption, label) ->
                val selected = isDetailed == detailedOption
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectDetailed(detailedOption) }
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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun MarketIndicesModeSelectorBar(
    title: String,
    currentMode: TaiexDisplayMode,
    allIndices: List<MarketIndexUiItem>,
    enabledIds: Set<String>,
    onSelectMode: (TaiexDisplayMode) -> Unit,
    onToggleIndexId: (String) -> Unit
) {
    var showPicker by remember(title) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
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
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.Gray,
                    maxLines = 1,
                    softWrap = false
                )
                if (allIndices.size > 1) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (showPicker) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showPicker = !showPicker }
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 8.dp, end = 5.dp, top = 3.dp, bottom = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            val pickerTint = if (showPicker) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(
                                text = "自訂 (${enabledIds.size}/${allIndices.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = pickerTint,
                                maxLines = 1,
                                softWrap = false
                            )
                            Icon(
                                imageVector = if (showPicker) {
                                    Icons.Default.KeyboardArrowUp
                                } else {
                                    Icons.Default.KeyboardArrowDown
                                },
                                contentDescription = if (showPicker) "收合自訂指數" else "展開自訂指數",
                                tint = pickerTint,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TaiexDisplayMode.entries.forEach { mode ->
                    val selected = currentMode == mode
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectMode(mode) }
                    ) {
                        Text(
                            text = mode.shortLabel,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = showPicker && allIndices.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                allIndices.forEach { idx ->
                    val isEnabled = idx.id in enabledIds
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isEnabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onToggleIndexId(idx.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            val chipTint = if (isEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Gray
                            }
                            Text(
                                text = idx.shortName,
                                fontSize = 11.sp,
                                fontWeight = if (isEnabled) FontWeight.Bold else FontWeight.Medium,
                                color = chipTint,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (isEnabled) {
                                Spacer(modifier = Modifier.width(3.dp))
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "已啟用",
                                    tint = chipTint,
                                    modifier = Modifier.size(12.dp)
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
private fun MarketIndicesCompactGridCard(
    enabledIndices: List<MarketIndexUiItem>,
    quotes: Map<String, StockQuote>,
    isTwMarket: Boolean,
    onSelectIndexAndExpand: (String) -> Unit
) {
    if (enabledIndices.size == 1) {
        val idx = enabledIndices.first()
        val quote = quotes[idx.id]
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectIndexAndExpand(idx.id) },
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = idx.displayName,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (quote != null && quote.lastUpdated.isNotEmpty()) {
                        Text(
                            text = "(${quote.lastUpdated})",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (quote == null) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    val color = marketIndexTrendColor(quote.change, isTwMarket)
                    val sign = if (quote.change > 0.0) "+" else ""
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = formatIndexPoints(quote.currentPrice),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = color,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "$sign${formatIndexPoints(quote.change)} ($sign${formatPriceText(quote.percentChange)}%)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = color,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        return
    }

    val rows = remember(enabledIndices) { enabledIndices.chunked(2) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { idx ->
                        val quote = quotes[idx.id]
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.40f),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectIndexAndExpand(idx.id) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = idx.displayName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (quote != null) {
                                        val color = marketIndexTrendColor(quote.change, isTwMarket)
                                        val sign = if (quote.change > 0.0) "+" else ""
                                        Text(
                                            text = "$sign${formatPriceText(quote.percentChange)}%",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = color,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                if (quote == null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(19.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 1.8.dp
                                        )
                                    }
                                } else {
                                    val color = marketIndexTrendColor(quote.change, isTwMarket)
                                    val sign = if (quote.change > 0.0) "+" else ""
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        Text(
                                            text = formatIndexPoints(quote.currentPrice),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = color,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Text(
                                            text = "$sign${formatIndexPoints(quote.change)}",
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = color,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (rowItems.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MarketIndicesTabbedFullCard(
    enabledIndices: List<MarketIndexUiItem>,
    selectedId: String,
    quotes: Map<String, StockQuote>,
    isTwMarket: Boolean,
    isLandscape: Boolean,
    onSelectIndexId: (String) -> Unit,
    onOpenDetail: (String) -> Unit
) {
    val activeIndex = enabledIndices.firstOrNull { it.id == selectedId } ?: enabledIndices.first()
    val quote = quotes[activeIndex.id]

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (enabledIndices.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    enabledIndices.forEach { idx ->
                        val isSelected = idx.id == activeIndex.id
                        val idxQuote = quotes[idx.id]
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectIndexId(idx.id) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = idx.shortName,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    softWrap = false
                                )
                                val pctText = idxQuote?.let {
                                    val s = if (it.change > 0.0) "+" else ""
                                    "$s${formatOneDecimal(it.percentChange)}%"
                                } ?: "..."
                                val pctColor = when {
                                    isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f)
                                    idxQuote == null -> Color.Gray
                                    else -> marketIndexTrendColor(idxQuote.change, isTwMarket)
                                }
                                Text(
                                    text = pctText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = pctColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onOpenDetail(activeIndex.id) }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = activeIndex.displayName,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "詳細 ›",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Text(
                        text = "${activeIndex.subtitle} · 即時",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        maxLines = 1
                    )
                    if (quote != null && quote.chartPoints.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        StockSparklineWithVolume(
                            points = quote.chartPoints,
                            timestamps = quote.chartTimestamps,
                            volumes = quote.chartVolumes,
                            previousClose = quote.previousClose,
                            isPositive = quote.change >= 0.0,
                            isTwMarket = isTwMarket,
                            modifier = Modifier
                                .width(if (isLandscape) 340.dp else 80.dp)
                                .height(if (isLandscape) 44.dp else 36.dp),
                            sessionStartTimestamp = quote.chartSessionStartTimestamp,
                            sessionEndTimestamp = quote.chartSessionEndTimestamp
                        )
                    }
                }

                if (quote == null) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                } else {
                    val color = marketIndexTrendColor(quote.change, isTwMarket)
                    val sign = if (quote.change > 0.0) "+" else ""

                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = formatIndexPoints(quote.currentPrice),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Medium,
                                color = color,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (quote.lastUpdated.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "(${quote.lastUpdated})",
                                    fontSize = 11.sp,
                                    color = Color.Gray,
                                    modifier = Modifier.padding(bottom = 2.dp),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Text(
                            text = "$sign${formatIndexPoints(quote.change)} ($sign${formatPriceText(quote.percentChange)}%)",
                            fontSize = 14.sp,
                            color = color,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (quote.dayHigh != null && quote.dayLow != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "H: ${formatIndexPoints(quote.dayHigh)}  L: ${formatIndexPoints(quote.dayLow)}",
                                fontSize = 11.sp,
                                color = Color.Gray,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun formatIndexPoints(value: Double): String {
    val scaled = kotlin.math.round(value * 100.0).toLong()
    val isNeg = scaled < 0L
    val absScaled = abs(scaled)
    val whole = absScaled / 100L
    val frac = absScaled % 100L
    val fracStr = if (frac < 10L) "0$frac" else "$frac"
    return "${if (isNeg) "-" else ""}${formatWithCommas(whole)}.$fracStr"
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
