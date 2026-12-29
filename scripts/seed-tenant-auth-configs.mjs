#!/usr/bin/env node
/**
 * Idempotent dry-run & validation script for seeding all 264 `tenant_auth_configs`
 * documents in central Firestore (`android-apps-001`, database `(default)`).
 *
 * SAFETY:
 * - Defaults to `--dry-run` (strictly read-only).
 * - Never writes to Firestore unless `--apply` is explicitly supplied.
 * - Never creates duplicate documents (doc ID === canonical `internalAppTenantId`).
 * - Never prints access tokens or secrets.
 */

import fs from "node:fs";
import path from "node:path";
import { execSync } from "node:child_process";

const PROJECT_ID = "android-apps-001";
const DATABASE_ID = "(default)";
const COLLECTION = "tenant_auth_configs";
const EXPECTED_COUNT = 264;
const REGISTERED_PROJECT_RE = /^android-apps-00[1-9]$/;
const PACKAGE_RE = /^([a-zA-Z0-9_]+\.)+[a-zA-Z0-9_]+$/;
const APP_ID_RE = /^[a-z0-9][a-z0-9_-]*[a-z0-9]$/;

const args = new Set(process.argv.slice(2));
const applyMode = args.has("--apply");
const offlineMode = args.has("--offline");

const repoRoot = path.resolve(process.cwd());
const mappingPath = path.join(repoRoot, "app", "src", "main", "assets", "tenant_auth_mapping.json");
const appsConfigPath = path.join(repoRoot, "app", "src", "main", "assets", "apps_config.json");

function loadJson(filePath) {
  return JSON.parse(fs.readFileSync(filePath, "utf8"));
}

function validateAndBuildDocs() {
  const mappings = loadJson(mappingPath);
  const appsRaw = loadJson(appsConfigPath);
  const appsList = Array.isArray(appsRaw) ? appsRaw : (appsRaw.apps || []);
  const appsById = new Map(appsList.map((a) => [a.id, a]));

  const seenIds = new Set();
  const seenPkgs = new Set();
  const errors = [];
  const warnings = [];
  const projectCounts = {};
  const docs = [];

  if (!Array.isArray(mappings)) {
    throw new Error("tenant_auth_mapping.json must be an array.");
  }

  for (const m of mappings) {
    const appId = String(m.internalAppTenantId || "").trim();
    const pkg = String(m.packageName || "").trim();
    const projectId = String(m.firebaseProjectId || "").trim();
    const tenantId = String(m.firebaseAuthTenantId || "").trim();
    const langs = Array.isArray(m.supportedLanguages)
      ? m.supportedLanguages.map((x) => String(x).trim().toLowerCase())
      : [];

    if (!appId || !APP_ID_RE.test(appId)) {
      errors.push(`Invalid internalAppTenantId: '${appId}'`);
      continue;
    }
    if (seenIds.has(appId)) {
      errors.push(`Duplicate internalAppTenantId: '${appId}'`);
      continue;
    }
    seenIds.add(appId);

    if (!pkg || !PACKAGE_RE.test(pkg)) {
      errors.push(`${appId}: Invalid packageName '${pkg}'`);
    } else if (seenPkgs.has(pkg)) {
      errors.push(`${appId}: Duplicate packageName '${pkg}'`);
    } else {
      seenPkgs.add(pkg);
    }

    if (!REGISTERED_PROJECT_RE.test(projectId)) {
      errors.push(`${appId}: Unregistered firebaseProjectId '${projectId}'`);
    } else {
      projectCounts[projectId] = (projectCounts[projectId] || 0) + 1;
    }

    if (!tenantId) {
      errors.push(`${appId}: Missing firebaseAuthTenantId`);
    }
    if (langs.length !== 2 || !langs.includes("en") || langs.includes("ur") || langs.includes("urdu")) {
      errors.push(`${appId}: Violates 2-language policy (${JSON.stringify(langs)})`);
    }
    if (!appsById.has(appId)) {
      warnings.push(`${appId}: Present in tenant_auth_mapping.json but missing from apps_config.json`);
    }

    if (appId === "andhra-pradesh-appsc-group-2" && tenantId !== "APPSC-Group-2-ll5o9") {
      warnings.push(
        `andhra-pradesh-appsc-group-2 has tenantId='${tenantId}' in mapping; verify against live Identity Platform tenant 'APPSC-Group-2-ll5o9'.`
      );
    }

    docs.push({
      id: appId,
      data: {
        internalAppTenantId: appId,
        appId,
        packageName: pkg,
        appName: String(m.appName || "").trim(),
        firebaseProjectId: projectId,
        firebaseProjectNumber: String(m.firebaseProjectNumber || "").trim(),
        firebaseAuthTenantId: tenantId,
        tenantId,
        supportedLanguages: langs,
        authProviders: Array.isArray(m.authProviders) ? m.authProviders : ["password", "google.com"],
        legacyAppIds: Array.isArray(m.legacyAppIds) ? m.legacyAppIds : [],
        isTenantAuthEnabled: true,
        isIdentityPlatformEnabled: true,
      },
    });
  }

  if (docs.length !== EXPECTED_COUNT) {
    errors.push(`Expected exactly ${EXPECTED_COUNT} apps, found ${docs.length}.`);
  }

  return { docs, errors, warnings, projectCounts };
}

function getAccessToken() {
  if (process.env.CLOUDSDK_AUTH_ACCESS_TOKEN) {
    return process.env.CLOUDSDK_AUTH_ACCESS_TOKEN.trim();
  }
  return execSync("gcloud auth print-access-token", { encoding: "utf8" }).trim();
}

async function listExistingDocIds(token) {
  const existing = new Map();
  let pageToken = "";
  do {
    const qs = new URLSearchParams({ pageSize: "300" });
    if (pageToken) qs.set("pageToken", pageToken);
    const url = `https://firestore.googleapis.com/v1/projects/${PROJECT_ID}/databases/${DATABASE_ID}/documents/${COLLECTION}?${qs}`;
    const res = await fetch(url, {
      headers: {
        Authorization: `Bearer ${token}`,
        "x-goog-user-project": PROJECT_ID,
      },
    });
    if (!res.ok) {
      throw new Error(`Firestore list failed: HTTP ${res.status}`);
    }
    const body = await res.json();
    for (const doc of body.documents || []) {
      const id = doc.name.split("/").pop();
      existing.set(id, doc.fields || {});
    }
    pageToken = body.nextPageToken || "";
  } while (pageToken);
  return existing;
}

function fieldValue(val) {
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "string") return { stringValue: val };
  if (Array.isArray(val)) {
    return { arrayValue: { values: val.map((item) => fieldValue(item)) } };
  }
  return { stringValue: String(val ?? "") };
}

function toFirestoreFields(data) {
  const out = {};
  for (const [k, v] of Object.entries(data)) out[k] = fieldValue(v);
  return out;
}

async function applyDocs(token, docs) {
  let written = 0;
  const CHUNK = 100;
  for (let i = 0; i < docs.length; i += CHUNK) {
    const slice = docs.slice(i, i + CHUNK);
    const writes = slice.map((doc) => ({
      update: {
        name: `projects/${PROJECT_ID}/databases/${DATABASE_ID}/documents/${COLLECTION}/${doc.id}`,
        fields: toFirestoreFields(doc.data),
      },
    }));
    const url = `https://firestore.googleapis.com/v1/projects/${PROJECT_ID}/databases/${DATABASE_ID}/documents:commit`;
    const res = await fetch(url, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
        "x-goog-user-project": PROJECT_ID,
      },
      body: JSON.stringify({ writes }),
    });
    if (!res.ok) {
      const errText = await res.text();
      throw new Error(`Firestore commit failed at offset ${i}: HTTP ${res.status} ${errText.slice(0, 300)}`);
    }
    written += slice.length;
  }
  return written;
}

async function main() {
  const { docs, errors, warnings, projectCounts } = validateAndBuildDocs();

  let existing = new Map();
  let liveChecked = false;
  let writtenCount = 0;
  if (!offlineMode) {
    const token = getAccessToken();
    existing = await listExistingDocIds(token);
    liveChecked = true;
    if (applyMode) {
      if (errors.length > 0) {
        throw new Error(`Refusing --apply due to ${errors.length} validation error(s).`);
      }
      const docsToWrite = docs.filter((doc) => {
        if (!existing.has(doc.id)) return true;
        const cur = existing.get(doc.id);
        return !(
          cur.internalAppTenantId?.stringValue === doc.data.internalAppTenantId &&
          cur.firebaseProjectId?.stringValue === doc.data.firebaseProjectId &&
          cur.firebaseAuthTenantId?.stringValue === doc.data.firebaseAuthTenantId &&
          cur.packageName?.stringValue === doc.data.packageName
        );
      });
      if (docsToWrite.length > 0) {
        writtenCount = await applyDocs(token, docsToWrite);
      }
      existing = await listExistingDocIds(token);
    }
  }

  let createCount = 0;
  let updateCount = 0;
  let unchangedCount = 0;
  for (const doc of docs) {
    if (!existing.has(doc.id)) {
      createCount++;
    } else {
      const cur = existing.get(doc.id);
      const same =
        cur.internalAppTenantId?.stringValue === doc.data.internalAppTenantId &&
        cur.firebaseProjectId?.stringValue === doc.data.firebaseProjectId &&
        cur.firebaseAuthTenantId?.stringValue === doc.data.firebaseAuthTenantId &&
        cur.packageName?.stringValue === doc.data.packageName;
      if (same) unchangedCount++;
      else updateCount++;
    }
  }

  console.log(
    JSON.stringify(
      {
        mode: applyMode ? "APPLY" : "DRY_RUN",
        liveChecked,
        existingRemoteCount: existing.size,
        totalCandidateDocs: docs.length,
        writtenCount,
        createCount,
        updateCount,
        unchangedCount,
        projectCounts,
        errorCount: errors.length,
        errors,
        warningCount: warnings.length,
        warnings,
      },
      null,
      2
    )
  );

  if (errors.length > 0) process.exit(1);
}

main().catch((err) => {
  console.error("SEED_SCRIPT_ERROR:", err.message);
  process.exit(1);
});
