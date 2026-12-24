"use strict";

const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const test = require("node:test");
const {
  CASHFREE_API_VERSION,
  calculateSubscriptionPeriod,
  cashfreeApiBaseUrl,
  cashfreeRequest,
  normalizeCashfreeEnvironment,
  readCashfreeCustomer,
  toPaise,
  verifyCashfreeWebhookSignature,
} = require("./paymentProviders");

test("selects only the endpoint matching the configured Cashfree environment", () => {
  assert.equal(normalizeCashfreeEnvironment("sandbox"), "sandbox");
  assert.equal(normalizeCashfreeEnvironment("production"), "production");
  assert.equal(normalizeCashfreeEnvironment("LIVE"), "production");
  assert.equal(cashfreeApiBaseUrl("test"), "https://sandbox.cashfree.com/pg");
  assert.equal(cashfreeApiBaseUrl("prod"), "https://api.cashfree.com/pg");
  assert.throws(() => cashfreeApiBaseUrl("staging"), /CASHFREE_ENV/);
});

test("converts only positive INR amounts with at most two decimal places", () => {
  assert.equal(toPaise(100), 10000);
  assert.equal(toPaise("12.34"), 1234);
  assert.equal(toPaise(0), null);
  assert.equal(toPaise(-1), null);
  assert.equal(toPaise(1.001), null);
  assert.equal(toPaise(Number.MAX_VALUE), null);
});

test("extends a paid renewal from the current expiry and starts expired subscriptions now", () => {
  const day = 24 * 60 * 60 * 1000;
  assert.deepEqual(calculateSubscriptionPeriod(1000, 5000, 30), {
    startDate: 5000,
    expiryTimestamp: 5000 + 30 * day,
  });
  assert.deepEqual(calculateSubscriptionPeriod(5000, 1000, 30), {
    startDate: 5000,
    expiryTimestamp: 5000 + 30 * day,
  });
  assert.throws(() => calculateSubscriptionPeriod(1, 0, 0), /invalid/);
});

test("validates Cashfree webhook signatures against timestamp and exact raw body", () => {
  const secret = "local-test-secret";
  const timestamp = "1746427759733";
  const rawBody = Buffer.from('{"type":"PAYMENT_SUCCESS_WEBHOOK"}');
  const signature = crypto
    .createHmac("sha256", secret)
    .update(timestamp)
    .update(rawBody)
    .digest("base64");

  assert.equal(
    verifyCashfreeWebhookSignature(secret, rawBody, timestamp, signature),
    true,
  );
  assert.equal(
    verifyCashfreeWebhookSignature(secret, Buffer.from("{}"), timestamp, signature),
    false,
  );
  assert.equal(
    verifyCashfreeWebhookSignature(secret, rawBody, "bad", signature),
    false,
  );
  assert.equal(
    verifyCashfreeWebhookSignature(secret, rawBody, timestamp, "invalid"),
    false,
  );
});

test("sends Cashfree API requests to the selected host with versioned auth headers", async () => {
  let request;
  const response = await cashfreeRequest({
    appId: "test-app-id",
    secret: "test-secret",
    environment: "sandbox",
    method: "POST",
    path: "/orders",
    idempotencyKey: "cf_test_order",
    body: { order_id: "cf_test_order" },
    fetchImpl: async (url, options) => {
      request = { url, options };
      return { ok: true, json: async () => ({ order_id: "cf_test_order" }) };
    },
  });

  assert.deepEqual(response, { order_id: "cf_test_order" });
  assert.equal(request.url, "https://sandbox.cashfree.com/pg/orders");
  assert.equal(request.options.headers["x-client-id"], "test-app-id");
  assert.equal(request.options.headers["x-api-version"], CASHFREE_API_VERSION);
  assert.equal(request.options.headers["x-idempotency-key"], "cf_test_order");
  assert.deepEqual(JSON.parse(request.options.body), { order_id: "cf_test_order" });
});

test("does not include provider response bodies in Cashfree API errors", async () => {
  await assert.rejects(
    cashfreeRequest({
      appId: "test-app-id",
      secret: "test-secret",
      environment: "sandbox",
      path: "/orders",
      fetchImpl: async () => ({
        ok: false,
        status: 401,
        json: async () => ({ message: "do not leak provider details" }),
      }),
    }),
    (error) => {
      assert.equal(error.message, "Cashfree API request failed with HTTP 401.");
      return true;
    },
  );
});

test("validates Cashfree customer details before order creation", () => {
  assert.deepEqual(
    readCashfreeCustomer({
      name: "  Alex Doe ",
      email: " alex@example.com ",
      phone: "+919876543210",
    }),
    {
      name: "Alex Doe",
      email: "alex@example.com",
      phone: "+919876543210",
    },
  );
  assert.throws(
    () => readCashfreeCustomer({ name: "Alex", email: "bad", phone: "123" }),
    /valid email/,
  );
});
