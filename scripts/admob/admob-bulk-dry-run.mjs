import fs from "node:fs";
import path from "node:path";

const registryPath = "app/admob-configs/admob_registry.json";
const outputPath = "reports/admob/admob-bulk-dry-run.json";

const registry = JSON.parse(fs.readFileSync(registryPath, "utf8"));
if (!Array.isArray(registry.apps) || registry.apps.length !== 264) {
  throw new Error("STOP: Expected exactly 264 apps in official registry.");
}

const apps = registry.apps;

function field(obj, keys) {
  for (const key of keys) {
    if (obj[key] !== undefined && obj[key] !== null && String(obj[key]).trim()) {
      return String(obj[key]).trim();
    }
  }
  return "";
}

const appNameKeys = ["name"];
const packageKeys = ["package"];
const appIdKeys = ["admobAppId"];
const interstitialKeys = ["interstitialUnitId"];
const rewardedKeys = ["rewardedUnitId"];

const appPlans = [];
const unitPlans = [];
const errors = [];

const normalizedPackages = new Map();
const normalizedNames = new Map();

for (const app of apps) {
  const name = field(app, appNameKeys);
  const packageName = field(app, packageKeys);

  if (!name || !packageName) {
    errors.push({
      name: name || "(missing)",
      issue: "Missing app name or Android package name",
      availableFields: Object.keys(app)
    });
    continue;
  }

  const normalizedName = name.toLowerCase().replace(/[^a-z0-9]/g, "");
  const normalizedPackage = packageName.toLowerCase();

  normalizedNames.set(normalizedName, (normalizedNames.get(normalizedName) || 0) + 1);
  normalizedPackages.set(normalizedPackage, (normalizedPackages.get(normalizedPackage) || 0) + 1);
}

for (const app of apps) {
  const name = field(app, appNameKeys);
  const packageName = field(app, packageKeys);
  if (!name || !packageName) continue;

  const appId = field(app, appIdKeys);
  const interstitialId = field(app, interstitialKeys);
  const rewardedId = field(app, rewardedKeys);

  const duplicateName = normalizedNames.get(name.toLowerCase().replace(/[^a-z0-9]/g, "")) > 1;
  const duplicatePackage = normalizedPackages.get(packageName.toLowerCase()) > 1;

  if (duplicateName || duplicatePackage) {
    errors.push({ name, packageName, issue: "Duplicate app name or package; manual review required" });
    continue;
  }

  if (!appId) {
    appPlans.push({ name, packageName, action: "CREATE_APP" });
  }

  if (!interstitialId) {
    unitPlans.push({
      appName: name,
      packageName,
      format: "INTERSTITIAL",
      action: "CREATE_AD_UNIT",
      dependsOnAppCreation: !appId
    });
  }

  if (!rewardedId) {
    unitPlans.push({
      appName: name,
      packageName,
      format: "REWARDED",
      action: "CREATE_AD_UNIT",
      dependsOnAppCreation: !appId
    });
  }
}

const report = {
  generatedAt: new Date().toISOString(),
  mode: "DRY_RUN_ONLY_NO_ADMOB_API_WRITES",
  publisherId: "pub-3955274649048436",
  registry: registryPath,
  totalApps: apps.length,
  existingAppIds: apps.filter(a => field(a, appIdKeys)).length,
  plannedAppCreations: appPlans.length,
  existingInterstitialIds: apps.filter(a => field(a, interstitialKeys)).length,
  plannedInterstitialUnits: unitPlans.filter(x => x.format === "INTERSTITIAL").length,
  existingRewardedIds: apps.filter(a => field(a, rewardedKeys)).length,
  plannedRewardedUnits: unitPlans.filter(x => x.format === "REWARDED").length,
  plannedAppCreationsList: appPlans,
  plannedAdUnitCreationsList: unitPlans,
  validationErrors: errors
};

fs.mkdirSync(path.dirname(outputPath), { recursive: true });
fs.writeFileSync(outputPath, JSON.stringify(report, null, 2), "utf8");

console.log("\n========== ADMOB BULK DRY RUN ==========");
console.log("Total Apps:", report.totalApps);
console.log("Existing App IDs:", report.existingAppIds);
console.log("Apps planned for creation:", report.plannedAppCreations);
console.log("Existing Interstitial IDs:", report.existingInterstitialIds);
console.log("Interstitial units planned:", report.plannedInterstitialUnits);
console.log("Existing Rewarded IDs:", report.existingRewardedIds);
console.log("Rewarded units planned:", report.plannedRewardedUnits);
console.log("Validation errors:", errors.length);
console.log("\nReport:", outputPath);
console.log("LIVE ADMOB RESOURCES CREATED: 0");
console.log("REGISTRY MODIFIED: NO");
console.log("========================================\n");

if (errors.length) {
  console.log("VALIDATION ERRORS:");
  console.log(JSON.stringify(errors, null, 2));
}

