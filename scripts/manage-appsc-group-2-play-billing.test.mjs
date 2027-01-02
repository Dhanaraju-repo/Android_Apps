import assert from "node:assert/strict";
import test from "node:test";
import {
  PACKAGE_NAME,
  REQUIRED_PLANS,
  reconcileAppscGroup2,
  retryGet,
} from "./manage-appsc-group-2-play-billing.mjs";

const APP_ID = "andhra-pradesh-appsc-group-2";
const app = { id: APP_ID, package: PACKAGE_NAME };
const manifest = {
  apps: {
    [APP_ID]: {
      plans: Object.fromEntries(REQUIRED_PLANS.map((plan, index) => [plan.planKey, {
        productId: plan.productId,
        basePlanId: plan.basePlanId,
        billingPeriod: plan.period,
        priceInr: plan.priceInr,
        planType: "PREPAID",
        autoRenewal: false,
        countryAvailability: "IN",
        currency: "INR",
        productName: `APPSC Group 2 ${plan.planKey}`,
        offerId: "",
        displayOrder: index + 1,
      }])),
    },
  },
};

function clone(value) {
  return JSON.parse(JSON.stringify(value));
}

function planFor(target, { state = "ACTIVE", price = target.priceInr, region = "IN", otherAvailable = false } = {}) {
  return {
    basePlanId: target.basePlanId,
    state,
    prepaidBasePlanType: { billingPeriodDuration: target.period },
    regionalConfigs: [{
      regionCode: region,
      newSubscriberAvailability: true,
      price: { currencyCode: "INR", units: String(price), nanos: 0 },
    }],
    otherRegionsConfig: { newSubscriberAvailability: otherAvailable },
  };
}

function legacyAnnual() {
  return {
    basePlanId: "annual-plan",
    state: "INACTIVE",
    prepaidBasePlanType: { billingPeriodDuration: "P1M" },
    regionalConfigs: [{
      regionCode: "IN",
      newSubscriberAvailability: true,
      price: { currencyCode: "INR", units: "2499", nanos: 0 },
    }],
    otherRegionsConfig: { newSubscriberAvailability: false },
  };
}

function productFor(target, options = {}) {
  const product = {
    packageName: PACKAGE_NAME,
    productId: target.productId,
    listings: [{ languageCode: "te", title: `Existing ${target.planKey}` }],
    basePlans: options.basePlans || [planFor(target, options)],
  };
  if (target.planKey === "12_months" && !product.basePlans.some((plan) => plan.basePlanId === "annual-plan")) {
    product.basePlans.push(legacyAnnual());
  }
  return product;
}

function createApi(products) {
  const state = new Map(products.map((product) => [product.productId, clone(product)]));
  const calls = [];
  const api = async (request) => {
    calls.push(clone(request));
    if (request.method === "GET" && request.url.endsWith("/subscriptions")) {
      return { subscriptions: [...state.values()] };
    }
    const productMatch = request.url.match(/\/subscriptions\/([^/?]+)$/);
    if (request.method === "GET" && productMatch) {
      const product = state.get(decodeURIComponent(productMatch[1]));
      if (!product) throw { response: { status: 404 } };
      return clone(product);
    }
    if (request.method === "POST" && request.url.endsWith("/subscriptions")) {
      const product = clone(request.data);
      state.set(product.productId, product);
      return clone(product);
    }
    if (request.method === "PATCH" && productMatch) {
      const product = state.get(decodeURIComponent(productMatch[1]));
      if (!product) throw { response: { status: 404 } };
      if (request.params.updateMask === "listings") product.listings = clone(request.data.listings);
      else {
        const states = new Map((product.basePlans || []).map((plan) => [plan.basePlanId, plan.state]));
        product.basePlans = clone(request.data.basePlans).map((plan) => ({
          ...plan,
          ...(states.has(plan.basePlanId) ? { state: states.get(plan.basePlanId) } : {}),
        }));
      }
      return clone(product);
    }
    throw new Error(`Unexpected mock API call: ${request.method} ${request.url}`);
  };
  return { api, calls, state };
}

function allCorrectProducts() {
  return REQUIRED_PLANS.map((target) => productFor(target));
}

test("reconciles only the exact APPSC package and skips already-correct plans", async () => {
  const { api, calls } = createApi(allCorrectProducts());
  const result = await reconcileAppscGroup2(api, { catalog: [app], manifest });
  assert.equal(result.packageName, PACKAGE_NAME);
  assert.equal(result.operations.length, 4);
  assert.ok(result.operations.every((operation) => operation.status === "skipped_already_correct"));
  assert.ok(calls.every((call) => call.method === "GET" && call.url.includes(encodeURIComponent(PACKAGE_NAME))));
  assert.ok(calls.every((call) => !call.url.includes("google-services") && !call.url.includes("other")));
  await assert.rejects(reconcileAppscGroup2(api, {
    catalog: [{ id: "other-app", package: "com.example.other" }], manifest,
  }), /catalog package mismatch/);
});

test("paginates subscription discovery and rejects repeated page tokens before writes", async () => {
  const products = allCorrectProducts();
  const { api: baseApi, calls } = createApi(products);
  const api = async (request) => {
    if (request.method === "GET" && request.url.endsWith("/subscriptions")) {
      calls.push(clone(request));
      if (!request.params.pageToken) {
        return { subscriptions: products.slice(0, 2), nextPageToken: "page-2" };
      }
      assert.equal(request.params.pageToken, "page-2");
      return { subscriptions: products.slice(2) };
    }
    return baseApi(request);
  };
  const result = await reconcileAppscGroup2(api, { catalog: [app], manifest });
  assert.equal(result.operations.length, 4);
  assert.equal(calls.filter((call) => call.url.endsWith("/subscriptions")).length, 2);

  const repeated = async (request) => request.url.endsWith("/subscriptions")
    ? { subscriptions: [], nextPageToken: "repeated" }
    : baseApi(request);
  await assert.rejects(reconcileAppscGroup2(repeated, { catalog: [app], manifest }), /repeated or invalid pagination token/);
});

test("patches only the required regional configuration and preserves base-plan state", async () => {
  const targets = allCorrectProducts();
  const monthly = targets[0].basePlans[0];
  monthly.state = "INACTIVE";
  monthly.regionalConfigs = [
    { regionCode: "IN", newSubscriberAvailability: true, price: { currencyCode: "INR", units: "1", nanos: 0 } },
    { regionCode: "US", newSubscriberAvailability: true, price: { currencyCode: "USD", units: "5", nanos: 0 } },
  ];
  monthly.otherRegionsConfig = { newSubscriberAvailability: true, usdPrice: { currencyCode: "USD", units: "2" } };
  const { api, calls } = createApi(targets);
  const result = await reconcileAppscGroup2(api, { catalog: [app], manifest, apply: true });
  const patch = calls.find((call) => call.method === "PATCH");
  assert.equal(result.operations.find((item) => item.planKey === "1_month").status, "update_base_plan");
  assert.equal(patch.params.updateMask, "basePlans");
  const updated = patch.data.basePlans.find((item) => item.basePlanId === "monthly-plan");
  assert.equal(updated.state, undefined);
  assert.deepEqual(updated.prepaidBasePlanType, { billingPeriodDuration: "P1M" });
  assert.deepEqual(updated.regionalConfigs.find((item) => item.regionCode === "IN").price, {
    currencyCode: "INR", units: "299", nanos: 0,
  });
  assert.equal(updated.regionalConfigs.find((item) => item.regionCode === "US").newSubscriberAvailability, false);
  assert.equal(updated.otherRegionsConfig.newSubscriberAvailability, false);
  assert.equal(updated.otherRegionsConfig.usdPrice.units, "2");
  assert.equal(result.operations.find((item) => item.planKey === "1_month").state, "INACTIVE");
});

test("updates only explicitly supplied subscription listings", async () => {
  const { api, calls, state } = createApi(allCorrectProducts());
  const approved = [{ languageCode: "te", title: "Approved title", description: "Approved description" }];
  const result = await reconcileAppscGroup2(api, {
    catalog: [app],
    manifest,
    listingsByProduct: { appsc_g2_sub_1m: approved },
    apply: true,
  });
  const patch = calls.find((call) => call.method === "PATCH");
  assert.equal(patch.params.updateMask, "listings");
  assert.deepEqual(patch.data.listings, approved);
  assert.equal(state.get("appsc_g2_sub_1m").basePlans[0].regionalConfigs[0].price.units, "299");
  assert.ok(result.operations.some((item) => item.status === "updated_subscription_listings"));
});

test("creates a genuinely missing Base Plan in draft without activation", async () => {
  const products = allCorrectProducts();
  products[1].basePlans = [];
  const { api, calls, state } = createApi(products);
  const result = await reconcileAppscGroup2(api, { catalog: [app], manifest, apply: true });
  const patch = calls.find((call) => call.method === "PATCH");
  const created = state.get("appsc_g2_sub_3m").basePlans.find((item) => item.basePlanId === "quarterly-plan");
  assert.equal(result.operations.find((item) => item.planKey === "3_months").status, "create_base_plan");
  assert.deepEqual(created.prepaidBasePlanType, { billingPeriodDuration: "P3M" });
  assert.equal(created.state, undefined);
  assert.ok(!calls.some((call) => call.url.includes(":activate")));
  assert.equal(patch.data.basePlans.find((item) => item.basePlanId === "quarterly-plan").regionalConfigs[0].regionCode, "IN");
});

test("preserves the inactive legacy annual-plan while repairing the active annual plan", async () => {
  const products = allCorrectProducts();
  const annualProduct = products[3];
  const legacyBefore = clone(annualProduct.basePlans.find((item) => item.basePlanId === "annual-plan"));
  annualProduct.basePlans.find((item) => item.basePlanId === "appsc-g2-annual-plan")
    .regionalConfigs[0].price.units = "2000";
  const { api, calls, state } = createApi(products);
  const result = await reconcileAppscGroup2(api, { catalog: [app], manifest, apply: true });
  const patch = calls.find((call) => call.method === "PATCH" && call.url.endsWith("/subscriptions/appsc_g2_sub_12m"));
  assert.equal(result.operations.find((item) => item.planKey === "12_months").status, "update_base_plan");
  assert.deepEqual(patch.data.basePlans.find((item) => item.basePlanId === "annual-plan"), legacyBefore);
  assert.deepEqual(state.get("appsc_g2_sub_12m").basePlans.find((item) => item.basePlanId === "annual-plan"), legacyBefore);
  assert.equal(state.get("appsc_g2_sub_12m").basePlans.find((item) => item.basePlanId === "appsc-g2-annual-plan").state, "ACTIVE");
});

test("refuses to repair immutable period/type mismatches and never changes annual state", async () => {
  const products = allCorrectProducts();
  products[1].basePlans[0].prepaidBasePlanType.billingPeriodDuration = "P1M";
  const { api, calls } = createApi(products);
  const result = await reconcileAppscGroup2(api, { catalog: [app], manifest, apply: true });
  assert.equal(result.operations.find((item) => item.planKey === "3_months").status, "failed");
  assert.match(result.operations.find((item) => item.planKey === "3_months").reason, /immutable/);
  assert.ok(!calls.some((call) => call.method === "PATCH" && call.url.endsWith("/subscriptions/appsc_g2_sub_3m")));

  const inactiveAnnual = allCorrectProducts();
  inactiveAnnual[3].basePlans.find((plan) => plan.basePlanId === "appsc-g2-annual-plan").state = "INACTIVE";
  const blocked = createApi(inactiveAnnual);
  await assert.rejects(reconcileAppscGroup2(blocked.api, { catalog: [app], manifest, apply: true }), /must already be ACTIVE/);
  assert.ok(blocked.calls.every((call) => call.method === "GET"));
});

test("does not create a missing product without approved listing metadata", async () => {
  const products = allCorrectProducts().slice(1);
  const { api, calls } = createApi(products);
  const result = await reconcileAppscGroup2(api, { catalog: [app], manifest, apply: true });
  assert.equal(result.operations.find((item) => item.planKey === "1_month").status, "failed");
  assert.match(result.operations.find((item) => item.planKey === "1_month").reason, /listing metadata/);
  assert.ok(calls.every((call) => call.method === "GET"));
});

test("creates only an explicitly listed missing Product and its configured Base Plan", async () => {
  const products = allCorrectProducts().slice(1);
  const { api, calls, state } = createApi(products);
  const listing = [{ languageCode: "te", title: "Approved APPSC Group 2 monthly", description: "Approved description" }];
  const result = await reconcileAppscGroup2(api, {
    catalog: [app],
    manifest,
    listingsByProduct: { appsc_g2_sub_1m: listing },
    apply: true,
  });
  const create = calls.find((call) => call.method === "POST");
  assert.equal(create.params.productId, "appsc_g2_sub_1m");
  assert.deepEqual(create.data.listings, listing);
  assert.ok(calls.every((call) => call.url.includes(encodeURIComponent(PACKAGE_NAME))));
  assert.equal(state.get("appsc_g2_sub_1m").basePlans[0].basePlanId, "monthly-plan");
  assert.ok(result.operations.some((item) => item.planKey === "1_month" && item.status === "create_base_plan"));
  assert.ok(!calls.some((call) => call.url.includes(":activate")));
});

test("retries transient reads and patch errors with a fresh resumable state", async () => {
  const products = allCorrectProducts();
  products[0].basePlans[0].regionalConfigs[0].price.units = "10";
  const mock = createApi(products);
  let firstList = true;
  let firstPatch = true;
  const api = async (call) => {
    if (call.method === "GET" && call.url.endsWith("/subscriptions") && firstList) {
      firstList = false;
      throw { response: { status: 503 } };
    }
    if (call.method === "PATCH" && firstPatch) {
      firstPatch = false;
      throw { response: { status: 503 } };
    }
    return mock.api(call);
  };
  const retry = (request, call) => retryGet(request, call, { retries: 1, delay: async () => {} });
  const result = await reconcileAppscGroup2(api, { catalog: [app], manifest, apply: true, retry });
  assert.equal(result.operations.find((item) => item.planKey === "1_month").status, "update_base_plan");
  assert.equal(mock.state.get("appsc_g2_sub_1m").basePlans[0].regionalConfigs[0].price.units, "299");
});
