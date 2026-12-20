"use strict";

const crypto = require("crypto");
const registry = require("./app-registry.json");

const CENTRAL_IDENTITY_PROJECT_ID = registry.centralIdentityProjectId || "android-apps-001";
const CENTRAL_IDENTITY_SENTINEL = "central-identity";

const byId = new Map();
const legacyToCanonical = new Map();
for (const app of registry.apps) {
  byId.set(app.appId, app);
  legacyToCanonical.set(app.appId.toLowerCase(), app.appId);
  for (const legacy of app.legacyAppIds || []) {
    if (legacy) legacyToCanonical.set(String(legacy).toLowerCase(), app.appId);
  }
}

function canonicalAppId(rawAppId) {
  if (typeof rawAppId !== "string") return null;
  const trimmed = rawAppId.trim();
  if (!trimmed || trimmed.includes("/") || trimmed === "." || trimmed === "..") return null;
  return legacyToCanonical.get(trimmed.toLowerCase()) || null;
}

function getAppRecord(rawAppId) {
  const canonical = canonicalAppId(rawAppId);
  return canonical ? byId.get(canonical) || null : null;
}

function isCentralIdentityToken(context, projectId) {
  const token = context && context.auth && context.auth.token;
  if (!token) return false;
  const tenant = token.firebase && token.firebase.tenant;
  if (typeof tenant === "string" && tenant.trim()) return false;
  const aud = typeof token.aud === "string" ? token.aud.trim() : "";
  return aud === CENTRAL_IDENTITY_PROJECT_ID;
}

function resolveCentralScope(context, requestedAppId, projectId) {
  if (!context || !context.auth || !context.auth.uid) {
    return { ok: false, code: "unauthenticated", message: "Authentication required." };
  }
  if (!isCentralIdentityToken(context, projectId)) {
    return { ok: false, code: "not-central", message: "Not a central identity session." };
  }
  const app = getAppRecord(requestedAppId);
  if (!app) {
    return { ok: false, code: "permission-denied", message: "APP_ID is not in the central registry." };
  }
  const clientUid = context.auth.token && context.auth.token.clientUid;
  if (typeof clientUid === "string" && clientUid && clientUid !== context.auth.uid) {
    return { ok: false, code: "permission-denied", message: "Client-supplied UID is not accepted." };
  }
  return {
    ok: true,
    appId: app.appId,
    tenantId: CENTRAL_IDENTITY_SENTINEL,
    projectId,
    uid: context.auth.uid,
    identityMode: "central",
    dataProjectId: app.firebaseProjectId,
  };
}

function createCentralIdentityFunctions({ admin, db, onCall, HttpsError }) {
  const fieldValue = admin.firestore.FieldValue;

  function fail(code, message) {
    throw new HttpsError(code, message);
  }

  function requireAdmin(context) {
    const token = context && context.auth && context.auth.token;
    if (!context || !context.auth || !context.auth.uid) {
      fail("unauthenticated", "Authentication required.");
    }
    if (!token || token.admin !== true) {
      fail("permission-denied", "Admin authorization is required.");
    }
  }

  function projectIdFrom(context) {
    return (
      (admin.app().options && admin.app().options.projectId) ||
      (context.auth.token && context.auth.token.aud) ||
      ""
    );
  }

  const getMyAppEntitlement = onCall(async (request) => {
    const context = { auth: request.auth };
    const scope = resolveCentralScope(context, request.data && request.data.appId, projectIdFrom(context));
    if (!scope.ok) fail(scope.code === "unauthenticated" ? "unauthenticated" : "permission-denied", scope.message);
    const snap = await db.collection("examApps").doc(scope.appId)
      .collection("users").doc(scope.uid)
      .collection("subscription").doc("current").get();
    const data = snap.exists ? snap.data() || {} : null;
    if (data && data.appId && data.appId !== scope.appId) {
      fail("permission-denied", "Entitlement scope mismatch.");
    }
    return {
      appId: scope.appId,
      uid: scope.uid,
      entitlement: data,
    };
  });

  const adminGetUserEntitlements = onCall(async (request) => {
    const context = { auth: request.auth };
    requireAdmin(context);
    const data = request.data || {};
    const email = typeof data.email === "string" ? data.email.trim().toLowerCase() : "";
    const uid = typeof data.uid === "string" ? data.uid.trim() : "";
    if (!email && !uid) fail("invalid-argument", "email or uid is required.");
    if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
      fail("invalid-argument", "email is invalid.");
    }
    let userRecord;
    try {
      userRecord = email ? await admin.auth().getUserByEmail(email) : await admin.auth().getUser(uid);
    } catch (_) {
      fail("not-found", "No centralized Firebase user matches that email or UID.");
    }
    const requestedAppId = typeof data.appId === "string" ? data.appId.trim() : "";
    const apps = requestedAppId ? [getAppRecord(requestedAppId)].filter(Boolean) : registry.apps;
    if (requestedAppId && apps.length === 0) fail("permission-denied", "APP_ID is not in the central registry.");
    const entitlements = [];
    for (const app of apps) {
      const snap = await db.collection("examApps").doc(app.appId)
        .collection("users").doc(userRecord.uid)
        .collection("subscription").doc("current").get();
      if (snap.exists) {
        const record = snap.data() || {};
        if (record.appId === app.appId && (record.uid === userRecord.uid || record.userId === userRecord.uid)) {
          entitlements.push(record);
        }
      }
    }
    return {
      uid: userRecord.uid,
      email: userRecord.email || email,
      entitlements,
    };
  });

  const adminSetAppEntitlement = onCall(async (request) => {
    const context = { auth: request.auth };
    requireAdmin(context);
    const data = request.data || {};
    const app = getAppRecord(data.appId);
    if (!app) fail("permission-denied", "APP_ID is not in the central registry.");
    const targetUid = typeof data.targetUid === "string" ? data.targetUid.trim() : "";
    if (!targetUid || targetUid.includes("/")) fail("invalid-argument", "targetUid is required.");
    const action = typeof data.action === "string" ? data.action.trim().toUpperCase() : "";
    if (!["SUSPEND", "RESTORE", "GRANT", "REVOKE"].includes(action)) {
      fail("invalid-argument", "Unsupported entitlement action.");
    }
    try {
      await admin.auth().getUser(targetUid);
    } catch (_) {
      fail("not-found", "The target Firebase UID does not exist in the central identity project.");
    }
    const requestedPlanId = typeof data.planId === "string" ? data.planId.trim() : "";
    if (requestedPlanId && (requestedPlanId.includes("/") || requestedPlanId === "." || requestedPlanId === "..")) {
      fail("invalid-argument", "planId is invalid.");
    }

    let authoritativePlan = null;
    if (action === "GRANT" && requestedPlanId) {
      const planSnap = await db.collection("apps").doc(app.appId)
        .collection("subscription_plans").doc(requestedPlanId).get();
      if (!planSnap.exists) {
        fail("failed-precondition", "The selected subscription plan is unavailable for this exam app.");
      }
      const plan = planSnap.data() || {};
      const amountPaise = Number.isSafeInteger(plan.amountPaise)
        ? plan.amountPaise
        : Number.isSafeInteger(plan.priceRupees)
          ? plan.priceRupees * 100
          : Number.isSafeInteger(plan.price)
            ? plan.price * 100
            : 0;
      const planDays = Number.isInteger(plan.durationDays) ? plan.durationDays : 0;
      const targetAppIds = Array.isArray(plan.targetAppIds) ? plan.targetAppIds : [];
      if (targetAppIds.length > 0 && !targetAppIds.includes("ALL") && !targetAppIds.includes(app.appId)) {
        fail("permission-denied", "The selected subscription plan does not belong to this exam app.");
      }
      if (
        plan.isActive !== true ||
        plan.isSoftDeleted === true ||
        amountPaise <= 0 ||
        planDays <= 0 ||
        planDays > 3650
      ) {
        fail("failed-precondition", "The selected subscription plan is unavailable.");
      }
      authoritativePlan = {
        planId: requestedPlanId,
        planTitle: typeof plan.name === "string" && plan.name.trim() ? plan.name.trim() : requestedPlanId,
        amountRupees: Math.round(amountPaise / 100),
        currency: typeof plan.currency === "string" && plan.currency.trim() ? plan.currency.trim() : "INR",
        durationDays: planDays,
        features: Array.isArray(plan.features) ? plan.features : []
      };
      if (data.expectedPriceRupees !== undefined && data.expectedPriceRupees !== null && Number(data.expectedPriceRupees) !== authoritativePlan.amountRupees) {
        fail("failed-precondition", "Selected plan price does not match the authoritative app configuration.");
      }
      if (data.durationDays !== undefined && data.durationDays !== null && Number(data.durationDays) !== authoritativePlan.durationDays) {
        fail("failed-precondition", "Selected plan duration does not match the authoritative app configuration.");
      }
    }

    const ref = db.collection("examApps").doc(app.appId)
      .collection("users").doc(targetUid)
      .collection("subscription").doc("current");
    const auditRef = db.collection("examApps").doc(app.appId)
      .collection("auditLogs").doc(crypto.randomUUID());
    const now = Date.now();
    const durationDays = authoritativePlan ? authoritativePlan.durationDays : Number(data.durationDays);
    await db.runTransaction(async (tx) => {
      const currentSnap = await tx.get(ref);
      const current = currentSnap.exists ? currentSnap.data() || {} : {};
      if (current.appId && current.appId !== app.appId) {
        fail("permission-denied", "Refusing to modify another application's entitlement.");
      }
      if (current.uid && current.uid !== targetUid && current.userId && current.userId !== targetUid) {
        fail("permission-denied", "Refusing to modify another user's entitlement.");
      }
      let next = {
        ...current,
        appId: app.appId,
        uid: targetUid,
        userId: targetUid,
        identityMode: "central",
        firebaseAuthTenantId: CENTRAL_IDENTITY_SENTINEL,
        updatedAt: fieldValue.serverTimestamp(),
      };
      if (action === "SUSPEND") {
        next.status = "SUSPENDED";
        next.isSuspended = true;
        next.isProSubscribed = false;
      } else if (action === "RESTORE") {
        next.status = "ACTIVE";
        next.isSuspended = false;
        next.isProSubscribed = true;
        if (!next.expiresAt || Number(next.expiresAt) <= now) {
          const restoredExpiry = now + 30 * 24 * 60 * 60 * 1000;
          next.expiresAt = restoredExpiry;
          next.expiryTimestamp = restoredExpiry;
        }
      } else if (action === "REVOKE") {
        next.status = "CANCELLED";
        next.isSubscriptionCancelled = true;
        next.isProSubscribed = false;
        next.expiresAt = now;
        next.expiryTimestamp = now;
      } else {
        if (!Number.isInteger(durationDays) || durationDays < 1 || durationDays > 3650) {
          fail("invalid-argument", "durationDays is outside the allowed range.");
        }
        const expiry = now + durationDays * 24 * 60 * 60 * 1000;
        next.status = "ACTIVE";
        next.isSuspended = false;
        next.isSubscriptionCancelled = false;
        next.isProSubscribed = true;
        next.isVerified = true;
        next.isAdminGranted = true;
        next.startDate = now;
        next.expiresAt = expiry;
        next.expiryTimestamp = expiry;
        next.durationDays = durationDays;
        if (authoritativePlan) {
          next.planId = authoritativePlan.planId;
          next.planTitle = authoritativePlan.planTitle;
          next.amountRupees = authoritativePlan.amountRupees;
          next.currency = authoritativePlan.currency;
          next.features = authoritativePlan.features;
        } else {
          next.planTitle = typeof data.planTitle === "string" ? data.planTitle.trim() : "Admin grant";
        }
      }
      tx.set(ref, next, { merge: true });
      tx.set(auditRef, {
        action,
        appId: app.appId,
        targetUid,
        actorUid: context.auth.uid,
        planId: next.planId || "",
        planTitle: next.planTitle || "",
        amountRupees: Number(next.amountRupees) || 0,
        durationDays: Number(next.durationDays) || 0,
        at: now,
      });
    });
    return { appId: app.appId, targetUid, action };
  });

  return {
    getMyAppEntitlement,
    adminGetUserEntitlements,
    adminSetAppEntitlement,
  };
}

module.exports = {
  CENTRAL_IDENTITY_PROJECT_ID,
  CENTRAL_IDENTITY_SENTINEL,
  canonicalAppId,
  getAppRecord,
  isCentralIdentityToken,
  resolveCentralScope,
  createCentralIdentityFunctions,
};
