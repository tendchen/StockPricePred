const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, HEAD, POST, OPTIONS",
  "Access-Control-Allow-Headers": "*",
};

const ONLINE_WINDOW_SEC = 240; // 4 minutes active window
const PING_WRITE_THROTTLE_SEC = 90; // Avoid redundant KV writes within 90s per client

function getTaipeiDateStr() {
  const now = new Date(Date.now() + 8 * 60 * 60 * 1000);
  return now.toISOString().slice(0, 10);
}

function sanitizeClientId(raw) {
  if (!raw) return "";
  return String(raw).replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 48);
}

function parseOnlineSessions(raw) {
  if (!raw) return { web: {}, app: {} };
  try {
    const parsed = JSON.parse(raw);
    return {
      web: parsed && typeof parsed.web === "object" && parsed.web ? parsed.web : {},
      app: parsed && typeof parsed.app === "object" && parsed.app ? parsed.app : {},
    };
  } catch {
    return { web: {}, app: {} };
  }
}

function pruneOnlineSessions(sessions, nowSec) {
  let pruned = false;
  const clean = { web: {}, app: {} };
  for (const key of ["web", "app"]) {
    const map = sessions[key] || {};
    for (const [cid, ts] of Object.entries(map)) {
      const n = Number(ts);
      if (Number.isFinite(n) && nowSec - n <= ONLINE_WINDOW_SEC && nowSec - n >= -60) {
        clean[key][cid] = n;
      } else {
        pruned = true;
      }
    }
  }
  return { clean, pruned };
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const reqUrl = new URL(request.url);

    // 1. Visitor & online stats API (/visit)
    if (reqUrl.pathname === "/visit" || reqUrl.pathname === "/visit/") {
      const jsonHeaders = {
        ...CORS_HEADERS,
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "no-store",
      };

      if (!env || !env.VISIT_STATS) {
        return new Response(
          JSON.stringify({ error: "VISIT_STATS KV 尚未綁定" }),
          { status: 200, headers: jsonHeaders }
        );
      }

      const today = getTaipeiDateStr();
      const nowSec = Math.floor(Date.now() / 1000);
      const rawPlatform = (reqUrl.searchParams.get("platform") || "web").toLowerCase();
      const platform = rawPlatform === "app" ? "app" : "web";
      const action = (reqUrl.searchParams.get("action") || "get").toLowerCase();
      const clientId = sanitizeClientId(reqUrl.searchParams.get("cid"));

      const legacyDailyKey = `daily:${today}`;
      const legacyTotalKey = "total";
      const webDailyKey = `daily:web:${today}`;
      const webTotalKey = "total:web";
      const appDailyKey = `daily:app:${today}`;
      const appTotalKey = "total:app";
      const onlineKey = "online_sessions";

      const [
        rawWebDaily,
        rawWebTotal,
        rawAppDaily,
        rawAppTotal,
        rawLegacyDaily,
        rawLegacyTotal,
        rawOnline,
      ] = await Promise.all([
        env.VISIT_STATS.get(webDailyKey),
        env.VISIT_STATS.get(webTotalKey),
        env.VISIT_STATS.get(appDailyKey),
        env.VISIT_STATS.get(appTotalKey),
        env.VISIT_STATS.get(legacyDailyKey),
        env.VISIT_STATS.get(legacyTotalKey),
        env.VISIT_STATS.get(onlineKey),
      ]);

      // Seamlessly seed Web counters from legacy keys so historical Web stats are preserved
      let webDaily = parseInt(rawWebDaily ?? rawLegacyDaily ?? "0", 10) || 0;
      let webTotal = parseInt(rawWebTotal ?? rawLegacyTotal ?? "0", 10) || 0;
      let appDaily = parseInt(rawAppDaily || "0", 10) || 0;
      let appTotal = parseInt(rawAppTotal || "0", 10) || 0;

      const parsedOnline = parseOnlineSessions(rawOnline);
      const { clean: onlineSessions, pruned } = pruneOnlineSessions(parsedOnline, nowSec);

      const writes = [];
      let onlineDirty = pruned;

      if (action === "hit") {
        if (platform === "app") {
          appDaily += 1;
          appTotal += 1;
          writes.push(
            env.VISIT_STATS.put(appDailyKey, String(appDaily), { expirationTtl: 60 * 60 * 24 * 90 }),
            env.VISIT_STATS.put(appTotalKey, String(appTotal))
          );
        } else {
          webDaily += 1;
          webTotal += 1;
          writes.push(
            env.VISIT_STATS.put(webDailyKey, String(webDaily), { expirationTtl: 60 * 60 * 24 * 90 }),
            env.VISIT_STATS.put(webTotalKey, String(webTotal))
          );
        }
      }

      if ((action === "hit" || action === "ping") && clientId) {
        const prevTs = onlineSessions[platform][clientId] || 0;
        if (action === "hit" || prevTs === 0 || nowSec - prevTs >= PING_WRITE_THROTTLE_SEC) {
          onlineSessions[platform][clientId] = nowSec;
          onlineDirty = true;
        }
      }

      if (onlineDirty && (action === "hit" || action === "ping")) {
        writes.push(
          env.VISIT_STATS.put(onlineKey, JSON.stringify(onlineSessions), {
            expirationTtl: 60 * 60,
          })
        );
      }

      if (writes.length > 0) {
        await Promise.all(writes);
      }

      const webOnline = Object.keys(onlineSessions.web).length;
      const appOnline = Object.keys(onlineSessions.app).length;

      return new Response(
        JSON.stringify({
          date: today,
          daily: webDaily + appDaily,
          total: webTotal + appTotal,
          webDaily,
          webTotal,
          appDaily,
          appTotal,
          online: webOnline + appOnline,
          webOnline,
          appOnline,
          onlineWindowSec: ONLINE_WINDOW_SEC,
        }),
        { status: 200, headers: jsonHeaders }
      );
    }

    // 2. Gemini AI Stock Diagnosis Proxy (POST /ai-diagnose)
    if (reqUrl.pathname === "/ai-diagnose" || reqUrl.pathname === "/ai-diagnose/") {
      const jsonHeaders = {
        ...CORS_HEADERS,
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "no-store",
      };

      if (request.method !== "POST") {
        return new Response(
          JSON.stringify({ error: "Method Not Allowed (use POST)" }),
          { status: 405, headers: jsonHeaders }
        );
      }

      const headerKey = (request.headers.get("X-Gemini-Api-Key") || "").trim();
      const serverKey = (env && env.GEMINI_API_KEY ? String(env.GEMINI_API_KEY) : "").trim();
      const apiKey = headerKey || serverKey;

      if (!apiKey) {
        return new Response(
          JSON.stringify({
            error: "尚未設定 Gemini API Key。請在 App／網頁設定頁輸入個人免費 Google AI Studio Key，或在 Cloudflare Worker 綁定 GEMINI_API_KEY Secret。",
            code: "NO_API_KEY",
          }),
          { status: 200, headers: jsonHeaders }
        );
      }

      let payload;
      try {
        payload = await request.json();
      } catch {
        return new Response(
          JSON.stringify({ error: "無效的 JSON 請求內容" }),
          { status: 400, headers: jsonHeaders }
        );
      }

      const requestedModel = String(payload?.model || "gemini-4-hydrogen").trim();
      const model = /^gemini-[a-z0-9.-]{2,40}$/i.test(requestedModel)
        ? requestedModel
        : "gemini-4-hydrogen";
      const prompt = String(payload?.prompt || "").trim();

      if (!prompt) {
        return new Response(
          JSON.stringify({ error: "缺少診斷提示詞內容" }),
          { status: 400, headers: jsonHeaders }
        );
      }
      if (prompt.length > 16000) {
        return new Response(
          JSON.stringify({ error: "診斷資料過長，請稍後再試" }),
          { status: 400, headers: jsonHeaders }
        );
      }

      const geminiUrl = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`;
      const buildGenerationConfig = (withThinking) => {
        const cfg = {
          temperature: 0.35,
          maxOutputTokens: withThinking ? 3072 : 4096,
          responseMimeType: "application/json",
        };
        if (withThinking) {
          const lower = model.toLowerCase();
          if (lower.startsWith("gemini-3") || lower.startsWith("gemini-4")) {
            cfg.thinkingConfig = { thinkingLevel: "low", includeThoughts: false };
          } else if (lower.startsWith("gemini-2.5")) {
            cfg.thinkingConfig = {
              thinkingBudget: lower.includes("pro") ? 512 : 0,
              includeThoughts: false,
            };
          }
        }
        return cfg;
      };

      const callGemini = async (withThinking) =>
        fetch(geminiUrl, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "x-goog-api-key": apiKey,
          },
          body: JSON.stringify({
            contents: [{ role: "user", parts: [{ text: prompt }] }],
            generationConfig: buildGenerationConfig(withThinking),
          }),
        });

      let geminiResp = await callGemini(true);
      let respText = await geminiResp.text();
      if (geminiResp.status === 400 && /thinking/i.test(respText)) {
        geminiResp = await callGemini(false);
        respText = await geminiResp.text();
      }
      return new Response(respText, {
        status: geminiResp.status,
        headers: jsonHeaders,
      });
    }

    // 3. CORS Proxy (?url=...)
    const targetUrl = reqUrl.searchParams.get("url");
    if (!targetUrl) {
      return new Response("Missing url parameter", {
        status: 400,
        headers: CORS_HEADERS,
      });
    }

    const isSecEdgar = /^https:\/\/(www\.|data\.)?sec\.gov\//i.test(targetUrl);
    const resp = await fetch(targetUrl, {
      headers: {
        "User-Agent": isSecEdgar
          ? "StockPricePredApp/1.0 (tendchen@github.com)"
          : "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
      },
    });

    const newHeaders = new Headers(resp.headers);
    Object.entries(CORS_HEADERS).forEach(([k, v]) => newHeaders.set(k, v));

    return new Response(resp.body, {
      status: resp.status,
      headers: newHeaders,
    });
  },
};
