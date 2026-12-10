const http = require('http');
const fs = require('fs');
const path = require('path');
const https = require('https');

const webpackDir = path.join(__dirname, 'app/build/kotlin-webpack/wasmJs/productionExecutable');
const resDir = path.join(__dirname, 'app/src/wasmJsMain/resources');

const mimeTypes = {
    '.html': 'text/html; charset=utf-8',
    '.js': 'application/javascript',
    '.wasm': 'application/wasm',
    '.ttf': 'font/ttf',
    '.otf': 'font/otf',
    '.css': 'text/css',
    '.json': 'application/json'
};

const server = http.createServer((req, res) => {
    console.log('REQ:', req.method, req.url);

    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, POST, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', '*');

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

    let reqPath = req.url.split('?')[0];
    if (reqPath === '/') reqPath = '/index.html';

    if (reqPath.endsWith('.map') || reqPath.includes('devtools')) {
        res.writeHead(204);
        res.end();
        return;
    }

    let filePath = reqPath === '/index.html' ? path.join(resDir, 'index.html') : path.join(webpackDir, reqPath.trimStart('/'));

    fs.readFile(filePath, (err, data) => {
        if (err) {
            let fallbackPath = path.join(webpackDir, reqPath.trimStart('/'));
            fs.readFile(fallbackPath, (err2, data2) => {
                if (err2) {
                    console.error('404 Not Found:', req.url);
                    res.writeHead(404);
                    res.end('Not Found');
                } else {
                    const ext = path.extname(fallbackPath).toLowerCase();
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

server.listen(8080, () => {
    console.log('Server listening at http://localhost:8080/');
});
