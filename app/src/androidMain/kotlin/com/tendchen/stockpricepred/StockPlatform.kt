package com.tendchen.stockpricepred

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

actual fun cleanTwNameRaw(name: String, description: String, symbol: String): String {
    return name.replace("股份有限公司", "").replace("有限公司", "").trim()
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

actual fun currentEpochSeconds(): Long = System.currentTimeMillis() / 1000L

actual fun shouldRecordVisit(): Boolean = true

actual fun visitPlatformKey(): String = "app"

actual fun platformDisplayName(): String = "Android App"
