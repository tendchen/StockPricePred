$listener = New-Object System.Net.HttpListener
$listener.Prefixes.Add("http://localhost:8080/")
$listener.Start()
Write-Host "Server running at http://localhost:8080/"

$distDir = (Get-Item "app/build/dist/wasmJs/productionExecutable").FullName

while ($listener.IsListening) {
    try {
        $context = $listener.GetContext()
        $request = $context.Request
        $response = $context.Response

        $rawUrl = $request.RawUrl

        if ($rawUrl.StartsWith("/api/yahoo/")) {
            $targetUrl = "https://query2.finance.yahoo.com/" + $rawUrl.Substring(11)
            $wc = New-Object System.Net.WebClient
            $wc.Headers.Add("User-Agent", "Mozilla/5.0")
            $data = $wc.DownloadData($targetUrl)
            $response.ContentType = "application/json"
            $response.AddHeader("Access-Control-Allow-Origin", "*")
            $response.OutputStream.Write($data, 0, $data.Length)
            $response.Close()
            continue
        }

        if ($rawUrl.StartsWith("/api/twse/")) {
            $targetUrl = "https://mis.twse.com.tw/" + $rawUrl.Substring(10)
            $wc = New-Object System.Net.WebClient
            $wc.Headers.Add("User-Agent", "Mozilla/5.0")
            $data = $wc.DownloadData($targetUrl)
            $response.ContentType = "application/json"
            $response.AddHeader("Access-Control-Allow-Origin", "*")
            $response.OutputStream.Write($data, 0, $data.Length)
            $response.Close()
            continue
        }

        $path = if ($rawUrl -eq "/" -or [string]::IsNullOrWhiteSpace($rawUrl)) { "/index.html" } else { $rawUrl.Split('?')[0] }
        $filePath = Join-Path $distDir $path.TrimStart('/')

        if (Test-Path $filePath) {
            $data = [System.IO.File]::ReadAllBytes($filePath)
            if ($filePath.EndsWith(".html")) { $response.ContentType = "text/html; charset=utf-8" }
            elseif ($filePath.EndsWith(".js")) { $response.ContentType = "application/javascript" }
            elseif ($filePath.EndsWith(".wasm")) { $response.ContentType = "application/wasm" }
            elseif ($filePath.EndsWith(".ttf")) { $response.ContentType = "font/ttf" }
            $response.AddHeader("Access-Control-Allow-Origin", "*")
            $response.OutputStream.Write($data, 0, $data.Length)
        } else {
            $response.StatusCode = 404
        }
        $response.Close()
    } catch {
        try { $context.Response.Close() } catch {}
    }
}
