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
