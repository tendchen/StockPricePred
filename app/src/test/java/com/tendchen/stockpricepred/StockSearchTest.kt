package com.tendchen.stockpricepred

import org.junit.Assert.assertTrue
import org.junit.Test

class StockSearchTest {
    private val repository = StockRepository()

    @Test
    fun searchLocalUs_findsTeslaWithExactNameSymbolChineseAndTypo() {
        val byTypo = repository.searchLocalSymbols("Telsa", isTwMarket = false)
        assertTrue("Expected TSLA for typo 'Telsa', got: $byTypo", byTypo.any { it.symbol == "TSLA" })

        val byName = repository.searchLocalSymbols("Tesla", isTwMarket = false)
        assertTrue("Expected TSLA for 'Tesla', got: $byName", byName.firstOrNull()?.symbol == "TSLA")

        val bySymbol = repository.searchLocalSymbols("TSLA", isTwMarket = false)
        assertTrue("Expected TSLA for 'TSLA', got: $bySymbol", bySymbol.firstOrNull()?.symbol == "TSLA")

        val byChinese = repository.searchLocalSymbols("特斯拉", isTwMarket = false)
        assertTrue("Expected TSLA for '特斯拉', got: $byChinese", byChinese.firstOrNull()?.symbol == "TSLA")
    }

    @Test
    fun searchLocalTw_findsChineseNamesAndCodes() {
        val byChinese = repository.searchLocalSymbols("台積電", isTwMarket = true)
        assertTrue("Expected 2330.TW for '台積電', got: $byChinese", byChinese.any { it.symbol == "2330.TW" })

        val byCode = repository.searchLocalSymbols("2330", isTwMarket = true)
        assertTrue("Expected 2330.TW for '2330', got: $byCode", byCode.any { it.symbol == "2330.TW" })
    }
}
