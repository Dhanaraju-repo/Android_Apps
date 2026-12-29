#!/usr/bin/env node
/**
 * Deterministic end-to-end verification harness for:
 *   1. Centralized English publish across ALL 264 apps (projects 001–009)
 *   2. Per-app 2-language policy (no Urdu, includes mni, 12 language groups)
 *   3. Foreign-script rejection & English fallback via translateEducationalContent
 *   4. Centralized CA delete + server tombstones + live_version bump
 *
 * Strictly in-memory — zero live Firestore or R2 writes.
 */

import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { createContentLifecycleFunctions } = require("../functions/contentLifecycle.js");

const repoRoot = path.resolve(process.cwd());
const mappings = JSON.parse(
  fs.readFileSync(path.join(repoRoot, "app/src/main/assets/tenant_auth_mapping.json"), "utf8")
);

assert.equal(mappings.length, 264, "Must have exactly 264 apps");

// Build in-memory Firestore simulating all 264 tenant_auth_configs docs
const store = new Map();
const tenantConfigs = new Map(
  mappings.map((m) => [
    m.internalAppTenantId,
    {
      internalAppTenantId: m.internalAppTenantId,
      firebaseProjectId: m.firebaseProjectId,
      firebaseAuthTenantId: m.firebaseAuthTenantId,
      packageName: m.packageName,
    },
  ])
);

const makeDocRef = (docPath) => ({
  path: docPath,
  collection: (sub) => makeCol(`${docPath}/${sub}`),
  async get() {
    if (docPath.startsWith("tenant_auth_configs/")) {
      const id = docPath.slice("tenant_auth_configs/".length);
      const data = tenantConfigs.get(id);
      return { exists: Boolean(data), data: () => data };
    }
    const data = store.get(docPath);
    return { exists: Boolean(data), data: () => data };
  },
});
const makeCol = (prefix) => ({ doc: (id) => makeDocRef(`${prefix}/${id}`) });
const db = {
  collection: makeCol,
  batch() {
    const ops = [];
    return {
      set(ref, data, opts) {
        ops.push({ op: "set", path: ref.path, data, opts });
      },
      delete(ref) {
        ops.push({ op: "delete", path: ref.path });
      },
      async commit() {
        for (const o of ops) {
          if (o.op === "delete") store.delete(o.path);
          else {
            const prev = o.opts?.merge ? (store.get(o.path) || {}) : {};
            store.set(o.path, { ...prev, ...o.data });
          }
        }
      },
    };
  },
};

const prevAdminUid = process.env.ADMIN_UID;
const prevAdminTenant = process.env.ADMIN_TENANT_ID;
process.env.ADMIN_UID = "g8Ze0zZQ43QluZa7wTwARWcmPV33";
process.env.ADMIN_TENANT_ID = "APPSC-Group-2-ll5o9";

const onCall = (handler) => handler;
const lifecycle = createContentLifecycleFunctions({
  functions: {
    https: {
      onCall,
      HttpsError: class extends Error {
        constructor(code, msg) {
          super(msg);
          this.code = code;
        }
      },
    },
    runWith: () => ({ https: { onCall } }),
  },
  app: { options: { projectId: "android-apps-001" } },
  fieldValue: {},
  db,
});

const superAdminCtx = {
  auth: {
    uid: "g8Ze0zZQ43QluZa7wTwARWcmPV33",
    token: {
      sub: "g8Ze0zZQ43QluZa7wTwARWcmPV33",
      admin: true,
      superAdmin: true,
      email: "sobhadhanaraju2@gmail.com",
      email_verified: true,
      aud: "android-apps-001",
      firebase: { tenant: "APPSC-Group-2-ll5o9" },
    },
  },
};

try {
  const all264Ids = mappings.map((m) => m.internalAppTenantId);

  // 1. Publish English CA URL centrally to all 264 apps
  const pubRes = await lifecycle.publishMultiAppContent(
    {
      action: "UPSERT",
      contentType: "CURRENT_AFFAIRS_URL",
      resourceId: "ca_url_verify_001",
      targetAppIds: all264Ids,
      payload: {
        title: "ISRO Satellite Mission Update",
        externalUrl: "https://pib.gov.in/sample-mission",
        language: "en",
      },
    },
    superAdminCtx
  );
  assert.equal(pubRes.success, true);
  assert.equal(pubRes.publishedAppIds.length, 264, "All 264 apps must receive central EN article");
  assert.equal(pubRes.skippedApps.length, 0, "Zero registered shard apps may be skipped");
  assert.equal(pubRes.failedApps.length, 0);
  assert.equal(pubRes.failedChunks.length, 0);

  // 2. Verify backend translation + script guard across ALL distinct secondary languages
  const secondaryLangs = Array.from(
    new Set(
      mappings.map((m) => m.supportedLanguages.find((l) => l !== "en"))
    )
  ).sort();
  assert.ok(!secondaryLangs.includes("ur"), "Urdu must never be present");

  const sampleTranslations = {
    te: "భారత అంతరిక్ష పరిశోధన సంస్థ",
    ta: "இந்திய விண்வெளி ஆராய்ச்சி நிறுவனம்",
    kn: "ಭಾರತೀಯ ಬಾಹ್ಯಾಕಾಶ ಸಂಶೋಧನಾ ಸಂಸ್ಥೆ",
    ml: "ഇന്ത്യൻ ബഹിരാകാശ ഗവേഷണ സംഘടന",
    hi: "भारतीय अंतरिक्ष अनुसंधान संगठन",
    mr: "भारतीय अंतराळ संशोधन संस्था",
    bn: "ভারতীয় মহাকাশ গবেষণা সংস্থা",
    as: "ভাৰতীয় মহাকাশ গৱেষণা সংস্থা",
    gu: "ભારતીય અવકાશ સંશોધન સંસ્થા",
    or: "ଭାରତୀୟ ମହାକାଶ ଗବେଷଣା ସଂସ୍ଥା",
    pa: "ਭਾਰਤੀ ਪੁਲਾੜ ਖੋਜ ਸੰਸਥਾ",
    mni: "ꯚꯥꯔꯠꯀꯤ ꯁ꯭ꯄꯦꯁ ꯔꯤꯁꯔꯆ ꯑꯣꯔꯒꯅꯥꯏꯖꯦꯁꯟ",
  };

  const originalFetch = global.fetch;
  let translatedOkCount = 0;
  let fallbackGuardCount = 0;
  try {
    for (const lang of secondaryLangs) {
      global.fetch = async () =>
        new Response(JSON.stringify([[[sampleTranslations[lang], "ISRO"]]]), { status: 200 });
      const ok = await lifecycle.translateEducationalContent(
        { text: "ISRO", targetLanguageCode: lang },
        superAdminCtx
      );
      assert.equal(ok.usedFallback, false, `Expected ${lang} translation to succeed`);
      assert.equal(ok.translatedText, sampleTranslations[lang]);
      translatedOkCount++;
    }

    // Foreign script contamination check (Telugu inside Malayalam)
    global.fetch = async () =>
      new Response(JSON.stringify([[[sampleTranslations.te, "ISRO"]]]), { status: 200 });
    const guard = await lifecycle.translateEducationalContent(
      { text: "ISRO", targetLanguageCode: "ml" },
      superAdminCtx
    );
    assert.equal(guard.usedFallback, true);
    assert.equal(guard.translatedText, "ISRO");
    fallbackGuardCount++;
  } finally {
    global.fetch = originalFetch;
  }

  // 3. Delete centrally across all 264 apps and verify tombstone + live_version bump
  const delRes = await lifecycle.publishMultiAppContent(
    {
      action: "DELETE",
      contentType: "CURRENT_AFFAIRS_URL",
      resourceId: "ca_url_verify_001",
      targetAppIds: all264Ids,
    },
    superAdminCtx
  );
  assert.equal(delRes.success, true);
  assert.equal(delRes.failedChunks.length, 0);
  assert.ok(store.has("content_tombstones/CURRENT_AFFAIRS_URL__ca_url_verify_001"), "Tombstone must be written");
  assert.ok(store.has("content_sync_meta/live_version"), "live_version must be bumped");
  const remainingAppDocs = [...store.keys()].filter((k) => k.endsWith("/ca_url_verify_001"));
  assert.equal(remainingAppDocs.length, 0, "All 264 app docs must be deleted");

  console.log(
    JSON.stringify(
      {
        status: "PASS",
        publishedApps: pubRes.publishedAppIds.length,
        skippedApps: pubRes.skippedApps.length,
        failedApps: pubRes.failedApps.length,
        secondaryLanguageGroupsTested: translatedOkCount,
        secondaryLanguages: secondaryLangs,
        foreignScriptFallbackChecksPassed: fallbackGuardCount,
        tombstoneWritten: true,
        remainingAppDocsAfterDelete: remainingAppDocs.length,
      },
      null,
      2
    )
  );
} finally {
  if (prevAdminUid === undefined) delete process.env.ADMIN_UID;
  else process.env.ADMIN_UID = prevAdminUid;
  if (prevAdminTenant === undefined) delete process.env.ADMIN_TENANT_ID;
  else process.env.ADMIN_TENANT_ID = prevAdminTenant;
}
