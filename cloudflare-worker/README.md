# Cloudflare Worker (`stock-proxy`)

此目錄為部署在 Cloudflare Workers（`https://stock-proxy.tend-chen.workers.dev/`）的程式碼與設定備份，供 `StockPricePred` 網頁版與 App 使用。

## 提供功能

1. **CORS Proxy**：`GET /?url=<encoded_target_url>`
   * 代理網頁版跨網域請求（Yahoo Finance、TWSE、TPEx 等）。
2. **網頁版造訪人數統計**：
   * `GET /visit`：唯讀取得台灣時間（UTC+8）當日與累積造訪人數。
   * `GET /visit?action=hit`：將當日與累積造訪人數各 `+1` 後回傳（由網頁端透過 `localStorage` 限制同裝置每日僅計 1 次）。
   * 回傳格式：`{"date":"YYYY-MM-DD","daily":1,"total":1}`

## Cloudflare Dashboard 設定步驟

1. **建立 KV Namespace**：
   * 前往 **Storage & Databases → Workers KV**，建立名稱為 `VISIT_STATS` 的 Namespace。
2. **綁定 KV 到 Worker**：
   * 進入 **Workers & Pages → `stock-proxy` → Settings → Bindings → Add → KV namespace**。
   * **Variable name**：`VISIT_STATS`（必須完全一致）。
   * **KV namespace**：選擇剛剛建立的 `VISIT_STATS`。
3. **部署程式碼**：
   * 點擊 **Edit code**，將本目錄下的 `worker.js` 完整貼入後點擊 **Deploy**。
4. **驗證**：
   * 開啟 `https://stock-proxy.tend-chen.workers.dev/visit`，確認回傳 JSON（含 `date`、`daily`、`total`）。
