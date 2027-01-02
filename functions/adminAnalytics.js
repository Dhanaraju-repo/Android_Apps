"use strict";

const { isAuthorizedSuperAdminToken } = require("./superAdminAuth");

const CACHE_TTL_MS = 60_000;
const MAX_PAGE_SIZE = 100;
const DEFAULT_PAGE_SIZE = 25;

function createAdminAnalyticsFunctions({ db, onCall, HttpsError }) {
  let summaryCache = null;
  let summaryCachedAt = 0;

  function fail(code, message) {
    throw new HttpsError(code, message);
  }

  function requireSuperAdmin(request) {
    if (!request || !request.auth || !request.auth.uid) {
      fail("unauthenticated", "Authentication required.");
    }
    if (!isAuthorizedSuperAdminToken(request.auth.token)) {
      fail("permission-denied", "A verified Super Admin session is required.");
    }
    return request.auth.token;
  }

  async function safeCount(query) {
    if (typeof query.count === "function") {
      const snap = await query.count().get();
      const data = snap && typeof snap.data === "function" ? snap.data() : {};
      const value = Number(data.count);
      return Number.isFinite(value) ? value : 0;
    }
    const snap = await query.get();
    return snap && Array.isArray(snap.docs) ? snap.docs.length : 0;
  }

  function sanitizeUserRecord(doc) {
    const data = doc.data() || {};
    return {
      id: doc.id,
      uid: typeof data.uid === "string" ? data.uid : typeof data.userId === "string" ? data.userId : doc.id,
      appId: typeof data.appId === "string" ? data.appId : "",
      displayName: typeof data.displayName === "string" ? data.displayName : typeof data.name === "string" ? data.name : "",
      email: typeof data.email === "string" ? data.email : "",
      emailVerified: data.emailVerified === true,
      isProSubscribed: data.isProSubscribed === true,
      subscriptionStatus: typeof data.subscriptionStatus === "string"
        ? data.subscriptionStatus
        : typeof data.status === "string"
          ? data.status
          : "",
      expiresAt: Number(data.expiresAt) || Number(data.expiryTimestamp) || 0,
      lastActiveAt: Number(data.lastActiveAt) || Number(data.updatedAt) || 0,
      createdAt: Number(data.createdAt) || 0,
    };
  }

  const getPlatformAnalyticsSummary = onCall(async (request) => {
    requireSuperAdmin(request);
    const data = request.data || {};
    const requestedAppId = typeof data.appId === "string" ? data.appId.trim() : "";
    const forceRefresh = data.forceRefresh === true;
    const now = Date.now();

    if (!requestedAppId && !forceRefresh && summaryCache && now - summaryCachedAt < CACHE_TTL_MS) {
      return { ...summaryCache, cached: true };
    }

    try {
      const usersRef = requestedAppId
        ? db.collection("apps").doc(requestedAppId).collection("users")
        : db.collection("users");
      const entitlementsRef = requestedAppId
        ? db.collection("entitlements").where("appId", "==", requestedAppId)
        : db.collection("entitlements");

      const totalRegisteredUsers = await safeCount(usersRef);
      const activeSubscriptions = await safeCount(entitlementsRef.where("status", "==", "ACTIVE"));
      const expiredSubscriptions = await safeCount(entitlementsRef.where("status", "==", "EXPIRED"));
      const verifiedUsers = await safeCount(usersRef.where("emailVerified", "==", true));
      const activeCutoffMs = now - 30 * 24 * 60 * 60 * 1000;
      const activeUsers30d = await safeCount(usersRef.where("lastActiveAt", ">=", activeCutoffMs));

      const result = {
        available: true,
        cached: false,
        appId: requestedAppId || "ALL",
        generatedAt: now,
        totalRegisteredUsers,
        activeUsers30d,
        verifiedUsers,
        activeSubscriptions,
        expiredSubscriptions,
      };

      if (!requestedAppId) {
        summaryCache = result;
        summaryCachedAt = now;
      }
      return result;
    } catch (error) {
      return {
        available: false,
        cached: false,
        appId: requestedAppId || "ALL",
        generatedAt: now,
        error: "Analytics aggregation unavailable.",
      };
    }
  });

  const listAdminUsersDirectory = onCall(async (request) => {
    requireSuperAdmin(request);
    const data = request.data || {};
    const requestedAppId = typeof data.appId === "string" ? data.appId.trim() : "";
    const rawLimit = Number(data.pageSize);
    const pageSize = Number.isInteger(rawLimit)
      ? Math.max(1, Math.min(MAX_PAGE_SIZE, rawLimit))
      : DEFAULT_PAGE_SIZE;
    const cursorId = typeof data.cursorId === "string" ? data.cursorId.trim() : "";
    const subscriptionFilter = typeof data.subscriptionFilter === "string"
      ? data.subscriptionFilter.trim().toUpperCase()
      : "ALL";

    try {
      let query = requestedAppId
        ? db.collection("apps").doc(requestedAppId).collection("users")
        : db.collection("users");
      if (subscriptionFilter === "PRO" || subscriptionFilter === "ACTIVE") {
        query = query.where("isProSubscribed", "==", true);
      } else if (subscriptionFilter === "FREE") {
        query = query.where("isProSubscribed", "==", false);
      }
      if (cursorId) {
        const cursorSnap = await (
          requestedAppId
            ? db.collection("apps").doc(requestedAppId).collection("users").doc(cursorId)
            : db.collection("users").doc(cursorId)
        ).get();
        if (cursorSnap.exists) {
          query = query.startAfter(cursorSnap);
        }
      }
      const snap = await query.limit(pageSize + 1).get();
      const docs = snap.docs || [];
      const hasMore = docs.length > pageSize;
      const pageDocs = hasMore ? docs.slice(0, pageSize) : docs;
      return {
        available: true,
        appId: requestedAppId || "ALL",
        pageSize,
        hasMore,
        nextCursorId: hasMore && pageDocs.length > 0 ? pageDocs[pageDocs.length - 1].id : null,
        users: pageDocs.map(sanitizeUserRecord),
      };
    } catch (error) {
      return {
        available: false,
        appId: requestedAppId || "ALL",
        pageSize,
        hasMore: false,
        nextCursorId: null,
        users: [],
        error: "User directory unavailable.",
      };
    }
  });

  return {
    getPlatformAnalyticsSummary,
    listAdminUsersDirectory,
  };
}

module.exports = {
  createAdminAnalyticsFunctions,
};
