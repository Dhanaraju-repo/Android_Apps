import fs from "node:fs";

const registry = JSON.parse(
  fs.readFileSync("app/admob-configs/admob_registry.json", "utf8")
);

const audit = JSON.parse(
  fs.readFileSync("reports/admob/admob-api-audit.json", "utf8")
);

const normalize = value =>
  String(value || "")
    .toLowerCase()
    .replace(/[^a-z0-9]/g, "");

const results = audit.apps.map(remote => {
  const remoteName =
    remote.manualAppInfo?.displayName ||
    remote.linkedAppInfo?.displayName || "";

  const matches = registry.apps.filter(app =>
    normalize(app.name) === normalize(remoteName)
  );

  return {
    admobName: remoteName,
    admobAppId: remote.appId,
    matchedRegistryApps: matches.map(app => ({
      name: app.name,
      package: app.package,
      registryAppId: app.admobAppId || "MISSING",
      status: app.status
    })),
    matchCount: matches.length
  };
});

const report = {
  generatedAt: new Date().toISOString(),
  totalAdmobApps: results.length,
  exactNameMatches: results.filter(x => x.matchCount === 1).length,
  unmatched: results.filter(x => x.matchCount === 0),
  ambiguous: results.filter(x => x.matchCount > 1),
  results
};

fs.writeFileSync(
  "reports/admob/admob-name-mapping.json",
  JSON.stringify(report, null, 2)
);

console.log("\nADMOB NAME MAPPING AUDIT");
console.log("========================");
console.log("AdMob Apps:", report.totalAdmobApps);
console.log("Unique Name Matches:", report.exactNameMatches);
console.log("Unmatched:", report.unmatched.length);
console.log("Ambiguous:", report.ambiguous.length);

for (const item of results) {
  console.log("\nAdMob:", item.admobName);
  console.log("AdMob ID:", item.admobAppId);

  for (const match of item.matchedRegistryApps) {
    console.log("Registry:", match.name);
    console.log("Package:", match.package);
    console.log("Registry ID:", match.registryAppId);
  }
}

console.log("\nReport: reports/admob/admob-name-mapping.json");
console.log("READ ONLY: No changes made.");
