package com.tendchen.stockpricepred

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.CanvasBasedWindow

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    CanvasBasedWindow(title = "StockPricePred", canvasElementId = "ComposeTarget") {
        StockScreen(modifier = Modifier.fillMaxSize())
    }
}
