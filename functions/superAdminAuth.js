"use strict";

const FUNCTIONS_REGION = "us-central1";
const AUTHORIZED_ADMIN_TENANT_ID = (process.env.ADMIN_TENANT_ID || "").trim();

const SUPER_ADMIN_EMAILS = new Set([
  "sobhadhanaraju2@gmail.com"
]);

// Client payloads may only carry optional appId; never allow clients to submit
// role, claim, identity, or tenant override fields.
const FORBIDDEN_CLIENT_KEYS = new Set([
  "admin",
  "superAdmin",
  "role",
  "roles",
  "claims",
  "customClaims",
  "allowedApps",
  "allowedTenants",
  "uid",
  "targetUid",
  "tenantId",
  "email"
]);

function normalizeEmail(value) {
  return typeof value === "string" ? value.trim().toLowerCase() : "";
}

function normalizeTenantId(token) {
  return token &&
    token.firebase &&
    typeof token.firebase.tenant === "string"
    ? token.firebase.tenant.trim()
    : "";
}

function cleanOptionalAppId(value) {
  if (value === undefined || value === null || value === "") return "";
  const id = typeof value === "string" ? value.trim() : "";
  if (!id || id.includes("/") || id === "." || id === "..") {
    return null;
  }
  return id;
}

function isAuthorizedSuperAdminToken(token, options = {}) {
  if (!token || typeof token !== "object") return false;
  const normalizedEmail = normalizeEmail(token.email);
  const expectedUid = String(
    options.expectedUid ||
    process.env.ADMIN_UID ||
    ""
  ).trim();
  const expectedTenantId = String(
    options.expectedTenantId ||
    process.env.ADMIN_TENANT_ID ||
    ""
  ).trim();
  const expectedProjectId = String(
    options.expectedProjectId ||
    process.env.GCLOUD_PROJECT ||
    process.env.GOOGLE_CLOUD_PROJECT ||
    ""
  ).trim();
  const tokenTenantId = normalizeTenantId(token);
  const tokenProjectId = String(token.aud || "").trim();
  if (
    token.admin !== true ||
    token.superAdmin !== true ||
    token.email_verified !== true ||
    !SUPER_ADMIN_EMAILS.has(normalizedEmail)
  ) return false;
  if (expectedUid && token.sub !== expectedUid) return false;
  if (expectedTenantId && tokenTenantId !== expectedTenantId) return false;
  if (expectedProjectId && tokenProjectId && tokenProjectId !== expectedProjectId) return false;
  return true;
}

function resolveProjectId(app, token) {
  const fromApp =
    app &&
    app.options &&
    app.options.projectId;
  if (typeof fromApp === "string" && fromApp.trim()) {
    return fromApp.trim();
  }

  const fromEnv = process.env.GCLOUD_PROJECT || process.env.GOOGLE_CLOUD_PROJECT;
  if (typeof fromEnv === "string" && fromEnv.trim()) {
    return fromEnv.trim();
  }
  if (typeof process.env.FIREBASE_CONFIG === "string" && process.env.FIREBASE_CONFIG.trim()) {
    try {
      const parsed = JSON.parse(process.env.FIREBASE_CONFIG);
      if (typeof parsed.projectId === "string" && parsed.projectId.trim()) {
        return parsed.projectId.trim();
      }
    } catch (_) {
      // Ignore malformed FIREBASE_CONFIG and fall back to verified token audience.
    }
  }
  if (token && typeof token.aud === "string" && token.aud.trim()) {
    return token.aud.trim();
  }
  return "";
}

function createSuperAdminAuthFunctions({
  app,
  auth,
  db,
  onCall,
  HttpsError,
  tenantAuthProvider
}) {
  function fail(code, message) {
    throw new HttpsError(code, message);
  }

  function authForTenant(tenantId) {
    if (typeof tenantAuthProvider === "function") {
      return tenantAuthProvider(tenantId);
    }
    return auth.tenantManager().authForTenant(tenantId);
  }

  const syncSuperAdminClaims = onCall(
    {
      region: FUNCTIONS_REGION,
      invoker: "public",
      maxInstances: 20
    },
    async (request) => {
      const auth = request && request.auth;
      if (!auth || !auth.uid || typeof auth.uid !== "string" || !auth.uid.trim()) {
        fail("unauthenticated", "Authentication required.");
      }

      const rawData = request && request.data;
      if (rawData !== undefined && rawData !== null && (typeof rawData !== "object" || Array.isArray(rawData))) {
        fail("invalid-argument", "Request payload must be an object.");
      }
      const data = rawData || {};
      for (const key of Object.keys(data)) {
        if (FORBIDDEN_CLIENT_KEYS.has(key)) {
          fail(
            "permission-denied",
            "Clients cannot supply role, claim, or identity parameters."
          );
        }
      }

      const token = auth.token || {};
      const tenantId = token.firebase && typeof token.firebase.tenant === "string"
        ? token.firebase.tenant.trim()
        : "";
      if (!tenantId || tenantId !== AUTHORIZED_ADMIN_TENANT_ID) {
        fail("permission-denied", "An authorized primary admin tenant Firebase session is required.");
      }

      const projectId = resolveProjectId(app, token);
      const tokenAudience = typeof token.aud === "string" ? token.aud.trim() : "";
      if (projectId && tokenAudience && tokenAudience !== projectId) {
        fail(
          "permission-denied",
          "The signed-in Firebase ID token belongs to a different Firebase project."
        );
      }

      const tokenEmail = normalizeEmail(token.email);
      if (token.email_verified !== true || !SUPER_ADMIN_EMAILS.has(tokenEmail)) {
        fail(
          "permission-denied",
          "This account is not authorized for Super Admin custom claims."
        );
      }
      const authorizedUid = String(process.env.ADMIN_UID || "").trim();
      if (authorizedUid && auth.uid !== authorizedUid) {
        fail("permission-denied", "This Firebase UID is not authorized for Super Admin access.");
      }

      const appId = cleanOptionalAppId(data.appId);
      if (appId === null) {
        fail("invalid-argument", "appId must be a valid single path segment.");
      }

      if (appId && db) {
        let configSnapshot = null;
        try {
          configSnapshot = await db.collection("tenant_auth_configs").doc(appId).get();
        } catch (lookupError) {
          console.error(
            "tenant_auth_configs lookup failed in syncSuperAdminClaims:",
            lookupError && lookupError.message
          );
          fail("unavailable", "Unable to verify app tenant configuration.");
        }
        if (configSnapshot && configSnapshot.exists) {
          const config = configSnapshot.data() || {};
          if (
            config.internalAppTenantId !== appId ||
            (projectId && config.firebaseProjectId !== projectId) ||
            config.firebaseAuthTenantId !== tenantId ||
            config.isTenantAuthEnabled === false ||
            config.isIdentityPlatformEnabled === false
          ) {
            fail(
              "permission-denied",
              "The signed-in Firebase tenant and project do not match this app configuration."
            );
          }
        }
      }

      const tenantAuth = authForTenant(tenantId);
      let targetUser;
      try {
        targetUser = await tenantAuth.getUser(auth.uid);
      } catch (error) {
        fail("not-found", "The signed-in Firebase user was not found in this tenant.");
      }

      const recordEmail = normalizeEmail(targetUser.email);
      const recordTenantId = typeof targetUser.tenantId === "string" ? targetUser.tenantId.trim() : "";
      if (
        targetUser.uid !== auth.uid ||
        (recordTenantId && recordTenantId !== tenantId) ||
        targetUser.disabled === true ||
        targetUser.emailVerified !== true ||
        recordEmail !== tokenEmail ||
        !SUPER_ADMIN_EMAILS.has(recordEmail)
      ) {
        fail(
          "permission-denied",
          "Verified Super Admin identity validation failed for this Firebase user."
        );
      }

      const existingClaims = (targetUser.customClaims && typeof targetUser.customClaims === "object")
        ? { ...targetUser.customClaims }
        : {};
      const hasWildcardApps = Array.isArray(existingClaims.allowedApps) && existingClaims.allowedApps.includes("*");
      const hasWildcardTenants = Array.isArray(existingClaims.allowedTenants) && existingClaims.allowedTenants.includes("*");
      const needsUpdate =
        existingClaims.admin !== true ||
        existingClaims.superAdmin !== true ||
        !hasWildcardApps ||
        !hasWildcardTenants;

      if (needsUpdate) {
        const updatedClaims = {
          ...existingClaims,
          admin: true,
          superAdmin: true,
          allowedApps: ["*"],
          allowedTenants: ["*"]
        };
        await tenantAuth.setCustomUserClaims(auth.uid, updatedClaims);
      }

      return {
        success: true,
        uid: auth.uid,
        email: tokenEmail,
        tenantId,
        projectId: projectId || null,
        appId: appId || null,
        region: FUNCTIONS_REGION,
        admin: true,
        superAdmin: true,
        claimsUpdated: needsUpdate
      };
    }
  );

  return {
    syncSuperAdminClaims
  };
}

module.exports = {
  FUNCTIONS_REGION,
  SUPER_ADMIN_EMAILS,
  FORBIDDEN_CLIENT_KEYS,
  normalizeEmail,
  normalizeTenantId,
  isAuthorizedSuperAdminToken,
  resolveProjectId,
  createSuperAdminAuthFunctions
};
