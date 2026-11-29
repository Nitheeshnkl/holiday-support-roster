import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createPreviewRuntimeConfig } from './js/preview-config.js';

const frontendDir = path.dirname(fileURLToPath(import.meta.url));
const port = Number(process.env.PORT || 3000);
const backendUrl = process.env.BACKEND_URL || 'http://127.0.0.1:8080';

function getSandboxUrl() {
  if (process.env.ROSTER_PREVIEW_URL) return process.env.ROSTER_PREVIEW_URL;
  if (process.env.NODE_ENV === 'production') return '';

  const envFile = path.resolve(frontendDir, '../.env.development.local');
  if (!fs.existsSync(envFile)) return '';

  const line = fs.readFileSync(envFile, 'utf8').split(/\r?\n/)
    .find((entry) => entry.startsWith('ROSTER_PREVIEW_URL='));
  return line ? line.slice('ROSTER_PREVIEW_URL='.length).trim().replace(/^(?:\"(.*)\"|'(.*)')$/, '$1$2') : '';
}

const sandboxUrl = getSandboxUrl();

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.json': 'application/json; charset=utf-8',
};

const server = http.createServer((req, res) => {
  const reqUrl = req.url || '/';
  const reqPath = reqUrl.split('?')[0];

  if (reqPath.startsWith('/api/') || reqPath.startsWith('/actuator/')) {
    const backendTarget = new URL(reqUrl, backendUrl);
    const headers = { ...req.headers, host: backendTarget.host };
    const proxyReq = http.request(
      backendTarget,
      {
        method: req.method,
        headers,
      },
      (proxyRes) => {
        res.writeHead(proxyRes.statusCode, proxyRes.headers);
        proxyRes.pipe(res);
      }
    );
    proxyReq.on('error', (err) => {
      res.writeHead(502, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ error: 'Backend unavailable', details: err.message }));
    });
    req.pipe(proxyReq);
    return;
  }

  let filePath = path.join(frontendDir, reqPath === '/' ? 'index.html' : reqPath);
  if (!filePath.startsWith(frontendDir) || !fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
    filePath = path.join(frontendDir, 'index.html');
  }
  const ext = path.extname(filePath);
  res.writeHead(200, {
    'Content-Type': MIME_TYPES[ext] || 'application/octet-stream',
    'Cache-Control': 'no-store',
  });

  if (ext === '.html' && path.basename(filePath) === 'index.html') {
    const previewGrant = createPreviewRuntimeConfig({
      nodeEnv: process.env.NODE_ENV,
      sandboxUrl,
      requestHost: req.headers.host,
    });
    const html = fs.readFileSync(filePath, 'utf8');
    const previewScript = previewGrant
      ? `<script>window.__ROSTER_PREVIEW_CONFIG__=${JSON.stringify(previewGrant)};</script>`
      : '';
    res.end(html.replace('</head>', `${previewScript}</head>`));
    return;
  }

  fs.createReadStream(filePath).pipe(res);
});

server.listen(port, '0.0.0.0', () => {
  console.log(`Holiday Support Roster frontend preview server listening on port ${port}`);
  console.log(`Local mock-mode URL: http://localhost:${port}/?mock=1`);
});
