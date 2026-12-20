"use strict";

const crypto = require("node:crypto");
const test = require("node:test");
const assert = require("node:assert/strict");
const { createTenantPaymentFunctions } = require("../tenantPayments");

const PROJECT_ID = "project-a";
const APP_ID = "app-a";
const OTHER_APP_ID = "app-b";
const TENANT_ID = "tenant-a";
const USER_ID = "uid-a";
const KEY_ID = "rzp_test_public";
const KEY_SECRET = "test-key-secret";
const WEBHOOK_SECRET = "test-webhook-secret";
const DAY_MS = 24 * 60 * 60 * 1000;

class CallableError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

function createMemoryFirestore() {
  const documents = new Map();
  let transactionQueue = Promise.resolve();

  function snapshot(ref, data) {
    return {
      exists: data !== undefined,
      id: ref.id,
      ref,
      data: () => data === undefined ? undefined : structuredClone(data),
      get: (field) => data && data[field]
    };
  }

  function makeRef(path) {
    const ref = {
      path,
      id: path.split("/").at(-1),
      get parent() {
        return makeCollection(path.split("/").slice(0, -1).join("/"));
      },
      collection(name) {
        return makeCollection(`${path}/${name}`);
      },
      async get() {
        return snapshot(ref, documents.get(path));
      },
      async create(data) {
        if (documents.has(path)) throw new Error("already-exists");
        documents.set(path, structuredClone(data));
      },
      async set(data, options = {}) {
        const existing = documents.get(path);
        documents.set(
          path,
          options.merge && existing
            ? { ...existing, ...structuredClone(data) }
            : structuredClone(data)
        );
      },
      async update(data) {
        const existing = documents.get(path);
        if (!existing) throw new Error("not-found");
        documents.set(path, { ...existing, ...structuredClone(data) });
      }
    };
    return ref;
  }

  function makeQuery(collectionPath, constraints = [], maxResults = Infinity, groupName = null) {
    const query = {
      where(field, operator, value) {
        assert.equal(operator, "==");
        return makeQuery(collectionPath, [...constraints, [field, value]], maxResults, groupName);
      },
      limit(value) {
        return makeQuery(collectionPath, constraints, value, groupName);
      },
      async get() {
        let matches = [...documents.entries()].filter(([path, data]) => {
          const segments = path.split("/");
          const collectionMatches = groupName
            ? segments.length >= 2 && segments.at(-2) === groupName
            : path.startsWith(`${collectionPath}/`) &&
              segments.length === collectionPath.split("/").length + 1;
          return collectionMatches && constraints.every(([field, value]) => data[field] === value);
        });
        matches = matches.slice(0, maxResults);
        const docs = matches.map(([path, data]) => snapshot(makeRef(path), data));
        return { docs, size: docs.length, empty: docs.length === 0 };
      }
    };
    return query;
  }

  function makeCollection(path) {
    return {
      get parent() {
        const segments = path.split("/");
        return segments.length > 1
          ? makeRef(segments.slice(0, -1).join("/"))
          : null;
      },
      doc(id) {
        assert.ok(id, "Document IDs are explicit in this test fake.");
        return makeRef(`${path}/${id}`);
      },
      where(field, operator, value) {
        return makeQuery(path).where(field, operator, value);
      },
      async get() {
        return makeQuery(path).get();
      }
    };
  }

  const db = {
    collection: makeCollection,
    collectionGroup(name) {
      return makeQuery("", [], Infinity, name);
    },
    async runTransaction(callback) {
      const previous = transactionQueue;
      let release;
      transactionQueue = new Promise((resolve) => { release = resolve; });
      await previous;
      const writes = [];
      const tx = {
        async get(target) {
          if (typeof target.get === "function" && !target.path) return target.get();
          return snapshot(target, documents.get(target.path));
        },
        create(ref, data) {
          writes.push({ type: "create", ref, data: structuredClone(data) });
        },
        set(ref, data, options = {}) {
          writes.push({ type: "set", ref, data: structuredClone(data), options });
        },
        update(ref, data) {
          writes.push({ type: "update", ref, data: structuredClone(data) });
        }
      };
      try {
        const result = await callback(tx);
        for (const write of writes) {
          const existing = documents.get(write.ref.path);
          if (write.type === "create" && existing) throw new Error("already-exists");
          if (write.type === "update" && !existing) throw new Error("not-found");
          documents.set(
            write.ref.path,
            write.type === "set" && write.options.merge && existing
              ? { ...existing, ...write.data }
              : write.type === "update" && existing
                ? { ...existing, ...write.data }
                : write.data
          );
        }
        return result;
      } finally {
        release();
      }
    },
    seed(path, data) {
      documents.set(path, structuredClone(data));
    },
    read(path) {
      const data = documents.get(path);
      return data === undefined ? undefined : structuredClone(data);
    },
    entries() {
      return [...documents.entries()].map(([path, data]) => [path, structuredClone(data)]);
    }
  };
  return db;
}

function createFunctions({ extraApps = [APP_ID], durationDays = 30 } = {}) {
  const db = createMemoryFirestore();
  for (const appId of extraApps) {
    db.seed(`tenant_auth_configs/${appId}`, {
      internalAppTenantId: appId,
      firebaseProjectId: PROJECT_ID,
      firebaseAuthTenantId: TENANT_ID,
      isTenantAuthEnabled: true,
      isIdentityPlatformEnabled: true
    });
    db.seed(`apps/${appId}/subscription_plans/monthly`, {
      isActive: true,
      amountPaise: 39900,
      durationDays,
      name: "Monthly Premium",
      currency: "INR"
    });
  }

  const orders = new Map();
  const payments = new Map();
  let orderCounter = 0;
  const callable = (options, handler) =>
    typeof options === "function" ? options : handler;
  const admin = {
    app: () => ({ options: { projectId: PROJECT_ID } }),
    firestore: { FieldValue: { serverTimestamp: () => "server-time" } },
    auth: () => ({
      tenantManager: () => ({
        authForTenant: (tenantId) => ({
          getUser: async (uid) => ({ uid, tenantId })
        })
      })
    })
  };
  const secret = (value) => ({ value: () => value });
  const functions = createTenantPaymentFunctions({
    admin,
    db,
    onCall: callable,
    onRequest: callable,
    HttpsError: CallableError,
    razorpayKeyId: secret(KEY_ID),
    razorpayKeySecret: secret(KEY_SECRET),
    razorpayWebhookSecret: secret(WEBHOOK_SECRET),
    razorpayClientFactory: () => ({
      orders: {
        create: async ({ amount, currency }) => {
          const order = { id: `order_${++orderCounter}`, amount, currency };
          orders.set(order.id, order);
          return order;
        }
      },
      payments: {
        fetch: async (paymentId) => {
          const payment = payments.get(paymentId);
          if (!payment) throw new Error("payment-not-found");
          return structuredClone(payment);
        }
      }
    })
  });
  return { functions, db, orders, payments };
}

const auth = (uid = USER_ID, tenantId = TENANT_ID, admin = false) => ({
  uid,
  token: { aud: PROJECT_ID, admin, firebase: { tenant: tenantId } }
});

async function createOrder(setup, appId = APP_ID) {
  return setup.functions.createRazorpayOrder({
    data: {
      appId,
      planId: "monthly",
      amountRupees: 1,
      planTitle: "Client-supplied title",
      durationDays: 1
    },
    auth: auth()
  });
}

function paymentFor(order, id = "pay_success") {
  return {
    id,
    order_id: order.id,
    status: "captured",
    amount: order.amount,
    currency: order.currency
  };
}

function signatureFor(orderId, paymentId) {
  return crypto.createHmac("sha256", KEY_SECRET)
    .update(`${orderId}|${paymentId}`)
    .digest("hex");
}

function webhookRequest(event, eventId = "event-001") {
  const rawBody = Buffer.from(JSON.stringify(event));
  const signature = crypto.createHmac("sha256", WEBHOOK_SECRET).update(rawBody).digest("hex");
  return {
    req: {
      method: "POST",
      rawBody,
      body: event,
      get: (name) => ({
        "x-razorpay-signature": signature,
        "x-razorpay-event-id": eventId
      }[name.toLowerCase()])
    },
    res: {
      statusCode: 200,
      body: null,
      status(code) {
        this.statusCode = code;
        return this;
      },
      json(value) {
        this.body = value;
        return this;
      },
      send(value) {
        this.body = value;
        return this;
      }
    }
  };
}

async function postWebhook(setup, event, eventId) {
  const { req, res } = webhookRequest(event, eventId);
  await setup.functions.razorpayWebhook(req, res);
  return res;
}

function paymentEvent(payment) {
  return {
    event: "payment.captured",
    payload: { payment: { entity: payment } }
  };
}

test("creates trusted Razorpay orders and activates a matching captured payment", async () => {
  const setup = createFunctions();
  const result = await createOrder(setup);
  assert.equal(result.keyId, KEY_ID);
  assert.equal(result.amountPaise, 39900);
  assert.equal(result.amountRupees, 399);
  assert.equal(result.planId, "monthly");

  const order = setup.orders.get(result.orderId);
  const payment = paymentFor(order);
  setup.payments.set(payment.id, payment);
  const verified = await setup.functions.verifyRazorpayPayment({
    data: {
      appId: APP_ID,
      orderId: order.id,
      paymentId: payment.id,
      signature: signatureFor(order.id, payment.id)
    },
    auth: auth()
  });

  assert.equal(verified.success, true);
  assert.equal(verified.appId, APP_ID);
  assert.equal(verified.userId, USER_ID);
  assert.equal(verified.amountRupees, 399);
  assert.equal(verified.currency, "INR");
  assert.equal(
    setup.db.read(`subscriptions/${APP_ID}__${TENANT_ID}__${USER_ID}`).status,
    "ACTIVE"
  );
  assert.equal(
    setup.db.read(`apps/${APP_ID}/payment_orders/${order.id}`).providerPaymentId,
    payment.id
  );
});

test("rejects invalid signatures and mismatched Razorpay payment details without granting access", async () => {
  const setup = createFunctions();
  const result = await createOrder(setup);
  const order = setup.orders.get(result.orderId);
  const payment = { ...paymentFor(order), amount: order.amount - 100 };
  setup.payments.set(payment.id, payment);

  await assert.rejects(
    setup.functions.verifyRazorpayPayment({
      data: {
        appId: APP_ID,
        orderId: order.id,
        paymentId: payment.id,
        signature: "0".repeat(64)
      },
      auth: auth()
    }),
    (error) => error.code === "permission-denied"
  );
  await assert.rejects(
    setup.functions.verifyRazorpayPayment({
      data: {
        appId: APP_ID,
        orderId: order.id,
        paymentId: payment.id,
        signature: signatureFor(order.id, payment.id)
      },
      auth: auth()
    }),
    (error) => error.code === "failed-precondition"
  );
  assert.equal(setup.db.read(`subscriptions/${APP_ID}__${TENANT_ID}__${USER_ID}`), undefined);
});

test("webhook retries unmatched orders and processes the same event after the order appears", async () => {
  const setup = createFunctions();
  const order = {
    id: "order_delayed",
    amount: 39900,
    currency: "INR"
  };
  const payment = paymentFor(order, "pay_delayed");
  setup.payments.set(payment.id, payment);
  const event = paymentEvent(payment);

  const first = await postWebhook(setup, event, "event-delayed");
  assert.equal(first.statusCode, 503);
  assert.equal(
    setup.db.read(`razorpay_webhook_events/${crypto.createHash("sha256").update("event-delayed").digest("hex")}`).status,
    "RETRYABLE"
  );

  setup.db.seed(`apps/${APP_ID}/payment_orders/${order.id}`, {
    orderId: order.id,
    appId: APP_ID,
    firebaseProjectId: PROJECT_ID,
    firebaseAuthTenantId: TENANT_ID,
    userId: USER_ID,
    planId: "monthly",
    planTitle: "Monthly Premium",
    amountPaise: order.amount,
    durationDays: 30,
    currency: order.currency,
    status: "INITIATED"
  });
  const retry = await postWebhook(setup, event, "event-delayed");
  assert.equal(retry.statusCode, 200);
  assert.equal(retry.body.status, "ok");
});

test("records webhook processing and safely acknowledges duplicate delivery", async () => {
  const setup = createFunctions();
  const result = await createOrder(setup);
  const order = setup.orders.get(result.orderId);
  const payment = paymentFor(order, "pay_duplicate_event");
  setup.payments.set(payment.id, payment);
  const event = paymentEvent(payment);

  const first = await postWebhook(setup, event, "event-duplicate-1");
  const second = await postWebhook(setup, event, "event-duplicate-2");
  const repeated = await postWebhook(setup, event, "event-duplicate-2");
  assert.equal(first.statusCode, 200);
  assert.equal(first.body.status, "ok");
  assert.equal(second.statusCode, 200);
  assert.equal(second.body.status, "ok");
  assert.equal(repeated.statusCode, 200);
  assert.equal(repeated.body.status, "duplicate");

  const eventHash = crypto.createHash("sha256").update("event-duplicate-2").digest("hex");
  const storedEvent = setup.db.read(`razorpay_webhook_events/${eventHash}`);
  assert.equal(storedEvent.status, "PROCESSED");
  assert.equal(storedEvent.attempts, 1);
  assert.equal(storedEvent.providerPaymentId, payment.id);
  assert.equal(
    setup.db.entries().filter(([path]) => path === `apps/${APP_ID}/payment_transactions/${payment.id}`).length,
    1
  );
});

test("rejects ambiguous duplicate order records without activating either app", async () => {
  const setup = createFunctions({ extraApps: [APP_ID, OTHER_APP_ID] });
  const orderId = "order_ambiguous";
  const order = {
    orderId,
    appId: APP_ID,
    firebaseProjectId: PROJECT_ID,
    firebaseAuthTenantId: TENANT_ID,
    userId: USER_ID,
    planId: "monthly",
    planTitle: "Monthly Premium",
    amountPaise: 39900,
    durationDays: 30,
    currency: "INR",
    status: "INITIATED"
  };
  setup.db.seed(`apps/${APP_ID}/payment_orders/${orderId}`, order);
  setup.db.seed(`apps/${OTHER_APP_ID}/payment_orders/${orderId}`, {
    ...order,
    appId: OTHER_APP_ID,
    firebaseAuthTenantId: "tenant-b",
    userId: "uid-b"
  });
  const payment = paymentFor({ id: orderId, amount: 39900, currency: "INR" }, "pay_ambiguous");
  setup.payments.set(payment.id, payment);

  const result = await postWebhook(setup, paymentEvent(payment), "event-ambiguous");
  assert.equal(result.statusCode, 500);
  assert.equal(result.body.status, "ambiguous_order");
  assert.equal(setup.db.read(`subscriptions/${APP_ID}__${TENANT_ID}__${USER_ID}`), undefined);
});

test("prevents a payment order from being verified from another Exam App", async () => {
  const setup = createFunctions({ extraApps: [APP_ID, OTHER_APP_ID] });
  const result = await createOrder(setup);
  const order = setup.orders.get(result.orderId);
  const payment = paymentFor(order, "pay_cross_app");
  setup.payments.set(payment.id, payment);

  await assert.rejects(
    setup.functions.verifyRazorpayPayment({
      data: {
        appId: OTHER_APP_ID,
        orderId: order.id,
        paymentId: payment.id,
        signature: signatureFor(order.id, payment.id)
      },
      auth: auth()
    }),
    (error) => error.code === "permission-denied"
  );
  assert.equal(setup.db.read(`subscriptions/${OTHER_APP_ID}__${TENANT_ID}__${USER_ID}`), undefined);
});

test("rejects callers from a different Firebase Auth tenant", async () => {
  const setup = createFunctions();
  await assert.rejects(
    setup.functions.createRazorpayOrder({
      data: { appId: APP_ID, planId: "monthly" },
      auth: auth(USER_ID, "tenant-b")
    }),
    (error) => error.code === "permission-denied"
  );
});

test("rejects webhooks with an invalid HMAC without recording or processing the event", async () => {
  const setup = createFunctions();
  const event = paymentEvent({
    id: "pay_invalid_webhook",
    order_id: "order_unknown",
    status: "captured"
  });
  const { req, res } = webhookRequest(event, "event-invalid-signature");
  req.get = (name) => name.toLowerCase() === "x-razorpay-signature"
    ? "0".repeat(64)
    : "event-invalid-signature";

  await setup.functions.razorpayWebhook(req, res);
  assert.equal(res.statusCode, 400);
  assert.equal(setup.db.entries().some(([path]) => path.startsWith("razorpay_webhook_events/")), false);
});

test("extends an active subscription from its existing expiry on renewal", async () => {
  const setup = createFunctions();
  const firstResult = await createOrder(setup);
  const firstOrder = setup.orders.get(firstResult.orderId);
  const firstPayment = paymentFor(firstOrder, "pay_first");
  setup.payments.set(firstPayment.id, firstPayment);
  await setup.functions.verifyRazorpayPayment({
    data: {
      appId: APP_ID,
      orderId: firstOrder.id,
      paymentId: firstPayment.id,
      signature: signatureFor(firstOrder.id, firstPayment.id)
    },
    auth: auth()
  });
  const firstExpiry = setup.db.read(`subscriptions/${APP_ID}__${TENANT_ID}__${USER_ID}`).expiryTimestamp;

  const secondResult = await createOrder(setup);
  const secondOrder = setup.orders.get(secondResult.orderId);
  const secondPayment = paymentFor(secondOrder, "pay_second");
  setup.payments.set(secondPayment.id, secondPayment);
  const renewed = await setup.functions.verifyRazorpayPayment({
    data: {
      appId: APP_ID,
      orderId: secondOrder.id,
      paymentId: secondPayment.id,
      signature: signatureFor(secondOrder.id, secondPayment.id)
    },
    auth: auth()
  });

  assert.ok(renewed.expiryTimestamp >= firstExpiry + 30 * DAY_MS);
});

test("serializes concurrent admin extensions and bases both on transactionally-read expiry", async () => {
  const setup = createFunctions();
  const now = Date.now();
  const subscriptionPath = `subscriptions/${APP_ID}__${TENANT_ID}__uid-target`;
  const existing = {
    appId: APP_ID,
    firebaseProjectId: PROJECT_ID,
    firebaseAuthTenantId: TENANT_ID,
    userId: "uid-target",
    isVerified: true,
    status: "ACTIVE",
    expiryTimestamp: now + 90 * DAY_MS
  };
  setup.db.seed(subscriptionPath, existing);
  setup.db.seed(`entitlements/${APP_ID}__${TENANT_ID}__uid-target`, existing);
  const request = () => setup.functions.manageTenantSubscription({
    data: {
      appId: APP_ID,
      targetUid: "uid-target",
      action: "EXTEND",
      durationDays: 30,
      planTitle: "Admin Extension"
    },
    auth: auth(USER_ID, TENANT_ID, true)
  });

  await Promise.all([request(), request()]);
  const current = setup.db.read(subscriptionPath);
  assert.ok(current.expiryTimestamp >= existing.expiryTimestamp + 60 * DAY_MS);
  const activeAdminGrants = setup.db.entries()
    .filter(([path, record]) =>
      path.startsWith("entitlements/ADMIN_") &&
      record.appId === APP_ID &&
      record.userId === "uid-target" &&
      record.status === "ACTIVE"
    );
  assert.equal(activeAdminGrants.length, 1);
});

test("allows centralized superAdmin to manage target app subscription while blocking cross-tenant regular admins and users", async () => {
  const setup = createFunctions();
  const secondAppId = "andhra-pradesh-ap-dsc";
  const secondTenantId = "tn-andhra-pradesh-ap-dsc";
  setup.db.seed(`tenant_auth_configs/${secondAppId}`, {
    internalAppTenantId: secondAppId,
    firebaseProjectId: PROJECT_ID,
    firebaseAuthTenantId: secondTenantId,
    isTenantAuthEnabled: true,
    isIdentityPlatformEnabled: true
  });

  // 1. Regular tenant admin from APP_ID must NOT manage secondAppId
  await assert.rejects(
    () => setup.functions.manageTenantSubscription({
      data: {
        appId: secondAppId,
        targetUid: "uid-dsc-student",
        action: "GRANT",
        durationDays: 30,
        planTitle: "Unauthorized Grant"
      },
      auth: auth("uid-tenant-admin", TENANT_ID, true)
    }),
    (err) => err.code === "permission-denied"
  );

  // 2. Centralized superAdmin CAN manage secondAppId, and entitlement is stamped strictly with secondTenantId
  await setup.functions.manageTenantSubscription({
    data: {
      appId: secondAppId,
      targetUid: "uid-dsc-student",
      action: "GRANT",
      durationDays: 90,
      planTitle: "DSC Pro 90D"
    },
    auth: {
      uid: "uid-central-super-admin",
      token: { aud: PROJECT_ID, admin: true, superAdmin: true, firebase: { tenant: TENANT_ID } }
    }
  });

  const dscSub = setup.db.read(`subscriptions/${secondAppId}__${secondTenantId}__uid-dsc-student`);
  assert.ok(dscSub, "Expected DSC subscription record to exist");
  assert.equal(dscSub.appId, secondAppId);
  assert.equal(dscSub.firebaseAuthTenantId, secondTenantId);
  assert.equal(dscSub.status, "ACTIVE");

  // 3. APP_ID must NOT have received any entitlement for uid-dsc-student
  const appscSub = setup.db.read(`subscriptions/${APP_ID}__${TENANT_ID}__uid-dsc-student`);
  assert.equal(appscSub, undefined);
});

test("manageTenantSubscription enforces authoritative app plan pricing, duration, metadata, and rejects mismatches", async () => {
  const setup = createFunctions({ extraApps: [APP_ID, OTHER_APP_ID] });
  const features = ["All Subjects Unlocked", "5000+ Topic MCQs", "Offline Downloads"];
  setup.db.seed(`apps/${APP_ID}/subscription_plans/6_months`, {
    planId: "6_months",
    appId: APP_ID,
    name: "6 Months",
    amountPaise: 49900,
    priceRupees: 499,
    durationDays: 180,
    currency: "INR",
    isActive: true,
    isSoftDeleted: false,
    targetAppIds: [APP_ID],
    features
  });
  setup.db.seed(`apps/${APP_ID}/subscription_plans/inactive_plan`, {
    planId: "inactive_plan",
    appId: APP_ID,
    name: "Retired Plan",
    amountPaise: 29900,
    durationDays: 90,
    currency: "INR",
    isActive: false,
    targetAppIds: [APP_ID]
  });
  setup.db.seed(`apps/${APP_ID}/subscription_plans/leaked_plan`, {
    planId: "leaked_plan",
    appId: OTHER_APP_ID,
    name: "Other Exam Plan",
    amountPaise: 79900,
    durationDays: 360,
    currency: "INR",
    isActive: true,
    targetAppIds: [OTHER_APP_ID]
  });

  // Reject price mismatch
  await assert.rejects(
    () => setup.functions.manageTenantSubscription({
      data: {
        appId: APP_ID,
        targetUid: "uid-student-1",
        action: "GRANT",
        planId: "6_months",
        planTitle: "6 Months",
        durationDays: 180,
        expectedPriceRupees: 199
      },
      auth: auth(USER_ID, TENANT_ID, true)
    }),
    (err) => err.code === "failed-precondition"
  );

  // Reject duration mismatch (e.g. legacy 365 vs canonical 180)
  await assert.rejects(
    () => setup.functions.manageTenantSubscription({
      data: {
        appId: APP_ID,
        targetUid: "uid-student-1",
        action: "GRANT",
        planId: "6_months",
        planTitle: "6 Months",
        durationDays: 365,
        expectedPriceRupees: 499
      },
      auth: auth(USER_ID, TENANT_ID, true)
    }),
    (err) => err.code === "failed-precondition"
  );

  // Reject plan title mismatch
  await assert.rejects(
    () => setup.functions.manageTenantSubscription({
      data: {
        appId: APP_ID,
        targetUid: "uid-student-1",
        action: "GRANT",
        planId: "6_months",
        planTitle: "12 Months Complete Mastery",
        durationDays: 180,
        expectedPriceRupees: 499
      },
      auth: auth(USER_ID, TENANT_ID, true)
    }),
    (err) => err.code === "failed-precondition"
  );

  // Reject inactive plan and cross-app plan
  await assert.rejects(
    () => setup.functions.manageTenantSubscription({
      data: {
        appId: APP_ID,
        targetUid: "uid-student-1",
        action: "GRANT",
        planId: "inactive_plan"
      },
      auth: auth(USER_ID, TENANT_ID, true)
    }),
    (err) => err.code === "failed-precondition"
  );
  await assert.rejects(
    () => setup.functions.manageTenantSubscription({
      data: {
        appId: APP_ID,
        targetUid: "uid-student-1",
        action: "GRANT",
        planId: "leaked_plan"
      },
      auth: auth(USER_ID, TENANT_ID, true)
    }),
    (err) => err.code === "permission-denied"
  );

  // Valid grant writes identical authoritative fields across all Firestore paths
  const granted = await setup.functions.manageTenantSubscription({
    data: {
      appId: APP_ID,
      targetUid: "uid-student-1",
      action: "GRANT",
      planId: "6_months",
      planTitle: "6 Months",
      durationDays: 180,
      expectedPriceRupees: 499
    },
    auth: auth(USER_ID, TENANT_ID, true)
  });

  assert.equal(granted.planId, "6_months");
  assert.equal(granted.planTitle, "6 Months");
  assert.equal(granted.amountRupees, 499);
  assert.equal(granted.durationDays, 180);
  assert.equal(granted.currency, "INR");

  const subDoc = setup.db.read(`subscriptions/${APP_ID}__${TENANT_ID}__uid-student-1`);
  const centralDoc = setup.db.read(`examApps/${APP_ID}/users/uid-student-1/subscription/current`);
  const appUserDoc = setup.db.read(`apps/${APP_ID}/users/uid-student-1`);
  const scopedUserDoc = setup.db.read(`users/${APP_ID}__uid-student-1`);

  for (const doc of [subDoc, centralDoc]) {
    assert.equal(doc.planId, "6_months");
    assert.equal(doc.planTitle, "6 Months");
    assert.equal(doc.amountRupees, 499);
    assert.equal(doc.durationDays, 180);
    assert.equal(doc.currency, "INR");
    assert.deepEqual(doc.features, features);
    assert.equal(doc.expiresAt, doc.expiryTimestamp);
  }
  assert.equal(appUserDoc.proPlanId, "6_months");
  assert.equal(appUserDoc.proPlanName, "6 Months");
  assert.equal(appUserDoc.amountRupees, 499);
  assert.equal(appUserDoc.durationDays, 180);
  assert.equal(scopedUserDoc.proPlanId, "6_months");

  // Confirm zero leakage into OTHER_APP_ID
  assert.equal(setup.db.read(`subscriptions/${OTHER_APP_ID}__${TENANT_ID}__uid-student-1`), undefined);
});

