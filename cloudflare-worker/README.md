# Cloudflare Worker (`stock-proxy`)

此目錄為部署在 Cloudflare Workers（`https://stock-proxy.tend-chen.workers.dev/`）的程式碼與設定備份，供 `StockPricePred` 網頁版與 Android App 使用。

## 提供功能

1. **CORS Proxy**：`GET /?url=<encoded_target_url>`
   * 代理網頁版跨網域請求（Yahoo Finance、TWSE、TPEx、Robinhood 24/5 等）。
2. **造訪與即時在線人數統計（區分網頁版／手機 App）**：
   * `GET /visit`：唯讀取得台灣時間（UTC+8）當日與累積造訪統計、以及最近 4 分鐘內活躍在線人數。
   * `GET /visit?action=hit&platform=web|app&cid=<id>`：該平台當日與累積造訪各 `+1`，並更新在線狀態（同裝置每日由客戶端限制僅計 1 次）。
   * `GET /visit?action=ping&platform=web|app&cid=<id>`：更新在線心跳（單裝置 90 秒內節流不重複寫入 KV，節省免費額度）。
   * 既有歷史網頁版計數（`daily:YYYY-MM-DD`、`total`）會自動承接至 `webDaily`／`webTotal`，不會遺失。
   * 回傳格式：
     ```json
     {
       "date": "2026-12-15",
       "daily": 3,
       "total": 25,
       "webDaily": 2,
       "webTotal": 24,
       "appDaily": 1,
       "appTotal": 1,
       "online": 2,
       "webOnline": 1,
       "appOnline": 1,
       "onlineWindowSec": 240
     }
     ```
3. **Gemini AI 個股診斷代理（可選託管模式）**：`POST /ai-diagnose`
   * 接受 JSON `{ "model": "gemini-2.5-flash", "prompt": "..." }`，僅允許白名單模型（`gemini-2.5-flash`、`gemini-2.5-flash-lite`、`gemini-2.5-pro`）。
   * 優先使用請求標頭 `X-Gemini-Api-Key`，否則使用 Worker Secret `GEMINI_API_KEY`。
   * 若使用者已在 App／網頁設定頁填入個人免費 Google AI Studio API Key，客戶端會直接呼叫 Google Gemini API，無須經過 Worker。

## Cloudflare Dashboard 更新步驟

1. 確認已完成 KV 綁定（Variable name：`VISIT_STATS`）。
2. （可選）若希望網頁版／App 訪客免自行輸入 Key 即可使用 AI 診斷，前往 **Settings → Variables and Secrets → Add → Type 選 Secret**，名稱填 `GEMINI_API_KEY`，填入 Google AI Studio Key 後儲存。
3. 進入 **Workers & Pages → `stock-proxy` → Edit code**，將本目錄下的 `worker.js` 完整貼入後點擊 **Deploy**。
4. 開啟 `https://stock-proxy.tend-chen.workers.dev/visit` 驗證回傳 JSON 包含 `webDaily`、`appDaily`、`online` 等欄位。
