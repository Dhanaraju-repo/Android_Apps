import fs from 'node:fs';
import path from 'node:path';

const ROOT = process.cwd();
const CATALOG_PATH = path.join(ROOT, 'app', 'src', 'main', 'assets', 'apps_config.json');
const REGISTRY_PATH = path.join(ROOT, 'app', 'admob-configs', 'admob_registry.json');
const REPORT_DIR = path.join(ROOT, 'app', 'build', 'reports');
const CSV_PATH = path.join(REPORT_DIR, 'admob-audit-report.csv');
const APP_ADS_PATH = path.join(ROOT, 'docs', 'app-ads.txt');

const EXPECTED_APP_COUNT = 264;
const DEMO_PUB_DIGITS = '3940256099942544';
const PUB_RE = /^pub-(\d{16})$/;
const APP_ID_RE = /^ca-app-pub-(\d{16})~(\d{10})$/;
const UNIT_ID_RE = /^ca-app-pub-(\d{16})\/(\d{10})$/;
const PLACEHOLDER_MARKERS = ['test', 'demo', 'example', 'placeholder', 'xxxx', 'sample', 'fake'];
const UNIT_FIELDS = ['bannerUnitId', 'interstitialUnitId', 'rewardedUnitId', 'nativeUnitId', 'appOpenUnitId'];

function csvCell(value) {
  const s = String(value ?? '');
  return `"${s.replace(/"/g, '""')}"`;
}

function validateId(value, isAppId, expectedPubDigits) {
  const trimmed = String(value ?? '').trim();
  if (!trimmed) return null;
  const lower = trimmed.toLowerCase();
  if (PLACEHOLDER_MARKERS.some((m) => lower.includes(m))) return 'contains placeholder marker';
  const match = (isAppId ? APP_ID_RE : UNIT_ID_RE).exec(trimmed);
  if (!match) return 'invalid format';
  const [, pubDigits, suffix] = match;
  if (pubDigits === DEMO_PUB_DIGITS) return 'uses Google demo publisher ID';
  if (/^0+$/.test(pubDigits) || /^0+$/.test(suffix) || suffix === '1234567890') return 'uses dummy/zero sequence';
  if (expectedPubDigits && pubDigits !== expectedPubDigits) {
    return `publisher ${pubDigits} does not match central publisher ${expectedPubDigits}`;
  }
  return null;
}

const catalog = JSON.parse(fs.readFileSync(CATALOG_PATH, 'utf8'));
const registry = JSON.parse(fs.readFileSync(REGISTRY_PATH, 'utf8'));
const apps = Array.isArray(registry.apps) ? registry.apps : [];
const errors = [];
const warnings = [];

if (catalog.length !== EXPECTED_APP_COUNT) {
  errors.push(`Expected ${EXPECTED_APP_COUNT} catalog apps, found ${catalog.length}`);
}
if (apps.length !== EXPECTED_APP_COUNT) {
  errors.push(`Expected ${EXPECTED_APP_COUNT} registry apps, found ${apps.length}`);
}

const pubMatch = PUB_RE.exec(String(registry.publisherId || '').trim());
if (!pubMatch) {
  errors.push(`Invalid central publisherId: ${registry.publisherId}`);
} else if (pubMatch[1] === DEMO_PUB_DIGITS) {
  errors.push('Central publisherId cannot be Google demo ID');
}
const expectedPubDigits = pubMatch ? pubMatch[1] : null;

const catById = new Map(catalog.map((c) => [c.id, c]));
const regById = new Map();
const appIdOwners = new Map();
const unitIdOwners = new Map();
const statusCounts = {};
let configuredApps = 0;
let totalUnitIds = 0;

for (const app of apps) {
  const id = String(app.id || '').trim();
  if (!id) {
    errors.push('Registry contains blank app id');
    continue;
  }
  if (regById.has(id)) {
    errors.push(`Duplicate registry app id: ${id}`);
  }
  regById.set(id, app);

  const cat = catById.get(id);
  if (!cat) {
    errors.push(`Registry contains unregistered app id: ${id}`);
  } else {
    if (cat.package !== app.package) {
      errors.push(`Package mismatch for ${id}: catalog=${cat.package}, registry=${app.package}`);
    }
    if (cat.firebaseProjectId !== app.firebaseProjectId) {
      errors.push(`Firebase project mismatch for ${id}: catalog=${cat.firebaseProjectId}, registry=${app.firebaseProjectId}`);
    }
  }

  const appId = String(app.admobAppId || '').trim();
  if (appId) {
    const err = validateId(appId, true, expectedPubDigits);
    if (err) errors.push(`${id}: admobAppId invalid (${err})`);
    appIdOwners.set(appId, [...(appIdOwners.get(appId) || []), id]);
  }
  if (app.adsEnabled) {
    if (!appId) errors.push(`${id}: adsEnabled=true but admobAppId is blank`);
    configuredApps += 1;
  }

  for (const field of UNIT_FIELDS) {
    const unit = String(app[field] || '').trim();
    if (!unit) continue;
    totalUnitIds += 1;
    const err = validateId(unit, false, expectedPubDigits);
    if (err) errors.push(`${id}: ${field} invalid (${err})`);
    unitIdOwners.set(unit, [...(unitIdOwners.get(unit) || []), `${id}:${field}`]);
  }

  const status = String(app.status || 'UNKNOWN');
  statusCounts[status] = (statusCounts[status] || 0) + 1;
}

for (const catId of catById.keys()) {
  if (!regById.has(catId)) errors.push(`Catalog app missing from AdMob registry: ${catId}`);
}
for (const [k, owners] of appIdOwners.entries()) {
  if (owners.length > 1) errors.push(`Duplicate admobAppId ${k}: ${owners.join(', ')}`);
}
for (const [k, owners] of unitIdOwners.entries()) {
  if (owners.length > 1) errors.push(`Duplicate ad unit ID ${k}: ${owners.join(', ')}`);
}

if (!fs.existsSync(APP_ADS_PATH)) {
  warnings.push('docs/app-ads.txt is missing');
} else if (expectedPubDigits) {
  const txt = fs.readFileSync(APP_ADS_PATH, 'utf8');
  if (!txt.includes(`pub-${expectedPubDigits}`)) {
    errors.push(`docs/app-ads.txt does not include pub-${expectedPubDigits}`);
  }
}

fs.mkdirSync(REPORT_DIR, { recursive: true });
const header = [
  'app_id',
  'app_name',
  'package_name',
  'firebase_project_id',
  'status',
  'ads_enabled',
  'admob_app_id',
  'banner_unit_id',
  'interstitial_unit_id',
  'rewarded_unit_id',
  'native_unit_id',
  'app_open_unit_id',
  'configured_formats_count',
  'notes'
];
const rows = [header.map(csvCell).join(',')];
for (const app of apps) {
  const configuredCount = UNIT_FIELDS.filter((f) => String(app[f] || '').trim().length > 0).length;
  rows.push(
    [
      app.id,
      app.name,
      app.package,
      app.firebaseProjectId,
      app.status,
      app.adsEnabled ? 'true' : 'false',
      app.admobAppId || '',
      app.bannerUnitId || '',
      app.interstitialUnitId || '',
      app.rewardedUnitId || '',
      app.nativeUnitId || '',
      app.appOpenUnitId || '',
      configuredCount,
      app.notes || ''
    ].map(csvCell).join(',')
  );
}
fs.writeFileSync(CSV_PATH, rows.join('\n') + '\n', 'utf8');

console.log(
  JSON.stringify(
    {
      result: errors.length === 0 ? 'PASS' : 'FAIL',
      catalogApps: catalog.length,
      registryApps: apps.length,
      publisherId: registry.publisherId,
      statusCounts,
      configuredApps,
      totalUnitIds,
      reportCsv: path.relative(ROOT, CSV_PATH),
      warnings,
      errors
    },
    null,
    2
  )
);

if (errors.length > 0) process.exit(1);
