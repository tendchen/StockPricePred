@file:JvmName("StockNotificationPlatformAndroidKt")

package com.tendchen.stockpricepred

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

internal const val TRADE_ALERT_CHANNEL_ID = "trade_signal_alerts"
internal const val EXTRA_ALERT_SYMBOL = "extra_alert_symbol"
internal const val EXTRA_ALERT_MARKET = "extra_alert_market"
private const val RADAR_WORK_NAME = "stock_signal_radar_periodic_scan"

actual fun areSystemNotificationsSupported(): Boolean = true

actual fun hasSystemNotificationPermission(): Boolean {
    if (!ContextProvider.isInitialized) return false
    val ctx = ContextProvider.context
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
    }
    return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
}

private fun ensureTradeAlertChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(TRADE_ALERT_CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                TRADE_ALERT_CHANNEL_ID,
                "買賣點到價通知",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "熱門股推薦與個股名片清單到達買點、賣點或停損防守價時發送即時通知"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }
}

actual fun showTradeAlertNotification(
    notificationId: Int,
    symbol: String,
    market: String,
    title: String,
    body: String
) {
    if (!ContextProvider.isInitialized) return
    val ctx = ContextProvider.context
    if (!hasSystemNotificationPermission()) return
    ensureTradeAlertChannel(ctx)

    val intent = Intent(ctx, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_ALERT_SYMBOL, symbol)
        putExtra(EXTRA_ALERT_MARKET, market)
    }
    val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
    val pendingIntent = PendingIntent.getActivity(ctx, notificationId, intent, pendingFlags)

    val notification = NotificationCompat.Builder(ctx, TRADE_ALERT_CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    try {
        NotificationManagerCompat.from(ctx).notify(notificationId, notification)
    } catch (_: SecurityException) {
        // Permission revoked between check and notify
    }
}

actual fun syncBackgroundRadarWorker(enabled: Boolean) {
    if (!ContextProvider.isInitialized) return
    val ctx = ContextProvider.context
    val workManager = WorkManager.getInstance(ctx)
    if (!enabled) {
        workManager.cancelUniqueWork(RADAR_WORK_NAME)
        return
    }
    val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
    val request = PeriodicWorkRequestBuilder<SignalRadarBackgroundWorker>(15, TimeUnit.MINUTES)
        .setConstraints(constraints)
        .build()
    workManager.enqueueUniquePeriodicWork(
        RADAR_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request
    )
}

@Composable
actual fun RequestNotificationPermissionEffect(
    requestTrigger: Int,
    onResult: (Boolean) -> Unit
) {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onResult(granted)
    }
    LaunchedEffect(requestTrigger) {
        if (requestTrigger <= 0) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (hasSystemNotificationPermission()) {
                onResult(true)
            } else {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            onResult(hasSystemNotificationPermission())
        }
    }
}

class SignalRadarBackgroundWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        ContextProvider.context = applicationContext
        val storage = SettingsStorage()
        val alertsEnabled = storage.getString(PREF_RADAR_NOTIFICATIONS_ENABLED, "false") == "true"
        if (!alertsEnabled || !hasSystemNotificationPermission()) {
            return Result.success()
        }

        val includeHot = storage.getString(PREF_RADAR_INCLUDE_HOT_STOCKS, "true") != "false"
        val activeMarket = storage.getString("market_mode", "US")
        val horizon = TradeSignalHorizon.fromCode(
            storage.getString("trading_signal_horizon", TradeSignalHorizon.SHORT.code)
        )
        val riskProfile = PositionRiskProfile.fromCode(
            storage.getString("trading_position_risk_profile", PositionRiskProfile.BALANCED.code)
        )
        val rawTx = storage.getString("portfolio_transactions_v1", "")
        val allTx = deserializeTradeTransactions(rawTx)
        val costMethod = if (storage.getString("portfolio_cost_method", PortfolioCostMethod.NET_BREAKEVEN.name) == PortfolioCostMethod.WEIGHTED_AVERAGE.name) {
            PortfolioCostMethod.WEIGHTED_AVERAGE
        } else {
            PortfolioCostMethod.NET_BREAKEVEN
        }

        val defaultUs = listOf("NVDA", "QCOM", "VIR", "GOOG", "MU", "ANT", "SPCX")
        val defaultTw = listOf("2330.TW", "2317.TW", "2454.TW", "2308.TW", "2382.TW", "0050.TW")
        val symbolsKey = if (activeMarket == "TW") "tw_symbols" else "us_symbols"
        val rawSymbols = storage.getString(symbolsKey, "")
        val watchlist = if (rawSymbols.isNotBlank()) {
            rawSymbols.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            if (activeMarket == "TW") defaultTw else defaultUs
        }

        val portfolioSummary = calculatePortfolioSummary(
            market = activeMarket,
            transactions = allTx,
            quotes = emptyMap(),
            todayDate = todayPortfolioDate(if (activeMarket == "TW") 8 else -5),
            costMethod = costMethod
        )

        val repo = StockRepository()
        return try {
            val snapshot = repo.scanSignalRadar(
                market = activeMarket,
                watchlistSymbols = watchlist,
                existingQuotes = emptyMap(),
                positionsBySymbol = portfolioSummary.positionsBySymbol,
                includeHotStocks = includeHot,
                horizon = horizon,
                riskProfile = riskProfile
            )
            val nowSec = currentEpochSeconds()
            val cooldownMap = deserializeAlertCooldownMap(
                storage.getString(PREF_RADAR_ALERT_COOLDOWNS, ""),
                nowSec
            )
            val freshAlerts = filterNewlyTriggeredAlerts(snapshot.triggeredAlerts, cooldownMap, nowSec)
            freshAlerts.take(4).forEach { item ->
                val (title, body) = buildTradeNotificationContent(item)
                val notifId = ("${item.symbol}_${item.alertType.name}".hashCode() and 0x7FFFFFFF)
                showTradeAlertNotification(
                    notificationId = notifId,
                    symbol = item.symbol,
                    market = snapshot.market,
                    title = title,
                    body = body
                )
                cooldownMap[buildAlertCooldownKey(item.symbol, item.alertType)] = nowSec
            }
            if (freshAlerts.isNotEmpty()) {
                storage.putString(PREF_RADAR_ALERT_COOLDOWNS, serializeAlertCooldownMap(cooldownMap, nowSec))
            }
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        }
    }
}
