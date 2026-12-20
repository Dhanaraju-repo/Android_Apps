import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { generateKeyPairSync, sign } from "node:crypto";

const workerUrl = new URL("../src/index.js", import.meta.url);
const source = await readFile(workerUrl, "utf8");
const { default: worker } = await import(workerUrl);
const { privateKey, publicKey } = generateKeyPairSync("rsa", { modulusLength: 2048 });
const jwk = { ...publicKey.export({ format: "jwk" }), kid: "test-key", alg: "RS256", use: "sig" };
const originalFetch = globalThis.fetch;
let studentProfile = null;
globalThis.fetch = async (input, init) => {
  if (String(input) === "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com") {
    return new Response(JSON.stringify({ keys: [jwk] }), {
      status: 200,
      headers: { "Cache-Control": "public, max-age=3600" },
    });
  }
  if (String(input).startsWith("https://firestore.googleapis.com/")) {
    const url = new URL(String(input));
    if (studentProfile && url.pathname.endsWith(`/apps/${studentProfile.appId}/users/${studentProfile.uid}`)) {
      return Response.json({
        fields: {
          appId: { stringValue: studentProfile.appId },
          firebaseAuthTenantId: { stringValue: "admin-tenant" },
          firebaseProjectId: { stringValue: "android-apps-001" },
          uid: { stringValue: studentProfile.uid },
          isProSubscribed: { booleanValue: studentProfile.active },
          isSubscriptionCancelled: { booleanValue: false },
          expiresAt: { integerValue: String(Date.now() + 60 * 60 * 1000) },
        },
      });
    }
    return new Response("", { status: 404 });
  }
  return originalFetch(input, init);
};

function createToken(overrides = {}) {
  const now = Math.floor(Date.now() / 1000);
  const header = Buffer.from(JSON.stringify({ alg: "RS256", kid: jwk.kid })).toString("base64url");
  const payload = Buffer.from(JSON.stringify({
    aud: "android-apps-001",
    iss: "https://securetoken.google.com/android-apps-001",
    sub: "admin-user",
    iat: now,
    exp: now + 3600,
    email: "admin@example.com",
    email_verified: true,
    firebase: { tenant: "admin-tenant", sign_in_provider: "password" },
    ...overrides,
  })).toString("base64url");
  const signingInput = `${header}.${payload}`;
  const signature = sign("RSA-SHA256", Buffer.from(signingInput), privateKey).toString("base64url");
  return `${signingInput}.${signature}`;
}

function createEnvironment({ failWrite = false, hideStoredObject = false, failDocumentWrite = false } = {}) {
  const objects = new Map();
  const documentObjects = new Map();
  const multipartUploads = new Map();
  function makeStoredObject(key, stored) {
    return {
      size: stored.bytes.byteLength,
      httpEtag: `"${key}"`,
      range: null,
      httpMetadata: { contentType: stored.contentType },
      customMetadata: stored.customMetadata || {},
      body: new Blob([stored.bytes]).stream(),
      writeHttpMetadata(headers) {
        headers.set("Content-Type", stored.contentType);
      },
    };
  }
  return {
    objects,
    documentObjects,
    multipartUploads,
    env: {
      FIREBASE_PROJECT_ID: "android-apps-001",
      FIREBASE_TENANT_ID: "admin-tenant",
      ADMIN_UID: "admin-user",
      PUBLIC_ASSETS_URL: "https://cdn.example.test",
      ASSETS_BUCKET: {
        async put(key, value, options) {
          if (failWrite) throw new Error("simulated R2 permission denied");
          objects.set(key, {
            bytes: new Uint8Array(value),
            contentType: options.httpMetadata.contentType,
          });
        },
        async head(key) {
          if (hideStoredObject) return null;
          const object = objects.get(key);
          return object ? { size: object.bytes.byteLength } : null;
        },
      },
      CONTENT_BUCKET: {
        async head(key) {
          const object = objects.get(key);
          return object ? { size: object.bytes.byteLength } : null;
        },
        async delete(key) {
          objects.delete(key);
        },
      },
      DOCUMENTS_BUCKET: {
        async put(key, value, options) {
          if (failDocumentWrite) throw new Error("simulated R2 document permission denied");
          documentObjects.set(key, {
            bytes: new Uint8Array(value),
            contentType: options.httpMetadata.contentType,
            cacheControl: options.httpMetadata.cacheControl,
            customMetadata: options.customMetadata,
          });
        },
        async head(key) {
          const stored = documentObjects.get(key);
          return stored ? makeStoredObject(key, stored) : null;
        },
        async get(key) {
          const stored = documentObjects.get(key);
          return stored ? makeStoredObject(key, stored) : null;
        },
        async delete(key) {
          documentObjects.delete(key);
        },
        async createMultipartUpload(key, options) {
          const uploadId = `upload-${multipartUploads.size + 1}`;
          multipartUploads.set(uploadId, { key, options, parts: new Map() });
          return {
            key,
            uploadId,
          };
        },
        resumeMultipartUpload(key, uploadId) {
          const upload = multipartUploads.get(uploadId);
          if (!upload || upload.key !== key) throw new Error("multipart upload not found");
          return {
            async uploadPart(partNumber, bytes) {
              const partBytes = new Uint8Array(bytes);
              upload.parts.set(partNumber, partBytes);
              return { partNumber, etag: `"part-${partNumber}"` };
            },
            async complete(parts) {
              const bytes = Buffer.concat(parts.map((part) => Buffer.from(upload.parts.get(part.partNumber))));
              const stored = {
                bytes,
                contentType: upload.options.httpMetadata.contentType,
                cacheControl: upload.options.httpMetadata.cacheControl,
                customMetadata: upload.options.customMetadata,
              };
              documentObjects.set(key, stored);
              multipartUploads.delete(uploadId);
              return { size: bytes.byteLength, httpEtag: `"${key}"` };
            },
            async abort() {
              multipartUploads.delete(uploadId);
            },
          };
        },
      },
    },
  };
}

async function uploadImage(
  env,
  key,
  contentType = "image/jpeg",
  bytes = Uint8Array.from([
  0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01,
  ]),
  additionalHeaders = {}
) {
  return worker.fetch(new Request(
    `https://worker.example.test/api/upload/asset?key=${encodeURIComponent(key)}`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${createToken()}`,
        "Content-Type": contentType,
        "X-App-Id": "andhra-pradesh-appsc-group-2",
        ...additionalHeaders,
      },
      body: bytes,
    }
  ), env);
}

test.after(() => {
  globalThis.fetch = originalFetch;
});

test("authenticated R2 delete is idempotent and reports whether an object existed", async () => {
  const { env, objects } = createEnvironment();
  const key = "json_packages/andhra-pradesh-appsc-group-2/delete-test.json";
  const request = () => worker.fetch(new Request(
    `https://worker.example.test/api/object?bucket=learning-app-content&key=${encodeURIComponent(key)}`,
    {
      method: "DELETE",
      headers: { Authorization: `Bearer ${createToken()}` },
    }
  ), env);

  const absentResponse = await request();
  assert.equal(absentResponse.status, 200);
  assert.equal((await absentResponse.json()).deleted, false);

  objects.set(key, { bytes: Uint8Array.from([1, 2, 3]), contentType: "application/json" });
  const existingResponse = await request();
  assert.equal(existingResponse.status, 200);
  assert.equal((await existingResponse.json()).deleted, true);
  assert.equal(objects.has(key), false);
});

for (const entityType of ["subject", "unit", "topic", "poster", "carousel"]) {
  test(`uploads and verifies the ${entityType} image object in R2`, async () => {
    const { env, objects } = createEnvironment();
    const key = `apps/andhra-pradesh-appsc-group-2/media_assets/${entityType}_test.jpg`;

    const response = await uploadImage(env, key);
    const result = await response.json();

    assert.equal(response.status, 200);
    assert.equal(result.key, key);
    assert.equal(result.sizeBytes, 12);
    assert.equal(result.url, `https://cdn.example.test/${key}`);
    assert.equal(objects.get(key).bytes.byteLength, 12);
    assert.equal(objects.get(key).contentType, "image/jpeg");
  });
}

test("accepts PNG, WebP, and the image/jpg compatibility alias", async () => {
  const cases = [
    {
      type: "image/png",
      bytes: Uint8Array.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0]),
      storedType: "image/png",
    },
    {
      type: "image/webp",
      bytes: Uint8Array.from([0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50]),
      storedType: "image/webp",
    },
    {
      type: "image/jpg",
      bytes: Uint8Array.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01]),
      storedType: "image/jpeg",
    },
  ];

  for (const [index, image] of cases.entries()) {
    const { env, objects } = createEnvironment();
    const key = `apps/andhra-pradesh-appsc-group-2/media_assets/format_${index}.img`;
    const response = await uploadImage(env, key, image.type, image.bytes);

    assert.equal(response.status, 200);
    assert.equal(objects.get(key).contentType, image.storedType);
  }
});

test("rejects images whose declared MIME type does not match their file signature", async () => {
  const { env, objects } = createEnvironment();
  const response = await uploadImage(
    env,
    "apps/andhra-pradesh-appsc-group-2/media_assets/mismatched_type.png",
    "image/png"
  );
  const result = await response.json();

  assert.equal(response.status, 415);
  assert.equal(result.error, "IMAGE_TYPE_MISMATCH");
  assert.equal(objects.size, 0);
});

test("rejects oversized uploads before reading the image body", async () => {
  const { env, objects } = createEnvironment();
  const response = await uploadImage(
    env,
    "apps/andhra-pradesh-appsc-group-2/media_assets/oversized.jpg",
    "image/jpeg",
    undefined,
    { "Content-Length": String(25 * 1024 * 1024 + 1) }
  );
  const result = await response.json();

  assert.equal(response.status, 413);
  assert.equal(result.error, "INVALID_SIZE");
  assert.equal(objects.size, 0);
});

test("rejects unsupported image formats with a clear response", async () => {
  const { env } = createEnvironment();
  const response = await uploadImage(
    env,
    "apps/andhra-pradesh-appsc-group-2/media_assets/unsupported.heic",
    "image/heic"
  );
  const result = await response.json();

  assert.equal(response.status, 415);
  assert.equal(result.error, "UNSUPPORTED_MEDIA_TYPE");
});

test("reports R2 write permission failures instead of returning upload success", async () => {
  const { env, objects } = createEnvironment({ failWrite: true });
  const response = await uploadImage(
    env,
    "apps/andhra-pradesh-appsc-group-2/media_assets/permission_failure.jpg"
  );
  const result = await response.json();

  assert.equal(response.status, 502);
  assert.equal(result.error, "ASSET_STORAGE_WRITE_FAILED");
  assert.equal(objects.size, 0);
});

test("does not report success when the written R2 object cannot be verified", async () => {
  const { env } = createEnvironment({ hideStoredObject: true });
  const response = await uploadImage(
    env,
    "apps/andhra-pradesh-appsc-group-2/media_assets/verification_failure.jpg"
  );
  const result = await response.json();

  assert.equal(response.status, 502);
  assert.equal(result.error, "ASSET_STORAGE_WRITE_FAILED");
});

test("returns CORS headers on upload errors for allowed admin origins", async () => {
  const { env } = createEnvironment({ failWrite: true });
  const request = new Request(
    "https://worker.example.test/api/upload/asset?key=apps%2Fandhra-pradesh-appsc-group-2%2Fmedia_assets%2Fcors_test.jpg",
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${createToken()}`,
        "Content-Type": "image/jpeg",
        Origin: "https://admin.learning-academy.in",
        "X-App-Id": "andhra-pradesh-appsc-group-2",
      },
      body: Uint8Array.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01]),
    }
  );
  const response = await worker.fetch(request, env);

  assert.equal(response.status, 502);
  assert.equal(response.headers.get("Access-Control-Allow-Origin"), "https://admin.learning-academy.in");
});

test("stores PDF in private R2 and returns only a protected Worker URL", async () => {
  const { env, documentObjects } = createEnvironment();
  const key = "pdf_documents/andhra-pradesh-appsc-group-2/history/unit_1/topic_2_notes.pdf";
  const pdfBytes = new TextEncoder().encode("%PDF-1.7\nprivate test document");
  const response = await worker.fetch(new Request(
    `https://worker.example.test/api/upload/document?key=${encodeURIComponent(key)}`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${createToken()}`,
        "Content-Type": "application/pdf",
        "X-App-Id": "andhra-pradesh-appsc-group-2",
      },
      body: pdfBytes,
    }
  ), env);
  const result = await response.json();

  assert.equal(response.status, 200);
  assert.equal(result.bucket, "learning-app-documents");
  assert.equal(result.key, key);
  assert.equal(result.sizeBytes, pdfBytes.byteLength);
  assert.equal(result.url, `https://worker.example.test/documents/${key}`);
  assert.equal(documentObjects.get(key).contentType, "application/pdf");
  assert.equal(documentObjects.get(key).cacheControl, "private, no-store");
});

test("reports private PDF R2 write failures instead of returning a usable URL", async () => {
  const { env, documentObjects } = createEnvironment({ failDocumentWrite: true });
  const key = "pdf_documents/andhra-pradesh-appsc-group-2/history/notes.pdf";
  const response = await worker.fetch(new Request(
    `https://worker.example.test/api/upload/document?key=${encodeURIComponent(key)}`,
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${createToken()}`,
        "Content-Type": "application/pdf",
        "X-App-Id": "andhra-pradesh-appsc-group-2",
      },
      body: new TextEncoder().encode("%PDF-1.7\nprivate test document"),
    }
  ), env);
  const result = await response.json();

  assert.equal(response.status, 502);
  assert.equal(result.error, "DOCUMENT_STORAGE_WRITE_FAILED");
  assert.equal(documentObjects.size, 0);
});

test("enforces the 3 GB maximum before starting a multipart PDF upload", async () => {
  const { env, multipartUploads } = createEnvironment();
  const response = await worker.fetch(new Request(
    "https://worker.example.test/api/upload/document/multipart/start",
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${createToken()}`,
        "Content-Type": "application/json",
        "X-App-Id": "andhra-pradesh-appsc-group-2",
      },
      body: JSON.stringify({
        key: "pdf_documents/andhra-pradesh-appsc-group-2/history/too_large.pdf",
        expectedSizeBytes: 3 * 1024 * 1024 * 1024 + 1,
      }),
    }
  ), env);
  const result = await response.json();

  assert.equal(response.status, 413);
  assert.equal(result.error, "INVALID_SIZE");
  assert.equal(multipartUploads.size, 0);
});

test("completes a verified multipart PDF in private R2", async () => {
  const { env, documentObjects } = createEnvironment();
  const key = "pdf_documents/andhra-pradesh-appsc-group-2/history/multipart.pdf";
  const pdfBytes = new Uint8Array(20 * 1024 * 1024 + 1);
  pdfBytes.set(new TextEncoder().encode("%PDF-1.7\n"));
  const expectedSizeBytes = pdfBytes.byteLength;
  const start = await worker.fetch(new Request(
    "https://worker.example.test/api/upload/document/multipart/start",
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${createToken()}`,
        "Content-Type": "application/json",
        "X-App-Id": "andhra-pradesh-appsc-group-2",
      },
      body: JSON.stringify({ key, expectedSizeBytes }),
    }
  ), env);
  const { uploadId } = await start.json();
  const part = await worker.fetch(new Request(
    `https://worker.example.test/api/upload/document/multipart/part?key=${encodeURIComponent(key)}&uploadId=${uploadId}&partNumber=1`,
    {
      method: "PUT",
      headers: { Authorization: `Bearer ${createToken()}`, "Content-Type": "application/pdf" },
      body: pdfBytes,
    }
  ), env);
  const partResult = await part.json();
  const response = await worker.fetch(new Request(
    "https://worker.example.test/api/upload/document/multipart/complete",
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${createToken()}`,
        "Content-Type": "application/json",
        "X-App-Id": "andhra-pradesh-appsc-group-2",
      },
      body: JSON.stringify({
        key,
        uploadId,
        expectedSizeBytes,
        parts: [{ partNumber: 1, etag: partResult.etag, sizeBytes: pdfBytes.byteLength }],
      }),
    }
  ), env);
  const result = await response.json();

  assert.equal(start.status, 200);
  assert.equal(part.status, 200);
  assert.equal(response.status, 200);
  assert.equal(result.sizeBytes, expectedSizeBytes);
  assert.equal(result.url, `https://worker.example.test/documents/${key}`);
  assert.equal(documentObjects.get(key).contentType, "application/pdf");
});

test("does not publish an incomplete multipart PDF whose bytes differ from the declared size", async () => {
  const { env, documentObjects } = createEnvironment();
  const key = "pdf_documents/andhra-pradesh-appsc-group-2/history/incomplete.pdf";
  const expectedSizeBytes = 20 * 1024 * 1024 + 1;
  const start = await worker.fetch(new Request(
    "https://worker.example.test/api/upload/document/multipart/start",
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${createToken()}`,
        "Content-Type": "application/json",
        "X-App-Id": "andhra-pradesh-appsc-group-2",
      },
      body: JSON.stringify({ key, expectedSizeBytes }),
    }
  ), env);
  const { uploadId } = await start.json();
  const pdfPart = new TextEncoder().encode("%PDF-1.7\nincomplete");
  const part = await worker.fetch(new Request(
    `https://worker.example.test/api/upload/document/multipart/part?key=${encodeURIComponent(key)}&uploadId=${uploadId}&partNumber=1`,
    {
      method: "PUT",
      headers: { Authorization: `Bearer ${createToken()}`, "Content-Type": "application/pdf" },
      body: pdfPart,
    }
  ), env);
  const partResult = await part.json();
  const response = await worker.fetch(new Request(
    "https://worker.example.test/api/upload/document/multipart/complete",
    {
      method: "POST",
      headers: {
        Authorization: `Bearer ${createToken()}`,
        "Content-Type": "application/json",
        "X-App-Id": "andhra-pradesh-appsc-group-2",
      },
      body: JSON.stringify({
        key,
        uploadId,
        expectedSizeBytes,
        parts: [{ partNumber: 1, etag: partResult.etag, sizeBytes: pdfPart.byteLength }],
      }),
    }
  ), env);
  const result = await response.json();

  assert.equal(part.status, 200);
  assert.equal(response.status, 413);
  assert.equal(result.error, "INVALID_SIZE");
  assert.equal(documentObjects.has(key), false);
});

test("serves a stored PDF only to subscribed users of its matching exam app", async () => {
  const { env, documentObjects } = createEnvironment();
  const appId = "andhra-pradesh-appsc-group-2";
  const key = `pdf_documents/${appId}/history/unit_1/topic_2_notes.pdf`;
  const pdfBytes = new TextEncoder().encode("%PDF-1.7\nprivate student document");
  documentObjects.set(key, {
    bytes: pdfBytes,
    contentType: "application/pdf",
    cacheControl: "private, no-store",
  });
  studentProfile = { appId, uid: "subscribed-student", active: true };

  try {
    const response = await worker.fetch(new Request(`https://worker.example.test/documents/${key}`, {
      headers: {
        Authorization: `Bearer ${createToken({ sub: studentProfile.uid, email: "student@example.com" })}`,
        "X-App-Id": appId,
        Origin: "https://admin.learning-academy.in",
      },
    }), env);
    const body = new Uint8Array(await response.arrayBuffer());

    assert.equal(response.status, 200);
    assert.equal(response.headers.get("Content-Type"), "application/pdf");
    assert.equal(response.headers.get("Cache-Control"), "private, no-store, no-cache, must-revalidate");
    assert.equal(response.headers.get("Access-Control-Allow-Origin"), "https://admin.learning-academy.in");
    assert.deepEqual(body, pdfBytes);
  } finally {
    studentProfile = null;
  }
});

test("denies PDF access when the student subscription belongs to a different exam app", async () => {
  const { env, documentObjects } = createEnvironment();
  const appId = "andhra-pradesh-appsc-group-2";
  const key = `pdf_documents/${appId}/history/notes.pdf`;
  documentObjects.set(key, {
    bytes: new TextEncoder().encode("%PDF-1.7\nprivate student document"),
    contentType: "application/pdf",
    cacheControl: "private, no-store",
  });
  studentProfile = { appId: "another-exam-app-id", uid: "student-other-exam", active: true };

  try {
    const response = await worker.fetch(new Request(`https://worker.example.test/documents/${key}`, {
      headers: {
        Authorization: `Bearer ${createToken({ sub: studentProfile.uid, email: "student@example.com" })}`,
        "X-App-Id": appId,
      },
    }), env);
    const result = await response.json();

    assert.equal(response.status, 403);
    assert.equal(result.error, "SUBSCRIPTION_REQUIRED");
    assert.equal(result.code, "PROFILE_NOT_SUBSCRIBED");
  } finally {
    studentProfile = null;
  }
});
