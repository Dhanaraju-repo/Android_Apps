"use strict";

const assert = require("node:assert/strict");
const { test } = require("node:test");
const { createContentLifecycleFunctions } = require("./contentLifecycle");

const appId = "learning-app-test";
const tenantId = "test-tenant";
const projectId = "android-apps-001";
const storagePath = `json_packages/${appId}/package.json`;
const idToken = "firebase-test-id-token";
const sourceJson = JSON.stringify([
  {
    questionText: "Question?",
    options: ["A", "B"],
    correctAnswer: "A"
  }
]);

function createFunctions(fetchImpl) {
  const originalFetch = global.fetch;
  global.fetch = fetchImpl;
  const restoreFetch = () => {
    global.fetch = originalFetch;
  };

  class HttpsError extends Error {
    constructor(code, message) {
      super(message);
      this.code = code;
    }
  }

  const onCall = (handler) => handler;
  const functions = {
    https: { onCall, HttpsError },
    runWith: () => ({ https: { onCall } })
  };
  const snapshots = {
    apps: {
      firebaseAuthTenantId: tenantId
    },
    tenant_auth_configs: {
      internalAppTenantId: appId,
      firebaseProjectId: projectId
    }
  };
  const db = {
    collection(name) {
      return {
        doc() {
          return {
            async get() {
              return {
                exists: true,
                data: () => snapshots[name]
              };
            }
          };
        }
      };
    }
  };
  const lifecycle = createContentLifecycleFunctions({
    functions,
    app: { options: { projectId } },
    fieldValue: {},
    db
  });
  return { lifecycle, HttpsError, restoreFetch };
}

function contextWithToken(token = idToken) {
  return {
    auth: {
      uid: "admin-user",
      token: {
        admin: true,
        aud: projectId,
        firebase: { tenant: tenantId }
      }
    },
    rawRequest: {
      headers: token ? { authorization: `Bearer ${token}` } : {}
    }
  };
}

test("validates staged JSON through the authenticated Cloudflare Worker and R2", async (t) => {
  const requests = [];
  const { lifecycle, restoreFetch } = createFunctions(async (url, options) => {
    requests.push({ url: String(url), options });
    if (String(url).includes("/api/object/meta?")) {
      return new Response(JSON.stringify({
        sizeBytes: Buffer.byteLength(sourceJson),
        contentType: "application/json",
        customMetadata: { appId, tenantId }
      }), { status: 200 });
    }
    if (String(url).includes("/content/")) {
      return new Response(sourceJson, { status: 200 });
    }
    throw new Error(`Unexpected Worker request: ${url}`);
  });
  t.after(restoreFetch);

  const result = await lifecycle.validateStagedJsonPackage(
    { appId, storagePath },
    contextWithToken()
  );

  assert.equal(result.success, true);
  assert.equal(result.questionCount, 1);
  assert.equal(result.fileSizeBytes, Buffer.byteLength(sourceJson));
  assert.equal(requests.length, 2);
  assert.equal(requests[0].options.headers.Authorization, `Bearer ${idToken}`);
  assert.equal(requests[0].options.method, "GET");
});

test("fails explicitly when the callable has no Firebase ID token for Worker access", async (t) => {
  let workerCalled = false;
  const { lifecycle, HttpsError, restoreFetch } = createFunctions(async () => {
    workerCalled = true;
    return new Response("{}", { status: 200 });
  });
  t.after(restoreFetch);

  await assert.rejects(
    lifecycle.validateStagedJsonPackage(
      { appId, storagePath },
      contextWithToken("")
    ),
    (error) => error instanceof HttpsError && error.code === "unauthenticated"
  );
  assert.equal(workerCalled, false);
});

test("publishMultiAppContent routes registered shard apps 001-009 on central project without skipping", async () => {
  const prevAdminUid = process.env.ADMIN_UID;
  process.env.ADMIN_UID = "verified-super-admin";
  try {
    const writes = [];
    const tenantConfigs = {
      "app-001": {
        internalAppTenantId: "app-001",
        firebaseProjectId: "android-apps-001",
        firebaseAuthTenantId: "tn-001"
      },
      "app-002": {
        internalAppTenantId: "app-002",
        firebaseProjectId: "android-apps-002",
        firebaseAuthTenantId: "tn-002"
      },
      "app-009": {
        internalAppTenantId: "app-009",
        firebaseProjectId: "android-apps-009",
        firebaseAuthTenantId: "tn-009"
      },
      "app-bad": {
        internalAppTenantId: "app-bad",
        firebaseProjectId: "android-apps-999",
        firebaseAuthTenantId: "tn-bad"
      }
    };
    const makeDocRef = (path) => ({
      path,
      collection: (sub) => makeCol(`${path}/${sub}`),
      async get() {
        const id = path.split("/").at(-1);
        const data = path.startsWith("tenant_auth_configs/") ? tenantConfigs[id] : undefined;
        return { exists: Boolean(data), data: () => data };
      }
    });
    const makeCol = (prefix) => ({
      doc: (id) => makeDocRef(`${prefix}/${id}`)
    });
    const db = {
      collection: makeCol,
      batch() {
        const pending = [];
        return {
          set(ref, data, opts) { pending.push({ op: "set", path: ref.path, data, opts }); },
          delete(ref) { pending.push({ op: "delete", path: ref.path }); },
          async commit() { writes.push(...pending); }
        };
      }
    };
    const onCall = (handler) => handler;
    const lifecycle = createContentLifecycleFunctions({
      functions: {
        https: { onCall, HttpsError: class extends Error { constructor(c, m) { super(m); this.code = c; } } },
        runWith: () => ({ https: { onCall } })
      },
      app: { options: { projectId: "android-apps-001" } },
      fieldValue: {},
      db
    });
    const result = await lifecycle.publishMultiAppContent(
      {
        action: "UPSERT",
        contentType: "POSTER",
        resourceId: "poster_central_test",
        targetAppIds: ["app-001", "app-002", "app-009", "app-bad"],
        payload: { title: "Central Test Poster" }
      },
      {
        auth: {
          uid: "verified-super-admin",
          token: {
            sub: "verified-super-admin",
            admin: true,
            superAdmin: true,
            email: "sobhadhanaraju2@gmail.com",
            email_verified: true,
            aud: "android-apps-001",
            firebase: { tenant: "APPSC-Group-2-ll5o9" }
          }
        }
      }
    );
    assert.deepEqual(result.skippedApps.map((s) => s.appId), ["app-bad"]);
    assert.equal(result.failedApps.length, 0);
    const app002Write = writes.find((w) => w.path === "apps/app-002/posters/poster_central_test");
    const app009Write = writes.find((w) => w.path === "apps/app-009/posters/poster_central_test");
    assert.ok(app002Write, "app-002 must be published via central plane");
    assert.ok(app009Write, "app-009 must be published via central plane");
    assert.equal(app002Write.data.firebaseProjectId, "android-apps-002");
    assert.equal(app009Write.data.firebaseProjectId, "android-apps-009");
  } finally {
    if (prevAdminUid === undefined) delete process.env.ADMIN_UID;
    else process.env.ADMIN_UID = prevAdminUid;
  }
});

test("validateStagedJsonPackage accepts application/json; charset=utf-8 from Cloudflare Worker", async (t) => {
  const { lifecycle, restoreFetch } = createFunctions(async (url) => {
    if (String(url).includes("/api/object/meta?")) {
      return new Response(JSON.stringify({
        sizeBytes: Buffer.byteLength(sourceJson),
        contentType: "application/json; charset=utf-8",
        customMetadata: { appId, tenantId }
      }), { status: 200 });
    }
    if (String(url).includes("/content/")) {
      return new Response(sourceJson, { status: 200 });
    }
    throw new Error(`Unexpected Worker request: ${url}`);
  });
  t.after(restoreFetch);
  const result = await lifecycle.validateStagedJsonPackage({ appId, storagePath }, contextWithToken());
  assert.equal(result.success, true);
  assert.equal(result.questionCount, 1);
});

test("publishMultiAppContent supports centralized CURRENT_AFFAIRS_MCQ and CURRENT_AFFAIRS_URL delete with tombstones", async () => {
  const prevAdminUid = process.env.ADMIN_UID;
  process.env.ADMIN_UID = "verified-super-admin";
  try {
    const writes = [];
    const tenantConfigs = {
      "app-001": { internalAppTenantId: "app-001", firebaseProjectId: "android-apps-001", firebaseAuthTenantId: "tn-001" },
      "app-002": { internalAppTenantId: "app-002", firebaseProjectId: "android-apps-002", firebaseAuthTenantId: "tn-002" }
    };
    const makeDocRef = (path) => ({
      path,
      collection: (sub) => makeCol(`${path}/${sub}`),
      async get() {
        const id = path.split("/").at(-1);
        const data = path.startsWith("tenant_auth_configs/") ? tenantConfigs[id] : undefined;
        return { exists: Boolean(data), data: () => data };
      }
    });
    const makeCol = (prefix) => ({ doc: (id) => makeDocRef(`${prefix}/${id}`) });
    const db = {
      collection: makeCol,
      batch() {
        const pending = [];
        return {
          set(ref, data, opts) { pending.push({ op: "set", path: ref.path, data, opts }); },
          delete(ref) { pending.push({ op: "delete", path: ref.path }); },
          async commit() { writes.push(...pending); }
        };
      }
    };
    const onCall = (handler) => handler;
    const lifecycle = createContentLifecycleFunctions({
      functions: {
        https: { onCall, HttpsError: class extends Error { constructor(c, m) { super(m); this.code = c; } } },
        runWith: () => ({ https: { onCall } })
      },
      app: { options: { projectId: "android-apps-001" } },
      fieldValue: {},
      db
    });
    const ctx = {
      auth: {
        uid: "verified-super-admin",
        token: {
          sub: "verified-super-admin",
          admin: true,
          superAdmin: true,
          email: "sobhadhanaraju2@gmail.com",
          email_verified: true,
          aud: "android-apps-001",
          firebase: { tenant: "APPSC-Group-2-ll5o9" }
        }
      }
    };
    const delResult = await lifecycle.publishMultiAppContent(
      { action: "DELETE", contentType: "CURRENT_AFFAIRS_MCQ", resourceId: "ca_mcq_1", targetAppIds: ["app-001", "app-002"] },
      ctx
    );
    assert.equal(delResult.success, true);
    assert.ok(writes.some((w) => w.op === "delete" && w.path === "apps/app-001/current_affairs_questions/ca_mcq_1"));
    assert.ok(writes.some((w) => w.op === "delete" && w.path === "apps/app-002/current_affairs_questions/ca_mcq_1"));
    assert.ok(writes.some((w) => w.op === "set" && w.path === "content_tombstones/CURRENT_AFFAIRS_MCQ__ca_mcq_1"));
    assert.ok(writes.some((w) => w.op === "set" && w.path === "content_sync_meta/live_version"));
  } finally {
    if (prevAdminUid === undefined) delete process.env.ADMIN_UID;
    else process.env.ADMIN_UID = prevAdminUid;
  }
});

test("translateEducationalContent validates auth, rejects legacy ur, passes en, and guards foreign scripts", async () => {
  const onCall = (handler) => handler;
  const lifecycle = createContentLifecycleFunctions({
    functions: {
      https: { onCall, HttpsError: class extends Error { constructor(c, m) { super(m); this.code = c; } } },
      runWith: () => ({ https: { onCall } })
    },
    app: { options: { projectId: "android-apps-001" } },
    fieldValue: {},
    db: { collection: () => ({ doc: () => ({}) }) }
  });

  await assert.rejects(
    () => lifecycle.translateEducationalContent({ text: "Hello", targetLanguageCode: "te" }, {}),
    (err) => err.code === "unauthenticated"
  );

  await assert.rejects(
    () => lifecycle.translateEducationalContent({ text: "Hello", targetLanguageCode: "ur" }, { auth: { uid: "u1" } }),
    (err) => err.code === "invalid-argument"
  );

  const enRes = await lifecycle.translateEducationalContent(
    { text: "Constitution of India", targetLanguageCode: "en" },
    { auth: { uid: "u1" } }
  );
  assert.equal(enRes.translatedText, "Constitution of India");
  assert.equal(enRes.usedFallback, false);

  const originalFetch = global.fetch;
  global.fetch = async () => new Response(JSON.stringify([[["भारत का संविधान", "Constitution of India"]]]), { status: 200 });
  try {
    const mismatchRes = await lifecycle.translateEducationalContent(
      { text: "Constitution of India", targetLanguageCode: "te" },
      { auth: { uid: "u1" } }
    );
    assert.equal(mismatchRes.usedFallback, true);
    assert.equal(mismatchRes.translatedText, "Constitution of India");
    assert.match(mismatchRes.errorMessage, /Foreign script/i);
  } finally {
    global.fetch = originalFetch;
  }
});
