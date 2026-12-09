package com.tendchen.stockpricepred

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextProvider.context = applicationContext
        setContent {
            Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                StockScreen(modifier = Modifier.padding(innerPadding))
            }
        }
    }
}
