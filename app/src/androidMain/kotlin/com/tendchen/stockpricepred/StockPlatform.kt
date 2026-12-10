package com.tendchen.stockpricepred

actual fun cleanTwNameRaw(name: String, description: String, symbol: String): String {
    return name.replace("股份有限公司", "").replace("有限公司", "").trim()
}
