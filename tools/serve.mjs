// A tiny static server for trying the site locally (the service worker and the web manifest need http, not file://).
// Usage: node tools/serve.mjs [port]      then open http://localhost:8123/ (the default port)
// Other tools import serve() to load the pages over http (ES modules do not run from file://).
import http from 'node:http';
import { readFile } from 'node:fs';
import { extname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(fileURLToPath(new URL('../interactive', import.meta.url)));
const types = {
  '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8', '.json': 'application/json',
  '.webmanifest': 'application/manifest+json', '.svg': 'image/svg+xml', '.md': 'text/plain; charset=utf-8'
};
/** Serves interactive/ on `port` (0 picks a free one); resolves to the listening server. */
export function serve(port) {
  const server = http.createServer((req, res) => {
    let p = decodeURIComponent(req.url.split('?')[0]);
    if (p.endsWith('/')) p += 'index.html';
    const f = join(root, p);
    if (!f.startsWith(root)) { res.writeHead(403); return res.end(); }
    readFile(f, (e, d) => {
      if (e) { res.writeHead(404); return res.end('not found'); }
      res.writeHead(200, { 'Content-Type': types[extname(f)] || 'application/octet-stream', 'Cache-Control': 'no-cache' });
      res.end(d);
    });
  });
  return new Promise((ok) => server.listen(port, () => ok(server)));
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const server = await serve(+process.argv[2] || 8123);
  console.log(`serving ${root} on http://localhost:${server.address().port}/`);
}
