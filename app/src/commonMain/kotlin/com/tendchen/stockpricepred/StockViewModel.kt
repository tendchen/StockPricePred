package com.tendchen.stockpricepred

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.round
import kotlin.time.TimeSource

internal const val INITIAL_STOCK_STAGGER_MS = 350L
internal const val MANUAL_REFRESH_STAGGER_MS = 250L
internal const val MIN_STEADY_STOCK_STEP_MS = 500L
internal const val MIN_POST_FETCH_COOLDOWN_MS = 250L

internal fun computeSteadyRoundRobinStepMs(
    symbolCount: Int,
    cycleMs: Long = QUOTE_POLL_INTERVAL_MS,
    minStepMs: Long = MIN_STEADY_STOCK_STEP_MS
): Long {
    if (symbolCount <= 1) return cycleMs
    return (cycleMs / symbolCount).coerceIn(minStepMs, cycleMs)
}

internal fun selectNextRoundRobinSymbol(
    symbols: List<String>,
    lastFetchedAtMs: Map<String, Long>
): String? {
    if (symbols.isEmpty()) return null
    symbols.firstOrNull { it !in lastFetchedAtMs }?.let { return it }
    return symbols.minByOrNull { lastFetchedAtMs[it] ?: Long.MIN_VALUE }
}

internal fun computeNextRoundRobinDelayMs(
    targetSymbol: String,
    symbolCount: Int,
    lastFetchedAtMs: Map<String, Long>,
    lastAnyFetchStartedAtMs: Long?,
    lastAnyFetchFinishedAtMs: Long?,
    nowMs: Long,
    cycleMs: Long = QUOTE_POLL_INTERVAL_MS,
    initialStaggerMs: Long = INITIAL_STOCK_STAGGER_MS,
    minSteadyStepMs: Long = MIN_STEADY_STOCK_STEP_MS,
    minPostFetchCooldownMs: Long = MIN_POST_FETCH_COOLDOWN_MS
): Long {
    val lastForTarget = lastFetchedAtMs[targetSymbol]
    if (lastForTarget == null) {
        if (lastAnyFetchFinishedAtMs == null) return 0L
        return (initialStaggerMs - (nowMs - lastAnyFetchFinishedAtMs)).coerceAtLeast(0L)
    }
    val steadyStepMs = computeSteadyRoundRobinStepMs(
        symbolCount = symbolCount,
        cycleMs = cycleMs,
        minStepMs = minSteadyStepMs
    )
    val waitForSymbolCycle = cycleMs - (nowMs - lastForTarget)
    val waitForStepSchedule = if (lastAnyFetchStartedAtMs != null) {
        steadyStepMs - (nowMs - lastAnyFetchStartedAtMs)
    } else {
        0L
    }
    val waitForCooldown = if (lastAnyFetchFinishedAtMs != null) {
        minPostFetchCooldownMs - (nowMs - lastAnyFetchFinishedAtMs)
    } else {
        0L
    }
    return maxOf(waitForSymbolCycle, waitForStepSchedule, waitForCooldown, 0L)
}

class StockViewModel {
    private val repository = StockRepository()
    private val storage = SettingsStorage()
    private val viewModelScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val defaultUsList = listOf("NVDA", "QCOM", "VIR", "GOOG", "MU", "ANT", "SPCX")
    private val defaultTwList = listOf("2330.TW", "2317.TW", "2454.TW", "2603.TW")

    private fun loadStoredSymbols(key: String, defaultList: List<String>): MutableList<String> {
        val saved = storage.getString(key, "")
        val parsed = if (saved.isNotBlank()) {
            saved.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else emptyList()

        return if (parsed.isNotEmpty()) {
            parsed.toMutableList()
        } else {
            defaultList.toMutableList()
        }
    }

    private fun saveStoredSymbols(key: String, list: List<String>) {
        storage.putString(key, list.joinToString(","))
    }

    private val usSymbolsList = loadStoredSymbols("us_symbols", defaultUsList)
    private val twSymbolsList = loadStoredSymbols("tw_symbols", defaultTwList)

    fun getDisplayName(symbol: String, maxChineseChars: Int = 6): String {
        marketIndexDisplayName(symbol)?.let { return it }
        return repository.getTwNameMap(maxChineseChars)[symbol.uppercase()] ?: symbol
    }

    private fun resolveQuoteForSymbol(symbol: String): StockQuote? {
        val clean = symbol.uppercase().trim()
        TwMarketIndex.fromSymbol(clean)?.let { return _twIndexQuotes.value[it] }
        UsMarketIndex.fromSymbol(clean)?.let { return _usIndexQuotes.value[it] }
        return _uiState.value[clean]
    }

    private val _market = MutableStateFlow(storage.getString("market_mode", "US"))
    val market: StateFlow<String> = _market.asStateFlow()

    private val _historyDays = MutableStateFlow(storage.getString("history_days", "60").toIntOrNull() ?: 60)
    val historyDays: StateFlow<Int> = _historyDays.asStateFlow()

    private val _forecastDays = MutableStateFlow(storage.getString("forecast_days", "5").toIntOrNull() ?: 5)
    val forecastDays: StateFlow<Int> = _forecastDays.asStateFlow()

    private val _strategy = MutableStateFlow(storage.getString("strategy_type", "0").toIntOrNull()?.coerceIn(0, 8) ?: 0)
    val strategy: StateFlow<Int> = _strategy.asStateFlow()

    private val _symbols = MutableStateFlow<List<String>>(
        if (_market.value == "TW") twSymbolsList.toList() else usSymbolsList.toList()
    )
    val symbols: StateFlow<List<String>> = _symbols.asStateFlow()

    private val _uiState = MutableStateFlow<Map<String, StockQuote?>>(emptyMap())
    val uiState: StateFlow<Map<String, StockQuote?>> = _uiState.asStateFlow()

    private val _searchResults = MutableStateFlow<List<YahooSearchQuote>>(emptyList())
    val searchResults: StateFlow<List<YahooSearchQuote>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _selectedSymbol = MutableStateFlow<String?>(null)
    val selectedSymbol: StateFlow<String?> = _selectedSymbol.asStateFlow()

    private val _selectedStockDetail = MutableStateFlow<StockDetail?>(null)
    val selectedStockDetail: StateFlow<StockDetail?> = _selectedStockDetail.asStateFlow()

    private val _selectedDetailTab = MutableStateFlow(DetailTab.TRADING)
    val selectedDetailTab: StateFlow<DetailTab> = _selectedDetailTab.asStateFlow()

    private val _selectedAnalysisTab = MutableStateFlow<TradingAnalysisTab?>(null)
    val selectedAnalysisTab: StateFlow<TradingAnalysisTab?> = _selectedAnalysisTab.asStateFlow()

    /**
     * Tracks whether the analysis screen (買賣點 / 當沖 / AI診斷) was opened directly
     * from outside StockDetailScreen (e.g. Home card quick bar or notification) so that
     * Back returns to the actual previous screen instead of dropping onto the Trading tab.
     */
    private val _analysisOpenedDirectly = MutableStateFlow(false)

    private val _selectedTechnicalData = MutableStateFlow<TechnicalData?>(null)
    val selectedTechnicalData: StateFlow<TechnicalData?> = _selectedTechnicalData.asStateFlow()

    private val _selectedFundamentalData = MutableStateFlow<FundamentalData?>(null)
    val selectedFundamentalData: StateFlow<FundamentalData?> = _selectedFundamentalData.asStateFlow()

    private val _selectedAfterHoursData = MutableStateFlow<AfterHoursData?>(null)
    val selectedAfterHoursData: StateFlow<AfterHoursData?> = _selectedAfterHoursData.asStateFlow()

    private val _twListedSectors = MutableStateFlow<MarketSectorsData?>(null)
    val twListedSectors: StateFlow<MarketSectorsData?> = _twListedSectors.asStateFlow()

    private val _twOtcSectors = MutableStateFlow<MarketSectorsData?>(null)
    val twOtcSectors: StateFlow<MarketSectorsData?> = _twOtcSectors.asStateFlow()

    private val _usSectors = MutableStateFlow<MarketSectorsData?>(null)
    val usSectors: StateFlow<MarketSectorsData?> = _usSectors.asStateFlow()

    private val _selectedTwSectorBoard = MutableStateFlow(
        SectorBoard.fromCode(storage.getString("tw_selected_sector_board", SectorBoard.TW_LISTED.code))
            .takeIf { it.isTwMarket } ?: SectorBoard.TW_LISTED
    )
    val selectedTwSectorBoard: StateFlow<SectorBoard> = _selectedTwSectorBoard.asStateFlow()

    private val _homeMarketOverviewExpanded = MutableStateFlow(
        storage.getString("home_market_overview_expanded", "true") != "false"
    )
    val homeMarketOverviewExpanded: StateFlow<Boolean> = _homeMarketOverviewExpanded.asStateFlow()

    private val _homeMarketOverviewDetailed = MutableStateFlow(
        storage.getString("home_market_overview_detailed", "false") == "true"
    )
    val homeMarketOverviewDetailed: StateFlow<Boolean> = _homeMarketOverviewDetailed.asStateFlow()

    private val _selectedNewsData = MutableStateFlow<StockNewsData?>(null)
    val selectedNewsData: StateFlow<StockNewsData?> = _selectedNewsData.asStateFlow()

    private val _selectedAnalystData = MutableStateFlow<AnalystInsightsData?>(null)
    val selectedAnalystData: StateFlow<AnalystInsightsData?> = _selectedAnalystData.asStateFlow()

    private val _activeNewsArticle = MutableStateFlow<NewsArticleContent?>(null)
    val activeNewsArticle: StateFlow<NewsArticleContent?> = _activeNewsArticle.asStateFlow()

    private val _taiexDisplayMode = MutableStateFlow(
        TaiexDisplayMode.fromCode(storage.getString("taiex_display_mode", "2").toIntOrNull() ?: 2)
    )
    val taiexDisplayMode: StateFlow<TaiexDisplayMode> = _taiexDisplayMode.asStateFlow()

    private val _enabledTwIndices = MutableStateFlow(
        TwMarketIndex.parseStoredList(storage.getString("tw_enabled_indices", ""))
    )
    val enabledTwIndices: StateFlow<List<TwMarketIndex>> = _enabledTwIndices.asStateFlow()

    private val _selectedTwCardIndex = MutableStateFlow(
        TwMarketIndex.fromSymbol(storage.getString("tw_selected_card_index", "^TWII"))
            ?.takeIf { it in _enabledTwIndices.value }
            ?: _enabledTwIndices.value.firstOrNull()
            ?: TwMarketIndex.TAIEX
    )
    val selectedTwCardIndex: StateFlow<TwMarketIndex> = _selectedTwCardIndex.asStateFlow()

    private val _twIndexQuotes = MutableStateFlow<Map<TwMarketIndex, StockQuote>>(emptyMap())
    val twIndexQuotes: StateFlow<Map<TwMarketIndex, StockQuote>> = _twIndexQuotes.asStateFlow()

    private val _usIndexDisplayMode = MutableStateFlow(
        TaiexDisplayMode.fromCode(storage.getString("us_index_display_mode", "1").toIntOrNull() ?: 1)
    )
    val usIndexDisplayMode: StateFlow<TaiexDisplayMode> = _usIndexDisplayMode.asStateFlow()

    private val _enabledUsIndices = MutableStateFlow(
        UsMarketIndex.parseStoredList(storage.getString("us_enabled_indices", ""))
    )
    val enabledUsIndices: StateFlow<List<UsMarketIndex>> = _enabledUsIndices.asStateFlow()

    private val _selectedUsCardIndex = MutableStateFlow(
        UsMarketIndex.fromSymbol(storage.getString("us_selected_card_index", "^GSPC"))
            ?.takeIf { it in _enabledUsIndices.value }
            ?: _enabledUsIndices.value.firstOrNull()
            ?: UsMarketIndex.SP500
    )
    val selectedUsCardIndex: StateFlow<UsMarketIndex> = _selectedUsCardIndex.asStateFlow()

    private val _usIndexQuotes = MutableStateFlow<Map<UsMarketIndex, StockQuote>>(emptyMap())
    val usIndexQuotes: StateFlow<Map<UsMarketIndex, StockQuote>> = _usIndexQuotes.asStateFlow()

    private val _stockCardDetailed = MutableStateFlow(
        storage.getString("stock_card_detailed", "true") != "false"
    )
    val stockCardDetailed: StateFlow<Boolean> = _stockCardDetailed.asStateFlow()

    private val _visitStats = MutableStateFlow(VisitStats(isLoading = true))
    val visitStats: StateFlow<VisitStats> = _visitStats.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()
    private val manualRefreshPending = MutableStateFlow(false)

    private val _isTradingRefreshing = MutableStateFlow(false)
    val isTradingRefreshing: StateFlow<Boolean> = _isTradingRefreshing.asStateFlow()

    private val _tradeTransactions = MutableStateFlow(
        deserializeTradeTransactions(storage.getString("portfolio_transactions_v1", ""))
    )
    val tradeTransactions: StateFlow<List<TradeTransaction>> = _tradeTransactions.asStateFlow()

    private val _portfolioCardMode = MutableStateFlow(
        TaiexDisplayMode.fromCode(storage.getString("portfolio_card_mode", "2").toIntOrNull() ?: 2)
    )
    val portfolioCardMode: StateFlow<TaiexDisplayMode> = _portfolioCardMode.asStateFlow()

    private val _portfolioCostMethod = MutableStateFlow(
        when (storage.getString("portfolio_cost_method", PortfolioCostMethod.NET_BREAKEVEN.name)) {
            PortfolioCostMethod.WEIGHTED_AVERAGE.name -> PortfolioCostMethod.WEIGHTED_AVERAGE
            else -> PortfolioCostMethod.NET_BREAKEVEN
        }
    )
    val portfolioCostMethod: StateFlow<PortfolioCostMethod> = _portfolioCostMethod.asStateFlow()

    private val _portfolioChartRange = MutableStateFlow(
        PortfolioChartRange.fromCode(storage.getString("portfolio_chart_range", PortfolioChartRange.ONE_MONTH.code))
    )

    private val _portfolioValueHistory = MutableStateFlow(
        PortfolioValueHistoryState(
            market = _market.value,
            selectedRange = _portfolioChartRange.value
        )
    )
    val portfolioValueHistory: StateFlow<PortfolioValueHistoryState> = _portfolioValueHistory.asStateFlow()

    private val _geminiApiKey = MutableStateFlow(storage.getString("gemini_api_key", ""))
    val geminiApiKey: StateFlow<String> = _geminiApiKey.asStateFlow()

    private val _geminiModel = MutableStateFlow(
        normalizeGeminiModelId(
            storage.getString("gemini_model", GeminiModelOption.AUTO.modelId)
        )
    )
    val geminiModel: StateFlow<String> = _geminiModel.asStateFlow()

    private val _aiDiagnosisNewsCount = MutableStateFlow(
        sanitizeAiDiagnosisNewsCount(
            storage.getString("gemini_news_count", AI_DIAGNOSIS_MAX_NEWS_COUNT.toString())
                .toIntOrNull() ?: AI_DIAGNOSIS_MAX_NEWS_COUNT
        )
    )
    val aiDiagnosisNewsCount: StateFlow<Int> = _aiDiagnosisNewsCount.asStateFlow()

    private val _aiDiagnosisResult = MutableStateFlow<AiDiagnosisResult?>(null)
    val aiDiagnosisResult: StateFlow<AiDiagnosisResult?> = _aiDiagnosisResult.asStateFlow()

    private val _availableGeminiModels = MutableStateFlow<List<String>>(emptyList())
    val availableGeminiModels: StateFlow<List<String>> = _availableGeminiModels.asStateFlow()

    private val _isLoadingGeminiModels = MutableStateFlow(false)
    val isLoadingGeminiModels: StateFlow<Boolean> = _isLoadingGeminiModels.asStateFlow()

    private val _geminiModelsError = MutableStateFlow<String?>(null)
    val geminiModelsError: StateFlow<String?> = _geminiModelsError.asStateFlow()

    private val _signalRadar = MutableStateFlow(SignalRadarSnapshot(market = _market.value))
    val signalRadar: StateFlow<SignalRadarSnapshot> = _signalRadar.asStateFlow()

    private val _radarNotificationsEnabled = MutableStateFlow(
        storage.getString(PREF_RADAR_NOTIFICATIONS_ENABLED, "false") == "true"
    )
    val radarNotificationsEnabled: StateFlow<Boolean> = _radarNotificationsEnabled.asStateFlow()

    private val _radarIncludeHotStocks = MutableStateFlow(
        storage.getString(PREF_RADAR_INCLUDE_HOT_STOCKS, "true") != "false"
    )
    val radarIncludeHotStocks: StateFlow<Boolean> = _radarIncludeHotStocks.asStateFlow()

    private val _homeRadarBannerMode = MutableStateFlow(
        run {
            val savedCode = storage.getString(PREF_HOME_RADAR_BANNER_MODE, "").toIntOrNull()
            when {
                savedCode != null -> HomeRadarBannerMode.fromCode(savedCode)
                storage.getString(PREF_HOME_RADAR_BANNER_VISIBLE, "true") == "false" -> HomeRadarBannerMode.HIDDEN
                else -> HomeRadarBannerMode.EXPANDED
            }
        }
    )
    val homeRadarBannerMode: StateFlow<HomeRadarBannerMode> = _homeRadarBannerMode.asStateFlow()

    private var txSeqCounter = 0L
    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var tradingRefreshJob: Job? = null
    private var detailRefreshChannel: Channel<CompletableDeferred<Unit>>? = null
    private var technicalJob: Job? = null
    private var fundamentalJob: Job? = null
    private var afterHoursJob: Job? = null
    private var sectorsJob: Job? = null
    private var newsJob: Job? = null
    private var analystJob: Job? = null
    private var articleJob: Job? = null
    private var aiDiagnosisJob: Job? = null
    private var taiexJob: Job? = null
    private var usIndicesJob: Job? = null
    private var visitJob: Job? = null
    private var visitHeartbeatJob: Job? = null
    private var quoteSchedulerJob: Job? = null
    private var portfolioHistoryJob: Job? = null
    private var radarJob: Job? = null
    private var radarAutoLoopJob: Job? = null
    private val schedulerWakeChannel = Channel<Unit>(Channel.CONFLATED)
    private val monotonicClockStart = TimeSource.Monotonic.markNow()
    private val newsArticleCache = mutableMapOf<String, NewsArticleContent>()
    private val aiDiagnosisCache = mutableMapOf<String, Pair<Long, AiDiagnosisResult>>()
    private val signalRadarCache = mutableMapOf<String, SignalRadarSnapshot>()
    private val portfolioDailyCloseCache = mutableMapOf<String, List<Pair<String, Double>>>()
    private val portfolioIntraday1dCache = mutableMapOf<String, Pair<Long, PortfolioIntradaySeries>>()
    private val portfolioIntraday5dCache = mutableMapOf<String, Pair<Long, PortfolioIntradaySeries>>()

    init {
        viewModelScope.launch {
            repository.refreshTwStocks()
        }
        refreshVisitStats()
        startVisitHeartbeat()
        syncTaiexPolling()
        syncUsIndicesPolling()
        refreshHomeMarketSectors(forceRefresh = false)
        restartQuoteScheduler()
        syncBackgroundRadarWorker(_radarNotificationsEnabled.value)
        startRadarAutoScanLoop()
    }

    private fun nowElapsedMs(): Long = monotonicClockStart.elapsedNow().inWholeMilliseconds

    fun refreshNow() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        manualRefreshPending.value = true
        wakeQuoteScheduler()
    }

    private fun wakeQuoteScheduler() {
        if (quoteSchedulerJob?.isActive != true) {
            startQuoteScheduler()
        } else {
            schedulerWakeChannel.trySend(Unit)
        }
    }

    private fun openHoldingSymbolsFor(marketCode: String): List<String> {
        val summary = calculatePortfolioSummary(
            market = marketCode,
            transactions = _tradeTransactions.value,
            quotes = emptyMap(),
            todayDate = todayPortfolioDate()
        )
        return summary.openPositions.map { it.symbol }
    }

    private fun getActivePollingSymbols(): List<String> {
        val watchlist = _symbols.value
        val openHoldings = openHoldingSymbolsFor(_market.value)
        if (openHoldings.isEmpty()) return watchlist
        return (watchlist + openHoldings).distinct()
    }

    private fun restartQuoteScheduler() {
        quoteSchedulerJob?.cancel()
        manualRefreshPending.value = false
        _isRefreshing.value = false
        _uiState.value = getActivePollingSymbols().associateWith { null }
        startQuoteScheduler()
    }

    private fun startQuoteScheduler() {
        quoteSchedulerJob?.cancel()
        quoteSchedulerJob = viewModelScope.launch {
            val lastFetchedAtMs = mutableMapOf<String, Long>()
            var lastAnyFetchStartedAtMs: Long? = null
            var lastAnyFetchFinishedAtMs: Long? = null

            while (true) {
                while (schedulerWakeChannel.tryReceive().isSuccess) {
                    // Drain stale wake signals before inspecting latest symbols/refresh snapshot
                }

                if (manualRefreshPending.value) {
                    manualRefreshPending.value = false
                    val refreshStartMs = nowElapsedMs()
                    try {
                        val currentMarket = _market.value
                        if (currentMarket == "TW" && _taiexDisplayMode.value != TaiexDisplayMode.HIDDEN) {
                            val enabled = _enabledTwIndices.value
                            enabled.forEachIndexed { idxPos, idx ->
                                if (idxPos > 0) delay(MANUAL_REFRESH_STAGGER_MS)
                                val quote = try {
                                    repository.fetchTwIndexQuote(idx)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Throwable) {
                                    null
                                }
                                if (quote != null) {
                                    _twIndexQuotes.update { prev -> prev + (idx to quote) }
                                }
                            }
                            syncTaiexPolling(restart = true, initialDelayMs = QUOTE_POLL_INTERVAL_MS)
                        } else if (currentMarket == "US" && _usIndexDisplayMode.value != TaiexDisplayMode.HIDDEN) {
                            val enabled = _enabledUsIndices.value
                            enabled.forEachIndexed { idxPos, idx ->
                                if (idxPos > 0) delay(MANUAL_REFRESH_STAGGER_MS)
                                val quote = try {
                                    repository.fetchUsIndexQuote(idx)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Throwable) {
                                    null
                                }
                                if (quote != null) {
                                    _usIndexQuotes.update { prev -> prev + (idx to quote) }
                                }
                            }
                            syncUsIndicesPolling(restart = true, initialDelayMs = QUOTE_POLL_INTERVAL_MS)
                        }
                        refreshHomeMarketSectors(forceRefresh = true)

                        val snapshotSymbols = getActivePollingSymbols()
                        snapshotSymbols.forEachIndexed { idxPos, sym ->
                            if (idxPos > 0) delay(MANUAL_REFRESH_STAGGER_MS)
                            if (sym !in getActivePollingSymbols()) return@forEachIndexed
                            val startedAt = nowElapsedMs()
                            lastAnyFetchStartedAtMs = startedAt
                            val existingValid = (_uiState.value[sym]?.currentPrice ?: -1.0) > 0.0
                            val quote = repository.fetchStockQuoteOnce(
                                symbol = sym,
                                historyDays = _historyDays.value,
                                forecastDays = _forecastDays.value,
                                strategy = _strategy.value,
                                hasExistingValidQuote = existingValid
                            )
                            val finishedAt = nowElapsedMs()
                            lastAnyFetchFinishedAtMs = finishedAt
                            if (sym in getActivePollingSymbols()) {
                                lastFetchedAtMs[sym] = startedAt
                                if (quote != null) {
                                    _uiState.update { currentMap ->
                                        if (sym in getActivePollingSymbols()) {
                                            currentMap + (sym to quote)
                                        } else {
                                            currentMap
                                        }
                                    }
                                    recomputePortfolioValueHistoryIfRelevant(sym)
                                }
                            }
                        }

                        val minIndicatorMs = 450L
                        val elapsed = nowElapsedMs() - refreshStartMs
                        if (elapsed < minIndicatorMs) {
                            delay(minIndicatorMs - elapsed)
                        }
                    } finally {
                        _isRefreshing.value = false
                    }
                    continue
                }

                val currentSymbols = getActivePollingSymbols()
                if (currentSymbols.isEmpty()) {
                    schedulerWakeChannel.receive()
                    continue
                }

                lastFetchedAtMs.keys.retainAll(currentSymbols.toSet())

                val nextSymbol = selectNextRoundRobinSymbol(currentSymbols, lastFetchedAtMs)
                if (nextSymbol == null) {
                    schedulerWakeChannel.receive()
                    continue
                }

                val waitMs = computeNextRoundRobinDelayMs(
                    targetSymbol = nextSymbol,
                    symbolCount = currentSymbols.size,
                    lastFetchedAtMs = lastFetchedAtMs,
                    lastAnyFetchStartedAtMs = lastAnyFetchStartedAtMs,
                    lastAnyFetchFinishedAtMs = lastAnyFetchFinishedAtMs,
                    nowMs = nowElapsedMs()
                )
                if (waitMs > 0L) {
                    val wokeEarly = withTimeoutOrNull(waitMs) {
                        schedulerWakeChannel.receive()
                        true
                    } ?: false
                    if (wokeEarly) continue
                }

                if (nextSymbol !in getActivePollingSymbols()) continue

                val startedAt = nowElapsedMs()
                lastAnyFetchStartedAtMs = startedAt
                val existingValid = (_uiState.value[nextSymbol]?.currentPrice ?: -1.0) > 0.0
                val quote = repository.fetchStockQuoteOnce(
                    symbol = nextSymbol,
                    historyDays = _historyDays.value,
                    forecastDays = _forecastDays.value,
                    strategy = _strategy.value,
                    hasExistingValidQuote = existingValid
                )

                val finishedAt = nowElapsedMs()
                lastAnyFetchFinishedAtMs = finishedAt
                if (nextSymbol in getActivePollingSymbols()) {
                    lastFetchedAtMs[nextSymbol] = startedAt
                    if (quote != null) {
                        _uiState.update { currentMap ->
                            if (nextSymbol in getActivePollingSymbols()) {
                                currentMap + (nextSymbol to quote)
                            } else {
                                currentMap
                            }
                        }
                        recomputePortfolioValueHistoryIfRelevant(nextSymbol)
                    }
                }
            }
        }
    }

    fun setTaiexDisplayMode(mode: TaiexDisplayMode) {
        if (_taiexDisplayMode.value != mode) {
            val wasHidden = _taiexDisplayMode.value == TaiexDisplayMode.HIDDEN
            _taiexDisplayMode.value = mode
            storage.putString("taiex_display_mode", mode.code.toString())
            syncTaiexPolling()
            if (mode == TaiexDisplayMode.HIDDEN) {
                if (_market.value == "TW") sectorsJob?.cancel()
            } else if (wasHidden && _market.value == "TW") {
                refreshHomeMarketSectors(forceRefresh = false)
            }
        }
    }

    fun toggleTwIndex(index: TwMarketIndex) {
        val current = _enabledTwIndices.value.toMutableSet()
        if (index in current) {
            if (current.size <= 1) return // Keep at least 1 index enabled; use 隱藏 to hide all
            current.remove(index)
        } else {
            current.add(index)
        }
        val ordered = TwMarketIndex.entries.filter { it in current }
        _enabledTwIndices.value = ordered
        storage.putString("tw_enabled_indices", ordered.joinToString(",") { it.yahooSymbol })

        if (_selectedTwCardIndex.value !in ordered && ordered.isNotEmpty()) {
            _selectedTwCardIndex.value = ordered.first()
            storage.putString("tw_selected_card_index", ordered.first().yahooSymbol)
        }
        syncTaiexPolling(restart = true)
    }

    fun selectTwCardIndex(index: TwMarketIndex) {
        if (_selectedTwCardIndex.value != index) {
            _selectedTwCardIndex.value = index
            storage.putString("tw_selected_card_index", index.yahooSymbol)
        }
        val pairedBoard = if (index == TwMarketIndex.TPEX) SectorBoard.TW_OTC else SectorBoard.TW_LISTED
        selectTwSectorBoard(pairedBoard)
    }

    fun selectTwSectorBoard(board: SectorBoard) {
        if (!board.isTwMarket) return
        if (_selectedTwSectorBoard.value != board) {
            _selectedTwSectorBoard.value = board
            storage.putString("tw_selected_sector_board", board.code)
        }
        val currentData = if (board == SectorBoard.TW_OTC) _twOtcSectors.value else _twListedSectors.value
        if (currentData == null || currentData.sectors.isEmpty()) {
            refreshHomeMarketSectors(forceRefresh = false)
        }
    }

    fun setHomeMarketOverviewExpanded(expanded: Boolean) {
        if (_homeMarketOverviewExpanded.value != expanded) {
            _homeMarketOverviewExpanded.value = expanded
            storage.putString("home_market_overview_expanded", expanded.toString())
            if (expanded) {
                refreshHomeMarketSectors(forceRefresh = false)
            }
        }
    }

    fun setHomeMarketOverviewDetailed(detailed: Boolean) {
        if (_homeMarketOverviewDetailed.value != detailed) {
            _homeMarketOverviewDetailed.value = detailed
            storage.putString("home_market_overview_detailed", detailed.toString())
        }
    }

    fun refreshHomeMarketSectors(
        forceRefresh: Boolean = false,
        ignoreHidden: Boolean = false,
        targetTwMarket: Boolean? = null
    ) {
        val isTw = targetTwMarket ?: (_market.value == "TW")
        if (!ignoreHidden) {
            if (isTw && _taiexDisplayMode.value == TaiexDisplayMode.HIDDEN) return
            if (!isTw && _usIndexDisplayMode.value == TaiexDisplayMode.HIDDEN) return
        }
        sectorsJob?.cancel()
        sectorsJob = viewModelScope.launch {
            if (isTw) {
                if (_twListedSectors.value == null) {
                    _twListedSectors.value = MarketSectorsData(
                        isTwMarket = true,
                        board = SectorBoard.TW_LISTED,
                        isLoading = true
                    )
                }
                if (_twOtcSectors.value == null) {
                    _twOtcSectors.value = MarketSectorsData(
                        isTwMarket = true,
                        board = SectorBoard.TW_OTC,
                        isLoading = true
                    )
                }
                val listedDeferred = async {
                    repository.fetchMarketSectors(SectorBoard.TW_LISTED, forceRefresh = forceRefresh)
                }
                val otcDeferred = async {
                    repository.fetchMarketSectors(SectorBoard.TW_OTC, forceRefresh = forceRefresh)
                }
                val listed = listedDeferred.await()
                val otc = otcDeferred.await()
                if (listed.sectors.isNotEmpty() || _twListedSectors.value?.sectors.isNullOrEmpty()) {
                    _twListedSectors.value = listed
                }
                if (otc.sectors.isNotEmpty() || _twOtcSectors.value?.sectors.isNullOrEmpty()) {
                    _twOtcSectors.value = otc
                }
            } else {
                if (_usSectors.value == null) {
                    _usSectors.value = MarketSectorsData(
                        isTwMarket = false,
                        board = SectorBoard.US_SECTORS,
                        isLoading = true
                    )
                }
                val us = repository.fetchMarketSectors(SectorBoard.US_SECTORS, forceRefresh = forceRefresh)
                if (us.sectors.isNotEmpty() || _usSectors.value?.sectors.isNullOrEmpty()) {
                    _usSectors.value = us
                }
            }
        }
    }

    fun setUsIndexDisplayMode(mode: TaiexDisplayMode) {
        if (_usIndexDisplayMode.value != mode) {
            val wasHidden = _usIndexDisplayMode.value == TaiexDisplayMode.HIDDEN
            _usIndexDisplayMode.value = mode
            storage.putString("us_index_display_mode", mode.code.toString())
            syncUsIndicesPolling()
            if (mode == TaiexDisplayMode.HIDDEN) {
                if (_market.value == "US") sectorsJob?.cancel()
            } else if (wasHidden && _market.value == "US") {
                refreshHomeMarketSectors(forceRefresh = false)
            }
        }
    }

    fun toggleUsIndex(index: UsMarketIndex) {
        val current = _enabledUsIndices.value.toMutableSet()
        if (index in current) {
            if (current.size <= 1) return // Keep at least 1 index enabled; use 隱藏 to hide all
            current.remove(index)
        } else {
            current.add(index)
        }
        val ordered = UsMarketIndex.entries.filter { it in current }
        _enabledUsIndices.value = ordered
        storage.putString("us_enabled_indices", ordered.joinToString(",") { it.symbol })

        if (_selectedUsCardIndex.value !in ordered && ordered.isNotEmpty()) {
            _selectedUsCardIndex.value = ordered.first()
            storage.putString("us_selected_card_index", ordered.first().symbol)
        }
        syncUsIndicesPolling(restart = true)
    }

    fun selectUsCardIndex(index: UsMarketIndex) {
        if (_selectedUsCardIndex.value != index) {
            _selectedUsCardIndex.value = index
            storage.putString("us_selected_card_index", index.symbol)
        }
    }

    fun setStockCardDetailed(detailed: Boolean) {
        if (_stockCardDetailed.value != detailed) {
            _stockCardDetailed.value = detailed
            storage.putString("stock_card_detailed", detailed.toString())
        }
    }

    private fun syncTaiexPolling(restart: Boolean = false, initialDelayMs: Long = 0L) {
        val enabled = _enabledTwIndices.value
        val shouldPoll = _market.value == "TW" &&
            _taiexDisplayMode.value != TaiexDisplayMode.HIDDEN &&
            enabled.isNotEmpty()
        if (shouldPoll) {
            if (restart || taiexJob?.isActive != true) {
                taiexJob?.cancel()
                taiexJob = viewModelScope.launch {
                    repository.getTwIndicesQuoteFlow(enabled, initialDelayMs = initialDelayMs).collect { quotes ->
                        _twIndexQuotes.update { prev -> prev + quotes }
                    }
                }
            }
        } else {
            taiexJob?.cancel()
            taiexJob = null
        }
    }

    private fun syncUsIndicesPolling(restart: Boolean = false, initialDelayMs: Long = 0L) {
        val enabled = _enabledUsIndices.value
        val shouldPoll = _market.value == "US" &&
            _usIndexDisplayMode.value != TaiexDisplayMode.HIDDEN &&
            enabled.isNotEmpty()
        if (shouldPoll) {
            if (restart || usIndicesJob?.isActive != true) {
                usIndicesJob?.cancel()
                usIndicesJob = viewModelScope.launch {
                    repository.getUsIndicesQuoteFlow(enabled, initialDelayMs = initialDelayMs).collect { quotes ->
                        _usIndexQuotes.update { prev -> prev + quotes }
                    }
                }
            }
        } else {
            usIndicesJob?.cancel()
            usIndicesJob = null
        }
    }

    fun setMarket(newMarket: String) {
        if (_market.value != newMarket) {
            // Save current active list
            if (_market.value == "TW") {
                twSymbolsList.clear()
                twSymbolsList.addAll(_symbols.value)
                saveStoredSymbols("tw_symbols", twSymbolsList)
            } else {
                usSymbolsList.clear()
                usSymbolsList.addAll(_symbols.value)
                saveStoredSymbols("us_symbols", usSymbolsList)
            }

            _market.value = newMarket
            storage.putString("market_mode", newMarket)

            closeStockDetail()

            val loaded = if (newMarket == "TW") twSymbolsList.toList() else usSymbolsList.toList()
            _symbols.value = loaded
            syncTaiexPolling()
            syncUsIndicesPolling()
            refreshHomeMarketSectors(forceRefresh = false)
            restartQuoteScheduler()
            recomputePortfolioValueHistoryFromCache(newMarket)
            val cachedRadar = signalRadarCache[newMarket]
            if (cachedRadar != null && (currentEpochSeconds() - cachedRadar.scannedAtEpochSec) <= 600L) {
                _signalRadar.value = cachedRadar
            } else {
                _signalRadar.value = SignalRadarSnapshot(market = newMarket)
                scanSignalRadar(forceRefresh = false)
            }
        }
    }

    fun updateSettings(newHistoryDays: Int, newForecastDays: Int, newStrategy: Int) {
        val h = newHistoryDays.coerceIn(10, 1000)
        val f = newForecastDays.coerceIn(1, 100)
        val s = newStrategy.coerceIn(0, 8)
        if (_historyDays.value != h || _forecastDays.value != f || _strategy.value != s) {
            _historyDays.value = h
            _forecastDays.value = f
            _strategy.value = s

            storage.putString("history_days", h.toString())
            storage.putString("forecast_days", f.toString())
            storage.putString("strategy_type", s.toString())

            restartQuoteScheduler()
        }
    }

    fun search(query: String) {
        if (query.isBlank()) {
            searchJob?.cancel()
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val isTw = _market.value == "TW"
            val trimmed = query.trim()

            // Show instant local results first (exact/prefix matches ranked first; supports Chinese names & fuzzy matching)
            val localResults = repository.searchLocalSymbols(trimmed, isTw)
            if (localResults.isNotEmpty()) {
                _searchResults.value = localResults
                _isSearching.value = false
            } else {
                _isSearching.value = true
            }

            delay(300)

            val existingSymbols = localResults.map { it.symbol.uppercase() }.toSet()
            val remoteQuery = when {
                isTw && trimmed.all { it.isDigit() } && trimmed.length >= 4 &&
                    !trimmed.uppercase().endsWith(".TW") && !trimmed.uppercase().endsWith(".TWO") -> "$trimmed.TW"
                !isTw && localResults.isNotEmpty() && trimmed.any { it.code > 127 } -> localResults.first().symbol
                else -> trimmed
            }

            val remoteResults = withTimeoutOrNull(5000) {
                repository.searchRemoteSymbols(remoteQuery, existingSymbols)
            } ?: emptyList()

            _searchResults.value = localResults + remoteResults
            _isSearching.value = false
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _searchResults.value = emptyList()
        _isSearching.value = false
    }

    suspend fun addFirstMatchingSymbol(query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false

        searchJob?.cancel()
        val isTw = _market.value == "TW"

        val localFirst = repository.searchLocalSymbols(trimmed, isTw).firstOrNull()
        if (localFirst != null) {
            addSymbol(localFirst.symbol)
            clearSearch()
            return true
        }

        val matchingExisting = _searchResults.value.firstOrNull { quote ->
            val bareSym = quote.symbol.uppercase().removeSuffix(".TW").removeSuffix(".TWO")
            val bareQuery = trimmed.uppercase().removeSuffix(".TW").removeSuffix(".TWO")
            bareSym == bareQuery ||
                quote.symbol.equals(trimmed, ignoreCase = true) ||
                bareSym.startsWith(bareQuery) ||
                quote.shortname?.contains(trimmed, ignoreCase = true) == true
        }
        if (matchingExisting != null) {
            addSymbol(matchingExisting.symbol)
            clearSearch()
            return true
        }

        val remoteQuery = if (isTw && trimmed.all { it.isDigit() } && !trimmed.uppercase().endsWith(".TW") && !trimmed.uppercase().endsWith(".TWO")) {
            "$trimmed.TW"
        } else {
            trimmed
        }

        _isSearching.value = true
        val remoteFirst = withTimeoutOrNull(5000) {
            repository.searchRemoteSymbols(remoteQuery, emptySet())
        }?.firstOrNull()
        _isSearching.value = false

        if (remoteFirst != null) {
            addSymbol(remoteFirst.symbol)
            clearSearch()
            return true
        }

        _searchResults.value = emptyList()
        return false
    }

    fun addSymbol(symbol: String) {
        var upperSymbol = symbol.uppercase().trim()
        if (_market.value == "TW" && !upperSymbol.endsWith(".TW") && !upperSymbol.endsWith(".TWO")) {
            if (upperSymbol.all { it.isDigit() }) {
                upperSymbol = "$upperSymbol.TW"
            }
        }

        if (upperSymbol.isNotEmpty() && !_symbols.value.contains(upperSymbol)) {
            // Add new symbol to the TOP (index 0) of the list
            val newList = listOf(upperSymbol) + _symbols.value
            _symbols.value = newList

            if (_market.value == "TW") {
                twSymbolsList.add(0, upperSymbol)
                saveStoredSymbols("tw_symbols", twSymbolsList)
            } else {
                usSymbolsList.add(0, upperSymbol)
                saveStoredSymbols("us_symbols", usSymbolsList)
            }

            _uiState.update { it + (upperSymbol to null) }
            wakeQuoteScheduler()
            clearSearch()
        }
    }

    fun removeSymbol(symbol: String) {
        val upperSymbol = symbol.uppercase().trim()
        if (_symbols.value.contains(upperSymbol)) {
            val newList = _symbols.value - upperSymbol
            _symbols.value = newList

            if (_market.value == "TW") {
                twSymbolsList.remove(upperSymbol)
                saveStoredSymbols("tw_symbols", twSymbolsList)
            } else {
                usSymbolsList.remove(upperSymbol)
                saveStoredSymbols("us_symbols", usSymbolsList)
            }

            _uiState.update { it - upperSymbol }
            wakeQuoteScheduler()
        }
    }

    fun updateSymbols(newList: List<String>) {
        _symbols.value = newList
        if (_market.value == "TW") {
            twSymbolsList.clear()
            twSymbolsList.addAll(newList)
            saveStoredSymbols("tw_symbols", twSymbolsList)
        } else {
            usSymbolsList.clear()
            usSymbolsList.addAll(newList)
            saveStoredSymbols("us_symbols", usSymbolsList)
        }
        wakeQuoteScheduler()
    }

    fun setPortfolioCardMode(mode: TaiexDisplayMode) {
        if (_portfolioCardMode.value != mode) {
            _portfolioCardMode.value = mode
            storage.putString("portfolio_card_mode", mode.code.toString())
        }
    }

    fun setPortfolioCostMethod(method: PortfolioCostMethod) {
        if (_portfolioCostMethod.value != method) {
            _portfolioCostMethod.value = method
            storage.putString("portfolio_cost_method", method.name)
            recomputePortfolioValueHistoryFromCache()
        }
    }

    fun setPortfolioChartRange(range: PortfolioChartRange) {
        if (_portfolioChartRange.value != range) {
            _portfolioChartRange.value = range
            storage.putString("portfolio_chart_range", range.code)
        }
        loadPortfolioValueHistory(forceRefresh = false)
    }

    private fun portfolioSymbolsForMarket(marketCode: String): List<String> {
        return _tradeTransactions.value
            .filter { it.market.equals(marketCode, ignoreCase = true) }
            .map { normalizePortfolioSymbol(it.symbol, marketCode) }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    private fun computePortfolioPointsForRange(
        targetMarket: String,
        range: PortfolioChartRange
    ): List<PortfolioValuePoint> {
        val txs = _tradeTransactions.value
        val quotes = _uiState.value
        val today = todayPortfolioDate()
        val costMethod = _portfolioCostMethod.value
        return when (range) {
            PortfolioChartRange.ONE_DAY -> {
                val map = portfolioIntraday1dCache.mapValues { it.value.second }
                computePortfolioIntradayValueHistory(
                    market = targetMarket,
                    transactions = txs,
                    intradayBySymbol = map,
                    quotes = quotes,
                    todayDate = today,
                    costMethod = costMethod,
                    isOneDay = true
                )
            }

            PortfolioChartRange.FIVE_DAYS -> {
                val map = portfolioIntraday5dCache.mapValues { it.value.second }
                computePortfolioIntradayValueHistory(
                    market = targetMarket,
                    transactions = txs,
                    intradayBySymbol = map,
                    quotes = quotes,
                    todayDate = today,
                    costMethod = costMethod,
                    isOneDay = false
                )
            }

            else -> {
                val allDaily = computePortfolioValueHistory(
                    market = targetMarket,
                    transactions = txs,
                    priceHistoryBySymbol = portfolioDailyCloseCache,
                    quotes = quotes,
                    todayDate = today,
                    costMethod = costMethod
                )
                filterPortfolioValuePointsByRange(allDaily, range)
            }
        }
    }

    private fun recomputePortfolioValueHistoryIfRelevant(symbol: String) {
        val currentMarket = _market.value
        val norm = normalizePortfolioSymbol(symbol, currentMarket)
        if (_portfolioValueHistory.value.points.isEmpty()) return
        if (norm in portfolioSymbolsForMarket(currentMarket)) {
            recomputePortfolioValueHistoryFromCache(currentMarket)
        }
    }

    private fun recomputePortfolioValueHistoryFromCache(targetMarket: String = _market.value) {
        val range = _portfolioChartRange.value
        val symbols = portfolioSymbolsForMarket(targetMarket)
        if (symbols.isEmpty()) {
            _portfolioValueHistory.value = PortfolioValueHistoryState(
                market = targetMarket,
                selectedRange = range
            )
            return
        }
        val points = computePortfolioPointsForRange(targetMarket, range)
        val prev = _portfolioValueHistory.value
        val sameContext = prev.market == targetMarket && prev.selectedRange == range
        _portfolioValueHistory.value = PortfolioValueHistoryState(
            market = targetMarket,
            selectedRange = range,
            points = points,
            isLoading = if (sameContext) prev.isLoading else false,
            errorMessage = if (sameContext) prev.errorMessage else null
        )
    }

    fun loadPortfolioValueHistory(forceRefresh: Boolean = false) {
        val targetMarket = _market.value
        val range = _portfolioChartRange.value
        val symbols = portfolioSymbolsForMarket(targetMarket)
        if (symbols.isEmpty()) {
            portfolioHistoryJob?.cancel()
            _portfolioValueHistory.value = PortfolioValueHistoryState(
                market = targetMarket,
                selectedRange = range
            )
            return
        }

        val nowSec = currentEpochSeconds()
        val missingSymbols = when {
            range == PortfolioChartRange.ONE_DAY -> {
                if (forceRefresh) symbols
                else symbols.filter { sym ->
                    val cached = portfolioIntraday1dCache[sym]
                    cached == null || cached.second.bars.isEmpty() || (nowSec - cached.first) > 60L
                }
            }

            range == PortfolioChartRange.FIVE_DAYS -> {
                if (forceRefresh) symbols
                else symbols.filter { sym ->
                    val cached = portfolioIntraday5dCache[sym]
                    cached == null || cached.second.bars.isEmpty() || (nowSec - cached.first) > 300L
                }
            }

            else -> {
                if (forceRefresh) symbols
                else symbols.filter { portfolioDailyCloseCache[it].isNullOrEmpty() }
            }
        }

        // Only pre-populate immediately when we already have relevant cached data for this range
        val hasCachedForRange = when (range) {
            PortfolioChartRange.ONE_DAY -> symbols.any { !portfolioIntraday1dCache[it]?.second?.bars.isNullOrEmpty() }
            PortfolioChartRange.FIVE_DAYS -> symbols.any { !portfolioIntraday5dCache[it]?.second?.bars.isNullOrEmpty() }
            else -> symbols.any { !portfolioDailyCloseCache[it].isNullOrEmpty() }
        }
        if (hasCachedForRange) {
            recomputePortfolioValueHistoryFromCache(targetMarket)
        } else {
            _portfolioValueHistory.value = PortfolioValueHistoryState(
                market = targetMarket,
                selectedRange = range,
                points = emptyList(),
                isLoading = missingSymbols.isNotEmpty()
            )
        }

        if (missingSymbols.isEmpty()) {
            _portfolioValueHistory.update { cur ->
                if (cur.market == targetMarket && cur.selectedRange == range) {
                    cur.copy(isLoading = false, errorMessage = null)
                } else cur
            }
            return
        }

        portfolioHistoryJob?.cancel()
        val isTw = targetMarket == "TW"
        _portfolioValueHistory.update { cur ->
            if (cur.market == targetMarket && cur.selectedRange == range) {
                cur.copy(isLoading = true, errorMessage = null)
            } else {
                PortfolioValueHistoryState(
                    market = targetMarket,
                    selectedRange = range,
                    isLoading = true
                )
            }
        }
        portfolioHistoryJob = viewModelScope.launch {
            var anyFetchError = false
            val fetchedAt = currentEpochSeconds()
            if (range.isIntraday) {
                val isFiveDay = range == PortfolioChartRange.FIVE_DAYS
                val fetched = missingSymbols.map { sym ->
                    async {
                        val series = try {
                            repository.fetchPortfolioIntradaySeries(sym, isTw, isFiveDay = isFiveDay)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            anyFetchError = true
                            PortfolioIntradaySeries()
                        }
                        sym to series
                    }
                }.awaitAll()

                val targetCache = if (isFiveDay) portfolioIntraday5dCache else portfolioIntraday1dCache
                fetched.forEach { (sym, series) ->
                    if (series.bars.isNotEmpty()) {
                        targetCache[sym] = fetchedAt to series
                    } else {
                        anyFetchError = true
                    }
                }
            } else {
                val fetched = missingSymbols.map { sym ->
                    async {
                        val td = try {
                            repository.fetchTechnicalData(sym, isTw)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            anyFetchError = true
                            null
                        }
                        sym to td?.points?.map { it.date to it.close }.orEmpty()
                    }
                }.awaitAll()

                fetched.forEach { (sym, series) ->
                    if (series.isNotEmpty()) {
                        portfolioDailyCloseCache[sym] = series
                    } else {
                        anyFetchError = true
                    }
                }
            }

            if (_market.value == targetMarket && _portfolioChartRange.value == range) {
                val points = computePortfolioPointsForRange(targetMarket, range)
                val hasAnySeries = when (range) {
                    PortfolioChartRange.ONE_DAY -> symbols.any { !portfolioIntraday1dCache[it]?.second?.bars.isNullOrEmpty() }
                    PortfolioChartRange.FIVE_DAYS -> symbols.any { !portfolioIntraday5dCache[it]?.second?.bars.isNullOrEmpty() }
                    else -> symbols.any { !portfolioDailyCloseCache[it].isNullOrEmpty() }
                }
                _portfolioValueHistory.value = PortfolioValueHistoryState(
                    market = targetMarket,
                    selectedRange = range,
                    points = points,
                    isLoading = false,
                    errorMessage = if (!hasAnySeries && anyFetchError) {
                        if (range.isIntraday) "目前無法載入分時走勢資料" else "目前無法載入歷史股價，僅顯示交易成本估值"
                    } else null
                )
            }
        }
    }

    private fun saveTradeTransactions(list: List<TradeTransaction>) {
        _tradeTransactions.value = list
        storage.putString("portfolio_transactions_v1", serializeTradeTransactions(list))
        recomputePortfolioValueHistoryFromCache()
    }

    private fun ensureSymbolTrackedForMarket(symbol: String, marketCode: String) {
        if (symbol.isBlank()) return
        if (marketCode == "TW") {
            if (!twSymbolsList.contains(symbol)) {
                twSymbolsList.add(0, symbol)
                saveStoredSymbols("tw_symbols", twSymbolsList)
            }
        } else {
            if (!usSymbolsList.contains(symbol)) {
                usSymbolsList.add(0, symbol)
                saveStoredSymbols("us_symbols", usSymbolsList)
            }
        }
        if (_market.value == marketCode) {
            if (!_symbols.value.contains(symbol)) {
                _symbols.value = listOf(symbol) + _symbols.value
            }
            if (!_uiState.value.containsKey(symbol)) {
                _uiState.update { it + (symbol to null) }
            }
            wakeQuoteScheduler()
        }
    }

    fun addTradeTransaction(
        market: String,
        symbol: String,
        type: TradeType,
        date: String,
        price: Double,
        shares: Double,
        fee: Double = 0.0,
        note: String = ""
    ): Boolean {
        val normMarket = if (market.equals("TW", ignoreCase = true)) "TW" else "US"
        val normSymbol = normalizePortfolioSymbol(symbol, normMarket)
        if (normSymbol.isBlank() || !isValidTradeDate(date) || price <= 0.0 || shares <= 0.0) {
            return false
        }
        val nowSec = currentEpochSeconds()
        val tx = TradeTransaction(
            id = "tx_${nowSec}_${++txSeqCounter}",
            market = normMarket,
            symbol = normSymbol,
            type = type,
            date = date.trim(),
            price = price,
            shares = shares,
            fee = fee.coerceAtLeast(0.0),
            note = note.trim(),
            createdAtEpochSec = nowSec
        )
        saveTradeTransactions(_tradeTransactions.value + tx)
        ensureSymbolTrackedForMarket(normSymbol, normMarket)
        return true
    }

    fun updateTradeTransaction(updated: TradeTransaction): Boolean {
        val normMarket = if (updated.market.equals("TW", ignoreCase = true)) "TW" else "US"
        val normSymbol = normalizePortfolioSymbol(updated.symbol, normMarket)
        if (normSymbol.isBlank() || !isValidTradeDate(updated.date) || updated.price <= 0.0 || updated.shares <= 0.0) {
            return false
        }
        val cleanTx = updated.copy(
            market = normMarket,
            symbol = normSymbol,
            date = updated.date.trim(),
            fee = updated.fee.coerceAtLeast(0.0),
            note = updated.note.trim()
        )
        val newList = _tradeTransactions.value.map { if (it.id == cleanTx.id) cleanTx else it }
        saveTradeTransactions(newList)
        ensureSymbolTrackedForMarket(normSymbol, normMarket)
        return true
    }

    fun deleteTradeTransaction(id: String) {
        val newList = _tradeTransactions.value.filterNot { it.id == id }
        if (newList.size != _tradeTransactions.value.size) {
            saveTradeTransactions(newList)
            wakeQuoteScheduler()
        }
    }

    fun selectDetailTab(tab: DetailTab) {
        _selectedDetailTab.value = tab
    }

    fun selectAnalysisTab(tab: TradingAnalysisTab?) {
        if (tab == null) {
            _analysisOpenedDirectly.value = false
        } else if (_selectedAnalysisTab.value == null) {
            // Entered from StockDetailScreen (交易面 / 技術面 / 基本面 / 新聞面)
            _analysisOpenedDirectly.value = false
        }
        _selectedAnalysisTab.value = tab
    }

    fun closeAnalysisScreen() {
        if (_analysisOpenedDirectly.value) {
            closeStockDetail()
        } else {
            _selectedAnalysisTab.value = null
        }
    }

    fun openStockDetail(symbol: String, initialAnalysisTab: TradingAnalysisTab? = null) {
        val target = symbol.uppercase().trim()
        if (target.isEmpty()) return
        val isIndex = isMarketIndexSymbol(target)
        val isTw = if (isIndex) {
            isTwMarketIndexSymbol(target)
        } else {
            _market.value == "TW" || target.endsWith(".TW") || target.endsWith(".TWO")
        }
        _selectedSymbol.value = target
        _selectedDetailTab.value = DetailTab.TRADING
        _analysisOpenedDirectly.value = initialAnalysisTab != null
        _selectedAnalysisTab.value = if (isIndex && initialAnalysisTab == TradingAnalysisTab.DAY_TRADE) {
            TradingAnalysisTab.TRADE_SIGNAL
        } else {
            initialAnalysisTab
        }
        _selectedStockDetail.value = StockDetail(symbol = target, isTwMarket = isTw, isLoading = true)
        _selectedTechnicalData.value = TechnicalData(symbol = target, isTwMarket = isTw, isLoading = true)
        _selectedFundamentalData.value = FundamentalData(symbol = target, isTwMarket = isTw, isLoading = !isIndex)
        _selectedAfterHoursData.value = if (isTw && !isIndex) AfterHoursData(symbol = target, isLoading = true) else null
        _selectedNewsData.value = StockNewsData(symbol = target, isLoading = true)
        _selectedAnalystData.value = AnalystInsightsData(symbol = target, isLoading = !isIndex)
        _activeNewsArticle.value = null
        val nowSec = currentEpochSeconds()
        val recentCachedAi = aiDiagnosisCache.entries
            .filter { (k, v) -> k.startsWith("$target|") && (nowSec - v.first) <= 900L && v.second.hasContent }
            .maxByOrNull { it.value.first }
            ?.value?.second
        _aiDiagnosisResult.value = recentCachedAi

        detailJob?.cancel()
        tradingRefreshJob?.cancel()
        detailRefreshChannel?.close()
        detailRefreshChannel = Channel(Channel.CONFLATED)
        _isTradingRefreshing.value = false
        technicalJob?.cancel()
        fundamentalJob?.cancel()
        afterHoursJob?.cancel()
        newsJob?.cancel()
        analystJob?.cancel()
        articleJob?.cancel()
        aiDiagnosisJob?.cancel()

        if (isIndex) {
            TwMarketIndex.fromSymbol(target)?.let { twIdx ->
                selectTwSectorBoard(
                    if (twIdx == TwMarketIndex.TPEX) SectorBoard.TW_OTC else SectorBoard.TW_LISTED
                )
                if (_twIndexQuotes.value[twIdx] == null) {
                    viewModelScope.launch {
                        repository.fetchTwIndexQuote(twIdx)?.let { q ->
                            _twIndexQuotes.update { prev -> prev + (twIdx to q) }
                        }
                    }
                }
                if (_twListedSectors.value?.sectors.isNullOrEmpty() || _twOtcSectors.value?.sectors.isNullOrEmpty()) {
                    refreshHomeMarketSectors(forceRefresh = false, ignoreHidden = true, targetTwMarket = true)
                }
            }
            UsMarketIndex.fromSymbol(target)?.let { usIdx ->
                if (_usIndexQuotes.value[usIdx] == null) {
                    viewModelScope.launch {
                        repository.fetchUsIndexQuote(usIdx)?.let { q ->
                            _usIndexQuotes.update { prev -> prev + (usIdx to q) }
                        }
                    }
                }
                if (_usSectors.value?.sectors.isNullOrEmpty()) {
                    refreshHomeMarketSectors(forceRefresh = false, ignoreHidden = true, targetTwMarket = false)
                }
            }
        }

        val refreshChannel = detailRefreshChannel
        detailJob = viewModelScope.launch {
            repository.getStockDetailFlow(
                symbol = target,
                isTwMarket = isTw,
                manualRefreshSignals = refreshChannel
            ).collect { detail ->
                _selectedStockDetail.value = detail
                if (!isIndex && detail.latestPrice != null && detail.latestPrice > 0.0) {
                    _uiState.update { currentMap ->
                        val existing = currentMap[target] ?: return@update currentMap
                        val detailSec = parseHHmmssToSeconds(detail.latestPriceTime)
                        val quoteSec = parseHHmmssToSeconds(existing.lastUpdated)
                        val isFresherOrSame = when {
                            detailSec != null && quoteSec != null -> detailSec >= quoteSec
                            detailSec != null -> true
                            else -> false
                        }
                        if (!isFresherOrSame) return@update currentMap
                        val prevClose = detail.referencePrice?.takeIf { it > 0.0 }
                            ?: existing.previousClose.toDouble().takeIf { it > 0.0 }
                            ?: (existing.currentPrice - existing.change).takeIf { it > 0.0 }
                            ?: detail.latestPrice
                        val rawChange = detail.latestPrice - prevClose
                        val newChange = round(rawChange * 100.0) / 100.0
                        val newPct = if (prevClose > 0.0) round(((rawChange / prevClose) * 100.0) * 100.0) / 100.0 else 0.0
                        val newHigh = listOfNotNull(existing.dayHigh, detail.dayHigh, detail.latestPrice).maxOrNull()
                        val newLow = listOfNotNull(existing.dayLow, detail.dayLow, detail.latestPrice).minOrNull()
                        val updatedQuote = existing.copy(
                            currentPrice = detail.latestPrice,
                            change = newChange,
                            percentChange = newPct,
                            dayHigh = newHigh,
                            dayLow = newLow,
                            lastUpdated = detail.latestPriceTime?.takeIf { it.isNotBlank() } ?: existing.lastUpdated
                        )
                        currentMap + (target to updatedQuote)
                    }
                }
            }
        }
        technicalJob = viewModelScope.launch {
            _selectedTechnicalData.value = repository.fetchTechnicalData(target, isTw)
        }
        fundamentalJob = if (!isIndex) {
            viewModelScope.launch {
                _selectedFundamentalData.value = repository.fetchFundamentalData(target, isTw)
            }
        } else null
        afterHoursJob = if (isTw && !isIndex) {
            viewModelScope.launch {
                _selectedAfterHoursData.value = repository.fetchAfterHoursData(target)
            }
        } else null
        newsJob = viewModelScope.launch {
            _selectedNewsData.value = repository.fetchStockNews(target, isTw)
        }
        analystJob = if (!isIndex) {
            viewModelScope.launch {
                _selectedAnalystData.value = repository.fetchAnalystInsights(target)
            }
        } else null
    }

    fun refreshTradingDetail() {
        val target = _selectedSymbol.value ?: return
        if (_isTradingRefreshing.value) return
        val isIndex = isMarketIndexSymbol(target)
        val isTw = if (isIndex) {
            isTwMarketIndexSymbol(target)
        } else {
            _market.value == "TW" || target.endsWith(".TW") || target.endsWith(".TWO")
        }
        _isTradingRefreshing.value = true
        tradingRefreshJob?.cancel()
        tradingRefreshJob = viewModelScope.launch {
            val startMs = nowElapsedMs()
            try {
                // 1. Trigger immediate poll on the active detail flow (preserves live ticks & overnight tracking)
                val ack = CompletableDeferred<Unit>()
                val channel = detailRefreshChannel
                if (channel != null && detailJob?.isActive == true) {
                    channel.trySend(ack)
                    withTimeoutOrNull(15_000L) { ack.await() }
                }

                // 2. Refresh StockQuote / Market Index Quote for the PriceSummaryCard header
                delay(MANUAL_REFRESH_STAGGER_MS)
                if (_selectedSymbol.value == target) {
                    if (isIndex) {
                        TwMarketIndex.fromSymbol(target)?.let { twIdx ->
                            repository.fetchTwIndexQuote(twIdx)?.let { q ->
                                _twIndexQuotes.update { prev -> prev + (twIdx to q) }
                            }
                        }
                        UsMarketIndex.fromSymbol(target)?.let { usIdx ->
                            repository.fetchUsIndexQuote(usIdx)?.let { q ->
                                _usIndexQuotes.update { prev -> prev + (usIdx to q) }
                            }
                        }
                        refreshHomeMarketSectors(forceRefresh = true, ignoreHidden = true, targetTwMarket = isTw)
                    } else {
                        val existingValid = (_uiState.value[target]?.currentPrice ?: -1.0) > 0.0
                        val quote = repository.fetchStockQuoteOnce(
                            symbol = target,
                            historyDays = _historyDays.value,
                            forecastDays = _forecastDays.value,
                            strategy = _strategy.value,
                            hasExistingValidQuote = existingValid
                        )
                        if (quote != null && target in _symbols.value) {
                            _uiState.update { currentMap ->
                                if (target in _symbols.value) currentMap + (target to quote) else currentMap
                            }
                        }
                    }
                }

                // 3. Refresh TW After-Hours info without clearing existing UI (stocks only)
                if (isTw && !isIndex && _selectedSymbol.value == target) {
                    delay(MANUAL_REFRESH_STAGGER_MS)
                    val afterHours = repository.fetchAfterHoursData(target)
                    if (afterHours.errorMessage == null || _selectedAfterHoursData.value == null) {
                        _selectedAfterHoursData.value = afterHours
                    }
                }

                val minIndicatorMs = 450L
                val elapsed = nowElapsedMs() - startMs
                if (elapsed < minIndicatorMs) {
                    delay(minIndicatorMs - elapsed)
                }
            } finally {
                _isTradingRefreshing.value = false
            }
        }
    }

    fun refreshStockNews() {
        val target = _selectedSymbol.value ?: return
        val isIndex = isMarketIndexSymbol(target)
        val isTw = if (isIndex) {
            isTwMarketIndexSymbol(target)
        } else {
            _market.value == "TW" || target.endsWith(".TW") || target.endsWith(".TWO")
        }
        newsJob?.cancel()
        analystJob?.cancel()
        _selectedNewsData.value = StockNewsData(symbol = target, isLoading = true)
        _selectedAnalystData.value = AnalystInsightsData(symbol = target, isLoading = !isIndex)
        newsJob = viewModelScope.launch {
            _selectedNewsData.value = repository.fetchStockNews(target, isTw)
        }
        analystJob = if (!isIndex) {
            viewModelScope.launch {
                _selectedAnalystData.value = repository.fetchAnalystInsights(target)
            }
        } else null
    }

    fun openNewsArticle(item: StockNewsItem) {
        articleJob?.cancel()
        val cached = newsArticleCache[item.link]
        if (cached != null) {
            _activeNewsArticle.value = cached
            return
        }
        _activeNewsArticle.value = NewsArticleContent(
            url = item.link,
            title = item.title,
            source = item.source,
            publishedAt = item.publishedAt,
            paragraphs = emptyList(),
            isLoading = true
        )
        articleJob = viewModelScope.launch {
            val loaded = repository.fetchNewsArticleContent(item)
            if (loaded.paragraphs.isNotEmpty() && loaded.errorMessage == null) {
                newsArticleCache[item.link] = loaded
            }
            _activeNewsArticle.value = loaded
        }
    }

    fun closeNewsArticle() {
        articleJob?.cancel()
        articleJob = null
        _activeNewsArticle.value = null
    }

    fun closeStockDetail() {
        detailJob?.cancel()
        tradingRefreshJob?.cancel()
        detailRefreshChannel?.close()
        technicalJob?.cancel()
        fundamentalJob?.cancel()
        afterHoursJob?.cancel()
        newsJob?.cancel()
        analystJob?.cancel()
        articleJob?.cancel()
        aiDiagnosisJob?.cancel()
        detailJob = null
        tradingRefreshJob = null
        detailRefreshChannel = null
        technicalJob = null
        fundamentalJob = null
        afterHoursJob = null
        newsJob = null
        analystJob = null
        articleJob = null
        aiDiagnosisJob = null
        _isTradingRefreshing.value = false
        _selectedSymbol.value = null
        _selectedAnalysisTab.value = null
        _analysisOpenedDirectly.value = false
        _selectedStockDetail.value = null
        _selectedTechnicalData.value = null
        _selectedFundamentalData.value = null
        _selectedAfterHoursData.value = null
        _selectedNewsData.value = null
        _selectedAnalystData.value = null
        _activeNewsArticle.value = null
        _aiDiagnosisResult.value = null
    }

    fun updateGeminiSettings(
        apiKey: String,
        modelId: String,
        newsCount: Int = _aiDiagnosisNewsCount.value
    ) {
        val cleanKey = apiKey.trim()
        val cleanModel = normalizeGeminiModelId(modelId)
        val cleanNewsCount = sanitizeAiDiagnosisNewsCount(newsCount)
        _geminiApiKey.value = cleanKey
        _geminiModel.value = cleanModel
        _aiDiagnosisNewsCount.value = cleanNewsCount
        storage.putString("gemini_api_key", cleanKey)
        storage.putString("gemini_model", cleanModel)
        storage.putString("gemini_news_count", cleanNewsCount.toString())
        // Clear any stale "needsApiKeyConfig" error banner immediately when user saves a key
        val current = _aiDiagnosisResult.value
        if (current != null && current.needsApiKeyConfig && cleanKey.isNotEmpty()) {
            _aiDiagnosisResult.value = null
        }
    }

    fun setAiDiagnosisNewsCount(newsCount: Int) {
        val cleanNewsCount = sanitizeAiDiagnosisNewsCount(newsCount)
        if (_aiDiagnosisNewsCount.value != cleanNewsCount) {
            _aiDiagnosisNewsCount.value = cleanNewsCount
            storage.putString("gemini_news_count", cleanNewsCount.toString())
        }
    }

    fun discoverGeminiModels(apiKeyInput: String) {
        val key = apiKeyInput.trim().ifEmpty { _geminiApiKey.value }
        _isLoadingGeminiModels.value = true
        _geminiModelsError.value = null
        viewModelScope.launch {
            val (models, err) = repository.fetchAvailableGeminiModels(key)
            _availableGeminiModels.value = models
            _geminiModelsError.value = err
            _isLoadingGeminiModels.value = false
        }
    }

    fun requestAiDiagnosis(
        symbol: String,
        displayName: String,
        isTwMarket: Boolean,
        signalReport: TradeSignalReport?,
        holdingPosition: StockPositionSummary?,
        forceRefresh: Boolean = false
    ) {
        val target = symbol.uppercase().trim()
        if (target.isEmpty()) return
        val modelId = normalizeGeminiModelId(_geminiModel.value)
        val apiKey = _geminiApiKey.value
        val newsLimit = sanitizeAiDiagnosisNewsCount(_aiDiagnosisNewsCount.value)
        val horizonKey = signalReport?.horizon?.code ?: "NONE"
        val riskProfile = PositionRiskProfile.fromCode(
            storage.getString("trading_position_risk_profile", PositionRiskProfile.BALANCED.code)
        )
        val holdingKey = if (holdingPosition != null && holdingPosition.isOpen) {
            "${holdingPosition.holdingShares.toLong()}_${holdingPosition.averageCost.toLong()}"
        } else "FLAT"
        val cacheKey = "$target|$horizonKey|${riskProfile.code}|$modelId|${apiKey.isNotBlank()}|$holdingKey|n$newsLimit"
        val nowSec = currentEpochSeconds()

        if (!forceRefresh) {
            val cached = aiDiagnosisCache[cacheKey]
            if (cached != null && (nowSec - cached.first) <= 900L && cached.second.hasContent) {
                _aiDiagnosisResult.value = cached.second
                return
            }
        }

        aiDiagnosisJob?.cancel()
        _aiDiagnosisResult.value = AiDiagnosisResult(
            symbol = target,
            modelUsed = modelId,
            statusMessage = if (modelId == GeminiModelOption.AUTO.modelId) {
                "正在偵測可用 Gemini 模型…"
            } else {
                "正在使用 $modelId 分析中…"
            },
            isLoading = true
        )
        aiDiagnosisJob = viewModelScope.launch {
            val result = repository.fetchAiDiagnosis(
                symbol = target,
                displayName = displayName,
                isTwMarket = isTwMarket,
                quote = resolveQuoteForSymbol(target),
                signalReport = signalReport,
                technicalData = _selectedTechnicalData.value,
                fundamentalData = _selectedFundamentalData.value,
                afterHoursData = _selectedAfterHoursData.value,
                analystData = _selectedAnalystData.value,
                newsData = _selectedNewsData.value,
                holdingPosition = holdingPosition,
                userApiKey = apiKey,
                modelId = modelId,
                maxNewsCount = newsLimit,
                positionRiskProfile = riskProfile,
                onProgress = { activeModel, statusMsg ->
                    if (_selectedSymbol.value == target) {
                        _aiDiagnosisResult.update { current ->
                            if (current != null && current.isLoading && current.symbol == target) {
                                current.copy(
                                    modelUsed = activeModel,
                                    statusMessage = statusMsg
                                )
                            } else current
                        }
                    }
                }
            )
            if (_selectedSymbol.value == target) {
                if (result.errorMessage == null && result.hasContent) {
                    aiDiagnosisCache[cacheKey] = currentEpochSeconds() to result
                }
                _aiDiagnosisResult.value = result
            }
        }
    }

    private fun getOrCreateVisitClientId(): String {
        val existing = storage.getString("visit_client_id", "").trim()
        if (existing.isNotEmpty()) return existing
        val generated = "${visitPlatformKey()}_${currentEpochSeconds()}_${kotlin.random.Random.nextInt(100000, 999999)}"
        storage.putString("visit_client_id", generated)
        return generated
    }

    private fun startVisitHeartbeat() {
        visitHeartbeatJob?.cancel()
        if (!shouldRecordVisit()) return
        visitHeartbeatJob = viewModelScope.launch {
            while (true) {
                delay(120_000L)
                refreshVisitStats(silent = true)
            }
        }
    }

    fun refreshVisitStats(silent: Boolean = false) {
        visitJob?.cancel()
        visitJob = viewModelScope.launch {
            val today = repository.getTodayTaipeiDate()
            val platform = visitPlatformKey()
            val canRecord = shouldRecordVisit()
            val lastVisitedDate = storage.getString("last_visit_date", "")
            val action = when {
                !canRecord -> "get"
                lastVisitedDate != today -> "hit"
                else -> "ping"
            }
            val clientId = if (canRecord) getOrCreateVisitClientId() else ""

            if (!silent) {
                _visitStats.update { it.copy(isLoading = true, errorMessage = null) }
            }
            val result = repository.fetchVisitStats(
                action = action,
                platform = platform,
                clientId = clientId
            )
            if (result.errorMessage == null && action == "hit") {
                storage.putString("last_visit_date", result.date.ifBlank { today })
            }
            if (!silent || result.errorMessage == null || _visitStats.value.totalCount == 0L) {
                _visitStats.value = result
            }
        }
    }

    private fun startRadarAutoScanLoop() {
        radarAutoLoopJob?.cancel()
        radarAutoLoopJob = viewModelScope.launch {
            delay(5_000L)
            while (isActive) {
                scanSignalRadar(forceRefresh = false, dispatchNotifications = true)
                delay(15L * 60L * 1000L)
            }
        }
    }

    fun setRadarNotificationsEnabled(enabled: Boolean) {
        _radarNotificationsEnabled.value = enabled
        storage.putString(PREF_RADAR_NOTIFICATIONS_ENABLED, enabled.toString())
        syncBackgroundRadarWorker(enabled)
        if (enabled && hasSystemNotificationPermission()) {
            val currentAlerts = _signalRadar.value.triggeredAlerts
            if (currentAlerts.isNotEmpty()) {
                dispatchRadarNotifications(currentAlerts, _signalRadar.value.market, ignoreCooldown = false)
            } else {
                scanSignalRadar(forceRefresh = false, dispatchNotifications = true)
            }
        }
    }

    fun setRadarIncludeHotStocks(include: Boolean) {
        if (_radarIncludeHotStocks.value != include) {
            _radarIncludeHotStocks.value = include
            storage.putString(PREF_RADAR_INCLUDE_HOT_STOCKS, include.toString())
            scanSignalRadar(forceRefresh = true, dispatchNotifications = true)
        }
    }

    fun setHomeRadarBannerMode(mode: HomeRadarBannerMode) {
        if (_homeRadarBannerMode.value != mode) {
            _homeRadarBannerMode.value = mode
            storage.putString(PREF_HOME_RADAR_BANNER_MODE, mode.code.toString())
        }
    }

    fun scanSignalRadar(
        forceRefresh: Boolean = false,
        dispatchNotifications: Boolean = true
    ) {
        val targetMarket = _market.value
        val nowSec = currentEpochSeconds()
        val cached = signalRadarCache[targetMarket]
        if (!forceRefresh && cached != null && !cached.isLoading && (nowSec - cached.scannedAtEpochSec) <= 600L) {
            _signalRadar.value = cached
            if (dispatchNotifications && _radarNotificationsEnabled.value) {
                dispatchRadarNotifications(cached.triggeredAlerts, targetMarket, ignoreCooldown = false)
            }
            return
        }

        radarJob?.cancel()
        val existing = signalRadarCache[targetMarket] ?: _signalRadar.value.takeIf { it.market == targetMarket }
        _signalRadar.value = (existing ?: SignalRadarSnapshot(market = targetMarket)).copy(
            market = targetMarket,
            isLoading = true,
            progressText = "準備掃描名片清單與熱門股…",
            errorMessage = null
        )

        radarJob = viewModelScope.launch {
            val horizon = TradeSignalHorizon.fromCode(
                storage.getString("trading_signal_horizon", TradeSignalHorizon.SHORT.code)
            )
            val riskProfile = PositionRiskProfile.fromCode(
                storage.getString("trading_position_risk_profile", PositionRiskProfile.BALANCED.code)
            )
            val currentPortfolio = calculatePortfolioSummary(
                market = targetMarket,
                transactions = _tradeTransactions.value,
                quotes = _uiState.value,
                todayDate = todayPortfolioDate(if (targetMarket == "TW") 8 else -5),
                costMethod = _portfolioCostMethod.value
            )
            val snapshot = repository.scanSignalRadar(
                market = targetMarket,
                watchlistSymbols = _symbols.value,
                existingQuotes = _uiState.value,
                positionsBySymbol = currentPortfolio.positionsBySymbol,
                includeHotStocks = _radarIncludeHotStocks.value,
                horizon = horizon,
                riskProfile = riskProfile,
                forceRefreshHotList = forceRefresh,
                onProgress = { msg ->
                    if (_market.value == targetMarket) {
                        _signalRadar.update { cur -> cur.copy(progressText = msg) }
                    }
                }
            )
            signalRadarCache[targetMarket] = snapshot
            if (_market.value == targetMarket) {
                _signalRadar.value = snapshot
            }
            if (dispatchNotifications && _radarNotificationsEnabled.value) {
                dispatchRadarNotifications(snapshot.triggeredAlerts, targetMarket, ignoreCooldown = false)
            }
        }
    }

    fun notifyTriggeredAlertsNow(): Int {
        if (!hasSystemNotificationPermission()) return 0
        val snap = _signalRadar.value
        return dispatchRadarNotifications(snap.triggeredAlerts, snap.market, ignoreCooldown = true)
    }

    private fun dispatchRadarNotifications(
        triggeredAlerts: List<RadarScanItem>,
        marketCode: String,
        ignoreCooldown: Boolean
    ): Int {
        if (!areSystemNotificationsSupported() || !hasSystemNotificationPermission()) return 0
        if (triggeredAlerts.isEmpty()) return 0

        val nowSec = currentEpochSeconds()
        val cooldownMap = deserializeAlertCooldownMap(
            storage.getString(PREF_RADAR_ALERT_COOLDOWNS, ""),
            nowSec
        )
        val toSend = if (ignoreCooldown) {
            triggeredAlerts.take(4)
        } else {
            filterNewlyTriggeredAlerts(triggeredAlerts, cooldownMap, nowSec).take(4)
        }
        if (toSend.isEmpty()) return 0

        toSend.forEach { item ->
            val (title, body) = buildTradeNotificationContent(item)
            val notifId = ("${item.symbol}_${item.alertType.name}".hashCode() and 0x7FFFFFFF)
            showTradeAlertNotification(
                notificationId = notifId,
                symbol = item.symbol,
                market = marketCode,
                title = title,
                body = body
            )
            cooldownMap[buildAlertCooldownKey(item.symbol, item.alertType)] = nowSec
        }
        storage.putString(PREF_RADAR_ALERT_COOLDOWNS, serializeAlertCooldownMap(cooldownMap, nowSec))
        return toSend.size
    }

    fun openSymbolFromNotification(symbol: String, market: String? = null) {
        val cleanSymbol = symbol.uppercase().trim()
        if (cleanSymbol.isBlank()) return
        val inferredMarket = when {
            market != null && (market.equals("TW", ignoreCase = true) || market.equals("US", ignoreCase = true)) -> market.uppercase()
            cleanSymbol.endsWith(".TW") || cleanSymbol.endsWith(".TWO") -> "TW"
            else -> "US"
        }
        if (_market.value != inferredMarket) {
            setMarket(inferredMarket)
        }
        openStockDetail(cleanSymbol, initialAnalysisTab = TradingAnalysisTab.TRADE_SIGNAL)
    }

    fun onCleared() {
        detailJob?.cancel()
        tradingRefreshJob?.cancel()
        detailRefreshChannel?.close()
        technicalJob?.cancel()
        fundamentalJob?.cancel()
        afterHoursJob?.cancel()
        sectorsJob?.cancel()
        newsJob?.cancel()
        analystJob?.cancel()
        articleJob?.cancel()
        aiDiagnosisJob?.cancel()
        taiexJob?.cancel()
        usIndicesJob?.cancel()
        visitJob?.cancel()
        visitHeartbeatJob?.cancel()
        quoteSchedulerJob?.cancel()
        portfolioHistoryJob?.cancel()
        radarJob?.cancel()
        radarAutoLoopJob?.cancel()
        schedulerWakeChannel.close()
        _isRefreshing.value = false
        _isTradingRefreshing.value = false
        viewModelScope.cancel()
    }
}
