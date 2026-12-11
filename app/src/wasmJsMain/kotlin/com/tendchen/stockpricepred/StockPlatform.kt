package com.tendchen.stockpricepred

import androidx.compose.runtime.Composable

actual fun cleanTwNameRaw(name: String, description: String, symbol: String): String {
    return name.replace("股份有限公司", "").replace("有限公司", "").trim()
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Web uses the in-app TopAppBar back button
}
