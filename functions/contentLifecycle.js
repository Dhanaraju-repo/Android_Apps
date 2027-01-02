"use strict";

const crypto = require("crypto");
const path = require("path");
const {
  isAuthorizedSuperAdminToken
} = require("./superAdminAuth");

const MAX_JSON_PACKAGE_BYTES = 50 * 1024 * 1024;
const MAX_TRASH_PAGE_SIZE = 50;
const R2_WORKER_BASE_URL = "https://app-api.learning-academy.in";

function cleanId(value, label) {
  const id = typeof value === "string" ? value.trim() : "";
  if (!id || id.includes("/") || id === "." || id === "..") {
    throw new Error(`${label} is required and must be a single path segment.`);
  }
  return id;
}

function cleanStoragePath(value) {
  const storagePath = typeof value === "string" ? value.trim() : "";
  if (
    !storagePath ||
    storagePath.startsWith("/") ||
    storagePath.includes("\\") ||
    storagePath.split("/").some((part) => part === "." || part === "..")
  ) {
    throw new Error("Invalid Storage path.");
  }
  return storagePath;
}

function getPackageId(appId, subjectId, unitId, topicId, contentLevel) {
  return `pkg_${crypto
    .createHash("sha256")
    .update([appId, subjectId, unitId, topicId, contentLevel].join("|"))
    .digest("hex")
    .slice(0, 40)}`;
}

function countAndValidateJsonQuestions(value) {
  const candidates = [];
  const questionKeys = ["questionText", "question_text", "question", "q"];
  const textAnswerKeys = [
    "correctOption",
    "correct_option",
    "correctAnswer",
    "correct_answer",
    "answer",
    "right_answer",
    "correct"
  ];
  const indexAnswerKeys = [
    "correct_option_index",
    "correctOptionIndex",
    "right_answer_index",
    "answerIndex"
  ];

  const declaredIndexing = String(
    (value && value.shuffle_info && value.shuffle_info.indexing) ||
    (value && value.shuffleInfo && value.shuffleInfo.indexing) ||
    ""
  ).toLowerCase();
  const observedBases = new Set();

  function normalizeOption(val) {
    return String(val ?? "").trim().replace(/\s+/g, " ").replace(/[.;,]+$/, "").toLowerCase();
  }

  function visit(node) {
    if (Array.isArray(node)) {
      node.forEach(visit);
      return;
    }
    if (!node || typeof node !== "object") return;

    const questionKey = questionKeys.find((key) => typeof node[key] === "string");
    if (questionKey) {
      const id = node.id ? String(node.id) : `#${candidates.length + 1}`;
      const options = node.options;
      const isOptionArray = Array.isArray(options);
      const hasOptions =
        (isOptionArray && options.length >= 2) ||
        (options && typeof options === "object" && Object.keys(options).length >= 2) ||
        ["a", "b"].every((key) =>
          typeof node[key] === "string" ||
          typeof node[`option${key.toUpperCase()}`] === "string" ||
          typeof node[`option_${key}`] === "string"
        );
      const rawTextAnswerKey = textAnswerKeys.find(
        (key) => node[key] !== undefined && node[key] !== null && String(node[key]).trim() !== ""
      );
      const rawIndexAnswerKey = indexAnswerKeys.find(
        (key) => node[key] !== undefined && node[key] !== null && String(node[key]).trim() !== ""
      );
      let valid = node[questionKey].trim().length > 0 && hasOptions && Boolean(rawTextAnswerKey || rawIndexAnswerKey);
      let errorDetail = "";

      if (valid && rawIndexAnswerKey) {
        const rawVal = node[rawIndexAnswerKey];
        const rawIdx = typeof rawVal === "boolean" ? NaN : Number(rawVal);
        if (!Number.isInteger(rawIdx)) {
          valid = false;
          errorDetail = `MCQ ${id}: non-integer ${rawIndexAnswerKey} (${rawVal})`;
        } else if (isOptionArray) {
          if (rawTextAnswerKey) {
            const normAns = normalizeOption(node[rawTextAnswerKey]);
            const matchedZero = options.findIndex((opt) => normalizeOption(opt) === normAns);
            if (matchedZero === -1) {
              // Allow letter keys A-D when array options are used
              const upper = String(node[rawTextAnswerKey]).trim().toUpperCase();
              const letterIdx = /^[A-F]$/.test(upper) ? upper.charCodeAt(0) - 65 : -1;
              if (letterIdx === -1 || letterIdx >= options.length) {
                valid = false;
                errorDetail = `MCQ ${id}: ${rawTextAnswerKey} does not match any option`;
              } else if (rawIdx === letterIdx) {
                observedBases.add(0);
              } else if (rawIdx - 1 === letterIdx) {
                observedBases.add(1);
              } else {
                valid = false;
                errorDetail = `MCQ ${id}: ${rawIndexAnswerKey} (${rawIdx}) conflicts with ${rawTextAnswerKey} (${upper})`;
              }
            } else if (rawIdx === matchedZero) {
              observedBases.add(0);
            } else if (rawIdx - 1 === matchedZero) {
              observedBases.add(1);
            } else {
              valid = false;
              errorDetail = `MCQ ${id}: ${rawIndexAnswerKey} (${rawIdx}) does not match ${rawTextAnswerKey}`;
            }
          } else {
            const isExplicitOneBased = declaredIndexing.includes("1-based") || declaredIndexing.includes("1 to");
            const minAllowed = isExplicitOneBased ? 1 : 0;
            const maxAllowed = isExplicitOneBased ? options.length : options.length - 1;
            if (rawIdx < minAllowed || rawIdx > maxAllowed) {
              valid = false;
              errorDetail = `MCQ ${id}: ${rawIndexAnswerKey} (${rawIdx}) out of range [${minAllowed}..${maxAllowed}] for ${options.length} options`;
            }
          }
        }
      }
      if (valid && observedBases.size > 1) {
        valid = false;
        errorDetail = `MCQ ${id}: mixed 0-based and 1-based ${rawIndexAnswerKey} values detected in the same package`;
      }
      candidates.push({ valid, errorDetail });
      return;
    }

    Object.values(node).forEach(visit);
  }

  visit(value);
  if (candidates.length === 0) {
    throw new Error("The JSON package contains no recognizable MCQs.");
  }
  const firstInvalid = candidates.find((candidate) => !candidate.valid);
  if (firstInvalid) {
    throw new Error(
      firstInvalid.errorDetail ||
      "The JSON package contains MCQs missing question text, options, or an answer."
    );
  }
  return candidates.length;
}

const CENTRAL_PROJECT_ID = "android-apps-001";
const REGISTERED_SHARD_PROJECT_PATTERN = /^android-apps-00[1-9]$/;

function isAuthorizedProjectForCentralPlane(runtimeProjectId, mappedProjectId) {
  if (!runtimeProjectId || !mappedProjectId) return false;
  if (mappedProjectId === runtimeProjectId) return true;
  return (
    runtimeProjectId === CENTRAL_PROJECT_ID &&
    REGISTERED_SHARD_PROJECT_PATTERN.test(mappedProjectId)
  );
}

function createContentLifecycleFunctions({
  functions,
  app,
  fieldValue,
  db
}) {
  function fail(code, message) {
    throw new functions.https.HttpsError(code, message);
  }

  function getCallerIdToken(context) {
    const authorization = context && context.rawRequest &&
      context.rawRequest.headers &&
      context.rawRequest.headers.authorization;
    const match = typeof authorization === "string"
      ? authorization.match(/^Bearer\s+(.+)$/i)
      : null;
    if (!match) fail("unauthenticated", "A Firebase ID token is required for Cloudflare R2 access.");
    return match[1];
  }

  async function callR2Worker(context, route, options = {}) {
    const headers = {
      Authorization: `Bearer ${getCallerIdToken(context)}`
    };
    const request = {
      method: options.method || "GET",
      headers
    };
    if (options.body !== undefined) {
      headers["Content-Type"] = "application/json";
      request.body = JSON.stringify(options.body);
    }

    let response;
    try {
      response = await fetch(`${R2_WORKER_BASE_URL}${route}`, request);
    } catch (error) {
      console.error("Cloudflare R2 Worker request failed.", error);
      fail("unavailable", "Cloudflare R2 is temporarily unavailable.");
    }

    let payload = {};
    const raw = await response.text();
    if (raw) {
      try {
        payload = JSON.parse(raw);
      } catch (error) {
        console.error("Cloudflare R2 Worker returned invalid JSON.", error);
        fail("internal", "Cloudflare R2 returned an invalid response.");
      }
    }
    if (!response.ok) {
      if (response.status === 404 && options.allowNotFound) return null;
      const code = response.status === 401 || response.status === 403
        ? "permission-denied"
        : response.status === 404
          ? "not-found"
          : response.status >= 500
            ? "unavailable"
            : "failed-precondition";
      fail(code, payload.message || "The Cloudflare R2 operation failed.");
    }
    return payload;
  }

  async function getR2ObjectMetadata(context, bucketName, objectPath) {
    const query = new URLSearchParams({ bucket: bucketName, key: objectPath });
    return callR2Worker(context, `/api/object/meta?${query}`, { allowNotFound: true });
  }

  async function copyR2Object(context, bucketName, sourcePath, destinationPath) {
    const destination = await getR2ObjectMetadata(context, bucketName, destinationPath);
    if (destination) fail("already-exists", "The Cloudflare R2 destination path is already occupied.");

    const result = await callR2Worker(context, "/api/object/copy", {
      method: "POST",
      body: {
        bucket: bucketName,
        sourceKey: sourcePath,
        destKey: destinationPath
      }
    });
    if (!result.copied) fail("failed-precondition", "Cloudflare R2 did not confirm the object copy.");

    const copied = await getR2ObjectMetadata(context, bucketName, destinationPath);
    const source = await getR2ObjectMetadata(context, bucketName, sourcePath);
    if (!copied || !source || copied.sizeBytes !== source.sizeBytes) {
      fail("failed-precondition", "The Cloudflare R2 copy could not be verified.");
    }
    return copied;
  }

  async function deleteR2Object(context, bucketName, objectPath, options = {}) {
    const existing = await getR2ObjectMetadata(context, bucketName, objectPath);
    if (!existing) {
      if (options.ignoreNotFound) return false;
      fail("not-found", "The Cloudflare R2 object is missing.");
    }

    const query = new URLSearchParams({ bucket: bucketName, key: objectPath });
    const result = await callR2Worker(context, `/api/object?${query}`, { method: "DELETE" });
    if (!result.deleted) fail("failed-precondition", "Cloudflare R2 did not confirm the object deletion.");
    return true;
  }

  async function requireScope(context, data) {
    if (!context || !context.auth) fail("unauthenticated", "Authentication required.");
    if (context.auth.token.admin !== true) {
      fail("permission-denied", "An authenticated administrator is required.");
    }

    const tenantId = context.auth.token.firebase && context.auth.token.firebase.tenant;
    if (typeof tenantId !== "string" || !tenantId.trim()) {
      fail("permission-denied", "A tenant-scoped administrator session is required.");
    }

    let appId;
    try {
      appId = cleanId(data && data.appId, "appId");
    } catch (error) {
      fail("invalid-argument", error.message);
    }

    const appSnapshot = await db.collection("apps").doc(appId).get();
    const tenantConfigSnapshot = await db.collection("tenant_auth_configs").doc(appId).get();
    const appData = appSnapshot.exists ? appSnapshot.data() || {} : {};
    const tenantConfig = tenantConfigSnapshot.exists ? tenantConfigSnapshot.data() || {} : {};
    const configuredTenantId = String(
      appData.firebaseAuthTenantId ||
      appData.tenantId ||
      tenantConfig.firebaseAuthTenantId ||
      tenantConfig.tenantId ||
      ""
    ).trim();
    const resolvedProjectId = String(
      (app.options && app.options.projectId) ||
      process.env.GCLOUD_PROJECT ||
      process.env.GOOGLE_CLOUD_PROJECT ||
      (context.auth.token && context.auth.token.aud) ||
      ""
    ).trim();
    const mappedProjectId = String(tenantConfig.firebaseProjectId || "").trim();
    if (
      tenantConfig.internalAppTenantId !== appId ||
      configuredTenantId !== tenantId ||
      !isAuthorizedProjectForCentralPlane(resolvedProjectId, mappedProjectId)
    ) {
      fail("permission-denied", "This app is not mapped to the signed-in Firebase tenant and project.");
    }

    return { appId, tenantId };
  }

  function resourceRefs(appId, fileType, resourceId) {
    if (fileType === "PDF") {
      return [
        db.collection("pdf_documents").doc(resourceId),
        db.collection("apps").doc(appId).collection("pdf_documents").doc(resourceId)
      ];
    }
    if (fileType === "JSON") {
      return [
        db.collection("json_upload_packages").doc(resourceId),
        db.collection("apps").doc(appId).collection("json_upload_packages").doc(resourceId)
      ];
    }
    return fail("invalid-argument", "Only PDF and JSON files can be moved to Trash.");
  }

  function allowedObjectPrefix(appId, fileType) {
    return fileType === "PDF"
      ? `pdf_documents/${appId}/`
      : `json_packages/${appId}/`;
  }

  function validateObjectPath(storagePath, appId, fileType) {
    let normalizedPath;
    try {
      normalizedPath = cleanStoragePath(storagePath);
    } catch (error) {
      fail("failed-precondition", error.message);
    }
    if (!normalizedPath.startsWith(allowedObjectPrefix(appId, fileType))) {
      fail("permission-denied", "The Storage object does not belong to the requested app.");
    }
    return normalizedPath;
  }

  function makeTrashStoragePath(appId, trashId, fileName) {
    const safeName = path.basename(fileName || "file").replace(/[^\w.-]/g, "_").slice(0, 160) || "file";
    return `trash/${appId}/${trashId}/${safeName}`;
  }

  async function resolveDestinationNames(appId, subjectId, unitId, topicId) {
    const names = {
      subjectName: subjectId,
      unitName: unitId,
      topicName: topicId
    };
    if (!subjectId) return names;

    const appSubjectRef = db.collection("apps").doc(appId).collection("syllabus").doc(subjectId);
    let subjectSnapshot = await appSubjectRef.get();
    if (!subjectSnapshot.exists) {
      subjectSnapshot = await db.collection("syllabus_subjects").doc(subjectId).get();
    }
    if (!subjectSnapshot.exists) return names;

    const subject = subjectSnapshot.data() || {};
    names.subjectName = String(subject.name || subjectId);
    const units = Array.isArray(subject.units) ? subject.units : [];
    const unit = units.find((item) => item && String(item.id || "") === unitId);
    if (!unit) return names;
    names.unitName = String(unit.name || unitId);
    const topics = Array.isArray(unit.topics) ? unit.topics : [];
    const topic = topics.find((item) => item && String(item.id || "") === topicId);
    if (topic) names.topicName = String(topic.name || topicId);
    return names;
  }

  async function inspectJsonPackage(appId, tenantId, storagePath, context) {
    const validPath = validateObjectPath(storagePath, appId, "JSON");
    let storageMetadata;
    let payload;
    let questionCount;
    try {
      const metadata = await getR2ObjectMetadata(context, "content", validPath);
      if (!metadata) fail("not-found", "The staged JSON package is missing from Cloudflare R2.");
      storageMetadata = {
        size: metadata.sizeBytes,
        contentType: metadata.contentType,
        metadata: metadata.customMetadata || {}
      };
      const size = Number(storageMetadata.size || 0);
      if (size <= 0 || size > MAX_JSON_PACKAGE_BYTES) {
        fail("invalid-argument", "The JSON file is empty or exceeds the 50 MB limit.");
      }
      const objectMetadata = storageMetadata.metadata || {};
      if (objectMetadata.appId !== appId || objectMetadata.tenantId !== tenantId) {
        fail("permission-denied", "The staged JSON file does not match the authenticated app and tenant.");
      }
      const normalizedMime = String(storageMetadata.contentType || "")
        .split(";")[0]
        .trim()
        .toLowerCase();
      if (normalizedMime !== "application/json") {
        fail("invalid-argument", "The staged file is not an application/json object.");
      }
      const encodedPath = validPath.split("/").map(encodeURIComponent).join("/");
      const response = await fetch(`${R2_WORKER_BASE_URL}/content/${encodedPath}`);
      if (!response.ok) {
        fail(response.status === 404 ? "not-found" : "unavailable", "The staged JSON package could not be read from Cloudflare R2.");
      }
      const contents = await response.text();
      payload = JSON.parse(contents.replace(/^\uFEFF/, ""));
      questionCount = countAndValidateJsonQuestions(payload);
    } catch (error) {
      if (error instanceof functions.https.HttpsError) throw error;
      console.error("JSON package validation failed.", error);
      if (error instanceof SyntaxError) {
        fail("invalid-argument", `JSON Syntax Error: ${error.message}`);
      }
      if (
        error instanceof Error &&
        (error.message.startsWith("MCQ ") || error.message.startsWith("The JSON package "))
      ) {
        fail("invalid-argument", error.message);
      }
      fail("invalid-argument", "The staged JSON package is unreadable or invalid.");
    }
    return {
      storageMetadata,
      questionCount,
      contentHash: crypto.createHash("sha256").update(JSON.stringify(payload)).digest("hex")
    };
  }

  async function readSource(appId, fileType, resourceId, tenantId) {
    const refs = resourceRefs(appId, fileType, resourceId);
    const snapshots = await Promise.all(refs.map((ref) => ref.get()));
    const records = snapshots
      .filter((snapshot) => snapshot.exists)
      .map((snapshot, index) => ({
        path: refs[index].path,
        data: snapshot.data()
      }));
    if (records.length === 0) fail("not-found", "The file reference was not found.");

    const primary = records.find((record) => record.path.startsWith(`apps/${appId}/`)) || records[0];
    const source = primary.data || {};
    if (String(source.appId || "") !== appId) {
      fail("permission-denied", "The file reference belongs to a different app.");
    }
    const recordTenantId = String(source.firebaseAuthTenantId || source.tenantId || "").trim();
    if (recordTenantId && recordTenantId !== tenantId) {
      fail("permission-denied", "Cross-tenant file operation rejected.");
    }
    const storagePath = validateObjectPath(source.storagePath, appId, fileType);

    return { refs, records, source, storagePath };
  }

  async function copyToTrash(context, appId, fileType, source, storagePath) {
    const trashRef = db.collection("apps").doc(appId).collection("trash").doc();
    const fileName = String(source.fileName || source.originalFileName || source.title || "file");
    const trashStoragePath = makeTrashStoragePath(appId, trashRef.id, fileName);
    const destinationNames = await resolveDestinationNames(
      appId,
      String(source.subjectId || ""),
      String(source.unitId || ""),
      String(source.topicId || "")
    );
    const bucketName = fileType === "PDF" ? "documents" : "content";
    const storageMetadata = await copyR2Object(context, bucketName, storagePath, trashStoragePath);

    const fileSizeBytes = Number(
      source.fileSizeBytes ||
      storageMetadata.sizeBytes ||
      storageMetadata.customMetadata && storageMetadata.customMetadata.expectedSizeBytes ||
      0
    );
    const now = Date.now();
    return {
      trashRef,
      trashStoragePath,
      record: {
        id: trashRef.id,
        appId,
        tenantId: String(source.firebaseAuthTenantId || source.tenantId || ""),
        fileType,
        fileName,
        fileNameLower: fileName.toLowerCase(),
        title: String(source.title || fileName),
        subjectId: String(source.subjectId || ""),
        subjectName: String(source.subjectName || destinationNames.subjectName),
        unitId: String(source.unitId || ""),
        unitName: String(source.unitName || destinationNames.unitName),
        topicId: String(source.topicId || ""),
        topicName: String(source.topicName || destinationNames.topicName),
        fileSizeBytes,
        originalStoragePath: storagePath,
        originalR2Etag: String(storageMetadata.etag || ""),
        trashStoragePath,
        originalRecords: [],
        deletedAt: fieldValue.serverTimestamp(),
        deletedAtMs: now,
        cleanupPending: false
      }
    };
  }

  function validateOriginalRecordPath(appId, recordPath, fileType) {
    const expected = fileType === "PDF"
      ? new Set([`pdf_documents/`, `apps/${appId}/pdf_documents/`])
      : new Set([`json_upload_packages/`, `apps/${appId}/json_upload_packages/`]);
    if (typeof recordPath !== "string") return false;
    return [...expected].some((prefix) => {
      const suffix = recordPath.startsWith(prefix) ? recordPath.slice(prefix.length) : "";
      return Boolean(suffix) && !suffix.includes("/") && suffix !== "." && suffix !== "..";
    });
  }

  const moveFileToTrash = functions.https.onCall(async (data, context) => {
    const { appId, tenantId } = await requireScope(context, data);
    const fileType = String(data.fileType || "").toUpperCase();
    let resourceId;
    try {
      resourceId = cleanId(data.resourceId, "resourceId");
    } catch (error) {
      fail("invalid-argument", error.message);
    }

    const { refs, records, source, storagePath } = await readSource(appId, fileType, resourceId, tenantId);
    const bucketName = fileType === "PDF" ? "documents" : "content";
    const sourceMetadata = await getR2ObjectMetadata(context, bucketName, storagePath);
    if (!sourceMetadata) fail("failed-precondition", "The referenced Cloudflare R2 file is missing.");

    const copy = await copyToTrash(context, appId, fileType, source, storagePath);
    copy.record.tenantId = tenantId;
    copy.record.originalRecords = records;

    const batch = db.batch();
    batch.set(copy.trashRef, copy.record);
    refs.forEach((ref) => batch.delete(ref));
    try {
      await batch.commit();
    } catch (error) {
      try {
        await deleteR2Object(context, bucketName, copy.trashStoragePath, { ignoreNotFound: true });
      } catch (cleanupError) {
        console.error("Failed to clean up a Trash copy after Firestore failure.", cleanupError);
      }
      console.error("Unable to commit file move to Trash.", error);
      fail("internal", "The file could not be moved to Trash.");
    }

    try {
      await deleteR2Object(context, bucketName, storagePath);
    } catch (error) {
      const rollback = db.batch();
      records.forEach((record) => rollback.set(db.doc(record.path), record.data));
      rollback.delete(copy.trashRef);
      try {
        await rollback.commit();
        await deleteR2Object(context, bucketName, copy.trashStoragePath, { ignoreNotFound: true });
      } catch (rollbackError) {
        console.error("Trash move rollback failed; manual repair is required.", rollbackError);
      }
      console.error("Unable to remove the original Storage file during Trash move.", error);
      fail("internal", "The file was not moved because its original Storage object could not be removed.");
    }
    return { success: true, trashId: copy.trashRef.id };
  });

  const listTrash = functions.https.onCall(async (data, context) => {
    const { appId, tenantId } = await requireScope(context, data);
    const requestedPageSize = Number(data.pageSize);
    const pageSize = Number.isInteger(requestedPageSize)
      ? Math.min(MAX_TRASH_PAGE_SIZE, Math.max(1, requestedPageSize))
      : 25;
    const search = String(data.search || "").trim().toLowerCase().slice(0, 80);
    const trashCollection = db.collection("apps").doc(appId).collection("trash");
    let query = search
      ? trashCollection.orderBy("fileNameLower").startAt(search).endAt(`${search}\uf8ff`)
      : trashCollection.orderBy("deletedAtMs", "desc");

    if (data.cursor) {
      const cursorId = cleanId(data.cursor, "cursor");
      const cursor = await trashCollection.doc(cursorId).get();
      if (cursor.exists) query = query.startAfter(cursor);
    }

    const snapshot = await query.limit(pageSize + 1).get();
    const hasMore = snapshot.docs.length > pageSize;
    const pageDocs = snapshot.docs.slice(0, pageSize);
    return {
      entries: pageDocs
        .map((doc) => ({ ...doc.data(), id: doc.id }))
        .filter((entry) => entry.appId === appId && entry.tenantId === tenantId)
        .map((entry) => ({
          id: entry.id,
          appId: entry.appId,
          fileType: entry.fileType,
          fileName: entry.fileName,
          title: entry.title,
          subjectId: entry.subjectId,
          subjectName: entry.subjectName,
          unitId: entry.unitId,
          unitName: entry.unitName,
          topicId: entry.topicId,
          topicName: entry.topicName,
          fileSizeBytes: entry.fileSizeBytes,
          deletedAtMs: entry.deletedAtMs,
          cleanupPending: entry.cleanupPending === true
        })),
      nextCursor: hasMore && pageDocs.length ? pageDocs[pageDocs.length - 1].id : null
    };
  });

  const restoreFromTrash = functions.https.onCall(async (data, context) => {
    const { appId, tenantId } = await requireScope(context, data);
    let trashId;
    try {
      trashId = cleanId(data.trashId, "trashId");
    } catch (error) {
      fail("invalid-argument", error.message);
    }
    const trashRef = db.collection("apps").doc(appId).collection("trash").doc(trashId);
    const trashSnapshot = await trashRef.get();
    if (!trashSnapshot.exists) fail("not-found", "The Trash item no longer exists.");
    const trash = trashSnapshot.data() || {};
    if (trash.appId !== appId || trash.tenantId !== tenantId) {
      fail("permission-denied", "Cross-tenant Trash operation rejected.");
    }

    const fileType = String(trash.fileType || "").toUpperCase();
    const bucketName = fileType === "PDF" ? "documents" : "content";
    const originalStoragePath = validateObjectPath(trash.originalStoragePath, appId, fileType);
    const trashStoragePath = cleanStoragePath(trash.trashStoragePath);
    if (!trashStoragePath.startsWith(`trash/${appId}/${trashId}/`)) {
      fail("permission-denied", "The Trash Storage object is outside the app scope.");
    }
    const originalRecords = Array.isArray(trash.originalRecords) ? trash.originalRecords : [];
    if (originalRecords.length === 0 || originalRecords.some((record) =>
      !record || !validateOriginalRecordPath(appId, record.path, fileType)
    )) {
      fail("failed-precondition", "Original file references are incomplete or invalid.");
    }

    const recordRefs = originalRecords.map((record) => db.doc(record.path));
    const currentSnapshots = await Promise.all(recordRefs.map((ref) => ref.get()));
    if (currentSnapshots.some((snapshot) => snapshot.exists)) {
      fail("already-exists", "A file already occupies the original location. Move it to Trash before restoring this version.");
    }
    const destinationMetadata = await getR2ObjectMetadata(context, bucketName, originalStoragePath);
    if (destinationMetadata) {
      const expectedEtag = String(trash.originalR2Etag || "");
      if (
        !trash.cleanupPending ||
        !expectedEtag ||
        destinationMetadata.etag !== expectedEtag
      ) {
        fail("already-exists", "The original Cloudflare R2 path is already occupied.");
      }
    } else {
      try {
        await copyR2Object(context, bucketName, trashStoragePath, originalStoragePath);
      } catch (error) {
        console.error("Unable to restore the file from Cloudflare R2 Trash.", error);
        fail("internal", "The file could not be restored.");
      }
    }

    const batch = db.batch();
    originalRecords.forEach((record, index) => batch.set(recordRefs[index], record.data));
    batch.delete(trashRef);
    try {
      await batch.commit();
      await deleteR2Object(context, bucketName, trashStoragePath);
    } catch (error) {
      const rollback = db.batch();
      originalRecords.forEach((record, index) => rollback.delete(recordRefs[index]));
      rollback.set(trashRef, trash);
      try {
        await rollback.commit();
        await deleteR2Object(context, bucketName, originalStoragePath, { ignoreNotFound: true });
      } catch (rollbackError) {
        console.error("Trash restore rollback failed; manual repair is required.", rollbackError);
      }
      console.error("Unable to finish Trash restore.", error);
      fail("internal", "The file could not be fully restored; its Trash entry was retained.");
    }
    return { success: true };
  });

  const permanentlyDeleteFromTrash = functions.https.onCall(async (data, context) => {
    const { appId, tenantId } = await requireScope(context, data);
    if (data.confirmationText !== "DELETE") {
      fail("failed-precondition", "Explicit DELETE confirmation is required.");
    }
    let trashId;
    try {
      trashId = cleanId(data.trashId, "trashId");
    } catch (error) {
      fail("invalid-argument", error.message);
    }
    const trashRef = db.collection("apps").doc(appId).collection("trash").doc(trashId);
    const snapshot = await trashRef.get();
    if (!snapshot.exists) return { success: true, alreadyDeleted: true };
    const trash = snapshot.data() || {};
    if (trash.appId !== appId || trash.tenantId !== tenantId) {
      fail("permission-denied", "Cross-tenant Trash operation rejected.");
    }

    await trashRef.set({
      purgeState: "PURGING",
      purgeStartedAt: fieldValue.serverTimestamp()
    }, { merge: true });

    const trashStoragePath = cleanStoragePath(trash.trashStoragePath);
    if (!trashStoragePath.startsWith(`trash/${appId}/${trashId}/`)) {
      fail("permission-denied", "The Trash Storage object is outside the app scope.");
    }
    try {
      let originalStoragePath = null;
      const bucketName = String(trash.fileType || "").toUpperCase() === "PDF" ? "documents" : "content";
      if (trash.cleanupPending === true && trash.originalStoragePath) {
        originalStoragePath = validateObjectPath(trash.originalStoragePath, appId, String(trash.fileType || "").toUpperCase());
        const refs = resourceRefs(appId, String(trash.fileType || "").toUpperCase(), trash.id || "");
        const [rootReferences, appReferences] = await Promise.all([
          refs[0].parent.where("storagePath", "==", originalStoragePath).limit(1).get(),
          refs[1].parent.where("storagePath", "==", originalStoragePath).limit(1).get()
        ]);
        if (!rootReferences.empty || !appReferences.empty) {
          fail("failed-precondition", "The original Cloudflare R2 object is still referenced and cannot be purged.");
        }
        await deleteR2Object(context, bucketName, originalStoragePath, { ignoreNotFound: true });
      }
      await deleteR2Object(context, bucketName, trashStoragePath, { ignoreNotFound: true });
      await trashRef.delete();
    } catch (error) {
      console.error("Unable to permanently remove Trash item.", error);
      fail("internal", "Permanent deletion failed; the item remains available for retry.");
    }
    return { success: true };
  });

  const validateStagedJsonPackage = functions.runWith({ memory: "1GB", timeoutSeconds: 300 })
    .https.onCall(async (data, context) => {
      const { appId, tenantId } = await requireScope(context, data);
      const storagePath = validateObjectPath(data.storagePath, appId, "JSON");
      const validated = await inspectJsonPackage(appId, tenantId, storagePath, context);
      return {
        success: true,
        questionCount: validated.questionCount,
        fileSizeBytes: Number(validated.storageMetadata.size || 0)
      };
    });

  const getActiveJsonPackage = functions.https.onCall(async (data, context) => {
    const { appId, tenantId } = await requireScope(context, data);
    let subjectId;
    let unitId;
    let topicId;
    try {
      subjectId = cleanId(data.subjectId, "subjectId");
      unitId = data.unitId ? cleanId(data.unitId, "unitId") : "";
      topicId = data.topicId ? cleanId(data.topicId, "topicId") : "";
    } catch (error) {
      fail("invalid-argument", error.message);
    }
    const contentLevel = String(data.contentLevel || "").toUpperCase();
    if (!["SUBJECT", "UNIT", "TOPIC"].includes(contentLevel)) {
      fail("invalid-argument", "Invalid JSON destination level.");
    }
    if (
      (contentLevel === "SUBJECT" && (unitId || topicId)) ||
      (contentLevel === "UNIT" && (!unitId || topicId)) ||
      (contentLevel === "TOPIC" && (!unitId || !topicId))
    ) {
      fail("invalid-argument", "The selected destination IDs do not match the destination level.");
    }
    const packageId = getPackageId(appId, subjectId, unitId, topicId, contentLevel);
    const rootRef = db.collection("json_upload_packages").doc(packageId);
    const appRef = db.collection("apps").doc(appId).collection("json_upload_packages").doc(packageId);
    const [rootSnapshot, appSnapshot] = await Promise.all([rootRef.get(), appRef.get()]);
    const snapshot = appSnapshot.exists ? appSnapshot : rootSnapshot;
    if (!snapshot.exists) return { package: null };
    const record = snapshot.data() || {};
    if (
      record.appId !== appId ||
      String(record.firebaseAuthTenantId || record.tenantId || "") !== tenantId ||
      record.status !== "ACTIVE"
    ) {
      fail("permission-denied", "The JSON package does not belong to the authenticated tenant.");
    }
    return {
      package: {
        id: packageId,
        appId,
        fileName: record.fileName || "",
        fileSizeBytes: Number(record.fileSizeBytes || 0),
        storagePath: record.storagePath || "",
        subjectId: record.subjectId || subjectId,
        subjectName: record.subjectName || subjectId,
        unitId: record.unitId || "",
        unitName: record.unitName || "",
        topicId: record.topicId || "",
        topicName: record.topicName || "",
        contentLevel
      }
    };
  });

  const publishJsonPackage = functions.runWith({ memory: "1GB", timeoutSeconds: 300 })
    .https.onCall(async (data, context) => {
    const { appId, tenantId } = await requireScope(context, data);
    let subjectId;
    let unitId;
    let topicId;
    let packageId;
    try {
      subjectId = cleanId(data.subjectId, "subjectId");
      unitId = data.unitId ? cleanId(data.unitId, "unitId") : "";
      topicId = data.topicId ? cleanId(data.topicId, "topicId") : "";
      packageId = cleanId(data.packageId, "packageId");
    } catch (error) {
      fail("invalid-argument", error.message);
    }
    const contentLevel = String(data.contentLevel || "").toUpperCase();
    if (!["SUBJECT", "UNIT", "TOPIC"].includes(contentLevel)) {
      fail("invalid-argument", "Invalid JSON destination level.");
    }
    if (
      (contentLevel === "SUBJECT" && (unitId || topicId)) ||
      (contentLevel === "UNIT" && (!unitId || topicId)) ||
      (contentLevel === "TOPIC" && (!unitId || !topicId))
    ) {
      fail("invalid-argument", "The selected destination IDs do not match the destination level.");
    }
    if (packageId !== getPackageId(appId, subjectId, unitId, topicId, contentLevel)) {
      fail("invalid-argument", "The JSON package ID does not match the selected destination.");
    }

    const storagePath = validateObjectPath(data.storagePath, appId, "JSON");
    const validated = await inspectJsonPackage(appId, tenantId, storagePath, context);
    const storageMetadata = validated.storageMetadata;

    const packageData = {
      id: packageId,
      packageId,
      appId,
      tenantId,
      firebaseAuthTenantId: tenantId,
      subjectId,
      subjectName: String(data.subjectName || subjectId),
      unitId,
      unitName: String(data.unitName || unitId),
      topicId,
      topicName: String(data.topicName || topicId),
      contentLevel,
      fileName: String(data.fileName || path.basename(storagePath)),
      fileSizeBytes: Number(storageMetadata.size || 0),
      storagePath,
      contentHash: validated.contentHash,
      uploadedBy: context.auth.uid,
      updatedAt: Date.now(),
      status: "ACTIVE"
    };

    const rootRef = db.collection("json_upload_packages").doc(packageId);
    const appRef = db.collection("apps").doc(appId).collection("json_upload_packages").doc(packageId);
    const [rootSnapshot, appSnapshot] = await Promise.all([rootRef.get(), appRef.get()]);
    const previousSnapshot = appSnapshot.exists ? appSnapshot : rootSnapshot;
    const previous = previousSnapshot.exists ? previousSnapshot.data() || {} : null;
    let previousTrash = null;
    if (previous && previous.storagePath && previous.storagePath !== storagePath) {
      const previousPath = validateObjectPath(previous.storagePath, appId, "JSON");
      const previousMetadata = await getR2ObjectMetadata(context, "content", previousPath);
      if (!previousMetadata) {
        fail("failed-precondition", "The current JSON package file is missing; replacement was not published.");
      }
      const copy = await copyToTrash(context, appId, "JSON", previous, previousPath);
      copy.record.tenantId = tenantId;
      copy.record.originalStoragePath = previousPath;
      copy.record.originalRecords = [
        { path: rootRef.path, data: rootSnapshot.exists ? rootSnapshot.data() : previous },
        { path: appRef.path, data: appSnapshot.exists ? appSnapshot.data() : previous }
      ];
      previousTrash = copy;
    }

    const batch = db.batch();
    batch.set(rootRef, packageData);
    batch.set(appRef, packageData);
    if (previousTrash) batch.set(previousTrash.trashRef, previousTrash.record);
    try {
      await batch.commit();
    } catch (error) {
      if (previousTrash) {
        try {
          await deleteR2Object(context, "content", previousTrash.trashStoragePath, { ignoreNotFound: true });
        } catch (cleanupError) {
          console.error("Failed to clean up an unpublished JSON Trash copy.", cleanupError);
        }
      }
      console.error("Unable to publish JSON package metadata.", error);
      fail("internal", "The JSON package was not published.");
    }

    let cleanupPending = false;
    if (previousTrash) {
      try {
        await deleteR2Object(context, "content", previousTrash.record.originalStoragePath);
      } catch (error) {
        cleanupPending = true;
        await previousTrash.trashRef.set({ cleanupPending: true }, { merge: true });
        console.error("Previous JSON Storage cleanup is pending.", error);
      }
    }
    return { success: true, packageId, cleanupPending };
  });

  const discardStagedJsonPackage = functions.https.onCall(async (data, context) => {
    const { appId, tenantId } = await requireScope(context, data);
    const storagePath = validateObjectPath(data.storagePath, appId, "JSON");
    const [rootPackages, appPackages] = await Promise.all([
      db.collection("json_upload_packages").where("storagePath", "==", storagePath).limit(1).get(),
      db.collection("apps").doc(appId).collection("json_upload_packages")
        .where("storagePath", "==", storagePath).limit(1).get()
    ]);
    if (!rootPackages.empty || !appPackages.empty) {
      return { success: true, alreadyPublished: true };
    }

    const metadata = await getR2ObjectMetadata(context, "content", storagePath);
    if (!metadata) return { success: true, alreadyRemoved: true };
    if (
      !metadata.customMetadata ||
      metadata.customMetadata.appId !== appId ||
      metadata.customMetadata.tenantId !== tenantId
    ) {
      fail("permission-denied", "The staged JSON file does not match the authenticated app and tenant.");
    }
    await deleteR2Object(context, "content", storagePath);
    return { success: true };
  });

  const publishMultiAppContent = functions.runWith({ memory: "1GB", timeoutSeconds: 300 })
    .https.onCall(async (data, context) => {
    if (!context || !context.auth) fail("unauthenticated", "Authentication required.");
    const callerTenantId = context.auth.token &&
      context.auth.token.firebase &&
      typeof context.auth.token.firebase.tenant === "string"
      ? context.auth.token.firebase.tenant.trim()
      : "";

    let validated;
    try {
      validated = validateMultiAppPublishRequest(
        context.auth.token || {},
        callerTenantId,
        data || {},
        context.auth.uid || ""
      );
    } catch (error) {
      if (error.code === "permission-denied") fail("permission-denied", error.message);
      fail("invalid-argument", error.message);
    }

    const { contentType, resourceId, payload, action } = validated;
    let targetAppIds = validated.targetAppIds;
    if (validated.allApps) {
      const registrySnapshot = await db.collection("tenant_auth_configs").get();
      const uniqueIds = Array.from(new Set(
        registrySnapshot.docs
          .map((doc) => {
            const data = doc.data() || {};
            return data.internalAppTenantId === doc.id ? doc.id : "";
          })
          .filter(Boolean)
      ));
      if (uniqueIds.length !== 264) {
        fail(
          "failed-precondition",
          `Authoritative tenant registry contains ${uniqueIds.length} apps; exactly 264 are required.`
        );
      }
      targetAppIds = uniqueIds;
    }
    if (!Array.isArray(targetAppIds) || targetAppIds.length === 0 || targetAppIds.length > 264) {
      fail("invalid-argument", "Target app IDs must contain between 1 and 264 registered apps.");
    }
    const projectId = String(
      (app.options && app.options.projectId) ||
      process.env.GCLOUD_PROJECT ||
      process.env.GOOGLE_CLOUD_PROJECT ||
      ""
    ).trim();
    const configRefs = targetAppIds.map((id) => db.collection("tenant_auth_configs").doc(id));
    const configSnapshots = await Promise.all(configRefs.map((ref) => ref.get()));
    const authorizedAppIds = [];
    const failedApps = [];
    const skippedApps = [];
    configSnapshots.forEach((snap, idx) => {
      const targetId = targetAppIds[idx];
      if (!snap.exists) {
        failedApps.push({ appId: targetId, reason: "missing tenant_auth_configs registration" });
        return;
      }
      const cfg = snap.data() || {};
      if (cfg.internalAppTenantId !== targetId) {
        failedApps.push({ appId: targetId, reason: "internal tenant ID mismatch" });
        return;
      }
      const mappedProjectId = String(cfg.firebaseProjectId || "").trim();
      if (!isAuthorizedProjectForCentralPlane(projectId, mappedProjectId)) {
        skippedApps.push({
          appId: targetId,
          reason: `app Firebase project '${mappedProjectId || "unset"}' is not authorized for runtime project '${projectId || "unset"}'`
        });
        return;
      }
      authorizedAppIds.push(targetId);
    });

    const collectionMap = {
      POSTER: { appSub: "posters", rootCol: "posters", globalCol: "posters", contentPrefix: "poster_" },
      WALLPAPER: { appSub: "wallpapers", rootCol: "wallpapers", globalCol: "wallpapers", contentPrefix: "wallpaper_" },
      CARD_IMAGE: { appSub: "card_images", rootCol: "card_images", globalCol: "card_images", contentPrefix: "card_img_" },
      CAROUSEL_ITEM: { appSub: "cultural_carousel", rootCol: null, globalCol: null, contentPrefix: null },
      SYLLABUS_SUBJECT: { appSub: "syllabus", rootCol: "syllabus_subjects", globalCol: "syllabus", contentPrefix: "subj_" },
      MONTHLY_CURRENT_AFFAIRS: { appSub: "monthly_current_affairs", rootCol: "monthly_current_affairs", globalCol: "monthly_current_affairs", contentPrefix: "ca_" },
      CURRENT_AFFAIRS_MCQ: { appSub: "current_affairs_questions", rootCol: "current_affairs_questions", globalCol: "current_affairs_questions", contentPrefix: "ca_mcq_" },
      CURRENT_AFFAIRS_URL: { appSub: "current_affairs_urls", rootCol: "universal_ca_web_urls", globalCol: "universal_ca_web_urls", contentPrefix: "ca_url_" },
      MONTHLY_CURRENT_AFFAIRS_PDF: { appSub: "monthly_current_affairs", rootCol: "current_affairs_pdfs", globalCol: "current_affairs_pdfs", contentPrefix: "ca_pdf_" },
      CURRENT_AFFAIRS_MAGAZINE: { appSub: "monthly_current_affairs", rootCol: "current_affairs_magazines", globalCol: "current_affairs_magazines", contentPrefix: "ca_mag_" }
    };
    const mapping = collectionMap[contentType];
    const now = Date.now();
    const operations = [];

    if (mapping.rootCol && contentType !== "MONTHLY_CURRENT_AFFAIRS") {
      const globalRecord = { ...payload, id: resourceId, updatedAt: now };
      operations.push({
        type: action === "DELETE" ? "delete" : "set",
        ref: db.collection(mapping.rootCol).doc(resourceId),
        data: globalRecord
      });
      if (mapping.globalCol) {
        operations.push({
          type: action === "DELETE" ? "delete" : "set",
          ref: db.collection("content").doc("global").collection(mapping.globalCol).doc(resourceId),
          data: globalRecord
        });
      }
      if (mapping.contentPrefix) {
        operations.push({
          type: action === "DELETE" ? "delete" : "set",
          ref: db.collection("content").doc(`${mapping.contentPrefix}${resourceId}`),
          data: globalRecord
        });
      }
    }

    const snapshotByAppId = new Map(
      targetAppIds.map((appId, idx) => [appId, configSnapshots[idx]])
    );
    authorizedAppIds.forEach((appId) => {
      const cfg = snapshotByAppId.get(appId)?.data() || {};
      const appTenantId = String(cfg.firebaseAuthTenantId || cfg.tenantId || "").trim();
      const docId = contentType === "MONTHLY_CURRENT_AFFAIRS" ? `${resourceId}_${appId}` : resourceId;
      const appRecord = {
        ...payload,
        id: resourceId,
        appId,
        tenantId: appTenantId,
        firebaseAuthTenantId: appTenantId,
        firebaseProjectId: String(cfg.firebaseProjectId || projectId).trim(),
        updatedAt: now
      };
      operations.push({
        type: action === "DELETE" ? "delete" : "set",
        ref: db.collection("apps").doc(appId).collection(mapping.appSub).doc(resourceId),
        data: appRecord
      });
      if (contentType === "MONTHLY_CURRENT_AFFAIRS") {
        operations.push({
          type: action === "DELETE" ? "delete" : "set",
          ref: db.collection("monthly_current_affairs").doc(docId),
          data: appRecord
        });
        operations.push({
          type: action === "DELETE" ? "delete" : "set",
          ref: db.collection("content").doc("global").collection("monthly_current_affairs").doc(docId),
          data: appRecord
        });
        operations.push({
          type: action === "DELETE" ? "delete" : "set",
          ref: db.collection("current_affairs_app_assignments").doc(docId),
          data: {
            month_id: resourceId,
            app_id: appId,
            mapped_app_ids: authorizedAppIds,
            status: "PUBLISHED",
            updated_at: now
          }
        });
      }
    });

    const isMonthlyCaType =
      contentType === "MONTHLY_CURRENT_AFFAIRS" ||
      contentType === "MONTHLY_CURRENT_AFFAIRS_PDF" ||
      contentType === "CURRENT_AFFAIRS_MAGAZINE";
    const isCaCentralType =
      isMonthlyCaType ||
      contentType === "CURRENT_AFFAIRS_MCQ" ||
      contentType === "CURRENT_AFFAIRS_URL";

    if (action === "DELETE" && isMonthlyCaType) {
      operations.push({ type: "delete", ref: db.collection("current_affairs_months").doc(resourceId) });
      operations.push({ type: "delete", ref: db.collection("current_affairs_app_assignments").doc(resourceId) });
    }
    if (isCaCentralType) {
      if (action === "DELETE") {
        // Server-synced tombstone so deleted centralized CA items never reappear on clients.
        operations.push({
          type: "set",
          ref: db.collection("content_tombstones").doc(`${contentType}__${resourceId}`),
          data: {
            contentType,
            resourceId,
            deletedAt: now,
            deletedByUid: context.auth.uid,
            targetAppCount: authorizedAppIds.length
          }
        });
      }
      operations.push({
        type: "set",
        ref: db.collection("content_sync_meta").doc("live_version"),
        data: { version: now, lastContentType: contentType, lastAction: action, lastResourceId: resourceId }
      });
    }

    const CHUNK_SIZE = 400;
    const failedChunks = [];
    for (let i = 0; i < operations.length; i += CHUNK_SIZE) {
      const chunk = operations.slice(i, i + CHUNK_SIZE);
      const batch = db.batch();
      chunk.forEach((op) => {
        if (op.type === "delete") batch.delete(op.ref);
        else batch.set(op.ref, op.data, { merge: true });
      });
      try {
        await batch.commit();
      } catch (error) {
        failedChunks.push({
          chunkStart: i,
          reason: error && error.message ? error.message : "batch commit failed"
        });
      }
    }

    return {
      success: failedChunks.length === 0,
      contentType,
      resourceId,
      action,
      publishedAppIds: authorizedAppIds,
      successfulAppIds: failedChunks.length === 0 ? authorizedAppIds : [],
      failedApps,
      skippedApps,
      failedChunks
    };
  });

  const INDIC_SCRIPT_RANGES = {
    te: [[0x0C00, 0x0C7F]],
    ta: [[0x0B80, 0x0BFF]],
    kn: [[0x0C80, 0x0CFF]],
    ml: [[0x0D00, 0x0D7F]],
    hi: [[0x0900, 0x097F]],
    mr: [[0x0900, 0x097F]],
    bn: [[0x0980, 0x09FF]],
    as: [[0x0980, 0x09FF]],
    gu: [[0x0A80, 0x0AFF]],
    or: [[0x0B00, 0x0B7F]],
    pa: [[0x0A00, 0x0A7F]],
    mni: [[0xABC0, 0xABFF], [0x0980, 0x09FF]]
  };

  function textHasScriptRange(text, ranges) {
    if (!text || !Array.isArray(ranges)) return false;
    for (let i = 0; i < text.length; i++) {
      const code = text.charCodeAt(i);
      if (ranges.some(([start, end]) => code >= start && code <= end)) return true;
    }
    return false;
  }

  function hasForeignIndicScript(text, targetLang) {
    const allowedRanges = INDIC_SCRIPT_RANGES[targetLang] || [];
    const allowedKey = (start, end) => allowedRanges.some(([a, b]) => a === start && b === end);
    const seenChecks = [
      [0x0900, 0x097F],
      [0x0980, 0x09FF],
      [0x0A00, 0x0A7F],
      [0x0A80, 0x0AFF],
      [0x0B00, 0x0B7F],
      [0x0B80, 0x0BFF],
      [0x0C00, 0x0C7F],
      [0x0C80, 0x0CFF],
      [0x0D00, 0x0D7F],
      [0xABC0, 0xABFF]
    ];
    for (let i = 0; i < text.length; i++) {
      const code = text.charCodeAt(i);
      for (const [start, end] of seenChecks) {
        if (code >= start && code <= end && !allowedKey(start, end)) {
          return true;
        }
      }
    }
    return false;
  }

  const translateEducationalContent = functions.https.onCall(async (data, context) => {
    if (!context.auth || !context.auth.uid) {
      fail("unauthenticated", "Authentication is required to translate educational content.");
    }
    const text = typeof data?.text === "string" ? data.text.trim() : "";
    if (!text) {
      fail("invalid-argument", "text is required.");
    }
    if (text.length > 5000) {
      fail("invalid-argument", "text exceeds maximum length of 5000 characters.");
    }
    const rawTarget = String(data?.targetLanguageCode || "").trim().toLowerCase();
    const normTarget = rawTarget === "mni-mtei" ? "mni" : rawTarget.split(/[-_]/)[0];
    if (!normTarget || normTarget === "en") {
      return {
        translatedText: text,
        sourceLanguageCode: "en",
        targetLanguageCode: "en",
        provider: "passthrough",
        usedFallback: false
      };
    }
    if (normTarget === "ur") {
      fail("invalid-argument", "Target language 'ur' is disabled under the Two-Language Policy.");
    }
    if (!INDIC_SCRIPT_RANGES[normTarget]) {
      fail("invalid-argument", `Unsupported target language '${rawTarget}'.`);
    }
    const apiTarget = normTarget === "mni" ? "mni-Mtei" : normTarget;
    const cloudApiKey = String(process.env.GOOGLE_TRANSLATE_API_KEY || "").trim();

    let translatedText = "";
    let provider = "backend-neural";
    try {
      if (cloudApiKey) {
        const res = await fetch(
          `https://translation.googleapis.com/language/translate/v2?key=${encodeURIComponent(cloudApiKey)}`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json; charset=utf-8" },
            body: JSON.stringify({
              q: text,
              source: "en",
              target: apiTarget,
              format: "text"
            })
          }
        );
        if (!res.ok) throw new Error(`Cloud Translate HTTP ${res.status}`);
        const json = await res.json();
        translatedText = String(json?.data?.translations?.[0]?.translatedText || "").trim();
        provider = "google-cloud-translate-v2";
      } else {
        const formBody = `q=${encodeURIComponent(text)}`;
        const endpoint = `https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=${encodeURIComponent(apiTarget)}&dt=t`;
        const res = await fetch(endpoint, {
          method: "POST",
          headers: {
            "Content-Type": "application/x-www-form-urlencoded; charset=UTF-8",
            "User-Agent": "LearningAcademy-BackendTranslator/1.0"
          },
          body: formBody
        });
        if (!res.ok) throw new Error(`Translation HTTP ${res.status}`);
        const root = await res.json();
        const sentences = Array.isArray(root) && Array.isArray(root[0]) ? root[0] : [];
        translatedText = sentences
          .map((seg) => (Array.isArray(seg) && seg[0] != null ? String(seg[0]) : ""))
          .join("")
          .trim();
      }
    } catch (error) {
      return {
        translatedText: text,
        sourceLanguageCode: "en",
        targetLanguageCode: normTarget,
        provider: "english-fallback",
        usedFallback: true,
        errorMessage: error && error.message ? error.message : "Translation provider unavailable."
      };
    }

    if (!translatedText || hasForeignIndicScript(translatedText, normTarget)) {
      return {
        translatedText: text,
        sourceLanguageCode: "en",
        targetLanguageCode: normTarget,
        provider: "english-fallback",
        usedFallback: true,
        errorMessage: !translatedText
          ? "Empty translation response."
          : `Foreign script detected for target language '${normTarget}'.`
      };
    }

    return {
      translatedText,
      sourceLanguageCode: "en",
      targetLanguageCode: normTarget,
      provider,
      usedFallback: false
    };
  });

  return {
    listAdminTrash: listTrash,
    moveFileToTrash,
    restoreFromTrash,
    permanentlyDeleteFromTrash,
    validateStagedJsonPackage,
    getActiveJsonPackage,
    publishJsonPackage,
    discardStagedJsonPackage,
    publishMultiAppContent,
    translateEducationalContent
  };
}

const ALLOWED_MULTI_APP_CONTENT_TYPES = new Set([
  "POSTER",
  "WALLPAPER",
  "CARD_IMAGE",
  "CAROUSEL_ITEM",
  "SYLLABUS_SUBJECT",
  "MONTHLY_CURRENT_AFFAIRS",
  "CURRENT_AFFAIRS_MCQ",
  "CURRENT_AFFAIRS_URL",
  "MONTHLY_CURRENT_AFFAIRS_PDF",
  "CURRENT_AFFAIRS_MAGAZINE"
]);

function validateMultiAppPublishRequest(callerToken, callerTenantId, data, callerUid) {
  const authorizedUid = String(process.env.ADMIN_UID || "").trim();
  if (authorizedUid && callerUid !== authorizedUid) {
    const err = new Error("This Firebase UID is not authorized for Super Admin access.");
    err.code = "permission-denied";
    throw err;
  }
  if (!isAuthorizedSuperAdminToken(callerToken, {
    expectedUid: authorizedUid,
    expectedTenantId: process.env.ADMIN_TENANT_ID || "APPSC-Group-2-ll5o9"
  })) {
    const err = new Error("Verified Super Admin authorization is required for multi-app publishing.");
    err.code = "permission-denied";
    throw err;
  }
  if (typeof callerTenantId !== "string" || !callerTenantId.trim()) {
    const err = new Error("A tenant-scoped Super Admin session is required.");
    err.code = "permission-denied";
    throw err;
  }
  const contentType = String((data && data.contentType) || "").trim().toUpperCase();
  if (!ALLOWED_MULTI_APP_CONTENT_TYPES.has(contentType)) {
    throw new Error(`Unsupported multi-app contentType '${contentType}'.`);
  }
  const resourceId = cleanId(data && data.resourceId, "resourceId");
  const action = String((data && data.action) || "UPSERT").trim().toUpperCase();
  if (action !== "UPSERT" && action !== "DELETE") {
    throw new Error("action must be UPSERT or DELETE.");
  }
  const rawTargets = Array.isArray(data && data.targetAppIds) ? data.targetAppIds : [];
  const targetAppIds = Array.from(
    new Set(rawTargets.map((item) => cleanId(item, "targetAppId")))
  ).filter((id) => id.toUpperCase() !== "ALL");
  const allApps = data && data.allApps === true;
  if (!allApps && (targetAppIds.length === 0 || targetAppIds.length > 264)) {
    throw new Error("Between 1 and 264 concrete targetAppIds are required.");
  }
  if (allApps && targetAppIds.length > 0) {
    throw new Error("allApps cannot be combined with targetAppIds.");
  }
  const payload = data && typeof data.payload === "object" && !Array.isArray(data.payload) && data.payload !== null
    ? data.payload
    : action === "DELETE" ? {} : null;
  if (!payload) {
    throw new Error("payload object is required for UPSERT.");
  }
  return { contentType, resourceId, targetAppIds, allApps, payload, action };
}

module.exports = {
  MAX_JSON_PACKAGE_BYTES,
  MAX_TRASH_PAGE_SIZE,
  cleanId,
  cleanStoragePath,
  countAndValidateJsonQuestions,
  getPackageId,
  validateMultiAppPublishRequest,
  createContentLifecycleFunctions
};
