package com.tendchen.stockpricepred

import android.content.Context

object ContextProvider {
    private var _context: Context? = null
    var context: Context
        get() = _context ?: throw IllegalStateException("ContextProvider not initialized")
        set(value) {
            _context = value
        }

    val isInitialized: Boolean
        get() = _context != null
}
