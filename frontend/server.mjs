import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const dist = path.join(path.dirname(fileURLToPath(import.meta.url)), "dist");
const port = process.env.PORT || 8080;
const backend = new URL(process.env.BACKEND_URL || "http://localhost:3000");
const types = { ".html": "text/html", ".js": "text/javascript", ".css": "text/css", ".svg": "image/svg+xml", ".json": "application/json", ".ico": "image/x-icon", ".png": "image/png" };

http.createServer((req, res) => {
  if (req.url.startsWith("/api")) {
    const proxy = http.request(
      { hostname: backend.hostname, port: backend.port || 80, path: req.url, method: req.method, headers: { ...req.headers, host: backend.host } },
      (r) => { res.writeHead(r.statusCode, r.headers); r.pipe(res); }
    );
    proxy.on("error", (e) => { console.error("proxy error", backend.href, e.code, e.message); res.writeHead(502); res.end("Backend unavailable"); });
    return req.pipe(proxy);
  }
  const pathname = decodeURIComponent(new URL(req.url, "http://x").pathname);
  let file = path.join(dist, pathname);
  if (!file.startsWith(dist) || !fs.existsSync(file) || fs.statSync(file).isDirectory()) file = path.join(dist, "index.html");
  res.writeHead(200, { "content-type": types[path.extname(file)] || "application/octet-stream" });
  fs.createReadStream(file).pipe(res);
}).listen(port, "0.0.0.0");
