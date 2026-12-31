import fs from "node:fs";
import path from "node:path";

const registryPath = "app/admob-configs/admob_registry.json";
const auditPath = "reports/admob/admob-api-audit.json";
const outputPath = "reports/admob/admob-reconciliation.json";

const registry = JSON.parse(
  fs.readFileSync(registryPath, "utf8")
);

const audit = JSON.parse(
  fs.readFileSync(auditPath, "utf8")
);

const apps = registry.apps;
const remoteApps = audit.apps || [];
const remoteUnits = audit.adUnits || [];

const results = apps.map(app => {
  const existing = remoteApps.filter(remote =>
    remote.appId === app.admobAppId && app.admobAppId
  );

  const nameMatches = remoteApps.filter(remote => {
    const name =
      remote.manualAppInfo?.displayName ||
      remote.linkedAppInfo?.displayName || "";

    return name.trim().toLowerCase() ===
      app.name.trim().toLowerCase();
  });

  return {
    appId: app.id,
    appName: app.name,
    packageName: app.package,
    firebaseProjectId: app.firebaseProjectId,

    registryAppId: app.admobAppId || "",
    exactIdMatch: existing.length > 0,

    possibleNameMatches: nameMatches.map(remote => ({
      appId: remote.appId,
      resourceName: remote.name,
      displayName:
        remote.manualAppInfo?.displayName ||
        remote.linkedAppInfo?.displayName || ""
    })),

    registryUnits: {
      banner: app.bannerUnitId || "",
      interstitial: app.interstitialUnitId || "",
      rewarded: app.rewardedUnitId || "",
      native: app.nativeUnitId || "",
      appOpen: app.appOpenUnitId || ""
    }
  };
});

const report = {
  generatedAt: new Date().toISOString(),
  publisherId: registry.publisherId,

  registryTotal: apps.length,
  remoteAdmobApps: remoteApps.length,
  remoteAdUnits: remoteUnits.length,

  exactAppIdMatches: results.filter(x => x.exactIdMatch).length,

  appsWithoutRegistryAppId:
    results.filter(x => !x.registryAppId).length,

  appsWithPossibleNameMatches:
    results.filter(x => x.possibleNameMatches.length > 0).length,

  results
};

fs.mkdirSync(path.dirname(outputPath), { recursive: true });

fs.writeFileSync(
  outputPath,
  JSON.stringify(report, null, 2),
  "utf8"
);

console.log("\nLEARNING ACADEMY ADMOB RECONCILIATION");
console.log("====================================");
console.log("Registry Apps:", report.registryTotal);
console.log("AdMob Apps:", report.remoteAdmobApps);
console.log("AdMob Ad Units:", report.remoteAdUnits);
console.log("Exact ID Matches:", report.exactAppIdMatches);
console.log("Apps Without Registry IDs:", report.appsWithoutRegistryAppId);
console.log("Possible Name Matches:", report.appsWithPossibleNameMatches);
console.log("\nReport:", outputPath);
console.log("\nREAD ONLY: No AdMob or Registry data modified.");
