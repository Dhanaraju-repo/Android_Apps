#!/usr/bin/env node

import { readFile, writeFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";
import {
  classifyPricingTier,
  getExamCategory,
  getPlanPricing,
  PLAN_IDS,
  PRICING_TIERS,
} from "./subscription-pricing-policy.mjs";

const ROOT = resolve(import.meta.dirname, "..");
const APP_CATALOG_PATH = resolve(ROOT, "app/src/main/assets/apps_config.json");
const BILLING_CONFIG_PATH = resolve(ROOT, "config/google-play-billing.json");
const COMPACT_CATALOG_PATH = resolve(
  ROOT,
  "app/src/main/assets/subscription_pricing_catalog.json",
);
const CSV_PATH = resolve(ROOT, "learning-academy-subscription-pricing.csv");
const MARKDOWN_PATH = resolve(ROOT, "learning-academy-subscription-pricing.md");
const JSON_PATH = resolve(ROOT, "learning-academy-subscription-pricing.json");
const EXPECTED_APP_COUNT = 264;
const APPSC_G2_ID = "andhra-pradesh-appsc-group-2";
const APPSC_G2_PRESERVED = {
  "1_month": {
    productId: "appsc_g2_sub_1m",
    basePlanId: "monthly-plan",
    priceInr: 299,
  },
  "3_months": {
    productId: "appsc_g2_sub_3m",
    basePlanId: "quarterly-plan",
    priceInr: 799,
  },
  "6_months": {
    productId: "appsc_g2_sub_6m",
    basePlanId: "half-yearly-plan",
    priceInr: 1499,
  },
  "12_months": {
    productId: "appsc_g2_sub_12m",
    basePlanId: "appsc-g2-annual-plan",
    priceInr: 2499,
  },
};
const DURATIONS = {
  "1_month": "1 Month",
  "3_months": "3 Months",
  "6_months": "6 Months",
  "12_months": "12 Months",
};

const csvValue = (value) => `"${String(value ?? "").replaceAll('"', '""')}"`;
const formattedInr = (amount) => amount.toLocaleString("en-IN");
const idStatus = (plan, idField, referenceField) =>
  plan[idField]
    ? plan[`${idField}Verified`]
      ? "Console-verified ID"
      : "Configured ID; verification pending"
    : plan[referenceField]
      ? "Reference ID; verify in Play Console"
      : "Missing";

export function createPricingExports(apps, billingConfig, compactCatalog) {
  if (!Array.isArray(apps) || apps.length !== EXPECTED_APP_COUNT) {
    throw new Error(`Expected ${EXPECTED_APP_COUNT} registered apps.`);
  }
  if (Object.keys(billingConfig.apps || {}).length !== EXPECTED_APP_COUNT) {
    throw new Error(`Expected ${EXPECTED_APP_COUNT} billing-config apps.`);
  }
  if (Object.keys(compactCatalog.apps || {}).length !== EXPECTED_APP_COUNT) {
    throw new Error(`Expected ${EXPECTED_APP_COUNT} compact-catalog apps.`);
  }

  const appIds = new Set();
  const productOwners = new Map();
  const changedPlanKeys = [];
  const unchangedPlanKeys = [];
  const increasedPlanKeys = [];
  const decreasedPlanKeys = [];
  const rows = [];
  const appExports = [];

  for (const app of apps) {
    if (!app.id || !app.name || !app.package || appIds.has(app.id)) {
      throw new Error(`Missing or duplicate app identity: ${app.id || "(no app id)"}`);
    }
    appIds.add(app.id);
    const config = billingConfig.apps[app.id];
    const compact = compactCatalog.apps[app.id];
    if (!config || !compact || config.packageName !== app.package) {
      throw new Error(`Missing catalog entry or package mismatch for ${app.id}.`);
    }

    const tier = classifyPricingTier(app);
    const examCategoryPricingTier = `${getExamCategory(app, tier)} (${tier})`;
    if (!Object.hasOwn(PRICING_TIERS, tier)) {
      throw new Error(`${app.id}: unknown pricing tier '${tier}'.`);
    }
    const planIds = Object.keys(config.plans || {});
    if (planIds.length !== PLAN_IDS.length || PLAN_IDS.some((id) => !config.plans[id])) {
      throw new Error(`${app.id}: expected exactly the four supported subscription plans.`);
    }
    if (compact.plans && Object.keys(compact.plans).length !== PLAN_IDS.length) {
      throw new Error(`${app.id}: compact catalog must have exactly four plans.`);
    }

    config.pricingTier = tier;
    compact.tier = tier;
    const exportedPlans = [];
    for (const planId of PLAN_IDS) {
      const plan = config.plans[planId];
      const compactPlan = compact.plans?.[planId];
      if (!compactPlan) throw new Error(`${app.id}.${planId}: missing compact catalog mapping.`);

      const expected = getPlanPricing(tier, planId);
      const previousPriceInr = Number.isSafeInteger(plan.previousPriceInr)
        ? plan.previousPriceInr
        : plan.priceInr;
      if (!Number.isSafeInteger(previousPriceInr) || previousPriceInr <= 0) {
        throw new Error(`${app.id}.${planId}: invalid previous price.`);
      }

      const productId = plan.productId || plan.productIdReference || "";
      const basePlanId = plan.basePlanId || plan.basePlanIdReference || "";
      if (!productId || !basePlanId) {
        throw new Error(`${app.id}.${planId}: missing Product ID or Base Plan ID.`);
      }
      if (
        (plan.productId && plan.productIdReference && plan.productId !== plan.productIdReference) ||
        (plan.basePlanId && plan.basePlanIdReference && plan.basePlanId !== plan.basePlanIdReference)
      ) {
        throw new Error(`${app.id}.${planId}: configured IDs do not match their preserved references.`);
      }
      const productOwner = productOwners.get(productId);
      if (productOwner) {
        throw new Error(`Duplicate Product ID '${productId}' in ${productOwner} and ${app.id}.${planId}.`);
      }
      productOwners.set(productId, `${app.id}.${planId}`);

      const preserved = app.id === APPSC_G2_ID ? APPSC_G2_PRESERVED[planId] : null;
      if (
        preserved &&
        (productId !== preserved.productId ||
          basePlanId !== preserved.basePlanId ||
          expected.priceInr !== preserved.priceInr)
      ) {
        throw new Error(`APPSC Group-2 ${planId} Product ID, Base Plan ID, or price changed.`);
      }

      const planKey = `${app.id}.${planId}`;
      if (previousPriceInr < expected.priceInr) {
        increasedPlanKeys.push(planKey);
        changedPlanKeys.push(planKey);
      } else if (previousPriceInr > expected.priceInr) {
        decreasedPlanKeys.push(planKey);
        changedPlanKeys.push(planKey);
      } else {
        unchangedPlanKeys.push(planKey);
      }
      plan.previousPriceInr = previousPriceInr;
      plan.priceInr = expected.priceInr;
      plan.listPriceInr = expected.listPriceInr;
      compactPlan.p = expected.priceInr;
      compactPlan.lp = expected.listPriceInr;
      compactPlan.bp = plan.billingPeriod;
      compactPlan.st = plan.configurationStatus;

      const productIdStatus = idStatus(plan, "productId", "productIdReference");
      const basePlanIdStatus = idStatus(plan, "basePlanId", "basePlanIdReference");
      const exportedPlan = {
        appId: app.id,
        appName: app.name,
        packageName: app.package,
        examCategoryPricingTier,
        pricingTier: tier,
        productId,
        basePlanId,
        productIdStatus,
        basePlanIdStatus,
        planId,
        subscriptionDuration: DURATIONS[planId],
        previousPriceInr,
        revisedPriceInr: expected.priceInr,
      };
      rows.push(exportedPlan);
      exportedPlans.push(exportedPlan);
    }
    appExports.push({
      appId: app.id,
      appName: app.name,
      packageName: app.package,
      examCategoryPricingTier,
      pricingTier: tier,
      plans: exportedPlans,
    });
  }

  for (const appId of Object.keys(billingConfig.apps)) {
    if (!appIds.has(appId)) throw new Error(`Billing config has unregistered app '${appId}'.`);
  }
  for (const appId of Object.keys(compactCatalog.apps)) {
    if (!appIds.has(appId)) throw new Error(`Compact catalog has unregistered app '${appId}'.`);
  }

  const rowHeaders = [
    ["appName", "App Name"],
    ["packageName", "Package Name"],
    ["examCategoryPricingTier", "Exam Category / Pricing Tier"],
    ["productId", "Product ID"],
    ["basePlanId", "Base Plan ID"],
    ["subscriptionDuration", "Subscription Duration"],
    ["previousPriceInr", "Previous Price (INR)"],
    ["revisedPriceInr", "Revised Price (INR)"],
    ["appId", "App ID"],
    ["planId", "Plan ID"],
    ["productIdStatus", "Product ID Status"],
    ["basePlanIdStatus", "Base Plan ID Status"],
  ];
  const csv = [
    rowHeaders.map(([, title]) => csvValue(title)).join(","),
    ...rows.map((row) =>
      rowHeaders.map(([key]) => csvValue(row[key])).join(","),
    ),
    "",
  ].join("\n");

  const summaryByTier = Object.fromEntries(
    Object.keys(PRICING_TIERS).map((tier) => [
      tier,
      appExports.filter((app) => app.pricingTier === tier).length,
    ]),
  );
  const markdown = [
    "# Learning Academy Subscription Pricing",
    "",
    "> Prepared local pricing files only. Google Play Console prices have not been changed.",
    "> Product/Base Plan IDs marked as references are proposed mappings and must be checked",
    "> against the matching app in Play Console before use. Existing configured IDs are preserved.",
    "",
    "## Tier schedule (INR)",
    "",
    "| Tier | Exam profile | 1 Month | 3 Months | 6 Months | 12 Months |",
    "|---|---|---:|---:|---:|---:|",
    ...Object.entries(PRICING_TIERS).map(([tier, value]) =>
      `| ${tier} | ${value.description} | ${formattedInr(value.prices[0])} | ${formattedInr(value.prices[1])} | ${formattedInr(value.prices[2])} | ${formattedInr(value.prices[3])} |`,
    ),
    "",
    "## Classification basis",
    "",
    "Tiering uses exam structure and target-post seniority: national/state civil services and PSC Group 1/Class 1/Group A are Tier 1; PSC Group 2/Group B and comparable SI, ranger, and departmental officer tracks are Tier 2; Group 3/4, SSC/railway, and teaching tracks are Tier 3; constable, guard/watcher, Group D/MTS, and comparable basic recruitment are Tier 4. Broad eligibility or recruitment-board apps are placed by the level of the relevant exam track rather than the state/app title.",
    "",
    "Every longer-duration plan is priced below buying the monthly plan for the same total duration.",
    "",
    `- Apps: **${appExports.length}**`,
    `- Existing app-plan mappings: **${rows.length}**`,
    `- Revised plan prices: **${changedPlanKeys.length}**`,
    `- Unchanged plan prices: **${unchangedPlanKeys.length}**`,
    `- Price increases: **${increasedPlanKeys.length}**`,
    `- Price decreases: **${decreasedPlanKeys.length}**`,
    `- Tier counts: ${Object.entries(summaryByTier).map(([tier, count]) => `${tier}: ${count}`).join("; ")}`,
    "",
    "## App-by-app Google Play Console reference",
    "",
    ...appExports.flatMap((app) => [
      `### ${app.appName}`,
      "",
      `- Package Name: \`${app.packageName}\``,
      `- Exam Category / Pricing Tier: ${app.examCategoryPricingTier}`,
      "",
      ...app.plans.flatMap((plan) => [
        `**${plan.subscriptionDuration}**`,
        `- Product ID: \`${plan.productId}\` (${plan.productIdStatus})`,
        `- Base Plan ID: \`${plan.basePlanId}\` (${plan.basePlanIdStatus})`,
        `- Previous Price: ₹${formattedInr(plan.previousPriceInr)}`,
        `- Revised Price (INR): ₹${formattedInr(plan.revisedPriceInr)}`,
        "",
      ]),
    ]),
  ].join("\n");

  const json = {
    schemaVersion: 1,
    source: "config/google-play-billing.json",
    currency: "INR",
    consoleStatus: "PREPARED_NOT_PUBLISHED",
    tierSchedule: Object.fromEntries(
      Object.entries(PRICING_TIERS).map(([tier, value]) => [
        tier,
        { description: value.description, pricesInr: value.prices },
      ]),
    ),
    summary: {
      appCount: appExports.length,
      planCount: rows.length,
      changedPlanCount: changedPlanKeys.length,
      unchangedPlanCount: unchangedPlanKeys.length,
      increasedPlanCount: increasedPlanKeys.length,
      decreasedPlanCount: decreasedPlanKeys.length,
      tierCounts: summaryByTier,
    },
    apps: appExports,
  };

  return {
    csv,
    markdown,
    json: `${JSON.stringify(json, null, 2)}\n`,
    changedPlanKeys,
    unchangedPlanKeys,
    increasedPlanKeys,
    decreasedPlanKeys,
    appCount: appExports.length,
    planCount: rows.length,
    tierCounts: summaryByTier,
    updatedBillingConfig: billingConfig,
    updatedCompactCatalog: compactCatalog,
  };
}

export async function generatePricingFiles() {
  const [apps, billingConfig, compactCatalog] = await Promise.all([
    readFile(APP_CATALOG_PATH, "utf8").then(JSON.parse),
    readFile(BILLING_CONFIG_PATH, "utf8").then(JSON.parse),
    readFile(COMPACT_CATALOG_PATH, "utf8").then(JSON.parse),
  ]);
  const result = createPricingExports(apps, billingConfig, compactCatalog);
  await Promise.all([
    writeFile(BILLING_CONFIG_PATH, `${JSON.stringify(result.updatedBillingConfig, null, 2)}\n`),
    writeFile(COMPACT_CATALOG_PATH, `${JSON.stringify(result.updatedCompactCatalog)}\n`),
    writeFile(CSV_PATH, result.csv),
    writeFile(MARKDOWN_PATH, result.markdown),
    writeFile(JSON_PATH, result.json),
  ]);
  console.log(
    `Generated ${result.appCount} apps / ${result.planCount} plans; ` +
      `${result.changedPlanKeys.length} changed, ${result.unchangedPlanKeys.length} unchanged.`,
  );
  console.log(`Tier counts: ${JSON.stringify(result.tierCounts)}`);
  console.log(
    `Price changes: ${result.increasedPlanKeys.length} increased, ` +
      `${result.decreasedPlanKeys.length} decreased.`,
  );
  console.log("Google Play Console was not updated.");
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  await generatePricingFiles();
}
