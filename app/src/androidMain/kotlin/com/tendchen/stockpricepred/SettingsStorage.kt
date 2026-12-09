package com.tendchen.stockpricepred

import android.content.Context

actual class SettingsStorage actual constructor() {
    actual fun getString(key: String, defaultValue: String): String {
        return if (ContextProvider.isInitialized) {
            val prefs = ContextProvider.context.getSharedPreferences("stock_prefs", Context.MODE_PRIVATE)
            prefs.getString(key, defaultValue) ?: defaultValue
        } else {
            defaultValue
        }
    }

    actual fun putString(key: String, value: String) {
        if (ContextProvider.isInitialized) {
            val prefs = ContextProvider.context.getSharedPreferences("stock_prefs", Context.MODE_PRIVATE)
            prefs.edit().putString(key, value).apply()
        }
    }
}
