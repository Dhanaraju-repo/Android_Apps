"use strict";

const crypto = require("crypto");
const Razorpay = require("razorpay");
const {
  calculateSubscriptionPeriod,
  cashfreeRequest,
  normalizeCashfreeEnvironment,
  readCashfreeCustomer,
  toPaise,
  verifyCashfreeWebhookSignature
} = require("./paymentProviders");

const MAX_DURATION_DAYS = 3650;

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
  razorpayKeyId,
  razorpayKeySecret,
  razorpayTestKeyId,
  razorpayTestKeySecret,
  razorpayWebhookSecret,
  razorpayTestWebhookSecret,
  razorpayMode,
  cashfreeAppId,
  cashfreeSecretKey,
  cashfreeEnv,
  cashfreeSandboxAppId,
  cashfreeSandboxSecretKey,
  cashfreeSandboxEnv,
  cashfreeMode,
  razorpayClientFactory = (options) => new Razorpay(options)
}) {
  const cashfreeRuntimeServiceAccount =
    "fn-cashfree-payment-runtime@android-apps-001.iam.gserviceaccount.com";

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
    if (requireAdmin && context.auth.token.admin !== true) {
      fail("permission-denied", "A tenant administrator is required.");
    }

    const tenantId = getTenantId(context);
    const appId = cleanId(requestedAppId, "appId");
    const projectId =
      (app.options && app.options.projectId) ||
      process.env.GCLOUD_PROJECT ||
      process.env.GOOGLE_CLOUD_PROJECT ||
      (context.auth.token && context.auth.token.aud) ||
      "";
    const configSnapshot = await db.collection("tenant_auth_configs").doc(appId).get();
    const config = configSnapshot.exists ? configSnapshot.data() || {} : {};
    if (
      config.internalAppTenantId !== appId ||
      config.firebaseProjectId !== projectId ||
      config.firebaseAuthTenantId !== tenantId ||
      config.isTenantAuthEnabled === false ||
      config.isIdentityPlatformEnabled === false
    ) {
      fail("permission-denied", "This app is not authorized for the signed-in Firebase tenant and project.");
    }

    return { appId, tenantId, projectId, uid: context.auth.uid };
  }

  function getRazorpayMode() {
    const mode = String(razorpayMode.value()).trim().toUpperCase();
    if (mode !== "TEST" && mode !== "LIVE") {
      fail("failed-precondition", "Razorpay mode must be TEST or LIVE.");
    }
    return mode;
  }

  function getRazorpay() {
    const mode = getRazorpayMode();
    let keyId;
    let keySecret;
    if (mode === "TEST") {
      keyId = razorpayTestKeyId.value();
      keySecret = razorpayTestKeySecret.value();
    } else if (mode === "LIVE") {
      keyId = razorpayKeyId.value();
      keySecret = razorpayKeySecret.value();
    }
    if (!keyId || !keySecret) {
      fail("failed-precondition", "Razorpay is not configured for this Firebase project.");
    }
    const expectedPrefix = mode === "TEST" ? "rzp_test_" : "rzp_live_";
    if (!keyId.startsWith(expectedPrefix)) {
      fail("failed-precondition", `Razorpay ${mode.toLowerCase()} credentials are not configured correctly.`);
    }
    return {
      keyId,
      keySecret,
      client: razorpayClientFactory({ key_id: keyId, key_secret: keySecret })
    };
  }

  function getRazorpayWebhookSecret() {
    const mode = getRazorpayMode();
    const webhookSecret = mode === "TEST"
      ? razorpayTestWebhookSecret.value()
      : razorpayWebhookSecret.value();
    if (!webhookSecret) {
      fail("failed-precondition", `Razorpay ${mode.toLowerCase()} webhook secret is not configured.`);
    }
    return webhookSecret;
  }

  function getCashfreeConfig() {
    const mode = String(cashfreeMode.value()).trim().toUpperCase();
    let appId;
    let secret;
    let environmentValue;
    if (mode === "SANDBOX") {
      appId = cashfreeSandboxAppId.value();
      secret = cashfreeSandboxSecretKey.value();
      environmentValue = cashfreeSandboxEnv.value();
    } else if (mode === "PRODUCTION") {
      appId = cashfreeAppId.value();
      secret = cashfreeSecretKey.value();
      environmentValue = cashfreeEnv.value();
    } else {
      fail("failed-precondition", "Cashfree mode must be SANDBOX or PRODUCTION.");
    }
    if (!appId || !secret) {
      fail("failed-precondition", "Cashfree is not configured.");
    }
    let environment;
    try {
      environment = normalizeCashfreeEnvironment(environmentValue);
    } catch {
      fail("failed-precondition", "Cashfree environment is not configured correctly.");
    }
    if (
      (mode === "SANDBOX" && environment !== "sandbox") ||
      (mode === "PRODUCTION" && environment !== "production")
    ) {
      fail("failed-precondition", "Cashfree environment does not match the selected mode.");
    }
    return { appId, secret, environment };
  }

  async function getCashfreePayment(order, expectedPaymentId) {
    if (order.currency !== "INR") {
      fail("failed-precondition", "Cashfree subscription payments currently require INR.");
    }
    const config = getCashfreeConfig();
    const encodedOrderId = encodeURIComponent(order.orderId);
    const remoteOrder = await cashfreeRequest({
      ...config,
      path: `/orders/${encodedOrderId}`
    });
    if (remoteOrder.order_id !== order.orderId) {
      fail("failed-precondition", "Cashfree returned a different order.");
    }
    if (remoteOrder.order_status !== "PAID") {
      return { paid: false, status: remoteOrder.order_status || "UNKNOWN" };
    }
    if (
      toPaise(remoteOrder.order_amount) !== order.amountPaise ||
      remoteOrder.order_currency !== order.currency
    ) {
      fail("failed-precondition", "Cashfree order amount or currency does not match.");
    }

    const payments = await cashfreeRequest({
      ...config,
      path: `/orders/${encodedOrderId}/payments`
    });
    if (!Array.isArray(payments)) {
      fail("unavailable", "Cashfree payment status is temporarily unavailable.");
    }
    const payment = payments.find((item) =>
      item &&
      item.payment_status === "SUCCESS" &&
      item.cf_payment_id !== undefined &&
      (expectedPaymentId === undefined ||
        String(item.cf_payment_id) === expectedPaymentId)
    );
    if (!payment) {
      fail("unavailable", "Cashfree has not confirmed a successful payment yet.");
    }

    const paymentId = String(payment.cf_payment_id);
    const amountPaise = toPaise(payment.payment_amount);
    if (
      !paymentId ||
      amountPaise !== order.amountPaise ||
      payment.payment_currency !== order.currency
    ) {
      fail("failed-precondition", "Cashfree payment amount or currency does not match.");
    }
    return {
      paid: true,
      payment: {
        id: paymentId,
        status: "captured",
        order_id: order.orderId,
        amount: amountPaise,
        currency: payment.payment_currency
      }
    };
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

  function orderRef(appId, orderId) {
    return db.collection("apps").doc(appId).collection("payment_orders").doc(orderId);
  }

  function transactionRef(appId, paymentId) {
    return db.collection("apps").doc(appId).collection("payment_transactions").doc(paymentId);
  }

  function subscriptionDocId(scope) {
    return `${scope.appId}__${scope.tenantId}__${scope.uid}`;
  }

  async function activateVerifiedPayment(scope, order, payment) {
    if (
      !payment ||
      payment.status !== "captured" ||
      payment.order_id !== order.orderId ||
      payment.amount !== order.amountPaise ||
      payment.currency !== order.currency
    ) {
      fail("failed-precondition", "The payment does not match the authorized order.");
    }

    const transaction = transactionRef(scope.appId, payment.id);
    const subscription = db.collection("subscriptions").doc(subscriptionDocId(scope));
    const entitlement = db.collection("entitlements").doc(subscriptionDocId(scope));
    const appUser = db.collection("apps").doc(scope.appId).collection("users").doc(scope.uid);
    const scopedUser = db.collection("users").doc(`${scope.appId}__${scope.uid}`);
    const now = Date.now();
    const recordBase = {
      transactionId: payment.id,
      providerPaymentId: payment.id,
      providerOrderId: order.orderId,
      firebaseProjectId: scope.projectId,
      firebaseAuthTenantId: scope.tenantId,
      appId: scope.appId,
      userId: scope.uid,
      uid: scope.uid,
      planId: order.planId,
      planTitle: order.planTitle,
      provider: order.provider || "RAZORPAY",
      currency: order.currency,
      amountRupees: order.amountPaise / 100,
      isVerified: true,
      status: "ACTIVE",
      updatedAt: fieldValue.serverTimestamp()
    };

    const storedEntitlement = await db.runTransaction(async (tx) => {
      const [existing, storedOrder, currentSubscription] = await Promise.all([
        tx.get(transaction),
        tx.get(orderRef(scope.appId, order.orderId)),
        tx.get(subscription)
      ]);
      if (!storedOrder.exists) {
        fail("permission-denied", "The payment order is not registered for this app.");
      }
      const stored = storedOrder.data() || {};
      if (
        stored.userId !== scope.uid ||
        stored.firebaseAuthTenantId !== scope.tenantId ||
        stored.firebaseProjectId !== scope.projectId ||
        stored.appId !== scope.appId
      ) {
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
          existingRecord.providerOrderId !== order.orderId
        ) {
          fail("permission-denied", "The payment is already associated with another account scope.");
        }
        return existingRecord;
      }
      if (stored.status !== "INITIATED") {
        fail("permission-denied", "The payment order is no longer eligible for activation.");
      }

      const existingExpiry = currentSubscription.exists
        ? Number(currentSubscription.get("expiryTimestamp")) || 0
        : 0;
      const { startDate, expiryTimestamp } = calculateSubscriptionPeriod(
        now,
        existingExpiry,
        order.durationDays
      );
      const record = { ...recordBase, startDate, expiryTimestamp };
      tx.create(transaction, record);
      tx.set(subscription, record);
      tx.set(entitlement, record);
      tx.set(appUser, {
        uid: scope.uid,
        userId: scope.uid,
        appId: scope.appId,
        internalAppTenantId: scope.appId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        isProSubscribed: true,
        proPlanName: order.planTitle,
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
        isProSubscribed: true,
        proPlanName: order.planTitle,
        expiresAt: expiryTimestamp,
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
      planId: order.planId,
      planTitle: order.planTitle,
      amountRupees: order.amountPaise / 100,
      currency: order.currency,
      expiryTimestamp: storedEntitlement.expiryTimestamp,
      firebaseProjectId: scope.projectId,
      firebaseAuthTenantId: scope.tenantId,
      appId: scope.appId,
      userId: scope.uid
    };
  }

  const createRazorpayOrder = onCall(
    {
      secrets: [
        razorpayKeyId,
        razorpayKeySecret,
        razorpayTestKeyId,
        razorpayTestKeySecret
      ]
    },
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
    } catch {
      console.error("Razorpay order creation failed.");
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
      provider: "RAZORPAY",
      status: "INITIATED",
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
    {
      secrets: [
        razorpayKeyId,
        razorpayKeySecret,
        razorpayTestKeyId,
        razorpayTestKeySecret
      ]
    },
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
    if (
      order.userId !== scope.uid ||
      order.firebaseAuthTenantId !== scope.tenantId ||
      order.firebaseProjectId !== scope.projectId ||
      order.appId !== scope.appId
    ) {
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
    } catch {
      console.error("Razorpay payment lookup failed.");
      fail("unavailable", "Payment verification is temporarily unavailable.");
    }
    const result = await activateVerifiedPayment(scope, order, payment);
    return { success: true, ...result };
  });

  const createCashfreeOrder = onCall(
    {
      serviceAccount: cashfreeRuntimeServiceAccount,
      secrets: [
        cashfreeAppId,
        cashfreeSecretKey,
        cashfreeEnv,
        cashfreeSandboxAppId,
        cashfreeSandboxSecretKey,
        cashfreeSandboxEnv
      ]
    },
    async (request) => {
      const data = request.data || {};
      const scope = await requireScope({ auth: request.auth }, data.appId, false);
      const planId = cleanId(data.planId, "planId");
      const plan = await getPlan(scope.appId, planId);
      if (plan.currency !== "INR") {
        fail("failed-precondition", "Cashfree subscription payments currently require INR.");
      }
      let customer;
      try {
        customer = readCashfreeCustomer(data.customer);
      } catch (error) {
        fail("invalid-argument", error.message);
      }

      const config = getCashfreeConfig();
      const orderId = `cf_${crypto.randomUUID().replace(/-/g, "")}`;
      const customerId = `u_${crypto.createHash("sha256")
        .update(`${scope.appId}/${scope.tenantId}/${scope.uid}`)
        .digest("hex")
        .slice(0, 32)}`;
      const reference = orderRef(scope.appId, orderId);
      await reference.create({
        orderId,
        appId: scope.appId,
        firebaseProjectId: scope.projectId,
        firebaseAuthTenantId: scope.tenantId,
        userId: scope.uid,
        planId: plan.planId,
        planTitle: plan.planTitle,
        amountPaise: plan.amountPaise,
        durationDays: plan.durationDays,
        currency: plan.currency,
        provider: "CASHFREE",
        status: "CREATING",
        createdAt: fieldValue.serverTimestamp()
      });

      let providerOrder;
      try {
        providerOrder = await cashfreeRequest({
          ...config,
          method: "POST",
          path: "/orders",
          idempotencyKey: orderId,
          body: {
            order_id: orderId,
            order_amount: plan.amountPaise / 100,
            order_currency: plan.currency,
            customer_details: {
              customer_id: customerId,
              customer_name: customer.name,
              customer_email: customer.email,
              customer_phone: customer.phone
            }
          }
        });
      } catch {
        await reference.update({
          status: "FAILED",
          updatedAt: fieldValue.serverTimestamp()
        });
        console.error("Cashfree order creation failed.");
        fail("unavailable", "Unable to create a Cashfree order.");
      }
      if (
        providerOrder.order_id !== orderId ||
        typeof providerOrder.payment_session_id !== "string" ||
        !providerOrder.payment_session_id ||
        toPaise(providerOrder.order_amount) !== plan.amountPaise ||
        providerOrder.order_currency !== plan.currency
      ) {
        await reference.update({
          status: "FAILED",
          updatedAt: fieldValue.serverTimestamp()
        });
        fail("failed-precondition", "Cashfree returned an unexpected order.");
      }
      await reference.update({
        status: "INITIATED",
        updatedAt: fieldValue.serverTimestamp()
      });

      return {
        orderId,
        paymentSessionId: providerOrder.payment_session_id,
        environment: config.environment === "sandbox" ? "SANDBOX" : "PRODUCTION",
        amountPaise: plan.amountPaise,
        currency: plan.currency,
        planId: plan.planId,
        planTitle: plan.planTitle
      };
    }
  );

  const verifyCashfreePayment = onCall(
    {
      serviceAccount: cashfreeRuntimeServiceAccount,
      secrets: [
        cashfreeAppId,
        cashfreeSecretKey,
        cashfreeEnv,
        cashfreeSandboxAppId,
        cashfreeSandboxSecretKey,
        cashfreeSandboxEnv
      ]
    },
    async (request) => {
      const data = request.data || {};
      const scope = await requireScope({ auth: request.auth }, data.appId, false);
      const orderId = cleanId(data.orderId, "orderId");
      const storedOrder = await orderRef(scope.appId, orderId).get();
      if (!storedOrder.exists) {
        fail("not-found", "Cashfree order was not found.");
      }
      const order = storedOrder.data() || {};
      if (
        order.provider !== "CASHFREE" ||
        order.userId !== scope.uid ||
        order.firebaseAuthTenantId !== scope.tenantId ||
        order.firebaseProjectId !== scope.projectId ||
        order.appId !== scope.appId
      ) {
        fail("permission-denied", "Cashfree order belongs to a different account scope.");
      }

      let result;
      try {
        result = await getCashfreePayment(order);
      } catch (error) {
        if (error instanceof HttpsError) throw error;
        console.error("Cashfree payment lookup failed.");
        fail("unavailable", "Cashfree payment verification is temporarily unavailable.");
      }
      if (!result.paid) return { success: false, status: result.status };
      return {
        success: true,
        ...(await activateVerifiedPayment(scope, order, result.payment))
      };
    }
  );

  const manageTenantSubscription = onCall(async (request) => {
    const data = request.data || {};
    const context = { auth: request.auth };
    const scope = await requireScope(context, data && data.appId, true);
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
      fail("not-found", "The target Firebase UID does not exist in this tenant.");
    }

    const entitlements = db.collection("entitlements")
      .where("firebaseProjectId", "==", scope.projectId)
      .where("firebaseAuthTenantId", "==", scope.tenantId)
      .where("appId", "==", scope.appId)
      .where("userId", "==", targetUid);
    const activeSnapshot = await entitlements.where("status", "==", "ACTIVE").get();
    const now = Date.now();
    const latestExpiry = activeSnapshot.docs.reduce((latest, doc) => {
      const value = Number(doc.get("expiryTimestamp")) || 0;
      return value > latest ? value : latest;
    }, 0);
    const expiryTimestamp = action === "EXTEND"
      ? Math.max(now, latestExpiry) + durationDays * 24 * 60 * 60 * 1000
      : action === "GRANT"
        ? now + durationDays * 24 * 60 * 60 * 1000
        : 0;
    const grantId = `ADMIN_${crypto.randomUUID()}`;
    const grantRef = db.collection("entitlements").doc(grantId);
    const record = {
      transactionId: grantId,
      firebaseProjectId: scope.projectId,
      firebaseAuthTenantId: scope.tenantId,
      appId: scope.appId,
      userId: targetUid,
      uid: targetUid,
      planId: "admin_custom",
      planTitle: action === "REVOKE" ? "" : planTitle,
      provider: "ADMIN_GRANTED",
      startDate: now,
      isAdminGranted: true,
      isVerified: true,
      status: action === "REVOKE" ? "REVOKED" : "ACTIVE",
      expiryTimestamp,
      grantedByUid: scope.uid,
      reason: typeof data.reason === "string" ? data.reason.trim().slice(0, 500) : "",
      updatedAt: fieldValue.serverTimestamp(),
      createdAt: fieldValue.serverTimestamp()
    };
    const subscription = db.collection("subscriptions").doc(subscriptionDocId({ ...scope, uid: targetUid }));
    const appUser = db.collection("apps").doc(scope.appId).collection("users").doc(targetUid);
    const scopedUser = db.collection("users").doc(`${scope.appId}__${targetUid}`);

    await db.runTransaction(async (tx) => {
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
        proPlanName: action === "REVOKE" ? "" : planTitle,
        expiresAt: expiryTimestamp,
        updatedAt: fieldValue.serverTimestamp()
      };
      tx.set(subscription, record, { merge: true });
      tx.set(appUser, patch, { merge: true });
      tx.set(scopedUser, patch, { merge: true });
    });
    return {
      success: true,
      action,
      targetUid,
      transactionId: grantId,
      expiryTimestamp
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

  const razorpayWebhook = onRequest(
    {
      secrets: [
        razorpayKeyId,
        razorpayKeySecret,
        razorpayTestKeyId,
        razorpayTestKeySecret,
        razorpayWebhookSecret,
        razorpayTestWebhookSecret
      ]
    },
    async (req, res) => {
    if (req.method !== "POST") return res.status(405).send("Method Not Allowed");
    let webhookSecret;
    try {
      webhookSecret = getRazorpayWebhookSecret();
    } catch (error) {
      if (error && error.code === "failed-precondition") {
        return res.status(503).send("Webhook is not configured");
      }
      throw error;
    }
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
    if (!payment) {
      return res.status(200).json({ status: "ignored" });
    }
    if (event.event === "payment.failed") {
      return res.status(200).json({ status: "payment_not_successful" });
    }
    if (!["payment.captured", "order.paid"].includes(event.event)) {
      return res.status(200).json({ status: "ignored" });
    }

    try {
      const appSnapshots = await db.collectionGroup("payment_orders")
        .where("orderId", "==", payment.order_id)
        .limit(2)
        .get();
      if (appSnapshots.size !== 1) {
        console.error("Webhook order did not resolve to one scoped payment order.");
        return res.status(200).json({ status: "unmatched_order" });
      }
      const orderSnapshot = appSnapshots.docs[0];
      const order = orderSnapshot.data();
      const scope = resolvePaymentOrderScope(orderSnapshot);
      if (!scope) {
        return res.status(200).json({ status: "unmatched_order" });
      }
      if (order.provider && order.provider !== "RAZORPAY") {
        return res.status(200).json({ status: "unmatched_order" });
      }
      if (order.status === "PAID" && order.providerPaymentId === payment.id) {
        return res.status(200).json({ status: "duplicate" });
      }
      if (order.status === "PAID" && order.providerPaymentId) {
        console.error("Razorpay reported another payment for an already-paid order.");
        return res.status(200).json({ status: "duplicate_payment" });
      }
      const { client } = getRazorpay();
      const verifiedPayment = await client.payments.fetch(payment.id);
      await activateVerifiedPayment(scope, order, verifiedPayment);
      return res.status(200).json({ status: "ok" });
    } catch (error) {
      console.error("Razorpay webhook processing failed.");
      return res.status(500).send("Webhook processing failed");
    }
  });

  const cashfreeWebhook = onRequest(
    {
      serviceAccount: cashfreeRuntimeServiceAccount,
      secrets: [
        cashfreeAppId,
        cashfreeSecretKey,
        cashfreeEnv,
        cashfreeSandboxAppId,
        cashfreeSandboxSecretKey,
        cashfreeSandboxEnv
      ]
    },
    async (req, res) => {
      if (req.method !== "POST") return res.status(405).send("Method Not Allowed");
      const config = getCashfreeConfig();
      const rawBody = req.rawBody;
      const timestamp = req.get("x-webhook-timestamp") || "";
      const signature = req.get("x-webhook-signature") || "";
      if (
        !verifyCashfreeWebhookSignature(
          config.secret,
          rawBody,
          timestamp,
          signature
        )
      ) {
        return res.status(400).send("Invalid webhook signature");
      }

      const event = req.body || {};
      const eventType = event.type;
      const orderId = event.data && event.data.order && event.data.order.order_id;
      const eventPayment = event.data && event.data.payment;
      if (
        !orderId ||
        !eventPayment ||
        ![
          "PAYMENT_SUCCESS_WEBHOOK",
          "PAYMENT_FAILED_WEBHOOK",
          "PAYMENT_USER_DROPPED_WEBHOOK"
        ].includes(eventType)
      ) {
        return res.status(200).json({ status: "ignored" });
      }
      if (eventType !== "PAYMENT_SUCCESS_WEBHOOK") {
        return res.status(200).json({ status: "payment_not_successful" });
      }

      try {
        const orderSnapshots = await db.collectionGroup("payment_orders")
          .where("orderId", "==", orderId)
          .limit(2)
          .get();
        if (orderSnapshots.size !== 1) {
          return res.status(200).json({ status: "unmatched_order" });
        }
        const orderSnapshot = orderSnapshots.docs[0];
        const order = orderSnapshot.data() || {};
        const scope = resolvePaymentOrderScope(orderSnapshot);
        if (!scope) {
          return res.status(200).json({ status: "unmatched_order" });
        }
        if (
          order.provider !== "CASHFREE" ||
          !scope.projectId ||
          !scope.tenantId ||
          !scope.uid
        ) {
          return res.status(200).json({ status: "unmatched_order" });
        }

        const eventPaymentId = String(eventPayment.cf_payment_id || "");
        if (order.status === "PAID" && order.providerPaymentId === eventPaymentId) {
          return res.status(200).json({ status: "duplicate" });
        }
        if (order.status === "PAID" && order.providerPaymentId) {
          console.error("Cashfree reported another payment for an already-paid order.");
          return res.status(200).json({ status: "duplicate_payment" });
        }
        const result = await getCashfreePayment(order, eventPaymentId);
        if (!result.paid) {
          return res.status(500).send("Cashfree payment is not confirmed yet");
        }
        await activateVerifiedPayment(scope, order, result.payment);
        return res.status(200).json({ status: "ok" });
      } catch {
        console.error("Cashfree webhook processing failed.");
        return res.status(500).send("Webhook processing failed");
      }
    }
  );

  return {
    createRazorpayOrder,
    verifyRazorpayPayment,
    createCashfreeOrder,
    verifyCashfreePayment,
    manageTenantSubscription,
    getCurrentTenantEntitlement,
    setTenantAdminRole,
    razorpayWebhook,
    cashfreeWebhook
  };
}

module.exports = {
  resolvePaymentOrderScope,
  createTenantPaymentFunctions
};
