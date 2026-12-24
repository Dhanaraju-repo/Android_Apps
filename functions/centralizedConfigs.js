"use strict";

const crypto = require("crypto");
const {
  FUNCTIONS_REGION,
  SUPER_ADMIN_EMAILS,
  normalizeEmail
} = require("./superAdminAuth");

const AUTHORIZED_ADMIN_TENANT_ID = (
  process.env.ADMIN_TENANT_ID || "APPSC-Group-2-ll5o9"
).trim();

const ALLOWED_SERVICE_CATEGORIES = new Set([
  "API_KEYS",
  "OAUTH_CLIENT",
  "FIREBASE",
  "PAYMENT_GATEWAY",
  "CLOUDFLARE_WORKER",
  "CDN",
  "DATABASE",
  "THIRD_PARTY"
]);

const ALLOWED_ENVIRONMENTS = new Set([
  "PRODUCTION",
  "STAGING",
  "SANDBOX"
]);

const PROHIBITED_CREDENTIAL_PATTERNS = [
  /KEYSTORE/i,
  /\.JKS\b/i,
  /\bJKS\b/i,
  /PKCS12/i,
  /SIGNING[_\s-]?KEY/i,
  /KEY[_\s-]?ALIAS[_\s-]?PASSWORD/i,
  /STORE[_\s-]?PASSWORD/i,
  /FIREBASE[_\s-]?ADMIN/i,
  /SERVICE[_\s-]?ACCOUNT/i,
  /GOOGLE[_\s-]?APPLICATION[_\s-]?CREDENTIALS/i,
  /-----BEGIN [A-Z ]*PRIVATE KEY-----/i,
  /"type"\s*:\s*"service_account"/i
];

function normalizeAuditLogLimit(value) {
  if (
    (typeof value !== "number" && typeof value !== "string") ||
    (typeof value === "string" && !value.trim())
  ) {
    return 40;
  }

  const parsed = Number(value);
  if (!Number.isSafeInteger(parsed) || parsed < 1) {
    return 40;
  }
  return Math.min(100, parsed);
}

function assertSafeKeyMaterial(label, value) {
  const text = typeof value === "string" ? value : JSON.stringify(value || "");
  if (!text) return;
  for (const pattern of PROHIBITED_CREDENTIAL_PATTERNS) {
    if (pattern.test(text)) {
      const err = new Error(
        `Security policy violation in ${label}: Android signing keys/keystores and Firebase Admin service-account credentials must stay in CI/CD or Google Secret Manager and are strictly prohibited here.`
      );
      err.code = "permission-denied";
      throw err;
    }
  }
}

function cleanSingleSegmentId(value, label) {
  const id = typeof value === "string" ? value.trim() : "";
  if (!id || id.includes("/") || id === "." || id === ".." || id.length > 128) {
    throw new Error(`${label} is required and must be a single valid identifier (<= 128 chars).`);
  }
  return id;
}

function sanitizeConfigSettings(rawSettings) {
  if (rawSettings === undefined || rawSettings === null) return {};
  if (typeof rawSettings !== "object" || Array.isArray(rawSettings)) {
    throw new Error("configSettings must be a key-value map.");
  }
  const clean = {};
  for (const [k, v] of Object.entries(rawSettings)) {
    const key = String(k || "").trim().slice(0, 64);
    if (!key) continue;
    assertSafeKeyMaterial(`configSettings.${key}`, key);
    const val = v === null || v === undefined ? "" : String(v).trim().slice(0, 1024);
    assertSafeKeyMaterial(`configSettings.${key}`, val);
    // Do not allow raw secret fields in plain metadata map
    if (/secret|password|private|token/i.test(key)) {
      throw new Error(
        `Sensitive field '${key}' must be submitted via secretValue so it is encrypted and masked.`
      );
    }
    clean[key] = val;
  }
  return clean;
}

function maskSecretValue(raw) {
  const value = typeof raw === "string" ? raw.trim() : "";
  if (!value) return "";
  if (value.length <= 6) {
    return "•".repeat(Math.max(4, value.length));
  }
  if (value.length <= 12) {
    return `${value.slice(0, 2)}${"•".repeat(value.length - 4)}${value.slice(-2)}`;
  }
  return `${value.slice(0, 4)}${"•".repeat(8)}${value.slice(-4)}`;
}

function deriveEncryptionKey(rawMasterKey) {
  const trimmed = typeof rawMasterKey === "string" ? rawMasterKey.trim() : "";
  if (!trimmed || trimmed.length < 16) {
    return null;
  }
  return crypto.createHash("sha256").update(trimmed, "utf8").digest();
}

function encryptSecret(plainText, rawMasterKey) {
  const key = deriveEncryptionKey(rawMasterKey);
  if (!key) {
    const err = new Error(
      "CONFIG_ENCRYPTION_MASTER_KEY (>= 16 chars) is not configured in Firebase Functions Secrets."
    );
    err.code = "failed-precondition";
    throw err;
  }
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
  const encrypted = Buffer.concat([
    cipher.update(plainText, "utf8"),
    cipher.final()
  ]);
  const authTag = cipher.getAuthTag();
  return {
    algorithm: "aes-256-gcm",
    keyVersion: 1,
    iv: iv.toString("base64"),
    authTag: authTag.toString("base64"),
    ciphertext: encrypted.toString("base64")
  };
}

function decryptSecret(record, rawMasterKey) {
  const key = deriveEncryptionKey(rawMasterKey);
  if (!key) {
    const err = new Error(
      "CONFIG_ENCRYPTION_MASTER_KEY (>= 16 chars) is not configured in Firebase Functions Secrets."
    );
    err.code = "failed-precondition";
    throw err;
  }
  const iv = Buffer.from(String(record.iv || ""), "base64");
  const authTag = Buffer.from(String(record.authTag || ""), "base64");
  const ciphertext = Buffer.from(String(record.ciphertext || ""), "base64");
  const decipher = crypto.createDecipheriv("aes-256-gcm", key, iv);
  decipher.setAuthTag(authTag);
  const decrypted = Buffer.concat([decipher.update(ciphertext), decipher.final()]);
  return decrypted.toString("utf8");
}

function validateConfigEntry(entry) {
  const category = String(entry.serviceCategory || "").toUpperCase();
  const environment = String(entry.environment || "PRODUCTION").toUpperCase();
  const providerName = String(entry.providerName || "").trim();
  const keyIdentifier = String(entry.keyIdentifier || "").trim();
  const endpointUrl = String(entry.endpointUrl || "").trim();
  const settings = entry.configSettings || {};

  const issues = [];
  if (!ALLOWED_SERVICE_CATEGORIES.has(category)) {
    issues.push(`Unsupported serviceCategory '${category}'.`);
  }
  if (!ALLOWED_ENVIRONMENTS.has(environment)) {
    issues.push(`Unsupported environment '${environment}'.`);
  }
  if (!providerName) {
    issues.push("Provider name is required.");
  }

  if (endpointUrl) {
    let parsedUrl = null;
    try {
      parsedUrl = new URL(endpointUrl);
    } catch (_) {
      issues.push("Endpoint URL is malformed.");
    }
    if (parsedUrl && parsedUrl.protocol !== "https:") {
      issues.push("Endpoint URL must use HTTPS.");
    }
  }

  if (category === "OAUTH_CLIENT" && keyIdentifier && !keyIdentifier.endsWith(".apps.googleusercontent.com")) {
    issues.push("OAuth Client ID typically ends with '.apps.googleusercontent.com'.");
  }
  if (category === "PAYMENT_GATEWAY" && providerName.toLowerCase().includes("razorpay") && keyIdentifier) {
    if (environment === "PRODUCTION" && keyIdentifier.startsWith("rzp_test_")) {
      issues.push("Test Razorpay key ('rzp_test_') is configured under PRODUCTION environment.");
    } else if (environment !== "PRODUCTION" && keyIdentifier.startsWith("rzp_live_")) {
      issues.push("Live Razorpay key ('rzp_live_') should not be used in non-production environments.");
    } else if (!keyIdentifier.startsWith("rzp_live_") && !keyIdentifier.startsWith("rzp_test_")) {
      issues.push("Razorpay keyIdentifier must start with 'rzp_live_' or 'rzp_test_'.");
    }
  }
  if ((category === "CDN" || category === "CLOUDFLARE_WORKER") && !endpointUrl && !settings.workerUrl && !settings.cdnBaseUrl) {
    issues.push(`${category} requires a valid HTTPS endpointUrl / workerUrl / cdnBaseUrl.`);
  }
  if (category === "FIREBASE" && keyIdentifier && !keyIdentifier.startsWith("AIza") && !settings.projectId) {
    issues.push("Firebase configuration should specify a Firebase Web API Key ('AIza...') or projectId.");
  }
  if (category === "DATABASE" && endpointUrl && /password=|@.+:.+@/i.test(endpointUrl)) {
    issues.push("Database URI in metadata must not embed inline credentials; store credentials in secretValue.");
  }

  if (issues.length > 0) {
    return {
      status: "INVALID",
      message: issues.join(" ")
    };
  }
  return {
    status: "VALID",
    message: `Validated ${category} configuration for ${environment}.`
  };
}

function createCentralizedConfigFunctions({
  db,
  onCall,
  HttpsError,
  encryptionMasterKeySecret
}) {
  function fail(code, message) {
    throw new HttpsError(code, message);
  }

  function resolveMasterKey() {
    if (encryptionMasterKeySecret && typeof encryptionMasterKeySecret.value === "function") {
      try {
        const val = encryptionMasterKeySecret.value();
        if (typeof val === "string" && val.trim()) return val.trim();
      } catch (_) {
        // Fallback to process.env during local/unit testing.
      }
    }
    return (process.env.CONFIG_ENCRYPTION_MASTER_KEY || "").trim();
  }

  function requireSuperAdmin(request) {
    const auth = request && request.auth;
    if (!auth || !auth.uid || typeof auth.uid !== "string") {
      fail("unauthenticated", "Authentication is required.");
    }
    const token = auth.token || {};
    const tenantId = token.firebase && typeof token.firebase.tenant === "string"
      ? token.firebase.tenant.trim()
      : "";
    if (!tenantId || tenantId !== AUTHORIZED_ADMIN_TENANT_ID) {
      fail("permission-denied", "Authorized Admin tenant session is required.");
    }
    const email = normalizeEmail(token.email);
    const hasAllowlistedEmail = token.email_verified === true && SUPER_ADMIN_EMAILS.has(email);
    const hasSuperClaim = token.admin === true && token.superAdmin === true;
    if (!hasAllowlistedEmail && !hasSuperClaim) {
      fail("permission-denied", "Super Admin privileges are required to manage centralized configurations.");
    }
    return {
      uid: auth.uid,
      email: email || token.email || auth.uid,
      tenantId
    };
  }

  async function writeAuditLog({
    configId,
    appId,
    serviceCategory,
    environment,
    action,
    summary,
    adminActor
  }) {
    const logRef = db.collection("config_audit_logs").doc();
    const now = Date.now();
    const record = {
      logId: logRef.id,
      configId,
      appId,
      serviceCategory,
      environment,
      action,
      summary: String(summary || "").slice(0, 500),
      adminUid: adminActor.uid,
      adminEmail: adminActor.email,
      tenantId: adminActor.tenantId,
      timestampMs: now,
      timestampIso: new Date(now).toISOString()
    };
    await logRef.set(record);
    return record;
  }

  function toPublicMetadata(docData) {
    return {
      configId: docData.configId || "",
      appId: docData.appId || "",
      appDisplayName: docData.appDisplayName || docData.appId || "",
      serviceCategory: docData.serviceCategory || "THIRD_PARTY",
      environment: docData.environment || "PRODUCTION",
      providerName: docData.providerName || "",
      keyIdentifier: docData.keyIdentifier || "",
      endpointUrl: docData.endpointUrl || "",
      configSettings: docData.configSettings || {},
      maskedValue: docData.maskedValue || "",
      hasSecret: docData.hasSecret === true,
      isActive: docData.isActive !== false,
      validationStatus: docData.validationStatus || "PENDING",
      validationMessage: docData.validationMessage || "",
      lastValidatedAtMs: Number(docData.lastValidatedAtMs || 0),
      usageCount: Number(docData.usageCount || 0),
      lastUsedAtMs: Number(docData.lastUsedAtMs || 0),
      createdAtMs: Number(docData.createdAtMs || 0),
      updatedAtMs: Number(docData.updatedAtMs || 0),
      updatedByUid: docData.updatedByUid || "",
      updatedByEmail: docData.updatedByEmail || ""
    };
  }

  const secretOptions = encryptionMasterKeySecret
    ? { region: FUNCTIONS_REGION, secrets: [encryptionMasterKeySecret] }
    : { region: FUNCTIONS_REGION };

  const listCentralizedConfigs = onCall(
    { region: FUNCTIONS_REGION },
    async (request) => {
      requireSuperAdmin(request);
      const data = (request && request.data) || {};
      const filterAppId = typeof data.appId === "string" ? data.appId.trim() : "";
      const filterCategory = typeof data.serviceCategory === "string" ? data.serviceCategory.trim().toUpperCase() : "";
      const filterEnv = typeof data.environment === "string" ? data.environment.trim().toUpperCase() : "";
      const includeInactive = data.includeInactive !== false;

      let queryRef = db.collection("app_service_configs");
      if (filterAppId && filterAppId !== "ALL") {
        queryRef = queryRef.where("appId", "==", filterAppId);
      }
      const snapshot = await queryRef.get();
      const items = snapshot.docs
        .map((doc) => toPublicMetadata(doc.data() || {}))
        .filter((item) => {
          if (filterCategory && filterCategory !== "ALL" && item.serviceCategory !== filterCategory) return false;
          if (filterEnv && filterEnv !== "ALL" && item.environment !== filterEnv) return false;
          if (!includeInactive && !item.isActive) return false;
          return true;
        })
        .sort((a, b) => b.updatedAtMs - a.updatedAtMs);

      return {
        success: true,
        configs: items,
        totalCount: items.length
      };
    }
  );

  const upsertCentralizedConfig = onCall(
    secretOptions,
    async (request) => {
      const actor = requireSuperAdmin(request);
      const data = (request && request.data) || {};

      let appId;
      let serviceCategory;
      let environment;
      let providerName;
      let keyIdentifier;
      let endpointUrl;
      let configSettings;
      let configId;

      try {
        appId = cleanSingleSegmentId(data.appId, "appId");
        serviceCategory = String(data.serviceCategory || "").trim().toUpperCase();
        if (!ALLOWED_SERVICE_CATEGORIES.has(serviceCategory)) {
          throw new Error(`Unsupported serviceCategory '${serviceCategory}'.`);
        }
        environment = String(data.environment || "PRODUCTION").trim().toUpperCase();
        if (!ALLOWED_ENVIRONMENTS.has(environment)) {
          throw new Error(`Unsupported environment '${environment}'.`);
        }
        providerName = String(data.providerName || "").trim().slice(0, 120);
        if (!providerName) throw new Error("providerName is required.");
        keyIdentifier = String(data.keyIdentifier || "").trim().slice(0, 256);
        endpointUrl = String(data.endpointUrl || "").trim().slice(0, 512);
        configSettings = sanitizeConfigSettings(data.configSettings);

        assertSafeKeyMaterial("providerName", providerName);
        assertSafeKeyMaterial("keyIdentifier", keyIdentifier);
        assertSafeKeyMaterial("endpointUrl", endpointUrl);
        if (typeof data.secretValue === "string" && data.secretValue.trim()) {
          assertSafeKeyMaterial("secretValue", data.secretValue);
        }

        const requestedId = typeof data.configId === "string" && data.configId.trim()
          ? cleanSingleSegmentId(data.configId, "configId")
          : `cfg_${crypto.createHash("sha256")
            .update([appId, serviceCategory, environment, providerName.toLowerCase(), keyIdentifier].join("|"))
            .digest("hex")
            .slice(0, 28)}`;
        configId = requestedId;
      } catch (err) {
        fail(err.code === "permission-denied" ? "permission-denied" : "invalid-argument", err.message);
      }

      const configRef = db.collection("app_service_configs").doc(configId);
      const secretRef = db.collection("app_service_secrets").doc(configId);
      const existingSnap = await configRef.get();
      const existing = existingSnap.exists ? (existingSnap.data() || {}) : null;
      const now = Date.now();

      const rawSecret = typeof data.secretValue === "string" ? data.secretValue.trim() : "";
      const hasNewSecret = rawSecret.length > 0;
      let maskedValue = existing ? (existing.maskedValue || "") : "";
      let hasSecret = existing ? (existing.hasSecret === true) : false;

      if (hasNewSecret) {
        let encrypted;
        try {
          encrypted = encryptSecret(rawSecret, resolveMasterKey());
        } catch (encErr) {
          fail(encErr.code || "failed-precondition", encErr.message);
        }
        maskedValue = maskSecretValue(rawSecret);
        hasSecret = true;
        await secretRef.set({
          configId,
          appId,
          serviceCategory,
          environment,
          ...encrypted,
          updatedAtMs: now,
          updatedByUid: actor.uid,
          updatedByEmail: actor.email
        });
      }

      const validation = validateConfigEntry({
        serviceCategory,
        environment,
        providerName,
        keyIdentifier,
        endpointUrl,
        configSettings
      });

      const record = {
        configId,
        appId,
        appDisplayName: String(data.appDisplayName || (existing && existing.appDisplayName) || appId).trim().slice(0, 140),
        serviceCategory,
        environment,
        providerName,
        keyIdentifier,
        endpointUrl,
        configSettings,
        maskedValue,
        hasSecret,
        isActive: data.isActive !== undefined ? Boolean(data.isActive) : (existing ? existing.isActive !== false : true),
        validationStatus: validation.status,
        validationMessage: validation.message,
        lastValidatedAtMs: now,
        usageCount: existing ? Number(existing.usageCount || 0) : 0,
        lastUsedAtMs: existing ? Number(existing.lastUsedAtMs || 0) : 0,
        createdAtMs: existing ? Number(existing.createdAtMs || now) : now,
        updatedAtMs: now,
        updatedByUid: actor.uid,
        updatedByEmail: actor.email
      };

      await configRef.set(record);
      const action = existing ? (hasNewSecret ? "ROTATE_SECRET" : "UPDATE") : "CREATE";
      await writeAuditLog({
        configId,
        appId,
        serviceCategory,
        environment,
        action,
        summary: `${action} ${providerName} (${environment})${hasNewSecret ? " with rotated encrypted secret" : ""}`,
        adminActor: actor
      });

      return {
        success: true,
        config: toPublicMetadata(record)
      };
    }
  );

  const revealCentralizedConfigSecret = onCall(
    secretOptions,
    async (request) => {
      const actor = requireSuperAdmin(request);
      const data = (request && request.data) || {};
      let configId;
      try {
        configId = cleanSingleSegmentId(data.configId, "configId");
      } catch (err) {
        fail("invalid-argument", err.message);
      }
      const reason = typeof data.reason === "string" ? data.reason.trim() : "";
      if (reason.length < 4) {
        fail("invalid-argument", "A short audit reason (>= 4 characters) is required to view a secret.");
      }

      const [configSnap, secretSnap] = await Promise.all([
        db.collection("app_service_configs").doc(configId).get(),
        db.collection("app_service_secrets").doc(configId).get()
      ]);
      if (!configSnap.exists) {
        fail("not-found", "Configuration record was not found.");
      }
      const cfg = configSnap.data() || {};
      if (!secretSnap.exists) {
        fail("not-found", "No encrypted secret is stored for this configuration.");
      }

      let plainText;
      try {
        plainText = decryptSecret(secretSnap.data() || {}, resolveMasterKey());
      } catch (err) {
        fail(err.code || "failed-precondition", err.message);
      }

      await writeAuditLog({
        configId,
        appId: cfg.appId || "",
        serviceCategory: cfg.serviceCategory || "",
        environment: cfg.environment || "",
        action: "REVEAL_SECRET",
        summary: `Authorized secret reveal (${reason.slice(0, 120)})`,
        adminActor: actor
      });

      return {
        success: true,
        configId,
        secretValue: plainText
      };
    }
  );

  const validateCentralizedConfig = onCall(
    { region: FUNCTIONS_REGION },
    async (request) => {
      const actor = requireSuperAdmin(request);
      const data = (request && request.data) || {};
      let configId;
      try {
        configId = cleanSingleSegmentId(data.configId, "configId");
      } catch (err) {
        fail("invalid-argument", err.message);
      }

      const configRef = db.collection("app_service_configs").doc(configId);
      const snap = await configRef.get();
      if (!snap.exists) fail("not-found", "Configuration record was not found.");
      const cfg = snap.data() || {};
      const result = validateConfigEntry(cfg);
      const now = Date.now();
      await configRef.set({
        validationStatus: result.status,
        validationMessage: result.message,
        lastValidatedAtMs: now,
        updatedAtMs: now,
        updatedByUid: actor.uid,
        updatedByEmail: actor.email
      }, { merge: true });

      await writeAuditLog({
        configId,
        appId: cfg.appId || "",
        serviceCategory: cfg.serviceCategory || "",
        environment: cfg.environment || "",
        action: "VALIDATE",
        summary: `Validation ${result.status}: ${result.message}`,
        adminActor: actor
      });

      return {
        success: true,
        configId,
        validationStatus: result.status,
        validationMessage: result.message,
        lastValidatedAtMs: now
      };
    }
  );

  const setCentralizedConfigStatus = onCall(
    { region: FUNCTIONS_REGION },
    async (request) => {
      const actor = requireSuperAdmin(request);
      const data = (request && request.data) || {};
      let configId;
      try {
        configId = cleanSingleSegmentId(data.configId, "configId");
      } catch (err) {
        fail("invalid-argument", err.message);
      }
      if (typeof data.isActive !== "boolean") {
        fail("invalid-argument", "isActive boolean is required.");
      }

      const configRef = db.collection("app_service_configs").doc(configId);
      const snap = await configRef.get();
      if (!snap.exists) fail("not-found", "Configuration record was not found.");
      const cfg = snap.data() || {};
      const now = Date.now();

      await configRef.set({
        isActive: data.isActive,
        updatedAtMs: now,
        updatedByUid: actor.uid,
        updatedByEmail: actor.email
      }, { merge: true });

      const action = data.isActive ? "ACTIVATE" : "DEACTIVATE";
      await writeAuditLog({
        configId,
        appId: cfg.appId || "",
        serviceCategory: cfg.serviceCategory || "",
        environment: cfg.environment || "",
        action,
        summary: `${action} ${cfg.providerName || configId} (${cfg.environment || ""})`,
        adminActor: actor
      });

      return {
        success: true,
        configId,
        isActive: data.isActive,
        updatedAtMs: now
      };
    }
  );

  const deleteCentralizedConfig = onCall(
    { region: FUNCTIONS_REGION },
    async (request) => {
      const actor = requireSuperAdmin(request);
      const data = (request && request.data) || {};
      let configId;
      try {
        configId = cleanSingleSegmentId(data.configId, "configId");
      } catch (err) {
        fail("invalid-argument", err.message);
      }

      const configRef = db.collection("app_service_configs").doc(configId);
      const secretRef = db.collection("app_service_secrets").doc(configId);
      const snap = await configRef.get();
      if (!snap.exists) {
        return { success: true, alreadyDeleted: true };
      }
      const cfg = snap.data() || {};
      const batch = db.batch();
      batch.delete(configRef);
      batch.delete(secretRef);
      await batch.commit();

      await writeAuditLog({
        configId,
        appId: cfg.appId || "",
        serviceCategory: cfg.serviceCategory || "",
        environment: cfg.environment || "",
        action: "DELETE",
        summary: `Deleted ${cfg.providerName || configId} (${cfg.serviceCategory || ""}/${cfg.environment || ""})`,
        adminActor: actor
      });

      return { success: true, configId };
    }
  );

  const getConfigAuditLogs = onCall(
    { region: FUNCTIONS_REGION },
    async (request) => {
      requireSuperAdmin(request);
      const data = (request && request.data) || {};
      const filterAppId = typeof data.appId === "string" ? data.appId.trim() : "";
      const filterConfigId = typeof data.configId === "string" ? data.configId.trim() : "";
      const limit = normalizeAuditLogLimit(data.limit);

      let queryRef = db.collection("config_audit_logs").orderBy("timestampMs", "desc");
      if (filterConfigId) {
        queryRef = db.collection("config_audit_logs")
          .where("configId", "==", filterConfigId)
          .orderBy("timestampMs", "desc");
      } else if (filterAppId && filterAppId !== "ALL") {
        queryRef = db.collection("config_audit_logs")
          .where("appId", "==", filterAppId)
          .orderBy("timestampMs", "desc");
      }

      const snapshot = await queryRef.limit(limit).get();
      const logs = snapshot.docs.map((d) => d.data() || {});
      return {
        success: true,
        logs
      };
    }
  );

  return {
    listCentralizedConfigs,
    upsertCentralizedConfig,
    revealCentralizedConfigSecret,
    validateCentralizedConfig,
    setCentralizedConfigStatus,
    deleteCentralizedConfig,
    getConfigAuditLogs
  };
}

module.exports = {
  ALLOWED_SERVICE_CATEGORIES,
  ALLOWED_ENVIRONMENTS,
  PROHIBITED_CREDENTIAL_PATTERNS,
  normalizeAuditLogLimit,
  assertSafeKeyMaterial,
  maskSecretValue,
  encryptSecret,
  decryptSecret,
  validateConfigEntry,
  createCentralizedConfigFunctions
};
