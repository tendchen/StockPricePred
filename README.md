# StockPricePred — 台美股即時報價、持股損益與歷史回測系統

[![Deploy Compose Web](https://github.com/tendchen/StockPricePred/actions/workflows/deploy.yml/badge.svg)](https://github.com/tendchen/StockPricePred/actions/workflows/deploy.yml)

**StockPricePred** 是一款以 **Kotlin Multiplatform (KMP)** 與 **Compose Multiplatform** 打造的跨平台股市分析工具，同時支援 **Android App** 與 **網頁版（WebAssembly / JS）**，整合台股與美股即時行情、9 種歷史統計回測策略、多維度個股分析（交易／技術／盤後籌碼／基本面／新聞與分析師評等）以及個人持股與交易損益管理。

🌐 **線上網頁版（GitHub Pages）**：https://tendchen.github.io/StockPricePred/

---

## 主要功能

### 1. 台美股自選清單與市場總覽
- **跨市場支援**：支援台灣上市／上櫃股票與 ETF（自動同步證交所／櫃買清單）以及美股個股／ETF 搜尋與自選管理。
- **市場大盤與板塊**：即時檢視台股加權指數、美股主要指數與各產業板塊漲跌表現。
- **流量分散輪詢與下拉刷新**：自選清單與交易面採每 20 秒輪流抓取、自動錯開請求節奏，降低資料來源壓力；支援 **下拉更新（Pull-to-Refresh）** 立即觸發即時報價。

### 2. 內建 9 種歷史統計回測策略（策略 0 ~ 8）
針對個股歷史走勢提供多套可切換之量化回測模型，卡片同步呈現歷史命中 **樣本數**、**盈虧比（R/R）** 與 **信心等級（高／中／低）**：
- **策略 0（預設）**：歷史股價區間回溯搭配 5MA／20MA 走勢與 ±1% 平盤區間（含真實創高／破底回測與即時價校正）。
- **策略 1**：原始歷史股價區間回溯預測（不限均線斜率方向）。
- **策略 2**：20 日布林通道相對位置（4 區間）回溯預測。
- **策略 3 ~ 5**：1MA／5MA／20MA 均線排列與斜率狀態回溯模型（48／6／8 狀態）。
- **策略 6（KNN 形態相似）**：萃取近 5 日標準化漲跌幅、5MA／20MA 乖離、RSI14 與相對量能 9 維特徵，以 KNN 搜尋歷史最相似 K 線形態並依相似度與時間衰減加權。
- **策略 7（量價動能複合）**：結合 20MA 趨勢、RSI14／KD9 動能超買超賣與交叉、以及 5 日相對量能變化。
- **策略 8（多策略綜合集成・推薦）**：整合 KNN (35%)、量價動能 (25%)、布林通道 (20%) 與區間均線 (20%)，依樣本可靠度與多因子共識動態加權。

### 3. 個股多維度深度分析
- **交易面**：即時分時走勢圖（支援美股盤前／盤中／盤後與 24/5 夜盤走勢）、成交資訊、可收折之個股持股摘要，並支援下拉即時刷新。
- **技術面**：互動式 K 線圖、多組均線、技術指標與自動 **支撐／壓力區間偵測**。
- **盤後籌碼（台股）**：三大法人買賣超、主力籌碼動向、分點券商明細與股東會／除權息行事曆。
- **基本面**：月營收趨勢、毛利率／財務指標、單季與年度 EPS 彙整。
- **新聞與分析師評等**：個股相關新聞與內建文章閱讀器、華爾街分析師目標價區間與評等變化。

### 4. 我的持股與交易紀錄（Portfolio Ledger）
- 支援依台股／美股分別紀錄每筆 **買進／賣出日期、成交價與股數**。
- 採用 **移動加權平均成本法** 自動計算：
  - 總資產層級：投入總金額、目前總市值、累積總損益與報酬率、當日精確損益與漲跌幅。
  - 個股層級：平均持股成本、持有股數、目前市值、累積損益（率）與當日損益（率）。
- 個股「交易面」同步嵌入可收折之個人持股卡片，看盤與檢視成本損益一次完成。

### 5. 使用人數與即時在線統計
- 資訊頁（Info）透過 Cloudflare Worker + KV 即時顯示：
  - **目前在線人數**（總計 + 網頁版／手機 App 拆解，以 4 分鐘活躍視窗與背景心跳維持）。
  - **今日造訪與累積造訪人數**（合計與網頁版／手機 App 各自統計，以台灣時間 UTC+8 每日去重）。

---

## 技術架構

| 項目 | 技術選型 |
| --- | --- |
| 跨平台框架 | Kotlin Multiplatform (`2.2.21`) + Compose Multiplatform (`1.9.3`) |
| UI 設計系統 | Jetpack Compose Material 3 |
| 目標平台 | Android（`minSdk 24` / `compileSdk 35`）、Web（WasmJS + JS 相容發佈） |
| 網路與序列化 | Ktor Client (`3.0.0`, OkHttp / JS Engine)、`kotlinx.serialization`、`kotlinx.coroutines` |
| 代理與統計後端 | Cloudflare Workers + Workers KV（`cloudflare-worker/`） |
| 自動化部署 | GitHub Actions（推送 `main` 自動編譯並部署至 GitHub Pages） |

### 專案目錄結構

```text
StockPricePred/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── commonMain/kotlin/com/tendchen/stockpricepred/
│       │   ├── StockApi.kt                  # 跨平台 API 請求層
│       │   ├── StockRepository.kt           # 行情解析、歷史回測策略與資料整合
│       │   ├── StockViewModel.kt            # 狀態管理、20 秒輪詢排程與在線心跳
│       │   ├── PortfolioEngine.kt           # 移動加權平均成本與當日／累積損益引擎
│       │   ├── SupportResistanceEngine.kt   # 技術面支撐與壓力區間演算法
│       │   ├── StockScreen.kt               # 主畫面（自選清單、指數、板塊、入口導覽）
│       │   ├── StockDetailScreen.kt         # 個股詳細頁（交易面與分頁容器）
│       │   ├── StockIntradayChartCard.kt    # 即時分時與美股夜盤走勢圖
│       │   ├── StockTechnicalTab.kt         # 技術面 K 線與指標頁
│       │   ├── StockFundamentalTab.kt       # 基本面財報與營收頁
│       │   ├── StockAfterHoursSection.kt    # 盤後籌碼與分點明細頁
│       │   ├── StockNewsTab.kt              # 新聞與分析師評等頁
│       │   ├── StockPortfolioScreen.kt      # 我的持股與交易紀錄管理頁
│       │   └── StockInfoScreen.kt           # 資訊頁（在線／造訪統計與策略說明）
│       ├── androidMain/                     # Android 平台實作（SharedPreferences、OkHttp 等）
│       ├── webMain/                         # Web 平台實作（localStorage、Wasm/JS 入口）
│       └── test/                            # JVM 單元測試（回測、解析、持股引擎等）
├── cloudflare-worker/
│   ├── worker.js                            # CORS 代理與 Web/App 造訪＋在線統計 Worker
│   └── README.md                            # Cloudflare Worker 與 KV 部署教學
└── .github/workflows/
    └── deploy.yml                           # GitHub Pages 自動建置與部署流程
```

---

## 本機建置與測試

### 環境需求
- **JDK 17**
- **Android Studio**（建議最新版本，含 Android SDK 35）

### 常用 Gradle 指令

```bash
# 執行全部單元測試
./gradlew :app:testDebugUnitTest

# 建置 Android Debug APK
./gradlew :app:assembleDebug

# 檢查網頁版 JS 與 WasmJS 編譯
./gradlew :app:compileKotlinJs :app:compileKotlinWasmJs

# 建置網頁版正式相容發佈包（輸出至 app/build/dist/composeWebCompatibility/productionExecutable）
./gradlew :app:composeCompatibilityBrowserDistribution
```

> Windows PowerShell 請將 `./gradlew` 改為 `.\gradlew.bat`。

### Cloudflare Worker 部署
網頁版的跨來源代理（CORS）與全平台造訪／在線人數統計由 Cloudflare Worker 提供，詳細設定步驟與 KV 綁定說明請參閱 [cloudflare-worker/README.md](cloudflare-worker/README.md)。

---

## 版本紀錄（Changelog）

> 系統採台灣時間自動版號格式：`v<主版號>.<次版號>.YYMMDD.HHMM`（例如 `v1.1.261215.1426`）。

### v1.1（2026-12-15）— AI 深度診斷（方案 B）、買賣點風報比（方案 A）、持股損益帳本與在線統計
- **Gemini AI 深度診斷（方案 B）**：按需串接 Google Gemini（預設 `gemini-2.5-flash`，可切換 `2.5 Flash-Lite` / `2.5 Pro`），一次整合即時行情、方案 A 買賣區間、技術面、基本面、法人籌碼／分析師評等、最新新聞與個人持股成本，產出結構化多空定調、新聞利多空解讀、買賣／停損策略、持股操作建議與催化／風險清單（支援本機免費 Google AI Studio Key 直連或 Cloudflare Worker `/ai-diagnose` Secret 託管，並內建 15 分鐘快取節省額度）。
- **買賣點與風報比分析引擎（方案 A，免 API Key）**：整合支撐壓力位階、均線量能、RSI/KD 動能、歷史回測與法人籌碼／分析師共識五大維度，於個股「交易面」即時計算買進觀察區、防守停損、賣出／停利目標、現價與拉回風報比，並結合個人持股成本提供續抱／移動停利／分批停利／控險診斷（支援短線／波段切換與收折）。
- **使用人數與即時在線統計**：區分 **網頁版 (Web)** 與 **手機 App (Android)** 各自單日／累積造訪人數，新增「目前在線人數」（4 分鐘活躍視窗、2 分鐘背景心跳與 KV 寫入節流）。
- **我的持股與交易紀錄（Portfolio Ledger）**：支援台股／美股買賣紀錄管理，以移動加權平均成本法自動計算總投入、現值、累積損益（率）、精確當日損益（率）與個股平均成本；個股「交易面」同步嵌入可收折持股卡片並記憶展開狀態。
- **20 秒輪詢排程與下拉即時更新**：將所有報價輪詢統一改為每 20 秒輪流錯開抓取以分散流量，並於主自選清單與個股「交易面」加入 **下拉刷新（Pull-to-Refresh）**。
- **美股盤前／盤後／24/5 夜盤走勢**：整合美股盤前、盤後與 Robinhood 24/5 夜盤 5 分鐘走勢線，於卡片與分時圖同步呈現。
- **介面與圖表優化**：大盤指數列改為隨自選清單同步捲動；分時圖新增支撐／壓力線「關閉／近 5%／全部」切換；改用 Material 向量圖示提升網頁版相容性。

### v1.1（2026-12-14）— 大盤板塊、支撐壓力引擎、新聞與 9 大回測策略升級
- **市場大盤與板塊總覽**：新增台股加權／櫃買（TPEx）與美股四大指數可自訂顯示卡片（隱藏／文字／走勢卡片三模式），新增產業板塊漲跌卡片與自選清單「精簡／詳細」切換。
- **多週期支撐與壓力區間**：新增短／中／長多因子支撐壓力演算法，支援 K 線圖疊加、交易面最近支撐／壓力卡片與分時圖標示。
- **回測策略大升級（策略 0 ~ 8）**：為策略 0 ~ 5 補齊樣本數、盈虧比（R/R）與信心度指標，並新增 **策略 6（KNN 形態相似）**、**策略 7（量價動能複合）** 與 **策略 8（多策略綜合集成）**。
- **新聞面與華爾街分析師評等**：新增台股／美股新聞分頁與內建全文閱讀器（支援文字選取與一鍵複製），以及美股分析師目標價、評等趨勢與近期評等紀錄卡片。
- **基本面與交易面細節強化**：基本面圖表疊加背景股價走勢線；盤後籌碼新增行事曆分類篩選與多年度歷史明細頁；五檔、分價量表、成交明細與盤後卡片皆支援收折。

### v1.0（2026-12-14）— 自動版號、台股盤後籌碼與 iOS Safari 相容性
- **自動版號與快取刷新**：導入 `1.0.YYMMDD.HHMM` 建置時間版號與網頁版自動 cache-busting。
- **Web 雙引擎相容發佈**：導入 Wasm + JS 相容建置流程，修復 iOS Safari 空白畫面問題。
- **台股盤後與即時盤中強化**：新增台股分價量表、盤後三大法人／主力／分點券商／行事曆，以及 Yahoo 即時分時走勢與過期資料防護；優化台股代碼精準排序搜尋。

### v0.x 初期版本（2026-12-09 ~ 2026-12-13）— 跨平台基礎架構與核心頁面建立
- **2026-12-13**：新增「資訊（Info）」頁與網頁版造訪計數（Cloudflare Worker + KV）；技術面擴充 3 年／5 年 K 線圖與 RSI／KD(9,3,3) 切換；基本面擴充至 5 年與 3 年股利明細。
- **2026-12-12**：建立個股詳細頁（交易面五檔與近 10 筆成交、技術面均線／成交量／RSI 十字查價、基本面月營收／毛利率／EPS）；新增策略 0 與修正策略 1、3 ~ 5 均線斜率模型。
- **2026-12-10**：改用專屬 Cloudflare Worker 代理取代公開 CORS Proxy；修正網頁版中文輸入法（CJK IME）搜尋、Noto Sans TC 中文字型顯示與 GitHub Pages 子路徑發佈。
- **2026-12-09**：專案初始化（Kotlin Multiplatform Android + Compose Web WasmJs）、基礎自選股行情與歷史區間回測原型、本機快取與響應式桌面版面。

---

## 資料來源與免責聲明

- **行情與技術線圖**：Yahoo Finance、臺灣證券交易所（TWSE）、證券櫃檯買賣中心（TPEx）
- **美股夜盤走勢**：Robinhood 公開 24/5 市場介面（20:00–04:00 ET）
- **台股月營收、財報與盤後籌碼**：FinMind 公開資料集、Yahoo 奇摩股市

> **免責聲明**：本專案所呈現之報價、勝率、期望報酬、支撐壓力與技術／基本面圖表均為歷史資料統計與研究用途，**不構成任何投資建議**。投資人應自行審慎評估市場風險並自負盈虧。
