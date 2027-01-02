import assert from "node:assert/strict";
import test from "node:test";
import {
  createSecretManagerPlayAuth, inspectApp, pages, parseServiceAccountSecret, summarizeAudit, validateCatalog,
} from "./google-play-console.mjs";

const app = { id: "test-app", packageName: "com.example.app" };

test("validates 264 distinct catalog identities", () => {
  const catalog = Array.from({ length: 264 }, (_, i) => ({ id: `app-${i}`, package: `com.example.app${i}` }));
  assert.equal(validateCatalog(catalog).length, 264);
  assert.throws(() => validateCatalog(catalog.slice(1)), /264/);
  catalog[1].package = catalog[0].package;
  assert.throws(() => validateCatalog(catalog), /duplicate/);
});

test("paginates subscriptions and rejects repeated tokens", async () => {
  const calls = [];
  const api = async ({ params }) => {
    calls.push(params);
    return params.pageToken ? { subscriptions: [2] } : { subscriptions: [1], nextPageToken: "next" };
  };
  assert.deepEqual(await pages(api, "url", "subscriptions"), [1, 2]);
  assert.equal(calls[1].pageToken, "next");
  await assert.rejects(pages(async () => ({ nextPageToken: "same" }), "url", "subscriptions"), /repeated/);
});

test("loads service account auth from the configured Secret Manager version without logging it", async () => {
  const credential = { type: "service_account", client_email: "audit@example.invalid", private_key: "test-only PRIVATE KEY material" };
  const calls = [];
  let authOptions;
  const google = { auth: { GoogleAuth: class {
    constructor(options) { authOptions = options; }
  } } };
  const secretManager = { projects: { secrets: { versions: { access: async (request) => {
    calls.push(request);
    return [{ data: { payload: { data: Buffer.from(JSON.stringify(credential)).toString("base64") } } }];
  } } } } };
  await createSecretManagerPlayAuth(google, secretManager);
  assert.deepEqual(calls, [{ name: "projects/android-apps-001/secrets/GOOGLE_PLAY_SERVICE_ACCOUNT_JSON/versions/latest" }]);
  assert.deepEqual(authOptions, {
    credentials: credential,
    scopes: ["https://www.googleapis.com/auth/androidpublisher"],
  });
  assert.throws(() => parseServiceAccountSecret(Buffer.from("{}").toString("base64")), /not a valid service account/);
  await assert.rejects(createSecretManagerPlayAuth(google, {
    projects: { secrets: { versions: { access: async () => { throw { response: { status: 403 } }; } } } },
  }), /Secret Manager access denied/);
});

test("inspection reports failed sections and never creates an edit", async () => {
  const calls = [];
  const api = async (call) => {
    calls.push(call);
    if (call.url.endsWith("/tracks")) throw { response: { status: 403, data: { secret: "not printed" } } };
    return {};
  };
  const { result, failed } = await inspectApp(api, app, "edit-id");
  assert.equal(failed, true);
  assert.equal(result.tracks.error.category, "permission_denied");
  assert.equal(result.tracks.error.httpStatus, 403);
  assert.ok(calls.every((call) => call.method === "GET"));
  const noEdit = await inspectApp(api, app);
  assert.match(noEdit.result.tracks.skipped, /edit ID/);
  assert.ok(calls.every((call) => call.method === "GET"));
});

test("retrieves offers for exact product and base-plan IDs, including pagination", async () => {
  const calls = [];
  const api = async (call) => {
    calls.push(call);
    if (call.url.endsWith("/subscriptions")) {
      return { subscriptions: [{ productId: "product_1", basePlans: [{ basePlanId: "monthly-plan", state: "ACTIVE", autoRenewingBasePlanType: { billingPeriodDuration: "P1M" }, regionalConfigs: [{ regionCode: "US", newSubscriberAvailability: true, price: { currencyCode: "USD", units: "4" } }] }] }] };
    }
    return call.params.pageToken
      ? { subscriptionOffers: [{ offerId: "offer-2", phases: [{ duration: "P1W" }] }] }
      : { subscriptionOffers: [{ offerId: "offer-1", phases: [{ duration: "P1M" }] }], nextPageToken: "next" };
  };
  const { result, status } = await inspectApp(api, app);
  assert.equal(status, "successful");
  assert.deepEqual(result.subscriptions[0].basePlans[0].regionalConfigs[0].price, { currencyCode: "USD", units: "4" });
  assert.deepEqual(result.offers[0].offers.map((offer) => offer.offerId), ["offer-1", "offer-2"]);
  assert.ok(calls[1].url.endsWith("/subscriptions/product_1/basePlans/monthly-plan/offers"));
  assert.equal(calls[2].params.pageToken, "next");
  assert.ok(calls.every((call) => call.method === "GET"));
});

test("distinguishes an empty catalog from permission and API failures", async () => {
  const noProducts = await inspectApp(async () => ({ subscriptions: [] }), app);
  assert.equal(noProducts.result.productStatus, "no_products");
  assert.equal(noProducts.status, "successful");
  const denied = await inspectApp(async () => { throw { response: { status: 403, data: { error: { status: "PERMISSION_DENIED", message: "Not authorized" } } } }; }, app);
  assert.equal(denied.status, "inaccessible");
  assert.equal(denied.result.subscriptions.error.category, "permission_denied");
  assert.equal(denied.result.subscriptions.error.apiStatus, "PERMISSION_DENIED");
  const failed = await inspectApp(async () => { throw { response: { status: 500 } }; }, app);
  assert.equal(failed.status, "failed");
  assert.equal(failed.result.subscriptions.error.category, "api_failure");
  const fakeKey = ["-----BEGIN ", "PRIVATE KEY-----", "test-only", "-----END ", "PRIVATE KEY-----"].join("");
  const secretEcho = await inspectApp(async () => {
    throw { response: { status: 400, data: { error: { message: `Bearer abcdefg ${fakeKey}` } } } };
  }, app);
  const safeJson = JSON.stringify(secretEcho.result.subscriptions.error);
  assert.doesNotMatch(safeJson, /abcdefg|test-only/);
  assert.match(safeJson, /REDACTED/);
});

test("summarizes 264 apps and product, base-plan, offer and error counts", () => {
  const records = Array.from({ length: 264 }, (_, i) => ({
    id: `app-${i}`, packageName: `com.example.app${i}`,
    auditStatus: i === 0 ? "inaccessible" : "successful",
    productStatus: "products_found",
    subscriptions: [{ basePlans: [{ basePlanId: "base" }] }],
    offers: [{ offers: [{ offerId: "offer" }] }],
  }));
  records[1].subscriptions = [];
  records[1].productStatus = "no_products";
  const summary = summarizeAudit(records);
  assert.equal(summary.totalApps, 264);
  assert.equal(summary.inspectedApps, 264);
  assert.deepEqual(summary.counts, { successful: 263, inaccessible: 1, failed: 0 });
  assert.equal(summary.subscriptions, 263);
  assert.equal(summary.basePlans, 263);
  assert.equal(summary.offers, 264);
  assert.equal(summary.offersRetrievalStatus, "completed");
  assert.equal(summary.missingProducts.length, 1);
  const unauthenticated = summarizeAudit([{
    ...app,
    auditStatus: "failed",
    productStatus: "not_inspected",
    subscriptions: { error: { category: "authentication", message: "ADC unavailable" } },
  }]);
  assert.equal(unauthenticated.inspectedApps, 0);
  assert.equal(unauthenticated.apiErrors.length, 0);
  assert.equal(unauthenticated.offersRetrievalStatus, "not_attempted");
});
