package com.tendchen.stockpricepred

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

actual fun areSystemNotificationsSupported(): Boolean = false

actual fun hasSystemNotificationPermission(): Boolean = false

actual fun showTradeAlertNotification(
    notificationId: Int,
    symbol: String,
    market: String,
    title: String,
    body: String
) {
    // Web uses in-app Signal Radar badges & alert banner
}

actual fun syncBackgroundRadarWorker(enabled: Boolean) {
    // Background worker is Android-only
}

@Composable
actual fun RequestNotificationPermissionEffect(
    requestTrigger: Int,
    onResult: (Boolean) -> Unit
) {
    LaunchedEffect(requestTrigger) {
        if (requestTrigger > 0) {
            onResult(false)
        }
    }
}
