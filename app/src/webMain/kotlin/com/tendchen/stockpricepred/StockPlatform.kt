package com.tendchen.stockpricepred

import androidx.compose.runtime.Composable
import kotlinx.browser.window

actual fun cleanTwNameRaw(name: String, description: String, symbol: String): String {
    return name.replace("股份有限公司", "").replace("有限公司", "").trim()
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Web uses the in-app TopAppBar back button
}

actual fun shouldRecordVisit(): Boolean {
    val origin = try { window.location.origin } catch (_: Throwable) { "" }
    return origin.isNotBlank() && !origin.contains("localhost") && !origin.contains("127.0.0.1")
}

actual fun visitPlatformKey(): String = "web"

actual fun platformDisplayName(): String = "Web 網頁版"
