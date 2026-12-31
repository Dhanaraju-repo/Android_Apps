import { existsSync } from "node:fs";
import { readFile, writeFile } from "node:fs/promises";
import { resolve } from "node:path";
import {
  classifyPricingTier,
  getPlanPricing,
} from "./subscription-pricing-policy.mjs";

const root = resolve(import.meta.dirname, "..");
const manifestPath = resolve(root, "config/google-play-billing.json");
const catalogPath = resolve(root, "app/src/main/assets/apps_config.json");
const assetPricingCatalogPath = resolve(
  root,
  "app/src/main/assets/subscription_pricing_catalog.json"
);
const csvOutPath = resolve(root, "docs/google-play-billing-audit.csv");
const summaryPath = resolve(root, "docs/google-play-billing-audit.md");

const DEFAULT_SOURCE_CSV =
  "C:\\Users\\Admin\\Documents\\android apps key secrets\\Learning_Academy_264_Apps_Play_Subscription_Catalog.csv";
const csvArgIndex = process.argv.indexOf("--csv");
const sourceCsvPath =
  csvArgIndex !== -1 && process.argv[csvArgIndex + 1]
    ? resolve(process.argv[csvArgIndex + 1])
    : process.env.SUBSCRIPTION_CATALOG_CSV
      ? resolve(process.env.SUBSCRIPTION_CATALOG_CSV)
      : DEFAULT_SOURCE_CSV;

const PLAN_IDS = ["1_month", "3_months", "6_months", "12_months"];
const EXPECTED_APP_COUNT = 264;
const EXPECTED_PLAN_COUNT = EXPECTED_APP_COUNT * PLAN_IDS.length;
const BILLING_PERIODS = {
  "1_month": "P1M",
  "3_months": "P3M",
  "6_months": "P6M",
  "12_months": "P1Y",
};
const DURATION_TO_PLAN_ID = {
  "1 month": "1_month",
  "3 months": "3_months",
  "6 months": "6_months",
  "12 months": "12_months",
};
const VALID_STATUSES = new Set([
  "NOT_CONFIGURED",
  "CONFIGURED",
  "VERIFIED AGAINST PLAY CONSOLE",
]);
const EXPECTED_APPSC_G2 = {
  "1_month": {
    productId: "appsc_g2_sub_1m",
    basePlanId: "monthly-plan",
    priceInr: 299,
    status: "CONFIGURED",
    consoleAction: "EXISTING – PRESERVE",
    enabled: true,
  },
  "3_months": {
    productId: "appsc_g2_sub_3m",
    basePlanId: "quarterly-plan",
    priceInr: 799,
    status: "CONFIGURED",
    consoleAction: "EXISTING – PRESERVE",
    enabled: true,
  },
  "6_months": {
    productId: "appsc_g2_sub_6m",
    basePlanId: "half-yearly-plan",
    priceInr: 1499,
    status: "CONFIGURED",
    consoleAction: "EXISTING – PRESERVE",
    enabled: true,
  },
  "12_months": {
    productId: "appsc_g2_sub_12m",
    basePlanId: "appsc-g2-annual-plan",
    productIdReference: "appsc_g2_sub_12m",
    basePlanIdReference: "appsc-g2-annual-plan",
    priceInr: 2499,
    status: "CONFIGURED",
    consoleAction: "VERIFIED AGAINST PLAY CONSOLE",
    enabled: true,
  },
};

function parseCsv(text) {
  const rows = [];
  let row = [];
  let field = "";
  let inQuotes = false;
  const src = text.replace(/^\uFEFF/, "");
  for (let i = 0; i < src.length; i++) {
    const ch = src[i];
    if (inQuotes) {
      if (ch === '"' && src[i + 1] === '"') {
        field += '"';
        i++;
      } else if (ch === '"') {
        inQuotes = false;
      } else {
        field += ch;
      }
    } else if (ch === '"') {
      inQuotes = true;
    } else if (ch === ",") {
      row.push(field);
      field = "";
    } else if (ch === "\n" || ch === "\r") {
      if (ch === "\r" && src[i + 1] === "\n") i++;
      row.push(field);
      if (row.some((cell) => cell.length > 0)) rows.push(row);
      row = [];
      field = "";
    } else {
      field += ch;
    }
  }
  if (field.length > 0 || row.length > 0) {
    row.push(field);
    if (row.some((cell) => cell.length > 0)) rows.push(row);
  }
  if (rows.length < 2) return [];
  const headers = rows[0].map((h) => h.trim());
  return rows.slice(1).map((values) => {
    const obj = {};
    headers.forEach((h, idx) => {
      obj[h] = (values[idx] ?? "").trim();
    });
    return obj;
  });
}

const csvValue = (value) => `"${String(value ?? "").replaceAll('"', '""')}"`;
const isConfigured = (value) =>
  typeof value === "string" &&
  value.trim().length > 0 &&
  !(value.startsWith("<") && value.endsWith(">"));

const [manifest, catalog, assetPricingCatalog] = await Promise.all([
  readFile(manifestPath, "utf8").then(JSON.parse),
  readFile(catalogPath, "utf8").then(JSON.parse),
  existsSync(assetPricingCatalogPath)
    ? readFile(assetPricingCatalogPath, "utf8").then(JSON.parse)
    : Promise.resolve(null),
]);

const errors = [];
const warnings = [];

if (manifest.schemaVersion !== 1 || !manifest.apps || !Array.isArray(catalog)) {
  throw new Error("Billing manifest or app catalog has an unsupported shape.");
}

if (catalog.length !== EXPECTED_APP_COUNT) {
  errors.push(`Expected ${EXPECTED_APP_COUNT} apps in apps_config.json, found ${catalog.length}.`);
}
const manifestAppIds = Object.keys(manifest.apps);
if (manifestAppIds.length !== EXPECTED_APP_COUNT) {
  errors.push(`Expected ${EXPECTED_APP_COUNT} apps in google-play-billing.json, found ${manifestAppIds.length}.`);
}

// Validate global policy
const policy = manifest.policy || {};
if (policy.appDistribution !== "FREE") errors.push(`policy.appDistribution must be FREE.`);
if (policy.countryAvailability !== "IN") errors.push(`policy.countryAvailability must be IN.`);
if (policy.currency !== "INR") errors.push(`policy.currency must be INR.`);
if (policy.planType !== "PREPAID") errors.push(`policy.planType must be PREPAID.`);
if (policy.autoRenewal !== false) errors.push(`policy.autoRenewal must be false.`);
if (policy.allowPrepaidExtension !== false) errors.push(`policy.allowPrepaidExtension must be false.`);
if (policy.mustRepurchaseAfterExpiry !== true) errors.push(`policy.mustRepurchaseAfterExpiry must be true.`);
if (
  !Array.isArray(policy.supportedPlanIds) ||
  policy.supportedPlanIds.join(",") !== PLAN_IDS.join(",")
) {
  errors.push(`policy.supportedPlanIds must be exactly ${PLAN_IDS.join(",")}.`);
}

// Load source CSV if available
let sourceCsvByKey = null;
if (existsSync(sourceCsvPath)) {
  const csvRows = parseCsv(await readFile(sourceCsvPath, "utf8"));
  if (csvRows.length !== EXPECTED_PLAN_COUNT) {
    errors.push(`Expected ${EXPECTED_PLAN_COUNT} rows in source CSV, found ${csvRows.length}.`);
  }
  sourceCsvByKey = new Map();
  for (const r of csvRows) {
    const planId = DURATION_TO_PLAN_ID[(r["Plan Duration"] || "").toLowerCase()];
    if (!planId) {
      errors.push(`Source CSV has unsupported Plan Duration '${r["Plan Duration"]}' for '${r["App ID"]}'.`);
      continue;
    }
    const key = `${r["App ID"]}::${planId}`;
    if (sourceCsvByKey.has(key)) {
      errors.push(`Duplicate row in source CSV for ${key}.`);
    }
    sourceCsvByKey.set(key, r);
  }
} else {
  warnings.push(`Source CSV not found at ${sourceCsvPath}; skipped CSV cross-check.`);
}

const rows = [];
const seenAppIds = new Set();
const seenAppPlanKeys = new Set();
const seenActiveProductIds = new Map();
const seenReferenceProductIds = new Map();
const tierCounts = new Map();
let configuredProductIds = 0;
let missingProductIds = 0;
let verifiedProductIds = 0;
let configuredBasePlanIds = 0;
let missingBasePlanIds = 0;
let verifiedBasePlanIds = 0;
let configuredOfferIds = 0;
let notConfiguredStatusCount = 0;
let configuredStatusCount = 0;
let verifiedStatusCount = 0;
let csvMatches = 0;

for (const app of catalog) {
  if (seenAppIds.has(app.id)) {
    errors.push(`Duplicate app ID '${app.id}' in apps_config.json.`);
    continue;
  }
  seenAppIds.add(app.id);

  const appConfig = manifest.apps[app.id];
  if (!appConfig) {
    errors.push(`Missing billing manifest entry for '${app.id}'.`);
    continue;
  }
  if (appConfig.packageName !== app.package) {
    errors.push(`Package mismatch for '${app.id}': manifest='${appConfig.packageName}', catalog='${app.package}'.`);
  }
  if (appConfig.appDistribution !== "FREE") {
    errors.push(`App '${app.id}' must have appDistribution='FREE'.`);
  }

  const tier = appConfig.pricingTier || "UNKNOWN";
  tierCounts.set(tier, (tierCounts.get(tier) || 0) + 1);
  const expectedTier = classifyPricingTier(app);
  if (tier !== expectedTier) {
    errors.push(`App '${app.id}' pricing tier '${tier}' does not match exam/job-level classification '${expectedTier}'.`);
  }

  const appPlanKeys = Object.keys(appConfig.plans || {});
  if (appPlanKeys.includes("1_day_pass")) {
    errors.push(`App '${app.id}' must NOT include legacy '1_day_pass' plan.`);
  }
  const extraPlans = appPlanKeys.filter((k) => !PLAN_IDS.includes(k));
  const missingPlans = PLAN_IDS.filter((k) => !appPlanKeys.includes(k));
  if (extraPlans.length) {
    errors.push(`App '${app.id}' has unsupported plan IDs: ${extraPlans.join(", ")}.`);
  }
  if (missingPlans.length) {
    errors.push(`App '${app.id}' is missing plan IDs: ${missingPlans.join(", ")}.`);
  }

  for (const planId of PLAN_IDS) {
    const appPlanKey = `${app.id}::${planId}`;
    if (seenAppPlanKeys.has(appPlanKey)) {
      errors.push(`Duplicate app-plan key '${appPlanKey}'.`);
    }
    seenAppPlanKeys.add(appPlanKey);

    const plan = appConfig.plans?.[planId];
    if (!plan) continue;

    // Billing period & prepaid policy checks
    if (plan.billingPeriod !== BILLING_PERIODS[planId]) {
      errors.push(`${appPlanKey}: billingPeriod '${plan.billingPeriod}' !== '${BILLING_PERIODS[planId]}'.`);
    }
    if (plan.planType !== "PREPAID") errors.push(`${appPlanKey}: planType must be PREPAID.`);
    if (plan.autoRenewal !== false) errors.push(`${appPlanKey}: autoRenewal must be false.`);
    if (plan.allowPrepaidExtension !== false) errors.push(`${appPlanKey}: allowPrepaidExtension must be false.`);
    if (plan.mustRepurchaseAfterExpiry !== true) errors.push(`${appPlanKey}: mustRepurchaseAfterExpiry must be true.`);
    if (plan.countryAvailability !== "IN") errors.push(`${appPlanKey}: countryAvailability must be IN.`);
    if (plan.currency !== "INR") errors.push(`${appPlanKey}: currency must be INR.`);
    if (!Number.isInteger(plan.priceInr) || plan.priceInr <= 0) {
      errors.push(`${appPlanKey}: invalid priceInr '${plan.priceInr}'.`);
    }
    const expectedPricing = getPlanPricing(tier, planId);
    if (plan.priceInr !== expectedPricing.priceInr) {
      errors.push(`${appPlanKey}: priceInr ${plan.priceInr} !== tier price ${expectedPricing.priceInr}.`);
    }
    if (plan.listPriceInr !== expectedPricing.listPriceInr) {
      errors.push(`${appPlanKey}: listPriceInr ${plan.listPriceInr} !== tier list price ${expectedPricing.listPriceInr}.`);
    }
    if (!Number.isSafeInteger(plan.previousPriceInr) || plan.previousPriceInr <= 0) {
      errors.push(`${appPlanKey}: missing or invalid previousPriceInr.`);
    }

    const status = plan.configurationStatus;
    if (!VALID_STATUSES.has(status)) {
      errors.push(`${appPlanKey}: invalid configurationStatus '${status}'.`);
    } else if (status === "NOT_CONFIGURED") {
      notConfiguredStatusCount++;
    } else if (status === "CONFIGURED") {
      configuredStatusCount++;
    } else {
      verifiedStatusCount++;
    }

    const productConfigured = isConfigured(plan.productId);
    const basePlanConfigured = isConfigured(plan.basePlanId);
    const offerConfigured = isConfigured(plan.offerId);
    if (productConfigured) {
      configuredProductIds++;
      const owner = seenActiveProductIds.get(plan.productId);
      if (owner) errors.push(`Duplicate active productId '${plan.productId}' in ${owner} and ${appPlanKey}.`);
      else seenActiveProductIds.set(plan.productId, appPlanKey);
    } else {
      missingProductIds++;
    }
    if (isConfigured(plan.productIdReference)) {
      const refOwner = seenReferenceProductIds.get(plan.productIdReference);
      if (refOwner) {
        errors.push(`Duplicate productIdReference '${plan.productIdReference}' in ${refOwner} and ${appPlanKey}.`);
      } else {
        seenReferenceProductIds.set(plan.productIdReference, appPlanKey);
      }
    } else {
      errors.push(`${appPlanKey}: missing productIdReference.`);
    }

    if (basePlanConfigured) configuredBasePlanIds++;
    else missingBasePlanIds++;
    if (offerConfigured) configuredOfferIds++;

    // Never allow VERIFIED status without explicit verification flags
    if (status === "VERIFIED AGAINST PLAY CONSOLE" && (plan.productIdVerified !== true || plan.basePlanIdVerified !== true)) {
      errors.push(`${appPlanKey}: VERIFIED status requires productIdVerified and basePlanIdVerified === true.`);
    }

    const productIdConsoleStatus = plan.productIdVerified === true
      ? "VERIFIED AGAINST PLAY CONSOLE"
      : productConfigured
        ? "CONFIGURED"
        : "NOT_CONFIGURED";
    const basePlanIdConsoleStatus = plan.basePlanIdVerified === true
      ? "VERIFIED AGAINST PLAY CONSOLE"
      : basePlanConfigured
        ? "CONFIGURED"
        : "NOT_CONFIGURED";
    if (plan.productIdVerified === true) verifiedProductIds++;
    if (plan.basePlanIdVerified === true) verifiedBasePlanIds++;

    // Cross-check compact asset pricing catalog
    if (assetPricingCatalog) {
      const compactApp = assetPricingCatalog.apps?.[app.id];
      const compactPlan = compactApp?.plans?.[planId];
      if (!compactApp || !compactPlan) {
        errors.push(`${appPlanKey}: missing from app/src/main/assets/subscription_pricing_catalog.json.`);
      } else {
        if (compactApp.tier !== tier) {
          errors.push(`${appPlanKey}: asset catalog tier mismatch (${compactApp.tier} vs ${tier}).`);
        }
        if (
          compactPlan.p !== plan.priceInr ||
          compactPlan.lp !== plan.listPriceInr ||
          compactPlan.bp !== plan.billingPeriod ||
          compactPlan.st !== status
        ) {
          errors.push(`${appPlanKey}: asset catalog mismatch vs config/google-play-billing.json.`);
        }
      }
    }

    // Cross-check authoritative CSV
    if (sourceCsvByKey) {
      const csvRow = sourceCsvByKey.get(appPlanKey);
      if (!csvRow) {
        errors.push(`${appPlanKey}: missing from authoritative source CSV.`);
      } else {
        const csvPrice = Number(csvRow["Price (INR)"]);
        if (csvRow["Package Name"] !== app.package) {
          errors.push(`${appPlanKey}: CSV package '${csvRow["Package Name"]}' !== '${app.package}'.`);
        }
        if (csvRow["Pricing Tier"] !== tier) {
          errors.push(`${appPlanKey}: CSV tier '${csvRow["Pricing Tier"]}' !== '${tier}'.`);
        }
        if (csvPrice !== plan.priceInr) {
          errors.push(`${appPlanKey}: CSV price ${csvPrice} !== manifest priceInr ${plan.priceInr}.`);
        }
        if (csvRow["Billing Period (ISO 8601)"] !== plan.billingPeriod) {
          errors.push(`${appPlanKey}: CSV billing period '${csvRow["Billing Period (ISO 8601)"]}' !== '${plan.billingPeriod}'.`);
        }
        if (csvRow["Product ID"] !== plan.productIdReference) {
          errors.push(`${appPlanKey}: CSV Product ID '${csvRow["Product ID"]}' !== '${plan.productIdReference}'.`);
        }
        if (csvRow["Base Plan ID"] !== plan.basePlanIdReference) {
          errors.push(`${appPlanKey}: CSV Base Plan ID '${csvRow["Base Plan ID"]}' !== '${plan.basePlanIdReference}'.`);
        }
        if (csvRow["Plan Type"].toLowerCase() !== "prepaid") {
          errors.push(`${appPlanKey}: CSV Plan Type must be Prepaid.`);
        }
        if (csvRow["Auto-Renewal"].toLowerCase() !== "no") {
          errors.push(`${appPlanKey}: CSV Auto-Renewal must be No.`);
        }
        if (csvRow["Allow Prepaid Extension/Top-up"].toLowerCase() !== "no") {
          errors.push(`${appPlanKey}: CSV Allow Prepaid Extension/Top-up must be No.`);
        }
        if (csvRow["Country Availability"].toLowerCase() !== "india only") {
          errors.push(`${appPlanKey}: CSV Country Availability must be India only.`);
        }
        if (csvRow["Currency"] !== "INR") {
          errors.push(`${appPlanKey}: CSV Currency must be INR.`);
        }
        csvMatches++;
      }
    }

    // Strict APPSC Group 2 preservation check
    if (app.id === "andhra-pradesh-appsc-group-2") {
      const exp = EXPECTED_APPSC_G2[planId];
      if (plan.productId !== exp.productId) {
        errors.push(`APPSC G2 ${planId}: productId '${plan.productId}' !== '${exp.productId}'.`);
      }
      if (plan.basePlanId !== exp.basePlanId) {
        errors.push(`APPSC G2 ${planId}: basePlanId '${plan.basePlanId}' !== '${exp.basePlanId}'.`);
      }
      if (plan.priceInr !== exp.priceInr) {
        errors.push(`APPSC G2 ${planId}: priceInr ${plan.priceInr} !== ${exp.priceInr}.`);
      }
      const expectedStatus =
        plan.productIdVerified === true && plan.basePlanIdVerified === true
          ? "VERIFIED AGAINST PLAY CONSOLE"
          : exp.status;
      if (plan.configurationStatus !== expectedStatus) {
        errors.push(`APPSC G2 ${planId}: status '${plan.configurationStatus}' !== '${expectedStatus}'.`);
      }
      if (plan.consoleAction !== exp.consoleAction) {
        errors.push(`APPSC G2 ${planId}: consoleAction '${plan.consoleAction}' !== '${exp.consoleAction}'.`);
      }
      if (plan.enabled !== exp.enabled) {
        errors.push(`APPSC G2 ${planId}: enabled ${plan.enabled} !== ${exp.enabled}.`);
      }
      if (exp.productIdReference && plan.productIdReference !== exp.productIdReference) {
        errors.push(`APPSC G2 ${planId}: productIdReference '${plan.productIdReference}' !== '${exp.productIdReference}'.`);
      }
      if (exp.basePlanIdReference && plan.basePlanIdReference !== exp.basePlanIdReference) {
        errors.push(`APPSC G2 ${planId}: basePlanIdReference '${plan.basePlanIdReference}' !== '${exp.basePlanIdReference}'.`);
      }
    }

    rows.push([
      app.id,
      app.name,
      app.package,
      tier,
      planId,
      plan.billingPeriod,
      plan.priceInr,
      plan.planType,
      plan.autoRenewal ? "YES" : "NO",
      plan.allowPrepaidExtension ? "YES" : "NO",
      plan.countryAvailability,
      plan.currency,
      plan.configurationStatus,
      plan.consoleAction || "",
      plan.productId || "",
      plan.productIdReference || "",
      productIdConsoleStatus,
      plan.basePlanId || "",
      plan.basePlanIdReference || "",
      basePlanIdConsoleStatus,
      plan.offerId || "",
      offerConfigured ? "CONFIGURED" : "NOT_CONFIGURED",
      plan.enabled === true ? "TRUE" : "FALSE",
    ]);
  }
}

for (const id of manifestAppIds) {
  if (!seenAppIds.has(id)) {
    errors.push(`Billing manifest contains unregistered app '${id}'.`);
  }
}

if (rows.length !== EXPECTED_PLAN_COUNT) {
  errors.push(`Expected ${EXPECTED_PLAN_COUNT} audited plan rows, generated ${rows.length}.`);
}

if (errors.length > 0) {
  console.error(`Google Play Billing audit FAILED with ${errors.length} error(s):`);
  for (const err of errors.slice(0, 40)) console.error(` - ${err}`);
  if (errors.length > 40) console.error(` - ... and ${errors.length - 40} more.`);
  process.exit(1);
}

const headers = [
  "appId",
  "appName",
  "packageName",
  "pricingTier",
  "planId",
  "billingPeriod",
  "priceInr",
  "planType",
  "autoRenewal",
  "allowPrepaidExtension",
  "countryAvailability",
  "currency",
  "configurationStatus",
  "consoleAction",
  "productId",
  "productIdReference",
  "productIdConsoleVerification",
  "basePlanId",
  "basePlanIdReference",
  "basePlanIdConsoleVerification",
  "offerId",
  "offerIdConfiguration",
  "enabled",
];
const csv = [
  headers.map(csvValue).join(","),
  ...rows.map((row) => row.map(csvValue).join(",")),
  "",
].join("\n");

const tierSummaryLines = [...tierCounts.entries()]
  .sort((a, b) => a[0].localeCompare(b[0]))
  .map(([tier, count]) => `- **${tier}**: ${count} apps (${count * 4} plans)`)
  .join("\n");

const appscPlanRows = PLAN_IDS.map((planId) => {
  const plan = manifest.apps["andhra-pradesh-appsc-group-2"].plans[planId];
  return `| \`${planId}\` | \`${plan.productId}\` | \`${plan.basePlanId}\` | \`${plan.productIdReference || ""}\` / \`${plan.basePlanIdReference || ""}\` | ₹${plan.priceInr.toLocaleString("en-IN")} | \`${plan.configurationStatus}\` | \`${plan.consoleAction || ""}\` |`;
}).join("\n");

const warningBlock = warnings.length
  ? `\n## Warnings\n\n${warnings.map((w) => `- ${w}`).join("\n")}\n`
  : "";

const summary = `# Google Play Billing Configuration Audit

Generated from \`config/google-play-billing.json\`,
\`app/src/main/assets/apps_config.json\`,
\`app/src/main/assets/subscription_pricing_catalog.json\`, and (when present)
\`Learning_Academy_264_Apps_Play_Subscription_Catalog.csv\`.
This is a source-manifest audit, **not** a live Google Play Console query.

## Summary

- Registered apps: **${seenAppIds.size}**
- App/plan mappings audited: **${rows.length}** (4 prepaid plans/app; legacy \`1_day_pass\` excluded)
- Source CSV rows cross-checked: **${sourceCsvByKey ? `${csvMatches} / ${EXPECTED_PLAN_COUNT}` : "skipped"}**
- Configuration status breakdown:
  - \`CONFIGURED\`: **${configuredStatusCount}**
  - \`NOT_CONFIGURED\`: **${notConfiguredStatusCount}** (proposed IDs stored in \`*Reference\` fields only; purchases disabled)
  - \`VERIFIED AGAINST PLAY CONSOLE\`: **${verifiedStatusCount}** (persisted API verification metadata; this audit does not query Play)
- Active Product IDs configured: **${configuredProductIds}** | missing: **${missingProductIds}** | Console-verified: **${verifiedProductIds}**
- Active Base Plan IDs configured: **${configuredBasePlanIds}** | missing: **${missingBasePlanIds}** | Console-verified: **${verifiedBasePlanIds}**
- Offer IDs configured (optional): **${configuredOfferIds}**

## Policy Verification

- App distribution: **FREE**
- Country availability: **IN** (India only)
- Currency: **INR**
- Plan type: **PREPAID**
- Auto-renewal: **Disabled (\`false\`)**
- Prepaid extension / top-up: **Disabled (\`false\`)**
- Must repurchase after expiry: **Yes (\`true\`)**
- Billing periods: \`1_month=P1M\`, \`3_months=P3M\`, \`6_months=P6M\`, \`12_months=P1Y\`

## Pricing Tier Distribution

${tierSummaryLines}

## APPSC Group 2 Verification

| Plan | Active Product ID | Active Base Plan ID | Reference IDs | Price (INR) | Status | Console Action |
|---|---|---|---|---:|---|---|
${appscPlanRows}

Only explicit \`productIdVerified\` and \`basePlanIdVerified\` flags are counted as
Console-verified. This audit validates persisted metadata; it does not query
Google Play.
No real purchase is enabled for any \`NOT_CONFIGURED\` plan.
${warningBlock}`;

await Promise.all([
  writeFile(csvOutPath, csv, "utf8"),
  writeFile(summaryPath, summary, "utf8"),
]);

console.log(
  `PASS: Audited ${seenAppIds.size} apps (${rows.length} prepaid plans) | ` +
    `CONFIGURED=${configuredStatusCount}, NOT_CONFIGURED=${notConfiguredStatusCount}, ` +
    `VERIFIED=${verifiedStatusCount} | CSV matched=${sourceCsvByKey ? csvMatches : "skipped"} | 0 errors.`
);
