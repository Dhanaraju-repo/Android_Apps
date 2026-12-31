import fs from 'node:fs';
import path from 'node:path';
import { classifyAdMobEntry, validateAdMobId } from './admob-config-status.mjs';

const ROOT = process.cwd();
const CATALOG_PATH = path.join(ROOT, 'app', 'src', 'main', 'assets', 'apps_config.json');
const REGISTRY_PATH = path.join(ROOT, 'app', 'admob-configs', 'admob_registry.json');
const MIRRORED_REGISTRY_PATH = path.join(ROOT, 'config', 'admob', 'admob-registry.json');
const REPORT_DIR = path.join(ROOT, 'app', 'build', 'reports');
const CSV_PATH = path.join(REPORT_DIR, 'admob-audit-report.csv');
const APP_ADS_PATH = path.join(ROOT, 'docs', 'app-ads.txt');

const EXPECTED_APP_COUNT = 264;
const DEMO_PUB_DIGITS = '3940256099942544';
const PUB_RE = /^pub-(\d{16})$/;
const UNIT_FIELDS = ['bannerUnitId', 'interstitialUnitId', 'rewardedUnitId', 'nativeUnitId', 'appOpenUnitId'];
const REQUIRED_FIELDS = ['admobAppId', 'interstitialUnitId', 'rewardedUnitId'];

function csvCell(value) {
  const s = String(value ?? '');
  return `"${s.replace(/"/g, '""')}"`;
}

const catalog = JSON.parse(fs.readFileSync(CATALOG_PATH, 'utf8'));
const registryText = fs.readFileSync(REGISTRY_PATH, 'utf8');
const registry = JSON.parse(fs.readFileSync(REGISTRY_PATH, 'utf8'));
const mirroredRegistryText = fs.readFileSync(MIRRORED_REGISTRY_PATH, 'utf8');
const apps = Array.isArray(registry.apps) ? registry.apps : [];
const errors = [];
const warnings = [];

if (registryText !== mirroredRegistryText) {
  errors.push('Primary and mirrored AdMob registry files differ');
}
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
const registryStatusCounts = {};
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
    const err = validateAdMobId(appId, true, expectedPubDigits);
    if (err) errors.push(`${id}: admobAppId invalid (${err})`);
    appIdOwners.set(appId, [...(appIdOwners.get(appId) || []), id]);
  }
  if (app.adsEnabled) {
    if (!appId) errors.push(`${id}: adsEnabled=true but admobAppId is blank`);
  }

  for (const field of UNIT_FIELDS) {
    const unit = String(app[field] || '').trim();
    if (!unit) continue;
    totalUnitIds += 1;
    const err = validateAdMobId(unit, false, expectedPubDigits);
    if (err) errors.push(`${id}: ${field} invalid (${err})`);
    unitIdOwners.set(unit, [...(unitIdOwners.get(unit) || []), `${id}:${field}`]);
  }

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

const duplicateIds = new Set([
  ...[...appIdOwners.entries(), ...unitIdOwners.entries()]
    .filter(([, owners]) => owners.length > 1)
    .map(([value]) => value)
]);
const registrationStatusCounts = {};
const adsStatusCounts = { ADS_ENABLED: 0, ADS_DISABLED: 0 };
const classifications = new Map();
let configuredApps = 0;
let totalAppIds = 0;
let totalRequiredIds = 0;

for (const app of apps) {
  const id = String(app.id || '').trim();
  const classification = classifyAdMobEntry(app, expectedPubDigits, duplicateIds);
  if (!pubMatch) {
    classification.registrationStatus = 'PARTIAL';
    classification.invalidRequiredIds.push({
      field: 'publisherId',
      reason: 'invalid central publisher ID'
    });
  }
  classifications.set(id, classification);
  const storedStatus = String(app.status || 'UNKNOWN');
  if (storedStatus !== classification.registrationStatus) {
    errors.push(
      `${id}: stored status ${storedStatus} does not match required-ID status ${classification.registrationStatus}`
    );
  }
  registrationStatusCounts[classification.registrationStatus] =
    (registrationStatusCounts[classification.registrationStatus] || 0) + 1;
  registryStatusCounts[storedStatus] = (registryStatusCounts[storedStatus] || 0) + 1;
  adsStatusCounts[classification.adsStatus] += 1;
  if (classification.registrationStatus === 'CONFIGURED') configuredApps += 1;
  if (String(app.admobAppId || '').trim()) totalAppIds += 1;
  totalRequiredIds += REQUIRED_FIELDS.filter((field) => String(app[field] || '').trim()).length;

  for (const field of classification.missingRequiredIds) {
    errors.push(`${id}: required ${field} is missing`);
  }
  for (const { field, reason } of classification.invalidRequiredIds) {
    errors.push(`${id}: required ${field} is invalid (${reason})`);
  }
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
  'registration_status',
  'ads_status',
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
  const classification = classifications.get(app.id);
  const configuredCount = UNIT_FIELDS.filter((f) => String(app[f] || '').trim().length > 0).length;
  rows.push(
    [
      app.id,
      app.name,
      app.package,
      app.firebaseProjectId,
      classification.registrationStatus,
      classification.adsStatus,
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
      registrationStatusCounts,
      adsStatusCounts,
      registryStatusCounts,
      configuredApps,
      adsEnabledApps: adsStatusCounts.ADS_ENABLED,
      adsDisabledApps: adsStatusCounts.ADS_DISABLED,
      totalAppIds,
      totalUnitIds,
      totalRequiredIds,
      reportCsv: path.relative(ROOT, CSV_PATH),
      warnings,
      errors
    },
    null,
    2
  )
);

if (errors.length > 0) process.exit(1);
