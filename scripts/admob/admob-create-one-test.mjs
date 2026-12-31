import fs from "node:fs";
import path from "node:path";
import { authenticate } from "@google-cloud/local-auth";

const PUBLISHER = "pub-3955274649048436";
const PARENT = `accounts/${PUBLISHER}`;
const REGISTRY = "app/admob-configs/admob_registry.json";
const CREDENTIALS = path.join(process.env.USERPROFILE, ".config", "learning-academy-admob", "credentials.json");
const SCOPES = [
  "https://www.googleapis.com/auth/admob.readonly",
  "https://www.googleapis.com/auth/admob.monetization"
];

const registry = JSON.parse(fs.readFileSync(REGISTRY, "utf8"));
const app = registry.apps.find(x => !x.admobAppId);

if (!app || !app.name || !app.package) {
  throw new Error("No valid app without an AdMob App ID found.");
}

const backup = `${REGISTRY}.backup-${Date.now()}`;
const saveRegistry = () => {
  const temp = `${REGISTRY}.tmp`;
  fs.writeFileSync(temp, JSON.stringify(registry, null, 2), "utf8");
  fs.renameSync(temp, REGISTRY);
};

async function listAll(auth, endpoint, key) {
  let result = [];
  let pageToken;
  do {
    const response = await auth.request({
      url: `https://admob.googleapis.com/v1beta/${PARENT}/${endpoint}`,
      params: { pageSize: 20000, ...(pageToken ? { pageToken } : {}) }
    });
    result.push(...(response.data[key] || []));
    pageToken = response.data.nextPageToken;
  } while (pageToken);
  return result;
}

async function main() {
  console.log("Selected app:", app.name);
  console.log("Package:", app.package);
  console.log("Only 1 app and 2 ad units will be created.");

  const answer = await new Promise(resolve => {
    process.stdout.write('Type CREATE-ONE-APP to continue: ');
    process.stdin.setEncoding("utf8");
    process.stdin.once("data", value => resolve(value.trim()));
  });

  if (answer !== "CREATE-ONE-APP") {
    console.log("Cancelled. No changes made.");
    return;
  }

  const auth = await authenticate({
    scopes: SCOPES,
    keyfilePath: CREDENTIALS
  });

  const existingApps = await listAll(auth, "apps", "apps");
  const existingUnits = await listAll(auth, "adUnits", "adUnits");

  const normalize = s => (s || "").trim().toLowerCase();
  const duplicate = existingApps.find(x =>
    normalize(x.manualAppInfo?.displayName) === normalize(app.name)
  );

  if (duplicate) {
    throw new Error("An AdMob app with this name already exists. Creation stopped to prevent duplicates.");
  }

  fs.copyFileSync(REGISTRY, backup);

  console.log("Creating AdMob app...");
  const appResponse = await auth.request({
    url: `https://admob.googleapis.com/v1beta/${PARENT}/apps`,
    method: "POST",
    data: {
      platform: "ANDROID",
      manualAppInfo: { displayName: app.name.slice(0, 80) }
    }
  });

  const createdAppId = appResponse.data.appId;
  if (!createdAppId) throw new Error("App creation returned no App ID.");

  app.admobAppId = createdAppId;
  saveRegistry();
  console.log("APP CREATED:", createdAppId);

  const formats = [
    {
      format: "INTERSTITIAL",
      field: "interstitialUnitId",
      types: ["RICH_MEDIA", "VIDEO"]
    },
    {
      format: "REWARDED",
      field: "rewardedUnitId",
      types: ["RICH_MEDIA", "VIDEO"]
    }
  ];

  for (const item of formats) {
    console.log("Creating", item.format, "unit...");
    const response = await auth.request({
      url: `https://admob.googleapis.com/v1beta/${PARENT}/adUnits`,
      method: "POST",
      data: {
        appId: createdAppId,
        displayName: `${app.name} - ${item.format}`.slice(0, 80),
        adFormat: item.format,
        adTypes: item.types
      }
    });

    const unitId = response.data.adUnitId;
    if (!unitId) throw new Error(`${item.format} creation returned no Unit ID.`);

    app[item.field] = unitId;
    saveRegistry();
    console.log(item.format, "CREATED:", unitId);
  }

  console.log("\nLIVE TEST SUCCESS");
  console.log("App:", app.name);
  console.log("App ID:", app.admobAppId);
  console.log("Interstitial:", app.interstitialUnitId);
  console.log("Rewarded:", app.rewardedUnitId);
  console.log("Backup:", backup);
  console.log("Other apps untouched.");
}

main().catch(error => {
  console.error("\nCREATION FAILED:");
  console.error(error.response?.data || error.message);
  process.exitCode = 1;
});
