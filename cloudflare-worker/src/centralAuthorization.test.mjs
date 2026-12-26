import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

import appRegistry from "./app-registry.json" with { type: "json" };
import {
  createOfficialAppRegistry,
  validateAppToken,
  verifyCentralEntitlement,
} from "./centralAuthorization.js";

const officialRegistry = createOfficialAppRegistry(appRegistry);
const androidApps = JSON.parse(
  readFileSync(new URL("../../app/src/main/assets/apps_config.json", import.meta.url), "utf8")
);
const csvRows = parseCsv(
  readFileSync(new URL("../../docs/registry-audit/final_app_registry_264.csv", import.meta.url), "utf8")
);
const firebaseProjects = JSON.parse(
  readFileSync(new URL("../../firebase-projects.json", import.meta.url), "utf8")
);

test("registry maps exactly 264 canonical apps to nine existing Firebase projects", () => {
  assert.equal(appRegistry.apps.length, 264);
  assert.equal(officialRegistry.size, 264);
  assert.equal(new Set(officialRegistry.appIds).size, 264);
  assert.deepEqual(
    [...appRegistry.projectIds].sort(),
    firebaseProjects.projects.map((project) => project.projectId).sort()
  );
  assert.equal(appRegistry.defaultProjectId, firebaseProjects.defaultProject);
  assert.deepEqual(
    Object.fromEntries(
      [...new Set(appRegistry.apps.map((app) => app.firebaseProjectId))]
        .sort()
        .map((projectId) => [
          projectId,
          appRegistry.apps.filter((app) => app.firebaseProjectId === projectId).length,
        ])
    ),
    {
      "android-apps-001": 30,
      "android-apps-002": 29,
      "android-apps-003": 30,
      "android-apps-004": 25,
      "android-apps-005": 30,
      "android-apps-006": 30,
      "android-apps-007": 30,
      "android-apps-008": 30,
      "android-apps-009": 30,
    }
  );
  for (const project of firebaseProjects.projects) {
    const appsForProject = appRegistry.apps.filter(
      (app) => app.firebaseProjectId === project.projectId
    );
    assert.ok(appsForProject.length > 0);
    assert.ok(
      appsForProject.every((app) => app.firebaseProjectNumber === project.projectNumber),
      `${project.projectId} project number differs from firebase-projects.json`
    );
  }
});

test("registry package, project, tenant, and aliases match both repository registries", () => {
  const androidById = new Map(androidApps.map((app) => [app.id, app]));
  const csvById = new Map(csvRows.map((row) => [row.app_id, row]));
  assert.equal(androidById.size, 264);
  assert.equal(csvById.size, 264);

  for (const app of appRegistry.apps) {
    const androidApp = androidById.get(app.appId);
    const csvApp = csvById.get(app.appId);
    assert.ok(androidApp, `${app.appId} is missing from apps_config.json`);
    assert.ok(csvApp, `${app.appId} is missing from the official CSV`);
    assert.equal(app.packageName, androidApp.package);
    assert.equal(app.packageName, csvApp.package_name);
    assert.equal(app.firebaseProjectId, androidApp.firebaseProjectId);
    assert.equal(app.firebaseProjectId, csvApp.firebase_project_id);
    assert.equal(app.firebaseProjectNumber, androidApp.firebaseProjectNumber);
    assert.equal(app.firebaseProjectNumber, csvApp.firebase_project_number);
    assert.equal(app.firebaseAuthTenantId, androidApp.firebaseAuthTenantId);
    assert.equal(app.firebaseAuthTenantId, csvApp.firebase_auth_tenant_id);
    assert.deepEqual([...app.legacyAppIds].sort(), [...androidApp.legacyAppIds].sort());
    assert.deepEqual(
      [...app.legacyAppIds].sort(),
      csvApp.legacy_app_ids.split("|").filter(Boolean).sort()
    );
  }
});

test("registry rejects unknown app IDs and resolves Android legacy aliases", () => {
  assert.equal(officialRegistry.canonicalizeAppId("  andhra-pradesh-ap-tet  "), "andhra-pradesh-ap-tet");
  assert.equal(officialRegistry.canonicalizeAppId("andhra-pradesh-ap-tet-en"), "andhra-pradesh-ap-tet");
  assert.equal(officialRegistry.canonicalizeAppId("appsc_group_2"), "andhra-pradesh-appsc-group-2");
  assert.equal(
    officialRegistry.canonicalizeAppId("odisha-opsc-oas-or"),
    "odisha-opsc-ocs"
  );
  assert.equal(
    officialRegistry.canonicalizeAppId("tamil-nadu-tnpsc-group-2a-ta"),
    "tamil-nadu-tnpsc-group-2"
  );
  assert.equal(officialRegistry.canonicalizeAppId("unknown-app"), "");
  assert.equal(officialRegistry.canonicalizeAppId(""), "");
});

test("app tokens are bound to the canonical app project and tenant", () => {
  const app = officialRegistry.getApp("andhra-pradesh-appsc-group-2");
  const validClaims = { sub: "user-1", firebase: { tenant: app.firebaseAuthTenantId } };

  assert.equal(
    validateAppToken(validClaims, app.firebaseProjectId, app, "android-apps-001").allowed,
    true
  );
  assert.deepEqual(
    validateAppToken(
      { sub: "user-1" },
      "android-apps-001",
      app,
      "android-apps-001"
    ),
    { allowed: true, authMode: "central", app }
  );
  assert.equal(
    validateAppToken(validClaims, "android-apps-002", app, "android-apps-001").code,
    "PROJECT_MISMATCH"
  );
  assert.equal(
    validateAppToken(
      { sub: "user-1", firebase: { tenant: "another-tenant" } },
      app.firebaseProjectId,
      app,
      "android-apps-001"
    ).code,
    "TENANT_MISMATCH"
  );
  assert.equal(
    validateAppToken(validClaims, app.firebaseProjectId, app, "android-apps-001", "another-tenant").code,
    "TENANT_MISMATCH"
  );
  for (const projectId of appRegistry.projectIds) {
    const mappedApp = appRegistry.apps.find((entry) => entry.firebaseProjectId === projectId);
    assert.ok(mappedApp);
    assert.equal(
      validateAppToken(
        { sub: "mapped-user", firebase: { tenant: mappedApp.firebaseAuthTenantId } },
        projectId,
        mappedApp,
        "android-apps-001"
      ).allowed,
      true,
      `${projectId} must accept its mapped app tenant`
    );
  }
});

test("central entitlement requires matching UID, APP_ID, tenant, and Firebase project", async () => {
  const app = officialRegistry.getApp("andhra-pradesh-ap-tet");
  const baseFields = subscriptionFields({
    uid: "uid-1",
    appId: app.appId,
    projectId: app.firebaseProjectId,
    tenantId: app.firebaseAuthTenantId,
    expiresAt: Date.now() + 60_000,
  });
  const fetchImpl = async () => firestoreResponse(baseFields);
  const result = await verifyCentralEntitlement({
    fetchImpl,
    firestoreProjectId: "android-apps-001",
    databaseId: "(default)",
    idToken: "test-token",
    uid: "uid-1",
    appId: app.appId,
    expectedProjectId: app.firebaseProjectId,
    expectedTenantId: app.firebaseAuthTenantId,
  });
  assert.equal(result.allowed, true);
});

test("central entitlement rejects cross-user and cross-app records", async () => {
  const app = officialRegistry.getApp("andhra-pradesh-ap-tet");
  const cases = [
    ["uid", "other-user"],
    ["appId", "andhra-pradesh-ap-dsc"],
    ["firebaseProjectId", "android-apps-009"],
    ["firebaseAuthTenantId", "another-tenant"],
  ];
  for (const [field, value] of cases) {
    const fields = subscriptionFields({
      uid: "uid-1",
      appId: app.appId,
      projectId: app.firebaseProjectId,
      tenantId: app.firebaseAuthTenantId,
      expiresAt: Date.now() + 60_000,
    });
    fields[field] = { stringValue: value };
    const result = await verifyCentralEntitlement({
      fetchImpl: async () => firestoreResponse(fields),
      firestoreProjectId: app.firebaseProjectId,
      idToken: "test-token",
      uid: "uid-1",
      appId: app.appId,
      expectedProjectId: app.firebaseProjectId,
      expectedTenantId: app.firebaseAuthTenantId,
    });
    assert.equal(result.allowed, false, `${field} mismatch must deny access`);
  }
});

test("central entitlement rejects expired, cancelled, and invalid subscriptions", async () => {
  const app = officialRegistry.getApp("andhra-pradesh-ap-tet");
  const args = {
    firestoreProjectId: app.firebaseProjectId,
    idToken: "test-token",
    uid: "uid-1",
    appId: app.appId,
    expectedProjectId: app.firebaseProjectId,
    expectedTenantId: app.firebaseAuthTenantId,
  };
  const expired = await verifyCentralEntitlement({
    ...args,
    fetchImpl: async () =>
      firestoreResponse(
        subscriptionFields({
          uid: "uid-1",
          appId: app.appId,
          projectId: app.firebaseProjectId,
          tenantId: app.firebaseAuthTenantId,
          expiresAt: Date.now() - 1,
        })
      ),
  });
  assert.equal(expired.code, "SUBSCRIPTION_EXPIRED");

  const cancelledFields = subscriptionFields({
    uid: "uid-1",
    appId: app.appId,
    projectId: app.firebaseProjectId,
    tenantId: app.firebaseAuthTenantId,
    expiresAt: Date.now() + 60_000,
  });
  cancelledFields.isSubscriptionCancelled = { booleanValue: true };
  const cancelled = await verifyCentralEntitlement({
    ...args,
    fetchImpl: async () => firestoreResponse(cancelledFields),
  });
  assert.equal(cancelled.code, "SUBSCRIPTION_CANCELLED");

  const missingBindings = await verifyCentralEntitlement({
    ...args,
    fetchImpl: async () =>
      firestoreResponse({
        isProSubscribed: { booleanValue: true },
        expiresAt: { integerValue: String(Date.now() + 60_000) },
      }),
  });
  assert.equal(missingBindings.allowed, false);
});

function subscriptionFields({ uid, appId, projectId, tenantId, expiresAt }) {
  return {
    uid: { stringValue: uid },
    appId: { stringValue: appId },
    firebaseProjectId: { stringValue: projectId },
    firebaseAuthTenantId: { stringValue: tenantId },
    isProSubscribed: { booleanValue: true },
    isSubscriptionCancelled: { booleanValue: false },
    expiresAt: { integerValue: String(expiresAt) },
    status: { stringValue: "active" },
  };
}

function firestoreResponse(fields) {
  return {
    status: 200,
    ok: true,
    json: async () => ({ fields }),
  };
}

function parseCsv(text) {
  const rows = [];
  let row = [];
  let field = "";
  let quoted = false;
  for (let index = 0; index < text.length; index++) {
    const char = text[index];
    if (quoted) {
      if (char === '"' && text[index + 1] === '"') {
        field += '"';
        index++;
      } else if (char === '"') {
        quoted = false;
      } else {
        field += char;
      }
    } else if (char === '"' && field.length === 0) {
      quoted = true;
    } else if (char === ",") {
      row.push(field);
      field = "";
    } else if (char === "\n" || char === "\r") {
      if (char === "\r" && text[index + 1] === "\n") index++;
      row.push(field);
      if (row.some((value) => value.length > 0)) rows.push(row);
      row = [];
      field = "";
    } else {
      field += char;
    }
  }
  if (field.length > 0 || row.length > 0) {
    row.push(field);
    rows.push(row);
  }
  const [headers, ...records] = rows;
  return records.map((values) =>
    Object.fromEntries(headers.map((header, index) => [header, values[index] || ""]))
  );
}
