package com.tendchen.stockpricepred

import kotlinx.browser.window

actual class SettingsStorage actual constructor() {
    actual fun getString(key: String, defaultValue: String): String {
        return try {
            window.localStorage.getItem(key) ?: defaultValue
        } catch (t: Throwable) {
            defaultValue
        }
    }

    actual fun putString(key: String, value: String) {
        try {
            window.localStorage.setItem(key, value)
        } catch (t: Throwable) {
            // Ignore storage errors safely
        }
    }
}
