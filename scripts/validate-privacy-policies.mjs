import fs from 'node:fs';
import path from 'node:path';
import http from 'node:http';

const ROOT = process.cwd();
const CATALOG_PATH = path.join(ROOT, 'app', 'src', 'main', 'assets', 'apps_config.json');
const PUBLIC_DIR = path.join(ROOT, 'public');
const PRIVACY_DIR = path.join(PUBLIC_DIR, 'privacy');
const CSV_PATH = path.join(ROOT, 'docs', 'privacy-policy-urls-264.csv');
const REGISTRY_PATH = path.join(ROOT, 'config', 'privacy-policy-registry.json');
const SYNC_SCRIPT_PATH = path.join(PUBLIC_DIR, 'privacy-policy-sync.js');
const FIREBASE_CONFIG_PATH = path.join(ROOT, 'firebase.json');
const APP_SCREEN_PATH = path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'example', 'ui', 'screens', 'PrivacyTermsScreen.kt');
const URL_HELPER_PATH = path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'example', 'util', 'PrivacyPolicyUrls.kt');
const BASE_URL = 'https://privacy.learning-academy.in/privacy';

const FORBIDDEN_MARKERS = ['[Insert', 'TODO', 'FIXME', '{{', 'razorpay', 'cashfree', 'urdu'];
const escapeHtml = (value) => String(value)
  .replace(/&/g, '&amp;')
  .replace(/</g, '&lt;')
  .replace(/>/g, '&gt;')
  .replace(/"/g, '&quot;')
  .replace(/'/g, '&#39;');
const REQUIRED_SECTIONS = [
  'Information Collection and Categories of Personal Data',
  'Account Registration and Authentication',
  'Data Usage and Processing Purposes',
  'Google Play Billing and Subscription Information',
  'Advertising, Google AdMob, and Advertising Identifiers',
  'Cookies, Analytics, and Tracking Technologies',
  'Data Storage, Security, and Encryption',
  'Firebase, Cloudflare, and Other Service Providers',
  'Data Sharing and Disclosure',
  'Data Retention and Secure Deletion',
  'User Rights, Access, Correction, and Deletion Requests',
  "Children's Privacy",
  'International Data Transfers',
  'Data Breach Management',
  'Legal Compliance and Regulatory Requirements',
  'Policy Updates',
  'Contact Information'
];

const catalog = JSON.parse(fs.readFileSync(CATALOG_PATH, 'utf8'));
const registry = JSON.parse(fs.readFileSync(REGISTRY_PATH, 'utf8'));
const firebaseConfig = JSON.parse(fs.readFileSync(FIREBASE_CONFIG_PATH, 'utf8'));
const appScreenSource = fs.readFileSync(APP_SCREEN_PATH, 'utf8');
const urlHelperSource = fs.readFileSync(URL_HELPER_PATH, 'utf8');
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
if (registry.totalApps !== catalog.length || registry.apps.length !== catalog.length) {
  errors.push(`Registry app count does not match the catalog (${registry.apps.length} vs ${catalog.length})`);
}
if (!fs.existsSync(SYNC_SCRIPT_PATH)) errors.push('Missing public privacy-policy synchronization script');
if (!firebaseConfig.hosting?.rewrites?.some((rewrite) =>
  rewrite.source === '/api/privacy-policy-overrides/**' &&
  rewrite.function?.functionId === 'getPrivacyPolicyOverride'
)) {
  errors.push('Firebase Hosting is missing the published-policy override endpoint rewrite');
}
if (
  !appScreenSource.includes('PrivacyPolicyUrls.forApp(config.appId)') ||
  !appScreenSource.includes('PublishedPrivacyPolicyView') ||
  !appScreenSource.includes('loadUrl(url)')
) {
  errors.push('In-app Privacy Policy is not loading the app-specific hosted policy page');
}
if (!urlHelperSource.includes(`const val BASE_URL = "${BASE_URL}"`)) {
  errors.push('In-app Privacy Policy URL helper does not use the published policy base URL');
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
let matchingPolicyUrls = 0;
let policiesWithAllSections = 0;
const seenUrls = new Set();
const registryById = new Map(registry.apps.map((app) => [app.appId, app]));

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
    const registryEntry = registryById.get(app.id);
    if (!registryEntry) {
      errors.push(`${app.id}: missing from privacy policy registry`);
    } else if (
      registryEntry.appName !== app.name ||
      registryEntry.packageName !== app.package ||
      registryEntry.firebaseProjectId !== (app.firebaseProjectId || 'android-apps-001') ||
      registryEntry.privacyPolicyUrl !== canonicalUrl ||
      registryEntry.htmlFilePath !== `public/privacy/${app.id}/index.html`
    ) {
      errors.push(`${app.id}: registry app, package, URL, or HTML path does not match the catalog`);
    } else {
      matchingPolicyUrls += 1;
    }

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
    if (!html.includes('Cloudflare Workers and R2')) errors.push(`${app.id}: missing Cloudflare disclosure`);
    if (!html.includes('Google Play Billing')) errors.push(`${app.id}: missing Play Billing disclosure`);
    if (!html.includes('Google Mobile Ads')) errors.push(`${app.id}: missing AdMob disclosure`);
    if (!html.includes('Account deletion')) errors.push(`${app.id}: missing account-deletion section`);
    if (!html.includes('sobhadhanaraju0@gmail.com')) errors.push(`${app.id}: missing privacy email`);
    if (!html.includes('viewport')) errors.push(`${app.id}: missing mobile viewport meta`);
    if (!html.includes(`<meta name="learning-academy-app-id" content="${app.id}" />`)) {
      errors.push(`${app.id}: page app ID does not match the catalog`);
    }
    if (!html.includes(`<title>Privacy Policy | ${escapeHtml(app.name)} | Learning Academy</title>`)) {
      errors.push(`${app.id}: page title does not match the catalog app name`);
    }
    if (!html.includes('<script src="/privacy-policy-sync.js" defer></script>')) {
      errors.push(`${app.id}: missing dynamic policy synchronization script`);
    }

    const missingSections = REQUIRED_SECTIONS.filter((heading) => !html.includes(heading));
    if (missingSections.length > 0) {
      errors.push(`${app.id}: missing required sections: ${missingSections.join(', ')}`);
    } else {
      policiesWithAllSections += 1;
    }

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
  matchingPolicyUrls,
  policiesWithAllSections,
  inAppPolicyUrlSource: 'same canonical URL rendered by the in-app WebView and public browser',
  csvRowsExcludingHeader: Math.max(0, csvLines.length - 1),
  errorsCount: errors.length,
  sampleErrors: errors.slice(0, 20)
};

console.log(JSON.stringify(summary, null, 2));
if (errors.length > 0) process.exit(1);
