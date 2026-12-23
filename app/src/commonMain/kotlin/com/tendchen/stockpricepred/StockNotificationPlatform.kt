package com.tendchen.stockpricepred

import androidx.compose.runtime.Composable

internal const val PREF_RADAR_NOTIFICATIONS_ENABLED = "radar_notifications_enabled"
internal const val PREF_RADAR_INCLUDE_HOT_STOCKS = "radar_include_hot_stocks"
internal const val PREF_RADAR_ALERT_COOLDOWNS = "radar_alert_cooldowns"
internal const val PREF_HOME_RADAR_BANNER_VISIBLE = "home_radar_banner_visible"
internal const val PREF_HOME_RADAR_BANNER_MODE = "home_radar_banner_mode"

enum class HomeRadarBannerMode(val code: Int, val shortLabel: String) {
    HIDDEN(0, "隱藏"),
    COMPACT(1, "精簡"),
    EXPANDED(2, "完整");

    companion object {
        fun fromCode(code: Int): HomeRadarBannerMode =
            entries.firstOrNull { it.code == code } ?: EXPANDED
    }
}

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
