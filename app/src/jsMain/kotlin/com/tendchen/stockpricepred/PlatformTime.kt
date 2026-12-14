package com.tendchen.stockpricepred

import kotlin.js.Date

actual fun currentEpochSeconds(): Long = (Date.now() / 1000.0).toLong()
