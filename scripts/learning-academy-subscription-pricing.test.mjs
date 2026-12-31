import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import test from "node:test";
import { createPricingExports } from "./generate-learning-academy-subscription-pricing.mjs";
import {
  classifyPricingTier,
  getExamCategory,
  getPlanPricing,
  PLAN_IDS,
  PRICING_TIERS,
} from "./subscription-pricing-policy.mjs";

const ROOT = resolve(import.meta.dirname, "..");

test("classifies exam tracks by exam structure and career role", () => {
  assert.equal(classifyPricingTier({ id: "central-upsc-upsc-civil-services" }), "Tier 1");
  assert.equal(classifyPricingTier({ id: "andhra-pradesh-appsc-group-2" }), "Tier 2");
  assert.equal(classifyPricingTier({ id: "tamil-nadu-tnpsc-group-2" }), "Tier 2");
  assert.equal(classifyPricingTier({ id: "karnataka-kpsc-group-a" }), "Tier 1");
  assert.equal(classifyPricingTier({ id: "central-ssc-ssc-cgl" }), "Tier 3");
  assert.equal(classifyPricingTier({ id: "andhra-pradesh-appsc-group-4" }), "Tier 3");
  assert.equal(classifyPricingTier({ id: "central-ssc-ssc-gd-constable" }), "Tier 4");
  assert.equal(classifyPricingTier({ id: "andhra-pradesh-ap-forest-beat-officer" }), "Tier 4");
  assert.equal(getExamCategory({ id: "andhra-pradesh-ap-tet", name: "AP TET" }), "Teaching eligibility and teacher recruitment");
  assert.equal(getExamCategory({ id: "central-ssc-ssc-gd-constable" }), "Police and security constable recruitment");
});

test("all tier schedules discount longer prepaid access against monthly pricing", () => {
  for (const [tier, schedule] of Object.entries(PRICING_TIERS)) {
    for (let index = 1; index < PLAN_IDS.length; index++) {
      const monthlyEquivalent = schedule.prices[0] * (index === 1 ? 3 : index === 2 ? 6 : 12);
      assert.ok(schedule.prices[index] < monthlyEquivalent, `${tier} ${PLAN_IDS[index]}`);
      assert.ok(schedule.listPrices[index] > schedule.prices[index], `${tier} list price ${PLAN_IDS[index]}`);
      assert.deepEqual(getPlanPricing(tier, PLAN_IDS[index]), {
        priceInr: schedule.prices[index],
        listPriceInr: schedule.listPrices[index],
      });
    }
  }
});

test("exports exactly 1,056 plans with scoped IDs and preserves APPSC Group-2", async () => {
  const [apps, billing, compact, existingExports] = await Promise.all([
    readFile(resolve(ROOT, "app/src/main/assets/apps_config.json"), "utf8").then(JSON.parse),
    readFile(resolve(ROOT, "config/google-play-billing.json"), "utf8").then(JSON.parse),
    readFile(resolve(ROOT, "app/src/main/assets/subscription_pricing_catalog.json"), "utf8").then(JSON.parse),
    readFile(resolve(ROOT, "learning-academy-subscription-pricing.json"), "utf8").then(JSON.parse),
  ]);
  const result = createPricingExports(apps, billing, compact);
  const exportedPlans = existingExports.apps.flatMap((app) => app.plans);

  assert.equal(result.appCount, 264);
  assert.equal(result.planCount, 1056);
  assert.equal(exportedPlans.length, 1056);
  assert.equal(new Set(exportedPlans.map((plan) => plan.productId)).size, 1056);
  assert.equal(result.changedPlanKeys.length, 1052);
  assert.equal(result.unchangedPlanKeys.length, 4);
  assert.equal(result.increasedPlanKeys.length, 300);
  assert.equal(result.decreasedPlanKeys.length, 752);
  assert.deepEqual(result.tierCounts, {
    "Tier 1": 28,
    "Tier 2": 48,
    "Tier 3": 117,
    "Tier 4": 71,
  });

  const appsc = existingExports.apps.find((app) => app.appId === "andhra-pradesh-appsc-group-2");
  assert.deepEqual(
    appsc.plans.map(({ productId, basePlanId, revisedPriceInr }) => ({
      productId,
      basePlanId,
      revisedPriceInr,
    })),
    [
      { productId: "appsc_g2_sub_1m", basePlanId: "monthly-plan", revisedPriceInr: 299 },
      { productId: "appsc_g2_sub_3m", basePlanId: "quarterly-plan", revisedPriceInr: 799 },
      { productId: "appsc_g2_sub_6m", basePlanId: "half-yearly-plan", revisedPriceInr: 1499 },
      { productId: "appsc_g2_sub_12m", basePlanId: "appsc-g2-annual-plan", revisedPriceInr: 2499 },
    ],
  );
  assert.ok(appsc.plans.every((plan) => plan.previousPriceInr === plan.revisedPriceInr));
  assert.ok(exportedPlans.every((plan) => plan.productId && plan.basePlanId));
  assert.ok(exportedPlans.every((plan) => plan.productIdStatus));
  assert.ok(exportedPlans.every((plan) => plan.basePlanIdStatus));
  assert.ok(result.markdown.includes("Google Play Console prices have not been changed."));
});
