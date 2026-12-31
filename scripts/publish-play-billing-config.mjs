#!/usr/bin/env node
/**
 * CLI replacement for the removed Admin Panel Google Play Billing Manager UI.
 *
 * Reads the authoritative 264-app billing manifest (`config/google-play-billing.json`),
 * validates every app/plan against Learning Academy policy, and optionally saves or
 * publishes verified configurations via the existing Cloud Functions:
 *   - saveGooglePlayBillingDraft
 *   - publishGooglePlayBillingConfig
 *
 * Safe by default: NEVER modifies Firestore unless `--apply` is explicitly supplied
 * together with `--id-token` (or `FIREBASE_ID_TOKEN` env var) and `--app <appId>`.
 *
 * Examples:
 *   node scripts/publish-play-billing-config.mjs --validate-all
 *   node scripts/publish-play-billing-config.mjs --app andhra-pradesh-appsc-group-2 --dry-run
 *   node scripts/publish-play-billing-config.mjs --app andhra-pradesh-appsc-group-2 --mode draft --apply
 *   node scripts/publish-play-billing-config.mjs --app andhra-pradesh-appsc-group-2 --mode publish --apply
 */

import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import {
  classifyPricingTier,
  getPlanPricing,
} from "./subscription-pricing-policy.mjs";

const ROOT = resolve(import.meta.dirname, "..");
const MANIFEST_PATH = resolve(ROOT, "config/google-play-billing.json");
const DEFAULT_REGION = "us-central1";
const DEFAULT_PROJECT_ID = "android-apps-001";
const EXPECTED_APP_COUNT = 264;
const PLAN_IDS = ["1_month", "3_months", "6_months", "12_months"];
const BILLING_PERIODS = {
  "1_month": "P1M",
  "3_months": "P3M",
  "6_months": "P6M",
  "12_months": "P1Y",
};
const DURATION_DAYS = {
  "1_month": 30,
  "3_months": 90,
  "6_months": 180,
  "12_months": 365,
};
const APPSC_G2_ID = "andhra-pradesh-appsc-group-2";
const APPSC_G2_PRESERVED = {
  "1_month": { productId: "appsc_g2_sub_1m", basePlanId: "monthly-plan", priceInr: 299 },
  "3_months": { productId: "appsc_g2_sub_3m", basePlanId: "quarterly-plan", priceInr: 799 },
  "6_months": { productId: "appsc_g2_sub_6m", basePlanId: "half-yearly-plan", priceInr: 1499 },
  "12_months": { productId: "appsc_g2_sub_12m", basePlanId: "appsc-g2-annual-plan", priceInr: 2499 },
};

function parseArgs(argv) {
  const args = {
    validateAll: argv.includes("--validate-all"),
    apply: argv.includes("--apply"),
    dryRun: !argv.includes("--apply") || argv.includes("--dry-run"),
    appId: "",
    mode: "publish", // "draft" | "publish"
    projectId: process.env.FIREBASE_PROJECT_ID || DEFAULT_PROJECT_ID,
    region: process.env.FIREBASE_FUNCTIONS_REGION || DEFAULT_REGION,
  };
  const appIdx = argv.indexOf("--app");
  if (appIdx !== -1 && argv[appIdx + 1]) args.appId = argv[appIdx + 1].trim();
  const modeIdx = argv.indexOf("--mode");
  if (modeIdx !== -1 && argv[modeIdx + 1]) args.mode = argv[modeIdx + 1].trim().toLowerCase();
  const projIdx = argv.indexOf("--project");
  if (projIdx !== -1 && argv[projIdx + 1]) args.projectId = argv[projIdx + 1].trim();
  const regIdx = argv.indexOf("--region");
  if (regIdx !== -1 && argv[regIdx + 1]) args.region = argv[regIdx + 1].trim();
  return args;
}

function validateApp(appId, entry) {
  const errors = [];
  if (!entry || typeof entry !== "object") return [`Missing entry for ${appId}`];
  const expectedTier = classifyPricingTier({ id: appId, name: entry.appName });
  if (entry.pricingTier !== expectedTier) {
    errors.push(`${appId}: pricingTier must be ${expectedTier} for its exam/job level`);
  }
  if (!entry.packageName || typeof entry.packageName !== "string") {
    errors.push(`${appId}: missing packageName`);
  }
  const plans = entry.plans || {};
  for (const key of Object.keys(plans)) {
    if (key === "1_day_pass" || String(key).includes("1_day") || Number(plans[key]?.priceInr) === 15) {
      errors.push(`${appId}: forbidden legacy ₹15 1-Day VIP Pass present (${key})`);
    }
  }
  for (const planId of PLAN_IDS) {
    const plan = plans[planId];
    if (!plan) {
      errors.push(`${appId}: missing required plan '${planId}'`);
      continue;
    }
    if (plan.currency !== "INR") errors.push(`${appId}.${planId}: currency must be INR (got ${plan.currency})`);
    if (plan.countryAvailability !== "IN") {
      errors.push(`${appId}.${planId}: countryAvailability must be IN (got ${plan.countryAvailability})`);
    }
    if (plan.planType !== "PREPAID") errors.push(`${appId}.${planId}: planType must be PREPAID`);
    if (plan.autoRenewal !== false) errors.push(`${appId}.${planId}: autoRenewal must be false`);
    if (plan.billingPeriod !== BILLING_PERIODS[planId]) {
      errors.push(`${appId}.${planId}: billingPeriod must be ${BILLING_PERIODS[planId]}`);
    }
    if (!Number.isFinite(Number(plan.priceInr)) || Number(plan.priceInr) <= 0) {
      errors.push(`${appId}.${planId}: invalid priceInr (${plan.priceInr})`);
    }
    const expectedPricing = getPlanPricing(expectedTier, planId);
    if (Number(plan.priceInr) !== expectedPricing.priceInr) {
      errors.push(`${appId}.${planId}: priceInr must be ${expectedPricing.priceInr} for ${expectedTier}`);
    }
    if (Number(plan.listPriceInr) !== expectedPricing.listPriceInr) {
      errors.push(`${appId}.${planId}: listPriceInr must be ${expectedPricing.listPriceInr} for ${expectedTier}`);
    }
  }
  if (appId === APPSC_G2_ID) {
    for (const [planId, expected] of Object.entries(APPSC_G2_PRESERVED)) {
      const actual = plans[planId];
      if (!actual) continue;
      if (actual.productId !== expected.productId) {
        errors.push(`${appId}.${planId}: productId mismatch (expected ${expected.productId}, got ${actual.productId})`);
      }
      if (actual.basePlanId !== expected.basePlanId) {
        errors.push(`${appId}.${planId}: basePlanId mismatch (expected ${expected.basePlanId}, got ${actual.basePlanId})`);
      }
      if (Number(actual.priceInr) !== expected.priceInr) {
        errors.push(`${appId}.${planId}: priceInr mismatch (expected ${expected.priceInr}, got ${actual.priceInr})`);
      }
    }
  }
  return errors;
}

function buildCallablePayload(appId, entry) {
  const plans = {};
  for (const planId of PLAN_IDS) {
    const p = entry.plans[planId];
    plans[planId] = {
      productId: String(p.productId || "").trim(),
      basePlanId: String(p.basePlanId || "").trim(),
      offerId: String(p.offerId || "").trim(),
      priceInr: Number(p.priceInr),
      durationDays: Number(p.durationDays || DURATION_DAYS[planId]),
      displayOrder: Number(p.displayOrder || PLAN_IDS.indexOf(planId) + 1),
      enabled: Boolean(p.enabled !== false && p.productId && p.basePlanId),
      description: String(p.description || p.productName || `${entry.appName} – ${p.planDuration}`).trim(),
      promotionalLabel: String(p.promotionalLabel || "").trim(),
    };
  }
  return {
    appId,
    packageName: entry.packageName,
    plans,
  };
}

function checkPublishReadiness(payload) {
  const missing = [];
  for (const planId of PLAN_IDS) {
    const p = payload.plans[planId];
    if (!p.productId) missing.push(`${planId}.productId`);
    if (!p.basePlanId) missing.push(`${planId}.basePlanId`);
  }
  return missing;
}

async function callHttpsCallable({ projectId, region, functionName, idToken, data }) {
  const url = `https://${region}-${projectId}.cloudfunctions.net/${functionName}`;
  const res = await fetch(url, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${idToken}`,
    },
    body: JSON.stringify({ data }),
  });
  const json = await res.json().catch(() => ({}));
  if (!res.ok || json.error) {
    const errMsg = json.error?.message || `HTTP ${res.status}`;
    throw new Error(`${functionName} failed: ${errMsg}`);
  }
  return json.result ?? json;
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  const raw = await readFile(MANIFEST_PATH, "utf8");
  const manifest = JSON.parse(raw);
  const apps = manifest.apps || {};
  const appIds = Object.keys(apps).sort();

  if (appIds.length !== EXPECTED_APP_COUNT) {
    console.error(`ERROR: Expected ${EXPECTED_APP_COUNT} apps in manifest, found ${appIds.length}.`);
    process.exit(1);
  }

  const targetIds = args.appId ? [args.appId] : appIds;
  if (args.appId && !apps[args.appId]) {
    console.error(`ERROR: App '${args.appId}' not found in config/google-play-billing.json.`);
    process.exit(1);
  }

  let totalPlans = 0;
  let configuredApps = 0;
  let publishReadyApps = 0;
  const allErrors = [];
  const seenProductIds = new Map();

  for (const appId of targetIds) {
    const entry = apps[appId];
    allErrors.push(...validateApp(appId, entry));
    const payload = buildCallablePayload(appId, entry);
    totalPlans += Object.keys(payload.plans).length;
    const anyConfigured = PLAN_IDS.some((id) => payload.plans[id].productId && payload.plans[id].basePlanId);
    if (anyConfigured) configuredApps++;
    const missing = checkPublishReadiness(payload);
    if (missing.length === 0) publishReadyApps++;

    // Detect cross-app duplicate non-empty productId bindings
    for (const planId of PLAN_IDS) {
      const pid = payload.plans[planId].productId;
      if (!pid) continue;
      const owner = `${appId}:${planId}`;
      if (seenProductIds.has(pid) && seenProductIds.get(pid) !== owner) {
        allErrors.push(`Duplicate productId '${pid}' used by both ${seenProductIds.get(pid)} and ${owner}`);
      } else {
        seenProductIds.set(pid, owner);
      }
    }
  }

  console.log("=== Google Play Billing CLI Validator / Publisher ===");
  console.log(`Manifest apps scanned : ${targetIds.length} (total in registry: ${appIds.length})`);
  console.log(`Total plans checked   : ${totalPlans}`);
  console.log(`Apps with >=1 live ID : ${configuredApps}`);
  console.log(`Apps publish-ready    : ${publishReadyApps}`);
  console.log(`Validation errors     : ${allErrors.length}`);

  if (allErrors.length > 0) {
    console.error("\nERRORS:");
    allErrors.forEach((e) => console.error(`  - ${e}`));
    process.exit(1);
  }

  if (args.dryRun || !args.apply) {
    if (args.appId) {
      const payload = buildCallablePayload(args.appId, apps[args.appId]);
      const missing = checkPublishReadiness(payload);
      console.log(`\nDRY-RUN payload for ${args.appId}:`);
      console.log(JSON.stringify(payload, null, 2));
      if (missing.length > 0) {
        console.log(`\nNote: awaiting Play Console IDs before publish: ${missing.join(", ")}`);
      }
    } else {
      console.log("\nDRY-RUN complete. No Firestore writes performed.");
    }
    return;
  }

  if (!args.appId) {
    console.error("ERROR: --apply requires --app <appId> to prevent unintended bulk writes.");
    process.exit(1);
  }
  if (args.mode !== "draft" && args.mode !== "publish") {
    console.error("ERROR: --mode must be 'draft' or 'publish'.");
    process.exit(1);
  }
  const idToken = process.env.FIREBASE_ID_TOKEN || "";
  if (!idToken) {
    console.error("ERROR: Set FIREBASE_ID_TOKEN (Super Admin Firebase Auth ID token) before using --apply.");
    process.exit(1);
  }

  const payload = buildCallablePayload(args.appId, apps[args.appId]);
  if (args.mode === "publish") {
    const missing = checkPublishReadiness(payload);
    if (missing.length > 0) {
      console.error(`ERROR: Cannot publish ${args.appId}; missing Play Console IDs: ${missing.join(", ")}`);
      process.exit(1);
    }
  }

  const functionName = args.mode === "publish" ? "publishGooglePlayBillingConfig" : "saveGooglePlayBillingDraft";
  console.log(`\nCalling ${functionName} (${args.region}/${args.projectId}) for ${args.appId}...`);
  const result = await callHttpsCallable({
    projectId: args.projectId,
    region: args.region,
    functionName,
    idToken,
    data: payload,
  });
  console.log("SUCCESS:", JSON.stringify(result, null, 2));
}

main().catch((err) => {
  console.error("FAILED:", err.message);
  process.exit(1);
});
