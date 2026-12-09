package com.tendchen.stockpricepred

import kotlinx.browser.localStorage

actual class SettingsStorage actual constructor() {
    actual fun getString(key: String, defaultValue: String): String {
        return try {
            localStorage.getItem(key) ?: defaultValue
        } catch (e: Throwable) {
            defaultValue
        }
    }

    actual fun putString(key: String, value: String) {
        try {
            localStorage.setItem(key, value)
        } catch (e: Throwable) {
            // Ignore storage errors safely
        }
    }
}
