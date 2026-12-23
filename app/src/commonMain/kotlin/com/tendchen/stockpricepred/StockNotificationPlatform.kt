package com.tendchen.stockpricepred

import androidx.compose.runtime.Composable

internal const val PREF_RADAR_NOTIFICATIONS_ENABLED = "radar_notifications_enabled"
internal const val PREF_RADAR_INCLUDE_HOT_STOCKS = "radar_include_hot_stocks"
internal const val PREF_RADAR_ALERT_COOLDOWNS = "radar_alert_cooldowns"

expect fun areSystemNotificationsSupported(): Boolean

expect fun hasSystemNotificationPermission(): Boolean

expect fun showTradeAlertNotification(
    notificationId: Int,
    symbol: String,
    market: String,
    title: String,
    body: String
)

expect fun syncBackgroundRadarWorker(enabled: Boolean)

@Composable
expect fun RequestNotificationPermissionEffect(
    requestTrigger: Int,
    onResult: (Boolean) -> Unit
)
