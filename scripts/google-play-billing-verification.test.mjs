import assert from "node:assert/strict";
import test from "node:test";
import {
  applyAppscGroup2Verification,
  verifyAppscGroup2Plans,
} from "./verify-appsc-group-2-google-play-billing.mjs";

const app = {
  packageName: "com.independent.examapps.andhrapradesh.appscgroup2",
  plans: {
    "1_month": { productId: "appsc_g2_sub_1m", basePlanId: "monthly-plan", priceInr: 299 },
    "3_months": { productId: "appsc_g2_sub_3m", basePlanId: "quarterly-plan", priceInr: 799 },
    "6_months": { productId: "appsc_g2_sub_6m", basePlanId: "half-yearly-plan", priceInr: 1499 },
    "12_months": { productId: "appsc_g2_sub_12m", basePlanId: "appsc-g2-annual-plan", priceInr: 2499 },
  },
};

function createManifest() {
  return {
    apps: {
      "andhra-pradesh-appsc-group-2": {
        plans: Object.fromEntries(Object.entries(app.plans).map(([id, plan]) => [
          id,
          {
            ...plan,
            configurationStatus: "CONFIGURED",
            productIdVerified: false,
            basePlanIdVerified: false,
          },
        ])),
      },
    },
  };
}

function createPricingCatalog() {
  return {
    apps: {
      "andhra-pradesh-appsc-group-2": {
        plans: Object.fromEntries(Object.keys(app.plans).map((id) => [id, { st: "CONFIGURED" }])),
      },
    },
  };
}

test("verifies exact products and only ACTIVE matching base plans", async () => {
  const productRequests = [];
  const api = {
    getSubscriptionProduct: async (_packageName, productId) => {
      productRequests.push(productId);
      return {
        productId,
        basePlans: [{
          basePlanId: app.plans[
            Object.keys(app.plans).find((id) => app.plans[id].productId === productId)
          ].basePlanId,
          state: "ACTIVE",
        }],
      };
    },
  };
  const results = await verifyAppscGroup2Plans(api, app);

  assert.equal(results.length, 4);
  assert.deepEqual(productRequests.sort(), Object.values(app.plans).map(({ productId }) => productId).sort());
  assert.ok(results.every((result) => result.productIdVerified === true));
  assert.ok(results.every((result) => result.basePlanIdVerified === true));
  assert.ok(results.every((result) => result.activeStatus === "ACTIVE"));

  const manifest = createManifest();
  const pricingCatalog = createPricingCatalog();
  assert.equal(applyAppscGroup2Verification(manifest, pricingCatalog, results), true);
  assert.ok(Object.values(manifest.apps["andhra-pradesh-appsc-group-2"].plans)
    .every((plan) => plan.configurationStatus === "VERIFIED AGAINST PLAY CONSOLE"));
  assert.ok(Object.values(pricingCatalog.apps["andhra-pradesh-appsc-group-2"].plans)
    .every((plan) => plan.st === "VERIFIED AGAINST PLAY CONSOLE"));
  assert.deepEqual(
    Object.values(manifest.apps["andhra-pradesh-appsc-group-2"].plans)
      .map(({ productId, basePlanId, priceInr }) => ({ productId, basePlanId, priceInr })),
    Object.values(app.plans).map(({ productId, basePlanId, priceInr }) => ({
      productId,
      basePlanId,
      priceInr,
    })),
  );
});

test("does not verify mismatched Product IDs or Base Plan IDs", async () => {
  const api = {
    getSubscriptionProduct: async () => ({
      productId: "other_product",
      basePlans: [{ basePlanId: "other_base_plan", state: "ACTIVE" }],
    }),
  };
  const results = await verifyAppscGroup2Plans(api, app);

  assert.ok(results.every((result) => result.productIdVerified === false));
  assert.ok(results.every((result) => result.basePlanIdVerified === false));
  assert.ok(results.every((result) => result.productConsoleStatus === "MISMATCH"));
  assert.ok(results.every((result) => result.basePlanConsoleStatus === "NOT FOUND"));
});

test("does not mark non-active base plans verified", async () => {
  const api = {
    getSubscriptionProduct: async (_packageName, productId) => ({
      productId,
      basePlans: [{
        basePlanId: app.plans[
          Object.keys(app.plans).find((id) => app.plans[id].productId === productId)
        ].basePlanId,
        state: "INACTIVE",
      }],
    }),
  };
  const results = await verifyAppscGroup2Plans(api, app);

  assert.ok(results.every((result) => result.productIdVerified === true));
  assert.ok(results.every((result) => result.basePlanIdVerified === false));
  assert.ok(results.every((result) => result.activeStatus === "INACTIVE"));
});

test("requires an exact Base Plan ID match even when another plan is ACTIVE", async () => {
  const api = {
    getSubscriptionProduct: async (_packageName, productId) => ({
      productId,
      basePlans: [
        { basePlanId: `${app.plans["1_month"].basePlanId}-other`, state: "ACTIVE" },
      ],
    }),
  };
  const results = await verifyAppscGroup2Plans(api, app);

  assert.ok(results.every((result) => result.productIdVerified === true));
  assert.ok(results.every((result) => result.basePlanIdVerified === false));
  assert.ok(results.every((result) => result.basePlanConsoleStatus === "NOT FOUND"));
});

test("does not change metadata when Publisher API responses are unavailable", async () => {
  const api = {
    getSubscriptionProduct: async () => {
      throw {
        response: {
          status: 403,
          data: {
            error: {
              status: "PERMISSION_DENIED",
              message: "Request had insufficient authentication scopes.",
              errors: [{ reason: "insufficientPermissions", domain: "global" }],
            },
          },
        },
      };
    },
  };
  const results = await verifyAppscGroup2Plans(api, app);
  const manifest = createManifest();
  const pricingCatalog = createPricingCatalog();
  manifest.apps["andhra-pradesh-appsc-group-2"].plans["1_month"].productIdVerified = true;

  assert.ok(results.every((result) => result.productIdVerified === null));
  assert.ok(results.every((result) => result.basePlanIdVerified === null));
  assert.ok(results.every((result) => result.productConsoleStatus ===
    "UNVERIFIED (HTTP_403 (PERMISSION_DENIED; insufficientPermissions: Request had insufficient authentication scopes.))"));
  assert.equal(applyAppscGroup2Verification(manifest, pricingCatalog, results), false);
  assert.equal(
    manifest.apps["andhra-pradesh-appsc-group-2"].plans["1_month"].productIdVerified,
    true,
  );
  assert.ok(Object.values(manifest.apps["andhra-pradesh-appsc-group-2"].plans)
    .every((plan) => plan.configurationStatus === "CONFIGURED"));
});
