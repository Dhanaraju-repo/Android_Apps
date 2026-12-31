import fs from "node:fs";

const registryPath = "app/admob-configs/admob_registry.json";
const auditPath = "reports/admob/admob-api-audit.json";

const registry = JSON.parse(fs.readFileSync(registryPath, "utf8"));
const audit = JSON.parse(fs.readFileSync(auditPath, "utf8"));

const normalize = s => String(s || "").toLowerCase().replace(/[^a-z0-9]/g, "");

if (registry.apps.length !== 264) {
  throw new Error("Expected exactly 264 registry apps.");
}

const updates = [];

for (const remote of audit.apps) {
  const displayName = remote.manualAppInfo?.displayName || "";

  const matches = registry.apps.filter(
    app => normalize(app.name) === normalize(displayName)
  );

  if (matches.length !== 1) {
    throw new Error(`App mapping conflict: ${displayName}`);
  }

  const app = matches[0];

  const units = audit.adUnits.filter(
    unit => unit.appId === remote.appId
  );

  const interstitial = units.filter(
    unit => unit.adFormat === "INTERSTITIAL"
  );

  const rewarded = units.filter(
    unit => unit.adFormat === "REWARDED"
  );

  if (interstitial.length !== 1 || rewarded.length !== 1) {
    throw new Error(`Ad unit mapping incomplete: ${displayName}`);
  }

  if (remote.appId.split("~")[0] !== `ca-app-pub-${registry.publisherId.replace("pub-", "")}`) {
    throw new Error(`Publisher mismatch: ${displayName}`);
  }

  const values = {
    admobAppId: remote.appId,
    interstitialUnitId: interstitial[0].adUnitId,
    rewardedUnitId: rewarded[0].adUnitId
  };

  for (const [key, value] of Object.entries(values)) {
    if (app[key] && app[key] !== value) {
      throw new Error(`Existing ID conflict: ${app.name} / ${key}`);
    }
  }

  updates.push({
    app,
    values
  });
}

if (updates.length !== 8) {
  throw new Error(`Expected 8 updates, found ${updates.length}`);
}

const backupPath =
  `${registryPath}.backup-${Date.now()}`;

fs.copyFileSync(registryPath, backupPath);

for (const { app, values } of updates) {
  Object.assign(app, values);
}

const json = JSON.stringify(registry, null, 2) + "\n";

fs.writeFileSync(registryPath, json, "utf8");

// Synchronize automation registry.
fs.writeFileSync(
  "config/admob/admob-registry.json",
  json,
  "utf8"
);

console.log("\nADMOB REGISTRY RECONCILIATION SUCCESS");
console.log("====================================");
console.log("Total Registry Apps:", registry.apps.length);
console.log("Apps Updated:", updates.length);
console.log("App IDs Preserved/Verified: 8");
console.log("Interstitial IDs: 8");
console.log("Rewarded IDs: 8");
console.log("Other 256 Apps: Unchanged");
console.log("Backup:", backupPath);
console.log("\nNo AdMob resources created or deleted.");
