const http = require('http');
const fs = require('fs');
const path = require('path');
const https = require('https');

const distDir = path.join(__dirname, 'app/build/dist/wasmJs/developmentExecutable');
const webpackDir = path.join(__dirname, 'app/build/kotlin-webpack/wasmJs/developmentExecutable');
const compileSyncDir = path.join(__dirname, 'app/build/compileSync/wasmJs/main/developmentExecutable/kotlin');
const skikoDir = path.join(__dirname, 'app/build/compose/skiko-for-web-runtime');
const resDir = path.join(__dirname, 'app/src/wasmJsMain/resources');

const mimeTypes = {
    '.html': 'text/html; charset=utf-8',
    '.js': 'application/javascript',
    '.mjs': 'application/javascript',
    '.wasm': 'application/wasm',
    '.ttf': 'font/ttf',
    '.otf': 'font/otf',
    '.css': 'text/css',
    '.json': 'application/json'
};

function findWasmFile(reqPath) {
    const cleanName = path.basename(reqPath).toLowerCase();
    const searchDirs = [distDir, webpackDir, compileSyncDir, skikoDir];
    for (const dir of searchDirs) {
        if (fs.existsSync(dir)) {
            const files = fs.readdirSync(dir);
            const exact = files.find(f => f.toLowerCase() === cleanName);
            if (exact) return path.join(dir, exact);
        }
    }
    for (const dir of searchDirs) {
        if (fs.existsSync(dir)) {
            const files = fs.readdirSync(dir);
            const partial = files.find(f => f.endsWith('.wasm') && (cleanName.includes(f.toLowerCase().replace('.wasm','')) || f.toLowerCase().includes(cleanName.replace('.wasm',''))));
            if (partial) return path.join(dir, partial);
        }
    }
    return null;
}

const server = http.createServer((req, res) => {
    console.log('REQ:', req.method, req.url);

    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', '*');
    res.setHeader('Cache-Control', 'no-store, no-cache, must-revalidate, proxy-revalidate');
    res.setHeader('Pragma', 'no-cache');
    res.setHeader('Expires', '0');

    if (req.method === 'OPTIONS') {
        res.writeHead(204);
        res.end();
        return;
    }

    if (req.url.startsWith('/api/yahoo/')) {
        const targetUrl = 'https://query2.finance.yahoo.com/' + req.url.substring(11);
        https.get(targetUrl, { headers: { 'User-Agent': 'Mozilla/5.0' } }, (proxyRes) => {
            res.writeHead(proxyRes.statusCode, { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*' });
            proxyRes.pipe(res);
        }).on('error', (err) => {
            console.error('Yahoo proxy error:', err);
            res.writeHead(500);
            res.end();
        });
        return;
    }

    if (req.url.startsWith('/api/twse/')) {
        const targetUrl = 'https://mis.twse.com.tw/' + req.url.substring(10);
        https.get(targetUrl, { headers: { 'User-Agent': 'Mozilla/5.0' } }, (proxyRes) => {
            res.writeHead(proxyRes.statusCode, { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*' });
            proxyRes.pipe(res);
        }).on('error', (err) => {
            console.error('TWSE proxy error:', err);
            res.writeHead(500);
            res.end();
        });
        return;
    }

    if (req.url.startsWith('/api/openapi_twse/')) {
        const targetUrl = 'https://openapi.twse.com.tw/' + req.url.substring(18);
        https.get(targetUrl, { headers: { 'User-Agent': 'Mozilla/5.0' } }, (proxyRes) => {
            res.writeHead(proxyRes.statusCode, { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*' });
            proxyRes.pipe(res);
        }).on('error', (err) => {
            console.error('TWSE OpenAPI proxy error:', err);
            res.writeHead(500);
            res.end();
        });
        return;
    }

    if (req.url.startsWith('/api/tpex/')) {
        const targetUrl = 'https://www.tpex.org.tw/' + req.url.substring(10);
        https.get(targetUrl, { headers: { 'User-Agent': 'Mozilla/5.0' } }, (proxyRes) => {
            res.writeHead(proxyRes.statusCode, { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*' });
            proxyRes.pipe(res);
        }).on('error', (err) => {
            console.error('TPEX proxy error:', err);
            res.writeHead(500);
            res.end();
        });
        return;
    }

    let reqPath = req.url.split('?')[0];
    if (reqPath === '/') reqPath = '/index.html';

    if (reqPath.startsWith('/kotlin/')) {
        reqPath = reqPath.substring(7);
    }

    if (reqPath.endsWith('.map') || reqPath.includes('devtools')) {
        res.writeHead(204);
        res.end();
        return;
    }

    let filePath = path.join(distDir, reqPath.trimStart('/'));

    if (reqPath.endsWith('.wasm')) {
        const wasmPath = findWasmFile(reqPath);
        if (wasmPath && fs.existsSync(wasmPath)) {
            const data = fs.readFileSync(wasmPath);
            res.writeHead(200, { 'Content-Type': 'application/wasm' });
            res.end(data);
            return;
        }
    }

    fs.readFile(filePath, (err, data) => {
        if (err) {
            const subPath = path.join(distDir, 'composeResources', reqPath.trimStart('/'));
            fs.readFile(subPath, (err2, data2) => {
                if (err2) {
                    console.error('404 Not Found:', req.url, '->', filePath);
                    res.writeHead(404);
                    res.end('Not Found');
                } else {
                    const ext = path.extname(subPath).toLowerCase();
                    res.writeHead(200, { 'Content-Type': mimeTypes[ext] || 'application/octet-stream' });
                    res.end(data2);
                }
            });
        } else {
            const ext = path.extname(filePath).toLowerCase();
            res.writeHead(200, { 'Content-Type': mimeTypes[ext] || 'application/octet-stream' });
            res.end(data);
        }
    });
});

server.listen(8080, '127.0.0.1', () => {
    console.log('Server listening at http://127.0.0.1:8080/');
});
