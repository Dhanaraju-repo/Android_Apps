/**
 * Learning App Cloudflare Worker (Firebase Auth + Firestore + Cloudflare R2 + CDN)
 *
 * Deployed URL: https://app-api.learning-academy.in
 *
 * R2 Buckets:
 * - ASSETS_BUCKET    -> learning-app-assets    (Public CDN: https://app-cdn.learning-academy.in)
 * - CONTENT_BUCKET   -> learning-app-content   (MCQ JSON files, CDN cached via /content/<key>)
 * - DOCUMENTS_BUCKET -> learning-app-documents (Private PDFs, strictly gated via /documents/<key> for Active Subscription students & Admin)
 */

import appRegistry from "./app-registry.json" with { type: "json" };
import {
  createOfficialAppRegistry,
  validateAppToken,
  verifyCentralEntitlement,
} from "./centralAuthorization.js";

const officialAppRegistry = createOfficialAppRegistry(appRegistry);
const CENTRAL_FIREBASE_PROJECT_ID = appRegistry.defaultProjectId;

const FIREBASE_JWK_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

const MAX_ASSET_BYTES = 25 * 1024 * 1024; // 25 MB
const MAX_PROFILE_IMAGE_BYTES = 5 * 1024 * 1024; // 5 MB strict limit for profile pictures
const MAX_CONTENT_BYTES = 50 * 1024 * 1024; // 50 MB
const MAX_SINGLE_PDF_BYTES = 95 * 1024 * 1024; // 95 MB single request (use multipart for larger PDFs)
const MAX_MULTIPART_PART_BYTES = 50 * 1024 * 1024; // 50 MB per part
const MIN_MULTIPART_PART_BYTES = 5 * 1024 * 1024;
const MAX_MULTIPART_TOTAL_BYTES = 3 * 1024 * 1024 * 1024;

let cachedJwks = null;
let cachedJwksExpiresAt = 0;

function safeRequestId(request) {
  for (const headerName of ["X-Request-Id", "CF-Ray", "X-Correlation-Id"]) {
    const value = normalizeHeader(request?.headers?.get(headerName));
    if (/^[A-Za-z0-9._:-]{1,128}$/.test(value)) return value;
  }
  return "";
}

function safeAppId(request) {
  const value = normalizeHeader(request?.headers?.get("X-App-Id")).toLowerCase();
  return /^[a-z0-9-]{1,80}$/.test(value) ? value : "";
}

function routeTemplate(pathname) {
  if (pathname.startsWith("/documents/")) return "/documents/*";
  if (pathname.startsWith("/content/")) return "/content/*";
  if (pathname === "/api/object/copy") return "/api/object/copy";
  if (pathname === "/api/object") return "/api/object";
  if (pathname.startsWith("/api/upload/")) return pathname;
  if (pathname.startsWith("/api/object/")) return pathname;
  if (pathname === "/api/authorize") return "/api/authorize";
  if (pathname === "/api/articles/fetch") return "/api/articles/fetch";
  if (pathname === "/" || pathname === "/health") return pathname;
  return "/unknown";
}

function classifySecurityEvent(request, status, code) {
  const pathname = (() => {
    try {
      return new URL(request?.url || "").pathname;
    } catch {
      return "";
    }
  })();
  const method = normalizeHeader(request?.method).toUpperCase();
  const normalizedCode = normalizeHeader(code).toUpperCase();

  if (normalizedCode === "JWK_FETCH_FAILED") return "firebase_auth_failed";
  if (status >= 500) return "security_server_failure";

  if (
    normalizedCode === "PROFILE_NOT_SUBSCRIBED" ||
    normalizedCode === "SUBSCRIPTION_REQUIRED" ||
    normalizedCode === "SUBSCRIPTION_CANCELLED" ||
    normalizedCode === "SUBSCRIPTION_EXPIRED" ||
    normalizedCode === "SUBSCRIPTION_CHECK_UNAVAILABLE" ||
    normalizedCode === "INVALID_SUBSCRIPTION_CONTEXT"
  ) {
    return "subscription_authorization_failed";
  }

  if (
    normalizedCode === "ADMIN_REQUIRED" &&
    (pathname.startsWith("/api/upload/") || pathname.startsWith("/api/object/"))
  ) {
    return "unauthorized_admin_operation";
  }

  if (
    normalizedCode === "AUTH_REQUIRED" ||
    normalizedCode === "INVALID_TOKEN" ||
    normalizedCode === "MALFORMED_TOKEN" ||
    normalizedCode === "INVALID_ALG" ||
    normalizedCode === "INVALID_AUDIENCE" ||
    normalizedCode === "INVALID_ISSUER" ||
    normalizedCode === "INVALID_SUBJECT" ||
    normalizedCode === "TOKEN_EXPIRED" ||
    normalizedCode === "INVALID_IAT" ||
    normalizedCode === "INVALID_AUTH_TIME" ||
    normalizedCode === "UNKNOWN_KEY" ||
    normalizedCode === "INVALID_SIGNATURE" ||
    normalizedCode === "JWK_FETCH_FAILED" ||
    normalizedCode === "PROJECT_MISMATCH" ||
    normalizedCode === "TENANT_MISMATCH" ||
    normalizedCode === "ANONYMOUS_NOT_ALLOWED"
  ) {
    return "firebase_auth_failed";
  }

  if (method === "DELETE" && pathname === "/api/object") return "unauthorized_r2_delete";
  if (method === "POST" && pathname === "/api/object/copy") return "unauthorized_r2_copy";
  if (pathname.startsWith("/api/upload/")) return "unauthorized_r2_upload";

  if (status >= 500) return "security_server_failure";
  if (status >= 400) return "security_request_failure";
  return "";
}

export function logSecurityEvent(request, _env, { status, code }) {
  const numericStatus = Number.isInteger(status) ? status : 500;
  if (numericStatus < 400) return;

  const eventType = classifySecurityEvent(request, numericStatus, code);
  if (!eventType) return;

  const route = routeTemplate((() => {
    try {
      return new URL(request?.url || "").pathname;
    } catch {
      return "";
    }
  })());
  const event = {
    event: "security_event",
    eventType,
    timestamp: new Date().toISOString(),
    requestId: safeRequestId(request),
    route,
    method: normalizeHeader(request?.method).toUpperCase(),
    status: numericStatus,
    code: normalizeHeader(code).slice(0, 80),
  };
  const appId = safeAppId(request);
  if (appId) event.appId = appId;

  if (numericStatus >= 500) {
    console.error(JSON.stringify(event));
  } else {
    console.warn(JSON.stringify(event));
  }
}

// Defense-in-depth per-isolate sliding-window rate limiter.
// Complement with Cloudflare Dashboard WAF Rate Limiting rules for multi-PoP enforcement.
const RATE_LIMIT_BUCKETS = new Map();

function checkRateLimit(request, routeKey, maxRequests, windowMs = 60000) {
  const ip =
    request.headers.get("CF-Connecting-IP") ||
    request.headers.get("X-Forwarded-For")?.split(",")[0]?.trim() ||
    "unknown";
  const bucketKey = `${routeKey}:${ip}`;
  const now = Date.now();
  const cutoff = now - windowMs;
  const entry = RATE_LIMIT_BUCKETS.get(bucketKey);
  const recent = entry ? entry.filter((ts) => ts > cutoff) : [];
  if (recent.length >= maxRequests) {
    const oldest = recent[0];
    const retryAfterSec = Math.max(1, Math.ceil((oldest + windowMs - now) / 1000));
    return { allowed: false, retryAfterSec };
  }
  recent.push(now);
  if (RATE_LIMIT_BUCKETS.size > 5000) {
    const firstKey = RATE_LIMIT_BUCKETS.keys().next().value;
    if (firstKey) RATE_LIMIT_BUCKETS.delete(firstKey);
  }
  RATE_LIMIT_BUCKETS.set(bucketKey, recent);
  return { allowed: true, retryAfterSec: 0 };
}

function rateLimitExceededResponse(retryAfterSec, request, env) {
  const resp = jsonResponse(
    {
      error: "RATE_LIMITED",
      message: "Too many requests. Please slow down and try again shortly.",
    },
    429,
    request,
    env
  );
  resp.headers.set("Retry-After", String(retryAfterSec));
  return resp;
}

export default {
  async fetch(request, env, ctx) {
    try {
      const url = new URL(request.url);
      const path = url.pathname;
      const method = request.method.toUpperCase();

      if (method === "OPTIONS") {
        return handlePreflight(request, env);
      }

      // 1. Health Check
      if (method === "GET" && (path === "/" || path === "/health")) {
        return jsonResponse(
          {
            status: "ok",
            service: "learning-app-api",
            buckets: {
              assets: Boolean(env.ASSETS_BUCKET),
              content: Boolean(env.CONTENT_BUCKET),
              documents: Boolean(env.DOCUMENTS_BUCKET),
            },
          },
          200,
          request
        );
      }

      // 2. Authenticated MCQ JSON Content Delivery (learning-app-content)
      if ((method === "GET" || method === "HEAD") && path.startsWith("/content/")) {
        const rl = checkRateLimit(request, "content", 180, 60000);
        if (!rl.allowed) return rateLimitExceededResponse(rl.retryAfterSec, request, env);
        const key = decodeAndValidateKey(path.slice("/content/".length));
        if (!key) {
          return jsonResponse({ error: "INVALID_KEY", message: "Invalid content key." }, 400, request, env);
        }
        return await handleGetContent(request, env, ctx, key);
      }

      // 3. Private R2 PDF Delivery (learning-app-documents) — Active Subscription Students & Admin ONLY
      if ((method === "GET" || method === "HEAD") && path.startsWith("/documents/")) {
        const rl = checkRateLimit(request, "documents", 120, 60000);
        if (!rl.allowed) return rateLimitExceededResponse(rl.retryAfterSec, request, env);
        const key = decodeAndValidateKey(path.slice("/documents/".length));
        if (!key) {
          return jsonResponse({ error: "INVALID_KEY", message: "Invalid document key." }, 400, request, env);
        }
        return await handleGetPrivateDocument(request, env, key);
      }

      // 4. Central authorization for a verified Firebase user and official APP_ID
      if (method === "POST" && path === "/api/authorize") {
        const rl = checkRateLimit(request, "authorize", 60, 60000);
        if (!rl.allowed) return rateLimitExceededResponse(rl.retryAfterSec, request, env);
        return await handleAuthorize(request, env);
      }

      // 4b. Safe authenticated external article fetcher (SSRF-guarded + HTML sanitized)
      if (method === "POST" && path === "/api/articles/fetch") {
        const rl = checkRateLimit(request, "articles_fetch", 30, 60000);
        if (!rl.allowed) return rateLimitExceededResponse(rl.retryAfterSec, request, env);
        return await handleFetchArticle(request, env);
      }

      // 5. Upload Image / Poster / Profile Picture -> learning-app-assets
      if (method === "POST" && path === "/api/upload/asset") {
        return await handleUploadAsset(request, env);
      }

      // 6. Upload MCQ JSON -> learning-app-content (Admin Only)
      if (method === "POST" && path === "/api/upload/content") {
        return await handleUploadContent(request, env);
      }

      // 7. Upload Private PDF (Single Request <= 95 MB) -> learning-app-documents (Admin Only)
      if (method === "POST" && path === "/api/upload/document") {
        return await handleUploadDocument(request, env);
      }

      // 8. Large Private PDF Multipart Upload Endpoints -> learning-app-documents (Admin Only)
      if (method === "POST" && path === "/api/upload/document/multipart/start") {
        return await handleMultipartStart(request, env);
      }
      if (method === "PUT" && path === "/api/upload/document/multipart/part") {
        return await handleMultipartPart(request, env);
      }
      if (method === "POST" && path === "/api/upload/document/multipart/complete") {
        return await handleMultipartComplete(request, env);
      }
      if (method === "POST" && path === "/api/upload/document/multipart/abort") {
        return await handleMultipartAbort(request, env);
      }

      // 9. Object existence / Metadata / Copy / Delete (Admin Only for metadata/copy/delete)
      if (method === "GET" && path === "/api/object/exists") {
        return await handleObjectExists(request, env);
      }
      if (method === "GET" && path === "/api/object/meta") {
        return await handleGetObjectMeta(request, env);
      }
      if (method === "POST" && path === "/api/object/copy") {
        return await handleCopyObject(request, env);
      }
      if (method === "DELETE" && path === "/api/object") {
        return await handleDeleteObject(request, env);
      }

      return jsonResponse({ error: "NOT_FOUND", message: "Route not found." }, 404, request, env);
    } catch (err) {
      const status = err?.status || 500;
      const code = err?.code || "INTERNAL_ERROR";
      const message = status >= 500 ? "Internal server error." : err?.message || "Request failed.";
      return jsonResponse({ error: code, message }, status, request, env);
    }
  },
};

// ============================================================================
// AUTHENTICATED MCQ JSON CONTENT DELIVERY (learning-app-content)
// ============================================================================

async function handleGetContent(request, env, _ctx, key) {
  if (!key.startsWith("json_packages/") && !key.startsWith("content/")) {
    return jsonResponse({ error: "FORBIDDEN_PATH", message: "Path not permitted." }, 403, request, env);
  }
  const keyAppId = resolveStrictAppIdFromKey(key);
  if (!keyAppId) {
    return jsonResponse(
      { error: "FORBIDDEN_PATH", message: "Content path must target an official app prefix." },
      403,
      request,
      env
    );
  }

  const auth = await requireFirebaseAuth(request, env, keyAppId);
  if (key.startsWith("trash/") && !auth.isAdmin) {
    return jsonResponse(
      { error: "FORBIDDEN", message: "Admin authorization required for archived content." },
      403,
      request,
      env
    );
  }

  const object =
    request.method === "HEAD"
      ? await env.CONTENT_BUCKET.head(key)
      : await env.CONTENT_BUCKET.get(key);
  if (!object) {
    return jsonResponse({ error: "NOT_FOUND", message: "MCQ JSON file not found." }, 404, request, env);
  }

  if (!auth.isAdmin) {
    const accessTier = String(object.customMetadata?.accessTier || "").trim().toUpperCase();
    const isFreeMetadata =
      accessTier === "FREE" ||
      String(object.customMetadata?.isFree || "").trim().toLowerCase() === "true";
    const isFreePath = key.toLowerCase().includes("/free/");
    if (!isFreeMetadata && !isFreePath) {
      const subStatus = await verifyActiveStudentSubscription(auth, env);
      if (!subStatus.allowed) {
        return jsonResponse(
          {
            error: "SUBSCRIPTION_REQUIRED",
            code: subStatus.code,
            message:
              subStatus.message ||
              "Active Subscription is required to access this question bank package.",
          },
          403,
          request,
          env
        );
      }
    }
  }

  const headers = new Headers();
  object.writeHttpMetadata(headers);
  headers.set("Content-Type", "application/json; charset=utf-8");
  headers.set("ETag", object.httpEtag);
  headers.set("Cache-Control", "private, no-store, no-cache, must-revalidate");
  headers.set("Pragma", "no-cache");
  applySecurityHeaders(headers);
  const origin = request.headers.get("Origin");
  if (isAllowedCorsOrigin(origin, env)) {
    headers.set("Access-Control-Allow-Origin", origin);
    headers.set("Vary", "Origin");
  }
  return new Response(request.method === "HEAD" ? null : object.body, {
    status: 200,
    headers,
  });
}

// ============================================================================
// PRIVATE PDF DELIVERY (learning-app-documents) — SUBSCRIPTION GATED
// ============================================================================

async function handleGetPrivateDocument(request, env, key) {
  const keyAppId = resolveStrictAppIdFromKey(key);

  if (!keyAppId || !isAllowedDocumentPrefix(key, keyAppId)) {
    return jsonResponse(
      { error: "FORBIDDEN_PATH", message: "Document path is outside allowed app prefix." },
      403,
      request,
      env
    );
  }
  const requestedAppId = officialAppRegistry.canonicalizeAppId(
    request.headers.get("X-App-Id") || ""
  );
  let effectiveAppId = keyAppId;
  let preVerifiedAuth = null;
  if (
    requestedAppId &&
    requestedAppId !== keyAppId &&
    key.includes("/current_affairs/universal_monthly/")
  ) {
    // Authenticate caller before inspecting R2 metadata to prevent existence oracle.
    preVerifiedAuth = await requireFirebaseAuth(request, env, requestedAppId);
    const meta = await env.DOCUMENTS_BUCKET.head(key);
    if (!meta) {
      return jsonResponse({ error: "NOT_FOUND", message: "PDF document not found." }, 404, request, env);
    }
    const rawTargets = String(meta.customMetadata?.targetAppIds || "");
    const targetScope = String(meta.customMetadata?.targetScope || "").trim().toUpperCase();
    const allowedTargets = rawTargets
      .split(",")
      .map((item) => officialAppRegistry.canonicalizeAppId(item.trim()))
      .filter(Boolean);
    const isGlobal264Shared = targetScope === "ALL_264" && Boolean(officialAppRegistry.getApp(requestedAppId));
    if (!isGlobal264Shared && !allowedTargets.includes(requestedAppId) && !preVerifiedAuth.isAdmin) {
      return jsonResponse(
        { error: "APP_MISMATCH", message: "This shared Current Affairs PDF is not enabled for your app." },
        403,
        request,
        env
      );
    }
    effectiveAppId = requestedAppId;
  }
  const appId = effectiveAppId;
  const auth = preVerifiedAuth || await requireFirebaseAuth(request, env, appId);
  const isAdmin = auth.isAdmin;

  if (key.startsWith("trash/") && !isAdmin) {
    return jsonResponse(
      { error: "FORBIDDEN", message: "Admin authorization required for archived documents." },
      403,
      request,
      env
    );
  }

  if (!isAdmin) {
    const subStatus = await verifyActiveStudentSubscription(auth, env);
    if (!subStatus.allowed) {
      return jsonResponse(
        {
          error: "SUBSCRIPTION_REQUIRED",
          code: subStatus.code,
          message:
            subStatus.message ||
            "Active Subscription is required to view this PDF. Please upgrade or renew your plan.",
        },
        403,
        request,
        env
      );
    }
  }

  const rangeHeader = request.headers.get("Range");
  const getOptions = rangeHeader ? { range: request.headers } : undefined;
  const object =
    request.method === "HEAD"
      ? await env.DOCUMENTS_BUCKET.head(key)
      : await env.DOCUMENTS_BUCKET.get(key, getOptions);

  if (!object) {
    return jsonResponse({ error: "NOT_FOUND", message: "PDF document not found." }, 404, request);
  }

  const headers = new Headers();
  object.writeHttpMetadata(headers);
  headers.set("Content-Type", "application/pdf");
  headers.set("Accept-Ranges", "bytes");
  headers.set("ETag", object.httpEtag);
  headers.set("Cache-Control", "private, no-store, no-cache, must-revalidate");
  headers.set("Pragma", "no-cache");
  headers.set("X-Content-Type-Options", "nosniff");
  headers.set("Content-Disposition", "inline");
  const origin = request.headers.get("Origin");
  if (isAllowedCorsOrigin(origin, env)) {
    headers.set("Access-Control-Allow-Origin", origin);
    headers.set("Vary", "Origin");
  }
  applySecurityHeaders(headers);

  let status = 200;
  if (object.range && typeof object.range.offset === "number") {
    const start = object.range.offset;
    const end = start + object.range.length - 1;
    headers.set("Content-Range", `bytes ${start}-${end}/${object.size}`);
    headers.set("Content-Length", String(object.range.length));
    status = 206;
  } else {
    headers.set("Content-Length", String(object.size));
  }

  return new Response(request.method === "HEAD" ? null : object.body, {
    status,
    headers,
  });
}

async function verifyActiveStudentSubscription(auth, env) {
  const databaseId = String(env.FIRESTORE_DATABASE_ID || "(default)").trim() || "(default)";
  if (databaseId !== "(default)") {
    return {
      allowed: false,
      code: "INVALID_DATABASE_BINDING",
      message: "The Worker database binding must be (default).",
    };
  }

  return await verifyCentralEntitlement({
    fetchImpl: auth.fetchImpl,
    firestoreProjectId: auth.projectId,
    databaseId,
    idToken: auth.idToken,
    uid: auth.claims.sub,
    appId: auth.app.appId,
    expectedProjectId: auth.app.firebaseProjectId,
    expectedTenantId: auth.app.firebaseAuthTenantId,
  });
}

// ============================================================================
// CENTRAL APP AUTHORIZATION
// ============================================================================

async function handleAuthorize(request, env) {
  const body = await request.json().catch(() => ({}));
  const rawAppId =
    typeof body?.appId === "string"
      ? body.appId.trim()
      : (request.headers.get("X-App-Id") || "").trim();
  const appId = officialAppRegistry.canonicalizeAppId(rawAppId);
  const headerAppId = officialAppRegistry.canonicalizeAppId(
    request.headers.get("X-App-Id") || ""
  );

  if (!appId || (headerAppId && headerAppId !== appId)) {
    return jsonResponse(
      { authorized: false, code: "UNKNOWN_APP_ID", message: "APP_ID is not registered." },
      403,
      request,
      env
    );
  }
  const auth = await requireFirebaseAuth(request, env, appId);

  if (auth.isAdmin) {
    return jsonResponse(
      {
        authorized: true,
        uid: auth.claims.sub,
        appId,
        role: "admin",
        code: "AUTHORIZED_ADMIN",
      },
      200,
      request,
      env
    );
  }

  const databaseId = String(env.FIRESTORE_DATABASE_ID || "(default)").trim() || "(default)";
  const status = await verifyCentralEntitlement({
    fetchImpl: auth.fetchImpl,
    firestoreProjectId: auth.projectId,
    databaseId,
    idToken: auth.idToken,
    uid: auth.claims.sub,
    appId: auth.app.appId,
    expectedProjectId: auth.app.firebaseProjectId,
    expectedTenantId: auth.app.firebaseAuthTenantId,
  });

  return jsonResponse(
    {
      authorized: status.allowed,
      uid: auth.claims.sub,
      appId: auth.app.appId,
      tenantId: auth.claims.firebase?.tenant || null,
      code: status.code,
      message: status.message,
    },
    status.allowed ? 200 : 403,
    request,
    env
  );
}

// ============================================================================
// UPLOAD ENDPOINTS (Assets, MCQ JSON Content, Private PDFs)
// ============================================================================

async function handleUploadAsset(request, env) {
  const url = new URL(request.url);
  const rawKey = url.searchParams.get("key") || request.headers.get("X-Object-Key") || "";
  const key = decodeAndValidateKey(rawKey);
  if (!key) {
    return jsonResponse({ error: "INVALID_KEY", message: "Valid object key is required." }, 400, request);
  }

  const appIdFromKey = resolveStrictAppIdFromKey(key);
  const headerAppId = officialAppRegistry.canonicalizeAppId(request.headers.get("X-App-Id") || "");
  if (!appIdFromKey || (headerAppId && headerAppId !== appIdFromKey)) {
    return jsonResponse(
      { error: "APP_MISMATCH", message: "Requested app ID does not match storage path." },
      403,
      request,
      env
    );
  }
  const auth = await requireFirebaseAuth(request, env, appIdFromKey);
  const appId = appIdFromKey;
  const isAdmin = auth.isAdmin;

  const ownProfilePrefix = `apps/${appId}/users/${auth.claims.sub}/profile_`;
  const remainderAfterPrefix = key.startsWith(ownProfilePrefix) ? key.slice(ownProfilePrefix.length) : "";
  const isStudentOwnProfile =
    !isAdmin &&
    key.startsWith(ownProfilePrefix) &&
    remainderAfterPrefix.length > 0 &&
    !remainderAfterPrefix.includes("/") &&
    /^\d+\.(jpg|jpeg|png|webp)$/i.test(remainderAfterPrefix);
  const isDefaultProfileKey = key.startsWith(`apps/${appId}/default_profile/`);

  if (!isAdmin && !isStudentOwnProfile) {
    return jsonResponse(
      { error: "FORBIDDEN", message: "Authorization required to upload to this path." },
      403,
      request,
      env
    );
  }

  if (isAdmin && !isAllowedAssetPrefix(key, appId)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "Asset path is outside allowed app prefix." },
      400,
      request,
      env
    );
  }

  const contentType = (request.headers.get("Content-Type") || "image/jpeg").split(";")[0].trim().toLowerCase();
  const allowedTypes = new Set(["image/jpeg", "image/jpg", "image/png", "image/webp"]);
  if (!allowedTypes.has(contentType)) {
    return jsonResponse(
      { error: "UNSUPPORTED_MEDIA_TYPE", message: "Only JPEG, PNG, and WebP images are supported." },
      415,
      request
    );
  }

  const maxAllowedBytes =
    isStudentOwnProfile || isDefaultProfileKey ? MAX_PROFILE_IMAGE_BYTES : MAX_ASSET_BYTES;
  const buffer = await request.arrayBuffer();
  if (buffer.byteLength <= 0 || buffer.byteLength > maxAllowedBytes) {
    const limitMb = Math.round(maxAllowedBytes / (1024 * 1024));
    return jsonResponse(
      { error: "INVALID_SIZE", message: `Image must be between 1 byte and ${limitMb} MB.` },
      413,
      request
    );
  }

  if (!hasValidImageMagicBytes(new Uint8Array(buffer))) {
    return jsonResponse(
      { error: "INVALID_IMAGE", message: "File header does not match a valid JPEG, PNG, or WebP image." },
      400,
      request
    );
  }

  const normalizedType = contentType === "image/jpg" ? "image/jpeg" : contentType;
  await env.ASSETS_BUCKET.put(key, buffer, {
    httpMetadata: {
      contentType: normalizedType,
      cacheControl: "public, max-age=31536000, immutable",
    },
    customMetadata: {
      appId,
      uploadedBy: auth.claims.sub,
      uploadedAt: String(Date.now()),
    },
  });

  const publicBase = (env.PUBLIC_ASSETS_URL || "https://app-cdn.learning-academy.in").replace(
    /\/+$/,
    ""
  );
  const publicUrl = `${publicBase}/${key}`;

  return jsonResponse(
    {
      bucket: "learning-app-assets",
      key,
      url: publicUrl,
      sizeBytes: buffer.byteLength,
      contentType: normalizedType,
    },
    200,
    request
  );
}

async function handleUploadContent(request, env) {
  const url = new URL(request.url);
  const rawKey = url.searchParams.get("key") || request.headers.get("X-Object-Key") || "";
  const key = decodeAndValidateKey(rawKey);
  if (!key) {
    return jsonResponse({ error: "INVALID_KEY", message: "Valid content key is required." }, 400, request);
  }

  const appId = resolveAppIdFromRequestAndKey(request, key, env);
  if (!appId) {
    return jsonResponse(
      { error: "UNKNOWN_APP_ID", message: "APP_ID is not registered in the 264-app registry." },
      403,
      request,
      env
    );
  }
  const auth = await requireAdminAuth(request, env, appId);
  if (!key.startsWith(`json_packages/${appId}/`) && !key.startsWith(`content/${appId}/`)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "MCQ JSON key must stay under json_packages/<appId>/ or content/<appId>/." },
      400,
      request
    );
  }

  const buffer = await request.arrayBuffer();
  if (buffer.byteLength <= 0 || buffer.byteLength > MAX_CONTENT_BYTES) {
    return jsonResponse(
      { error: "INVALID_SIZE", message: "JSON payload must be between 1 byte and 50 MB." },
      413,
      request
    );
  }

  const text = new TextDecoder("utf-8").decode(buffer).replace(/^\uFEFF/, "").trim();
  try {
    JSON.parse(text);
  } catch {
    return jsonResponse({ error: "INVALID_JSON", message: "Uploaded payload is not valid JSON." }, 400, request);
  }

  const version = String(Date.now());
  await env.CONTENT_BUCKET.put(key, buffer, {
    httpMetadata: {
      contentType: "application/json; charset=utf-8",
      cacheControl: "public, max-age=300, s-maxage=3600",
    },
    customMetadata: {
      appId,
      tenantId: auth.app.firebaseAuthTenantId,
      uploadedBy: auth.claims.sub,
      uploadedAt: version,
    },
  });

  const cdnUrl = `${url.origin}/content/${key}`;
  if (typeof caches !== "undefined" && caches.default) {
    await caches.default.delete(new Request(cdnUrl, { method: "GET" })).catch(() => {});
  }
  return jsonResponse(
    {
      bucket: "learning-app-content",
      key,
      url: cdnUrl,
      sizeBytes: buffer.byteLength,
      contentType: "application/json",
      version: Number(version),
    },
    200,
    request
  );
}

async function handleUploadDocument(request, env) {
  const url = new URL(request.url);
  const rawKey = url.searchParams.get("key") || request.headers.get("X-Object-Key") || "";
  const key = decodeAndValidateKey(rawKey);
  if (!key) {
    return jsonResponse({ error: "INVALID_KEY", message: "Valid PDF key is required." }, 400, request);
  }

  const appId = resolveAppIdFromRequestAndKey(request, key, env);
  if (!appId) {
    return jsonResponse(
      { error: "UNKNOWN_APP_ID", message: "APP_ID is not registered in the 264-app registry." },
      403,
      request,
      env
    );
  }
  const auth = await requireAdminAuth(request, env, appId);
  if (!isAllowedDocumentPrefix(key, appId)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "PDF key must stay under pdf_documents/<appId>/ or apps/<appId>/current_affairs/." },
      400,
      request
    );
  }

  const buffer = await request.arrayBuffer();
  if (buffer.byteLength <= 0 || buffer.byteLength > MAX_SINGLE_PDF_BYTES) {
    return jsonResponse(
      {
        error: "INVALID_SIZE",
        message: "Single-request PDF upload must be <= 95 MB. Use multipart endpoints for larger PDFs.",
      },
      413,
      request
    );
  }

  if (!hasPdfMagicBytes(new Uint8Array(buffer))) {
    return jsonResponse(
      { error: "INVALID_PDF", message: "Uploaded file is missing the required '%PDF-' magic header." },
      400,
      request
    );
  }

  const rawTargetScope = String(request.headers.get("X-Target-Scope") || "").trim().toUpperCase();
  const rawTargetAppIds = request.headers.get("X-Target-App-Ids") || "";
  const validatedTargetAppIds = rawTargetAppIds
    .split(",")
    .map((id) => officialAppRegistry.canonicalizeAppId(id.trim()))
    .filter(Boolean);
  const customMetadata = {
    appId,
    tenantId: auth.app.firebaseAuthTenantId,
    uploadedBy: auth.claims.sub,
    uploadedAt: String(Date.now()),
  };
  if (rawTargetScope === "ALL_264" && key.includes("/current_affairs/universal_monthly/")) {
    customMetadata.targetScope = "ALL_264";
  } else if (validatedTargetAppIds.length > 0 && key.includes("/current_affairs/universal_monthly/")) {
    customMetadata.targetAppIds = [...new Set([appId, ...validatedTargetAppIds])].join(",");
  }

  await env.DOCUMENTS_BUCKET.put(key, buffer, {
    httpMetadata: {
      contentType: "application/pdf",
      cacheControl: "private, no-store",
    },
    customMetadata,
  });

  const protectedUrl = `${url.origin}/documents/${key}`;
  return jsonResponse(
    {
      bucket: "learning-app-documents",
      key,
      url: protectedUrl,
      sizeBytes: buffer.byteLength,
      contentType: "application/pdf",
    },
    200,
    request
  );
}

// ============================================================================
// LARGE PDF R2 MULTIPART UPLOAD (Admin Only — supports GB-sized PDFs!)
// ============================================================================

async function handleMultipartStart(request, env) {
  const body = await request.json().catch(() => ({}));
  const key = decodeAndValidateKey(body?.key || "");
  if (!key) {
    return jsonResponse({ error: "INVALID_KEY", message: "Valid PDF key is required." }, 400, request);
  }
  const appId = resolveAppIdFromRequestAndKey(request, key, env);
  if (!appId) {
    return jsonResponse(
      { error: "UNKNOWN_APP_ID", message: "APP_ID is not registered in the 264-app registry." },
      403,
      request,
      env
    );
  }
  const auth = await requireAdminAuth(request, env, appId);
  const bodyTenantId = normalizeHeader(body?.tenantId);
  if (bodyTenantId && bodyTenantId !== auth.app.firebaseAuthTenantId) {
    return jsonResponse(
      { error: "TENANT_MISMATCH", message: "Requested tenant does not match the app registry." },
      403,
      request,
      env
    );
  }
  if (!isAllowedDocumentPrefix(key, appId)) {
    return jsonResponse({ error: "INVALID_PATH", message: "PDF key is outside allowed app prefix." }, 400, request);
  }
  if (await env.DOCUMENTS_BUCKET.head(key)) {
    return jsonResponse(
      { error: "OBJECT_EXISTS", message: "Multipart upload cannot replace an existing document." },
      409,
      request,
      env
    );
  }
  const expectedSizeBytes = Number(body?.expectedSizeBytes);
  if (
    !Number.isSafeInteger(expectedSizeBytes) ||
    expectedSizeBytes <= 0 ||
    expectedSizeBytes > MAX_MULTIPART_TOTAL_BYTES
  ) {
    return jsonResponse(
      { error: "INVALID_SIZE", message: "Multipart PDF size must be between 1 byte and 3 GB." },
      413,
      request,
      env
    );
  }

  const rawTargetScope = String(request.headers.get("X-Target-Scope") || "").trim().toUpperCase();
  const rawTargetAppIds = String(request.headers.get("X-Target-App-Ids") || "").trim();
  const validatedTargetAppIds = rawTargetAppIds
    ? Array.from(
        new Set(
          rawTargetAppIds
            .split(",")
            .map((item) => officialAppRegistry.canonicalizeAppId(item.trim()))
            .filter(Boolean)
        )
      ).join(",")
    : "";
  const customMetadata = {
    appId,
    tenantId: auth.app.firebaseAuthTenantId,
    uploadedBy: auth.claims.sub,
    uploadedAt: String(Date.now()),
    expectedSizeBytes: String(expectedSizeBytes),
  };
  if (rawTargetScope === "ALL_264" && key.includes("/current_affairs/universal_monthly/")) {
    customMetadata.targetScope = "ALL_264";
  } else if (validatedTargetAppIds && key.includes("/current_affairs/universal_monthly/")) {
    customMetadata.targetAppIds = validatedTargetAppIds;
  }
  const multipart = await env.DOCUMENTS_BUCKET.createMultipartUpload(key, {
    httpMetadata: {
      contentType: "application/pdf",
      cacheControl: "private, no-store",
    },
    customMetadata,
  });

  return jsonResponse(
    {
      bucket: "learning-app-documents",
      key: multipart.key,
      uploadId: multipart.uploadId,
    },
    200,
    request
  );
}

async function handleMultipartPart(request, env) {
  const url = new URL(request.url);
  const key = decodeAndValidateKey(url.searchParams.get("key") || "");
  const uploadId = (url.searchParams.get("uploadId") || "").trim();
  const partNumber = Number(url.searchParams.get("partNumber") || "0");

  if (!key || !uploadId || !Number.isInteger(partNumber) || partNumber < 1 || partNumber > 10000) {
    return jsonResponse(
      { error: "INVALID_PARAMS", message: "key, uploadId, and partNumber (1..10000) are required." },
      400,
      request,
      env
    );
  }
  const appId = resolveStrictAppIdFromKey(key);
  if (!appId || !isAllowedDocumentPrefix(key, appId)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "PDF key is outside allowed app prefix." },
      400,
      request,
      env
    );
  }
  await requireAdminAuth(request, env, appId);

  const buffer = await request.arrayBuffer();
  if (buffer.byteLength <= 0 || buffer.byteLength > MAX_MULTIPART_PART_BYTES) {
    return jsonResponse({ error: "INVALID_PART_SIZE", message: "Part size must be 1B..50MB." }, 413, request, env);
  }
  if (partNumber === 1 && !hasPdfMagicBytes(new Uint8Array(buffer))) {
    return jsonResponse(
      { error: "INVALID_PDF", message: "First part of PDF is missing '%PDF-' magic header." },
      400,
      request,
      env
    );
  }

  const multipart = env.DOCUMENTS_BUCKET.resumeMultipartUpload(key, uploadId);
  const uploadedPart = await multipart.uploadPart(partNumber, buffer);

  return jsonResponse(
    {
      partNumber: uploadedPart.partNumber,
      etag: uploadedPart.etag,
      sizeBytes: buffer.byteLength,
    },
    200,
    request,
    env
  );
}

async function handleMultipartComplete(request, env) {
  const url = new URL(request.url);
  const body = await request.json().catch(() => ({}));
  const key = decodeAndValidateKey(body?.key || "");
  const uploadId = String(body?.uploadId || "").trim();
  const parts = Array.isArray(body?.parts) ? body.parts : [];
  const expectedSizeBytes = Number(body?.expectedSizeBytes);

  if (
    !key ||
    !uploadId ||
    parts.length === 0 ||
    parts.length > 10000 ||
    !Number.isSafeInteger(expectedSizeBytes) ||
    expectedSizeBytes <= 0 ||
    expectedSizeBytes > MAX_MULTIPART_TOTAL_BYTES
  ) {
    return jsonResponse(
      {
        error: "INVALID_PARAMS",
        message: "key, uploadId, expectedSizeBytes (1B..3GB), and valid parts[] are required.",
      },
      expectedSizeBytes > MAX_MULTIPART_TOTAL_BYTES ? 413 : 400,
      request,
      env
    );
  }
  const appId = resolveStrictAppIdFromKey(key);
  if (!appId || !isAllowedDocumentPrefix(key, appId)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "PDF key is outside allowed app prefix." },
      400,
      request,
      env
    );
  }
  await requireAdminAuth(request, env, appId);

  const sanitizedParts = parts
    .map((p) => ({
      partNumber: Number(p?.partNumber),
      etag: typeof p?.etag === "string" ? p.etag.trim() : "",
      sizeBytes: Number(p?.sizeBytes),
    }))
    .sort((a, b) => a.partNumber - b.partNumber);
  if (
    sanitizedParts.some(
      (part, index) =>
        !Number.isInteger(part.partNumber) ||
        part.partNumber !== index + 1 ||
        !part.etag ||
        !Number.isSafeInteger(part.sizeBytes) ||
        part.sizeBytes <= 0 ||
        part.sizeBytes > MAX_MULTIPART_PART_BYTES ||
        (index < sanitizedParts.length - 1 && part.sizeBytes < MIN_MULTIPART_PART_BYTES)
    )
  ) {
    return jsonResponse(
      { error: "INVALID_PARTS", message: "Parts must be contiguous, unique, and within the allowed size range." },
      400,
      request,
      env
    );
  }
  const reportedTotalBytes = sanitizedParts.reduce((total, part) => total + part.sizeBytes, 0);
  if (reportedTotalBytes > MAX_MULTIPART_TOTAL_BYTES || reportedTotalBytes !== expectedSizeBytes) {
    return jsonResponse(
      { error: "INVALID_SIZE", message: "Uploaded part sizes do not match the expected PDF size." },
      413,
      request,
      env
    );
  }

  const multipart = env.DOCUMENTS_BUCKET.resumeMultipartUpload(key, uploadId);
  const completed = await multipart.complete(sanitizedParts);
  const startedExpectedSizeBytes = Number(completed.customMetadata?.expectedSizeBytes);
  if (
    Number.isSafeInteger(startedExpectedSizeBytes) &&
    startedExpectedSizeBytes > 0 &&
    startedExpectedSizeBytes !== expectedSizeBytes
  ) {
    return jsonResponse(
      { error: "UPLOAD_SIZE_MISMATCH", message: "Completion size differs from the multipart start request." },
      409,
      request,
      env
    );
  }
  if (completed.size !== expectedSizeBytes || completed.size > MAX_MULTIPART_TOTAL_BYTES) {
    return jsonResponse(
      {
        error: "UPLOAD_SIZE_MISMATCH",
        message: "Completed R2 object size does not match the validated multipart total.",
      },
      422,
      request,
      env
    );
  }

  return jsonResponse(
    {
      bucket: "learning-app-documents",
      key,
      url: `${url.origin}/documents/${key}`,
      sizeBytes: completed.size,
      etag: completed.httpEtag,
      contentType: "application/pdf",
    },
    200,
    request,
    env
  );
}

async function handleMultipartAbort(request, env) {
  const body = await request.json().catch(() => ({}));
  const key = decodeAndValidateKey(body?.key || "");
  const uploadId = String(body?.uploadId || "").trim();
  if (!key || !uploadId) {
    return jsonResponse({ error: "INVALID_PARAMS", message: "key and uploadId are required." }, 400, request, env);
  }
  const appId = resolveStrictAppIdFromKey(key);
  if (!appId || !isAllowedDocumentPrefix(key, appId)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "PDF key is outside allowed app prefix." },
      400,
      request,
      env
    );
  }
  await requireAdminAuth(request, env, appId);
  const multipart = env.DOCUMENTS_BUCKET.resumeMultipartUpload(key, uploadId);
  await multipart.abort();
  return jsonResponse({ aborted: true, key, uploadId }, 200, request, env);
}

// ============================================================================
// ADMIN OBJECT MANAGEMENT (Meta / Copy for Trash / Delete)
// ============================================================================

async function handleObjectExists(request, env) {
  const url = new URL(request.url);
  const bucketName = (url.searchParams.get("bucket") || "").trim().toLowerCase();
  const key = decodeAndValidateKey(url.searchParams.get("key") || "");
  const appId = key ? resolveStrictAppIdFromKey(key) : "";
  const bucket = resolveBucketBinding(bucketName, env);
  if (!bucket || !key || !appId) {
    return jsonResponse(
      { error: "INVALID_PARAMS", message: "Valid bucket and key required." },
      400,
      request,
      env
    );
  }
  await requireAdminAuth(request, env, appId);
  if (!isAllowedKeyForBucket(bucketName, key)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "Object key is outside the allowed app prefix." },
      400,
      request,
      env
    );
  }
  const head = await bucket.head(key);
  return jsonResponse(
    {
      exists: Boolean(head),
      bucket: bucketName,
      key,
      sizeBytes: head?.size || 0,
    },
    200,
    request,
    env
  );
}

async function handleGetObjectMeta(request, env) {
  const url = new URL(request.url);
  const bucketName = (url.searchParams.get("bucket") || "").trim().toLowerCase();
  const key = decodeAndValidateKey(url.searchParams.get("key") || "");
  const appId = key ? resolveStrictAppIdFromKey(key) : "";
  const bucket = resolveBucketBinding(bucketName, env);
  if (!bucket || !key || !appId || !isAllowedKeyForBucket(bucketName, key)) {
    return jsonResponse({ error: "INVALID_PARAMS", message: "Valid bucket and key required." }, 400, request);
  }
  await requireAdminAuth(request, env, appId);
  const head = await bucket.head(key);
  if (!head) {
    return jsonResponse({ error: "NOT_FOUND", message: "Object not found." }, 404, request);
  }
  return jsonResponse(
    {
      bucket: bucketName,
      key,
      sizeBytes: head.size,
      etag: head.httpEtag,
      contentType: head.httpMetadata?.contentType || "",
      customMetadata: head.customMetadata || {},
    },
    200,
    request
  );
}

async function handleCopyObject(request, env) {
  const body = await request.json().catch(() => ({}));
  const bucketName = String(body?.bucket || "").trim().toLowerCase();
  const sourceKey = decodeAndValidateKey(body?.sourceKey || "");
  const destKey = decodeAndValidateKey(body?.destKey || "");
  const bucket = resolveBucketBinding(bucketName, env);
  if (!bucket || !sourceKey || !destKey) {
    return jsonResponse(
      { error: "INVALID_PARAMS", message: "bucket, sourceKey, and destKey are required." },
      400,
      request,
      env
    );
  }
  const sourceAppId = resolveStrictAppIdFromKey(sourceKey);
  const destAppId = resolveStrictAppIdFromKey(destKey);
  if (!sourceAppId || sourceAppId !== destAppId) {
    return jsonResponse(
      { error: "APP_MISMATCH", message: "Source and destination must belong to the same official app." },
      403,
      request,
      env
    );
  }
  await requireAdminAuth(request, env, sourceAppId);
  if (!isAllowedKeyForBucket(bucketName, sourceKey) || !isAllowedKeyForBucket(bucketName, destKey)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "Source or destination key is outside allowed bucket prefix." },
      400,
      request,
      env
    );
  }
  const sourceObj = await bucket.get(sourceKey);
  if (!sourceObj) {
    return jsonResponse({ error: "NOT_FOUND", message: "Source object not found." }, 404, request, env);
  }
  await bucket.put(destKey, sourceObj.body, {
    httpMetadata: sourceObj.httpMetadata,
    customMetadata: sourceObj.customMetadata,
  });
  return jsonResponse(
    { copied: true, bucket: bucketName, sourceKey, destKey, sizeBytes: sourceObj.size },
    200,
    request,
    env
  );
}

async function handleDeleteObject(request, env) {
  const url = new URL(request.url);
  const bucketName = (url.searchParams.get("bucket") || "").trim().toLowerCase();
  const key = decodeAndValidateKey(url.searchParams.get("key") || "");
  const bucket = resolveBucketBinding(bucketName, env);
  const appId = key ? resolveStrictAppIdFromKey(key) : "";
  if (!bucket || !key || !appId || !isAllowedKeyForBucket(bucketName, key)) {
    return jsonResponse({ error: "INVALID_PARAMS", message: "Valid bucket and key required." }, 400, request);
  }

  const auth = await requireFirebaseAuth(request, env, appId);
  const isAdmin = auth.isAdmin;
  if (!isAdmin) {
    const ownProfilePrefix = appId ? `apps/${appId}/users/${auth.claims.sub}/profile_` : "";
    const remainder = ownProfilePrefix && key.startsWith(ownProfilePrefix) ? key.slice(ownProfilePrefix.length) : "";
    const isAssetsBucket = bucketName === "assets" || bucketName === "learning-app-assets";
    const isOwnerProfileDelete =
      isAssetsBucket &&
      Boolean(appId) &&
      key.startsWith(ownProfilePrefix) &&
      /^\d+\.(jpg|jpeg|png|webp)$/.test(remainder);
    if (!isOwnerProfileDelete) {
      return jsonResponse(
        { error: "FORBIDDEN", message: "Authorization required to delete this object." },
        403,
        request,
        env
      );
    }
  }

  await bucket.delete(key);
  if ((bucketName === "content" || bucketName === "learning-app-content") && typeof caches !== "undefined" && caches.default) {
    await caches.default.delete(new Request(`${url.origin}/content/${key}`, { method: "GET" })).catch(() => {});
  }
  return jsonResponse({ deleted: true, bucket: bucketName, key }, 200, request);
}

// ============================================================================
// FIREBASE AUTH JWT VERIFICATION (RS256 via Web Crypto API)
// ============================================================================

export async function requireFirebaseAuth(request, env, appId) {
  const app = officialAppRegistry.getApp(appId || resolveRequestAppId(request));
  if (!app) {
    throw httpError(403, "UNKNOWN_APP_ID", "APP_ID is not registered.");
  }
  assertRequestAppMatches(request, app);

  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    throw httpError(401, "AUTH_REQUIRED", "Missing Firebase Authorization Bearer token.");
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken || idToken.length > 8192) {
    throw httpError(401, "INVALID_TOKEN", "Invalid Firebase Authorization token.");
  }
  const centralProjectId = getCentralProjectId(env);
  const projectId = getFirebaseTokenAudience(idToken);
  if (projectId !== app.firebaseProjectId && projectId !== centralProjectId) {
    throw httpError(401, "PROJECT_MISMATCH", "Firebase token project does not match this app.");
  }
  const fetchImpl = env.fetchImpl || fetch;
  const claims = await verifyFirebaseIdToken(idToken, projectId, fetchImpl);
  if (claims?.firebase?.sign_in_provider === "anonymous") {
    throw httpError(403, "ANONYMOUS_NOT_ALLOWED", "Anonymous sessions are not permitted.");
  }
  const tenantId = request.headers.get("X-Tenant-Id") || "";
  const isAdmin = isAuthorizedAdmin(claims, env, projectId);
  if (isAdmin) {
    if (normalizeHeader(tenantId) && normalizeHeader(tenantId) !== app.firebaseAuthTenantId) {
      throw httpError(403, "TENANT_MISMATCH", "Requested tenant does not match the app registry.");
    }
    return { idToken, claims, app, projectId, authMode: "admin", isAdmin: true, fetchImpl };
  }
  const appToken = validateAppToken(claims, projectId, app, centralProjectId, tenantId);
  if (!appToken.allowed) {
    throw httpError(403, appToken.code, "Firebase project or tenant does not match the requested app.");
  }
  return {
    idToken,
    claims,
    app,
    projectId,
    authMode: appToken.authMode,
    isAdmin: false,
    fetchImpl,
  };
}

async function requireAdminAuth(request, env, appId) {
  const app = officialAppRegistry.getApp(appId || resolveRequestAppId(request));
  const adminApp = officialAppRegistry.getApp(env.ADMIN_APP_ID);
  if (!app || !adminApp) {
    throw httpError(403, "UNKNOWN_APP_ID", "APP_ID is not registered.");
  }
  assertRequestAppMatches(request, app);

  const headerTenant = normalizeHeader(request.headers.get("X-Tenant-Id"));
  if (headerTenant && headerTenant !== app.firebaseAuthTenantId) {
    throw httpError(403, "TENANT_MISMATCH", "Requested tenant does not match the app registry.");
  }
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    throw httpError(401, "AUTH_REQUIRED", "Missing Firebase Authorization Bearer token.");
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken || idToken.length > 8192) {
    throw httpError(401, "INVALID_TOKEN", "Invalid Firebase Authorization token.");
  }
  const fetchImpl = env.fetchImpl || fetch;
  const claims = await verifyFirebaseIdToken(idToken, adminApp.firebaseProjectId, fetchImpl);
  if (claims?.firebase?.sign_in_provider === "anonymous") {
    throw httpError(403, "ANONYMOUS_NOT_ALLOWED", "Anonymous sessions are not permitted.");
  }
  if (!isAuthorizedAdmin(claims, env, adminApp.firebaseProjectId)) {
    throw httpError(403, "ADMIN_REQUIRED", "Authorized Admin account is required for this action.");
  }
  return {
    idToken,
    claims,
    app,
    projectId: adminApp.firebaseProjectId,
    authMode: "admin",
    isAdmin: true,
    fetchImpl,
  };
}

export function isAuthorizedAdmin(claims, env, verifiedProjectId) {
  const adminApp = officialAppRegistry.getApp(env.ADMIN_APP_ID);
  if (!claims?.sub || !adminApp || !env.ADMIN_UID || !verifiedProjectId) return false;
  const configuredTenant = normalizeHeader(env.ADMIN_TENANT_ID);
  const email = typeof claims.email === "string" ? claims.email.trim().toLowerCase() : "";
  const adminEmails = (env.ADMIN_EMAILS || "")
    .split(",")
    .map((e) => e.trim().toLowerCase())
    .filter(Boolean);
  const tokenTenant = normalizeHeader(claims.firebase?.tenant);
  return (
    verifiedProjectId === adminApp.firebaseProjectId &&
    configuredTenant === adminApp.firebaseAuthTenantId &&
    tokenTenant === adminApp.firebaseAuthTenantId &&
    claims.sub === env.ADMIN_UID &&
    Boolean(email) &&
    adminEmails.includes(email) &&
    claims.email_verified === true
  );
}

function getCentralProjectId(env) {
  const configuredProjectId = normalizeHeader(env.CENTRAL_FIREBASE_PROJECT_ID);
  if (configuredProjectId && configuredProjectId !== CENTRAL_FIREBASE_PROJECT_ID) {
    throw httpError(500, "MISCONFIGURED", "Central Firebase project does not match the app registry.");
  }
  return CENTRAL_FIREBASE_PROJECT_ID;
}

function getFirebaseTokenAudience(token) {
  const parts = token.split(".");
  if (parts.length !== 3) {
    throw httpError(401, "MALFORMED_TOKEN", "Malformed Firebase ID token.");
  }
  try {
    const payload = JSON.parse(decodeBase64UrlToString(parts[1]));
    if (typeof payload.aud !== "string" || !appRegistry.projectIds.includes(payload.aud)) {
      throw httpError(401, "INVALID_AUDIENCE", "Firebase token project is not registered.");
    }
    return payload.aud;
  } catch (err) {
    if (err?.status) throw err;
    throw httpError(401, "MALFORMED_TOKEN", "Unable to decode Firebase ID token.");
  }
}

function resolveRequestAppId(request) {
  const url = new URL(request.url);
  const headerAppId = officialAppRegistry.canonicalizeAppId(request.headers.get("X-App-Id") || "");
  const rawKey =
    url.searchParams.get("key") ||
    request.headers.get("X-Object-Key") ||
    (url.pathname.startsWith("/documents/")
      ? url.pathname.slice("/documents/".length)
      : "");
  const key = rawKey ? decodeAndValidateKey(rawKey) : null;
  const keyAppId = key ? resolveStrictAppIdFromKey(key) : "";
  if (headerAppId && keyAppId && headerAppId !== keyAppId) {
    throw httpError(403, "APP_MISMATCH", "Requested app ID does not match storage path.");
  }
  return keyAppId || headerAppId;
}

function assertRequestAppMatches(request, app) {
  const headerAppIdRaw = normalizeHeader(request.headers.get("X-App-Id"));
  const headerAppId = officialAppRegistry.canonicalizeAppId(headerAppIdRaw);
  if (headerAppIdRaw && (!headerAppId || headerAppId !== app.appId)) {
    throw httpError(403, "APP_MISMATCH", "Requested app ID does not match the app registry.");
  }

  const url = new URL(request.url);
  const rawKey =
    url.searchParams.get("key") ||
    request.headers.get("X-Object-Key") ||
    (url.pathname.startsWith("/documents/")
      ? url.pathname.slice("/documents/".length)
      : "");
  const key = rawKey ? decodeAndValidateKey(rawKey) : null;
  const keyAppId = key ? resolveStrictAppIdFromKey(key) : "";
  if (key && (!keyAppId || keyAppId !== app.appId)) {
    throw httpError(403, "APP_MISMATCH", "Requested object key does not match the app registry.");
  }
}

function normalizeHeader(value) {
  return typeof value === "string" ? value.trim() : "";
}

export async function verifyFirebaseIdToken(token, projectId, fetchImpl = fetch) {
  if (!projectId) {
    throw httpError(500, "MISCONFIGURED", "Firebase project is not configured.");
  }
  const parts = token.split(".");
  if (parts.length !== 3) {
    throw httpError(401, "MALFORMED_TOKEN", "Malformed Firebase ID token.");
  }

  let header;
  let payload;
  try {
    header = JSON.parse(decodeBase64UrlToString(parts[0]));
    payload = JSON.parse(decodeBase64UrlToString(parts[1]));
  } catch {
    throw httpError(401, "MALFORMED_TOKEN", "Unable to decode Firebase ID token.");
  }

  if (header.alg !== "RS256" || typeof header.kid !== "string" || !header.kid) {
    throw httpError(401, "INVALID_ALG", "Unsupported Firebase ID token algorithm.");
  }

  const nowSec = Math.floor(Date.now() / 1000);
  const expectedIssuer = `https://securetoken.google.com/${projectId}`;
  if (payload.aud !== projectId) {
    throw httpError(401, "INVALID_AUDIENCE", "Firebase token audience mismatch.");
  }
  if (payload.iss !== expectedIssuer) {
    throw httpError(401, "INVALID_ISSUER", "Firebase token issuer mismatch.");
  }
  if (typeof payload.sub !== "string" || !payload.sub || payload.sub.length > 128) {
    throw httpError(401, "INVALID_SUBJECT", "Firebase token subject missing.");
  }
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
    throw httpError(401, "TOKEN_EXPIRED", "Firebase session expired. Please sign in again.");
  }
  if (
    typeof payload.iat !== "number" ||
    payload.iat <= 0 ||
    payload.iat > nowSec + 300 ||
    payload.iat >= payload.exp
  ) {
    throw httpError(401, "INVALID_IAT", "Firebase token issued-at time is invalid.");
  }
  if (
    payload.auth_time !== undefined &&
    (typeof payload.auth_time !== "number" || payload.auth_time <= 0 || payload.auth_time > nowSec + 300)
  ) {
    throw httpError(401, "INVALID_AUTH_TIME", "Firebase token authentication time is invalid.");
  }

  const jwk = await getGoogleFirebaseJwk(header.kid, fetchImpl);
  if (!jwk) {
    throw httpError(401, "UNKNOWN_KEY", "Unable to match Firebase signing key.");
  }

  const cryptoKey = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );

  const signingInput = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
  const signature = decodeBase64UrlToBytes(parts[2]);
  const valid = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", cryptoKey, signature, signingInput);
  if (!valid) {
    throw httpError(401, "INVALID_SIGNATURE", "Firebase ID token signature verification failed.");
  }

  return payload;
}

async function getGoogleFirebaseJwk(kid, fetchImpl = fetch) {
  const now = Date.now();
  if (cachedJwks && now < cachedJwksExpiresAt && cachedJwks[kid]) {
    return cachedJwks[kid];
  }

  const res = await fetchImpl(FIREBASE_JWK_URL, {
    cf: { cacheTtl: 3600, cacheEverything: true },
  });
  if (!res.ok) {
    throw httpError(502, "JWK_FETCH_FAILED", "Could not fetch Firebase public keys.");
  }

  const cacheControl = res.headers.get("Cache-Control") || "";
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const maxAgeSec = maxAgeMatch ? Number(maxAgeMatch[1]) : 3600;
  const data = await res.json();

  const map = {};
  if (Array.isArray(data?.keys)) {
    for (const key of data.keys) {
      if (key?.kid) map[key.kid] = key;
    }
  }
  cachedJwks = map;
  cachedJwksExpiresAt = now + Math.max(60, Math.min(maxAgeSec, 21600)) * 1000;
  return map[kid] || null;
}

// ============================================================================
// VALIDATION & UTILITY HELPERS
// ============================================================================

function decodeAndValidateKey(raw) {
  if (!raw || typeof raw !== "string") return null;
  let decoded;
  try {
    decoded = decodeURIComponent(raw).trim();
  } catch {
    return null;
  }
  if (!decoded || decoded.length > 512) return null;
  if (decoded.startsWith("/") || decoded.endsWith("/") || decoded.includes("\\") || decoded.includes("//")) {
    return null;
  }
  if (!/^[A-Za-z0-9._/-]+$/.test(decoded)) {
    return null;
  }
  const segments = decoded.split("/");
  if (segments.some((s) => s === "" || s === "." || s === "..")) {
    return null;
  }
  return decoded;
}

function resolveStrictAppIdFromKey(key) {
  const parts = key.split("/");
  if (
    (parts[0] === "apps" ||
      parts[0] === "pdf_documents" ||
      parts[0] === "json_packages" ||
      parts[0] === "content" ||
      parts[0] === "trash") &&
    parts.length >= 2
  ) {
    const candidate = parts[1];
    const app = /^[A-Za-z0-9._-]{2,80}$/.test(candidate)
      ? officialAppRegistry.getApp(candidate)
      : null;
    if (app?.appId === candidate) {
      return app.appId;
    }
  }
  return null;
}

function resolveAppIdFromRequestAndKey(request, key, env) {
  const fromKey = resolveStrictAppIdFromKey(key);
  const headerAppId = officialAppRegistry.canonicalizeAppId(
    request.headers.get("X-App-Id") || ""
  );
  if (fromKey && headerAppId && fromKey !== headerAppId) {
    return null;
  }
  return fromKey || headerAppId || null;
}

function isAllowedAssetPrefix(key, appId) {
  const allowed = [
    `apps/${appId}/default_profile/`,
    `apps/${appId}/media_assets/`,
    `apps/${appId}/current_affairs/`,
    `apps/${appId}/pdf_card_artwork/`,
    `apps/${appId}/card_artwork/`,
    `apps/${appId}/gateway_artwork/`,
    `apps/${appId}/card_images/`,
    `apps/${appId}/carousel/`,
    `apps/${appId}/images/`,
    `apps/${appId}/posters/`,
    `apps/${appId}/wallpapers/`,
    `apps/${appId}/login_carousel/`,
    `apps/${appId}/login_screen_bg/`,
    `apps/${appId}/top_bar_bg/`,
    `apps/${appId}/app-icons/`,
    `apps/${appId}/users/`,
  ];
  return allowed.some((prefix) => key.startsWith(prefix));
}

function isAllowedDocumentPrefix(key, appId) {
  const allowed = [
    `pdf_documents/${appId}/`,
    `apps/${appId}/current_affairs/`,
    `apps/${appId}/current_affairs_pdfs/`,
    `trash/${appId}/`,
  ];
  return allowed.some((prefix) => key.startsWith(prefix));
}

function isAllowedKeyForBucket(bucketName, key) {
  const appId = resolveStrictAppIdFromKey(key);
  if (!appId) return false;
  switch (bucketName) {
    case "assets":
    case "learning-app-assets":
      return isAllowedAssetPrefix(key, appId);
    case "content":
    case "learning-app-content":
      return key.startsWith(`json_packages/${appId}/`) || key.startsWith(`content/${appId}/`) || key.startsWith(`trash/${appId}/`);
    case "documents":
    case "learning-app-documents":
      return isAllowedDocumentPrefix(key, appId);
    default:
      return false;
  }
}

function resolveBucketBinding(bucketName, env) {
  switch (bucketName) {
    case "assets":
    case "learning-app-assets":
      return env.ASSETS_BUCKET;
    case "content":
    case "learning-app-content":
      return env.CONTENT_BUCKET;
    case "documents":
    case "learning-app-documents":
      return env.DOCUMENTS_BUCKET;
    default:
      return null;
  }
}

function hasValidImageMagicBytes(bytes) {
  if (bytes.length < 12) return false;
  if (bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return true;
  if (bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47) return true;
  if (
    bytes[0] === 0x52 &&
    bytes[1] === 0x49 &&
    bytes[2] === 0x46 &&
    bytes[3] === 0x46 &&
    bytes[8] === 0x57 &&
    bytes[9] === 0x45 &&
    bytes[10] === 0x42 &&
    bytes[11] === 0x50
  ) {
    return true;
  }
  return false;
}

function hasPdfMagicBytes(bytes) {
  if (bytes.length < 5) return false;
  return (
    bytes[0] === 0x25 &&
    bytes[1] === 0x50 &&
    bytes[2] === 0x44 &&
    bytes[3] === 0x46 &&
    bytes[4] === 0x2d
  );
}

function decodeBase64UrlToBytes(input) {
  const base64 = input.replace(/-/g, "+").replace(/_/g, "/");
  const padded = base64 + "=".repeat((4 - (base64.length % 4)) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function decodeBase64UrlToString(input) {
  return new TextDecoder("utf-8").decode(decodeBase64UrlToBytes(input));
}

function applySecurityHeaders(headers) {
  headers.set("X-Content-Type-Options", "nosniff");
  headers.set("Referrer-Policy", "no-referrer");
}

function isAllowedCorsOrigin(origin, env) {
  if (!origin || typeof origin !== "string") return false;
  const trimmed = origin.trim();
  if (
    trimmed === "https://learning-app-api.sobhadhanaraju1.workers.dev" ||
    trimmed === "https://learning-app-api.sobhadhanaraju2.workers.dev"
  ) return true;
  if (/^https:\/\/([a-z0-9-]+\.)*learning-academy\.in$/i.test(trimmed)) return true;
  if (/^https?:\/\/(localhost|127\.0\.0\.1)(:\d{1,5})?$/i.test(trimmed)) return true;
  const extra = (env?.ALLOWED_ORIGINS || "")
    .split(",")
    .map((item) => item.trim())
    .filter(Boolean);
  return extra.includes(trimmed);
}

function handlePreflight(request, env) {
  const headers = new Headers();
  const origin = request.headers.get("Origin");
  if (isAllowedCorsOrigin(origin, env)) {
    headers.set("Access-Control-Allow-Origin", origin);
    headers.set("Vary", "Origin");
  }
  headers.set("Access-Control-Allow-Methods", "GET, HEAD, POST, PUT, DELETE, OPTIONS");
  headers.set("Access-Control-Allow-Headers", "Authorization, Content-Type, X-App-Id, X-Tenant-Id, X-Object-Key, X-Target-App-Ids, X-Target-Scope, Range");
  headers.set("Access-Control-Max-Age", "86400");
  return new Response(null, { status: 204, headers });
}

function jsonResponse(payload, status, request, env) {
  logSecurityEvent(request, env, {
    status,
    code: payload?.error,
  });
  const headers = new Headers({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
  });
  applySecurityHeaders(headers);
  const origin = request?.headers?.get("Origin");
  if (isAllowedCorsOrigin(origin, env)) {
    headers.set("Access-Control-Allow-Origin", origin);
    headers.set("Vary", "Origin");
  }
  return new Response(JSON.stringify(payload), { status, headers });
}

function httpError(status, code, message) {
  const err = new Error(message);
  err.status = status;
  err.code = code;
  return err;
}

// ============================================================================
// SAFE EXTERNAL ARTICLE FETCH (/api/articles/fetch)
// ============================================================================

const ARTICLE_FETCH_TIMEOUT_MS = 9000;
const ARTICLE_FETCH_MAX_BYTES = 2 * 1024 * 1024;
const ARTICLE_FETCH_MAX_REDIRECTS = 4;

function isBlockedArticleHost(rawHostname) {
  const host = String(rawHostname || "").trim().toLowerCase().replace(/^\[|\]$/g, "");
  if (!host) return true;
  if (
    host === "localhost" ||
    host === "0.0.0.0" ||
    host === "::" ||
    host === "::1" ||
    host.endsWith(".local") ||
    host.endsWith(".internal") ||
    host.endsWith(".localhost") ||
    host === "metadata.google.internal"
  ) {
    return true;
  }
  const ipv4 = host.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
  if (ipv4) {
    const a = Number(ipv4[1]);
    const b = Number(ipv4[2]);
    const c = Number(ipv4[3]);
    if (a === 0 || a === 10 || a === 127) return true;
    if (a === 100 && b >= 64 && b <= 127) return true; // CGNAT 100.64.0.0/10
    if (a === 169 && b === 254) return true;
    if (a === 172 && b >= 16 && b <= 31) return true;
    if (a === 192 && b === 0 && c === 2) return true; // TEST-NET-1
    if (a === 192 && b === 168) return true;
    if (a === 198 && (b === 18 || b === 19)) return true; // Benchmarking
    if (a === 198 && b === 51 && c === 100) return true; // TEST-NET-2
    if (a === 203 && b === 0 && c === 113) return true; // TEST-NET-3
    if (a >= 224) return true;
  }
  if (host.includes(":")) {
    // Normalize IPv4-mapped IPv6 addresses (both dotted ::ffff:127.0.0.1 and hex ::ffff:7f00:1)
    const mappedHex = host.match(/^::ffff:([0-9a-f]{1,4}):([0-9a-f]{1,4})$/);
    if (mappedHex) {
      const hi = parseInt(mappedHex[1], 16);
      const lo = parseInt(mappedHex[2], 16);
      const dotted = `${(hi >> 8) & 255}.${hi & 255}.${(lo >> 8) & 255}.${lo & 255}`;
      return isBlockedArticleHost(dotted);
    }
    const mappedDotted = host.match(/^::ffff:(\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3})$/);
    if (mappedDotted) {
      return isBlockedArticleHost(mappedDotted[1]);
    }
    if (
      host.startsWith("fc") ||
      host.startsWith("fd") ||
      host.startsWith("fe80:")
    ) {
      return true;
    }
  }
  return false;
}

function validateSafeArticleUrl(rawUrl) {
  let parsed;
  try {
    parsed = new URL(String(rawUrl || "").trim());
  } catch {
    throw httpError(400, "INVALID_URL", "Invalid article URL.");
  }
  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
    throw httpError(400, "INVALID_SCHEME", "Only http and https article URLs are allowed.");
  }
  if (parsed.port && parsed.port !== "80" && parsed.port !== "443") {
    throw httpError(400, "INVALID_PORT", "Non-standard ports are blocked.");
  }
  if (parsed.username || parsed.password) {
    throw httpError(400, "INVALID_URL", "Embedded URL credentials are not allowed.");
  }
  if (isBlockedArticleHost(parsed.hostname)) {
    throw httpError(400, "BLOCKED_HOST", "Private, loopback, or metadata hosts are blocked.");
  }
  return parsed.toString();
}

function extractArticleMetadataServer(rawHtml, finalUrl) {
  const html = String(rawHtml || "");
  const getMeta = (attrRegex) => {
    const match = html.match(attrRegex);
    return match && match[1] ? match[1].replace(/\s+/g, " ").trim() : "";
  };
  const ogTitle =
    getMeta(/<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']/i) ||
    getMeta(/<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title["']/i);
  const titleTag = getMeta(/<title[^>]*>([\s\S]*?)<\/title>/i);
  const description =
    getMeta(/<meta[^>]+property=["']og:description["'][^>]+content=["']([^"']+)["']/i) ||
    getMeta(/<meta[^>]+name=["']description["'][^>]+content=["']([^"']+)["']/i);
  const rawImage =
    getMeta(/<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']/i) ||
    getMeta(/<meta[^>]+name=["']twitter:image["'][^>]+content=["']([^"']+)["']/i);
  let imageUrl = "";
  if (rawImage) {
    try {
      const resolved = new URL(rawImage, finalUrl);
      if (resolved.protocol === "https:" || resolved.protocol === "http:") {
        imageUrl = resolved.toString();
      }
    } catch {
      imageUrl = "";
    }
  }
  const siteName = getMeta(/<meta[^>]+property=["']og:site_name["'][^>]+content=["']([^"']+)["']/i);
  const author =
    getMeta(/<meta[^>]+name=["']author["'][^>]+content=["']([^"']+)["']/i) ||
    getMeta(/<meta[^>]+property=["']article:author["'][^>]+content=["']([^"']+)["']/i);
  const publishedTime =
    getMeta(/<meta[^>]+property=["']article:published_time["'][^>]+content=["']([^"']+)["']/i) ||
    getMeta(/<meta[^>]+name=["']publish-date["'][^>]+content=["']([^"']+)["']/i);
  return {
    title: ogTitle || titleTag,
    description,
    imageUrl,
    siteName,
    author,
    publishedTime,
  };
}

const ARTICLE_FETCH_MAX_SUBLINKS = 25;
const SUBLINK_SKIP_PATH_REGEX = /\/(?:login|signin|sign-in|register|signup|sign-up|logout|privacy|terms|contact|about|cookie|cookies|advertise|advert|ads|ad|sponsor|sponsored|promo|promotion|promotions|affiliate|partner|partners|banner|newsletter|subscribe|subscription|membership|pricing|price|course|courses|store|shop|buy|checkout|cart|account|profile|search|feed|tag|tags|category|categories|author|archive|archives|careers|jobs-at|disclaimer|sitemap|rss|wp-admin|wp-login|comment|comments|reply|share|social|telegram|whatsapp|youtube|facebook|instagram|twitter|linkedin|app-download|download-app|page\/\d+)\b/i;
const SUBLINK_SKIP_EXT_REGEX = /\.(?:pdf|jpg|jpeg|png|webp|gif|svg|ico|zip|rar|7z|mp3|mp4|wav|avi|mov|css|js|json|xml|rss|woff|woff2|ttf|eot)(?:$|\?)/i;
const SUBLINK_SKIP_ANCHOR_REGEX = /^(?:click\s+here|read\s+more|learn\s+more|view\s+more|see\s+more|subscribe(?:\s+now)?|join\s+(?:telegram|whatsapp|now|us)|download\s+(?:app|now|pdf)|buy\s+now|enroll\s+now|register\s+now|sign\s+up|log\s+in|sponsored|advertisement|ad|promoted|follow\s+us|share(?:\s+on\s+\w+)?|previous|next|back|home|menu|privacy\s+policy|terms(?:\s+&\s+conditions)?|contact\s+us|about\s+us|cookie\s+policy|disclaimer)$/i;
const SUBLINK_SKIP_BLOCK_REGEX = /<(?:div|section|aside|ul|ol|figure)\b[^>]*(?:class|id)=["'][^"']*\b(?:ad|ads|advert|advertisement|sponsor|sponsored|promo|promotion|promotional|banner|sidebar|widget|related|recommended|recommendation|recommendations|comment|comments|social|share|sharing|newsletter|subscribe|cookie|popup|modal|menu|navbar|breadcrumb|pagination|pager|affiliate)\b[^"']*["'][^>]*>[\s\S]*?<\/(?:div|section|aside|ul|ol|figure)>/gi;

function normalizeSubLinkHost(hostname) {
  return String(hostname || "").trim().toLowerCase().replace(/^www\./, "");
}

function normalizeSubLinkUrl(rawUrl) {
  try {
    const u = new URL(String(rawUrl || "").trim());
    u.hash = "";
    u.hostname = normalizeSubLinkHost(u.hostname);
    const dropParams = [];
    for (const key of u.searchParams.keys()) {
      if (/^(?:utm_|fbclid$|gclid$|mc_|ref$|source$)/i.test(key)) {
        dropParams.push(key);
      }
    }
    dropParams.forEach((k) => u.searchParams.delete(k));
    u.searchParams.sort();
    if (u.pathname.length > 1) {
      u.pathname = u.pathname.replace(/\/+$/, "") || "/";
    }
    let out = u.toString();
    if (out.endsWith("/") && u.pathname.length > 1) {
      out = out.slice(0, -1);
    }
    return out;
  } catch {
    return "";
  }
}

function extractInternalSubLinksServer(rawHtml, finalUrl, maxLinks = ARTICLE_FETCH_MAX_SUBLINKS) {
  let parentParsed;
  try {
    parentParsed = new URL(finalUrl);
  } catch {
    return [];
  }
  const parentHost = normalizeSubLinkHost(parentParsed.hostname);
  const parentNormalized = normalizeSubLinkUrl(finalUrl);
  const html = String(rawHtml || "")
    .replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, " ")
    .replace(/<style\b[^>]*>[\s\S]*?<\/style>/gi, " ")
    .replace(/<nav\b[^>]*>[\s\S]*?<\/nav>/gi, " ")
    .replace(/<header\b[^>]*>[\s\S]*?<\/header>/gi, " ")
    .replace(/<footer\b[^>]*>[\s\S]*?<\/footer>/gi, " ")
    .replace(/<aside\b[^>]*>[\s\S]*?<\/aside>/gi, " ")
    .replace(/<!--[\s\S]*?-->/g, " ")
    .replace(SUBLINK_SKIP_BLOCK_REGEX, " ");
  const scopeMatch =
    html.match(/<article\b[^>]*>([\s\S]*?)<\/article>/i) ||
    html.match(/<main\b[^>]*>([\s\S]*?)<\/main>/i) ||
    html.match(/<body\b[^>]*>([\s\S]*?)<\/body>/i);
  const scopeHtml = scopeMatch ? scopeMatch[1] : html;

  const linkRegex = /<a\b[^>]*href=["']([^"']+)["'][^>]*>([\s\S]*?)<\/a>/gi;
  const seen = new Set();
  if (parentNormalized) seen.add(parentNormalized.toLowerCase());
  const results = [];
  let match;
  while ((match = linkRegex.exec(scopeHtml)) !== null && results.length < maxLinks) {
    const rawHref = String(match[1] || "").trim();
    if (!rawHref || rawHref.startsWith("#") || /^(?:javascript|mailto|tel|data):/i.test(rawHref)) continue;
    let resolved;
    try {
      const candidate = new URL(rawHref, finalUrl).toString();
      resolved = validateSafeArticleUrl(candidate);
    } catch {
      continue;
    }
    const candParsed = new URL(resolved);
    if (normalizeSubLinkHost(candParsed.hostname) !== parentHost) continue;
    if (SUBLINK_SKIP_EXT_REGEX.test(candParsed.pathname + candParsed.search)) continue;
    if (SUBLINK_SKIP_PATH_REGEX.test(candParsed.pathname)) continue;
    if (candParsed.pathname === "/" || candParsed.pathname.length < 3) continue;

    const normalizedUrl = normalizeSubLinkUrl(resolved);
    if (!normalizedUrl) continue;
    const dedupKey = normalizedUrl.toLowerCase();

    const anchorText = String(match[2] || "")
      .replace(/<[^>]+>/g, " ")
      .replace(/&nbsp;/gi, " ")
      .replace(/&amp;/gi, "&")
      .replace(/\s+/g, " ")
      .trim()
      .slice(0, 180);
    if (anchorText.length < 3) continue;
    if (SUBLINK_SKIP_ANCHOR_REGEX.test(anchorText)) continue;
    if (seen.has(dedupKey)) continue;
    seen.add(dedupKey);

    const normalizedPath = candParsed.pathname.length > 1
      ? candParsed.pathname.replace(/\/+$/, "") || "/"
      : candParsed.pathname;
    results.push({
      url: resolved,
      normalizedUrl,
      title: anchorText,
      anchorText,
      path: normalizedPath,
    });
  }
  return results;
}

function sanitizeArticleHtmlServer(rawHtml) {
  if (!rawHtml || typeof rawHtml !== "string") return "";
  return rawHtml
    .replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, "")
    .replace(/<style\b[^>]*>[\s\S]*?<\/style>/gi, "")
    .replace(/<iframe\b[^>]*>[\s\S]*?<\/iframe>/gi, "")
    .replace(/<object\b[^>]*>[\s\S]*?<\/object>/gi, "")
    .replace(/<embed\b[^>]*\/?>/gi, "")
    .replace(/<form\b[^>]*>[\s\S]*?<\/form>/gi, "")
    .replace(/<(?:nav|header|footer|aside)\b[^>]*>[\s\S]*?<\/(?:nav|header|footer|aside)>/gi, "")
    .replace(/<(?:div|section)\b[^>]*(?:advert|advertisement|cookie|popup|subscribe|social|share|recommend)[^>]*>[\s\S]*?<\/(?:div|section)>/gi, "")
    .replace(/<img\b[^>]*\/?>/gi, "")
    .replace(/\son[a-z]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)/gi, "")
    .replace(/javascript\s*:/gi, "");
}

async function handleFetchArticle(request, env, fetchImpl = env?.fetchImpl || fetch) {
  const authHeader = normalizeHeader(request.headers.get("Authorization"));
  const bearerMatch = authHeader.match(/^Bearer\s+(.+)$/i);
  if (!bearerMatch || !bearerMatch[1]) {
    throw httpError(401, "AUTH_REQUIRED", "Firebase ID token is required.");
  }
  const token = bearerMatch[1].trim();
  const projectId = getFirebaseTokenAudience(token);
  const claims = await verifyFirebaseIdToken(token, projectId, fetchImpl);
  if (claims?.firebase?.sign_in_provider === "anonymous") {
    throw httpError(403, "ANONYMOUS_BLOCKED", "Anonymous users cannot invoke article fetch.");
  }

  let body;
  try {
    body = await request.json();
  } catch {
    throw httpError(400, "INVALID_JSON", "Request body must be valid JSON.");
  }

  let currentUrl = validateSafeArticleUrl(body?.url);
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), ARTICLE_FETCH_TIMEOUT_MS);
  try {
    for (let hop = 0; hop <= ARTICLE_FETCH_MAX_REDIRECTS; hop++) {
      const upstream = await fetchImpl(currentUrl, {
        method: "GET",
        redirect: "manual",
        signal: controller.signal,
        headers: {
          "User-Agent": "LearningAcademy-ArticleFetcher/1.0",
          "Accept": "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5",
        },
      });

      if ([301, 302, 303, 307, 308].includes(upstream.status)) {
        const location = upstream.headers.get("Location");
        if (!location) {
          throw httpError(422, "INVALID_REDIRECT", "Upstream redirect missing Location header.");
        }
        const resolved = new URL(location, currentUrl).toString();
        currentUrl = validateSafeArticleUrl(resolved);
        continue;
      }

      if (!upstream.ok) {
        throw httpError(422, "UPSTREAM_ERROR", `Unable to fetch article (HTTP ${upstream.status}).`);
      }

      const contentType = String(upstream.headers.get("Content-Type") || "").toLowerCase();
      if (
        contentType &&
        !contentType.includes("text/html") &&
        !contentType.includes("application/xhtml+xml") &&
        !contentType.includes("text/plain")
      ) {
        throw httpError(422, "UNSUPPORTED_CONTENT_TYPE", "Target URL does not return HTML or plain text content.");
      }

      const contentLengthHeader = Number(upstream.headers.get("Content-Length") || "0");
      if (Number.isFinite(contentLengthHeader) && contentLengthHeader > ARTICLE_FETCH_MAX_BYTES) {
        throw httpError(422, "ARTICLE_TOO_LARGE", "Target article exceeds maximum 2 MB limit.");
      }

      let rawText = "";
      if (upstream.body && typeof upstream.body.getReader === "function") {
        const reader = upstream.body.getReader();
        const chunks = [];
        let received = 0;
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          received += value.byteLength;
          if (received > ARTICLE_FETCH_MAX_BYTES) {
            await reader.cancel().catch(() => {});
            throw httpError(422, "ARTICLE_TOO_LARGE", "Target article exceeds maximum 2 MB limit.");
          }
          chunks.push(value);
        }
        const merged = new Uint8Array(received);
        let offset = 0;
        for (const chunk of chunks) {
          merged.set(chunk, offset);
          offset += chunk.byteLength;
        }
        rawText = new TextDecoder("utf-8", { fatal: false }).decode(merged);
      } else {
        rawText = await upstream.text();
        if (rawText.length > ARTICLE_FETCH_MAX_BYTES) {
          throw httpError(422, "ARTICLE_TOO_LARGE", "Target article exceeds maximum 2 MB limit.");
        }
      }

      const metadata = extractArticleMetadataServer(rawText, currentUrl);
      const internalLinks = extractInternalSubLinksServer(rawText, currentUrl);
      const sanitizedHtml = sanitizeArticleHtmlServer(rawText);
      const plainLength = sanitizedHtml.replace(/<[^>]+>/g, " ").replace(/\s+/g, " ").trim().length;
      const isPartial = plainLength < 250;
      return jsonResponse(
        {
          url: body.url,
          finalUrl: currentUrl,
          sanitizedHtml,
          contentLength: sanitizedHtml.length,
          internalLinks,
          metadata: {
            ...metadata,
            isPartial,
            extractionWarning: isPartial
              ? "Extracted text appears incomplete or gated by the source website."
              : "",
          },
        },
        200,
        request,
        env
      );
    }
    throw httpError(422, "TOO_MANY_REDIRECTS", "Article URL exceeded maximum redirect hops.");
  } catch (err) {
    if (err?.status) throw err;
    if (err?.name === "AbortError") {
      throw httpError(422, "FETCH_TIMEOUT", "Article fetch timed out.");
    }
    throw httpError(422, "FETCH_FAILED", "Unable to fetch external article safely.");
  } finally {
    clearTimeout(timer);
  }
}