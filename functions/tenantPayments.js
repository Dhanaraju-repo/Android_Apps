"use strict";

const crypto = require("crypto");
const {
  createGooglePlayApiClient,
  createGooglePlayRtdnVerifier,
  getBasePlanId,
  getOfferId,
  getLineItemForProduct,
  normalizeSubscriptionState,
  parseExpiryTimestamp,
  parsePubSubMessage,
  purchaseTokenHash
} = require("./googlePlayBilling");
const {
  SUPER_ADMIN_EMAILS,
  normalizeEmail,
  normalizeTenantId,
  isAuthorizedSuperAdminToken
} = require("./superAdminAuth");

const MAX_DURATION_DAYS = 3650;
const GOOGLE_PLAY_PLAN_IDS = [
  "1_month",
  "3_months",
  "6_months",
  "12_months"
];

function resolvePaymentOrderScope(orderSnapshot) {
  const ref = orderSnapshot && orderSnapshot.ref;
  const path = ref && typeof ref.path === "string" ? ref.path : "";
  const parts = path.split("/");
  if (
    parts.length !== 4 ||
    parts[0] !== "apps" ||
    parts[2] !== "payment_orders" ||
    !parts[1] ||
    !parts[3]
  ) {
    return null;
  }

  const order = orderSnapshot.data() || {};
  const projectId = typeof order.firebaseProjectId === "string"
    ? order.firebaseProjectId.trim()
    : "";
  const tenantId = typeof order.firebaseAuthTenantId === "string"
    ? order.firebaseAuthTenantId.trim()
    : "";
  const uid = typeof order.userId === "string" ? order.userId.trim() : "";
  if (
    order.appId !== parts[1] ||
    order.orderId !== parts[3] ||
    !projectId ||
    !tenantId ||
    !uid
  ) {
    return null;
  }

  return {
    appId: parts[1],
    projectId,
    tenantId,
    uid
  };
}

function createTenantPaymentFunctions({
  app,
  auth,
  fieldValue,
  db,
  onCall,
  onRequest,
  HttpsError,
  googlePlayServiceAccountJson,
  googlePlayRtdnAudience,
  authorizedAdminUid = process.env.ADMIN_UID,
  authorizedAdminTenantId = process.env.ADMIN_TENANT_ID || "APPSC-Group-2-ll5o9",
  googlePlayApiClientFactory = createGooglePlayApiClient,
  googlePlayRtdnVerifierFactory = createGooglePlayRtdnVerifier
}) {
  function fail(code, message) {
    throw new HttpsError(code, message);
  }

  function cleanId(value, label) {
    const id = typeof value === "string" ? value.trim() : "";
    if (!id || id.includes("/") || id === "." || id === "..") {
      fail("invalid-argument", `${label} is required.`);
    }
    return id;
  }

  function cleanPackageName(value) {
    const packageName = typeof value === "string" ? value.trim() : "";
    if (
      !packageName ||
      packageName.length > 255 ||
      !/^([a-zA-Z0-9_]+\.)+[a-zA-Z0-9_]+$/.test(packageName)
    ) {
      fail("invalid-argument", "A valid Android package name is required.");
    }
    return packageName;
  }

  function cleanPurchaseToken(value) {
    const token = typeof value === "string" ? value.trim() : "";
    if (
      !token ||
      token.length > 4096 ||
      /[\u0000-\u001f\u007f]/.test(token)
    ) {
      fail("invalid-argument", "A valid Google Play purchase token is required.");
    }
    return token;
  }

  let googlePlayApiClientCache;
  let googlePlayRtdnVerifierCache;

  function getGooglePlayApiClient() {
    if (googlePlayApiClientCache) return googlePlayApiClientCache;
    if (!googlePlayServiceAccountJson || typeof googlePlayServiceAccountJson.value !== "function") {
      fail("failed-precondition", "Google Play service account credentials are not configured.");
    }
    googlePlayApiClientCache = googlePlayApiClientFactory(
      googlePlayServiceAccountJson.value()
    );
    return googlePlayApiClientCache;
  }

  function getGooglePlayRtdnVerifier() {
    if (googlePlayRtdnVerifierCache) return googlePlayRtdnVerifierCache;
    if (
      !googlePlayRtdnAudience ||
      typeof googlePlayRtdnAudience.value !== "function"
    ) {
      fail("failed-precondition", "Google Play RTDN audience is not configured.");
    }
    googlePlayRtdnVerifierCache = googlePlayRtdnVerifierFactory(
      googlePlayRtdnAudience.value(),
      String(process.env.GOOGLE_PLAY_RTDN_SERVICE_ACCOUNT_EMAIL || "").trim()
    );
    return googlePlayRtdnVerifierCache;
  }

  function resolveGooglePlayPlan(billingConfig, productId) {
    const matched = Object.entries(billingConfig.publishedPlans || {})
      .find(([, plan]) => plan && plan.productId === productId);
    if (!matched) {
      fail("failed-precondition", "The Google Play product is not published for this app.");
    }
    const [planId, plan] = matched;
    if (
      !GOOGLE_PLAY_PLAN_IDS.includes(planId) ||
      plan.enabled === false ||
      plan.productIdVerified !== true ||
      plan.basePlanIdVerified !== true ||
      (plan.offerId ? plan.offerIdVerified !== true : false)
    ) {
      fail("failed-precondition", "The Google Play product configuration has not been verified.");
    }
    return { planId, plan };
  }

  async function requireGooglePlayBillingAdmin(context, requestedAppId) {
    if (!context || !context.auth || !context.auth.uid) {
      fail("unauthenticated", "Authentication required.");
    }
    const token = context.auth.token || {};
    const authorizedUid = String(authorizedAdminUid || "").trim();
    if (!authorizedUid) {
      fail("failed-precondition", "ADMIN_UID must be configured before managing Google Play billing.");
    }
    if (context.auth.uid !== authorizedUid || token.sub !== authorizedUid) {
      fail("permission-denied", "This Firebase UID is not authorized for Super Admin access.");
    }
    const adminTenantId = String(authorizedAdminTenantId || "").trim();
    if (!adminTenantId || normalizeTenantId(token) !== adminTenantId) {
      fail("permission-denied", "The Super Admin session belongs to a different Firebase tenant.");
    }
    if (!isAuthorizedSuperAdminToken(token, {
      expectedUid: authorizedUid,
      expectedTenantId: adminTenantId
    })) {
      fail("permission-denied", "Verified Super Admin access is required.");
    }
    const projectId =
      (app.options && app.options.projectId) ||
      process.env.GCLOUD_PROJECT ||
      process.env.GOOGLE_CLOUD_PROJECT ||
      "";
    if (token.aud !== projectId) {
      fail("permission-denied", "The Super Admin session belongs to a different Firebase project.");
    }
    const appId = cleanId(requestedAppId, "appId");
    const appSnapshot = await db.collection("tenant_auth_configs").doc(appId).get();
    const appConfig = appSnapshot.exists ? appSnapshot.data() || {} : {};
    if (
      appConfig.internalAppTenantId !== appId ||
      typeof appConfig.firebaseProjectId !== "string" ||
      !appConfig.firebaseProjectId.trim() ||
      typeof appConfig.firebaseAuthTenantId !== "string" ||
      !appConfig.firebaseAuthTenantId.trim() ||
      typeof appConfig.packageName !== "string" ||
      !appConfig.packageName.trim()
    ) {
      fail("permission-denied", "The target app is not registered for centralized billing management.");
    }
    return {
      appId,
      packageName: cleanPackageName(appConfig.packageName),
      uid: context.auth.uid,
      email: normalizeEmail(token.email)
    };
  }

  function normalizeGooglePlayPlanInputs(value, previousPlans = {}) {
    if (!value || typeof value !== "object" || Array.isArray(value)) {
      fail("invalid-argument", "A plan mapping is required for every billing plan.");
    }
    const extras = Object.keys(value).filter((planId) => !GOOGLE_PLAY_PLAN_IDS.includes(planId));
    if (extras.length) {
      fail("invalid-argument", `Unsupported Google Play plan ID: ${extras[0]}.`);
    }
    const plans = {};
    const productOwners = new Map();
    const defaultDurationDays = {
      "1_month": 30,
      "3_months": 90,
      "6_months": 180,
      "12_months": 365
    };
    for (const [index, planId] of GOOGLE_PLAY_PLAN_IDS.entries()) {
      const input = value[planId];
      if (!input || typeof input !== "object" || Array.isArray(input)) {
        fail("invalid-argument", `Billing mapping for '${planId}' is required.`);
      }
      const previous = previousPlans && typeof previousPlans[planId] === "object"
        ? previousPlans[planId]
        : {};
      const normalized = {};
      for (const field of ["productId", "basePlanId", "offerId"]) {
        const candidate = input[field] === undefined || input[field] === null
          ? ""
          : input[field];
        if (typeof candidate !== "string") {
          fail("invalid-argument", `Google Play ${field} for '${planId}' must be text.`);
        }
        const identifier = candidate.trim();
        if (identifier.length > 150 || /[<>]/.test(identifier) || /[^A-Za-z0-9._-]/.test(identifier)) {
          fail("invalid-argument", `Google Play ${field} for '${planId}' has an invalid format.`);
        }
        normalized[field] = identifier;
      }
      for (const field of ["description", "promotionalLabel"]) {
        const candidate = input[field] === undefined || input[field] === null
          ? previous[field] || ""
          : input[field];
        if (typeof candidate !== "string" || candidate.length > (field === "description" ? 500 : 80)) {
          fail("invalid-argument", `Google Play ${field} for '${planId}' must be text within the allowed length.`);
        }
        normalized[field] = candidate.trim();
      }
      const priceInr = input.priceInr === undefined ? previous.priceInr ?? 0 : input.priceInr;
      const durationDays = input.durationDays === undefined
        ? previous.durationDays ?? defaultDurationDays[planId]
        : input.durationDays;
      const displayOrder = input.displayOrder === undefined
        ? previous.displayOrder ?? index + 1
        : input.displayOrder;
      const enabled = input.enabled === undefined
        ? previous.enabled !== false
        : input.enabled;
      if (!Number.isSafeInteger(priceInr) || priceInr <= 0 || priceInr > 10000000) {
        fail("invalid-argument", `Price for '${planId}' must be a positive whole number of rupees.`);
      }
      if (!Number.isSafeInteger(durationDays) || durationDays !== defaultDurationDays[planId]) {
        fail("invalid-argument", `Duration for '${planId}' does not match the supported subscription duration.`);
      }
      if (!Number.isSafeInteger(displayOrder) || displayOrder < 0 || displayOrder > 999) {
        fail("invalid-argument", `Display order for '${planId}' must be between 0 and 999.`);
      }
      if (typeof enabled !== "boolean") {
        fail("invalid-argument", `Activation state for '${planId}' must be a boolean.`);
      }
      normalized.priceInr = priceInr;
      normalized.durationDays = durationDays;
      normalized.displayOrder = displayOrder;
      normalized.enabled = enabled;
      if (normalized.productId) {
        const owner = productOwners.get(normalized.productId);
        if (owner) {
          fail("invalid-argument", `Product ID '${normalized.productId}' is also assigned to '${owner}'.`);
        }
        productOwners.set(normalized.productId, planId);
      }
      plans[planId] = normalized;
    }
    return plans;
  }

  async function verifyGooglePlayPlanMappings(packageName, plans) {
    const api = getGooglePlayApiClient();
    const verifiedPlans = {};
    for (const planId of GOOGLE_PLAY_PLAN_IDS) {
      const plan = plans[planId];
      if (!plan.enabled) {
        verifiedPlans[planId] = {
          ...plan,
          productIdVerified: false,
          basePlanIdVerified: false,
          offerIdVerified: false
        };
        continue;
      }
      if (plan.enabled && (!plan.productId || !plan.basePlanId)) {
        fail(
          "failed-precondition",
          `Google Play Product ID and Base Plan ID are required for '${planId}'.`
        );
      }
    }
    for (const planId of GOOGLE_PLAY_PLAN_IDS) {
      const plan = plans[planId];
      if (!plan.enabled) {
        verifiedPlans[planId] = {
          ...plan,
          productIdVerified: false,
          basePlanIdVerified: false,
          offerIdVerified: false
        };
        continue;
      }
      let product;
      try {
        product = await api.getSubscriptionProduct(packageName, plan.productId);
      } catch (error) {
        const status = error && (
          error.code === 404 ||
          error.status === 404 ||
          error.response?.status === 404
        ) ? "not found" : "could not be verified";
        fail(
          "failed-precondition",
          `Google Play Product ID/Base Plan ID for '${planId}' ${status} for package '${packageName}'.`
        );
      }
      if (!product || typeof product !== "object") {
        fail(
          "failed-precondition",
          `Google Play returned an invalid Product ID/Base Plan ID response for '${planId}'.`
        );
      }
      const basePlan = Array.isArray(product.basePlans)
        ? product.basePlans.find((candidate) =>
          candidate && candidate.basePlanId === plan.basePlanId
        )
        : null;
      if (
        product.productId !== plan.productId ||
        !basePlan ||
        basePlan.state !== "ACTIVE"
      ) {
        fail(
          "failed-precondition",
          `Google Play returned an inactive or mismatched mapping for '${planId}'.`
        );
      }
      if (plan.offerId) {
        let offer;
        try {
          offer = await api.getSubscriptionOffer(
            packageName,
            plan.productId,
            plan.basePlanId,
            plan.offerId
          );
        } catch (error) {
          const status = error && (
            error.code === 404 ||
            error.status === 404 ||
            error.response?.status === 404
          ) ? "not found" : "could not be verified";
          fail("failed-precondition", `Google Play Offer ID for '${planId}' ${status}.`);
        }
        if (
          offer.offerId !== plan.offerId ||
          offer.state !== "ACTIVE"
        ) {
          fail("failed-precondition", `Google Play returned an inactive or mismatched offer for '${planId}'.`);
        }
      }
      verifiedPlans[planId] = {
        ...plan,
        productIdVerified: true,
        basePlanIdVerified: true,
        offerIdVerified: true
      };
    }
    return verifiedPlans;
  }

  function createGooglePlayBillingAudit(scope, action, version, planCount) {
    const auditRef = db.collection("apps").doc(scope.appId)
      .collection("content_audit_logs").doc(`google-play-billing-${crypto.randomUUID()}`);
    return {
      auditRef,
      record: {
      appId: scope.appId,
      packageName: scope.packageName,
      action,
      version,
      planCount,
      adminUid: scope.uid,
      adminEmail: scope.email,
      timestamp: fieldValue.serverTimestamp(),
      timestampMs: Date.now()
      }
    };
  }

  async function getPublishedGooglePlayBillingConfig(appId, packageName) {
    const snapshot = await db.collection("global_admin_configs")
      .doc(`google_play_billing__${appId}`).get();
    const config = snapshot.exists ? snapshot.data() || {} : {};
    if (
      config.configType !== "google_play_billing" ||
      config.appId !== appId ||
      config.packageName !== packageName ||
      config.isPublished !== true
    ) {
      fail(
        "failed-precondition",
        "Google Play billing has no verified, published configuration for this app."
      );
    }
    return config;
  }

  function googlePlaySubscriptionState(subscription) {
    const state = normalizeSubscriptionState(subscription && subscription.subscriptionState);
    if (!state) {
      fail("failed-precondition", "Google Play returned an unsupported subscription state.");
    }
    return state;
  }

  function googlePlayStatus(state, expiryTimestamp) {
    if (state === "PENDING") return "PENDING";
    if (state === "PENDING_PURCHASE_CANCELED") return "CANCELLED";
    if (state === "REVOKED") return "REVOKED";
    if (state === "EXPIRED" || expiryTimestamp <= Date.now()) return "EXPIRED";
    if (state === "ON_HOLD") return "ON_HOLD";
    if (state === "PAUSED") return "PAUSED";
    return "ACTIVE";
  }

  // Policy: all 264 Learning Academy apps use Prepaid subscriptions with auto-renewal disabled.
  function googlePlayAutoRenew(_state, _lineItem) {
    return false;
  }

  async function requireScope(context, requestedAppId, requireAdmin) {
    if (!context || !context.auth || !context.auth.uid) {
      fail("unauthenticated", "Authentication required.");
    }
    if (requireAdmin && context.auth.token.admin !== true) {
      fail("permission-denied", "A tenant administrator is required.");
    }

    const appId = cleanId(requestedAppId, "appId");
    const projectId =
      (app.options && app.options.projectId) ||
      process.env.GCLOUD_PROJECT ||
      process.env.GOOGLE_CLOUD_PROJECT ||
      (context.auth.token && context.auth.token.aud) ||
      "";
    const configSnapshot = await db.collection("tenant_auth_configs").doc(appId).get();
    const config = configSnapshot.exists ? configSnapshot.data() || {} : {};
    const tokenTenantId = context.auth.token &&
      context.auth.token.firebase &&
      typeof context.auth.token.firebase.tenant === "string"
      ? context.auth.token.firebase.tenant.trim()
      : "";
    const tokenAudience = typeof context.auth.token.aud === "string"
      ? context.auth.token.aud.trim()
      : "";
    let tenantId = tokenTenantId;

    if (tenantId) {
      if (
        config.internalAppTenantId !== appId ||
        config.firebaseProjectId !== projectId ||
        config.firebaseAuthTenantId !== tenantId ||
        config.isTenantAuthEnabled === false ||
        config.isIdentityPlatformEnabled === false
      ) {
        fail("permission-denied", "This app is not authorized for the signed-in Firebase tenant and project.");
      }
    } else {
      const isCentralIdentitySession =
        projectId === "android-apps-001" &&
        tokenAudience === "android-apps-001";
      const mappedTenantId = typeof config.firebaseAuthTenantId === "string"
        ? config.firebaseAuthTenantId.trim()
        : "";
      if (
        !isCentralIdentitySession ||
        config.internalAppTenantId !== appId ||
        config.firebaseProjectId !== "android-apps-001" ||
        !mappedTenantId ||
        config.isTenantAuthEnabled === false ||
        config.isIdentityPlatformEnabled === false
      ) {
        fail("permission-denied", "A verified tenant or central identity session is required.");
      }
      tenantId = mappedTenantId;
    }

    return { appId, tenantId, projectId, uid: context.auth.uid, config };
  }

  async function getPlan(appId, planId) {
    const snapshot = await db.collection("apps").doc(appId)
      .collection("subscription_plans").doc(planId).get();
    const plan = snapshot.exists ? snapshot.data() || {} : {};
    const amountPaise = Number.isSafeInteger(plan.amountPaise)
      ? plan.amountPaise
      : Number.isSafeInteger(plan.priceRupees)
        ? plan.priceRupees * 100
        : 0;
    const durationDays = Number.isInteger(plan.durationDays) ? plan.durationDays : 0;
    if (
      plan.isActive !== true ||
      amountPaise <= 0 ||
      !Number.isSafeInteger(amountPaise) ||
      durationDays <= 0 ||
      durationDays > MAX_DURATION_DAYS
    ) {
      fail("failed-precondition", "The selected subscription plan is unavailable.");
    }
    return {
      planId,
      planTitle: typeof plan.name === "string" && plan.name.trim()
        ? plan.name.trim()
        : planId,
      amountPaise,
      durationDays,
      currency: typeof plan.currency === "string" ? plan.currency : "INR"
    };
  }

  function transactionRef(appId, paymentId) {
    return db.collection("apps").doc(appId).collection("payment_transactions").doc(paymentId);
  }

  function subscriptionDocId(scope) {
    return `${scope.appId}__${scope.tenantId}__${scope.uid}`;
  }

  async function activateGooglePlayPurchase(
    scope,
    purchaseToken,
    packageName,
    productId,
    basePlanId,
    offerId,
    plan,
    subscription
  ) {
    const subscriptionState = googlePlaySubscriptionState(subscription);
    if (subscriptionState === "PENDING") {
      return {
        success: false,
        status: "PENDING",
        transactionId: "",
        planId: plan.planId,
        planTitle: plan.planTitle,
        productId,
        basePlanId,
        subscriptionState
      };
    }
    const lineItem = getLineItemForProduct(subscription, productId);
    if (!lineItem) {
      fail("failed-precondition", "Google Play returned a different product.");
    }
    const returnedBasePlanId = getBasePlanId(lineItem);
    if (!returnedBasePlanId || returnedBasePlanId !== basePlanId) {
      fail("failed-precondition", "Google Play returned a different base plan.");
    }
    if (getOfferId(lineItem) !== offerId) {
      fail("failed-precondition", "Google Play returned a different subscription offer.");
    }
    if (
      subscription.packageName &&
      subscription.packageName !== packageName
    ) {
      fail("failed-precondition", "Google Play returned a different package.");
    }

    const expiryTimestamp = parseExpiryTimestamp(lineItem.expiryTime);
    const allowsPastExpiry =
      subscriptionState === "EXPIRED" ||
      subscriptionState === "REVOKED" ||
      subscriptionState === "PENDING_PURCHASE_CANCELED";
    if (
      !expiryTimestamp ||
      (!allowsPastExpiry && expiryTimestamp <= Date.now())
    ) {
      fail("failed-precondition", "Google Play returned an invalid expiry time.");
    }

    const tokenHash = purchaseTokenHash(purchaseToken);
    const transactionId = `GP_${tokenHash}`;
    const transaction = transactionRef(scope.appId, tokenHash);
    const subscriptionRef = db.collection("subscriptions")
      .doc(subscriptionDocId(scope));
    const entitlement = db.collection("entitlements")
      .doc(subscriptionDocId(scope));
    const centralSubscription = db.collection("examApps").doc(scope.appId)
      .collection("users").doc(scope.uid)
      .collection("subscription").doc("current");
    const appUser = db.collection("apps").doc(scope.appId)
      .collection("users").doc(scope.uid);
    const scopedUser = db.collection("users")
      .doc(`${scope.appId}__${scope.uid}`);
    const now = Date.now();
    const state = googlePlayStatus(subscriptionState, expiryTimestamp);
    const autoRenew = googlePlayAutoRenew(subscriptionState, lineItem);
    const recordBase = {
      transactionId,
      providerPaymentId: purchaseToken,
      providerOrderId: "",
      firebaseProjectId: scope.projectId,
      firebaseAuthTenantId: scope.tenantId,
      appId: scope.appId,
      userId: scope.uid,
      uid: scope.uid,
      planId: plan.planId,
      planTitle: plan.planTitle,
      provider: "GOOGLE_PLAY",
      gateway: "GOOGLE_PLAY_BILLING",
      productId,
      basePlanId,
      offerId,
      packageName,
      subscriptionState,
      autoRenew,
      currency: plan.currency,
      amountRupees: plan.amountPaise / 100,
      isVerified: true,
      status: state,
      updatedAt: fieldValue.serverTimestamp()
    };

    const storedEntitlement = await db.runTransaction(async (tx) => {
      const [existing, currentSubscription] = await Promise.all([
        tx.get(transaction),
        tx.get(subscriptionRef)
      ]);
      if (existing.exists) {
        const existingRecord = existing.data() || {};
        if (
          existingRecord.userId !== scope.uid ||
          existingRecord.firebaseAuthTenantId !== scope.tenantId ||
          existingRecord.firebaseProjectId !== scope.projectId ||
          existingRecord.appId !== scope.appId ||
          existingRecord.provider !== "GOOGLE_PLAY" ||
          existingRecord.providerPaymentId !== purchaseToken ||
          existingRecord.productId !== productId ||
          existingRecord.basePlanId !== basePlanId ||
          (existingRecord.offerId || "") !== offerId
        ) {
          fail("permission-denied", "The Google Play purchase belongs to another account scope.");
        }
        const existingExpiry = Number(existingRecord.expiryTimestamp) || 0;
        const existingState = existingRecord.subscriptionState || "";
        if (
          existingExpiry >= expiryTimestamp &&
          existingState === subscriptionState
        ) {
          return existingRecord;
        }
      }

      const startDate =
        existing.exists
          ? Number(existing.data().startDate) || now
          : currentSubscription.exists
            ? Number(currentSubscription.get("startDate")) || now
            : now;
      const record = {
        ...recordBase,
        startDate,
        expiryTimestamp,
        createdAt: existing.exists
          ? existing.data().createdAt || fieldValue.serverTimestamp()
          : fieldValue.serverTimestamp()
      };
      tx.set(transaction, record, { merge: true });
      tx.set(subscriptionRef, record, { merge: true });
      tx.set(entitlement, record, { merge: true });
      const userSubscriptionPatch = {
        uid: scope.uid,
        firebaseUid: scope.uid,
        userId: scope.uid,
        appId: scope.appId,
        internalAppTenantId: scope.appId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        transactionId: record.transactionId,
        planId: record.planId,
        planTitle: state === "ACTIVE" ? plan.planTitle : "",
        provider: record.provider,
        gateway: record.gateway,
        amountRupees: Number(record.amountRupees) || 0,
        currency: record.currency || "INR",
        isVerified: true,
        isAdminGranted: false,
        isProSubscribed: state === "ACTIVE",
        isSubscriptionCancelled:
          state === "CANCELLED" ||
          state === "CANCELED" ||
          state === "REVOKED" ||
          subscriptionState === "CANCELED" ||
          subscriptionState === "PENDING_PURCHASE_CANCELED" ||
          subscriptionState === "REVOKED",
        subscriptionStatus: state,
        status: state,
        proPlanName: state === "ACTIVE" ? plan.planTitle : "",
        startDate,
        activatedAt: startDate,
        expiresAt: expiryTimestamp,
        expiryTimestamp,
        autoRenew: record.autoRenew === true,
        updatedAt: fieldValue.serverTimestamp()
      };
      tx.set(centralSubscription, userSubscriptionPatch, { merge: true });
      tx.set(appUser, {
        uid: scope.uid,
        userId: scope.uid,
        appId: scope.appId,
        internalAppTenantId: scope.appId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        isProSubscribed: state === "ACTIVE",
        isSubscriptionCancelled:
          state === "CANCELLED" ||
          state === "CANCELED" ||
          state === "REVOKED" ||
          subscriptionState === "CANCELED" ||
          subscriptionState === "PENDING_PURCHASE_CANCELED" ||
          subscriptionState === "REVOKED",
        subscriptionStatus: state,
        proPlanName: state === "ACTIVE" ? plan.planTitle : "",
        activatedAt: startDate,
        expiresAt: expiryTimestamp,
        updatedAt: fieldValue.serverTimestamp()
      }, { merge: true });
      tx.set(scopedUser, {
        uid: scope.uid,
        userId: scope.uid,
        appId: scope.appId,
        internalAppTenantId: scope.appId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        isProSubscribed: state === "ACTIVE",
        isSubscriptionCancelled:
          state === "CANCELLED" ||
          state === "CANCELED" ||
          state === "REVOKED" ||
          subscriptionState === "CANCELED" ||
          subscriptionState === "PENDING_PURCHASE_CANCELED" ||
          subscriptionState === "REVOKED",
        subscriptionStatus: state,
        proPlanName: state === "ACTIVE" ? plan.planTitle : "",
        activatedAt: startDate,
        expiresAt: expiryTimestamp,
        updatedAt: fieldValue.serverTimestamp()
      }, { merge: true });
      return record;
    });

    return {
      success: state === "ACTIVE",
      transactionId,
      planId: plan.planId,
      planTitle: plan.planTitle,
      amountRupees: plan.amountPaise / 100,
      currency: plan.currency,
      expiryTimestamp,
      startDate: storedEntitlement.startDate || now,
      productId,
      basePlanId,
      offerId,
      status: storedEntitlement.status,
      subscriptionState,
      autoRenew,
      firebaseProjectId: scope.projectId,
      firebaseAuthTenantId: scope.tenantId,
      appId: scope.appId,
      userId: scope.uid
    };
  }

  const saveGooglePlayBillingDraft = onCall(async (request) => {
    const data = request.data || {};
    const scope = await requireGooglePlayBillingAdmin(request, data.appId);
    if (
      typeof data.packageName === "string" &&
      data.packageName.trim() !== scope.packageName
    ) {
      fail("permission-denied", "The package name does not match the registered app.");
    }
    const configRef = db.collection("global_admin_configs")
      .doc(`google_play_billing__${scope.appId}`);
    const planRefs = GOOGLE_PLAY_PLAN_IDS.map((planId) =>
      db.collection("apps").doc(scope.appId).collection("subscription_plans").doc(planId)
    );
    const audit = createGooglePlayBillingAudit(
      scope,
      "GOOGLE_PLAY_BILLING_DRAFT_SAVED",
      0,
      GOOGLE_PLAY_PLAN_IDS.length
    );
    const saved = await db.runTransaction(async (tx) => {
      const [current, ...planSnapshots] = await Promise.all([
        tx.get(configRef),
        ...planRefs.map((ref) => tx.get(ref))
      ]);
      const currentConfig = current.exists ? current.data() || {} : {};
      if (
        current.exists &&
        (currentConfig.appId !== scope.appId ||
          currentConfig.packageName !== scope.packageName)
      ) {
        fail("failed-precondition", "Stored billing configuration has a different app identity.");
      }
      const plans = normalizeGooglePlayPlanInputs(
        data.plans,
        currentConfig.draftPlans || currentConfig.publishedPlans || {}
      );
      const updatedAtMillis = Date.now();
      GOOGLE_PLAY_PLAN_IDS.forEach((planId) => {
        const index = GOOGLE_PLAY_PLAN_IDS.indexOf(planId);
        const previousSources = [
          currentConfig.draftPlans?.[planId],
          currentConfig.publishedPlans?.[planId],
          planSnapshots[index]?.data()
        ].filter((value) => value && typeof value === "object");
        for (const identifier of ["productId", "basePlanId"]) {
          if (previousSources.some((previous) => previous[identifier]) && !plans[planId][identifier]) {
            fail(
              "failed-precondition",
              `Existing ${identifier === "productId" ? "Product ID" : "Base Plan ID"} for '${planId}' cannot be cleared.`
            );
          }
        }
        plans[planId].updatedAtMillis = updatedAtMillis;
      });
      const version = (Number(currentConfig.draftVersion) || 0) + 1;
      audit.record.version = version;
      audit.record.plans = GOOGLE_PLAY_PLAN_IDS.map((planId, index) => {
        const previous = currentConfig.draftPlans?.[planId] ||
          currentConfig.publishedPlans?.[planId] ||
          planSnapshots[index]?.data() ||
          null;
        const updated = plans[planId];
        return {
          planId,
          previousValues: previous && {
            productId: previous.productId || "",
            basePlanId: previous.basePlanId || "",
            offerId: previous.offerId || "",
            priceInr: Number(previous.priceInr) || 0,
            durationDays: Number(previous.durationDays) || 0,
            description: previous.description || "",
            promotionalLabel: previous.promotionalLabel || "",
            displayOrder: Number(previous.displayOrder) || 0,
            enabled: previous.enabled !== false
          },
          updatedValues: updated,
          verificationStatus: "PENDING_VERIFICATION"
        };
      });
      tx.set(configRef, {
        configType: "google_play_billing",
        appId: scope.appId,
        packageName: scope.packageName,
        draftPlans: plans,
        draftVersion: version,
        draftUpdatedAt: fieldValue.serverTimestamp(),
        draftUpdatedByUid: scope.uid,
        draftUpdatedByEmail: scope.email
      }, { merge: true });
      tx.create(audit.auditRef, audit.record);
      return { version, isPublished: currentConfig.isPublished === true };
    });
    return {
      success: true,
      appId: scope.appId,
      packageName: scope.packageName,
      draftVersion: saved.version,
      isPublished: saved.isPublished
    };
  });

  const publishGooglePlayBillingConfig = onCall(
    { secrets: [googlePlayServiceAccountJson] },
    async (request) => {
      const data = request.data || {};
      const scope = await requireGooglePlayBillingAdmin(request, data.appId);
      if (
        typeof data.packageName === "string" &&
        data.packageName.trim() !== scope.packageName
      ) {
        fail("permission-denied", "The package name does not match the registered app.");
      }
      const draftPlans = normalizeGooglePlayPlanInputs(data.plans);
      const updatedAtMillis = Date.now();
      GOOGLE_PLAY_PLAN_IDS.forEach((planId) => {
        draftPlans[planId].updatedAtMillis = updatedAtMillis;
      });
      const verifiedPlans = await verifyGooglePlayPlanMappings(
        scope.packageName,
        draftPlans
      );
      const configRef = db.collection("global_admin_configs")
        .doc(`google_play_billing__${scope.appId}`);
      const planRefs = GOOGLE_PLAY_PLAN_IDS.map((planId) =>
        db.collection("apps").doc(scope.appId).collection("subscription_plans").doc(planId)
      );
      const audit = createGooglePlayBillingAudit(
        scope,
        "GOOGLE_PLAY_BILLING_PUBLISHED",
        0,
        GOOGLE_PLAY_PLAN_IDS.length
      );
      const publishedVersion = await db.runTransaction(async (tx) => {
        const [current, ...planSnapshots] = await Promise.all([
          tx.get(configRef),
          ...planRefs.map((ref) => tx.get(ref))
        ]);
        const currentConfig = current.exists ? current.data() || {} : {};
        if (
          current.exists &&
          (currentConfig.appId !== scope.appId ||
            currentConfig.packageName !== scope.packageName)
        ) {
          fail("failed-precondition", "Stored billing configuration has a different app identity.");
        }
        GOOGLE_PLAY_PLAN_IDS.forEach((planId, index) => {
          const previousSources = [
            currentConfig.draftPlans?.[planId],
            currentConfig.publishedPlans?.[planId],
            planSnapshots[index]?.data()
          ].filter((value) => value && typeof value === "object");
          for (const identifier of ["productId", "basePlanId"]) {
            if (previousSources.some((previous) => previous[identifier]) && !draftPlans[planId][identifier]) {
              fail(
                "failed-precondition",
                `Existing ${identifier === "productId" ? "Product ID" : "Base Plan ID"} for '${planId}' cannot be cleared.`
              );
            }
          }
        });
        const version = (Number(currentConfig.publishedVersion) || 0) + 1;
        audit.record.version = version;
        audit.record.plans = GOOGLE_PLAY_PLAN_IDS.map((planId, index) => ({
          planId,
          previousValues: currentConfig.publishedPlans?.[planId] ||
            planSnapshots[index]?.data() ||
            null,
          updatedValues: verifiedPlans[planId],
          verificationStatus: verifiedPlans[planId].enabled
            ? "VERIFIED_AGAINST_PLAY_CONSOLE"
            : "DISABLED"
        }));
        const planNames = {
          "1_month": "1 Month",
          "3_months": "3 Months",
          "6_months": "6 Months",
          "12_months": "12 Months"
        };
        GOOGLE_PLAY_PLAN_IDS.forEach((planId, index) => {
          const plan = verifiedPlans[planId];
          const previousDoc = planSnapshots[index]?.data() || {};
          const isSoftDeleted = previousDoc.isSoftDeleted === true;
          const isActive = plan.enabled && !isSoftDeleted;
          tx.set(planRefs[index], {
            id: planId,
            planId,
            appId: scope.appId,
            name: planNames[planId],
            subtitle: plan.description,
            description: plan.description,
            promotionalLabel: plan.promotionalLabel,
            priceRupees: plan.priceInr,
            amountPaise: plan.priceInr * 100,
            originalPriceRupees: Math.max(
              Number(previousDoc.originalPriceRupees) || 0,
              plan.priceInr
            ),
            effectiveMonthly: `₹${Math.round(plan.priceInr / (plan.durationDays / 30))} / month`,
            discountText: plan.promotionalLabel,
            iconEmoji: previousDoc.iconEmoji || "🎯",
            features: Array.isArray(previousDoc.features) ? previousDoc.features : [],
            durationDays: plan.durationDays,
            currency: "INR",
            currencySymbol: "₹",
            productId: plan.productId,
            basePlanId: plan.basePlanId,
            offerId: plan.offerId,
            displayOrder: plan.displayOrder,
            updatedAtMillis,
            status: isActive ? "ACTIVE" : "INACTIVE",
            isActive,
            isSoftDeleted,
            targetAppIds: [scope.appId],
            version: (Number(previousDoc.version) || 0) + 1,
            updatedAt: fieldValue.serverTimestamp(),
            updatedAtMs: updatedAtMillis
          }, { merge: true });
        });
        tx.set(configRef, {
          configType: "google_play_billing",
          appId: scope.appId,
          packageName: scope.packageName,
          draftPlans,
          publishedPlans: verifiedPlans,
          isPublished: true,
          publishedVersion: version,
          publishedAt: fieldValue.serverTimestamp(),
          publishedByUid: scope.uid,
          publishedByEmail: scope.email,
          verificationSource: "androidpublisher_api",
          verificationCompletedAt: fieldValue.serverTimestamp()
        }, { merge: true });
        tx.create(audit.auditRef, audit.record);
        return version;
      });
      return {
        success: true,
        appId: scope.appId,
        packageName: scope.packageName,
        publishedVersion,
        isPublished: true,
        plans: verifiedPlans
      };
    }
  );

  const unpublishGooglePlayBillingConfig = onCall(async (request) => {
    const data = request.data || {};
    const scope = await requireGooglePlayBillingAdmin(request, data.appId);
    const configRef = db.collection("global_admin_configs")
      .doc(`google_play_billing__${scope.appId}`);
    const audit = createGooglePlayBillingAudit(
      scope,
      "GOOGLE_PLAY_BILLING_UNPUBLISHED",
      0,
      0
    );
    await db.runTransaction(async (tx) => {
      const current = await tx.get(configRef);
      const currentConfig = current.exists ? current.data() || {} : {};
      if (
        !current.exists ||
        currentConfig.appId !== scope.appId ||
        currentConfig.packageName !== scope.packageName ||
        currentConfig.isPublished !== true
      ) {
        fail("failed-precondition", "This app has no published Google Play billing configuration.");
      }
      audit.record.version = Number(currentConfig.publishedVersion) || 0;
      audit.record.plans = GOOGLE_PLAY_PLAN_IDS.map((planId) => ({
        planId,
        previousValues: currentConfig.publishedPlans?.[planId] || null,
        updatedValues: currentConfig.publishedPlans?.[planId] || null,
        verificationStatus: "UNPUBLISHED"
      }));
      tx.set(configRef, {
        isPublished: false,
        unpublishedAt: fieldValue.serverTimestamp(),
        unpublishedByUid: scope.uid,
        unpublishedByEmail: scope.email
      }, { merge: true });
      tx.create(audit.auditRef, audit.record);
    });
    return { success: true, appId: scope.appId, isPublished: false };
  });

  const verifyGooglePlayPurchase = onCall(
    {
      secrets: [googlePlayServiceAccountJson]
    },
    async (request) => {
      const data = request.data || {};
      const scope = await requireScope({ auth: request.auth }, data.appId, false);
      const packageName = cleanPackageName(data.packageName);
      const productId = cleanId(data.productId, "productId");
      const basePlanId = cleanId(data.basePlanId, "basePlanId");
      const purchaseToken = cleanPurchaseToken(data.purchaseToken);
      if (
        typeof scope.config.packageName !== "string" ||
        scope.config.packageName.trim() !== packageName
      ) {
        fail("permission-denied", "The Android package does not match this app.");
      }

      const billingConfig = await getPublishedGooglePlayBillingConfig(
        scope.appId,
        packageName
      );
      const { planId, plan: billingPlan } = resolveGooglePlayPlan(
        billingConfig,
        productId
      );
      if (billingPlan.basePlanId !== basePlanId) {
        fail("failed-precondition", "The requested Base Plan ID is not published for this app.");
      }
      const plan = await getPlan(scope.appId, planId);
      let subscription;
      try {
        subscription = await getGooglePlayApiClient()
          .getSubscription(packageName, purchaseToken);
      } catch (error) {
        if (
          error &&
          (error.code === 404 || error.status === 404 ||
            error.response?.status === 404)
        ) {
          fail("failed-precondition", "The Google Play purchase token is invalid.");
        }
        console.error("Google Play purchase lookup failed.");
        fail("unavailable", "Google Play verification is temporarily unavailable.");
      }

      const result = await activateGooglePlayPurchase(
        scope,
        purchaseToken,
        packageName,
        productId,
        basePlanId,
        billingPlan.offerId || "",
        plan,
        subscription
      );
      if (!result.success) return result;

      if (subscription.acknowledgementState !== "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED") {
        try {
          await getGooglePlayApiClient()
            .acknowledgeSubscription(packageName, productId, purchaseToken);
        } catch {
          console.error("Google Play purchase acknowledgement failed.");
          fail("unavailable", "Google Play purchase acknowledgement failed.");
        }
      }
      return result;
    }
  );

  const manageTenantSubscription = onCall(async (request) => {
    const data = request.data || {};
    const context = { auth: request.auth };
    if (!context.auth || !context.auth.uid) {
      fail("unauthenticated", "Authentication required.");
    }
    let scope;
    if (isAuthorizedSuperAdminToken(context.auth.token)) {
      const appId = cleanId(data && data.appId, "appId");
      const configSnapshot = await db.collection("tenant_auth_configs").doc(appId).get();
      if (!configSnapshot.exists) {
        fail("not-found", "Target app is not registered in tenant_auth_configs.");
      }
      const config = configSnapshot.data() || {};
      const mappedProjectId = cleanId(config.firebaseProjectId, "firebaseProjectId");
      const mappedTenantId = cleanId(config.firebaseAuthTenantId, "firebaseAuthTenantId");
      scope = {
        appId,
        tenantId: mappedTenantId,
        projectId: mappedProjectId,
        uid: context.auth.uid,
        config
      };
    } else {
      scope = await requireScope(context, data && data.appId, true);
    }
    const targetUid = cleanId(data && data.targetUid, "targetUid");
    const action = typeof data.action === "string" ? data.action.trim().toUpperCase() : "";
    if (!["GRANT", "EXTEND", "REVOKE"].includes(action)) {
      fail("invalid-argument", "Unsupported subscription action.");
    }
    const durationDays = Number(data.durationDays);
    if (
      action !== "REVOKE" &&
      (!Number.isInteger(durationDays) || durationDays < 1 || durationDays > MAX_DURATION_DAYS)
    ) {
      fail("invalid-argument", "durationDays is outside the allowed range.");
    }
    const planTitle = typeof data.planTitle === "string" ? data.planTitle.trim() : "";
    if (action !== "REVOKE" && !planTitle) {
      fail("invalid-argument", "planTitle is required.");
    }
    const tenantAuth = auth.tenantManager().authForTenant(scope.tenantId);
    try {
      await tenantAuth.getUser(targetUid);
    } catch (error) {
      // Users signed in through Central Identity (android-apps-001, tenantId = null)
      // live in the root Auth pool rather than a tenant sub-pool.
      if (
        scope.projectId === "android-apps-001" &&
        typeof auth.getUser === "function"
      ) {
        try {
          await auth.getUser(targetUid);
        } catch (centralError) {
          fail("not-found", "The target Firebase UID does not exist in this tenant or central identity project.");
        }
      } else {
        fail("not-found", "The target Firebase UID does not exist in this tenant.");
      }
    }

    const scopedDocId = subscriptionDocId({ ...scope, uid: targetUid });
    const subscription = db.collection("subscriptions").doc(scopedDocId);
    const canonicalEntitlement = db.collection("entitlements").doc(scopedDocId);
    const centralSubscription = db.collection("examApps").doc(scope.appId)
      .collection("users").doc(targetUid)
      .collection("subscription").doc("current");

    const entitlements = db.collection("entitlements")
      .where("firebaseProjectId", "==", scope.projectId)
      .where("firebaseAuthTenantId", "==", scope.tenantId)
      .where("appId", "==", scope.appId)
      .where("userId", "==", targetUid);
    const activeSnapshot = await entitlements.where("status", "==", "ACTIVE").get();
    const existingCentralSnap = typeof centralSubscription.get === "function"
      ? await centralSubscription.get().catch(() => null)
      : null;
    const existingCentralData = existingCentralSnap && existingCentralSnap.exists
      ? existingCentralSnap.data() || {}
      : {};
    const now = Date.now();
    const activeDocLatestExpiry = activeSnapshot.docs.reduce((latest, doc) => {
      const value = Number(doc.get("expiryTimestamp")) || 0;
      return value > latest ? value : latest;
    }, 0);
    const existingCentralExpiry =
      existingCentralData.isProSubscribed === true &&
      existingCentralData.isSubscriptionCancelled !== true &&
      Number(existingCentralData.expiresAt || existingCentralData.expiryTimestamp) > now
        ? Number(existingCentralData.expiresAt || existingCentralData.expiryTimestamp)
        : 0;
    const latestExpiry = Math.max(activeDocLatestExpiry, existingCentralExpiry);
    const existingStartDate = activeSnapshot.docs.reduce((earliest, doc) => {
      const value = Number(doc.get("startDate")) || 0;
      if (value <= 0) return earliest;
      return earliest === 0 || value < earliest ? value : earliest;
    }, Number(existingCentralData.startDate || existingCentralData.activatedAt) || 0);
    const startDate = action === "EXTEND" && existingStartDate > 0 ? existingStartDate : now;
    const expiryTimestamp = action === "EXTEND"
      ? Math.max(now, latestExpiry) + durationDays * 24 * 60 * 60 * 1000
      : action === "GRANT"
        ? now + durationDays * 24 * 60 * 60 * 1000
        : 0;
    const rawAmountRupees = Number(data.expectedPriceRupees);
    const amountRupees = action === "REVOKE"
      ? 0
      : Number.isSafeInteger(rawAmountRupees) && rawAmountRupees > 0
        ? rawAmountRupees
        : Number(existingCentralData.amountRupees) || 0;
    const resolvedPlanId = typeof data.planId === "string" && data.planId.trim()
      ? data.planId.trim().slice(0, 64)
      : "admin_custom";
    const resolvedPlanTitle = action === "REVOKE" ? "" : planTitle;
    let verifiedPlanAmountRupees = 0;
    if (action !== "REVOKE" && resolvedPlanId !== "admin_custom") {
      const planSnap = await db.collection("apps").doc(scope.appId)
        .collection("subscription_plans").doc(resolvedPlanId).get().catch(() => null);
      if (planSnap && planSnap.exists) {
        const planData = planSnap.data() || {};
        const authoritativeDays = Number(planData.durationDays);
        if (Number.isInteger(authoritativeDays) && authoritativeDays > 0 && authoritativeDays !== durationDays) {
          fail("failed-precondition", `durationDays (${durationDays}) does not match authoritative plan (${authoritativeDays}).`);
        }
        const planPaise = Number.isSafeInteger(planData.amountPaise) ? planData.amountPaise : 0;
        const planRupees = Number.isSafeInteger(planData.priceRupees)
          ? planData.priceRupees
          : planPaise > 0
            ? Math.round(planPaise / 100)
            : 0;
        if (planRupees > 0) verifiedPlanAmountRupees = planRupees;
      }
    }
    const finalAmountRupees = action === "REVOKE"
      ? 0
      : verifiedPlanAmountRupees > 0
        ? verifiedPlanAmountRupees
        : amountRupees;
    const preserveGooglePlayProvider =
      action === "REVOKE" &&
      String(existingCentralData.provider || "").toUpperCase() === "GOOGLE_PLAY";
    const resolvedProvider = preserveGooglePlayProvider ? "GOOGLE_PLAY" : "ADMIN_GRANTED";
    const resolvedGateway = preserveGooglePlayProvider ? "GOOGLE_PLAY_BILLING" : "ADMIN_GRANTED";
    const grantId = `ADMIN_${crypto.randomUUID()}`;
    const grantRef = db.collection("entitlements").doc(grantId);
    const record = {
      transactionId: grantId,
      firebaseProjectId: scope.projectId,
      firebaseAuthTenantId: scope.tenantId,
      appId: scope.appId,
      userId: targetUid,
      uid: targetUid,
      planId: resolvedPlanId,
      planTitle: resolvedPlanTitle,
      provider: resolvedProvider,
      gateway: resolvedGateway,
      amountRupees: finalAmountRupees,
      currency: "INR",
      startDate: action === "REVOKE" ? 0 : startDate,
      activatedAt: action === "REVOKE" ? 0 : startDate,
      isAdminGranted: !preserveGooglePlayProvider,
      isVerified: true,
      status: action === "REVOKE" ? "REVOKED" : "ACTIVE",
      expiryTimestamp,
      expiresAt: expiryTimestamp,
      grantedByUid: scope.uid,
      reason: typeof data.reason === "string" ? data.reason.trim().slice(0, 500) : "",
      updatedAt: fieldValue.serverTimestamp(),
      createdAt: fieldValue.serverTimestamp()
    };
    const appUser = db.collection("apps").doc(scope.appId).collection("users").doc(targetUid);
    const scopedUser = db.collection("users").doc(`${scope.appId}__${targetUid}`);
    const auditRef = db.collection("apps").doc(scope.appId)
      .collection("content_audit_logs").doc(`subscription-${grantId}`);

    await db.runTransaction(async (tx) => {
      for (const activeDoc of activeSnapshot.docs) {
        tx.update(activeDoc.ref, {
          status: "REVOKED",
          expiryTimestamp: 0,
          expiresAt: 0,
          updatedAt: fieldValue.serverTimestamp()
        });
      }
      tx.create(grantRef, record);
      // Mirror onto canonical scoped doc ID so Firestore Rules hasActiveEntitlement() succeeds.
      tx.set(canonicalEntitlement, record, { merge: true });
      const patch = {
        uid: targetUid,
        firebaseUid: targetUid,
        userId: targetUid,
        appId: scope.appId,
        internalAppTenantId: scope.appId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        isProSubscribed: action !== "REVOKE",
        isSubscriptionCancelled: action === "REVOKE",
        subscriptionStatus: action === "REVOKE" ? "REVOKED" : "ACTIVE",
        status: action === "REVOKE" ? "REVOKED" : "ACTIVE",
        proPlanName: resolvedPlanTitle,
        planTitle: resolvedPlanTitle,
        planId: resolvedPlanId,
        activatedAt: action === "REVOKE" ? 0 : startDate,
        startDate: action === "REVOKE" ? 0 : startDate,
        expiresAt: expiryTimestamp,
        expiryTimestamp,
        updatedAt: fieldValue.serverTimestamp()
      };
      const centralPatch = {
        ...patch,
        transactionId: grantId,
        provider: resolvedProvider,
        gateway: resolvedGateway,
        amountRupees: finalAmountRupees,
        currency: "INR",
        isVerified: true,
        isAdminGranted: !preserveGooglePlayProvider,
        autoRenew: false,
        grantedByUid: scope.uid,
        reason: record.reason
      };
      tx.set(subscription, record, { merge: true });
      // Mirror onto canonical Central Identity path so firestore.rules hasCentralActiveEntitlement()
      // and Android Central Identity clients see the exact same authoritative entitlement immediately.
      tx.set(centralSubscription, centralPatch, { merge: true });
      tx.set(appUser, patch, { merge: true });
      tx.set(scopedUser, patch, { merge: true });
      tx.create(auditRef, {
        appId: scope.appId,
        action: `SUBSCRIPTION_${action}`,
        targetUid,
        planId: record.planId,
        planTitle: record.planTitle,
        amountRupees,
        startDate: record.startDate,
        expiryTimestamp,
        adminUid: scope.uid,
        reason: record.reason,
        timestamp: fieldValue.serverTimestamp(),
        timestampMs: now
      });
    });
    return {
      success: true,
      action,
      targetUid,
      transactionId: grantId,
      planId: record.planId,
      planTitle: record.planTitle,
      amountRupees: finalAmountRupees,
      currency: "INR",
      startDate: record.startDate,
      expiryTimestamp,
      status: record.status,
      provider: resolvedProvider,
      isAdminGranted: !preserveGooglePlayProvider
    };
  });

  const getCurrentTenantEntitlement = onCall(async (request) => {
    const data = request.data || {};
    const context = { auth: request.auth };
    const scope = await requireScope(context, data && data.appId, false);
    const snapshot = await db.collection("subscriptions").doc(subscriptionDocId(scope)).get();
    let entitlement = snapshot.exists ? snapshot.data() || {} : {};
    const nowMs = Date.now();
    const matchesEntitlement = (ent) =>
      ent.firebaseProjectId === scope.projectId &&
      ent.firebaseAuthTenantId === scope.tenantId &&
      ent.appId === scope.appId &&
      (ent.userId === scope.uid || ent.uid === scope.uid) &&
      String(ent.status || ent.subscriptionStatus || "").toUpperCase() === "ACTIVE" &&
      ent.isVerified === true &&
      ent.isSubscriptionCancelled !== true &&
      Number(ent.expiryTimestamp || ent.expiresAt) > nowMs;

    if (!matchesEntitlement(entitlement)) {
      const centralRef = db.collection("examApps").doc(scope.appId)
        .collection("users").doc(scope.uid)
        .collection("subscription").doc("current");
      const centralSnap = typeof centralRef.get === "function" ? await centralRef.get() : null;
      const centralData = centralSnap && centralSnap.exists ? centralSnap.data() || {} : {};
      if (matchesEntitlement(centralData) && centralData.isProSubscribed === true) {
        entitlement = centralData;
      } else {
        return { isActive: false };
      }
    }
    return {
      isActive: true,
      entitlement: {
        transactionId: entitlement.transactionId || "",
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        appId: scope.appId,
        userId: scope.uid,
        providerPaymentId: entitlement.providerPaymentId || "",
        providerOrderId: entitlement.providerOrderId || "",
        planId: entitlement.planId || "",
        planTitle: entitlement.planTitle || entitlement.proPlanName || "",
        provider: entitlement.provider || "",
        amountRupees: Number(entitlement.amountRupees) || 0,
        currency: entitlement.currency || "INR",
        startDate: Number(entitlement.startDate || entitlement.activatedAt) || 0,
        expiryTimestamp: Number(entitlement.expiryTimestamp || entitlement.expiresAt) || 0,
        status: String(entitlement.status || entitlement.subscriptionStatus || "ACTIVE").toUpperCase(),
        isVerified: true,
        isAdminGranted: entitlement.isAdminGranted === true
      }
    };
  });

  const setTenantAdminRole = onCall(async (request) => {
    const data = request.data || {};
    const context = { auth: request.auth };
    const scope = await requireScope(context, data.appId, true);
    if (
      !isAuthorizedSuperAdminToken(context.auth.token, {
        expectedUid: String(authorizedAdminUid || "").trim(),
        expectedTenantId: String(authorizedAdminTenantId || "").trim()
      })
    ) {
      fail("permission-denied", "A verified tenant super administrator is required to manage admin roles.");
    }
    const targetUid = cleanId(data.targetUid, "targetUid");
    if (typeof data.isAdmin !== "boolean") {
      fail("invalid-argument", "isAdmin must be a boolean.");
    }
    const tenantAuth = auth.tenantManager().authForTenant(scope.tenantId);
    let target;
    try {
      target = await tenantAuth.getUser(targetUid);
    } catch (error) {
      fail("not-found", "The target Firebase UID does not exist in this tenant.");
    }
    const claims = { ...(target.customClaims || {}) };
    if (data.isAdmin) {
      claims.admin = true;
      // Ordinary Tenant Admins must never receive superAdmin or wildcard scopes via this endpoint.
      if (claims.superAdmin !== true) {
        delete claims.superAdmin;
        const existingApps = Array.isArray(claims.allowedApps)
          ? claims.allowedApps.filter((item) => typeof item === "string" && item.trim() && item.trim() !== "*")
          : [];
        const existingTenants = Array.isArray(claims.allowedTenants)
          ? claims.allowedTenants.filter((item) => typeof item === "string" && item.trim() && item.trim() !== "*")
          : [];
        claims.allowedApps = Array.from(new Set([...existingApps, scope.appId]));
        claims.allowedTenants = Array.from(new Set([...existingTenants, scope.tenantId]));
      }
    } else {
      delete claims.admin;
      if (claims.superAdmin !== true) {
        delete claims.allowedApps;
        delete claims.allowedTenants;
      }
    }
    await tenantAuth.setCustomUserClaims(targetUid, claims);
    return {
      success: true,
      targetUid,
      isAdmin: data.isAdmin,
      isSuperAdmin: claims.superAdmin === true
    };
  });

  const googlePlayRtdn = onRequest(
    {
      secrets: [googlePlayServiceAccountJson]
    },
    async (req, res) => {
      if (req.method !== "POST") return res.status(405).send("Method Not Allowed");
      const authorization = req.get("authorization") || "";
      const match = authorization.match(/^Bearer\s+(.+)$/i);
      if (!match) return res.status(401).send("Invalid authorization");
      try {
        await getGooglePlayRtdnVerifier()(match[1]);
      } catch {
        return res.status(401).send("Invalid authorization");
      }

      let message;
      try {
        message = parsePubSubMessage(req.body && req.body.message && req.body.message.data);
      } catch {
        return res.status(400).send("Invalid Pub/Sub message");
      }
      const notification = message.subscriptionNotification;
      if (!notification) {
        return res.status(200).json({ status: "ignored" });
      }
      const packageName = cleanPackageName(message.packageName);
      const purchaseToken = cleanPurchaseToken(notification.purchaseToken);

      try {
        const configSnapshots = await db.collectionGroup("tenant_auth_configs")
          .where("packageName", "==", packageName)
          .limit(2)
          .get();
        if (configSnapshots.size !== 1) {
          return res.status(200).json({ status: "unmatched_package" });
        }
        const config = configSnapshots.docs[0].data() || {};
        const appId = cleanId(config.internalAppTenantId, "appId");
        const projectId =
          (app.options && app.options.projectId) ||
          process.env.GCLOUD_PROJECT ||
          process.env.GOOGLE_CLOUD_PROJECT ||
          "";
        const tenantId = cleanId(config.firebaseAuthTenantId, "firebaseAuthTenantId");
        const mappedProjectId = cleanId(config.firebaseProjectId, "firebaseProjectId");
        const isKnownShardProject = /^android-apps-00[1-9]$/.test(mappedProjectId);
        const allowCrossShardRtdn =
          projectId === "android-apps-001" && isKnownShardProject;
        if (
          (mappedProjectId !== projectId && !allowCrossShardRtdn) ||
          config.isTenantAuthEnabled === false ||
          config.isIdentityPlatformEnabled === false
        ) {
          return res.status(200).json({ status: "unmatched_package" });
        }

        const purchaseSnapshots = await db.collectionGroup("payment_transactions")
          .where("providerPaymentId", "==", purchaseToken)
          .limit(2)
          .get();
        if (purchaseSnapshots.size !== 1) {
          return res.status(200).json({ status: "unmatched_purchase" });
        }
        const existing = purchaseSnapshots.docs[0].data() || {};
        if (
          existing.appId !== appId ||
          existing.firebaseProjectId !== mappedProjectId ||
          existing.firebaseAuthTenantId !== tenantId ||
          existing.provider !== "GOOGLE_PLAY" ||
          existing.packageName !== packageName
        ) {
          return res.status(200).json({ status: "unmatched_purchase" });
        }

        const scope = {
          appId,
          projectId: mappedProjectId,
          tenantId,
          uid: cleanId(existing.userId, "userId")
        };
        const plan = await getPlan(appId, existing.planId);
        const subscription = await getGooglePlayApiClient()
          .getSubscription(packageName, purchaseToken);
        const result = await activateGooglePlayPurchase(
          scope,
          purchaseToken,
          packageName,
          existing.productId,
          existing.basePlanId,
          existing.offerId || "",
          plan,
          subscription
        );
        if (result.success && subscription.acknowledgementState !== "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED") {
          await getGooglePlayApiClient()
            .acknowledgeSubscription(packageName, existing.productId, purchaseToken);
        }
        return res.status(200).json({ status: "ok" });
      } catch (error) {
        console.error("Google Play RTDN processing failed.");
        return res.status(500).send("RTDN processing failed");
      }
    }
  );

  return {
    saveGooglePlayBillingDraft,
    publishGooglePlayBillingConfig,
    unpublishGooglePlayBillingConfig,
    verifyGooglePlayPurchase,
    manageTenantSubscription,
    getCurrentTenantEntitlement,
    setTenantAdminRole,
    googlePlayRtdn
  };
}

module.exports = {
  resolvePaymentOrderScope,
  createTenantPaymentFunctions
};
