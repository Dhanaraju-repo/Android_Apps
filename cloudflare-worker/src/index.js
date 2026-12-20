/**
 * Learning App Cloudflare Worker (Firebase Auth + Firestore + Cloudflare R2 + CDN)
 *
 * Deployed URL: https://learning-app-api
 *
 * R2 Buckets:
 * - ASSETS_BUCKET    -> learning-app-assets    (Public CDN: https://app-cdn.learning-academy.in)
 * - CONTENT_BUCKET   -> learning-app-content   (MCQ JSON files, CDN cached via /content/<key>)
 * - DOCUMENTS_BUCKET -> learning-app-documents (Private PDFs, strictly gated via /documents/<key> for Active Subscription students & Admin)
 *
 * Zero-Secret Architecture:
 * - Verifies Firebase Auth RS256 ID Tokens cryptographically using Google's public JWKs.
 * - Verifies student Active Subscription directly against Firestore REST API using the student's own verified ID Token
 *   (enforced by existing firestore.rules where students can read only their own profile and cannot forge entitlement fields).
 */

import {
  authorizeRequest,
  canonicalAppId,
  CENTRAL_IDENTITY_PROJECT_ID,
  DATA_FIREBASE_PROJECTS,
} from "./centralAuthorization.js";

const FIREBASE_JWK_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

const MAX_ASSET_BYTES = 25 * 1024 * 1024; // 25 MB
const MAX_PROFILE_IMAGE_BYTES = 5 * 1024 * 1024; // 5 MB strict limit for profile pictures
const MAX_CONTENT_BYTES = 50 * 1024 * 1024; // 50 MB
const MAX_SINGLE_PDF_BYTES = 95 * 1024 * 1024; // 95 MB single request (use multipart for larger PDFs)
const MAX_MULTIPART_PART_BYTES = 50 * 1024 * 1024; // 50 MB per part
const MULTIPART_PDF_THRESHOLD_BYTES = 20 * 1024 * 1024;
const MAX_PDF_UPLOAD_BYTES = 3 * 1024 * 1024 * 1024; // 3 GiB

let cachedJwks = null;
let cachedJwksExpiresAt = 0;
const authorizeHits = new Map();

function allowAuthorizeAttempt(key, limit = 30, windowMs = 60_000) {
  const now = Date.now();
  const recent = (authorizeHits.get(key) || []).filter((stamp) => now - stamp < windowMs);
  if (recent.length >= limit) {
    authorizeHits.set(key, recent);
    return false;
  }
  recent.push(now);
  authorizeHits.set(key, recent);
  return true;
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

      if (method === "POST" && path === "/api/authorize") {
        return await handleAuthorize(request, env);
      }

      // 2. Public CDN-cached MCQ JSON Content Delivery (learning-app-content)
      if ((method === "GET" || method === "HEAD") && path.startsWith("/content/")) {
        const key = decodeAndValidateKey(path.slice("/content/".length));
        if (!key) {
          return jsonResponse({ error: "INVALID_KEY", message: "Invalid content key." }, 400, request);
        }
        return await handleGetContent(request, env, ctx, key);
      }

      // 3. Private R2 PDF Delivery (learning-app-documents) — Active Subscription Students & Admin ONLY
      if ((method === "GET" || method === "HEAD") && path.startsWith("/documents/")) {
        const key = decodeAndValidateKey(path.slice("/documents/".length));
        if (!key) {
          return jsonResponse({ error: "INVALID_KEY", message: "Invalid document key." }, 400, request);
        }
        return await handleGetPrivateDocument(request, env, key);
      }

      // 4. Upload Image / Poster / Profile Picture -> learning-app-assets
      if (method === "POST" && path === "/api/upload/asset") {
        return await handleUploadAsset(request, env);
      }

      // 5. Upload MCQ JSON -> learning-app-content (Admin Only)
      if (method === "POST" && path === "/api/upload/content") {
        return await handleUploadContent(request, env);
      }

      // 6. Upload Private PDF (Single Request <= 95 MB) -> learning-app-documents (Admin Only)
      if (method === "POST" && path === "/api/upload/document") {
        return await handleUploadDocument(request, env);
      }

      // 7. Large Private PDF Multipart Upload Endpoints -> learning-app-documents (Admin Only)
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

      // 8. Object Metadata / Copy / Delete (Admin Only — supports Trash/Restore/Purge)
      if (method === "GET" && path === "/api/object/meta") {
        return await handleGetObjectMeta(request, env);
      }
      if (method === "POST" && path === "/api/object/copy") {
        return await handleCopyObject(request, env);
      }
      if (method === "DELETE" && path === "/api/object") {
        return await handleDeleteObject(request, env);
      }

      // 9. Voice Learning System (AI Voice Tutor, Cached R2 Audio, Usage Analytics)
      if (method === "POST" && path === "/api/voice/tutor") {
        return await handleVoiceTutor(request, env, ctx);
      }
      if ((method === "GET" || method === "HEAD") && path.startsWith("/api/voice/audio/")) {
        const key = decodeAndValidateKey(path.slice("/api/voice/audio/".length));
        if (!key) {
          return jsonResponse({ error: "INVALID_KEY", message: "Invalid voice audio key." }, 400, request, env);
        }
        return await handleGetVoiceAudio(request, env, key);
      }
      if (method === "POST" && path === "/api/voice/audio") {
        return await handleUploadVoiceAudio(request, env);
      }
      if (method === "POST" && path === "/api/voice/log") {
        return await handleVoiceUsageLog(request, env);
      }

      // 10. Central Admin Firebase Management APIs
      if (method === "GET" && path === "/api/admin/firebase-projects") {
        const auth = await requireAdminAuth(request, env);
        return jsonResponse(
          {
            status: "ok",
            trustedProjects: getTrustedFirebaseProjects(env),
            primaryProjectId: env.FIREBASE_PROJECT_ID || "android-apps-001",
            adminUid: auth.claims.sub,
          },
          200,
          request,
          env
        );
      }
      if (method === "POST" && path === "/api/admin/firebase-mappings/validate") {
        await requireAdminAuth(request, env);
        const body = await request.json().catch(() => ({}));
        const pkg = (body.packageName || "").trim();
        const projId = (body.firebaseProjectId || "").trim();
        const appId = (body.firebaseAppId || "").trim();
        const validPkg = /^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$/.test(pkg);
        const validProj = /^[a-z0-9-]{6,30}$/.test(projId);
        const validAppId = appId ? /^1:[0-9]{10,14}:android:[0-9a-f]{16,40}$/i.test(appId) : true;
        const trusted = getTrustedFirebaseProjects(env).includes(projId);

        return jsonResponse(
          {
            valid: validPkg && validProj && validAppId && trusted,
            checks: {
              packageName: validPkg,
              projectId: validProj,
              appId: validAppId,
              isTrustedProject: trusted,
            },
          },
          200,
          request,
          env
        );
      }

      // 11. Admin Secure External Article Fetcher (SSRF-Protected, Redirect-Validated, Size-Limited, Sanitized)
      if (method === "POST" && path === "/api/articles/fetch") {
        return await handleFetchExternalArticle(request, env);
      }

      return jsonResponse({ error: "NOT_FOUND", message: "Route not found." }, 404, request, env);
    } catch (err) {
      const status = err?.status || 500;
      const code = err?.code || "INTERNAL_ERROR";
      const message = status >= 500 ? "Internal server error." : err?.message || "Request failed.";
      if (status >= 500) {
        console.error("Worker request failed", {
          path: new URL(request.url).pathname,
          code,
          message: err?.message || "",
        });
      }
      return jsonResponse({ error: code, message }, status, request, env);
    }
  },
};

// ============================================================================
// PUBLIC CDN CONTENT DELIVERY (learning-app-content)
// ============================================================================

async function handleGetContent(request, env, ctx, key) {
  if (!key.startsWith("json_packages/") && !key.startsWith("content/")) {
    return jsonResponse({ error: "FORBIDDEN_PATH", message: "Path not permitted." }, 403, request);
  }
  const cache = typeof caches !== "undefined" && caches?.default ? caches.default : null;
  const cacheKey = cache ? new Request(request.url, { method: "GET" }) : null;
  if (request.method === "GET" && cache && cacheKey) {
    const cached = await cache.match(cacheKey);
    if (cached) {
      return cached;
    }
  }

  const object = await env.CONTENT_BUCKET.get(key);
  if (!object) {
    return jsonResponse({ error: "NOT_FOUND", message: "MCQ JSON file not found." }, 404, request);
  }

  const headers = new Headers();
  object.writeHttpMetadata(headers);
  headers.set("Content-Type", "application/json; charset=utf-8");
  headers.set("ETag", object.httpEtag);
  headers.set("Cache-Control", "public, max-age=300, s-maxage=3600, stale-while-revalidate=86400");
  applySecurityHeaders(headers);

  const response = new Response(request.method === "HEAD" ? null : object.body, {
    status: 200,
    headers,
  });

  if (request.method === "GET" && cache && cacheKey && ctx && typeof ctx.waitUntil === "function") {
    ctx.waitUntil(cache.put(cacheKey, response.clone()));
  }
  return response;
}

// ============================================================================
// PRIVATE PDF DELIVERY (learning-app-documents) — SUBSCRIPTION GATED
// ============================================================================

async function handleAuthorize(request, env) {
  const auth = await requireFirebaseAuth(request, env);
  const body = await request.json().catch(() => ({}));
  const requestedAppId = typeof body.appId === "string" ? body.appId : "";
  const action = typeof body.action === "string" ? body.action : "";
  const clientUid = typeof body.uid === "string" ? body.uid : "";
  const rateKey = `${auth.claims.sub}:${requestedAppId}`;
  if (!allowAuthorizeAttempt(rateKey)) {
    return jsonResponse(
      { error: "RATE_LIMITED", message: "Too many authorization attempts. Please wait and try again." },
      429,
      request,
      env
    );
  }
  let entitlement = null;
  const canonical = canonicalAppId(requestedAppId);
  if (canonical) {
    entitlement = await readEntitlementForAuthorization(auth, canonical, env);
  }
  const decision = authorizeRequest({
    claims: auth.claims,
    appId: requestedAppId,
    clientUid,
    action,
    entitlement,
  });
  return jsonResponse(
    {
      ok: decision.ok,
      code: decision.code,
      message: decision.message,
      uid: decision.uid,
      appId: decision.appId,
      identityMode: decision.identityMode || null,
      subscription: decision.subscription || null,
    },
    decision.httpStatus,
    request,
    env
  );
}

async function readEntitlementForAuthorization(auth, appId, env) {
  const projectId = auth.claims.aud || env.FIREBASE_PROJECT_ID || CENTRAL_IDENTITY_PROJECT_ID;
  const databaseId = env.FIRESTORE_DATABASE_ID || "(default)";
  const paths = [
    `examApps/${encodeURIComponent(appId)}/users/${encodeURIComponent(auth.claims.sub)}/subscription/current`,
    `apps/${encodeURIComponent(appId)}/users/${encodeURIComponent(auth.claims.sub)}`,
  ];
  for (const docPath of paths) {
    const firestoreUrl = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/${encodeURIComponent(databaseId)}/documents/${docPath}`;
    const res = await fetch(firestoreUrl, {
      headers: { Authorization: `Bearer ${auth.idToken}`, Accept: "application/json" },
    });
    if (!res.ok) continue;
    const doc = await res.json();
    const fields = doc?.fields;
    if (!fields) continue;
    return {
      appId: readFirestoreString(fields, "appId"),
      uid: readFirestoreString(fields, "uid") || readFirestoreString(fields, "userId") || auth.claims.sub,
      status: readFirestoreString(fields, "status"),
      isProSubscribed: readFirestoreBool(fields, "isProSubscribed"),
      isSubscriptionCancelled: readFirestoreBool(fields, "isSubscriptionCancelled"),
      isSuspended: readFirestoreBool(fields, "isSuspended"),
      expiresAt: readFirestoreInt(fields, "expiresAt") || readFirestoreInt(fields, "expiryTimestamp"),
    };
  }
  return null;
}

async function handleGetPrivateDocument(request, env, key) {
  if (!env.DOCUMENTS_BUCKET) {
    return jsonResponse(
      { error: "DOCUMENT_STORAGE_UNAVAILABLE", message: "Private PDF storage is not configured on the server." },
      503,
      request,
      env
    );
  }
  const auth = await requireFirebaseAuth(request, env);
  const isAdmin = isAuthorizedAdmin(auth.claims, env);
  const appId = resolveStrictAppIdFromKey(key);

  if (!appId || !isAllowedDocumentPrefix(key, appId)) {
    return jsonResponse(
      { error: "FORBIDDEN_PATH", message: "Document path is outside allowed app prefix." },
      403,
      request,
      env
    );
  }

  // Never expose trash objects to non-admin users
  if (key.startsWith("trash/") && !isAdmin) {
    return jsonResponse(
      { error: "FORBIDDEN", message: "Admin authorization required for archived documents." },
      403,
      request,
      env
    );
  }

  if (!isAdmin) {
    const tokenTenant =
      typeof auth.claims?.firebase?.tenant === "string" ? auth.claims.firebase.tenant.trim() : "";
    const configuredTenant = (env.FIREBASE_TENANT_ID || env.ADMIN_TENANT_ID || "").trim();
    const tokenAudience = typeof auth.claims.aud === "string" ? auth.claims.aud.trim() : "";
    const centralProject = (env.CENTRAL_IDENTITY_PROJECT_ID || CENTRAL_IDENTITY_PROJECT_ID).trim();
    const centralSession = !tokenTenant && tokenAudience === centralProject;
    if (!canonicalAppId(appId)) {
      return jsonResponse(
        { error: "UNKNOWN_APP", message: "APP_ID is not in the central registry." },
        403,
        request,
        env
      );
    }
    if (configuredTenant && !tokenTenant && !centralSession) {
      return jsonResponse(
        { error: "TENANT_REQUIRED", message: "Tenant-scoped authentication is required." },
        403,
        request,
        env
      );
    }
    if (tokenTenant && tokenTenant !== configuredTenant) {
      const registered = canonicalAppId(appId);
      const decision = authorizeRequest({
        claims: auth.claims,
        appId: registered,
        action: "GET_STUDY_PDF",
        entitlement: { appId: registered, uid: auth.claims.sub, status: "ACTIVE", expiresAt: Date.now() + 60_000 },
      });
      if (!decision.ok && (decision.code === "APP_MISMATCH" || decision.code === "PROJECT_MISMATCH")) {
        return jsonResponse(
          { error: decision.code, message: "This session cannot access another exam application." },
          403,
          request,
          env
        );
      }
    }
    const subStatus = await verifyActiveStudentSubscription(
      auth.idToken,
      auth.claims.sub,
      appId,
      tokenTenant,
      env,
      auth.claims.aud
    );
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
    return jsonResponse({ error: "NOT_FOUND", message: "PDF document not found." }, 404, request, env);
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
  applySecurityHeaders(headers);
  applyCorsHeaders(headers, request, env);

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

/**
 * Verifies student Active Subscription directly in Firestore REST API using the student's
 * verified Firebase ID Token. Works seamlessly with existing firestore.rules without any
 * Google Service Account private key stored in Cloudflare.
 */
async function verifyActiveStudentSubscription(idToken, uid, appId, tokenTenant, env, tokenProjectId = null) {
  const projectId = tokenProjectId || env.FIREBASE_PROJECT_ID || "android-apps-001";
  const databaseId = env.FIRESTORE_DATABASE_ID || "(default)";
  const safeApp = appId.toLowerCase().replace(/[^a-z0-9._-]/g, "_");
  const scopedDocId = `${safeApp}__${uid}`;

  // Only inspect tenant-and-app-scoped profile documents; never fall back to unscoped users/{uid}.
  const candidatePaths = [
    `examApps/${encodeURIComponent(appId)}/users/${encodeURIComponent(uid)}/subscription/current`,
    `apps/${encodeURIComponent(appId)}/users/${encodeURIComponent(uid)}`,
    `users/${encodeURIComponent(scopedDocId)}`,
  ];

  const nowMs = Date.now();
  let foundProfile = false;
  let lastExpired = false;
  let lastCancelled = false;

  for (const docPath of candidatePaths) {
    const firestoreUrl = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
      projectId
    )}/databases/${encodeURIComponent(databaseId)}/documents/${docPath}`;

    const res = await fetch(firestoreUrl, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${idToken}`,
        Accept: "application/json",
      },
    });

    if (res.status === 404 || res.status === 403) {
      continue;
    }
    if (!res.ok) {
      return {
        allowed: false,
        code: "SUBSCRIPTION_CHECK_UNAVAILABLE",
        message: "Unable to verify subscription status right now. Please try again.",
      };
    }

    const doc = await res.json();
    const fields = doc?.fields;
    if (!fields) continue;

    // Enforce strict tenant, app, and project scope match on the returned Firestore profile.
    const docAppId = readFirestoreString(fields, "appId");
    const docTenant = readFirestoreString(fields, "firebaseAuthTenantId");
    const docProject = readFirestoreString(fields, "firebaseProjectId");
    const docUid = readFirestoreString(fields, "uid") || readFirestoreString(fields, "firebaseUid");
    if (
      docAppId !== appId ||
      (docTenant && tokenTenant && docTenant !== tokenTenant) ||
      (docProject && docProject !== projectId) ||
      (docUid && docUid !== uid)
    ) {
      continue;
    }

    foundProfile = true;

    // Trust ONLY canonical server-protected entitlement fields locked by firestore.rules.
    const isPro = readFirestoreBool(fields, "isProSubscribed");
    const isCancelled = readFirestoreBool(fields, "isSubscriptionCancelled");
    const isSuspended = readFirestoreBool(fields, "isSuspended");
    const expiresAt = readFirestoreInt(fields, "expiresAt") || readFirestoreInt(fields, "expiryTimestamp");

    if (isPro && !isCancelled && !isSuspended && expiresAt > nowMs) {
      return {
        allowed: true,
        code: "ACTIVE_SUBSCRIPTION",
        expiresAt,
        planId: readFirestoreString(fields, "planId") || readFirestoreString(fields, "proPlanId"),
        planTitle: readFirestoreString(fields, "planTitle") || readFirestoreString(fields, "proPlanName"),
      };
    }
    if (isSuspended) {
      return {
        allowed: false,
        code: "SUBSCRIPTION_SUSPENDED",
        message: "Your subscription is currently suspended for this exam app.",
      };
    }
    if (isCancelled) lastCancelled = true;
    if (isPro && expiresAt > 0 && expiresAt <= nowMs) lastExpired = true;
  }

  if (lastCancelled) {
    return {
      allowed: false,
      code: "SUBSCRIPTION_CANCELLED",
      message: "Your subscription has been cancelled. Renew to access Study PDFs.",
    };
  }
  if (lastExpired) {
    return {
      allowed: false,
      code: "SUBSCRIPTION_EXPIRED",
      message: "Your subscription has expired. Please renew your plan to view Study PDFs.",
    };
  }
  return {
    allowed: false,
    code: foundProfile ? "NO_ACTIVE_SUBSCRIPTION" : "PROFILE_NOT_SUBSCRIBED",
    message: "Active Subscription is required to view this PDF. Please upgrade to Pro.",
  };
}

// ============================================================================
// UPLOAD ENDPOINTS (Assets, MCQ JSON Content, Private PDFs)
// ============================================================================

async function handleUploadAsset(request, env) {
  if (!env.ASSETS_BUCKET) {
    return jsonResponse(
      { error: "ASSET_STORAGE_UNAVAILABLE", message: "Image storage is not configured on the server." },
      503,
      request,
      env
    );
  }
  const auth = await requireFirebaseAuth(request, env);
  const url = new URL(request.url);
  const rawKey = url.searchParams.get("key") || request.headers.get("X-Object-Key") || "";
  const key = decodeAndValidateKey(rawKey);
  if (!key) {
    return jsonResponse({ error: "INVALID_KEY", message: "Valid object key is required." }, 400, request, env);
  }

  const appIdFromKey = resolveStrictAppIdFromKey(key);
  const headerAppId = (request.headers.get("X-App-Id") || "").trim();
  if (!appIdFromKey || (headerAppId && headerAppId !== appIdFromKey)) {
    return jsonResponse(
      { error: "APP_MISMATCH", message: "Requested app ID does not match storage path." },
      403,
      request,
      env
    );
  }
  const appId = appIdFromKey;
  const isAdmin = isAuthorizedAdmin(auth.claims, env);

  // Students may upload ONLY their own profile picture; all other assets require Admin
  const tokenTenant =
    typeof auth.claims?.firebase?.tenant === "string" ? auth.claims.firebase.tenant.trim() : "";
  const configuredTenant = (env.FIREBASE_TENANT_ID || env.ADMIN_TENANT_ID || "").trim();
  const headerTenant = (request.headers.get("X-Tenant-Id") || "").trim();
  const ownProfilePrefix = `apps/${appId}/users/${auth.claims.sub}/profile_`;
  const remainderAfterPrefix = key.startsWith(ownProfilePrefix) ? key.slice(ownProfilePrefix.length) : "";
  const tenantMatches = !configuredTenant
    ? !headerTenant || !tokenTenant || headerTenant === tokenTenant
    : Boolean(tokenTenant) && (!headerTenant || headerTenant === tokenTenant);
  const isStudentOwnProfile =
    !isAdmin &&
    tenantMatches &&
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
      request,
      env
    );
  }

  const maxAllowedBytes =
    isStudentOwnProfile || isDefaultProfileKey ? MAX_PROFILE_IMAGE_BYTES : MAX_ASSET_BYTES;
  const declaredLength = Number(request.headers.get("Content-Length"));
  if (Number.isFinite(declaredLength) && declaredLength > maxAllowedBytes) {
    const limitMb = Math.round(maxAllowedBytes / (1024 * 1024));
    return jsonResponse(
      { error: "INVALID_SIZE", message: `Image must be between 1 byte and ${limitMb} MB.` },
      413,
      request,
      env
    );
  }
  const buffer = await request.arrayBuffer();
  if (buffer.byteLength <= 0 || buffer.byteLength > maxAllowedBytes) {
    const limitMb = Math.round(maxAllowedBytes / (1024 * 1024));
    return jsonResponse(
      { error: "INVALID_SIZE", message: `Image must be between 1 byte and ${limitMb} MB.` },
      413,
      request,
      env
    );
  }

  const normalizedType = contentType === "image/jpg" ? "image/jpeg" : contentType;
  const detectedType = detectImageContentType(new Uint8Array(buffer));
  if (!detectedType) {
    return jsonResponse(
      { error: "INVALID_IMAGE", message: "File header does not match a valid JPEG, PNG, or WebP image." },
      400,
      request,
      env
    );
  }
  if (detectedType !== normalizedType) {
    return jsonResponse(
      { error: "IMAGE_TYPE_MISMATCH", message: "The image file format does not match its declared content type." },
      415,
      request,
      env
    );
  }
  try {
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
    const storedObject = await env.ASSETS_BUCKET.head(key);
    if (!storedObject || storedObject.size !== buffer.byteLength) {
      throw new Error("R2 object verification failed after upload.");
    }
  } catch (err) {
    console.error("R2 asset write or verification failed", {
      key,
      appId,
      sizeBytes: buffer.byteLength,
      error: err?.message || String(err),
    });
    return jsonResponse(
      {
        error: "ASSET_STORAGE_WRITE_FAILED",
        message: "The image could not be verified in cloud storage. Please retry or contact an administrator.",
      },
      502,
      request,
      env
    );
  }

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
    request,
    env
  );
}

async function handleUploadContent(request, env) {
  const auth = await requireAdminAuth(request, env);
  const url = new URL(request.url);
  const rawKey = url.searchParams.get("key") || request.headers.get("X-Object-Key") || "";
  const key = decodeAndValidateKey(rawKey);
  if (!key) {
    return jsonResponse({ error: "INVALID_KEY", message: "Valid content key is required." }, 400, request);
  }

  const appId = resolveAppIdFromRequestAndKey(request, key, env);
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
      tenantId: request.headers.get("X-Tenant-Id") || env.FIREBASE_TENANT_ID || env.ADMIN_TENANT_ID || "",
      uploadedBy: auth.claims.sub,
      uploadedAt: version,
    },
  });

  const cdnUrl = `${url.origin}/content/${key}`;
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
  if (!env.DOCUMENTS_BUCKET) {
    return jsonResponse(
      { error: "DOCUMENT_STORAGE_UNAVAILABLE", message: "Private PDF storage is not configured on the server." },
      503,
      request,
      env
    );
  }
  const auth = await requireAdminAuth(request, env);
  const url = new URL(request.url);
  const rawKey = url.searchParams.get("key") || request.headers.get("X-Object-Key") || "";
  const key = decodeAndValidateKey(rawKey);
  if (!key) {
    return jsonResponse({ error: "INVALID_KEY", message: "Valid PDF key is required." }, 400, request, env);
  }

  const appId = resolveAppIdFromRequestAndKey(request, key, env);
  if (!isAllowedDocumentPrefix(key, appId)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "PDF key must stay under pdf_documents/<appId>/ or apps/<appId>/current_affairs/." },
      400,
      request,
      env
    );
  }

  const declaredLengthHeader = request.headers.get("Content-Length");
  if (declaredLengthHeader !== null) {
    const declaredLength = Number(declaredLengthHeader);
    if (!Number.isSafeInteger(declaredLength) || declaredLength <= 0) {
      return jsonResponse(
        { error: "INVALID_SIZE", message: "PDF Content-Length must be a positive byte count." },
        400,
        request,
        env
      );
    }
    if (declaredLength > MAX_SINGLE_PDF_BYTES) {
      return jsonResponse(
        {
          error: "INVALID_SIZE",
          message: "Single-request PDF upload must be <= 95 MB. Use multipart endpoints for larger PDFs.",
        },
        413,
        request,
        env
      );
    }
  }

  const buffer = await request.arrayBuffer();
  if (buffer.byteLength <= 0 || buffer.byteLength > MAX_SINGLE_PDF_BYTES) {
    return jsonResponse(
      {
        error: "INVALID_SIZE",
        message: "Single-request PDF upload must be <= 95 MB. Use multipart endpoints for larger PDFs.",
      },
      413,
      request,
      env
    );
  }

  if (!hasPdfMagicBytes(new Uint8Array(buffer))) {
    return jsonResponse(
      { error: "INVALID_PDF", message: "Uploaded file is missing the required '%PDF-' magic header." },
      400,
      request,
      env
    );
  }

  try {
    await env.DOCUMENTS_BUCKET.put(key, buffer, {
      httpMetadata: {
        contentType: "application/pdf",
        cacheControl: "private, no-store",
      },
      customMetadata: {
        appId,
        tenantId: request.headers.get("X-Tenant-Id") || env.FIREBASE_TENANT_ID || env.ADMIN_TENANT_ID || "",
        uploadedBy: auth.claims.sub,
        uploadedAt: String(Date.now()),
      },
    });
    const storedObject = await env.DOCUMENTS_BUCKET.head(key);
    if (!storedObject || storedObject.size !== buffer.byteLength) {
      throw new Error("R2 PDF object verification failed after upload.");
    }
  } catch (err) {
    console.error("R2 PDF write or verification failed", {
      key,
      appId,
      sizeBytes: buffer.byteLength,
      error: err?.message || String(err),
    });
    return jsonResponse(
      {
        error: "DOCUMENT_STORAGE_WRITE_FAILED",
        message: "The PDF could not be verified in private cloud storage. Please retry or contact an administrator.",
      },
      502,
      request,
      env
    );
  }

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
    request,
    env
  );
}

// ============================================================================
// LARGE PDF R2 MULTIPART UPLOAD (Admin Only — supports GB-sized PDFs!)
// ============================================================================

async function handleMultipartStart(request, env) {
  if (!env.DOCUMENTS_BUCKET) {
    return jsonResponse(
      { error: "DOCUMENT_STORAGE_UNAVAILABLE", message: "Private PDF storage is not configured on the server." },
      503,
      request,
      env
    );
  }
  const auth = await requireAdminAuth(request, env);
  const body = await request.json().catch(() => ({}));
  const key = decodeAndValidateKey(body?.key || "");
  if (!key) {
    return jsonResponse({ error: "INVALID_KEY", message: "Valid PDF key is required." }, 400, request, env);
  }
  const appId = resolveAppIdFromRequestAndKey(request, key, env);
  if (!isAllowedDocumentPrefix(key, appId)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "PDF key is outside allowed app prefix." },
      400,
      request,
      env
    );
  }

  const expectedSizeBytes = Number(body?.expectedSizeBytes);
  if (!Number.isSafeInteger(expectedSizeBytes) || expectedSizeBytes <= MULTIPART_PDF_THRESHOLD_BYTES ||
      expectedSizeBytes > MAX_PDF_UPLOAD_BYTES) {
    return jsonResponse(
      { error: "INVALID_SIZE", message: "Multipart PDF size must be greater than 20 MB and no more than 3 GB." },
      413,
      request,
      env
    );
  }

  let multipart;
  try {
    multipart = await env.DOCUMENTS_BUCKET.createMultipartUpload(key, {
      httpMetadata: {
        contentType: "application/pdf",
        cacheControl: "private, no-store",
      },
      customMetadata: {
        appId,
        tenantId: body?.tenantId || request.headers.get("X-Tenant-Id") || env.FIREBASE_TENANT_ID || env.ADMIN_TENANT_ID || "",
        uploadedBy: auth.claims.sub,
        uploadedAt: String(Date.now()),
        expectedSizeBytes: String(expectedSizeBytes),
      },
    });
  } catch (err) {
    console.error("R2 multipart PDF initialization failed", {
      key,
      appId,
      error: err?.message || String(err),
    });
    return jsonResponse(
      {
        error: "DOCUMENT_STORAGE_WRITE_FAILED",
        message: "Private cloud storage could not start the PDF upload. Please retry or contact an administrator.",
      },
      502,
      request,
      env
    );
  }

  return jsonResponse(
    {
      bucket: "learning-app-documents",
      key: multipart.key,
      uploadId: multipart.uploadId,
    },
    200,
    request,
    env
  );
}

async function handleMultipartPart(request, env) {
  if (!env.DOCUMENTS_BUCKET) {
    return jsonResponse(
      { error: "DOCUMENT_STORAGE_UNAVAILABLE", message: "Private PDF storage is not configured on the server." },
      503,
      request,
      env
    );
  }
  await requireAdminAuth(request, env);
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

  let uploadedPart;
  try {
    const multipart = env.DOCUMENTS_BUCKET.resumeMultipartUpload(key, uploadId);
    uploadedPart = await multipart.uploadPart(partNumber, buffer);
  } catch (err) {
    console.error("R2 multipart PDF part upload failed", {
      key,
      partNumber,
      error: err?.message || String(err),
    });
    return jsonResponse(
      {
        error: "DOCUMENT_STORAGE_WRITE_FAILED",
        message: `Private cloud storage could not save PDF part ${partNumber}. Please retry the upload.`,
      },
      502,
      request,
      env
    );
  }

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
  if (!env.DOCUMENTS_BUCKET) {
    return jsonResponse(
      { error: "DOCUMENT_STORAGE_UNAVAILABLE", message: "Private PDF storage is not configured on the server." },
      503,
      request,
      env
    );
  }
  await requireAdminAuth(request, env);
  const url = new URL(request.url);
  const body = await request.json().catch(() => ({}));
  const key = decodeAndValidateKey(body?.key || "");
  const uploadId = String(body?.uploadId || "").trim();
  const expectedSizeBytes = Number(body?.expectedSizeBytes);
  const parts = Array.isArray(body?.parts) ? body.parts : [];

  if (!key || !uploadId || parts.length === 0 ||
      !Number.isSafeInteger(expectedSizeBytes) || expectedSizeBytes <= MULTIPART_PDF_THRESHOLD_BYTES ||
      expectedSizeBytes > MAX_PDF_UPLOAD_BYTES) {
    return jsonResponse(
      {
        error: "INVALID_PARAMS",
        message: "key, uploadId, expectedSizeBytes within the multipart limit, and non-empty parts[] are required.",
      },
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

  const sanitizedParts = parts
    .map((p) => ({
      partNumber: Number(p.partNumber),
      etag: String(p.etag || ""),
      sizeBytes: Number(p.sizeBytes),
    }))
    .filter((p) =>
      Number.isInteger(p.partNumber) &&
      p.partNumber >= 1 &&
      p.etag.length > 0 &&
      Number.isSafeInteger(p.sizeBytes) &&
      p.sizeBytes > 0 &&
      p.sizeBytes <= MAX_MULTIPART_PART_BYTES
    )
    .sort((a, b) => a.partNumber - b.partNumber);
  const declaredPartsSize = sanitizedParts.reduce((total, part) => total + part.sizeBytes, 0);
  const uniquePartNumbers = new Set(sanitizedParts.map((part) => part.partNumber));
  if (sanitizedParts.length !== parts.length ||
      uniquePartNumbers.size !== sanitizedParts.length ||
      declaredPartsSize !== expectedSizeBytes) {
    return jsonResponse(
      { error: "INVALID_SIZE", message: "Multipart part sizes do not match the declared PDF size." },
      413,
      request,
      env
    );
  }

  const multipart = env.DOCUMENTS_BUCKET.resumeMultipartUpload(key, uploadId);
  let completed;
  try {
    completed = await multipart.complete(
      sanitizedParts.map(({ partNumber, etag }) => ({ partNumber, etag }))
    );
    const storedObject = await env.DOCUMENTS_BUCKET.head(key);
    if (completed.size !== expectedSizeBytes || !storedObject ||
        storedObject.size !== completed.size ||
        storedObject.httpMetadata?.contentType !== "application/pdf") {
      throw new Error("R2 multipart PDF verification failed after completion.");
    }
  } catch (err) {
    console.error("R2 multipart PDF completion or verification failed", {
      key,
      error: err?.message || String(err),
    });
    return jsonResponse(
      {
        error: "DOCUMENT_STORAGE_WRITE_FAILED",
        message: "The completed PDF could not be verified in private cloud storage. Please retry the upload.",
      },
      502,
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
  if (!env.DOCUMENTS_BUCKET) {
    return jsonResponse(
      { error: "DOCUMENT_STORAGE_UNAVAILABLE", message: "Private PDF storage is not configured on the server." },
      503,
      request,
      env
    );
  }
  await requireAdminAuth(request, env);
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
  try {
    const multipart = env.DOCUMENTS_BUCKET.resumeMultipartUpload(key, uploadId);
    await multipart.abort();
  } catch (err) {
    console.error("R2 multipart PDF abort failed", {
      key,
      error: err?.message || String(err),
    });
    return jsonResponse(
      { error: "DOCUMENT_STORAGE_ABORT_FAILED", message: "Private cloud storage could not cancel this upload." },
      502,
      request,
      env
    );
  }
  return jsonResponse({ aborted: true, key, uploadId }, 200, request, env);
}

// ============================================================================
// ADMIN OBJECT MANAGEMENT (Meta / Copy for Trash / Delete)
// ============================================================================

async function handleGetObjectMeta(request, env) {
  await requireAdminAuth(request, env);
  const url = new URL(request.url);
  const bucketName = (url.searchParams.get("bucket") || "").trim().toLowerCase();
  const key = decodeAndValidateKey(url.searchParams.get("key") || "");
  const bucket = resolveBucketBinding(bucketName, env);
  if (!bucket || !key) {
    return jsonResponse({ error: "INVALID_PARAMS", message: "Valid bucket and key required." }, 400, request, env);
  }
  const head = await bucket.head(key);
  if (!head) {
    return jsonResponse({ error: "NOT_FOUND", message: "Object not found." }, 404, request, env);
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
    request,
    env
  );
}

async function handleCopyObject(request, env) {
  await requireAdminAuth(request, env);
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
  const auth = await requireFirebaseAuth(request, env);
  const url = new URL(request.url);
  const bucketName = (url.searchParams.get("bucket") || "").trim().toLowerCase();
  const key = decodeAndValidateKey(url.searchParams.get("key") || "");
  const bucket = resolveBucketBinding(bucketName, env);
  if (!bucket || !key || !isAllowedKeyForBucket(bucketName, key)) {
    return jsonResponse({ error: "INVALID_PARAMS", message: "Valid bucket and key required." }, 400, request);
  }

  const isAdmin = isAuthorizedAdmin(auth.claims, env);
  if (!isAdmin) {
    const appId = resolveStrictAppIdFromKey(key);
    const tokenTenant =
      typeof auth.claims?.firebase?.tenant === "string" ? auth.claims.firebase.tenant.trim() : "";
    const configuredTenant = (env.FIREBASE_TENANT_ID || env.ADMIN_TENANT_ID || "").trim();
    const ownProfilePrefix = appId ? `apps/${appId}/users/${auth.claims.sub}/profile_` : "";
    const remainder = ownProfilePrefix && key.startsWith(ownProfilePrefix) ? key.slice(ownProfilePrefix.length) : "";
    const isAssetsBucket = bucketName === "assets" || bucketName === "learning-app-assets";
    const isOwnerProfileDelete =
      isAssetsBucket &&
      Boolean(appId) &&
      (!configuredTenant || Boolean(tokenTenant)) &&
      key.startsWith(ownProfilePrefix) &&
      remainder.length > 0 &&
      !remainder.includes("/");
    if (!isOwnerProfileDelete) {
      return jsonResponse(
        { error: "FORBIDDEN", message: "Authorization required to delete this object." },
        403,
        request,
        env
      );
    }
  }

  const existed = Boolean(await bucket.head(key));
  if (!existed) {
    try {
      await purgeDeletedObjectCache(request, env, bucketName, key);
    } catch (error) {
      return jsonResponse(
        {
          error: "CACHE_PURGE_FAILED",
          message: "The object was already absent, but its CDN cache entry could not be purged. Retry.",
        },
        502,
        request,
        env
      );
    }
    return jsonResponse({ deleted: false, bucket: bucketName, key }, 200, request);
  }
  await bucket.delete(key);
  const remaining = await bucket.head(key);
  if (remaining) {
    return jsonResponse(
      { error: "DELETE_VERIFICATION_FAILED", message: "The storage object could not be deleted." },
      502,
      request
    );
  }
  try {
    await purgeDeletedObjectCache(request, env, bucketName, key);
  } catch (error) {
    return jsonResponse(
      {
        error: "CACHE_PURGE_FAILED",
        message: "The object was deleted, but its CDN cache entry could not be purged. Retry deletion.",
      },
      502,
      request,
      env
    );
  }
  return jsonResponse({ deleted: existed, bucket: bucketName, key }, 200, request);
}

async function purgeDeletedObjectCache(request, env, bucketName, key) {
  const cache = typeof caches !== "undefined" && caches?.default ? caches.default : null;
  if (!cache) return;
  const urls = [];
  const requestUrl = new URL(request.url);
  if (bucketName === "content" || bucketName === "learning-app-content") {
    urls.push(new URL(`/content/${key}`, requestUrl.origin).toString());
  } else if (bucketName === "assets" || bucketName === "learning-app-assets") {
    const publicBase = (env.PUBLIC_ASSETS_URL || "https://app-cdn.learning-academy.in").replace(
      /\/+$/,
      ""
    );
    urls.push(`${publicBase}/${key}`);
  }
  for (const url of urls) {
    await cache.delete(new Request(url, { method: "GET" }));
  }
}

// ============================================================================
// ============================================================================
// FIREBASE AUTH JWT VERIFICATION (RS256 via Web Crypto API)
// ============================================================================

const DEFAULT_TRUSTED_FIREBASE_PROJECTS = [
  ...DATA_FIREBASE_PROJECTS,
  "learning-academy-telangana",
  "learning-academy-central",
  "learning-academy-south-exams",
  "learning-academy-north-exams",
];

function getTrustedFirebaseProjects(env) {
  const configured = [
    env.FIREBASE_PROJECT_ID,
    ...(env.TRUSTED_FIREBASE_PROJECT_IDS || "").split(","),
    ...DEFAULT_TRUSTED_FIREBASE_PROJECTS,
  ]
    .map((s) => (typeof s === "string" ? s.trim() : ""))
    .filter(Boolean);
  return Array.from(new Set(configured));
}

async function requireFirebaseAuth(request, env) {
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    throw httpError(401, "AUTH_REQUIRED", "Missing Firebase Authorization Bearer token.");
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken || idToken.length > 8192) {
    throw httpError(401, "INVALID_TOKEN", "Invalid Firebase Authorization token.");
  }
  const claims = await verifyFirebaseIdToken(idToken, env);
  if (claims?.firebase?.sign_in_provider === "anonymous") {
    throw httpError(403, "ANONYMOUS_NOT_ALLOWED", "Anonymous sessions are not permitted.");
  }
  return { idToken, claims };
}

async function requireAdminAuth(request, env) {
  const auth = await requireFirebaseAuth(request, env);
  if (!isAuthorizedAdmin(auth.claims, env)) {
    throw httpError(403, "ADMIN_REQUIRED", "Authorized Admin account is required for this action.");
  }
  return auth;
}

function isAuthorizedAdmin(claims, env) {
  if (!claims || !claims.sub) return false;
  const tokenTenant = typeof claims.firebase?.tenant === "string" ? claims.firebase.tenant.trim() : "";
  const configuredTenant = (env.FIREBASE_TENANT_ID || env.ADMIN_TENANT_ID || "").trim();

  // If a multi-tenant Identity Platform tenant is configured and token has tenant, require match
  if (configuredTenant && tokenTenant && tokenTenant !== configuredTenant) {
    return false;
  }

  if (env.ADMIN_UID && claims.sub === env.ADMIN_UID) {
    return true;
  }
  const email = typeof claims.email === "string" ? claims.email.trim().toLowerCase() : "";
  const signInProvider =
    typeof claims.firebase?.sign_in_provider === "string" ? claims.firebase.sign_in_provider : "";
  const adminEmails = (env.ADMIN_EMAILS || "")
    .split(",")
    .map((e) => e.trim().toLowerCase())
    .filter(Boolean);
  if (
    email &&
    adminEmails.includes(email) &&
    (signInProvider === "google.com" || signInProvider === "password" || claims.email_verified === true)
  ) {
    return true;
  }
  return false;
}

async function verifyFirebaseIdToken(token, env) {
  const trustedProjects = getTrustedFirebaseProjects(env);
  if (trustedProjects.length === 0) {
    throw httpError(500, "MISCONFIGURED", "No trusted FIREBASE_PROJECT_ID is configured.");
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
  const tokenAudience = payload.aud;
  if (!tokenAudience || !trustedProjects.includes(tokenAudience)) {
    throw httpError(401, "INVALID_AUDIENCE", `Firebase token audience mismatch: ${tokenAudience} is not in trusted projects.`);
  }

  const expectedIssuer = `https://securetoken.google.com/${tokenAudience}`;
  if (payload.iss !== expectedIssuer) {
    throw httpError(401, "INVALID_ISSUER", "Firebase token issuer mismatch.");
  }
  if (typeof payload.sub !== "string" || !payload.sub || payload.sub.length > 128) {
    throw httpError(401, "INVALID_SUBJECT", "Firebase token subject missing.");
  }
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
    throw httpError(401, "TOKEN_EXPIRED", "Firebase session expired. Please sign in again.");
  }
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 300) {
    throw httpError(401, "INVALID_IAT", "Firebase token issued-at time is invalid.");
  }

  const jwk = await getGoogleFirebaseJwk(header.kid);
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

async function getGoogleFirebaseJwk(kid) {
  const now = Date.now();
  if (cachedJwks && now < cachedJwksExpiresAt && cachedJwks[kid]) {
    return cachedJwks[kid];
  }

  const res = await fetch(FIREBASE_JWK_URL, {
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
      parts[0] === "voice" ||
      parts[0] === "trash") &&
    parts.length >= 2
  ) {
    const candidate = parts[1];
    if (/^[A-Za-z0-9._-]{2,80}$/.test(candidate)) {
      return candidate;
    }
  }
  return null;
}

function resolveAppIdFromRequestAndKey(request, key, env) {
  const fromKey = resolveStrictAppIdFromKey(key);
  if (fromKey) return fromKey;
  const headerAppId = (request.headers.get("X-App-Id") || "").trim();
  if (/^[A-Za-z0-9._-]{2,80}$/.test(headerAppId)) {
    return headerAppId;
  }
  return env.ADMIN_APP_ID || env.DEFAULT_APP_ID || "andhra-pradesh-appsc-group-2";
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
    `apps/${appId}/users/`,
  ];
  return allowed.some((prefix) => key.startsWith(prefix));
}

function isAllowedDocumentPrefix(key, appId) {
  const allowed = [
    `pdf_documents/${appId}/`,
    `apps/${appId}/current_affairs/`,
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
      return (
        key.startsWith(`json_packages/${appId}/`) ||
        key.startsWith(`content/${appId}/`) ||
        key.startsWith(`voice/${appId}/`) ||
        key.startsWith(`trash/${appId}/`)
      );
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

function detectImageContentType(bytes) {
  if (bytes.length < 12) return null;
  // JPEG: FF D8 FF
  if (bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) return "image/jpeg";
  // PNG: 89 50 4E 47 0D 0A 1A 0A
  if (
    bytes[0] === 0x89 &&
    bytes[1] === 0x50 &&
    bytes[2] === 0x4e &&
    bytes[3] === 0x47 &&
    bytes[4] === 0x0d &&
    bytes[5] === 0x0a &&
    bytes[6] === 0x1a &&
    bytes[7] === 0x0a
  ) {
    return "image/png";
  }
  // WebP: RIFF....WEBP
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
    return "image/webp";
  }
  return null;
}

function hasPdfMagicBytes(bytes) {
  if (bytes.length < 5) return false;
  return (
    bytes[0] === 0x25 && // %
    bytes[1] === 0x50 && // P
    bytes[2] === 0x44 && // D
    bytes[3] === 0x46 && // F
    bytes[4] === 0x2d // -
  );
}

function readFirestoreString(fields, name) {
  const val = fields?.[name]?.stringValue;
  return typeof val === "string" ? val.trim() : "";
}

function readFirestoreBool(fields, name) {
  return fields?.[name]?.booleanValue === true;
}

function readFirestoreInt(fields, name) {
  const field = fields?.[name];
  if (!field) return 0;
  if (typeof field.integerValue === "string" || typeof field.integerValue === "number") {
    return Number(field.integerValue) || 0;
  }
  if (typeof field.doubleValue === "number") {
    return Math.floor(field.doubleValue);
  }
  if (typeof field.timestampValue === "string") {
    const parsed = Date.parse(field.timestampValue);
    return Number.isNaN(parsed) ? 0 : parsed;
  }
  return 0;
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
  if (trimmed === "https://learning-app-api.sobhadhanaraju1.workers.dev") return true;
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
  applyCorsHeaders(headers, request, env);
  headers.set("Access-Control-Allow-Methods", "GET, HEAD, POST, PUT, DELETE, OPTIONS");
  headers.set("Access-Control-Allow-Headers", "Authorization, Content-Type, X-App-Id, X-Tenant-Id, X-Object-Key, Range");
  headers.set("Access-Control-Max-Age", "86400");
  return new Response(null, { status: 204, headers });
}

function applyCorsHeaders(headers, request, env) {
  const origin = request?.headers?.get("Origin");
  if (!isAllowedCorsOrigin(origin, env)) return;
  headers.set("Access-Control-Allow-Origin", origin);
  headers.set("Vary", "Origin");
  headers.set("Access-Control-Expose-Headers", "Accept-Ranges, Content-Length, Content-Range, ETag");
}

function jsonResponse(payload, status, request, env) {
  const headers = new Headers({
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
  });
  applySecurityHeaders(headers);
  applyCorsHeaders(headers, request, env);
  return new Response(JSON.stringify(payload), { status, headers });
}

function httpError(status, code, message) {
  const err = new Error(message);
  err.status = status;
  err.code = code;
  return err;
}

// ============================================================================
// VOICE LEARNING ENGINE ENDPOINTS (AI VOICE TUTOR + R2 AUDIO CACHE + ANALYTICS)
// ============================================================================

const VOICE_LANGUAGE_LABELS = {
  en: "English",
  hi: "Hindi",
  te: "Telugu",
  ta: "Tamil",
  kn: "Kannada",
  ml: "Malayalam",
  mr: "Marathi",
  bn: "Bengali",
  or: "Odia",
  gu: "Gujarati",
  pa: "Punjabi",
  as: "Assamese",
  mni: "Manipuri",
};

const MAX_VOICE_AUDIO_BYTES = 15 * 1024 * 1024;
const voiceRateWindow = new Map();

function enforceVoiceRateLimit(rateKey, maxPerMinute) {
  const now = Date.now();
  const entry = voiceRateWindow.get(rateKey);
  if (!entry || now - entry.windowStartMs > 60_000) {
    voiceRateWindow.set(rateKey, { windowStartMs: now, count: 1 });
    return { allowed: true, remaining: Math.max(0, maxPerMinute - 1) };
  }
  if (entry.count >= maxPerMinute) {
    return { allowed: false, remaining: 0 };
  }
  entry.count += 1;
  return { allowed: true, remaining: Math.max(0, maxPerMinute - entry.count) };
}

async function handleVoiceTutor(request, env, ctx) {
  const auth = await requireFirebaseAuth(request, env);
  const body = await request.json().catch(() => null);
  if (!body || typeof body !== "object") {
    return jsonResponse({ error: "INVALID_BODY", message: "JSON body is required." }, 400, request, env);
  }

  const appId = String(body.appId || request.headers.get("X-App-Id") || "").trim();
  if (!/^[A-Za-z0-9._-]{2,80}$/.test(appId)) {
    return jsonResponse({ error: "INVALID_APP_ID", message: "Valid exam appId is required." }, 400, request, env);
  }

  const rawLang = String(body.languageCode || "en").trim().toLowerCase();
  if (rawLang === "ur" || rawLang === "urdu") {
    return jsonResponse(
      { error: "LANGUAGE_NOT_PERMITTED", message: "Urdu is disabled under Learning Academy policy." },
      400,
      request,
      env
    );
  }
  const languageCode = VOICE_LANGUAGE_LABELS[rawLang] ? rawLang : "en";
  const prompt = String(body.prompt || "").trim();
  if (!prompt || prompt.length > 1200) {
    return jsonResponse(
      { error: "INVALID_PROMPT", message: "Spoken question must be between 1 and 1200 characters." },
      400,
      request,
      env
    );
  }

  const isAdmin = isAuthorizedAdmin(auth.claims, env);
  const tokenTenant =
    typeof auth.claims?.firebase?.tenant === "string" ? auth.claims.firebase.tenant.trim() : "";

  let isProUser = isAdmin;
  if (!isAdmin) {
    const configuredTenant = (env.FIREBASE_TENANT_ID || env.ADMIN_TENANT_ID || "").trim();
    if (configuredTenant && !tokenTenant) {
      return jsonResponse(
        { error: "TENANT_REQUIRED", message: "Tenant-scoped sign-in is required for AI Voice Tutor." },
        403,
        request,
        env
      );
    }
    const subStatus = await verifyActiveStudentSubscription(
      auth.idToken,
      auth.claims.sub,
      appId,
      tokenTenant,
      env,
      auth.claims.aud
    );
    isProUser = subStatus.allowed === true;
  }

  // Free students get limited sample AI tutoring (5 req/min cap, capped response), Pro & Admin get higher cap
  const perMinuteLimit = isProUser ? 20 : 5;
  const rate = enforceVoiceRateLimit(`${appId}:${auth.claims.sub}:tutor`, perMinuteLimit);
  if (!rate.allowed) {
    return jsonResponse(
      { error: "RATE_LIMITED", message: "Too many AI Voice Tutor questions. Please wait a minute before asking again." },
      429,
      request,
      env
    );
  }

  const geminiKey = (env.GEMINI_API_KEY || "").trim();
  if (!geminiKey) {
    return jsonResponse(
      {
        error: "AI_SERVICE_UNCONFIGURED",
        message: "AI Voice Tutor is not yet configured on the server (GEMINI_API_KEY secret missing).",
      },
      503,
      request,
      env
    );
  }

  const languageName = VOICE_LANGUAGE_LABELS[languageCode] || "English";
  const subjectName = String(body.subjectName || "").trim().slice(0, 140);
  const unitName = String(body.unitName || "").trim().slice(0, 140);
  const topicName = String(body.topicName || "").trim().slice(0, 140);
  const questionContext = String(body.questionContext || "").trim().slice(0, 1500);

  const systemInstruction = [
    "You are an expert Indian Competitive Exam Voice Tutor for Learning Academy.",
    `Respond strictly in natural, clear spoken ${languageName} suitable for Text-to-Speech listening.`,
    "Keep explanations concise (4-6 clear sentences), accurate, exam-focused, and easy to understand by ear.",
    "Never use markdown tables, raw URLs, bullet symbols (* or #), or emojis so TTS reads naturally.",
    "Read-only rule: never claim to alter official MCQs, answers, or translations.",
    subjectName ? `Current Subject: ${subjectName}.` : "",
    unitName ? `Unit: ${unitName}.` : "",
    topicName ? `Topic: ${topicName}.` : "",
    questionContext ? `Active Question Context: ${questionContext}` : "",
  ]
    .filter(Boolean)
    .join("\n");

  const contents = [];
  if (Array.isArray(body.history)) {
    for (const item of body.history.slice(-6)) {
      const role = item?.role === "model" || item?.role === "assistant" ? "model" : "user";
      const text = String(item?.text || "").trim().slice(0, 600);
      if (text) {
        contents.push({ role, parts: [{ text }] });
      }
    }
  }
  contents.push({ role: "user", parts: [{ text: prompt }] });

  const modelId = (env.GEMINI_VOICE_MODEL || "gemini-2.0-flash").trim();
  const geminiUrl = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
    modelId
  )}:generateContent?key=${encodeURIComponent(geminiKey)}`;

  const geminiRes = await fetch(geminiUrl, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: systemInstruction }] },
      contents,
      generationConfig: {
        temperature: 0.4,
        maxOutputTokens: 450,
      },
    }),
    signal: AbortSignal.timeout(25_000),
  });

  if (!geminiRes.ok) {
    const errText = await geminiRes.text().catch(() => "");
    return jsonResponse(
      {
        error: "AI_UPSTREAM_ERROR",
        message: `AI Voice Tutor is temporarily busy (${geminiRes.status}). Please retry.`,
        detail: errText.slice(0, 200),
      },
      502,
      request,
      env
    );
  }

  const geminiData = await geminiRes.json().catch(() => ({}));
  const replyText = (
    geminiData?.candidates?.[0]?.content?.parts
      ?.map((p) => p?.text || "")
      .join(" ") || ""
  )
    .replace(/[*#_`~]+/g, "")
    .replace(/\s+/g, " ")
    .trim();

  if (!replyText) {
    return jsonResponse(
      { error: "EMPTY_AI_REPLY", message: "AI Voice Tutor could not generate an answer. Please rephrase." },
      502,
      request,
      env
    );
  }

  return jsonResponse(
    {
      replyText,
      languageCode,
      remainingDailyQuota: rate.remaining,
      modelUsed: modelId,
      isProSession: isProUser,
    },
    200,
    request,
    env
  );
}

async function handleGetVoiceAudio(request, env, key) {
  const auth = await requireFirebaseAuth(request, env);
  const appId = resolveStrictAppIdFromKey(key);
  if (!appId || !key.startsWith(`voice/${appId}/`)) {
    return jsonResponse({ error: "FORBIDDEN_PATH", message: "Voice audio path not permitted." }, 403, request, env);
  }
  const isAdmin = isAuthorizedAdmin(auth.claims, env);
  const isFreeTrack = key.startsWith(`voice/${appId}/free/`);
  if (!isAdmin && !isFreeTrack) {
    const tokenTenant =
      typeof auth.claims?.firebase?.tenant === "string" ? auth.claims.firebase.tenant.trim() : "";
    const subStatus = await verifyActiveStudentSubscription(
      auth.idToken,
      auth.claims.sub,
      appId,
      tokenTenant,
      env,
      auth.claims.aud
    );
    if (!subStatus.allowed) {
      return jsonResponse(
        { error: "SUBSCRIPTION_REQUIRED", message: subStatus.message || "Active subscription required for cached voice audio." },
        403,
        request,
        env
      );
    }
  }
  const obj =
    request.method === "HEAD" ? await env.CONTENT_BUCKET.head(key) : await env.CONTENT_BUCKET.get(key);
  if (!obj) {
    return jsonResponse({ error: "NOT_FOUND", message: "Cached voice audio not found." }, 404, request, env);
  }
  const headers = new Headers();
  obj.writeHttpMetadata(headers);
  headers.set("Content-Type", obj.httpMetadata?.contentType || "audio/mpeg");
  headers.set("Cache-Control", "private, max-age=86400");
  applySecurityHeaders(headers);
  return new Response(request.method === "HEAD" ? null : obj.body, { status: 200, headers });
}

async function handleUploadVoiceAudio(request, env) {
  const auth = await requireAdminAuth(request, env);
  const url = new URL(request.url);
  const rawKey = url.searchParams.get("key") || request.headers.get("X-Object-Key") || "";
  const key = decodeAndValidateKey(rawKey);
  if (!key) {
    return jsonResponse({ error: "INVALID_KEY", message: "Valid voice audio key required." }, 400, request, env);
  }
  const appId = resolveAppIdFromRequestAndKey(request, key, env);
  if (!key.startsWith(`voice/${appId}/`)) {
    return jsonResponse(
      { error: "INVALID_PATH", message: "Voice audio must be stored under voice/<appId>/." },
      400,
      request,
      env
    );
  }
  const contentType = (request.headers.get("Content-Type") || "audio/mpeg").split(";")[0].trim().toLowerCase();
  if (!new Set(["audio/mpeg", "audio/mp3", "audio/wav", "audio/mp4", "audio/aac", "audio/ogg"]).has(contentType)) {
    return jsonResponse({ error: "UNSUPPORTED_MEDIA_TYPE", message: "Only standard audio MIME types are allowed." }, 415, request, env);
  }
  const buffer = await request.arrayBuffer();
  if (buffer.byteLength <= 0 || buffer.byteLength > MAX_VOICE_AUDIO_BYTES) {
    return jsonResponse({ error: "INVALID_SIZE", message: "Voice audio must be <= 15 MB." }, 413, request, env);
  }
  await env.CONTENT_BUCKET.put(key, buffer, {
    httpMetadata: {
      contentType,
      cacheControl: "private, max-age=2592000",
    },
    customMetadata: {
      appId,
      uploadedBy: auth.claims.sub,
      uploadedAt: String(Date.now()),
    },
  });
  return jsonResponse(
    {
      bucket: "learning-app-content",
      key,
      url: `${url.origin}/api/voice/audio/${key}`,
      sizeBytes: buffer.byteLength,
      contentType,
    },
    200,
    request,
    env
  );
}

async function handleVoiceUsageLog(request, env) {
  const auth = await requireFirebaseAuth(request, env);
  const body = await request.json().catch(() => ({}));
  const appId = String(body?.appId || request.headers.get("X-App-Id") || "").trim();
  if (!/^[A-Za-z0-9._-]{2,80}$/.test(appId)) {
    return jsonResponse({ error: "INVALID_APP_ID", message: "Valid appId is required." }, 400, request, env);
  }
  return jsonResponse(
    {
      logged: true,
      appId,
      uid: auth.claims.sub,
      module: String(body?.module || "unknown").slice(0, 64),
      recordedAtMs: Date.now(),
    },
    200,
    request,
    env
  );
}

// =============================================================================
// SECURE EXTERNAL ARTICLE FETCHER (ADMIN ONLY, SSRF & HTML SANITIZATION)
// =============================================================================

const ARTICLE_FETCH_MAX_BYTES = 1_500_000;
const ARTICLE_FETCH_MAX_REDIRECTS = 4;

function isDisallowedSsrfHost(hostname) {
  const host = String(hostname || "").trim().toLowerCase().replace(/^\[|\]$/g, "");
  if (!host) return true;
  if (
    host === "localhost" ||
    host.endsWith(".localhost") ||
    host.endsWith(".local") ||
    host.endsWith(".internal") ||
    host.endsWith(".home.arpa") ||
    host === "metadata.google.internal" ||
    host === "metadata"
  ) {
    return true;
  }
  const ipv4Match = host.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
  if (ipv4Match) {
    const [a, b] = [Number(ipv4Match[1]), Number(ipv4Match[2])];
    if (
      a === 0 ||
      a === 10 ||
      a === 127 ||
      (a === 169 && b === 254) ||
      (a === 172 && b >= 16 && b <= 31) ||
      (a === 192 && b === 168) ||
      (a === 100 && b >= 64 && b <= 127) ||
      a >= 224
    ) {
      return true;
    }
  }
  if (host.includes(":")) {
    if (
      host === "::1" ||
      host === "::" ||
      host.startsWith("fc") ||
      host.startsWith("fd") ||
      host.startsWith("fe80") ||
      host.startsWith("::ffff:127.") ||
      host.startsWith("::ffff:10.") ||
      host.startsWith("::ffff:192.168.") ||
      host.startsWith("::ffff:169.254.")
    ) {
      return true;
    }
  }
  if (!host.includes(".")) return true;
  return false;
}

function validateExternalArticleUrl(rawUrl) {
  let parsed;
  try {
    parsed = new URL(String(rawUrl || "").trim());
  } catch {
    return { valid: false, reason: "Invalid URL format." };
  }
  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
    return { valid: false, reason: "Only http:// and https:// article URLs are allowed." };
  }
  if (parsed.username || parsed.password) {
    return { valid: false, reason: "URLs containing embedded credentials are not allowed." };
  }
  if (isDisallowedSsrfHost(parsed.hostname)) {
    return { valid: false, reason: "Blocked private, local, or internal network address." };
  }
  return { valid: true, url: parsed.toString(), host: parsed.hostname };
}

function sanitizeArticleHtmlPayload(rawHtml) {
  return String(rawHtml || "")
    .replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, "")
    .replace(/<iframe\b[^>]*>[\s\S]*?<\/iframe>/gi, "")
    .replace(/<object\b[^>]*>[\s\S]*?<\/object>/gi, "")
    .replace(/<embed\b[^>]*\/?>/gi, "")
    .replace(/<form\b[^>]*>[\s\S]*?<\/form>/gi, "")
    .replace(/<(?:nav|header|footer|aside)\b[^>]*>[\s\S]*?<\/(?:nav|header|footer|aside)>/gi, "")
    .replace(/<(?:div|section)\b[^>]*(?:advert|cookie|popup|subscribe|social|share|recommend)[^>]*>[\s\S]*?<\/(?:div|section)>/gi, "")
    .replace(/<img\b[^>]*\/?>/gi, "")
    .replace(/\son[a-z]+\s*=\s*(?:"[^"]*"|'[^']*'|[^\s>]+)/gi, "")
    .replace(/javascript\s*:/gi, "");
}

async function handleFetchExternalArticle(request, env) {
  await requireAdminAuth(request, env);
  const body = await request.json().catch(() => ({}));
  const initialCheck = validateExternalArticleUrl(body?.url);
  if (!initialCheck.valid) {
    return jsonResponse({ error: "INVALID_URL", message: initialCheck.reason }, 400, request, env);
  }

  let currentUrl = initialCheck.url;
  let finalResponse = null;

  for (let hop = 0; hop <= ARTICLE_FETCH_MAX_REDIRECTS; hop++) {
    const hopCheck = validateExternalArticleUrl(currentUrl);
    if (!hopCheck.valid) {
      return jsonResponse({ error: "BLOCKED_REDIRECT", message: hopCheck.reason }, 400, request, env);
    }

    const controller = new AbortController();
    const timeoutId = setTimeout(() => controller.abort(), 12000);
    let resp;
    try {
      resp = await fetch(currentUrl, {
        method: "GET",
        redirect: "manual",
        signal: controller.signal,
        headers: {
          "User-Agent": "LearningAcademyArticleFetcher/1.0 (+https://learningacademy.in)",
          "Accept": "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.8",
          "Accept-Language": "en-US,en;q=0.9",
        },
      });
    } catch (e) {
      clearTimeout(timeoutId);
      return jsonResponse(
        { error: "FETCH_FAILED", message: "Could not reach the external website. You can enter the article manually." },
        502,
        request,
        env
      );
    } finally {
      clearTimeout(timeoutId);
    }

    if (resp.status >= 300 && resp.status < 400) {
      const location = resp.headers.get("Location");
      if (!location) {
        return jsonResponse({ error: "INVALID_REDIRECT", message: "Redirect missing Location header." }, 422, request, env);
      }
      try {
        currentUrl = new URL(location, currentUrl).toString();
      } catch {
        return jsonResponse({ error: "INVALID_REDIRECT", message: "Malformed redirect target." }, 422, request, env);
      }
      continue;
    }

    if (resp.status === 401 || resp.status === 402 || resp.status === 403) {
      return jsonResponse(
        {
          error: "ACCESS_RESTRICTED",
          message: "This website restricts automated access or requires authentication/paywall. Manual article entry is required.",
        },
        422,
        request,
        env
      );
    }

    if (resp.status < 200 || resp.status >= 300) {
      return jsonResponse(
        { error: "UPSTREAM_HTTP_ERROR", message: `External website returned HTTP ${resp.status}.` },
        422,
        request,
        env
      );
    }

    finalResponse = resp;
    break;
  }

  if (!finalResponse) {
    return jsonResponse({ error: "TOO_MANY_REDIRECTS", message: "Too many redirects while fetching article." }, 422, request, env);
  }

  const contentType = (finalResponse.headers.get("Content-Type") || "").toLowerCase();
  if (contentType && !contentType.includes("html") && !contentType.includes("text/") && !contentType.includes("xml")) {
    return jsonResponse(
      { error: "UNSUPPORTED_CONTENT_TYPE", message: `URL returned non-article content (${contentType}).` },
      422,
      request,
      env
    );
  }

  const reader = finalResponse.body?.getReader();
  const chunks = [];
  let totalBytes = 0;
  let truncated = false;
  if (reader) {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      if (!value) continue;
      if (totalBytes + value.byteLength > ARTICLE_FETCH_MAX_BYTES) {
        const remaining = ARTICLE_FETCH_MAX_BYTES - totalBytes;
        if (remaining > 0) {
          chunks.push(value.slice(0, remaining));
          totalBytes += remaining;
        }
        truncated = true;
        try {
          await reader.cancel();
        } catch {}
        break;
      }
      chunks.push(value);
      totalBytes += value.byteLength;
    }
  }

  const combined = new Uint8Array(totalBytes);
  let offset = 0;
  for (const chunk of chunks) {
    combined.set(chunk, offset);
    offset += chunk.byteLength;
  }
  const rawHtml = new TextDecoder("utf-8", { fatal: false }).decode(combined);
  const sanitizedHtml = sanitizeArticleHtmlPayload(rawHtml);

  return jsonResponse(
    {
      status: "ok",
      sourceUrl: currentUrl,
      host: new URL(currentUrl).hostname,
      byteLength: totalBytes,
      truncated,
      sanitizedHtml,
      fetchedAtMs: Date.now(),
    },
    200,
    request,
    env
  );
}
