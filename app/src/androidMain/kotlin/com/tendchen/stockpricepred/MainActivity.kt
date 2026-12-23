package com.tendchen.stockpricepred

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

class StockViewModelHolder : ViewModel() {
    val stockViewModel: StockViewModel = StockViewModel()

    override fun onCleared() {
        stockViewModel.onCleared()
        super.onCleared()
    }
}

class MainActivity : ComponentActivity() {
    private var viewModelHolder: StockViewModelHolder? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextProvider.context = applicationContext
        val holder = ViewModelProvider(this)[StockViewModelHolder::class.java]
        viewModelHolder = holder
        handleAlertIntent(intent, holder.stockViewModel)
        setContent {
            Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                StockScreen(
                    modifier = Modifier.padding(innerPadding),
                    viewModel = holder.stockViewModel,
                    manageViewModelLifecycle = false
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModelHolder?.stockViewModel?.let { handleAlertIntent(intent, it) }
    }

    private fun handleAlertIntent(intent: Intent?, vm: StockViewModel) {
        val alertSymbol = intent?.getStringExtra(EXTRA_ALERT_SYMBOL)?.trim()
        val alertMarket = intent?.getStringExtra(EXTRA_ALERT_MARKET)?.trim()
        if (!alertSymbol.isNullOrBlank()) {
            vm.openSymbolFromNotification(alertSymbol, alertMarket)
            intent.removeExtra(EXTRA_ALERT_SYMBOL)
            intent.removeExtra(EXTRA_ALERT_MARKET)
        }
    }
}
