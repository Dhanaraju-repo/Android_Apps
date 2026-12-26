"use strict";

const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const test = require("node:test");
const {
  resolvePaymentOrderScope,
  createTenantPaymentFunctions,
} = require("./tenantPayments");
const { purchaseTokenHash } = require("./googlePlayBilling");

const PROJECT_ID = "test-project";
const APP_ID = "test-app";
const TENANT_ID = "test-tenant";
const UID = "test-user";
const PLAN_ID = "monthly";
const AMOUNT_PAISE = 12900;
const CASHFREE_SECRET = "local-test-secret";

class TestHttpsError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

function createHarness(initialDocuments = {}, providers = {}) {
  const documents = new Map(Object.entries(initialDocuments));
  const fieldValue = { serverTimestamp: () => "test-server-timestamp" };

  function snapshot(path) {
    const data = documents.get(path);
    return {
      exists: data !== undefined,
      data: () => data,
      get: (field) => data?.[field],
      ref: document(path),
    };
  }

  function document(path) {
    const pieces = path.split("/");
    return {
      __path: path,
      path,
      id: pieces.at(-1),
      parent: { parent: { id: pieces[1] } },
      get: async () => snapshot(path),
      create: async (value) => {
        if (documents.has(path)) throw new Error("already exists");
        documents.set(path, value);
      },
      update: async (value) => {
        if (!documents.has(path)) throw new Error("missing document");
        documents.set(path, { ...documents.get(path), ...value });
      },
      collection: (name) => collection(`${path}/${name}`),
    };
  }

  function collection(path) {
    return { doc: (id) => document(`${path}/${id}`) };
  }

  const db = {
    collection,
    collectionGroup: (name) => {
      let orderId;
      const query = {
        where: (_field, _operator, value) => {
          orderId = value;
          return query;
        },
        limit: () => query,
        get: async () => {
          const docs = [];
          for (const [path, data] of documents) {
            if (
              path.split("/").at(-2) === name &&
              data.orderId === orderId
            ) {
              docs.push(snapshot(path));
            }
          }
          return { size: docs.length, docs };
        },
      };
      return query;
    },
    runTransaction: async (callback) => {
      const writes = [];
      const tx = {
        get: async (ref) => snapshot(refPath(ref)),
        create: (ref, value) => writes.push(["create", refPath(ref), value]),
        set: (ref, value, options = {}) =>
          writes.push(["set", refPath(ref), value, options]),
        update: (ref, value) => writes.push(["update", refPath(ref), value]),
      };
      const result = await callback(tx);
      for (const [operation, path, value, options] of writes) {
        if (operation === "create") {
          if (documents.has(path)) throw new Error("already exists");
          documents.set(path, value);
        } else if (operation === "update") {
          if (!documents.has(path)) throw new Error("missing document");
          documents.set(path, { ...documents.get(path), ...value });
        } else {
          documents.set(
            path,
            options.merge ? { ...documents.get(path), ...value } : value,
          );
        }
      }
      return result;
    },
  };

  function refPath(ref) {
    return ref.__path;
  }

  db.collectionGroup = (name) => {
    let field;
    let value;
    const query = {
      where: (whereField, _operator, whereValue) => {
        field = whereField;
        value = whereValue;
        return query;
      },
      limit: () => query,
      get: async () => {
        const docs = [];
        for (const [path, data] of documents) {
          if (
            path.split("/").at(-2) === name &&
            (!field || data[field] === value)
          ) {
            docs.push({
              ...snapshot(path),
              ref: document(path),
            });
          }
        }
        return { size: docs.length, docs };
      },
    };
    return query;
  };

  const app = {
    options: {
      projectId: providers.projectId || PROJECT_ID,
    },
  };
  const auth = {
    tenantManager: () => ({
      authForTenant: () => ({
        getUser: async () => ({ uid: UID }),
        setCustomUserClaims: async () => {},
      }),
    }),
  };
  const secret = (value) => ({ value: () => value });
  const functions = createTenantPaymentFunctions({
    app,
    auth,
    fieldValue,
    db,
    onCall: (options, handler) => handler || options,
    onRequest: (options, handler) => handler || options,
    HttpsError: TestHttpsError,
    razorpayKeyId: secret(
      providers.razorpayKeyId !== undefined
        ? providers.razorpayKeyId
        : "rzp_live_test_key",
    ),
    razorpayKeySecret: secret(
      providers.razorpayKeySecret !== undefined
        ? providers.razorpayKeySecret
        : "live-test-secret",
    ),
    razorpayTestKeyId: secret(
      providers.razorpayTestKeyId !== undefined
        ? providers.razorpayTestKeyId
        : "rzp_test_test_key",
    ),
    razorpayTestKeySecret: secret(
      providers.razorpayTestKeySecret !== undefined
        ? providers.razorpayTestKeySecret
        : "test-secret",
    ),
    razorpayWebhookSecret: secret("test-razorpay-webhook-secret"),
    razorpayTestWebhookSecret: secret(
      providers.razorpayTestWebhookSecret !== undefined
        ? providers.razorpayTestWebhookSecret
        : "test-razorpay-test-webhook-secret",
    ),
    razorpayMode: secret(
      providers.razorpayMode !== undefined
        ? providers.razorpayMode
        : "LIVE",
    ),
    cashfreeAppId: secret(
      providers.cashfreeAppId !== undefined
        ? providers.cashfreeAppId
        : "production-cashfree-app-id",
    ),
    cashfreeSecretKey: secret(
      providers.cashfreeSecretKey !== undefined
        ? providers.cashfreeSecretKey
        : "production-cashfree-secret",
    ),
    cashfreeEnv: secret(
      providers.cashfreeEnv !== undefined
        ? providers.cashfreeEnv
        : "production",
    ),
    cashfreeSandboxAppId: secret(
      providers.cashfreeSandboxAppId !== undefined
        ? providers.cashfreeSandboxAppId
        : "test-cashfree-app-id",
    ),
    cashfreeSandboxSecretKey: secret(
      providers.cashfreeSandboxSecretKey !== undefined
        ? providers.cashfreeSandboxSecretKey
        : CASHFREE_SECRET,
    ),
    cashfreeSandboxEnv: secret(
      providers.cashfreeSandboxEnv !== undefined
        ? providers.cashfreeSandboxEnv
        : "sandbox",
    ),
    cashfreeMode: secret(
      providers.cashfreeMode !== undefined
        ? providers.cashfreeMode
        : "SANDBOX",
    ),
    googlePlayServiceAccountJson: secret(
      providers.googlePlayServiceAccountJson ||
      "test-google-play-service-account"
    ),
    googlePlayRtdnAudience: secret(
      providers.googlePlayRtdnAudience ||
      "test-google-play-rtdn-audience"
    ),
    googlePlayApiClientFactory:
      providers.googlePlayApiClientFactory || (() => ({
        getSubscription: async () => ({ subscriptionState: "SUBSCRIPTION_STATE_PENDING" }),
        acknowledgeSubscription: async () => {},
      })),
    googlePlayRtdnVerifierFactory:
      providers.googlePlayRtdnVerifierFactory ||
      (() => async () => ({ email_verified: true })),
    razorpayClientFactory:
      providers.razorpayClientFactory || (() => ({ orders: {}, payments: {} })),
  });

  return { db, documents, functions };
}

function scopeDocuments(extra = {}) {
  return {
    [`tenant_auth_configs/${APP_ID}`]: {
      internalAppTenantId: APP_ID,
      packageName: "com.example.testapp",
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
    },
    [`apps/${APP_ID}/subscription_plans/${PLAN_ID}`]: {
      isActive: true,
      amountPaise: AMOUNT_PAISE,
      durationDays: 30,
      currency: "INR",
      name: "Monthly",
    },
    ...extra,
  };
}

function callable(uid = UID) {
  return {
    auth: {
      uid,
      token: { firebase: { tenant: TENANT_ID } },
    },
  };
}

function centralCallable(uid = UID) {
  return {
    auth: {
      uid,
      token: {
        aud: "android-apps-001",
        firebase: {},
      },
    },
  };
}

function googlePlayRequest(uid = UID) {
  return {
    ...callable(uid),
    data: {
      appId: APP_ID,
      packageName: "com.example.testapp",
      productId: "test_app_sub_1month",
      basePlanId: "monthly",
      purchaseToken: "google-play-token",
    },
  };
}

function setMockCashfreeFetch(t, callback) {
  const originalFetch = globalThis.fetch;
  globalThis.fetch = callback;
  t.after(() => {
    globalThis.fetch = originalFetch;
  });
}

function paidOrder(orderId) {
  return {
    order_id: orderId,
    order_amount: AMOUNT_PAISE / 100,
    order_currency: "INR",
    order_status: "PAID",
  };
}

function successfulPayment(orderId) {
  return {
    cf_payment_id: "cf-payment-123",
    payment_status: "SUCCESS",
    payment_amount: AMOUNT_PAISE / 100,
    payment_currency: "INR",
    order_id: orderId,
  };
}

function signedWebhook(event) {
  const timestamp = "1746427759733";
  const rawBody = Buffer.from(JSON.stringify(event));
  const signature = crypto
    .createHmac("sha256", CASHFREE_SECRET)
    .update(timestamp)
    .update(rawBody)
    .digest("base64");
  return { timestamp, rawBody, signature };
}

function signedRazorpayWebhook(event) {
  const rawBody = Buffer.from(JSON.stringify(event));
  const signature = crypto
    .createHmac("sha256", "test-razorpay-webhook-secret")
    .update(rawBody)
    .digest("hex");
  return { rawBody, signature };
}

test("accepts a tenant-less central identity only for Project 001 and a registered app", async (t) => {
  const centralProject = "android-apps-001";
  const centralDocuments = scopeDocuments({
    [`tenant_auth_configs/${APP_ID}`]: {
      internalAppTenantId: APP_ID,
      packageName: "com.example.testapp",
      firebaseProjectId: centralProject,
      firebaseAuthTenantId: TENANT_ID,
      isTenantAuthEnabled: true,
      isIdentityPlatformEnabled: true,
    },
  });
  const { functions } = createHarness(centralDocuments, {
    projectId: centralProject,
  });

  let providerCalled = false;
  setMockCashfreeFetch(t, async (url, options) => {
    providerCalled = true;
    const requestBody = JSON.parse(options.body);
    return {
      ok: true,
      json: async () => ({
        order_id: requestBody.order_id,
        order_amount: AMOUNT_PAISE / 100,
        order_currency: "INR",
        payment_session_id: "central-session",
      }),
    };
  });

  const result = await functions.createCashfreeOrder({
    ...centralCallable(),
    data: {
      appId: APP_ID,
      planId: PLAN_ID,
      customer: {
        name: "Alex Doe",
        email: "alex@example.com",
        phone: "+919876543210",
      },
    },
  });

  assert.equal(typeof result.orderId, "string");
  assert.equal(result.orderId.length > 0, true);
  assert.equal(providerCalled, true);
});

test("validates tenant payment order document ownership", () => {
  const orderId = "order_nested";
  const order = {
    orderId,
    appId: APP_ID,
    firebaseProjectId: PROJECT_ID,
    firebaseAuthTenantId: TENANT_ID,
    userId: UID,
  };
  const snapshot = {
    ref: { path: `apps/${APP_ID}/payment_orders/${orderId}` },
    data: () => order,
  };

  assert.deepEqual(resolvePaymentOrderScope(snapshot), {
    appId: APP_ID,
    projectId: PROJECT_ID,
    tenantId: TENANT_ID,
    uid: UID,
  });
  assert.equal(
    resolvePaymentOrderScope({
      ref: { path: `payment_orders/${orderId}` },
      data: () => order,
    }),
    null,
  );
  assert.equal(
    resolvePaymentOrderScope({
      ref: { path: `apps/${APP_ID}/payment_orders/${orderId}/malformed` },
      data: () => order,
    }),
    null,
  );
  assert.equal(
    resolvePaymentOrderScope({
      ref: { path: `apps/${APP_ID}/payment_orders/${orderId}` },
      data: () => ({ ...order, firebaseAuthTenantId: "" }),
    }),
    null,
  );
});

function webhookResponse() {
  return {
    statusCode: undefined,
    body: undefined,
    status(code) {
      this.statusCode = code;
      return this;
    },
    json(body) {
      this.body = body;
      return this;
    },
    send(body) {
      this.body = body;
      return this;
    },
  };
}

test("creates a scoped Cashfree sandbox order and returns only checkout data", async (t) => {
  const { documents, functions } = createHarness(scopeDocuments());
  let endpoint;
  setMockCashfreeFetch(t, async (url, options) => {
    endpoint = { url, options };
    const requestBody = JSON.parse(options.body);
    return {
      ok: true,
      json: async () => ({
        order_id: requestBody.order_id,
        order_amount: AMOUNT_PAISE / 100,
        order_currency: "INR",
        payment_session_id: "local-session-token",
      }),
    };
  });

  const result = await functions.createCashfreeOrder({
    ...callable(),
    data: {
      appId: APP_ID,
      planId: PLAN_ID,
      customer: {
        name: "Alex Doe",
        email: "alex@example.com",
        phone: "+919876543210",
      },
    },
  });

  assert.equal(endpoint.url, "https://sandbox.cashfree.com/pg/orders");
  assert.equal(endpoint.options.headers["x-client-id"], "test-cashfree-app-id");
  assert.equal(result.environment, "SANDBOX");
  assert.equal(result.paymentSessionId, "local-session-token");
  assert.equal("secret" in result, false);
  const storedOrder = documents.get(`apps/${APP_ID}/payment_orders/${result.orderId}`);
  assert.equal(storedOrder.provider, "CASHFREE");
  assert.equal(storedOrder.userId, UID);
  assert.equal(storedOrder.status, "INITIATED");
});

test("uses only Production Cashfree credentials in Production mode", async (t) => {
  const { functions } = createHarness(scopeDocuments(), {
    cashfreeMode: "PRODUCTION",
    cashfreeAppId: "production-app-id",
    cashfreeSecretKey: "production-secret",
    cashfreeEnv: "production",
    cashfreeSandboxAppId: "sandbox-app-id",
    cashfreeSandboxSecretKey: "sandbox-secret",
    cashfreeSandboxEnv: "sandbox",
  });
  let endpoint;
  setMockCashfreeFetch(t, async (url, options) => {
    endpoint = { url, options };
    const requestBody = JSON.parse(options.body);
    return {
      ok: true,
      json: async () => ({
        order_id: requestBody.order_id,
        order_amount: AMOUNT_PAISE / 100,
        order_currency: "INR",
        payment_session_id: "production-session-token",
      }),
    };
  });

  const result = await functions.createCashfreeOrder({
    ...callable(),
    data: {
      appId: APP_ID,
      planId: PLAN_ID,
      customer: {
        name: "Alex Doe",
        email: "alex@example.com",
        phone: "+919876543210",
      },
    },
  });

  assert.equal(endpoint.url, "https://api.cashfree.com/pg/orders");
  assert.equal(endpoint.options.headers["x-client-id"], "production-app-id");
  assert.equal(endpoint.options.headers["x-client-secret"], "production-secret");
  assert.equal(result.environment, "PRODUCTION");
});

test("Sandbox mode does not fall back to Production Cashfree credentials", async (t) => {
  let providerCalled = false;
  const { functions } = createHarness(scopeDocuments(), {
    cashfreeMode: "SANDBOX",
    cashfreeSandboxSecretKey: "",
  });
  setMockCashfreeFetch(t, async () => {
    providerCalled = true;
    return { ok: true, json: async () => ({}) };
  });

  await assert.rejects(
    functions.createCashfreeOrder({
      ...callable(),
      data: {
        appId: APP_ID,
        planId: PLAN_ID,
        customer: {
          name: "Alex Doe",
          email: "alex@example.com",
          phone: "+919876543210",
        },
      },
    }),
    (error) => error.code === "failed-precondition",
  );
  assert.equal(providerCalled, false);
});

test("Production mode does not fall back to Sandbox Cashfree credentials", async (t) => {
  let providerCalled = false;
  const { functions } = createHarness(scopeDocuments(), {
    cashfreeMode: "PRODUCTION",
    cashfreeSecretKey: "",
  });
  setMockCashfreeFetch(t, async () => {
    providerCalled = true;
    return { ok: true, json: async () => ({}) };
  });

  await assert.rejects(
    functions.createCashfreeOrder({
      ...callable(),
      data: {
        appId: APP_ID,
        planId: PLAN_ID,
        customer: {
          name: "Alex Doe",
          email: "alex@example.com",
          phone: "+919876543210",
        },
      },
    }),
    (error) => error.code === "failed-precondition",
  );
  assert.equal(providerCalled, false);
});

test("creates a Razorpay order and returns the public key ID, never the key secret", async () => {
  let orderRequest;
  const { documents, functions } = createHarness(scopeDocuments(), {
    razorpayClientFactory: () => ({
      orders: {
        create: async (data) => {
          orderRequest = data;
          return {
            id: "order_razorpay123",
            amount: data.amount,
            currency: data.currency,
          };
        },
      },
      payments: {},
    }),
  });

  const result = await functions.createRazorpayOrder({
    ...callable(),
    data: { appId: APP_ID, planId: PLAN_ID },
  });

  assert.equal(orderRequest.amount, AMOUNT_PAISE);
  assert.equal(result.keyId, "rzp_live_test_key");
  assert.equal("keySecret" in result, false);
  assert.equal(
    documents.get(`apps/${APP_ID}/payment_orders/order_razorpay123`).provider,
    "RAZORPAY",
  );
});

test("TEST mode uses only TEST Razorpay credentials", async () => {
  let clientOptions;
  const { functions } = createHarness(scopeDocuments(), {
    razorpayMode: "TEST",
    razorpayTestKeyId: "rzp_test_test_key",
    razorpayTestKeySecret: "test-secret",
    razorpayClientFactory: (options) => {
      clientOptions = options;
      return {
        orders: {
          create: async (data) => ({
            id: "order_razorpay_test",
            amount: data.amount,
            currency: data.currency,
          }),
        },
        payments: {},
      };
    },
  });

  const result = await functions.createRazorpayOrder({
    ...callable(),
    data: { appId: APP_ID, planId: PLAN_ID },
  });

  assert.equal(result.keyId, "rzp_test_test_key");
  assert.deepEqual(clientOptions, {
    key_id: "rzp_test_test_key",
    key_secret: "test-secret",
  });
});

test("TEST mode does not fall back to LIVE Razorpay credentials", async () => {
  let clientCreated = false;
  const { functions } = createHarness(scopeDocuments(), {
    razorpayMode: "TEST",
    razorpayTestKeySecret: "",
    razorpayClientFactory: () => {
      clientCreated = true;
      return { orders: {}, payments: {} };
    },
  });

  await assert.rejects(
    functions.createRazorpayOrder({
      ...callable(),
      data: { appId: APP_ID, planId: PLAN_ID },
    }),
    (error) => error.code === "failed-precondition",
  );
  assert.equal(clientCreated, false);
});

test("TEST mode does not fall back to the LIVE Razorpay webhook secret", async () => {
  const { functions } = createHarness(scopeDocuments(), {
    razorpayMode: "TEST",
    razorpayTestWebhookSecret: "",
  });
  const response = webhookResponse();

  await functions.razorpayWebhook(
    {
      method: "POST",
      rawBody: Buffer.from("{}"),
      body: {},
      get: () => "",
    },
    response,
  );

  assert.equal(response.statusCode, 503);
});

test("rejects an invalid Razorpay signature before querying the provider", async () => {
  let paymentLookups = 0;
  const orderId = "order_razorpay_invalid";
  const { functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/payment_orders/${orderId}`]: {
      orderId,
      appId: APP_ID,
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
      userId: UID,
      amountPaise: AMOUNT_PAISE,
      currency: "INR",
    },
  }), {
    razorpayClientFactory: () => ({
      orders: {},
      payments: {
        fetch: async () => {
          paymentLookups++;
          return {};
        },
      },
    }),
  });

  await assert.rejects(
    functions.verifyRazorpayPayment({
      ...callable(),
      data: {
        appId: APP_ID,
        orderId,
        paymentId: "pay_razorpay123",
        signature: "invalid",
      },
    }),
    (error) => error.code === "permission-denied",
  );
  assert.equal(paymentLookups, 0);
});

test("Razorpay duplicate webhook replay does not repeat provider lookup or fulfillment", async () => {
  const orderId = "order_razorpay_webhook";
  const paymentId = "pay_razorpay123";
  let paymentLookups = 0;
  const { documents, functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/payment_orders/${orderId}`]: {
      orderId,
      appId: APP_ID,
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
      userId: UID,
      planId: PLAN_ID,
      planTitle: "Monthly",
      amountPaise: AMOUNT_PAISE,
      durationDays: 30,
      currency: "INR",
      provider: "RAZORPAY",
      status: "INITIATED",
    },
  }), {
    razorpayClientFactory: () => ({
      orders: {},
      payments: {
        fetch: async () => {
          paymentLookups++;
          return {
            id: paymentId,
            order_id: orderId,
            amount: AMOUNT_PAISE,
            currency: "INR",
            status: "captured",
          };
        },
      },
    }),
  });

  const event = {
    event: "payment.captured",
    payload: {
      payment: { entity: { id: paymentId, order_id: orderId } },
    },
  };
  const signed = signedRazorpayWebhook(event);
  const request = {
    method: "POST",
    rawBody: signed.rawBody,
    body: event,
    get: (name) =>
      name === "x-razorpay-signature" ? signed.signature : "",
  };
  const firstResponse = webhookResponse();
  const secondResponse = webhookResponse();

  await functions.razorpayWebhook(request, firstResponse);
  await functions.razorpayWebhook(request, secondResponse);

  assert.equal(firstResponse.statusCode, 200);
  assert.equal(secondResponse.body.status, "duplicate");
  assert.equal(paymentLookups, 1);
  assert.equal(
    documents.get(`apps/${APP_ID}/payment_orders/${orderId}`).status,
    "PAID",
  );
});

test("Razorpay webhook rejects a root-level payment order without provider lookup", async () => {
  const orderId = "order_razorpay_root";
  const paymentId = "pay_razorpay_root";
  let paymentLookups = 0;
  const { documents, functions } = createHarness(scopeDocuments({
    [`payment_orders/${orderId}`]: {
      orderId,
      appId: APP_ID,
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
      userId: UID,
      provider: "RAZORPAY",
      status: "INITIATED",
    },
  }), {
    razorpayClientFactory: () => ({
      orders: {},
      payments: {
        fetch: async () => {
          paymentLookups++;
          return {};
        },
      },
    }),
  });
  const event = {
    event: "payment.captured",
    payload: {
      payment: { entity: { id: paymentId, order_id: orderId } },
    },
  };
  const signed = signedRazorpayWebhook(event);
  const response = webhookResponse();

  await functions.razorpayWebhook(
    {
      method: "POST",
      rawBody: signed.rawBody,
      body: event,
      get: (name) =>
        name === "x-razorpay-signature" ? signed.signature : "",
    },
    response,
  );

  assert.equal(response.statusCode, 200);
  assert.equal(response.body.status, "unmatched_order");
  assert.equal(paymentLookups, 0);
  assert.equal(
    [...documents.keys()].some((path) => path.includes("/entitlements/")),
    false,
  );
});

test("verifies Cashfree payment status, amount, and currency before entitlement activation", async (t) => {
  const orderId = "cf_order_test";
  const order = {
    orderId,
    appId: APP_ID,
    firebaseProjectId: PROJECT_ID,
    firebaseAuthTenantId: TENANT_ID,
    userId: UID,
    planId: PLAN_ID,
    planTitle: "Monthly",
    amountPaise: AMOUNT_PAISE,
    durationDays: 30,
    currency: "INR",
    provider: "CASHFREE",
    status: "INITIATED",
  };
  const existingExpiry = Date.now() + 2 * 24 * 60 * 60 * 1000;
  const subscriptionId = `${APP_ID}__${TENANT_ID}__${UID}`;
  const { documents, functions } = createHarness({
    ...scopeDocuments({
      [`apps/${APP_ID}/payment_orders/${orderId}`]: order,
      [`subscriptions/${subscriptionId}`]: { expiryTimestamp: existingExpiry },
    }),
  });
  let apiCalls = 0;
  setMockCashfreeFetch(t, async (url) => {
    apiCalls++;
    return {
      ok: true,
      json: async () => url.endsWith("/payments")
        ? [successfulPayment(orderId)]
        : paidOrder(orderId),
    };
  });

  const result = await functions.verifyCashfreePayment({
    ...callable(),
    data: { appId: APP_ID, orderId },
  });
  assert.equal(apiCalls, 2);
  assert.equal(result.success, true);
  assert.equal(result.expiryTimestamp, existingExpiry + 30 * 24 * 60 * 60 * 1000);
  assert.equal(
    documents.get(`apps/${APP_ID}/payment_transactions/cf-payment-123`).provider,
    "CASHFREE",
  );
  assert.equal(
    documents.get(`entitlements/${subscriptionId}`).isVerified,
    true,
  );
});

test("does not grant entitlements for Cashfree orders that are not paid", async (t) => {
  const orderId = "cf_order_pending";
  const { documents, functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/payment_orders/${orderId}`]: {
      orderId,
      appId: APP_ID,
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
      userId: UID,
      amountPaise: AMOUNT_PAISE,
      currency: "INR",
      provider: "CASHFREE",
      status: "INITIATED",
    },
  }));
  setMockCashfreeFetch(t, async () => ({
    ok: true,
    json: async () => ({
      order_id: orderId,
      order_amount: AMOUNT_PAISE / 100,
      order_currency: "INR",
      order_status: "ACTIVE",
    }),
  }));

  const result = await functions.verifyCashfreePayment({
    ...callable(),
    data: { appId: APP_ID, orderId },
  });
  assert.deepEqual(result, { success: false, status: "ACTIVE" });
  assert.equal(
    [...documents.keys()].some((path) => path.includes("/entitlements/")),
    false,
  );
});

test("rejects a Cashfree payment whose amount differs from the stored plan", async (t) => {
  const orderId = "cf_order_wrong_amount";
  const { documents, functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/payment_orders/${orderId}`]: {
      orderId,
      appId: APP_ID,
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
      userId: UID,
      amountPaise: AMOUNT_PAISE,
      currency: "INR",
      provider: "CASHFREE",
      status: "INITIATED",
    },
  }));
  setMockCashfreeFetch(t, async (url) => ({
    ok: true,
    json: async () => url.endsWith("/payments")
      ? [{
          ...successfulPayment(orderId),
          payment_amount: AMOUNT_PAISE / 100 - 1,
        }]
      : paidOrder(orderId),
  }));

  await assert.rejects(
    functions.verifyCashfreePayment({
      ...callable(),
      data: { appId: APP_ID, orderId },
    }),
    (error) => error.code === "failed-precondition",
  );
  assert.equal(
    [...documents.keys()].some((path) => path.includes("/entitlements/")),
    false,
  );
});

test("duplicate Cashfree verification is idempotent and cannot extend the renewal twice", async (t) => {
  const orderId = "cf_order_duplicate";
  const subscriptionId = `${APP_ID}__${TENANT_ID}__${UID}`;
  const order = {
    orderId,
    appId: APP_ID,
    firebaseProjectId: PROJECT_ID,
    firebaseAuthTenantId: TENANT_ID,
    userId: UID,
    planId: PLAN_ID,
    planTitle: "Monthly",
    amountPaise: AMOUNT_PAISE,
    durationDays: 30,
    currency: "INR",
    provider: "CASHFREE",
    status: "INITIATED",
  };
  const { documents, functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/payment_orders/${orderId}`]: order,
  }));
  setMockCashfreeFetch(t, async (url) => ({
    ok: true,
    json: async () => url.endsWith("/payments")
      ? [successfulPayment(orderId)]
      : paidOrder(orderId),
  }));

  const request = {
    ...callable(),
    data: { appId: APP_ID, orderId },
  };
  const first = await functions.verifyCashfreePayment(request);
  const second = await functions.verifyCashfreePayment(request);
  assert.equal(first.expiryTimestamp, second.expiryTimestamp);
  assert.equal(
    [...documents.keys()].filter((path) =>
      path.endsWith("/payment_transactions/cf-payment-123")
    ).length,
    1,
  );
});

test("rejects cross-user Cashfree order verification before provider access", async (t) => {
  const orderId = "cf_order_other_user";
  const { functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/payment_orders/${orderId}`]: {
      orderId,
      appId: APP_ID,
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
      userId: UID,
      provider: "CASHFREE",
    },
  }));
  let apiCalls = 0;
  setMockCashfreeFetch(t, async () => {
    apiCalls++;
    throw new Error("provider must not be called");
  });

  await assert.rejects(
    functions.verifyCashfreePayment({
      ...callable("other-user"),
      data: { appId: APP_ID, orderId },
    }),
    (error) => error.code === "permission-denied",
  );
  assert.equal(apiCalls, 0);
});

test("rejects invalid Cashfree webhook signatures before processing", async (t) => {
  const { functions } = createHarness(scopeDocuments());
  let apiCalls = 0;
  setMockCashfreeFetch(t, async () => {
    apiCalls++;
    throw new Error("provider must not be called");
  });
  const response = webhookResponse();
  await functions.cashfreeWebhook(
    {
      method: "POST",
      rawBody: Buffer.from("{}"),
      body: {},
      get: (name) => name === "x-webhook-timestamp" ? "1746427759733" : "bad",
    },
    response,
  );
  assert.equal(response.statusCode, 400);
  assert.equal(apiCalls, 0);
});

test("acknowledges failed and user-dropped Cashfree payments without fulfillment", async () => {
  const { documents, functions } = createHarness(scopeDocuments());
  const event = {
    type: "PAYMENT_USER_DROPPED_WEBHOOK",
    data: {
      order: { order_id: "cf_order_cancelled" },
      payment: { cf_payment_id: "cf-payment-failed", payment_status: "USER_DROPPED" },
    },
  };
  const signed = signedWebhook(event);
  const response = webhookResponse();
  await functions.cashfreeWebhook(
    {
      method: "POST",
      rawBody: signed.rawBody,
      body: event,
      get: (name) => ({
        "x-webhook-timestamp": signed.timestamp,
        "x-webhook-signature": signed.signature,
      })[name],
    },
    response,
  );

  assert.equal(response.statusCode, 200);
  assert.equal(response.body.status, "payment_not_successful");
  assert.equal(
    [...documents.keys()].some((path) => path.includes("/entitlements/")),
    false,
  );
});

test("Cashfree success webhook replay does not duplicate subscription activation", async (t) => {
  const orderId = "cf_order_webhook";
  const order = {
    orderId,
    appId: APP_ID,
    firebaseProjectId: PROJECT_ID,
    firebaseAuthTenantId: TENANT_ID,
    userId: UID,
    planId: PLAN_ID,
    planTitle: "Monthly",
    amountPaise: AMOUNT_PAISE,
    durationDays: 30,
    currency: "INR",
    provider: "CASHFREE",
    status: "INITIATED",
  };
  const { documents, functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/payment_orders/${orderId}`]: order,
  }));
  setMockCashfreeFetch(t, async (url) => ({
    ok: true,
    json: async () => url.endsWith("/payments")
      ? [successfulPayment(orderId)]
      : paidOrder(orderId),
  }));
  const event = {
    type: "PAYMENT_SUCCESS_WEBHOOK",
    data: {
      order: { order_id: orderId },
      payment: successfulPayment(orderId),
    },
  };
  const signed = signedWebhook(event);
  const request = {
    method: "POST",
    rawBody: signed.rawBody,
    body: event,
    get: (name) => ({
      "x-webhook-timestamp": signed.timestamp,
      "x-webhook-signature": signed.signature,
    })[name],
  };
  const firstResponse = webhookResponse();
  const secondResponse = webhookResponse();
  await functions.cashfreeWebhook(request, firstResponse);
  await functions.cashfreeWebhook(request, secondResponse);

  assert.equal(firstResponse.statusCode, 200);
  assert.equal(secondResponse.statusCode, 200);
  assert.equal(
    [...documents.keys()].filter((path) =>
      path.endsWith("/payment_transactions/cf-payment-123")
    ).length,
    1,
  );
});

test("Cashfree webhook rejects a root-level payment order without provider lookup", async (t) => {
  const orderId = "cf_order_root";
  const { documents, functions } = createHarness(scopeDocuments({
    [`payment_orders/${orderId}`]: {
      orderId,
      appId: APP_ID,
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
      userId: UID,
      provider: "CASHFREE",
      status: "INITIATED",
    },
  }));
  let apiCalls = 0;
  setMockCashfreeFetch(t, async () => {
    apiCalls++;
    throw new Error("provider must not be called");
  });
  const event = {
    type: "PAYMENT_SUCCESS_WEBHOOK",
    data: {
      order: { order_id: orderId },
      payment: successfulPayment(orderId),
    },
  };
  const signed = signedWebhook(event);
  const response = webhookResponse();

  await functions.cashfreeWebhook(
    {
      method: "POST",
      rawBody: signed.rawBody,
      body: event,
      get: (name) => ({
        "x-webhook-timestamp": signed.timestamp,
        "x-webhook-signature": signed.signature,
      })[name],
    },
    response,
  );

  assert.equal(response.statusCode, 200);
  assert.equal(response.body.status, "unmatched_order");
  assert.equal(apiCalls, 0);
  assert.equal(
    [...documents.keys()].some((path) => path.includes("/entitlements/")),
    false,
  );
});

test("Google Play verification activates once and rejects duplicate scope claims", async () => {
  let acknowledgements = 0;
  const token = "google-play-token";
  const expiry = Date.now() + 30 * 24 * 60 * 60 * 1000;
  const subscription = {
    packageName: "com.example.testapp",
    subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
    lineItems: [{
      productId: "test_app_sub_1month",
      offerDetails: { basePlanId: "monthly" },
      expiryTime: new Date(expiry).toISOString(),
    }],
  };
  const { documents, functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/subscription_plans/1_month`]: {
      isActive: true,
      amountPaise: AMOUNT_PAISE,
      durationDays: 30,
      currency: "INR",
      name: "Monthly",
    },
  }), {
    googlePlayRtdnVerifierFactory: () => async () => ({ email_verified: true }),
    googlePlayApiClientFactory: () => ({
      getSubscription: async () => subscription,
      acknowledgeSubscription: async () => { acknowledgements++; },
    }),
  });

  const first = await functions.verifyGooglePlayPurchase(googlePlayRequest());
  const second = await functions.verifyGooglePlayPurchase(googlePlayRequest());
  assert.equal(first.success, true);
  assert.equal(second.success, true);
  assert.equal(first.transactionId, second.transactionId);
  assert.equal(acknowledgements, 2);
  const hash = purchaseTokenHash(token);
  assert.equal(
    documents.get(`apps/${APP_ID}/payment_transactions/${hash}`).provider,
    "GOOGLE_PLAY",
  );
  assert.equal(
    [...documents.keys()].filter((path) =>
      path === `apps/${APP_ID}/payment_transactions/${hash}`
    ).length,
    1,
  );

  await assert.rejects(
    functions.verifyGooglePlayPurchase(googlePlayRequest("other-user")),
    (error) => error.code === "permission-denied",
  );
});

test("Google Play invalid tokens, pending purchases, and cancelled purchases are handled separately", async () => {
  let currentSubscription = {
    packageName: "com.example.testapp",
    subscriptionState: "SUBSCRIPTION_STATE_PENDING",
    lineItems: [],
  };
  let acknowledgements = 0;
  const { functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/subscription_plans/1_month`]: {
      isActive: true,
      amountPaise: AMOUNT_PAISE,
      durationDays: 30,
      currency: "INR",
      name: "Monthly",
    },
  }), {
    googlePlayApiClientFactory: () => ({
      getSubscription: async () => currentSubscription,
      acknowledgeSubscription: async () => { acknowledgements++; },
    }),
  });

  const pending = await functions.verifyGooglePlayPurchase(googlePlayRequest());
  assert.equal(pending.success, false);
  assert.equal(pending.status, "PENDING");
  assert.equal(acknowledgements, 0);

  currentSubscription = {
    packageName: "com.example.testapp",
    subscriptionState: "SUBSCRIPTION_STATE_CANCELED",
    lineItems: [{
      productId: "test_app_sub_1month",
      offerDetails: { basePlanId: "monthly" },
      expiryTime: new Date(Date.now() + 86400000).toISOString(),
    }],
  };
  const cancelled = await functions.verifyGooglePlayPurchase(googlePlayRequest());
  assert.equal(cancelled.success, true);
  assert.equal(cancelled.autoRenew, false);
  assert.equal(acknowledgements, 1);

  const invalidHarness = createHarness(scopeDocuments({
    [`apps/${APP_ID}/subscription_plans/1_month`]: {
      isActive: true,
      amountPaise: AMOUNT_PAISE,
      durationDays: 30,
      currency: "INR",
      name: "Monthly",
    },
  }), {
    googlePlayApiClientFactory: () => ({
      getSubscription: async () => { throw { code: 404 }; },
      acknowledgeSubscription: async () => {},
    }),
  });
  await assert.rejects(
    invalidHarness.functions.verifyGooglePlayPurchase(googlePlayRequest()),
    (error) => error.code === "failed-precondition",
  );
});

test("Google Play cross-tenant rejection and renewal expiration synchronization", async () => {
  let expiry = Date.now() + 30 * 24 * 60 * 60 * 1000;
  let state = "SUBSCRIPTION_STATE_ACTIVE";
  const { documents, functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/subscription_plans/1_month`]: {
      isActive: true,
      amountPaise: AMOUNT_PAISE,
      durationDays: 30,
      currency: "INR",
      name: "Monthly",
    },
  }), {
    googlePlayApiClientFactory: () => ({
      getSubscription: async () => ({
        packageName: "com.example.testapp",
        subscriptionState: state,
        lineItems: [{
          productId: "test_app_sub_1month",
          offerDetails: { basePlanId: "monthly" },
          expiryTime: new Date(expiry).toISOString(),
        }],
      }),
      acknowledgeSubscription: async () => {},
    }),
  });

  await functions.verifyGooglePlayPurchase(googlePlayRequest());
  expiry += 30 * 24 * 60 * 60 * 1000;
  await functions.verifyGooglePlayPurchase(googlePlayRequest());
  const hash = purchaseTokenHash("google-play-token");
  const renewed = documents.get(`apps/${APP_ID}/payment_transactions/${hash}`);
  assert.equal(renewed.expiryTimestamp, expiry);

  state = "SUBSCRIPTION_STATE_EXPIRED";
  expiry = Date.now() - 1000;
  await functions.verifyGooglePlayPurchase(googlePlayRequest());
  const expired = documents.get(`apps/${APP_ID}/payment_transactions/${hash}`);
  assert.equal(expired.status, "EXPIRED");

  const crossTenant = {
    ...googlePlayRequest(),
    auth: {
      uid: UID,
      token: { firebase: { tenant: "other-tenant" } },
    },
  };
  await assert.rejects(
    functions.verifyGooglePlayPurchase(crossTenant),
    (error) => error.code === "permission-denied",
  );
});

test("Google Play RTDN synchronizes an existing purchase", async () => {
  const token = "google-play-rtdn-token";
  const hash = purchaseTokenHash(token);
  const existingExpiry = Date.now() + 86400000;
  const renewedExpiry = existingExpiry + 30 * 24 * 60 * 60 * 1000;
  const { documents, functions } = createHarness(scopeDocuments({
    [`apps/${APP_ID}/subscription_plans/1_month`]: {
      isActive: true,
      amountPaise: AMOUNT_PAISE,
      durationDays: 30,
      currency: "INR",
      name: "Monthly",
    },
    [`apps/${APP_ID}/payment_transactions/${hash}`]: {
      transactionId: `GP_${hash}`,
      providerPaymentId: token,
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
      appId: APP_ID,
      userId: UID,
      planId: "1_month",
      provider: "GOOGLE_PLAY",
      productId: "test_app_sub_1month",
      basePlanId: "monthly",
      packageName: "com.example.testapp",
      subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
      expiryTimestamp: existingExpiry,
      startDate: Date.now() - 86400000,
    },
  }), {
    googlePlayApiClientFactory: () => ({
      getSubscription: async () => ({
        packageName: "com.example.testapp",
        subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
        lineItems: [{
          productId: "test_app_sub_1month",
          offerDetails: { basePlanId: "monthly" },
          expiryTime: new Date(renewedExpiry).toISOString(),
        }],
      }),
      acknowledgeSubscription: async () => {},
    }),
  });

  const message = Buffer.from(JSON.stringify({
    packageName: "com.example.testapp",
    subscriptionNotification: {
      purchaseToken: token,
      subscriptionId: "test_app_sub_1month",
      notificationType: 2,
    },
  })).toString("base64");
  const response = webhookResponse();
  await functions.googlePlayRtdn({
    method: "POST",
    body: { message: { data: message } },
    get: (name) => name === "authorization" ? "Bearer test-token" : "",
  }, response);

  assert.equal(response.statusCode, 200);
  assert.equal(
    documents.get(`apps/${APP_ID}/payment_transactions/${hash}`).expiryTimestamp,
    renewedExpiry,
  );
});
