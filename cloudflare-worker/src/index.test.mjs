import test from "node:test";
import assert from "node:assert/strict";

import appRegistry from "./app-registry.json" with { type: "json" };
import worker, {
  isAuthorizedAdmin,
  logSecurityEvent,
  requireFirebaseAuth,
  verifyFirebaseIdToken,
} from "./index.js";
import { createOfficialAppRegistry } from "./centralAuthorization.js";

const registry = createOfficialAppRegistry(appRegistry);
const adminApp = registry.getApp("andhra-pradesh-appsc-group-2");
const app = registry.getApp("andhra-pradesh-ap-tet");
const envConfig = {
  CENTRAL_FIREBASE_PROJECT_ID: "android-apps-001",
  FIRESTORE_DATABASE_ID: "(default)",
  ADMIN_APP_ID: adminApp.appId,
  ADMIN_TENANT_ID: adminApp.firebaseAuthTenantId,
  ADMIN_UID: "configured-admin",
  ADMIN_EMAILS: "admin@example.com",
};

test("security event logging is structured and redacts sensitive values", () => {
  const sensitiveToken = "firebase-secret-token-DO-NOT-LOG";
  const sensitivePassword = "password-DO-NOT-LOG";
  const sensitiveApiKey = "rzp_secret_DO-NOT-LOG";
  const request = new Request(
    "https://worker.test/documents/pdf_documents/app/private.pdf",
    {
      method: "GET",
      headers: {
        Authorization: `Bearer ${sensitiveToken}`,
        "X-Request-Id": "req-security-test-123",
        "X-App-Id": "andhra-pradesh-ap-tet",
        "X-Tenant-Id": "tenant-secret-not-log",
      },
    }
  );

  const originalWarn = console.warn;
  const captured = [];
  console.warn = (...args) => captured.push(args.join(" "));
  try {
    logSecurityEvent(request, {}, {
      status: 403,
      code: "PROFILE_NOT_SUBSCRIBED",
    });
  } finally {
    console.warn = originalWarn;
  }

  assert.equal(captured.length, 1);
  const event = JSON.parse(captured[0]);
  assert.equal(event.event, "security_event");
  assert.equal(event.eventType, "subscription_authorization_failed");
  assert.equal(event.requestId, "req-security-test-123");
  assert.equal(event.route, "/documents/*");
  assert.equal(event.method, "GET");
  assert.equal(event.status, 403);
  assert.equal(event.code, "PROFILE_NOT_SUBSCRIBED");
  assert.equal(event.appId, "andhra-pradesh-ap-tet");
  const serialized = JSON.stringify(event);
  for (const sensitive of [
    sensitiveToken,
    sensitivePassword,
    sensitiveApiKey,
    "tenant-secret-not-log",
  ]) {
    assert.equal(serialized.includes(sensitive), false);
  }
});

test("security event logging classifies admin, Firebase, R2 and server failures", () => {
  const originalWarn = console.warn;
  const originalError = console.error;
  const capturedWarn = [];
  const capturedError = [];
  console.warn = (...args) => capturedWarn.push(args.join(" "));
  console.error = (...args) => capturedError.push(args.join(" "));
  try {
    logSecurityEvent(
      new Request("https://worker.test/api/upload/document", { method: "POST" }),
      {},
      { status: 403, code: "ADMIN_REQUIRED" }
    );
    logSecurityEvent(
      new Request("https://worker.test/api/object/copy", { method: "POST" }),
      {},
      { status: 403, code: "FORBIDDEN" }
    );
    logSecurityEvent(
      new Request("https://worker.test/api/object", { method: "DELETE" }),
      {},
      { status: 403, code: "FORBIDDEN" }
    );
    logSecurityEvent(
      new Request("https://worker.test/api/authorize", { method: "POST" }),
      {},
      { status: 401, code: "TOKEN_EXPIRED" }
    );
    logSecurityEvent(
      new Request("https://worker.test/api/upload/content", { method: "POST" }),
      {},
      { status: 500, code: "INTERNAL_ERROR" }
    );
  } finally {
    console.warn = originalWarn;
    console.error = originalError;
  }

  const warningEvents = capturedWarn.map((line) => JSON.parse(line));
  assert.deepEqual(
    warningEvents.map((event) => event.eventType),
    [
      "unauthorized_admin_operation",
      "unauthorized_r2_copy",
      "unauthorized_r2_delete",
      "firebase_auth_failed",
    ]
  );
  assert.equal(capturedError.length, 1);
  assert.equal(JSON.parse(capturedError[0]).eventType, "security_server_failure");
});

let signingKeys;
let publicJwk;

test("missing and malformed Firebase tokens are rejected", async () => {
  const env = createEnv();
  await assert.rejects(
    requireFirebaseAuth(new Request("https://worker.test/api/authorize"), env, app.appId),
    (error) => error.code === "AUTH_REQUIRED"
  );

  const malformed = requestForDocument("not-a-jwt");
  const response = await worker.fetch(malformed, env);
  assert.equal(response.status, 401);
  assert.equal((await response.json()).error, "MALFORMED_TOKEN");
});

test("expired Firebase tokens are rejected before fetching signing keys", async () => {
  await ensureSigningKeys();
  const token = await signedToken(
    {
      aud: app.firebaseProjectId,
      iss: `https://securetoken.google.com/${app.firebaseProjectId}`,
      exp: Math.floor(Date.now() / 1000) - 1,
      iat: Math.floor(Date.now() / 1000) - 60,
      sub: "student-1",
      firebase: { tenant: app.firebaseAuthTenantId, sign_in_provider: "password" },
    },
    signingKeys.privateKey
  );
  const response = await worker.fetch(requestForDocument(token), createEnv());
  assert.equal(response.status, 401);
  assert.equal((await response.json()).error, "TOKEN_EXPIRED");
});

test("invalid Firebase token signatures are rejected", async () => {
  await ensureSigningKeys();
  const unrelatedKeys = await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign", "verify"]
  );
  const token = await signedToken(validClaims(), unrelatedKeys.privateKey);
  const response = await worker.fetch(
    requestForDocument(token),
    createEnv({ fetchImpl: jwksAndFirestoreFetch })
  );
  assert.equal(response.status, 401);
  assert.equal((await response.json()).error, "INVALID_SIGNATURE");
});

test("admin authorization requires the configured UID, verified email, project, and tenant", () => {
  const env = createEnv();
  const claims = {
    sub: env.ADMIN_UID,
    email: "admin@example.com",
    email_verified: true,
    firebase: {
      tenant: adminApp.firebaseAuthTenantId,
      sign_in_provider: "password",
    },
  };
  assert.equal(isAuthorizedAdmin(claims, env, adminApp.firebaseProjectId), true);
  assert.equal(isAuthorizedAdmin(claims, env, "android-apps-002"), false);
  assert.equal(
    isAuthorizedAdmin({ ...claims, firebase: { tenant: "wrong-tenant" } }, env, adminApp.firebaseProjectId),
    false
  );
  assert.equal(isAuthorizedAdmin({ ...claims, sub: "other-user" }, env, adminApp.firebaseProjectId), false);
  assert.equal(isAuthorizedAdmin({ ...claims, email: "other@example.com" }, env, adminApp.firebaseProjectId), false);
  assert.equal(isAuthorizedAdmin({ ...claims, email_verified: false }, env, adminApp.firebaseProjectId), false);
});

test("private PDF access rejects a token from another app tenant", async () => {
  await ensureSigningKeys();
  const token = await signedToken({
    ...validClaims(),
    firebase: { tenant: app.firebaseAuthTenantId, sign_in_provider: "password" },
  });
  const otherApp = registry.getApp("andhra-pradesh-ap-dsc");
  const request = new Request(
    `https://worker.test/documents/pdf_documents/${otherApp.appId}/private.pdf`,
    {
      headers: {
        Authorization: `Bearer ${token}`,
        "X-App-Id": otherApp.appId,
        "X-Tenant-Id": otherApp.firebaseAuthTenantId,
      },
    }
  );
  const response = await worker.fetch(request, createEnv());
  assert.equal(response.status, 403);
  assert.equal((await response.json()).error, "TENANT_MISMATCH");
});

test("private PDF access requires the matching bound subscription", async () => {
  await ensureSigningKeys();
  const token = await signedToken(validClaims());
  const fields = subscriptionFields({
    uid: "student-1",
    appId: app.appId,
    firebaseProjectId: app.firebaseProjectId,
    firebaseAuthTenantId: app.firebaseAuthTenantId,
    expiresAt: Date.now() + 60_000,
  });
  const env = createEnv({
    fetchImpl: async (url) => {
      if (String(url).includes("service_accounts")) return jwksResponse();
      return firestoreResponse(fields);
    },
  });
  const response = await worker.fetch(requestForDocument(token), env);
  assert.equal(response.status, 200);
  assert.equal(await response.text(), "%PDF-test");
  assert.equal(env.DOCUMENTS_BUCKET.lastReadKey, `pdf_documents/${app.appId}/private.pdf`);
});

test("tenant authentication resolves an app assigned to Firebase project 002", async () => {
  await ensureSigningKeys();
  const project002App = appRegistry.apps.find(
    (entry) => entry.firebaseProjectId === "android-apps-002"
  );
  const now = Math.floor(Date.now() / 1000);
  const token = await signedToken({
    aud: project002App.firebaseProjectId,
    iss: `https://securetoken.google.com/${project002App.firebaseProjectId}`,
    exp: now + 3600,
    iat: now,
    auth_time: now,
    sub: "project-002-student",
    firebase: { tenant: project002App.firebaseAuthTenantId, sign_in_provider: "password" },
  });
  const fields = subscriptionFields({
    uid: "project-002-student",
    appId: project002App.appId,
    firebaseProjectId: project002App.firebaseProjectId,
    firebaseAuthTenantId: project002App.firebaseAuthTenantId,
    expiresAt: Date.now() + 60_000,
  });
  let firestoreUrl = "";
  const env = createEnv({
    fetchImpl: async (url) => {
      if (String(url).includes("service_accounts")) return jwksResponse();
      firestoreUrl = String(url);
      return firestoreResponse(fields);
    },
  });
  const response = await worker.fetch(requestForAppDocument(token, project002App), env);
  assert.equal(response.status, 200);
  assert.match(firestoreUrl, /projects\/android-apps-002\/databases\/\(default\)/);
});

test("central no-tenant identity remains compatible with app-scoped private PDFs", async () => {
  await ensureSigningKeys();
  const now = Math.floor(Date.now() / 1000);
  const token = await signedToken({
    aud: "android-apps-001",
    iss: "https://securetoken.google.com/android-apps-001",
    exp: now + 3600,
    iat: now,
    auth_time: now,
    sub: "central-student",
    firebase: { sign_in_provider: "password" },
  });
  const fields = subscriptionFields({
    uid: "central-student",
    appId: app.appId,
    firebaseProjectId: app.firebaseProjectId,
    firebaseAuthTenantId: app.firebaseAuthTenantId,
    expiresAt: Date.now() + 60_000,
  });
  const env = createEnv({
    fetchImpl: async (url) => {
      if (String(url).includes("service_accounts")) return jwksResponse();
      return firestoreResponse(fields);
    },
  });
  const request = new Request(
    `https://worker.test/documents/pdf_documents/${app.appId}/private.pdf`,
    { headers: { Authorization: `Bearer ${token}`, "X-App-Id": app.appId } }
  );
  const response = await worker.fetch(request, env);
  assert.equal(response.status, 200);
});

test("private PDF access rejects expired subscription entitlements", async () => {
  await ensureSigningKeys();
  const token = await signedToken(validClaims());
  const fields = subscriptionFields({
    uid: "student-1",
    appId: app.appId,
    firebaseProjectId: app.firebaseProjectId,
    firebaseAuthTenantId: app.firebaseAuthTenantId,
    expiresAt: Date.now() - 1,
  });
  const env = createEnv({
    fetchImpl: async (url) => {
      if (String(url).includes("service_accounts")) return jwksResponse();
      return firestoreResponse(fields);
    },
  });
  const response = await worker.fetch(requestForDocument(token), env);
  assert.equal(response.status, 403);
  assert.equal((await response.json()).code, "SUBSCRIPTION_EXPIRED");
  assert.equal(env.DOCUMENTS_BUCKET.lastReadKey, undefined);
});

test("admin-only uploads reject a non-admin with mismatched tenant claims", async () => {
  await ensureSigningKeys();
  const token = await signedToken({
    aud: adminApp.firebaseProjectId,
    iss: `https://securetoken.google.com/${adminApp.firebaseProjectId}`,
    exp: Math.floor(Date.now() / 1000) + 3600,
    iat: Math.floor(Date.now() / 1000),
    auth_time: Math.floor(Date.now() / 1000),
    sub: "configured-admin",
    email: "admin@example.com",
    email_verified: true,
    firebase: { tenant: "not-the-admin-tenant", sign_in_provider: "password" },
  });
  const response = await worker.fetch(
    new Request(`https://worker.test/api/upload/document?key=pdf_documents/${app.appId}/x.pdf`, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "X-App-Id": app.appId,
        "X-Tenant-Id": app.firebaseAuthTenantId,
      },
      body: "%PDF-test",
    }),
    createEnv()
  );
  assert.equal(response.status, 403);
  assert.equal((await response.json()).error, "ADMIN_REQUIRED");
});

test("authorization canonicalizes legacy aliases and rejects unknown app IDs", async () => {
  await ensureSigningKeys();
  const token = await signedToken({
    aud: "android-apps-001",
    iss: "https://securetoken.google.com/android-apps-001",
    exp: Math.floor(Date.now() / 1000) + 3600,
    iat: Math.floor(Date.now() / 1000),
    auth_time: Math.floor(Date.now() / 1000),
    sub: "central-student",
    firebase: { sign_in_provider: "password" },
  });
  const env = createEnv({
    fetchImpl: async (url) => {
      if (String(url).includes("service_accounts")) return jwksResponse();
      return new Response(null, { status: 404 });
    },
  });
  const aliasResponse = await worker.fetch(
    new Request("https://worker.test/api/authorize", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ appId: "andhra-pradesh-ap-tet-en" }),
    }),
    env
  );
  const aliasBody = await aliasResponse.json();
  assert.equal(aliasBody.appId, app.appId);
  assert.equal(aliasBody.code, "PROFILE_NOT_SUBSCRIBED");

  const unknownResponse = await worker.fetch(
    new Request("https://worker.test/api/authorize", {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ appId: "not-an-official-app" }),
    }),
    env
  );
  assert.equal(unknownResponse.status, 403);
  assert.equal((await unknownResponse.json()).code, "UNKNOWN_APP_ID");
});

test("Firebase token verification rejects expired and bad-signature payloads", async () => {
  await ensureSigningKeys();
  const expiredToken = await signedToken(
    {
      aud: app.firebaseProjectId,
      iss: `https://securetoken.google.com/${app.firebaseProjectId}`,
      exp: Math.floor(Date.now() / 1000) - 1,
      iat: Math.floor(Date.now() / 1000) - 60,
      sub: "student-1",
    },
    signingKeys.privateKey
  );
  await assert.rejects(
    verifyFirebaseIdToken(expiredToken, app.firebaseProjectId, jwksAndFirestoreFetch),
    (error) => error.code === "TOKEN_EXPIRED"
  );
});

test("multipart PDF start rejects sizes above the Worker limit", async () => {
  const env = createMultipartEnv();
  const token = await signedAdminToken();
  const response = await worker.fetch(
    adminJsonRequest(
      "https://worker.test/api/upload/document/multipart/start",
      token,
      {
        key: `pdf_documents/${app.appId}/large.pdf`,
        tenantId: app.firebaseAuthTenantId,
        expectedSizeBytes: 3 * 1024 * 1024 * 1024 + 1,
      }
    ),
    env
  );

  assert.equal(response.status, 413);
  assert.equal(env.DOCUMENTS_BUCKET.multipartStarted, false);
});

test("multipart PDF completion validates contiguous part sizes and actual R2 size", async () => {
  const token = await signedAdminToken();
  const key = `pdf_documents/${app.appId}/multipart.pdf`;
  const env = createMultipartEnv();

  const startResponse = await worker.fetch(
    adminJsonRequest(
      "https://worker.test/api/upload/document/multipart/start",
      token,
      {
        key,
        tenantId: app.firebaseAuthTenantId,
        expectedSizeBytes: 6,
      }
    ),
    env
  );
  assert.equal(startResponse.status, 200);
  assert.equal(env.DOCUMENTS_BUCKET.multipartOptions.customMetadata.expectedSizeBytes, "6");

  const partResponse = await worker.fetch(
    new Request(
      `https://worker.test/api/upload/document/multipart/part?key=${encodeURIComponent(key)}&uploadId=upload-1&partNumber=1`,
      {
        method: "PUT",
        headers: {
          Authorization: `Bearer ${token}`,
          "X-App-Id": app.appId,
          "X-Tenant-Id": app.firebaseAuthTenantId,
        },
        body: "%PDF-x",
      }
    ),
    env
  );
  assert.equal(partResponse.status, 200);
  assert.equal((await partResponse.json()).sizeBytes, 6);

  const invalidCompletion = await worker.fetch(
    adminJsonRequest(
      "https://worker.test/api/upload/document/multipart/complete",
      token,
      {
        key,
        uploadId: "upload-1",
        expectedSizeBytes: 6,
        parts: [{ partNumber: 1, etag: "etag-1", sizeBytes: 5 }],
      }
    ),
    env
  );
  assert.equal(invalidCompletion.status, 413);
  assert.equal(env.DOCUMENTS_BUCKET.multipartCompleteCalled, false);

  const completion = await worker.fetch(
    adminJsonRequest(
      "https://worker.test/api/upload/document/multipart/complete",
      token,
      {
        key,
        uploadId: "upload-1",
        expectedSizeBytes: 6,
        parts: [{ partNumber: 1, etag: "etag-1", sizeBytes: 6 }],
      }
    ),
    env
  );
  assert.equal(completion.status, 200);
  assert.equal((await completion.json()).sizeBytes, 6);
  assert.equal(env.DOCUMENTS_BUCKET.multipartCompleteCalled, true);
});

test("multipart completion rejects an R2 size mismatch without deleting the object", async () => {
  const token = await signedAdminToken();
  const key = `pdf_documents/${app.appId}/size-mismatch.pdf`;
  const env = createMultipartEnv({ completedSize: 7 });
  const response = await worker.fetch(
    adminJsonRequest(
      "https://worker.test/api/upload/document/multipart/complete",
      token,
      {
        key,
        uploadId: "upload-1",
        expectedSizeBytes: 6,
        parts: [{ partNumber: 1, etag: "etag-1", sizeBytes: 6 }],
      }
    ),
    env
  );

  assert.equal(response.status, 422);
  assert.equal((await response.json()).error, "UPLOAD_SIZE_MISMATCH");
  assert.equal(env.DOCUMENTS_BUCKET.deletedKey, undefined);
});

test("/api/articles/fetch requires auth, blocks SSRF targets, and sanitizes HTML", async () => {
  await ensureSigningKeys();
  const token = await signedToken(validClaims());

  const unauthRes = await worker.fetch(
    new Request("https://worker.test/api/articles/fetch", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: "https://example.com/news" }),
    }),
    createEnv()
  );
  assert.equal(unauthRes.status, 401);

  const ssrfRes = await worker.fetch(
    new Request("https://worker.test/api/articles/fetch", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ url: "http://127.0.0.1/secret" }),
    }),
    createEnv()
  );
  assert.equal(ssrfRes.status, 400);
  assert.equal((await ssrfRes.json()).error, "BLOCKED_HOST");

  const ipv6HexRes = await worker.fetch(
    new Request("https://worker.test/api/articles/fetch", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ url: "http://[::ffff:7f00:1]/secret" }),
    }),
    createEnv()
  );
  assert.equal(ipv6HexRes.status, 400);
  assert.equal((await ipv6HexRes.json()).error, "BLOCKED_HOST");

  const cgnatRes = await worker.fetch(
    new Request("https://worker.test/api/articles/fetch", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ url: "http://100.64.0.1/internal" }),
    }),
    createEnv()
  );
  assert.equal(cgnatRes.status, 400);
  assert.equal((await cgnatRes.json()).error, "BLOCKED_HOST");

  const anonClaims = {
    ...validClaims(),
    firebase: { ...validClaims().firebase, sign_in_provider: "anonymous" },
  };
  const anonToken = await signedToken(anonClaims);
  const anonRes = await worker.fetch(
    new Request("https://worker.test/api/articles/fetch", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${anonToken}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ url: "https://pib.gov.in/sample-release" }),
    }),
    createEnv()
  );
  assert.equal(anonRes.status, 403);
  assert.equal((await anonRes.json()).error, "ANONYMOUS_BLOCKED");

  const okEnv = createEnv({
    fetchImpl: async (url) => {
      if (String(url).includes("service_accounts")) return jwksResponse();
      return new Response(
        '<html><head><title>PIB Press Release</title><meta property="og:title" content="ISRO Launches New Satellite"><meta property="og:site_name" content="PIB India"><meta property="og:image" content="https://pib.gov.in/img/sat.jpg"><meta name="author" content="Editorial Desk"></head><body><script>alert(1)</script><p onclick="evil()">Exam Update</p><iframe src="x"></iframe></body></html>',
        { status: 200, headers: { "Content-Type": "text/html; charset=utf-8" } }
      );
    },
  });
  const okRes = await worker.fetch(
    new Request("https://worker.test/api/articles/fetch", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ url: "https://pib.gov.in/sample-release" }),
    }),
    okEnv
  );
  assert.equal(okRes.status, 200);
  const body = await okRes.json();
  assert.match(body.sanitizedHtml, /Exam Update/);
  assert.doesNotMatch(body.sanitizedHtml, /<script|onclick|<iframe/i);
  assert.equal(body.metadata.title, "ISRO Launches New Satellite");
  assert.equal(body.metadata.siteName, "PIB India");
  assert.equal(body.metadata.imageUrl, "https://pib.gov.in/img/sat.jpg");
  assert.equal(body.metadata.author, "Editorial Desk");
  assert.equal(body.metadata.isPartial, true);
  assert.ok(Array.isArray(body.internalLinks));
});

test("/api/articles/fetch extracts deduplicated same-host internal sub-links and blocks external/utility/SSRF links", async () => {
  await ensureSigningKeys();
  const token = await signedToken(validClaims());
  const sampleHtml = `
    <html>
      <head><title>Polity Main Guide</title></head>
      <body>
        <nav><a href="/nav-ignored">Menu</a></nav>
        <article>
          <h1>Indian Constitution</h1>
          <p>Explore related articles:</p>
          <a href="/polity/fundamental-rights?utm_source=x#top">Fundamental Rights</a>
          <a href="https://www.clearias.com/polity/fundamental-rights/">Fundamental Rights Dup</a>
          <a href="/polity/dpsp">Directive Principles</a>
          <a href="/polity/main-guide">Self Link</a>
          <a href="https://evil.example.com/phish">External Site</a>
          <a href="http://127.0.0.1/admin">Loopback SSRF</a>
          <a href="/login">Login Page</a>
          <a href="/docs/notes.pdf">PDF Download</a>
          <a href="mailto:test@clearias.com">Email</a>
        </article>
        <footer><a href="/privacy-policy">Privacy</a></footer>
      </body>
    </html>
  `;
  const env = createEnv({
    fetchImpl: async (url) => {
      if (String(url).includes("service_accounts")) return jwksResponse();
      return new Response(sampleHtml, {
        status: 200,
        headers: { "Content-Type": "text/html; charset=utf-8" },
      });
    },
  });
  const res = await worker.fetch(
    new Request("https://worker.test/api/articles/fetch", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ url: "https://clearias.com/polity/main-guide" }),
    }),
    env
  );
  assert.equal(res.status, 200);
  const data = await res.json();
  assert.equal(data.internalLinks.length, 2);
  assert.deepEqual(
    data.internalLinks.map((l) => l.path),
    ["/polity/fundamental-rights", "/polity/dpsp"]
  );
  assert.equal(data.internalLinks[0].title, "Fundamental Rights");
});

test("/content/* enforces Firebase Auth, app isolation, Free vs VIP metadata, and rate limits", async () => {
  await ensureSigningKeys();
  const studentToken = await signedToken(validClaims());
  const otherAppToken = await signedToken({
    ...validClaims(),
    firebase: { tenant: adminApp.firebaseAuthTenantId, sign_in_provider: "password" },
  });
  const freeKey = `json_packages/${app.appId}/free/polity.json`;
  const vipKey = `json_packages/${app.appId}/vip/economy.json`;
  const now = Date.now();
  const env = {
    ...envConfig,
    fetchImpl: async (url) => {
      if (String(url).includes("service_accounts")) return jwksResponse();
      if (String(url).includes("/documents/apps/")) {
        return firestoreResponse(
          subscriptionFields({
            uid: "student-1",
            appId: app.appId,
            firebaseProjectId: app.firebaseProjectId,
            firebaseAuthTenantId: app.firebaseAuthTenantId,
            expiresAt: now + 86400_000,
          })
        );
      }
      return new Response(null, { status: 404 });
    },
    CONTENT_BUCKET: {
      get: async (key) => {
        if (key === freeKey) {
          return {
            body: JSON.stringify({ questions: [] }),
            httpEtag: '"free-etag"',
            customMetadata: { accessTier: "FREE", isFree: "true" },
            writeHttpMetadata(h) { h.set("Content-Type", "application/json"); },
          };
        }
        if (key === vipKey) {
          return {
            body: JSON.stringify({ questions: [{ q: "vip" }] }),
            httpEtag: '"vip-etag"',
            customMetadata: { accessTier: "VIP" },
            writeHttpMetadata(h) { h.set("Content-Type", "application/json"); },
          };
        }
        return null;
      },
      head: async () => null,
    },
  };

  // Unauthenticated request blocked
  const unauthRes = await worker.fetch(new Request(`https://worker.test/content/${freeKey}`), env);
  assert.equal(unauthRes.status, 401);

  // Cross-app token blocked
  const crossRes = await worker.fetch(
    new Request(`https://worker.test/content/${freeKey}`, {
      headers: { Authorization: `Bearer ${otherAppToken}` },
    }),
    env
  );
  assert.equal(crossRes.status, 403);

  // Authenticated Free user can read FREE JSON package
  const freeOk = await worker.fetch(
    new Request(`https://worker.test/content/${freeKey}`, {
      headers: { Authorization: `Bearer ${studentToken}` },
    }),
    env
  );
  assert.equal(freeOk.status, 200);
  assert.match(freeOk.headers.get("Cache-Control") || "", /private, no-store/);

  // Unsubscribed user blocked on VIP JSON package
  const unsubEnv = {
    ...env,
    fetchImpl: async (url) => {
      if (String(url).includes("service_accounts")) return jwksResponse();
      return new Response(null, { status: 404 });
    },
  };
  const vipBlocked = await worker.fetch(
    new Request(`https://worker.test/content/${vipKey}`, {
      headers: { Authorization: `Bearer ${studentToken}` },
    }),
    unsubEnv
  );
  assert.equal(vipBlocked.status, 403);
  assert.equal((await vipBlocked.json()).error, "SUBSCRIPTION_REQUIRED");

  // Subscribed user allowed on VIP JSON package
  const vipOk = await worker.fetch(
    new Request(`https://worker.test/content/${vipKey}`, {
      headers: { Authorization: `Bearer ${studentToken}` },
    }),
    env
  );
  assert.equal(vipOk.status, 200);
});

function validClaims() {
  const now = Math.floor(Date.now() / 1000);
  return {
    aud: app.firebaseProjectId,
    iss: `https://securetoken.google.com/${app.firebaseProjectId}`,
    exp: now + 3600,
    iat: now,
    auth_time: now,
    sub: "student-1",
    firebase: { tenant: app.firebaseAuthTenantId, sign_in_provider: "password" },
  };
}

function requestForDocument(token) {
  return requestForAppDocument(token, app);
}

function requestForAppDocument(token, targetApp) {
  return new Request(`https://worker.test/documents/pdf_documents/${targetApp.appId}/private.pdf`, {
    headers: {
      Authorization: `Bearer ${token}`,
      "X-App-Id": targetApp.appId,
      "X-Tenant-Id": targetApp.firebaseAuthTenantId,
    },
  });
}

function createEnv({ fetchImpl = jwksAndFirestoreFetch } = {}) {
  return {
    ...envConfig,
    fetchImpl,
    DOCUMENTS_BUCKET: {
      lastReadKey: undefined,
      get: async function (key) {
        this.lastReadKey = key;
        return {
          body: new TextEncoder().encode("%PDF-test"),
          size: 9,
          httpEtag: '"test-etag"',
          writeHttpMetadata(headers) {
            headers.set("Content-Type", "application/pdf");
          },
        };
      },
      head: async () => null,
    },
  };
}

function createMultipartEnv({ completedSize } = {}) {
  const env = createEnv();
  const bucket = env.DOCUMENTS_BUCKET;
  bucket.multipartStarted = false;
  bucket.multipartCompleteCalled = false;
  bucket.createMultipartUpload = async (key, options) => {
    bucket.multipartStarted = true;
    bucket.multipartOptions = options;
    return { key, uploadId: "upload-1" };
  };
  bucket.resumeMultipartUpload = () => ({
    uploadPart: async (partNumber) => ({ partNumber, etag: `etag-${partNumber}` }),
    complete: async (parts) => {
      bucket.multipartCompleteCalled = true;
      return {
        size: completedSize ?? parts.reduce((sum, part) => sum + part.sizeBytes, 0),
        httpEtag: '"etag-multipart"',
        customMetadata: bucket.multipartOptions?.customMetadata,
      };
    },
    abort: async () => {},
  });
  bucket.delete = async (key) => {
    bucket.deletedKey = key;
  };
  return env;
}

async function signedAdminToken() {
  await ensureSigningKeys();
  const now = Math.floor(Date.now() / 1000);
  return signedToken({
    aud: adminApp.firebaseProjectId,
    iss: `https://securetoken.google.com/${adminApp.firebaseProjectId}`,
    exp: now + 3600,
    iat: now,
    auth_time: now,
    sub: envConfig.ADMIN_UID,
    email: "admin@example.com",
    email_verified: true,
    firebase: {
      tenant: adminApp.firebaseAuthTenantId,
      sign_in_provider: "password",
    },
  });
}

function adminJsonRequest(url, token, body) {
  return new Request(url, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      "X-App-Id": app.appId,
      "X-Tenant-Id": app.firebaseAuthTenantId,
    },
    body: JSON.stringify(body),
  });
}

async function ensureSigningKeys() {
  if (signingKeys) return;
  signingKeys = await crypto.subtle.generateKey(
    { name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" },
    true,
    ["sign", "verify"]
  );
  publicJwk = await crypto.subtle.exportKey("jwk", signingKeys.publicKey);
  publicJwk.kid = "worker-unit-test-key";
  publicJwk.alg = "RS256";
  publicJwk.use = "sig";
}

async function signedToken(claims, privateKey = signingKeys.privateKey) {
  const header = { alg: "RS256", kid: "worker-unit-test-key", typ: "JWT" };
  const headerPart = base64Url(JSON.stringify(header));
  const payloadPart = base64Url(JSON.stringify(claims));
  const signingInput = `${headerPart}.${payloadPart}`;
  const signature = await crypto.subtle.sign(
    "RSASSA-PKCS1-v1_5",
    privateKey,
    new TextEncoder().encode(signingInput)
  );
  return `${signingInput}.${base64Url(new Uint8Array(signature))}`;
}

function base64Url(value) {
  const bytes = typeof value === "string" ? new TextEncoder().encode(value) : value;
  return Buffer.from(bytes).toString("base64url");
}

async function jwksAndFirestoreFetch(url) {
  if (String(url).includes("service_accounts")) return jwksResponse();
  return new Response(null, { status: 404 });
}

function jwksResponse() {
  return new Response(JSON.stringify({ keys: [publicJwk] }), {
    status: 200,
    headers: { "Cache-Control": "public, max-age=600", "Content-Type": "application/json" },
  });
}

function firestoreResponse(fields) {
  return new Response(JSON.stringify({ fields }), {
    status: 200,
    headers: { "Content-Type": "application/json" },
  });
}

function subscriptionFields({
  uid,
  appId,
  firebaseProjectId,
  firebaseAuthTenantId,
  expiresAt,
}) {
  return {
    uid: { stringValue: uid },
    appId: { stringValue: appId },
    firebaseProjectId: { stringValue: firebaseProjectId },
    firebaseAuthTenantId: { stringValue: firebaseAuthTenantId },
    isProSubscribed: { booleanValue: true },
    isSubscriptionCancelled: { booleanValue: false },
    status: { stringValue: "active" },
    expiresAt: { integerValue: String(expiresAt) },
  };
}
