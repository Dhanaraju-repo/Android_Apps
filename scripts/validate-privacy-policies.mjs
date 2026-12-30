import fs from 'node:fs';
import path from 'node:path';
import http from 'node:http';

const ROOT = process.cwd();
const CATALOG_PATH = path.join(ROOT, 'app', 'src', 'main', 'assets', 'apps_config.json');
const PUBLIC_DIR = path.join(ROOT, 'public');
const PRIVACY_DIR = path.join(PUBLIC_DIR, 'privacy');
const CSV_PATH = path.join(ROOT, 'docs', 'privacy-policy-urls-264.csv');
const BASE_URL = 'https://privacy.learning-academy.in/privacy';

const FORBIDDEN_MARKERS = ['[Insert', 'TODO', 'FIXME', '{{', 'razorpay', 'cashfree', 'urdu'];

const catalog = JSON.parse(fs.readFileSync(CATALOG_PATH, 'utf8'));
const errors = [];

if (catalog.length !== 264) {
  errors.push(`Expected 264 catalog apps, found ${catalog.length}`);
}
if (!fs.existsSync(CSV_PATH)) {
  errors.push(`Missing CSV: ${CSV_PATH}`);
}

const csvLines = fs.existsSync(CSV_PATH)
  ? fs.readFileSync(CSV_PATH, 'utf8').trim().split(/\r?\n/)
  : [];
if (csvLines.length !== 265) {
  errors.push(`Expected 265 CSV lines (header + 264 apps), found ${csvLines.length}`);
}

// Start a local HTTP server mimicking cleanUrls static serving for /privacy/{appId}
const server = http.createServer((req, res) => {
  const reqUrl = new URL(req.url || '/', 'http://127.0.0.1');
  const cleanPath = reqUrl.pathname.replace(/\/+$/, '') || '/';
  let targetFile = path.join(PUBLIC_DIR, cleanPath, 'index.html');
  if (!fs.existsSync(targetFile)) {
    targetFile = path.join(PUBLIC_DIR, cleanPath);
  }
  if (fs.existsSync(targetFile) && fs.statSync(targetFile).isFile()) {
    res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
    fs.createReadStream(targetFile).pipe(res);
  } else {
    res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
    res.end('Not Found');
  }
});

await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve));
const { port } = server.address();
const baseLocal = `http://127.0.0.1:${port}`;

let http200Count = 0;
let http404Count = 0;
const seenUrls = new Set();

try {
  // Verify directory page /privacy
  const dirRes = await fetch(`${baseLocal}/privacy`);
  if (dirRes.status !== 200) {
    errors.push(`/privacy directory returned HTTP ${dirRes.status}`);
  } else {
    const dirHtml = await dirRes.text();
    if (!dirHtml.includes('Learning Academy — Privacy Policy Directory')) {
      errors.push('/privacy directory missing expected heading');
    }
  }

  for (const app of catalog) {
    const canonicalUrl = `${BASE_URL}/${app.id}`;
    if (seenUrls.has(canonicalUrl)) {
      errors.push(`Duplicate Privacy Policy URL: ${canonicalUrl}`);
    }
    seenUrls.add(canonicalUrl);

    const res = await fetch(`${baseLocal}/privacy/${app.id}`);
    if (res.status === 200) {
      http200Count += 1;
    } else {
      http404Count += 1;
      errors.push(`/privacy/${app.id} returned HTTP ${res.status}`);
      continue;
    }

    const ct = res.headers.get('content-type') || '';
    if (!ct.includes('text/html')) {
      errors.push(`/privacy/${app.id} returned unexpected content-type: ${ct}`);
    }

    const html = await res.text();
    if (!html.startsWith('<!DOCTYPE html>')) errors.push(`${app.id}: missing DOCTYPE`);
    if (!html.includes(`<link rel="canonical" href="${canonicalUrl}" />`)) {
      errors.push(`${app.id}: canonical URL mismatch`);
    }
    if (!html.includes(app.package)) errors.push(`${app.id}: missing package name ${app.package}`);
    if (!html.includes('Firebase Authentication')) errors.push(`${app.id}: missing Firebase Auth disclosure`);
    if (!html.includes('Cloud Firestore')) errors.push(`${app.id}: missing Firestore disclosure`);
    if (!html.includes('Cloudflare Workers &amp; R2')) errors.push(`${app.id}: missing Cloudflare disclosure`);
    if (!html.includes('Google Play Billing')) errors.push(`${app.id}: missing Play Billing disclosure`);
    if (!html.includes('Google Mobile Ads (AdMob')) errors.push(`${app.id}: missing AdMob disclosure`);
    if (!html.includes('Account Deletion')) errors.push(`${app.id}: missing Account Deletion section`);
    if (!html.includes('sobhadhanaraju0@gmail.com')) errors.push(`${app.id}: missing privacy email`);
    if (!html.includes('viewport')) errors.push(`${app.id}: missing mobile viewport meta`);

    const lower = html.toLowerCase();
    for (const bad of FORBIDDEN_MARKERS) {
      if (lower.includes(bad.toLowerCase())) {
        errors.push(`${app.id}: contains forbidden marker "${bad}"`);
      }
    }
  }
} finally {
  server.close();
}

const summary = {
  result: errors.length === 0 ? 'PASS' : 'FAIL',
  catalogApps: catalog.length,
  uniqueUrls: seenUrls.size,
  http200Count,
  http404Count,
  csvRowsExcludingHeader: Math.max(0, csvLines.length - 1),
  errorsCount: errors.length,
  sampleErrors: errors.slice(0, 20)
};

console.log(JSON.stringify(summary, null, 2));
if (errors.length > 0) process.exit(1);
