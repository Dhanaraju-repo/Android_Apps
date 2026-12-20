"use strict";

const crypto = require("crypto");
const { resolveCentralScope, canonicalAppId, CENTRAL_IDENTITY_SENTINEL } = require("./centralIdentity");

const MAX_DURATION_DAYS = 3650;

function createTenantPaymentFunctions({
  admin,
  db,
  onCall,
  onRequest,
  HttpsError,
  razorpayKeyId,
  razorpayKeySecret,
  razorpayWebhookSecret,
  razorpayClientFactory = (keyId, keySecret) => {
    const Razorpay = require("razorpay");
    return new Razorpay({ key_id: keyId, key_secret: keySecret });
  }
}) {
  const fieldValue = admin.firestore.FieldValue;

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

  function getTenantId(context) {
    const tenantId = context && context.auth && context.auth.token &&
      context.auth.token.firebase && context.auth.token.firebase.tenant;
    if (typeof tenantId !== "string" || !tenantId.trim()) {
      fail("permission-denied", "A tenant-scoped Firebase session is required.");
    }
    return tenantId.trim();
  }

  async function requireScope(context, requestedAppId, requireAdmin) {
    if (!context || !context.auth || !context.auth.uid) {
      fail("unauthenticated", "Authentication required.");
    }
    const token = context.auth.token || {};
    const isCentralSuperAdmin =
      requireAdmin === true && token.admin === true && token.superAdmin === true;

    if (requireAdmin && token.admin !== true) {
      fail("permission-denied", "A tenant administrator is required.");
    }

    const appId = cleanId(requestedAppId, "appId");
    const projectId =
      (admin.app().options && admin.app().options.projectId) ||
      process.env.GCLOUD_PROJECT ||
      process.env.GOOGLE_CLOUD_PROJECT ||
      (token && token.aud) ||
      "";
    const centralScope = resolveCentralScope(context, appId, projectId);
    if (centralScope.ok) {
      if (requireAdmin && token.admin !== true) {
        fail("permission-denied", "A tenant administrator is required.");
      }
      return centralScope;
    }
    if (centralScope.code !== "not-central") {
      fail(centralScope.code === "unauthenticated" ? "unauthenticated" : "permission-denied", centralScope.message);
    }
    const configSnapshot = await db.collection("tenant_auth_configs").doc(appId).get();
    const config = configSnapshot.exists ? configSnapshot.data() || {} : {};
    const targetTenantId =
      typeof config.firebaseAuthTenantId === "string"
        ? config.firebaseAuthTenantId.trim()
        : "";

    if (
      config.internalAppTenantId !== appId ||
      config.firebaseProjectId !== projectId ||
      !targetTenantId ||
      config.isTenantAuthEnabled === false ||
      config.isIdentityPlatformEnabled === false
    ) {
      fail("permission-denied", "This app is not authorized for the signed-in Firebase tenant and project.");
    }

    if (isCentralSuperAdmin) {
      return { appId, tenantId: targetTenantId, projectId, uid: context.auth.uid };
    }

    const callerTenantId = getTenantId(context);
    if (targetTenantId !== callerTenantId) {
      fail("permission-denied", "This app is not authorized for the signed-in Firebase tenant and project.");
    }

    return { appId, tenantId: callerTenantId, projectId, uid: context.auth.uid };
  }

  function getRazorpay() {
    const keyId = razorpayKeyId.value();
    const keySecret = razorpayKeySecret.value();
    if (!keyId || !keySecret) {
      fail("failed-precondition", "Razorpay is not configured for this Firebase project.");
    }
    return {
      keyId,
      keySecret,
      client: razorpayClientFactory(keyId, keySecret)
    };
  }

  async function getPlan(appId, planId) {
    const snapshot = await db.collection("apps").doc(appId)
      .collection("subscription_plans").doc(planId).get();
    if (!snapshot.exists) {
      fail("failed-precondition", "The selected subscription plan is unavailable for this exam app.");
    }
    const plan = snapshot.data() || {};
    const targetAppIds = Array.isArray(plan.targetAppIds)
      ? plan.targetAppIds.filter((item) => typeof item === "string" && item.trim()).map((item) => item.trim())
      : [];
    if (targetAppIds.length > 0 && !targetAppIds.includes("ALL") && !targetAppIds.includes(appId)) {
      fail("permission-denied", "The selected subscription plan does not belong to this exam app.");
    }
    if (plan.appId && typeof plan.appId === "string" && plan.appId.trim() && plan.appId.trim() !== "ALL" && plan.appId.trim() !== appId) {
      fail("permission-denied", "The selected subscription plan is scoped to a different exam app.");
    }
    const rawStatus = typeof plan.status === "string" ? plan.status.trim().toUpperCase() : "";
    if (plan.isSoftDeleted === true || rawStatus === "INACTIVE" || rawStatus === "EXPIRED") {
      fail("failed-precondition", "The selected subscription plan is unavailable.");
    }
    const amountPaise = Number.isSafeInteger(plan.amountPaise)
      ? plan.amountPaise
      : Number.isSafeInteger(plan.priceRupees)
        ? plan.priceRupees * 100
        : Number.isSafeInteger(plan.price)
          ? plan.price * 100
          : 0;
    const durationDays = Number.isInteger(plan.durationDays) ? plan.durationDays : 0;
    if (
      plan.isActive !== true ||
      amountPaise <= 0 ||
      !Number.isSafeInteger(amountPaise) ||
      amountPaise % 100 !== 0 ||
      durationDays <= 0 ||
      durationDays > MAX_DURATION_DAYS ||
      (typeof plan.currency === "string" && !/^[A-Z]{3}$/.test(plan.currency))
    ) {
      fail("failed-precondition", "The selected subscription plan is unavailable.");
    }
    return {
      planId,
      planTitle: typeof plan.name === "string" && plan.name.trim()
        ? plan.name.trim()
        : planId,
      subtitle: typeof plan.subtitle === "string" ? plan.subtitle.trim() : "",
      amountPaise,
      amountRupees: amountPaise / 100,
      durationDays,
      currency: typeof plan.currency === "string" && plan.currency.trim() ? plan.currency.trim() : "INR",
      features: Array.isArray(plan.features)
        ? plan.features.filter((item) => typeof item === "string" && item.trim()).map((item) => item.trim())
        : []
    };
  }

  function orderRef(appId, orderId) {
    return db.collection("apps").doc(appId).collection("payment_orders").doc(orderId);
  }

  function transactionRef(appId, paymentId) {
    return db.collection("apps").doc(appId).collection("payment_transactions").doc(paymentId);
  }

  function webhookEventRef(eventIdHash) {
    return db.collection("razorpay_webhook_events").doc(eventIdHash);
  }

  async function claimWebhookEvent(eventRef, details) {
    return db.runTransaction(async (tx) => {
      const snapshot = await tx.get(eventRef);
      const existing = snapshot.exists ? snapshot.data() || {} : {};
      if (existing.status === "PROCESSED" || existing.status === "IGNORED") {
        return "DUPLICATE";
      }
      if (
        existing.status === "PROCESSING" &&
        Number(existing.processingLeaseExpiresAtMs) > Date.now()
      ) {
        return "BUSY";
      }
      tx.set(eventRef, {
        eventIdHash: details.eventIdHash,
        eventType: details.eventType || "",
        providerOrderId: details.orderId || "",
        providerPaymentId: details.paymentId || "",
        status: "PROCESSING",
        attempts: (Number(existing.attempts) || 0) + 1,
        receivedAt: existing.receivedAt || fieldValue.serverTimestamp(),
        processingStartedAt: fieldValue.serverTimestamp(),
        processingLeaseExpiresAtMs: Date.now() + 2 * 60 * 1000,
        updatedAt: fieldValue.serverTimestamp(),
        lastErrorCode: null,
        lastErrorAt: null
      }, { merge: true });
      return "CLAIMED";
    });
  }

  async function updateWebhookEvent(eventRef, status, errorCode = null) {
    await eventRef.set({
      status,
      processedAt: status === "PROCESSED" || status === "IGNORED"
        ? fieldValue.serverTimestamp()
        : null,
      lastErrorCode: errorCode,
      lastErrorAt: errorCode ? fieldValue.serverTimestamp() : null,
      processingLeaseExpiresAtMs: 0,
      updatedAt: fieldValue.serverTimestamp()
    }, { merge: true });
  }

  function getCurrentProjectId() {
    return (admin.app().options && admin.app().options.projectId) ||
      process.env.GCLOUD_PROJECT ||
      process.env.GOOGLE_CLOUD_PROJECT ||
      "";
  }

  function paymentOrderIsScoped(order, scope, orderId) {
    return order.orderId === orderId &&
      order.appId === scope.appId &&
      order.firebaseProjectId === scope.projectId &&
      order.firebaseAuthTenantId === scope.tenantId &&
      order.userId === scope.uid &&
      typeof order.planId === "string" &&
      order.planId.length > 0 &&
      Number.isSafeInteger(order.amountPaise) &&
      order.amountPaise > 0 &&
      order.amountPaise % 100 === 0 &&
      Number.isInteger(order.durationDays) &&
      order.durationDays > 0 &&
      order.durationDays <= MAX_DURATION_DAYS &&
      typeof order.currency === "string" &&
      /^[A-Z]{3}$/.test(order.currency);
  }

  function paymentMatchesOrder(payment, order) {
    return Boolean(payment) &&
      typeof payment.id === "string" &&
      payment.id.length > 0 &&
      payment.status === "captured" &&
      payment.order_id === order.orderId &&
      payment.amount === order.amountPaise &&
      payment.currency === order.currency;
  }

  function subscriptionDocId(scope) {
    return `${scope.appId}__${scope.tenantId}__${scope.uid}`;
  }

  async function activateVerifiedPayment(scope, order, payment) {
    if (!paymentMatchesOrder(payment, order)) {
      fail("failed-precondition", "The payment does not match the authorized order.");
    }

    const transaction = transactionRef(scope.appId, payment.id);
    const subscription = db.collection("subscriptions").doc(subscriptionDocId(scope));
    const entitlement = db.collection("entitlements").doc(subscriptionDocId(scope));
    const appUser = db.collection("apps").doc(scope.appId).collection("users").doc(scope.uid);
    const scopedUser = db.collection("users").doc(`${scope.appId}__${scope.uid}`);
    const activeEntitlements = db.collection("entitlements")
      .where("firebaseProjectId", "==", scope.projectId)
      .where("firebaseAuthTenantId", "==", scope.tenantId)
      .where("appId", "==", scope.appId)
      .where("userId", "==", scope.uid)
      .where("status", "==", "ACTIVE");

    const storedEntitlement = await db.runTransaction(async (tx) => {
      const [existing, storedOrder, currentSubscription, activeSnapshot] = await Promise.all([
        tx.get(transaction),
        tx.get(orderRef(scope.appId, order.orderId)),
        tx.get(subscription),
        tx.get(activeEntitlements)
      ]);
      if (!storedOrder.exists) {
        fail("permission-denied", "The payment order is not registered for this app.");
      }
      const stored = storedOrder.data() || {};
      if (!paymentOrderIsScoped(stored, scope, order.orderId) ||
        !paymentMatchesOrder(payment, stored) ||
        stored.planId !== order.planId ||
        stored.amountPaise !== order.amountPaise ||
        stored.currency !== order.currency ||
        stored.durationDays !== order.durationDays) {
        fail("permission-denied", "The payment order belongs to a different account scope.");
      }
      if (existing.exists) {
        const existingRecord = existing.data() || {};
        if (
          existingRecord.userId !== scope.uid ||
          existingRecord.firebaseAuthTenantId !== scope.tenantId ||
          existingRecord.firebaseProjectId !== scope.projectId ||
          existingRecord.appId !== scope.appId ||
          existingRecord.providerPaymentId !== payment.id ||
          existingRecord.providerOrderId !== order.orderId ||
          stored.status !== "PAID" ||
          stored.providerPaymentId !== payment.id
        ) {
          fail("permission-denied", "The payment is already associated with another account scope.");
        }
        return existingRecord;
      }
      if (stored.status !== "INITIATED") {
        fail("permission-denied", "The payment order is no longer eligible for activation.");
      }

      const now = Date.now();
      const current = currentSubscription.exists ? currentSubscription.data() || {} : {};
      if (
        (current.appId && current.appId !== scope.appId) ||
        (current.firebaseProjectId && current.firebaseProjectId !== scope.projectId) ||
        (current.firebaseAuthTenantId && current.firebaseAuthTenantId !== scope.tenantId) ||
        (current.userId && current.userId !== scope.uid)
      ) {
        fail("permission-denied", "The existing subscription belongs to a different account scope.");
      }
      const activeExpiry = activeSnapshot.docs
        .map((doc) => doc.data() || {})
        .filter((record) =>
          record.status === "ACTIVE" &&
          record.firebaseProjectId === scope.projectId &&
          record.firebaseAuthTenantId === scope.tenantId &&
          record.appId === scope.appId &&
          record.userId === scope.uid &&
          record.isVerified !== false
        )
        .reduce((latest, record) => Math.max(latest, Number(record.expiryTimestamp) || 0), 0);
      const currentExpiry = current.status === "ACTIVE" && current.isVerified !== false
        ? Number(current.expiryTimestamp) || 0
        : 0;
      const startDate = Math.max(now, currentExpiry, activeExpiry);
      const expiryTimestamp = startDate + stored.durationDays * 24 * 60 * 60 * 1000;
      const record = {
        transactionId: payment.id,
        providerPaymentId: payment.id,
        providerOrderId: stored.orderId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        appId: scope.appId,
        userId: scope.uid,
        uid: scope.uid,
        planId: stored.planId,
        planTitle: stored.planTitle,
        provider: "RAZORPAY",
        currency: stored.currency,
        amountRupees: stored.amountPaise / 100,
        durationDays: stored.durationDays,
        features: Array.isArray(stored.features) ? stored.features : [],
        isVerified: true,
        status: "ACTIVE",
        isProSubscribed: true,
        isSubscriptionCancelled: false,
        isSuspended: false,
        startDate,
        expiryTimestamp,
        expiresAt: expiryTimestamp,
        updatedAt: fieldValue.serverTimestamp()
      };

      tx.create(transaction, record);
      tx.set(subscription, record);
      tx.set(entitlement, record);
      tx.set(
        db.collection("examApps").doc(scope.appId).collection("users").doc(scope.uid)
          .collection("subscription").doc("current"),
        {
          ...record,
          identityMode: scope.identityMode || (scope.tenantId === CENTRAL_IDENTITY_SENTINEL ? "central" : "legacy-tenant")
        },
        { merge: true }
      );
      tx.set(appUser, {
        uid: scope.uid,
        userId: scope.uid,
        appId: scope.appId,
        internalAppTenantId: scope.appId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        isProSubscribed: true,
        isSubscriptionCancelled: false,
        proPlanId: stored.planId,
        proPlanName: order.planTitle,
        amountRupees: stored.amountPaise / 100,
        currency: stored.currency,
        durationDays: stored.durationDays,
        expiresAt: expiryTimestamp,
        expiryTimestamp,
        updatedAt: fieldValue.serverTimestamp()
      }, { merge: true });
      tx.set(scopedUser, {
        uid: scope.uid,
        userId: scope.uid,
        appId: scope.appId,
        internalAppTenantId: scope.appId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        isProSubscribed: true,
        isSubscriptionCancelled: false,
        proPlanId: stored.planId,
        proPlanName: order.planTitle,
        amountRupees: stored.amountPaise / 100,
        currency: stored.currency,
        durationDays: stored.durationDays,
        expiresAt: expiryTimestamp,
        expiryTimestamp,
        updatedAt: fieldValue.serverTimestamp()
      }, { merge: true });
      tx.update(orderRef(scope.appId, order.orderId), {
        status: "PAID",
        providerPaymentId: payment.id,
        updatedAt: fieldValue.serverTimestamp()
      });
      return record;
    });

    return {
      transactionId: storedEntitlement.transactionId || payment.id,
      planId: storedEntitlement.planId || order.planId,
      planTitle: storedEntitlement.planTitle || order.planTitle,
      amountRupees: Number(storedEntitlement.amountRupees) || order.amountPaise / 100,
      currency: storedEntitlement.currency || order.currency,
      durationDays: Number(storedEntitlement.durationDays) || order.durationDays,
      startDate: storedEntitlement.startDate,
      expiryTimestamp: storedEntitlement.expiryTimestamp,
      firebaseProjectId: scope.projectId,
      firebaseAuthTenantId: scope.tenantId,
      appId: scope.appId,
      userId: scope.uid
    };
  }

  const createRazorpayOrder = onCall(
    { secrets: [razorpayKeyId, razorpayKeySecret] },
    async (request) => {
    const data = request.data || {};
    const context = { auth: request.auth };
    const scope = await requireScope(context, data && data.appId, false);
    const planId = cleanId(data && data.planId, "planId");
    const plan = await getPlan(scope.appId, planId);
    const { client, keyId } = getRazorpay();
    let order;
    try {
      order = await client.orders.create({
        amount: plan.amountPaise,
        currency: plan.currency,
        receipt: crypto.randomUUID(),
        notes: {
          appId: scope.appId,
          firebaseAuthTenantId: scope.tenantId,
          firebaseProjectId: scope.projectId,
          userId: scope.uid,
          planId: plan.planId
        }
      });
    } catch (error) {
      console.error(JSON.stringify({
        message: "Razorpay order creation failed.",
        errorCode: error && (error.code || error.name) || "provider_error"
      }));
      fail("internal", "Secure payment setup failed.");
    }
    if (
      !order ||
      typeof order.id !== "string" ||
      !order.id ||
      order.amount !== plan.amountPaise ||
      order.currency !== plan.currency
    ) {
      console.error("Razorpay returned an order that did not match the authorized plan.");
      fail("internal", "Secure payment setup failed.");
    }
    await orderRef(scope.appId, order.id).create({
      orderId: order.id,
      appId: scope.appId,
      firebaseProjectId: scope.projectId,
      firebaseAuthTenantId: scope.tenantId,
      userId: scope.uid,
      planId: plan.planId,
      planTitle: plan.planTitle,
      amountPaise: plan.amountPaise,
      durationDays: plan.durationDays,
      currency: plan.currency,
      features: plan.features || [],
      status: "INITIATED",
      identityMode: scope.identityMode || "legacy-tenant",
      createdAt: fieldValue.serverTimestamp()
    });
    return {
      orderId: order.id,
      keyId,
      amountPaise: plan.amountPaise,
      amountRupees: plan.amountPaise / 100,
      currency: plan.currency,
      planId: plan.planId,
      planTitle: plan.planTitle
    };
  });

  const verifyRazorpayPayment = onCall(
    { secrets: [razorpayKeyId, razorpayKeySecret] },
    async (request) => {
    const data = request.data || {};
    const context = { auth: request.auth };
    const scope = await requireScope(context, data && data.appId, false);
    const orderId = cleanId(data && data.orderId, "orderId");
    const paymentId = cleanId(data && data.paymentId, "paymentId");
    const signature = typeof (data && data.signature) === "string" ? data.signature.trim() : "";
    if (!signature) fail("invalid-argument", "A Razorpay payment signature is required.");

    const storedOrderSnapshot = await orderRef(scope.appId, orderId).get();
    if (!storedOrderSnapshot.exists) fail("permission-denied", "The payment order is not registered.");
    const order = storedOrderSnapshot.data() || {};
    if (!paymentOrderIsScoped(order, scope, orderId)) {
      fail("permission-denied", "The payment order belongs to a different account scope.");
    }

    const { client, keySecret } = getRazorpay();
    if (!/^[0-9a-f]{64}$/i.test(signature)) {
      fail("permission-denied", "Razorpay payment signature verification failed.");
    }
    const expected = crypto.createHmac("sha256", keySecret)
      .update(`${orderId}|${paymentId}`)
      .digest("hex");
    const suppliedBuffer = Buffer.from(signature, "hex");
    const expectedBuffer = Buffer.from(expected, "hex");
    if (
      suppliedBuffer.length !== expectedBuffer.length ||
      !crypto.timingSafeEqual(suppliedBuffer, expectedBuffer)
    ) {
      fail("permission-denied", "Razorpay payment signature verification failed.");
    }

    let payment;
    try {
      payment = await client.payments.fetch(paymentId);
    } catch (error) {
      console.error(JSON.stringify({
        message: "Razorpay payment lookup failed.",
        errorCode: error && (error.code || error.name) || "provider_error"
      }));
      fail("unavailable", "Payment verification is temporarily unavailable.");
    }
    if (!payment || payment.id !== paymentId) {
      fail("failed-precondition", "Razorpay returned a different payment than requested.");
    }
    const result = await activateVerifiedPayment(scope, order, payment);
    return { success: true, ...result };
  });

  const manageTenantSubscription = onCall(async (request) => {
    const data = request.data || {};
    const context = { auth: request.auth };
    const scope = await requireScope(context, data && data.appId, true);
    const targetUid = cleanId(data && data.targetUid, "targetUid");
    const action = typeof data.action === "string" ? data.action.trim().toUpperCase() : "";
    if (!["GRANT", "EXTEND", "REVOKE"].includes(action)) {
      fail("invalid-argument", "Unsupported subscription action.");
    }

    const requestedPlanId = typeof data.planId === "string" ? data.planId.trim() : "";
    if (requestedPlanId && (requestedPlanId.includes("/") || requestedPlanId === "." || requestedPlanId === "..")) {
      fail("invalid-argument", "planId is invalid.");
    }

    let authoritativePlan = null;
    if (action !== "REVOKE" && requestedPlanId) {
      authoritativePlan = await getPlan(scope.appId, requestedPlanId);
      const expectedPrice = data.expectedPriceRupees !== undefined && data.expectedPriceRupees !== null
        ? Number(data.expectedPriceRupees)
        : null;
      if (expectedPrice !== null && (!Number.isFinite(expectedPrice) || expectedPrice !== authoritativePlan.amountRupees)) {
        fail("failed-precondition", "Selected plan price does not match the authoritative app configuration.");
      }
      if (action === "GRANT" && data.durationDays !== undefined && data.durationDays !== null) {
        const suppliedDuration = Number(data.durationDays);
        if (!Number.isInteger(suppliedDuration) || suppliedDuration !== authoritativePlan.durationDays) {
          fail("failed-precondition", "Selected plan duration does not match the authoritative app configuration.");
        }
      }
      if (typeof data.planTitle === "string" && data.planTitle.trim() && data.planTitle.trim() !== authoritativePlan.planTitle) {
        fail("failed-precondition", "Selected plan name does not match the authoritative app configuration.");
      }
    }

    const durationDays = authoritativePlan && action === "GRANT"
      ? authoritativePlan.durationDays
      : Number(data.durationDays !== undefined ? data.durationDays : (authoritativePlan ? authoritativePlan.durationDays : NaN));
    if (
      action !== "REVOKE" &&
      (!Number.isInteger(durationDays) || durationDays < 1 || durationDays > MAX_DURATION_DAYS)
    ) {
      fail("invalid-argument", "durationDays is outside the allowed range.");
    }
    const suppliedPlanTitle = typeof data.planTitle === "string" ? data.planTitle.trim() : "";
    const effectivePlanTitle = authoritativePlan ? authoritativePlan.planTitle : suppliedPlanTitle;
    if (action !== "REVOKE" && !effectivePlanTitle) {
      fail("invalid-argument", "planTitle is required.");
    }
    try {
      if (scope.identityMode === "central") {
        await admin.auth().getUser(targetUid);
      } else {
        const tenantAuth = admin.auth().tenantManager().authForTenant(scope.tenantId);
        await tenantAuth.getUser(targetUid);
      }
    } catch (error) {
      fail("not-found", "The target Firebase UID does not exist in this identity scope.");
    }

    const entitlements = db.collection("entitlements")
      .where("firebaseProjectId", "==", scope.projectId)
      .where("firebaseAuthTenantId", "==", scope.tenantId)
      .where("appId", "==", scope.appId)
      .where("userId", "==", targetUid);
    const grantId = `ADMIN_${crypto.randomUUID()}`;
    const grantRef = db.collection("entitlements").doc(grantId);
    const subscription = db.collection("subscriptions").doc(subscriptionDocId({ ...scope, uid: targetUid }));
    const centralEntitlement = db.collection("examApps").doc(scope.appId)
      .collection("users").doc(targetUid)
      .collection("subscription").doc("current");
    const appUser = db.collection("apps").doc(scope.appId).collection("users").doc(targetUid);
    const scopedUser = db.collection("users").doc(`${scope.appId}__${targetUid}`);

    const outcome = await db.runTransaction(async (tx) => {
      const [currentSubscription, activeSnapshot] = await Promise.all([
        tx.get(subscription),
        tx.get(entitlements.where("status", "==", "ACTIVE"))
      ]);
      const now = Date.now();
      const current = currentSubscription.exists ? currentSubscription.data() || {} : {};
      if (
        (current.appId && current.appId !== scope.appId) ||
        (current.firebaseProjectId && current.firebaseProjectId !== scope.projectId) ||
        (current.firebaseAuthTenantId && current.firebaseAuthTenantId !== scope.tenantId) ||
        (current.userId && current.userId !== targetUid)
      ) {
        fail("permission-denied", "The existing subscription belongs to a different account scope.");
      }
      const latestExpiry = activeSnapshot.docs.reduce((latest, doc) => {
        const active = doc.data() || {};
        if (
          active.status !== "ACTIVE" ||
          active.firebaseProjectId !== scope.projectId ||
          active.firebaseAuthTenantId !== scope.tenantId ||
          active.appId !== scope.appId ||
          active.userId !== targetUid ||
          active.isVerified === false
        ) {
          return latest;
        }
        return Math.max(latest, Number(active.expiryTimestamp) || 0);
      }, 0);
      const currentExpiry = current.status === "ACTIVE" && current.isVerified !== false
        ? Number(current.expiryTimestamp) || 0
        : 0;
      const expiry = action === "EXTEND"
        ? Math.max(now, currentExpiry, latestExpiry) + durationDays * 24 * 60 * 60 * 1000
        : action === "GRANT"
          ? now + durationDays * 24 * 60 * 60 * 1000
          : 0;
      const startDate = action === "EXTEND"
        ? (current.startDate && currentExpiry > now ? Number(current.startDate) : Math.max(now, currentExpiry, latestExpiry))
        : now;
      const resolvedPlanId = action === "REVOKE"
        ? ""
        : (authoritativePlan
            ? authoritativePlan.planId
            : (action === "EXTEND" && typeof current.planId === "string" && current.planId.trim()
                ? current.planId.trim()
                : "admin_custom"));
      const resolvedAmountRupees = action === "REVOKE"
        ? 0
        : (authoritativePlan
            ? authoritativePlan.amountRupees
            : (action === "EXTEND" && Number.isFinite(Number(current.amountRupees))
                ? Number(current.amountRupees)
                : 0));
      const resolvedCurrency = authoritativePlan
        ? authoritativePlan.currency
        : (typeof current.currency === "string" && current.currency.trim() ? current.currency.trim() : "INR");
      const resolvedFeatures = authoritativePlan
        ? authoritativePlan.features
        : (Array.isArray(current.features) ? current.features : []);
      const resolvedPlanTitle = action === "REVOKE" ? "" : effectivePlanTitle;

      const record = {
        transactionId: grantId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        appId: scope.appId,
        userId: targetUid,
        uid: targetUid,
        planId: resolvedPlanId,
        planTitle: resolvedPlanTitle,
        amountRupees: resolvedAmountRupees,
        currency: resolvedCurrency,
        durationDays: action === "REVOKE" ? 0 : durationDays,
        features: resolvedFeatures,
        provider: "ADMIN_GRANTED",
        startDate,
        isAdminGranted: true,
        isVerified: true,
        status: action === "REVOKE" ? "REVOKED" : "ACTIVE",
        isProSubscribed: action !== "REVOKE",
        isSubscriptionCancelled: action === "REVOKE",
        isSuspended: false,
        expiryTimestamp: expiry,
        expiresAt: expiry,
        grantedByUid: scope.uid,
        reason: typeof data.reason === "string" ? data.reason.trim().slice(0, 500) : "",
        updatedAt: fieldValue.serverTimestamp(),
        createdAt: fieldValue.serverTimestamp()
      };

      for (const activeDoc of activeSnapshot.docs) {
        tx.update(activeDoc.ref, {
          status: "REVOKED",
          expiryTimestamp: 0,
          updatedAt: fieldValue.serverTimestamp()
        });
      }
      tx.create(grantRef, record);
      const patch = {
        uid: targetUid,
        userId: targetUid,
        appId: scope.appId,
        internalAppTenantId: scope.appId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        isProSubscribed: action !== "REVOKE",
        isSubscriptionCancelled: action === "REVOKE",
        proPlanId: resolvedPlanId,
        proPlanName: resolvedPlanTitle,
        amountRupees: resolvedAmountRupees,
        currency: resolvedCurrency,
        durationDays: action === "REVOKE" ? 0 : durationDays,
        expiresAt: expiry,
        expiryTimestamp: expiry,
        updatedAt: fieldValue.serverTimestamp()
      };
      tx.set(subscription, record, { merge: true });
      tx.set(centralEntitlement, {
        ...record,
        identityMode: scope.identityMode || (scope.tenantId === CENTRAL_IDENTITY_SENTINEL ? "central" : "legacy-tenant")
      }, { merge: true });
      tx.set(appUser, patch, { merge: true });
      tx.set(scopedUser, patch, { merge: true });
      return {
        planId: resolvedPlanId,
        planTitle: resolvedPlanTitle,
        amountRupees: resolvedAmountRupees,
        currency: resolvedCurrency,
        durationDays: action === "REVOKE" ? 0 : durationDays,
        startDate,
        expiryTimestamp: expiry
      };
    });
    return {
      success: true,
      action,
      appId: scope.appId,
      targetUid,
      transactionId: grantId,
      ...outcome
    };
  });

  const getCurrentTenantEntitlement = onCall(async (request) => {
    const data = request.data || {};
    const context = { auth: request.auth };
    const scope = await requireScope(context, data && data.appId, false);
    const snapshot = await db.collection("subscriptions").doc(subscriptionDocId(scope)).get();
    const entitlement = snapshot.exists ? snapshot.data() || {} : {};
    if (
      entitlement.firebaseProjectId !== scope.projectId ||
      entitlement.firebaseAuthTenantId !== scope.tenantId ||
      entitlement.appId !== scope.appId ||
      entitlement.userId !== scope.uid ||
      entitlement.status !== "ACTIVE" ||
      entitlement.isVerified !== true ||
      Number(entitlement.expiryTimestamp) <= Date.now()
    ) {
      return { isActive: false };
    }
    return {
      isActive: true,
      entitlement: {
        transactionId: entitlement.transactionId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        appId: scope.appId,
        userId: scope.uid,
        providerPaymentId: entitlement.providerPaymentId || "",
        providerOrderId: entitlement.providerOrderId || "",
        planId: entitlement.planId || "",
        planTitle: entitlement.planTitle || "",
        provider: entitlement.provider || "",
        amountRupees: Number(entitlement.amountRupees) || 0,
        currency: entitlement.currency || "INR",
        startDate: Number(entitlement.startDate) || 0,
        expiryTimestamp: Number(entitlement.expiryTimestamp) || 0,
        status: entitlement.status,
        isVerified: true,
        isAdminGranted: entitlement.isAdminGranted === true
      }
    };
  });

  const setTenantAdminRole = onCall(async (request) => {
    const data = request.data || {};
    const context = { auth: request.auth };
    const scope = await requireScope(context, data.appId, true);
    if (context.auth.token.superAdmin !== true) {
      fail("permission-denied", "A tenant super administrator is required to manage admin roles.");
    }
    const targetUid = cleanId(data.targetUid, "targetUid");
    if (typeof data.isAdmin !== "boolean") {
      fail("invalid-argument", "isAdmin must be a boolean.");
    }
    const tenantAuth = admin.auth().tenantManager().authForTenant(scope.tenantId);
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

  const razorpayWebhook = onRequest(
    { secrets: [razorpayKeyId, razorpayKeySecret, razorpayWebhookSecret] },
    async (req, res) => {
    if (req.method !== "POST") return res.status(405).send("Method Not Allowed");
    const webhookSecret = razorpayWebhookSecret.value();
    if (!webhookSecret) return res.status(503).send("Webhook is not configured");
    const signature = (req.get("x-razorpay-signature") || "").trim();
    const rawBody = req.rawBody;
    if (!rawBody || !/^[0-9a-f]{64}$/i.test(signature)) return res.status(400).send("Invalid webhook");
    const expected = crypto.createHmac("sha256", webhookSecret).update(rawBody).digest();
    const supplied = Buffer.from(signature, "hex");
    if (supplied.length !== expected.length || !crypto.timingSafeEqual(supplied, expected)) {
      return res.status(400).send("Invalid webhook signature");
    }
    const event = req.body || {};
    const payment = event.payload && event.payload.payment && event.payload.payment.entity;
    const rawEventId = req.get("x-razorpay-event-id") ||
      event.event_id ||
      event.id ||
      crypto.createHash("sha256").update(rawBody).digest("hex");
    const eventIdHash = crypto.createHash("sha256").update(String(rawEventId)).digest("hex");
    const eventRef = webhookEventRef(eventIdHash);
    const eventDetails = {
      eventIdHash,
      eventType: typeof event.event === "string" ? event.event : "",
      orderId: payment && typeof payment.order_id === "string" ? payment.order_id : "",
      paymentId: payment && typeof payment.id === "string" ? payment.id : ""
    };

    try {
      const claim = await claimWebhookEvent(eventRef, eventDetails);
      if (claim === "DUPLICATE") {
        return res.status(200).json({ status: "duplicate" });
      }
      if (claim === "BUSY") {
        return res.status(503).json({ status: "processing" });
      }
      if (!payment || !["payment.captured", "order.paid"].includes(event.event)) {
        await updateWebhookEvent(eventRef, "IGNORED");
        return res.status(200).json({ status: "ignored" });
      }
      if (
        typeof payment.order_id !== "string" ||
        !payment.order_id ||
        typeof payment.id !== "string" ||
        !payment.id
      ) {
        await updateWebhookEvent(eventRef, "IGNORED");
        return res.status(200).json({ status: "ignored" });
      }

      const appSnapshots = await db.collectionGroup("payment_orders")
        .where("orderId", "==", payment.order_id)
        .limit(2)
        .get();
      if (appSnapshots.size === 0) {
        await updateWebhookEvent(eventRef, "RETRYABLE", "ORDER_NOT_FOUND");
        console.error(JSON.stringify({
          message: "Razorpay webhook order is not registered yet.",
          eventIdHash,
          eventType: eventDetails.eventType,
          providerOrderId: payment.order_id
        }));
        return res.status(503).json({ status: "order_not_found" });
      }
      if (appSnapshots.size !== 1) {
        await updateWebhookEvent(eventRef, "AMBIGUOUS", "DUPLICATE_ORDER_RECORDS");
        console.error(JSON.stringify({
          message: "Razorpay webhook order resolves to multiple app records.",
          eventIdHash,
          eventType: eventDetails.eventType,
          providerOrderId: payment.order_id,
          matchingRecords: appSnapshots.size
        }));
        return res.status(500).json({ status: "ambiguous_order" });
      }
      const orderSnapshot = appSnapshots.docs[0];
      const appDocument = orderSnapshot.ref.parent.parent;
      if (!appDocument || orderSnapshot.id !== payment.order_id) {
        await updateWebhookEvent(eventRef, "AMBIGUOUS", "INVALID_ORDER_PATH");
        console.error(JSON.stringify({
          message: "Razorpay webhook order has an invalid Firestore path.",
          eventIdHash,
          providerOrderId: payment.order_id
        }));
        return res.status(500).json({ status: "ambiguous_order" });
      }
      const appId = appDocument.id;
      const order = orderSnapshot.data();
      const scope = {
        appId,
        projectId: getCurrentProjectId(),
        tenantId: order.firebaseAuthTenantId,
        uid: order.userId,
        identityMode: order.identityMode || (order.firebaseAuthTenantId === CENTRAL_IDENTITY_SENTINEL ? "central" : "legacy-tenant")
      };
      if (
        !scope.projectId ||
        !paymentOrderIsScoped(order, scope, payment.order_id)
      ) {
        await updateWebhookEvent(eventRef, "FAILED", "ORDER_SCOPE_MISMATCH");
        console.error(JSON.stringify({
          message: "Razorpay webhook order failed scope validation.",
          eventIdHash,
          providerOrderId: payment.order_id,
          appId
        }));
        return res.status(400).json({ status: "invalid_order_scope" });
      }
      if (order.identityMode === "central" || order.firebaseAuthTenantId === CENTRAL_IDENTITY_SENTINEL) {
        if (!canonicalAppId(appId) || order.appId !== appId || order.userId !== scope.uid) {
          await updateWebhookEvent(eventRef, "FAILED", "CENTRAL_SCOPE_MISMATCH");
          return res.status(400).json({ status: "invalid_order_scope" });
        }
      } else {
      const tenantConfigSnapshot = await db.collection("tenant_auth_configs").doc(appId).get();
      const tenantConfig = tenantConfigSnapshot.exists ? tenantConfigSnapshot.data() || {} : {};
      if (
        tenantConfig.internalAppTenantId !== appId ||
        tenantConfig.firebaseProjectId !== scope.projectId ||
        tenantConfig.firebaseAuthTenantId !== scope.tenantId ||
        tenantConfig.isTenantAuthEnabled === false ||
        tenantConfig.isIdentityPlatformEnabled === false
      ) {
        await updateWebhookEvent(eventRef, "FAILED", "TENANT_MAPPING_MISMATCH");
        console.error(JSON.stringify({
          message: "Razorpay webhook order does not match the registered Exam App mapping.",
          eventIdHash,
          providerOrderId: payment.order_id,
          appId
        }));
        return res.status(400).json({ status: "invalid_order_scope" });
      }
      }
      const { client } = getRazorpay();
      const verifiedPayment = await client.payments.fetch(payment.id);
      if (verifiedPayment.id !== payment.id || !paymentMatchesOrder(verifiedPayment, order)) {
        await updateWebhookEvent(eventRef, "FAILED", "PAYMENT_MISMATCH");
        console.error(JSON.stringify({
          message: "Razorpay API payment details did not match the signed webhook and stored order.",
          eventIdHash,
          providerOrderId: payment.order_id,
          providerPaymentId: payment.id
        }));
        return res.status(400).json({ status: "payment_mismatch" });
      }
      await activateVerifiedPayment(scope, order, verifiedPayment);
      await updateWebhookEvent(eventRef, "PROCESSED");
      return res.status(200).json({ status: "ok" });
    } catch (error) {
      try {
        await updateWebhookEvent(eventRef, "RETRYABLE", "PROCESSING_ERROR");
      } catch (trackingError) {
        console.error(JSON.stringify({
          message: "Failed to persist Razorpay webhook processing error.",
          eventIdHash,
          errorCode: trackingError && (trackingError.code || trackingError.name) || "tracking_error"
        }));
      }
      console.error(JSON.stringify({
        message: "Razorpay webhook processing failed.",
        eventIdHash,
        eventType: eventDetails.eventType,
        providerOrderId: eventDetails.orderId,
        providerPaymentId: eventDetails.paymentId,
        errorCode: error && (error.code || error.name) || "processing_error"
      }));
      return res.status(503).send("Webhook processing failed");
    }
  });

  return {
    createRazorpayOrder,
    verifyRazorpayPayment,
    manageTenantSubscription,
    getCurrentTenantEntitlement,
    setTenantAdminRole,
    razorpayWebhook
  };
}

module.exports = { createTenantPaymentFunctions };
