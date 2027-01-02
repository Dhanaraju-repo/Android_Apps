"use strict";

const assert = require("node:assert/strict");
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
    function makeQuery(filters = []) {
      return {
        where: (field, op, value) => makeQuery([...filters, { field, op, value }]),
        get: async () => {
          const docs = [];
          for (const [docPath, data] of documents) {
            const parts = docPath.split("/");
            if (parts.slice(0, -1).join("/") !== path) continue;
            const matches = filters.every(({ field, op, value }) =>
              op === "==" ? data[field] === value : false
            );
            if (!matches) continue;
            docs.push({
              ...snapshot(docPath),
              ref: document(docPath),
            });
          }
          return { size: docs.length, docs };
        },
      };
    }
    return {
      doc: (id) => document(`${path}/${id}`),
      where: (field, op, value) => makeQuery([{ field, op, value }]),
    };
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
    getUser: providers.rootGetUser || (async () => ({ uid: UID })),
    tenantManager: () => ({
      authForTenant: () => ({
        getUser: providers.tenantGetUser || (async () => ({ uid: UID })),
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
    googlePlayServiceAccountJson: secret(
      providers.googlePlayServiceAccountJson ||
      "test-google-play-service-account"
    ),
    googlePlayRtdnAudience: secret(
      providers.googlePlayRtdnAudience ||
      "test-google-play-rtdn-audience"
    ),
    authorizedAdminUid: providers.authorizedAdminUid === undefined
      ? "verified-super-admin"
      : providers.authorizedAdminUid,
    authorizedAdminTenantId: providers.authorizedAdminTenantId === undefined
      ? "admin-tenant"
      : providers.authorizedAdminTenantId,
    googlePlayApiClientFactory:
      providers.googlePlayApiClientFactory || (() => ({
        getSubscription: async () => ({ subscriptionState: "SUBSCRIPTION_STATE_PENDING" }),
        getSubscriptionProduct: async (packageName, productId) => ({
          packageName,
          productId,
          basePlans: [
            { basePlanId: "unrelated-base-plan", state: "ACTIVE" },
            ...Object.values(completeGooglePlayPlans()).map(({ basePlanId }) => ({
              basePlanId,
              state: "ACTIVE",
            })),
          ],
        }),
        getSubscriptionOffer: async (_packageName, _productId, _basePlanId, offerId) => ({
          offerId,
          state: "ACTIVE",
        }),
        acknowledgeSubscription: async () => {},
      })),
    googlePlayRtdnVerifierFactory:
      providers.googlePlayRtdnVerifierFactory ||
      (() => async () => ({ email_verified: true })),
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
    [`global_admin_configs/google_play_billing__${APP_ID}`]: {
      configType: "google_play_billing",
      appId: APP_ID,
      packageName: "com.example.testapp",
      isPublished: true,
      publishedPlans: {
        "1_month": {
          productId: "test_app_sub_1month",
          basePlanId: "monthly",
          offerId: "",
          productIdVerified: true,
          basePlanIdVerified: true,
          offerIdVerified: true,
        },
      },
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

function superAdminCallable(data = {}, uid = "verified-super-admin", tenantId = "admin-tenant") {
  return {
    auth: {
      uid,
      token: {
        sub: uid,
        aud: PROJECT_ID,
        admin: true,
        superAdmin: true,
        email: "sobhadhanaraju2@gmail.com",
        email_verified: true,
        firebase: { tenant: tenantId },
      },
    },
    data,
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

function completeGooglePlayPlans() {
  const durations = {
    "1_month": [30, 1, 299],
    "3_months": [90, 2, 799],
    "6_months": [180, 3, 1499],
    "12_months": [365, 4, 2499],
  };
  return {
    "1_month": {
      productId: "test-product-monthly",
      basePlanId: "test-base-monthly",
      offerId: "test-offer-monthly",
      durationDays: durations["1_month"][0],
      displayOrder: durations["1_month"][1],
      priceInr: durations["1_month"][2],
      enabled: true,
    },
    "3_months": {
      productId: "test-product-quarterly",
      basePlanId: "test-base-quarterly",
      offerId: "",
      durationDays: durations["3_months"][0],
      displayOrder: durations["3_months"][1],
      priceInr: durations["3_months"][2],
      enabled: true,
    },
    "6_months": {
      productId: "test-product-half-year",
      basePlanId: "test-base-half-year",
      offerId: "",
      durationDays: durations["6_months"][0],
      displayOrder: durations["6_months"][1],
      priceInr: durations["6_months"][2],
      enabled: true,
    },
    "12_months": {
      productId: "test-product-annual",
      basePlanId: "test-base-annual",
      offerId: "",
      durationDays: durations["12_months"][0],
      displayOrder: durations["12_months"][1],
      priceInr: durations["12_months"][2],
      enabled: true,
    },
  };
}

function fakeGooglePlayApiClient() {
  return {
    getSubscription: async () => ({ subscriptionState: "SUBSCRIPTION_STATE_PENDING" }),
    getSubscriptionProduct: async (packageName, productId) => ({
      packageName,
      productId,
      basePlans: [
        { basePlanId: "unrelated-base-plan", state: "ACTIVE" },
        ...Object.values(completeGooglePlayPlans()).map(({ basePlanId }) => ({
          basePlanId,
          state: "ACTIVE",
        })),
      ],
    }),
    getSubscriptionOffer: async (_packageName, _productId, _basePlanId, offerId) => ({
      offerId,
      state: "ACTIVE",
    }),
    acknowledgeSubscription: async () => {},
  };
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

  const result = await functions.getCurrentTenantEntitlement({
    ...centralCallable(),
    data: {
      appId: APP_ID,
    },
  });

  assert.deepEqual(result, { isActive: false });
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

test("Google Play billing drafts require a verified Super Admin and valid app-scoped IDs", async () => {
  const { documents, functions } = createHarness(scopeDocuments(), {
    googlePlayApiClientFactory: fakeGooglePlayApiClient,
  });
  const plans = completeGooglePlayPlans();
  const saved = await functions.saveGooglePlayBillingDraft(superAdminCallable({
    appId: APP_ID,
    packageName: "com.example.testapp",
    plans,
  }));
  assert.equal(saved.success, true);
  assert.equal(saved.isPublished, true);
  assert.equal(
    documents.get(`global_admin_configs/google_play_billing__${APP_ID}`).isPublished,
    true,
    "saving a draft must not disable or replace the published mapping",
  );
  assert.equal(
    documents.get(`global_admin_configs/google_play_billing__${APP_ID}`).draftPlans["1_month"].offerId,
    "test-offer-monthly",
  );
  assert.equal(
    [...documents.keys()].filter((path) => path.includes("content_audit_logs/google-play-billing-")).length,
    1,
  );

  await assert.rejects(
    functions.saveGooglePlayBillingDraft(superAdminCallable({
      appId: APP_ID,
      packageName: "com.example.testapp",
      plans: {
        ...plans,
        "1_month": { ...plans["1_month"], productId: "" },
      },
    })),
    (error) => error.code === "failed-precondition" &&
      error.message.includes("cannot be cleared"),
  );
  await assert.rejects(
    functions.saveGooglePlayBillingDraft({
      ...superAdminCallable({ appId: APP_ID, plans }),
      auth: { ...superAdminCallable().auth, token: { ...superAdminCallable().auth.token, superAdmin: false } },
    }),
    (error) => error.code === "permission-denied",
  );
  await assert.rejects(
    functions.saveGooglePlayBillingDraft(superAdminCallable({
      appId: APP_ID,
      plans: { ...plans, "1_month": { ...plans["1_month"], productId: "<VERIFY_FROM_PLAY_CONSOLE>" } },
    })),
    (error) => error.code === "invalid-argument",
  );
  assert.equal(
    documents.get(`global_admin_configs/google_play_billing__${APP_ID}`).draftVersion,
    1,
  );
});

test("publishing deactivates disabled duration plans without verifying their blank IDs", async () => {
  let publisherCalls = 0;
  const { documents, functions } = createHarness(scopeDocuments(), {
    googlePlayApiClientFactory: () => {
      const api = fakeGooglePlayApiClient();
      for (const method of ["getSubscriptionProduct", "getSubscriptionOffer"]) {
        const original = api[method];
        api[method] = async (...args) => {
          publisherCalls++;
          return original(...args);
        };
      }
      return api;
    },
  });
  const plans = completeGooglePlayPlans();
  plans["12_months"] = {
    ...plans["12_months"],
    productId: "",
    basePlanId: "",
    enabled: false,
  };
  await functions.publishGooglePlayBillingConfig(superAdminCallable({
    appId: APP_ID,
    packageName: "com.example.testapp",
    plans,
  }));

  assert.equal(publisherCalls, 4);
  assert.equal(
    documents.get(`global_admin_configs/google_play_billing__${APP_ID}`)
      .publishedPlans["12_months"].productIdVerified,
    false,
  );
  assert.equal(documents.get(`apps/${APP_ID}/subscription_plans/12_months`).isActive, false);
});

test("Google Play billing Admin scope is exact-UID and supports registered apps in other Firebase projects", async () => {
  const { functions } = createHarness(scopeDocuments({
    [`tenant_auth_configs/${APP_ID}`]: {
      internalAppTenantId: APP_ID,
      packageName: "com.example.testapp",
      firebaseProjectId: "another-registered-project",
      firebaseAuthTenantId: "another-registered-tenant",
    },
  }));
  const result = await functions.saveGooglePlayBillingDraft(superAdminCallable({
    appId: APP_ID,
    plans: completeGooglePlayPlans(),
  }));
  assert.equal(result.success, true);

  await assert.rejects(
    functions.saveGooglePlayBillingDraft(superAdminCallable({
      appId: APP_ID,
      plans: completeGooglePlayPlans(),
    }, "unauthorized-admin")),
    (error) => error.code === "permission-denied",
  );
});

test("Google Play plan drafts persist independently per app and audit plan values", async () => {
  const secondAppId = "other-test-app";
  const { documents, functions } = createHarness(scopeDocuments({
    [`tenant_auth_configs/${secondAppId}`]: {
      internalAppTenantId: secondAppId,
      packageName: "com.example.otherapp",
      firebaseProjectId: "another-registered-project",
      firebaseAuthTenantId: "another-registered-tenant",
    },
  }));
  const appOnePlans = completeGooglePlayPlans();
  appOnePlans["1_month"].description = "App One monthly";
  const appTwoPlans = completeGooglePlayPlans();
  appTwoPlans["1_month"].priceInr = 499;
  appTwoPlans["1_month"].description = "App Two monthly";

  await functions.saveGooglePlayBillingDraft(superAdminCallable({
    appId: APP_ID,
    packageName: "com.example.testapp",
    plans: appOnePlans,
  }));
  await functions.saveGooglePlayBillingDraft(superAdminCallable({
    appId: secondAppId,
    packageName: "com.example.otherapp",
    plans: appTwoPlans,
  }));
  await functions.publishGooglePlayBillingConfig(superAdminCallable({
    appId: APP_ID,
    packageName: "com.example.testapp",
    plans: appOnePlans,
  }));
  await functions.publishGooglePlayBillingConfig(superAdminCallable({
    appId: secondAppId,
    packageName: "com.example.otherapp",
    plans: appTwoPlans,
  }));

  const firstPlan = documents.get(`apps/${APP_ID}/subscription_plans/1_month`);
  const secondPlan = documents.get(`apps/${secondAppId}/subscription_plans/1_month`);
  assert.equal(firstPlan.priceRupees, 299);
  assert.equal(firstPlan.description, "App One monthly");
  assert.equal(secondPlan.priceRupees, 499);
  assert.equal(secondPlan.description, "App Two monthly");
  assert.equal(
    documents.get(`global_admin_configs/google_play_billing__${APP_ID}`).draftPlans["1_month"].priceInr,
    299,
  );
  assert.equal(
    documents.get(`global_admin_configs/google_play_billing__${secondAppId}`).draftPlans["1_month"].priceInr,
    499,
  );
  const auditRecords = [...documents.entries()]
    .filter(([path]) => path.includes("/content_audit_logs/google-play-billing-"))
    .map(([, record]) => record);
  assert.equal(auditRecords.length, 4);
  const secondAppDraftAudit = auditRecords.find((record) =>
    record.appId === secondAppId && record.action === "GOOGLE_PLAY_BILLING_DRAFT_SAVED"
  );
  assert.equal(secondAppDraftAudit.plans[0].planId, "1_month");
  assert.equal(secondAppDraftAudit.plans[0].updatedValues.priceInr, 499);
  assert.equal(secondAppDraftAudit.plans[0].verificationStatus, "PENDING_VERIFICATION");
});

test("Google Play billing Admin operations fail closed when ADMIN_UID is not configured", async () => {
  const { functions } = createHarness(scopeDocuments(), {
    authorizedAdminUid: "",
  });
  await assert.rejects(
    functions.saveGooglePlayBillingDraft(superAdminCallable({
      appId: APP_ID,
      plans: completeGooglePlayPlans(),
    })),
    (error) => error.code === "failed-precondition" &&
      error.message.includes("ADMIN_UID"),
  );
});

test("Google Play billing publication requires Play Console product, base plan, and offer verification", async () => {
  const plans = completeGooglePlayPlans();
  let apiCalls = 0;
  const { documents, functions } = createHarness(scopeDocuments(), {
    googlePlayApiClientFactory: () => {
      const api = fakeGooglePlayApiClient();
      for (const method of [
        "getSubscriptionProduct",
        "getSubscriptionOffer",
      ]) {
        const original = api[method];
        api[method] = async (...args) => {
          apiCalls++;
          return original(...args);
        };
      }
      return api;
    },
  });
  const published = await functions.publishGooglePlayBillingConfig(superAdminCallable({
    appId: APP_ID,
    packageName: "com.example.testapp",
    plans,
  }));
  assert.equal(published.isPublished, true);
  assert.equal(published.plans["1_month"].productIdVerified, true);
  assert.equal(published.plans["1_month"].basePlanIdVerified, true);
  assert.equal(published.plans["1_month"].offerIdVerified, true);
  assert.equal(apiCalls, 5);
  const config = documents.get(`global_admin_configs/google_play_billing__${APP_ID}`);
  assert.equal(config.publishedPlans["1_month"].offerId, "test-offer-monthly");
  assert.equal(config.verificationSource, "androidpublisher_api");
  assert.equal(
    [...documents.keys()].filter((path) => path.includes("content_audit_logs/google-play-billing-")).length,
    1,
  );

  const incompletePlans = completeGooglePlayPlans();
  incompletePlans["3_months"] = {
    ...incompletePlans["3_months"],
    productId: "",
    basePlanId: "",
    offerId: "",
  };
  await assert.rejects(
    functions.publishGooglePlayBillingConfig(superAdminCallable({
      appId: APP_ID,
      plans: incompletePlans,
    })),
    (error) => error.code === "failed-precondition",
  );
});

test("Google Play billing publication rejects malformed Publisher API responses", async () => {
  const { documents, functions } = createHarness(scopeDocuments(), {
    googlePlayApiClientFactory: () => ({
      getSubscriptionProduct: async () => null,
      getSubscriptionOffer: async () => ({ offerId: "test-offer-monthly", state: "ACTIVE" }),
    }),
  });
  const configPath = `global_admin_configs/google_play_billing__${APP_ID}`;
  const originalPublishedPlans = structuredClone(documents.get(configPath).publishedPlans);
  await assert.rejects(
    functions.publishGooglePlayBillingConfig(superAdminCallable({
      appId: APP_ID,
      packageName: "com.example.testapp",
      plans: completeGooglePlayPlans(),
    })),
    (error) => error.code === "failed-precondition" &&
      error.message.includes("invalid Product ID/Base Plan ID response"),
  );
  assert.equal(documents.get(configPath).isPublished, true);
  assert.deepEqual(documents.get(configPath).publishedPlans, originalPublishedPlans);
  assert.equal(documents.get(configPath).verificationCompletedAt, undefined);
});

test("Google Play billing publication requires an exact ACTIVE Base Plan from subscriptions.get", async () => {
  for (const [label, basePlans] of [
    ["missing", [{ basePlanId: "another-base-plan", state: "ACTIVE" }]],
    ["inactive", [{ basePlanId: "test-base-monthly", state: "INACTIVE" }]],
  ]) {
    const { functions } = createHarness(scopeDocuments(), {
      googlePlayApiClientFactory: () => ({
        ...fakeGooglePlayApiClient(),
        getSubscriptionProduct: async (packageName, productId) => ({
          packageName,
          productId,
          basePlans,
        }),
      }),
    });
    await assert.rejects(
      functions.publishGooglePlayBillingConfig(superAdminCallable({
        appId: APP_ID,
        packageName: "com.example.testapp",
        plans: completeGooglePlayPlans(),
      })),
      (error) => error.code === "failed-precondition" &&
        error.message.includes("inactive or mismatched mapping"),
      `${label} Base Plan must fail verification`,
    );
  }
});

test("Google Play billing can be unpublished without changing the saved IDs", async () => {
  const { documents, functions } = createHarness(scopeDocuments());
  const path = `global_admin_configs/google_play_billing__${APP_ID}`;
  const before = documents.get(path).publishedPlans;
  const result = await functions.unpublishGooglePlayBillingConfig(superAdminCallable({
    appId: APP_ID,
  }));
  assert.equal(result.isPublished, false);
  assert.equal(documents.get(path).isPublished, false);
  assert.deepEqual(documents.get(path).publishedPlans, before);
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
  assert.equal(first.autoRenew, false);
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
  assert.equal(cancelled.status, "ACTIVE");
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

test("Google Play non-active verified states do not report an active entitlement", async () => {
  for (const [subscriptionState, expectedStatus] of [
    ["SUBSCRIPTION_STATE_ON_HOLD", "ON_HOLD"],
    ["SUBSCRIPTION_STATE_PAUSED", "PAUSED"],
    ["SUBSCRIPTION_STATE_REVOKED", "REVOKED"],
    ["SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED", "CANCELLED"],
  ]) {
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
        getSubscription: async () => ({
          packageName: "com.example.testapp",
          subscriptionState,
          lineItems: [{
            productId: "test_app_sub_1month",
            offerDetails: { basePlanId: "monthly" },
            expiryTime: new Date(Date.now() + 86400000).toISOString(),
          }],
        }),
        acknowledgeSubscription: async () => {},
      }),
    });

    const result = await functions.verifyGooglePlayPurchase(googlePlayRequest());
    assert.equal(result.success, false, `${subscriptionState} must not grant entitlement`);
    assert.equal(result.status, expectedStatus);
  }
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
  const webhookResponse = () => ({
    statusCode: undefined,
    body: undefined,
    status(code) { this.statusCode = code; return this; },
    json(body) { this.body = body; return this; },
    send(body) { this.body = body; return this; },
  });
  const token = "google-play-rtdn-token";
  const hash = purchaseTokenHash(token);
  const existingExpiry = Date.now() + 86400000;
  const renewedExpiry = existingExpiry + 30 * 24 * 60 * 60 * 1000;
  let acknowledgementArgs;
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
      acknowledgeSubscription: async (...args) => { acknowledgementArgs = args; },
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
  assert.deepEqual(acknowledgementArgs, [
    "com.example.testapp",
    "test_app_sub_1month",
    token,
  ]);
  assert.equal(
    documents.get(`apps/${APP_ID}/payment_transactions/${hash}`).expiryTimestamp,
    renewedExpiry,
  );
});

test("Google Play billing rejects legacy 1_day_pass plan ID", async () => {
  const { functions } = createHarness(scopeDocuments(), {
    googlePlayApiClientFactory: fakeGooglePlayApiClient,
  });
  await assert.rejects(
    functions.saveGooglePlayBillingDraft(superAdminCallable({
      appId: APP_ID,
      packageName: "com.example.testapp",
      plans: {
        ...completeGooglePlayPlans(),
        "1_day_pass": {
          productId: "legacy_day_pass",
          basePlanId: "day-pass",
          offerId: "",
        },
      },
    })),
    (error) => error.code === "invalid-argument" && error.message.includes("1_day_pass"),
  );
});

test("manageTenantSubscription GRANT, EXTEND, and REVOKE mirror to Central Identity subscription/current and support root Auth lookup", async () => {
  const { documents, functions } = createHarness(
    scopeDocuments({
      [`tenant_auth_configs/${APP_ID}`]: {
        internalAppTenantId: APP_ID,
        firebaseProjectId: "android-apps-001",
        firebaseAuthTenantId: TENANT_ID,
        packageName: "com.example.testapp",
        isIdentityPlatformEnabled: true,
        isTenantAuthEnabled: true,
      },
    }),
    {
      projectId: "android-apps-001",
      tenantGetUser: async () => {
        const err = new Error("User not found in tenant");
        err.code = "auth/user-not-found";
        throw err;
      },
      rootGetUser: async (uid) => ({ uid }),
    },
  );

  // 1. GRANT Admin Premium for Central Identity user
  const grantRes = await functions.manageTenantSubscription({
    auth: {
      uid: "verified-super-admin",
      token: {
        sub: "verified-super-admin",
        admin: true,
        superAdmin: true,
        email: "sobhadhanaraju2@gmail.com",
        email_verified: true,
        aud: "android-apps-001",
        firebase: { tenant: "APPSC-Group-2-ll5o9" },
      },
    },
    data: {
      appId: APP_ID,
      targetUid: UID,
      action: "GRANT",
      planId: "3_months",
      planTitle: "3 Months Pro",
      durationDays: 90,
      expectedPriceRupees: 799,
      reason: "Manual VIP assignment test",
    },
  });

  assert.equal(grantRes.success, true);
  assert.equal(grantRes.planTitle, "3 Months Pro");
  assert.equal(grantRes.amountRupees, 799);
  assert.ok(grantRes.startDate > 0);
  assert.ok(grantRes.expiryTimestamp > grantRes.startDate);

  const centralPath = `examApps/${APP_ID}/users/${UID}/subscription/current`;
  const centralDoc = documents.get(centralPath);
  assert.ok(centralDoc, "Central Identity subscription/current must be written");
  assert.equal(centralDoc.appId, APP_ID);
  assert.equal(centralDoc.uid, UID);
  assert.equal(centralDoc.firebaseProjectId, "android-apps-001");
  assert.equal(centralDoc.firebaseAuthTenantId, TENANT_ID);
  assert.equal(centralDoc.isProSubscribed, true);
  assert.equal(centralDoc.isSubscriptionCancelled, false);
  assert.equal(centralDoc.subscriptionStatus, "ACTIVE");
  assert.equal(centralDoc.proPlanName, "3 Months Pro");
  assert.equal(centralDoc.expiresAt, grantRes.expiryTimestamp);
  assert.equal(centralDoc.startDate, grantRes.startDate);
  assert.equal(centralDoc.isAdminGranted, true);

  // 2. EXTEND preserves original startDate and extends expiry
  const extendRes = await functions.manageTenantSubscription({
    auth: {
      uid: "verified-super-admin",
      token: {
        sub: "verified-super-admin",
        admin: true,
        superAdmin: true,
        email: "sobhadhanaraju2@gmail.com",
        email_verified: true,
        aud: "android-apps-001",
        firebase: { tenant: "APPSC-Group-2-ll5o9" },
      },
    },
    data: {
      appId: APP_ID,
      targetUid: UID,
      action: "EXTEND",
      planTitle: "3 Months Pro",
      durationDays: 30,
      reason: "Bonus extension",
    },
  });

  assert.equal(extendRes.success, true);
  assert.equal(extendRes.startDate, grantRes.startDate);
  assert.ok(extendRes.expiryTimestamp > grantRes.expiryTimestamp);
  assert.equal(documents.get(centralPath).expiresAt, extendRes.expiryTimestamp);
  assert.equal(documents.get(centralPath).amountRupees, 799);

  // 3. getCurrentTenantEntitlement works for Central Identity session (no tenant claim)
  const centralEntitlement = await functions.getCurrentTenantEntitlement({
    auth: {
      uid: UID,
      token: { aud: "android-apps-001" },
    },
    data: { appId: APP_ID },
  });
  assert.equal(centralEntitlement.isActive, true);
  assert.equal(centralEntitlement.entitlement.planTitle, "3 Months Pro");
  assert.equal(centralEntitlement.entitlement.expiryTimestamp, extendRes.expiryTimestamp);
  assert.equal(centralEntitlement.entitlement.isAdminGranted, true);

  // 4. REVOKE clears Premium on Central Identity doc and callable returns inactive
  const revokeRes = await functions.manageTenantSubscription({
    auth: {
      uid: "verified-super-admin",
      token: {
        sub: "verified-super-admin",
        admin: true,
        superAdmin: true,
        email: "sobhadhanaraju2@gmail.com",
        email_verified: true,
        aud: "android-apps-001",
        firebase: { tenant: "APPSC-Group-2-ll5o9" },
      },
    },
    data: {
      appId: APP_ID,
      targetUid: UID,
      action: "REVOKE",
      reason: "Revoke test",
    },
  });

  assert.equal(revokeRes.success, true);
  const revokedDoc = documents.get(centralPath);
  assert.equal(revokedDoc.isProSubscribed, false);
  assert.equal(revokedDoc.isSubscriptionCancelled, true);
  assert.equal(revokedDoc.subscriptionStatus, "REVOKED");
  assert.equal(revokedDoc.expiresAt, 0);

  const afterRevoke = await functions.getCurrentTenantEntitlement({
    auth: {
      uid: UID,
      token: { aud: "android-apps-001" },
    },
    data: { appId: APP_ID },
  });
  assert.equal(afterRevoke.isActive, false);
});

test("Google Play verification also mirrors active subscription onto examApps/{appId}/users/{uid}/subscription/current", async () => {
  const expiry = Date.now() + 30 * 24 * 60 * 60 * 1000;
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
        subscriptionState: "SUBSCRIPTION_STATE_ACTIVE",
        lineItems: [{
          productId: "test_app_sub_1month",
          offerDetails: { basePlanId: "monthly" },
          expiryTime: new Date(expiry).toISOString(),
        }],
      }),
      acknowledgeSubscription: async () => {},
    }),
  });

  const res = await functions.verifyGooglePlayPurchase(googlePlayRequest());
  assert.equal(res.success, true);
  const centralDoc = documents.get(`examApps/${APP_ID}/users/${UID}/subscription/current`);
  assert.ok(centralDoc, "Google Play verification must mirror to central subscription/current");
  assert.equal(centralDoc.isProSubscribed, true);
  assert.equal(centralDoc.provider, "GOOGLE_PLAY");
  assert.equal(centralDoc.planTitle, "Monthly");
  assert.equal(centralDoc.expiresAt, res.expiryTimestamp);
});
