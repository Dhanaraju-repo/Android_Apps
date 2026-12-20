/**
 * Central identity authorization.
 * One Firebase UID, 270 APP_IDs, no per-app Auth tenants.
 * The authenticated UID always comes from the verified token subject.
 */
import registry from "./app-registry.json" with { type: "json" };

export const CENTRAL_IDENTITY_PROJECT_ID = registry.centralIdentityProjectId || "android-apps-001";
export const CENTRAL_IDENTITY_SENTINEL = "central-identity";
export const DATA_FIREBASE_PROJECTS = [
  "android-apps-001",
  "android-apps-002",
  "android-apps-003",
  "android-apps-004",
  "android-apps-005",
  "android-apps-006",
  "android-apps-007",
  "android-apps-008",
  "android-apps-009",
];

const PREMIUM_ACTIONS = new Set([
  "ACCESS_PREMIUM",
  "GET_STUDY_PDF",
  "GET_VOICE_TUTOR",
  "GET_PREMIUM_CONTENT",
]);

const KNOWN_ACTIONS = new Set([
  "GET_USER_PROGRESS",
  "GET_BOOKMARKS",
  "GET_SAVED_QUESTIONS",
  "GET_MOCK_TESTS",
  "GET_PERFORMANCE",
  "GET_LEARNING_HISTORY",
  "GET_SETTINGS",
  "GET_SUBSCRIPTION",
  "ACCESS_PREMIUM",
  "GET_STUDY_PDF",
  "GET_VOICE_TUTOR",
  "GET_PREMIUM_CONTENT",
]);

const byId = new Map();
const legacyToCanonical = new Map();

for (const app of registry.apps) {
  byId.set(app.appId, app);
  legacyToCanonical.set(app.appId.toLowerCase(), app.appId);
  for (const legacy of app.legacyAppIds || []) {
    if (legacy) legacyToCanonical.set(String(legacy).toLowerCase(), app.appId);
  }
}

export function canonicalAppId(rawAppId) {
  if (typeof rawAppId !== "string") return null;
  const trimmed = rawAppId.trim();
  if (!trimmed || trimmed.length > 80 || trimmed.includes("/") || trimmed.includes("\\")) return null;
  return legacyToCanonical.get(trimmed.toLowerCase()) || null;
}

export function getAppRecord(rawAppId) {
  const canonical = canonicalAppId(rawAppId);
  return canonical ? byId.get(canonical) || null : null;
}

export function listRegisteredAppIds() {
  return registry.apps.map((app) => app.appId);
}

export function isPremiumAction(action) {
  return PREMIUM_ACTIONS.has(action);
}

/**
 * @param {object} input
 * @param {object} input.claims verified Firebase ID token payload
 * @param {string} input.appId client-requested APP_ID, never a display name
 * @param {string} [input.clientUid] ignored as identity; rejected when it disagrees with the token
 * @param {string} input.action
 * @param {number} [input.nowSec]
 * @param {object|null} [input.entitlement] server-loaded entitlement for this app+uid only
 */
export function authorizeRequest({
  claims,
  appId,
  clientUid = "",
  action,
  nowSec = Math.floor(Date.now() / 1000),
  entitlement = null,
}) {
  if (!claims || typeof claims !== "object") {
    return deny(401, "AUTH_REQUIRED", "A verified Firebase ID token is required.");
  }
  if (claims.firebase?.sign_in_provider === "anonymous") {
    return deny(403, "ANONYMOUS_NOT_ALLOWED", "Anonymous sessions are not permitted.");
  }
  const uid = typeof claims.sub === "string" ? claims.sub.trim() : "";
  if (!uid || uid.length > 128) {
    return deny(401, "INVALID_SUBJECT", "Firebase UID must come from the verified token.");
  }
  if (typeof claims.exp !== "number" || claims.exp <= nowSec) {
    return deny(401, "TOKEN_EXPIRED", "Firebase session expired. Please sign in again.");
  }
  const audience = typeof claims.aud === "string" ? claims.aud.trim() : "";
  if (!audience || !DATA_FIREBASE_PROJECTS.includes(audience) && audience !== CENTRAL_IDENTITY_PROJECT_ID) {
    return deny(401, "INVALID_AUDIENCE", "Firebase token audience is not a trusted project.");
  }
  const expectedIssuer = `https://securetoken.google.com/${audience}`;
  if (claims.iss !== expectedIssuer) {
    return deny(401, "INVALID_ISSUER", "Firebase token issuer does not match the audience.");
  }
  if (typeof clientUid === "string" && clientUid.trim() && clientUid.trim() !== uid) {
    return deny(403, "UID_MISMATCH", "Client-supplied UID cannot override the verified Firebase UID.");
  }

  const app = getAppRecord(appId);
  if (!app) {
    return deny(403, "UNKNOWN_APP", "APP_ID is not in the central registry.");
  }
  const normalizedAction = typeof action === "string" ? action.trim().toUpperCase() : "";
  if (!KNOWN_ACTIONS.has(normalizedAction)) {
    return deny(400, "UNKNOWN_ACTION", "Unsupported authorization action.");
  }

  const tokenTenant = typeof claims.firebase?.tenant === "string" ? claims.firebase.tenant.trim() : "";
  const centralSession = !tokenTenant && audience === CENTRAL_IDENTITY_PROJECT_ID;
  if (!centralSession) {
    if (!tokenTenant || tokenTenant !== app.legacyFirebaseAuthTenantId) {
      return deny(403, "APP_MISMATCH", "This session is not authorized for the requested application.");
    }
    if (app.firebaseProjectId && audience !== app.firebaseProjectId && audience !== CENTRAL_IDENTITY_PROJECT_ID) {
      return deny(403, "PROJECT_MISMATCH", "Token project does not own the requested application.");
    }
  }

  const subscription = evaluateEntitlement(entitlement, app.appId, uid, nowSec * 1000);
  if (isPremiumAction(normalizedAction) && !subscription.active) {
    return {
      ok: false,
      httpStatus: 403,
      code: subscription.code,
      message: subscription.message,
      uid,
      appId: app.appId,
      identityMode: centralSession ? "central" : "legacy-tenant",
      subscription,
    };
  }

  return {
    ok: true,
    httpStatus: 200,
    code: "AUTHORIZED",
    message: "Authorized for this application only.",
    uid,
    appId: app.appId,
    dataProjectId: app.firebaseProjectId,
    identityMode: centralSession ? "central" : "legacy-tenant",
    subscription,
  };
}

export function evaluateEntitlement(entitlement, appId, uid, nowMs = Date.now()) {
  if (!entitlement || typeof entitlement !== "object") {
    return { active: false, code: "NOT_PURCHASED", message: "This exam app has not been purchased." };
  }
  if (entitlement.appId !== appId || (entitlement.uid || entitlement.userId) !== uid) {
    return { active: false, code: "APP_SCOPE_MISMATCH", message: "Entitlement belongs to a different application or user." };
  }
  if (entitlement.status === "SUSPENDED" || entitlement.isSuspended === true) {
    return { active: false, code: "SUSPENDED", message: "Access to this exam app is suspended." };
  }
  if (entitlement.isSubscriptionCancelled === true || entitlement.status === "CANCELLED") {
    return { active: false, code: "SUBSCRIPTION_CANCELLED", message: "This exam app subscription is cancelled." };
  }
  const expiresAt = Number(entitlement.expiresAt || entitlement.expiryTimestamp || 0);
  const activeFlag = entitlement.isProSubscribed === true || entitlement.status === "ACTIVE";
  if (activeFlag && expiresAt > nowMs) {
    return { active: true, code: "ACTIVE", message: "Subscription is active for this exam app only.", expiresAt };
  }
  if (activeFlag && expiresAt > 0 && expiresAt <= nowMs) {
    return { active: false, code: "SUBSCRIPTION_EXPIRED", message: "This exam app subscription has expired." };
  }
  return { active: false, code: "NOT_PURCHASED", message: "This exam app has not been purchased." };
}

export function paymentMayActivate({
  orderAppId,
  requestedAppId,
  orderUid,
  tokenUid,
  paymentId,
  processedPaymentIds,
  paymentStatus,
}) {
  const canonical = canonicalAppId(requestedAppId);
  if (!canonical || canonical !== orderAppId) {
    return { ok: false, code: "APP_MISMATCH" };
  }
  if (!tokenUid || tokenUid !== orderUid) {
    return { ok: false, code: "UID_MISMATCH" };
  }
  if (paymentStatus !== "captured" && paymentStatus !== "PAID") {
    return { ok: false, code: "UNVERIFIED_PAYMENT" };
  }
  if (!paymentId || (processedPaymentIds instanceof Set && processedPaymentIds.has(paymentId))) {
    return { ok: false, code: "DUPLICATE_PAYMENT" };
  }
  return { ok: true, code: "ACTIVATE", appId: canonical, uid: tokenUid };
}

function deny(httpStatus, code, message) {
  return { ok: false, httpStatus, code, message, uid: null, appId: null };
}
