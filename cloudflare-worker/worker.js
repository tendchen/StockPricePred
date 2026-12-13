const CORS_HEADERS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, HEAD, POST, OPTIONS",
  "Access-Control-Allow-Headers": "*",
};

function getTaipeiDateStr() {
  const now = new Date(Date.now() + 8 * 60 * 60 * 1000);
  return now.toISOString().slice(0, 10);
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }

    const reqUrl = new URL(request.url);

    // 1. Web visitor counter API (/visit)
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
      const dailyKey = `daily:${today}`;
      const totalKey = "total";

      let daily = parseInt((await env.VISIT_STATS.get(dailyKey)) || "0", 10) || 0;
      let total = parseInt((await env.VISIT_STATS.get(totalKey)) || "0", 10) || 0;

      if (reqUrl.searchParams.get("action") === "hit") {
        daily += 1;
        total += 1;
        await Promise.all([
          env.VISIT_STATS.put(dailyKey, String(daily), { expirationTtl: 60 * 60 * 24 * 90 }),
          env.VISIT_STATS.put(totalKey, String(total)),
        ]);
      }

      return new Response(
        JSON.stringify({ date: today, daily, total }),
        { status: 200, headers: jsonHeaders }
      );
    }

    // 2. CORS Proxy (?url=...)
    const targetUrl = reqUrl.searchParams.get("url");
    if (!targetUrl) {
      return new Response("Missing url parameter", {
        status: 400,
        headers: CORS_HEADERS,
      });
    }

    const resp = await fetch(targetUrl, {
      headers: {
        "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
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
