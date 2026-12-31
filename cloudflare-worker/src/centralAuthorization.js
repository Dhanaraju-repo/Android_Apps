const EXPECTED_PROJECT_IDS = Array.from(
  { length: 9 },
  (_, index) => `android-apps-${String(index + 1).padStart(3, "0")}`
);
const DEFAULT_APP_ID = "andhra-pradesh-appsc-group-2";
const LANGUAGE_SUFFIXES = [
  "-en",
  "-te",
  "-hi",
  "-ta",
  "-kn",
  "-ml",
  "-mr",
  "-bn",
  "-or",
  "-gu",
  "-as",
  "-pa",
  "-mni",
];
const LEGACY_ALIASES = {
  "appsc-group2": DEFAULT_APP_ID,
  appsc_group2: DEFAULT_APP_ID,
  appsc_group_2: DEFAULT_APP_ID,
  "andhra-pradesh-appsc-group-2-en": DEFAULT_APP_ID,
  "andhra-pradesh-appsc-group-2-te": DEFAULT_APP_ID,
  "ap-dsc": "andhra-pradesh-ap-dsc",
  "andhra-pradesh-ap-dsc-en": "andhra-pradesh-ap-dsc",
  "andhra-pradesh-ap-dsc-te": "andhra-pradesh-ap-dsc",
  "appsc-group1": "andhra-pradesh-appsc-group-1",
  "andhra-pradesh-appsc-group-1-en": "andhra-pradesh-appsc-group-1",
  "andhra-pradesh-appsc-group-1-te": "andhra-pradesh-appsc-group-1",
  "ap-tet": "andhra-pradesh-ap-tet",
  "andhra-pradesh-ap-tet-en": "andhra-pradesh-ap-tet",
  "andhra-pradesh-ap-tet-te": "andhra-pradesh-ap-tet",
  "bihar-bpsc-teacher-recruitment": "bihar-bpsc-tre",
  "bihar-bpsc-teacher-recruitment-en": "bihar-bpsc-tre",
  "bihar-bpsc-teacher-recruitment-hi": "bihar-bpsc-tre",
  "bihar-bpsc-tre-en": "bihar-bpsc-tre",
  "bihar-bpsc-tre-hi": "bihar-bpsc-tre",
  "odisha-opsc-oas": "odisha-opsc-ocs",
  "odisha-opsc-oas-en": "odisha-opsc-ocs",
  "odisha-opsc-oas-or": "odisha-opsc-ocs",
  "odisha-opsc-group-b": "odisha-opsc-ocs",
  "odisha-opsc-group-b-en": "odisha-opsc-ocs",
  "odisha-opsc-group-b-or": "odisha-opsc-ocs",
  "odisha-opsc-ocs-en": "odisha-opsc-ocs",
  "odisha-opsc-ocs-or": "odisha-opsc-ocs",
  "odisha-osssc-ri": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-osssc-ri-en": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-osssc-ri-or": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-osssc-ari": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-osssc-ari-en": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-osssc-ari-or": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-osssc-amin": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-osssc-amin-en": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-osssc-amin-or": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-os-osssc-cre-ri-ari-amin-en": "odisha-os-osssc-cre-ri-ari-amin",
  "odisha-os-osssc-cre-ri-ari-amin-or": "odisha-os-osssc-cre-ri-ari-amin",
  "tamil-nadu-tnpsc-group-2a": "tamil-nadu-tnpsc-group-2",
  "tamil-nadu-tnpsc-group-2a-en": "tamil-nadu-tnpsc-group-2",
  "tamil-nadu-tnpsc-group-2a-ta": "tamil-nadu-tnpsc-group-2",
  "tamil-nadu-tnpsc-group-2-en": "tamil-nadu-tnpsc-group-2",
  "tamil-nadu-tnpsc-group-2-ta": "tamil-nadu-tnpsc-group-2",
  tenant_default: DEFAULT_APP_ID,
  "com.aistudio.syllabus.groups": DEFAULT_APP_ID,
};

export function normalizeAppId(value) {
  return typeof value === "string" ? value.trim() : "";
}

export function createOfficialAppRegistry(registry) {
  const projectIds = registry?.projectIds;
  const appRows = Array.isArray(registry?.apps) ? registry.apps : [];
  if (
    !Array.isArray(projectIds) ||
    projectIds.length !== EXPECTED_PROJECT_IDS.length ||
    EXPECTED_PROJECT_IDS.some((projectId) => !projectIds.includes(projectId)) ||
    registry.defaultProjectId !== "android-apps-001" ||
    appRows.length !== 264
  ) {
    throw new Error("The Firebase app registry must define 264 apps and all nine official projects.");
  }

  const appsById = new Map();
  const appsByPackage = new Map();
  const aliases = new Map();
  for (const row of appRows) {
    const appId = normalizeAppId(row?.appId);
    const packageName = normalizeAppId(row?.packageName);
    const firebaseProjectId = normalizeAppId(row?.firebaseProjectId);
    const firebaseProjectNumber = normalizeAppId(row?.firebaseProjectNumber);
    const firebaseAuthTenantId = normalizeAppId(row?.firebaseAuthTenantId);
    if (
      !appId ||
      !packageName ||
      !projectIds.includes(firebaseProjectId) ||
      !firebaseProjectNumber ||
      !firebaseAuthTenantId ||
      !Array.isArray(row.legacyAppIds)
    ) {
      throw new Error(`Invalid Firebase app registry entry: ${appId || "(missing app ID)"}.`);
    }

    const normalizedId = appId.toLowerCase();
    const normalizedPackage = packageName.toLowerCase();
    if (appsById.has(normalizedId) || appsByPackage.has(normalizedPackage)) {
      throw new Error(`Duplicate app ID or package in Firebase app registry: ${appId}.`);
    }
    const app = {
      appId,
      packageName,
      firebaseProjectId,
      firebaseProjectNumber,
      firebaseAuthTenantId,
    };
    appsById.set(normalizedId, app);
    appsByPackage.set(normalizedPackage, app);
    for (const aliasValue of row.legacyAppIds) {
      const alias = normalizeAppId(aliasValue).toLowerCase();
      if (!alias) continue;
      addAlias(aliases, alias, app, appsById);
    }
  }

  for (const [alias, appId] of Object.entries(LEGACY_ALIASES)) {
    const app = appsById.get(appId.toLowerCase());
    if (!app) {
      throw new Error(`Legacy alias target is not an official app: ${appId}.`);
    }
    addAlias(aliases, alias, app, appsById);
  }

  const getApp = (appId) => {
    const normalized = normalizeAppId(appId).toLowerCase();
    return appsById.get(normalized) || aliases.get(normalized) || resolveLanguageAlias(normalized, appsById, aliases);
  };
  return {
    appsById,
    appsByPackage,
    size: appsById.size,
    appIds: [...appsById.values()].map((app) => app.appId),
    getApp,
    canonicalizeAppId(appId) {
      return getApp(appId)?.appId || "";
    },
    isOfficialAppId(appId) {
      return Boolean(getApp(appId));
    },
  };
}

function addAlias(aliases, alias, app, appsById) {
  const canonical = app.appId.toLowerCase();
  if (alias === canonical) return;
  const canonicalOwner = appsById.get(alias);
  if (canonicalOwner && canonicalOwner.appId !== app.appId) {
    throw new Error(`Legacy app ID alias collides with a canonical app ID: ${alias}.`);
  }
  const existing = aliases.get(alias);
  if (existing && existing.appId !== app.appId) {
    throw new Error(`Legacy app ID alias maps to multiple apps: ${alias}.`);
  }
  aliases.set(alias, app);
}

function resolveLanguageAlias(appId, appsById, aliases) {
  for (const suffix of LANGUAGE_SUFFIXES) {
    if (!appId.endsWith(suffix)) continue;
    const canonicalId = appId.slice(0, -suffix.length);
    return appsById.get(canonicalId) || aliases.get(canonicalId) || null;
  }
  return null;
}

export function validateAppToken(claims, verifiedProjectId, app, centralProjectId, suppliedTenantId = "") {
  if (!claims || typeof claims.sub !== "string" || !claims.sub.trim()) {
    return { allowed: false, code: "INVALID_SUBJECT" };
  }
  if (!app || !app.appId || !app.firebaseProjectId || !app.firebaseAuthTenantId) {
    return { allowed: false, code: "UNKNOWN_APP_ID" };
  }

  const tokenTenant = normalizeAppId(claims.firebase?.tenant);
  const requestedTenant = normalizeAppId(suppliedTenantId);
  if (requestedTenant && requestedTenant !== app.firebaseAuthTenantId) {
    return { allowed: false, code: "TENANT_MISMATCH" };
  }

  if (verifiedProjectId === centralProjectId && !tokenTenant) {
    return { allowed: true, authMode: "central", app };
  }
  if (verifiedProjectId !== app.firebaseProjectId) {
    return { allowed: false, code: "PROJECT_MISMATCH" };
  }
  if (tokenTenant !== app.firebaseAuthTenantId) {
    return { allowed: false, code: "TENANT_MISMATCH" };
  }
  return { allowed: true, authMode: "tenant", app };
}

export async function verifyCentralEntitlement({
  fetchImpl,
  firestoreProjectId,
  databaseId = "(default)",
  idToken,
  uid,
  appId,
  expectedProjectId,
  expectedTenantId,
}) {
  if (
    !fetchImpl ||
    !firestoreProjectId ||
    databaseId !== "(default)" ||
    !idToken ||
    !uid ||
    !appId ||
    !expectedProjectId ||
    !expectedTenantId
  ) {
    return { allowed: false, code: "INVALID_SUBSCRIPTION_CONTEXT" };
  }

  const candidatePaths = [
    `examApps/${encodeURIComponent(appId)}/users/${encodeURIComponent(uid)}/subscription/current`,
    `apps/${encodeURIComponent(appId)}/users/${encodeURIComponent(uid)}`,
    `users/${encodeURIComponent(appId)}__${encodeURIComponent(uid)}`,
  ];
  let expired = false;
  let cancelled = false;

  for (let idx = 0; idx < candidatePaths.length; idx++) {
    const docPath = candidatePaths[idx];
    const isAuthoritativeCentralDoc = idx === 0;
    const url = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(firestoreProjectId)}/databases/${encodeURIComponent(databaseId)}/documents/${docPath}`;
    const response = await fetchImpl(url, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${idToken}`,
        Accept: "application/json",
      },
    });

    if (response.status === 404 || response.status === 403) continue;
    if (!response.ok) {
      return {
        allowed: false,
        code: "SUBSCRIPTION_CHECK_UNAVAILABLE",
        message: "Unable to verify subscription status right now.",
      };
    }

    const document = await response.json();
    const fields = document?.fields;
    if (!fields || !hasExpectedBindings(fields, { uid, appId, expectedProjectId, expectedTenantId })) {
      continue;
    }

    const isEntitled = readBoolean(fields, "isProSubscribed");
    const isCancelled = readBoolean(fields, "isSubscriptionCancelled");
    const status = (readString(fields, "subscriptionStatus") || readString(fields, "status")).toLowerCase();
    const statusAllowsAccess = ["active", "trialing"].includes(status);
    const expiresAt = readInteger(fields, "expiresAt") || readInteger(fields, "expiryTimestamp");
    if (isEntitled && !isCancelled && statusAllowsAccess && expiresAt > Date.now()) {
      return { allowed: true, code: "ACTIVE_SUBSCRIPTION", expiresAt };
    }
    if (isAuthoritativeCentralDoc) {
      if (isCancelled || status === "revoked" || status === "cancelled" || status === "canceled") {
        return { allowed: false, code: "SUBSCRIPTION_CANCELLED" };
      }
      if (expiresAt > 0 && expiresAt <= Date.now()) {
        return { allowed: false, code: "SUBSCRIPTION_EXPIRED" };
      }
      return {
        allowed: false,
        code: "PROFILE_NOT_SUBSCRIBED",
        message: "Active Subscription is required to view this PDF.",
      };
    }
    if (isCancelled) cancelled = true;
    if (isEntitled && expiresAt > 0 && expiresAt <= Date.now()) expired = true;
  }

  if (cancelled) {
    return { allowed: false, code: "SUBSCRIPTION_CANCELLED" };
  }
  if (expired) {
    return { allowed: false, code: "SUBSCRIPTION_EXPIRED" };
  }
  return {
    allowed: false,
    code: "PROFILE_NOT_SUBSCRIBED",
    message: "Active Subscription is required to view this PDF.",
  };
}

function hasExpectedBindings(fields, { uid, appId, expectedProjectId, expectedTenantId }) {
  const documentUid = readString(fields, "uid") || readString(fields, "firebaseUid");
  const documentTenant =
    readString(fields, "firebaseAuthTenantId") || readString(fields, "tenantId");
  const documentProject =
    readString(fields, "firebaseProjectId") || readString(fields, "projectId");
  return (
    documentUid === uid &&
    readString(fields, "appId") === appId &&
    documentTenant === expectedTenantId &&
    documentProject === expectedProjectId
  );
}

function readString(fields, fieldName) {
  const value = fields?.[fieldName];
  return typeof value?.stringValue === "string" ? value.stringValue.trim() : "";
}

function readBoolean(fields, fieldName) {
  return fields?.[fieldName]?.booleanValue === true;
}

function readInteger(fields, fieldName) {
  const value = fields?.[fieldName];
  if (typeof value?.integerValue === "string" || typeof value?.integerValue === "number") {
    return Number(value.integerValue) || 0;
  }
  if (typeof value?.doubleValue === "number") {
    return Math.floor(value.doubleValue);
  }
  if (typeof value?.timestampValue === "string") {
    const parsed = Date.parse(value.timestampValue);
    return Number.isNaN(parsed) ? 0 : parsed;
  }
  return 0;
}
