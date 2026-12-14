package com.tendchen.stockpricepred

@OptIn(kotlin.js.ExperimentalWasmJsInterop::class)
private fun jsDateNowMs(): Double = js("Date.now()")

actual fun currentEpochSeconds(): Long = (jsDateNowMs() / 1000.0).toLong()
