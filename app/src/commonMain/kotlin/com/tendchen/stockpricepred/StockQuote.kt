package com.tendchen.stockpricepred

enum class BacktestConfidence {
    NONE,
    LOW,
    MEDIUM,
    HIGH
}

enum class UsExtendedSession(val label: String) {
    PRE_MARKET("盤前"),
    POST_MARKET("盤後"),
    OVERNIGHT("夜盤")
}

data class StockQuote(
    val currentPrice: Double,
    val change: Double,
    val percentChange: Double,
    val dayHigh: Double?,
    val dayLow: Double?,
    val afterHoursPrice: Double?,
    val afterHoursChange: Double?,
    val afterHoursPercentChange: Double?,
    val afterHoursTime: String? = null,
    val lastUpdated: String,
    val chartPoints: List<Float>,
    val chartTimestamps: List<Long>,
    val chartVolumes: List<Float>,
    val previousClose: Float,
    val backtestProbability: Float,
    val backtestReturn: Float,
    val hasBacktestData: Boolean = true,
    val companyName: String? = null,
    val backtestSampleCount: Int = 0,
    val backtestPayoffRatio: Float? = null,
    val backtestMaxDrawdown: Float? = null,
    val backtestConfidence: BacktestConfidence = BacktestConfidence.NONE,
    val afterHoursLabel: String? = null,
    val overnightStartTimestamp: Long? = null,
    val overnightEndTimestamp: Long? = null,
    val chartSessionStartTimestamp: Long? = null,
    val chartSessionEndTimestamp: Long? = null
)

enum class TaiexDisplayMode(val code: Int, val shortLabel: String) {
    HIDDEN(0, "隱藏"),
    TEXT(1, "精簡"),
    CARD(2, "名片");

    companion object {
        fun fromCode(code: Int): TaiexDisplayMode = entries.firstOrNull { it.code == code } ?: CARD
    }
}

enum class TwMarketIndex(
    val misChannel: String,
    val yahooSymbol: String,
    val displayName: String,
    val shortName: String,
    val subtitle: String
) {
    TAIEX("tse_t00.tw", "^TWII", "加權指數", "加權", "TAIEX"),
    TPEX("otc_o00.tw", "^TWOII", "櫃買指數", "櫃買", "TPEx");

    companion object {
        val defaultEnabled: List<TwMarketIndex> = entries.toList()

        fun fromSymbol(symbol: String): TwMarketIndex? =
            entries.firstOrNull {
                it.yahooSymbol.equals(symbol.trim(), ignoreCase = true) ||
                    it.misChannel.equals(symbol.trim(), ignoreCase = true)
            }

        fun parseStoredList(raw: String): List<TwMarketIndex> {
            if (raw.isBlank()) return defaultEnabled
            val selectedSet = raw.split(",")
                .mapNotNull { fromSymbol(it) }
                .toSet()
            return if (selectedSet.isEmpty()) {
                defaultEnabled
            } else {
                entries.filter { it in selectedSet }
            }
        }
    }
}

enum class UsMarketIndex(
    val symbol: String,
    val displayName: String,
    val shortName: String,
    val subtitle: String
) {
    SP500("^GSPC", "標普 500", "標普", "S&P 500"),
    NASDAQ("^IXIC", "那斯達克", "那指", "NASDAQ"),
    DOW("^DJI", "道瓊工業", "道瓊", "DOW 30"),
    SOX("^SOX", "費城半導體", "費半", "PHLX SOX");

    companion object {
        val defaultEnabled: List<UsMarketIndex> = entries.toList()

        fun fromSymbol(symbol: String): UsMarketIndex? =
            entries.firstOrNull { it.symbol.equals(symbol.trim(), ignoreCase = true) }

        fun parseStoredList(raw: String): List<UsMarketIndex> {
            if (raw.isBlank()) return defaultEnabled
            val selectedSet = raw.split(",")
                .mapNotNull { fromSymbol(it) }
                .toSet()
            return if (selectedSet.isEmpty()) {
                defaultEnabled
            } else {
                entries.filter { it in selectedSet }
            }
        }
    }
}

fun isTwMarketIndexSymbol(symbol: String): Boolean =
    TwMarketIndex.fromSymbol(symbol) != null

fun isMarketIndexSymbol(symbol: String): Boolean =
    TwMarketIndex.fromSymbol(symbol) != null || UsMarketIndex.fromSymbol(symbol) != null

fun marketIndexDisplayName(symbol: String): String? =
    TwMarketIndex.fromSymbol(symbol)?.displayName ?: UsMarketIndex.fromSymbol(symbol)?.displayName

