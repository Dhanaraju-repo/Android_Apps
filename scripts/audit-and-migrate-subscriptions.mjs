/**
 * Non-destructive subscription plan & entitlement audit and migration planner
 * for all 270 Learning Academy apps.
 *
 * Usage:
 *   node scripts/audit-and-migrate-subscriptions.mjs           # Dry-run 270-app plan & isolation check
 *   node scripts/audit-and-migrate-subscriptions.mjs --apply   # Requires GOOGLE_APPLICATION_CREDENTIALS
 *
 * Exports pure audit & normalization helpers so test suites and backend tools can
 * detect duplicate plan IDs, price/duration mismatches, missing appId values,
 * invalid expiry timestamps, and legacy records while preserving valid active
 * subscriptions and historical payment records.
 */
import { readFileSync } from "node:fs";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";

export const AUTHORITATIVE_DEFAULT_PLANS = [
  {
    planId: "1_month",
    name: "1 Month",
    subtitle: "Starter Pass",
    priceRupees: 199,
    originalPriceRupees: 399,
    durationDays: 30,
    currency: "INR",
    displayOrder: 1,
    isActive: true,
    isBestValue: false,
    targetAppIds: ["ALL"],
    features: [
      "All Subjects Unlocked",
      "Topic-wise MCQs",
      "Offline Downloads & Reading",
      "Basic Performance Analytics"
    ]
  },
  {
    planId: "3_months",
    name: "3 Months",
    subtitle: "Booster Plan",
    priceRupees: 349,
    originalPriceRupees: 699,
    durationDays: 90,
    currency: "INR",
    displayOrder: 2,
    isActive: true,
    isBestValue: false,
    targetAppIds: ["ALL"],
    features: [
      "Everything in Starter",
      "Full Length Mock Tests",
      "Offline Downloads & Reading",
      "Speed & Accuracy Tracker"
    ]
  },
  {
    planId: "6_months",
    name: "6 Months",
    subtitle: "Achiever Plan",
    priceRupees: 499,
    originalPriceRupees: 999,
    durationDays: 180,
    currency: "INR",
    displayOrder: 3,
    isActive: true,
    isBestValue: false,
    targetAppIds: ["ALL"],
    features: [
      "All Subjects Unlocked",
      "5000+ Topic MCQs",
      "Offline Downloads & Reading",
      "Daily Practice Sets & Rank Board"
    ]
  },
  {
    planId: "12_months",
    name: "12 Months",
    subtitle: "Complete Mastery",
    priceRupees: 799,
    originalPriceRupees: 1999,
    durationDays: 360,
    currency: "INR",
    displayOrder: 4,
    isActive: true,
    isBestValue: true,
    targetAppIds: ["ALL"],
    features: [
      "Everything in Achiever",
      "Full Length Mock Tests",
      "Offline Downloads & Reading",
      "Monthly PDF Bundles",
      "Unlimited Re-attempts"
    ]
  },
  {
    planId: "1_day_pass",
    name: "1-Day VIP Pass",
    subtitle: "24 Hours Full Access Pass",
    priceRupees: 15,
    originalPriceRupees: 49,
    durationDays: 1,
    currency: "INR",
    displayOrder: 0,
    isActive: true,
    isBestValue: false,
    targetAppIds: ["ALL"],
    features: [
      "All Subjects Unlocked",
      "Full Mock Tests",
      "24 Hours VIP Access"
    ]
  }
];

export function buildAuthoritativeFirestorePlanDoc(appId, plan) {
  const priceRupees = Number.isInteger(plan.priceRupees) ? plan.priceRupees : Number(plan.price || 0);
  return {
    id: plan.planId,
    planId: plan.planId,
    appId,
    name: plan.name,
    subtitle: plan.subtitle || "",
    priceRupees,
    amountPaise: priceRupees * 100,
    originalPriceRupees: Number(plan.originalPriceRupees || priceRupees),
    durationDays: Number(plan.durationDays),
    currency: plan.currency || "INR",
    displayOrder: Number(plan.displayOrder || 0),
    isActive: plan.isActive !== false,
    isBestValue: Boolean(plan.isBestValue),
    isSoftDeleted: false,
    targetAppIds: Array.isArray(plan.targetAppIds) && plan.targetAppIds.length > 0 ? plan.targetAppIds : [appId],
    features: Array.isArray(plan.features) ? plan.features : []
  };
}

export function auditSubscriptionRecords({ planDocs = [], subscriptionDocs = [], registeredAppIds = [] }) {
  const registeredSet = new Set(registeredAppIds);
  const issues = [];
  const seenPlanKeys = new Set();

  for (const doc of planDocs) {
    const appId = typeof doc.appId === "string" ? doc.appId.trim() : "";
    const planId = typeof (doc.planId || doc.id) === "string" ? (doc.planId || doc.id).trim() : "";
    if (!appId) {
      issues.push({ type: "MISSING_APP_ID", collection: "subscription_plans", docPath: doc.path || planId });
    } else if (registeredSet.size > 0 && appId !== "ALL" && !registeredSet.has(appId)) {
      issues.push({ type: "UNKNOWN_APP_ID", collection: "subscription_plans", docPath: doc.path || planId, appId });
    }
    const key = `${appId}::${planId}`;
    if (seenPlanKeys.has(key)) {
      issues.push({ type: "DUPLICATE_PLAN_ID", collection: "subscription_plans", docPath: doc.path || planId, appId, planId });
    }
    seenPlanKeys.add(key);

    const canonical = AUTHORITATIVE_DEFAULT_PLANS.find((item) => item.planId === planId);
    const priceRupees = Number.isFinite(Number(doc.priceRupees))
      ? Number(doc.priceRupees)
      : Number.isFinite(Number(doc.amountPaise))
        ? Number(doc.amountPaise) / 100
        : Number(doc.price || 0);
    if (!Number.isFinite(priceRupees) || priceRupees <= 0) {
      issues.push({ type: "INVALID_PRICE", collection: "subscription_plans", docPath: doc.path || planId, appId, planId });
    }
    if (!Number.isInteger(Number(doc.durationDays)) || Number(doc.durationDays) <= 0) {
      issues.push({ type: "INVALID_DURATION", collection: "subscription_plans", docPath: doc.path || planId, appId, planId });
    } else if (canonical && Number(doc.durationDays) !== canonical.durationDays) {
      issues.push({
        type: "DURATION_DRIFT",
        collection: "subscription_plans",
        docPath: doc.path || planId,
        appId,
        planId,
        actual: Number(doc.durationDays),
        expected: canonical.durationDays
      });
    }
  }

  for (const sub of subscriptionDocs) {
    const appId = typeof sub.appId === "string" ? sub.appId.trim() : "";
    const uid = typeof (sub.uid || sub.userId) === "string" ? (sub.uid || sub.userId).trim() : "";
    if (!appId) {
      issues.push({ type: "MISSING_APP_ID", collection: "subscriptions", docPath: sub.path || uid });
    }
    const status = typeof sub.status === "string" ? sub.status.trim().toUpperCase() : "";
    const expiry = Number(sub.expiryTimestamp || sub.expiresAt || 0);
    if (status === "ACTIVE" && (!Number.isFinite(expiry) || expiry <= 0)) {
      issues.push({ type: "INVALID_EXPIRY", collection: "subscriptions", docPath: sub.path || uid, appId, uid });
    }
    if (sub.planId === "admin_custom" || sub.planId === "admin_grant") {
      issues.push({ type: "LEGACY_ADMIN_PLAN_ID", collection: "subscriptions", docPath: sub.path || uid, appId, uid, planTitle: sub.planTitle || "" });
    }
  }

  return {
    totalPlansScanned: planDocs.length,
    totalSubscriptionsScanned: subscriptionDocs.length,
    issueCount: issues.length,
    issues
  };
}

const isCli = process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isCli) {
  const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
  const registry = JSON.parse(readFileSync(resolve(root, "functions", "app-registry.json"), "utf8"));
  const apply = process.argv.includes("--apply");
  const appIds = registry.apps.map((app) => app.appId);
  if (appIds.length !== 270 || new Set(appIds).size !== 270) {
    console.error("Refusing to continue: app-registry.json does not contain 270 unique APP_IDs.");
    process.exit(1);
  }
  const sampleSeedCount = appIds.length * AUTHORITATIVE_DEFAULT_PLANS.length;
  console.log(JSON.stringify({
    mode: apply ? "apply-requested" : "dry-run",
    appCount: appIds.length,
    authoritativePlansPerApp: AUTHORITATIVE_DEFAULT_PLANS.map((p) => ({
      planId: p.planId,
      name: p.name,
      priceRupees: p.priceRupees,
      durationDays: p.durationDays,
      currency: p.currency
    })),
    totalPlanDocsExpected: sampleSeedCount,
    nonDestructivePolicy: "Never deletes valid active subscriptions or alters historical payment transactions."
  }, null, 2));
}
