package com.tendchen.stockpricepred

expect class SettingsStorage() {
    fun getString(key: String, defaultValue: String): String
    fun putString(key: String, value: String)
}
