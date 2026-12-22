package com.tendchen.stockpricepred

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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextProvider.context = applicationContext
        val holder = ViewModelProvider(this)[StockViewModelHolder::class.java]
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
}
