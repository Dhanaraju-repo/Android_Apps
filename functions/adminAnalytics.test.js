"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const { createAdminAnalyticsFunctions } = require("./adminAnalytics");

class FakeHttpsError extends Error {
  constructor(code, message) {
    super(message);
    this.code = code;
  }
}

function makeFakeDb({ users = [], entitlements = [], throwOnQuery = false } = {}) {
  function applyFilters(items, filters) {
    return items.filter((item) =>
      filters.every(([field, op, value]) => {
        const actual = item[field];
        if (op === "==") return actual === value;
        if (op === ">=") return Number(actual) >= Number(value);
        return true;
      })
    );
  }
  function makeQuery(items, filters = [], maxItems = null) {
    return {
      where(field, op, value) {
        return makeQuery(items, [...filters, [field, op, value]], maxItems);
      },
      limit(n) {
        return makeQuery(items, filters, n);
      },
      startAfter() {
        return makeQuery(items, filters, maxItems);
      },
      count() {
        return {
          async get() {
            if (throwOnQuery) throw new Error("Firestore unavailable");
            return { data: () => ({ count: applyFilters(items, filters).length }) };
          },
        };
      },
      async get() {
        if (throwOnQuery) throw new Error("Firestore unavailable");
        const matched = applyFilters(items, filters);
        const sliced = maxItems !== null ? matched.slice(0, maxItems) : matched;
        return {
          docs: sliced.map((row) => ({
            id: row.id,
            exists: true,
            data: () => row,
          })),
        };
      },
    };
  }
  return {
    collection(name) {
      if (name === "users") {
        const q = makeQuery(users);
        q.doc = (id) => ({
          async get() {
            const found = users.find((u) => u.id === id);
            return { exists: Boolean(found), id, data: () => found };
          },
        });
        return q;
      }
      if (name === "entitlements") return makeQuery(entitlements);
      if (name === "apps") {
        return {
          doc(appId) {
            return {
              collection(sub) {
                if (sub === "users") return makeQuery(users.filter((u) => u.appId === appId));
                return makeQuery([]);
              },
            };
          },
        };
      }
      return makeQuery([]);
    },
  };
}

const superAdminAuth = {
  uid: "admin-uid",
  token: {
    sub: "admin-uid",
    email: "sobhadhanaraju2@gmail.com",
    email_verified: true,
    admin: true,
    superAdmin: true,
  },
};

test("getPlatformAnalyticsSummary rejects non-super-admin callers", async () => {
  const { getPlatformAnalyticsSummary } = createAdminAnalyticsFunctions({
    db: makeFakeDb(),
    onCall: (fn) => fn,
    HttpsError: FakeHttpsError,
  });
  await assert.rejects(
    () => getPlatformAnalyticsSummary({ auth: null, data: {} }),
    (err) => err.code === "unauthenticated"
  );
  await assert.rejects(
    () => getPlatformAnalyticsSummary({ auth: { uid: "u1", token: { email: "user@example.com" } }, data: {} }),
    (err) => err.code === "permission-denied"
  );
});

test("getPlatformAnalyticsSummary returns real server-side counts and caches global summary", async () => {
  const now = Date.now();
  const db = makeFakeDb({
    users: [
      { id: "u1", appId: "app-a", emailVerified: true, lastActiveAt: now - 1000, isProSubscribed: true },
      { id: "u2", appId: "app-b", emailVerified: false, lastActiveAt: now - 90 * 86400 * 1000, isProSubscribed: false },
    ],
    entitlements: [
      { id: "e1", appId: "app-a", status: "ACTIVE" },
      { id: "e2", appId: "app-b", status: "EXPIRED" },
    ],
  });
  const { getPlatformAnalyticsSummary } = createAdminAnalyticsFunctions({
    db,
    onCall: (fn) => fn,
    HttpsError: FakeHttpsError,
  });
  const first = await getPlatformAnalyticsSummary({ auth: superAdminAuth, data: {} });
  assert.equal(first.available, true);
  assert.equal(first.cached, false);
  assert.equal(first.totalRegisteredUsers, 2);
  assert.equal(first.verifiedUsers, 1);
  assert.equal(first.activeUsers30d, 1);
  assert.equal(first.activeSubscriptions, 1);
  assert.equal(first.expiredSubscriptions, 1);

  const second = await getPlatformAnalyticsSummary({ auth: superAdminAuth, data: {} });
  assert.equal(second.cached, true);
});

test("getPlatformAnalyticsSummary reports unavailable cleanly on query failure", async () => {
  const { getPlatformAnalyticsSummary } = createAdminAnalyticsFunctions({
    db: makeFakeDb({ throwOnQuery: true }),
    onCall: (fn) => fn,
    HttpsError: FakeHttpsError,
  });
  const res = await getPlatformAnalyticsSummary({ auth: superAdminAuth, data: {} });
  assert.equal(res.available, false);
  assert.equal(typeof res.error, "string");
});

test("listAdminUsersDirectory paginates and strips sensitive fields", async () => {
  const db = makeFakeDb({
    users: [
      { id: "u1", uid: "u1", appId: "app-a", email: "a@test.com", passwordHash: "secret", isProSubscribed: true },
      { id: "u2", uid: "u2", appId: "app-a", email: "b@test.com", passwordHash: "secret", isProSubscribed: false },
    ],
  });
  const { listAdminUsersDirectory } = createAdminAnalyticsFunctions({
    db,
    onCall: (fn) => fn,
    HttpsError: FakeHttpsError,
  });
  const page = await listAdminUsersDirectory({ auth: superAdminAuth, data: { pageSize: 1 } });
  assert.equal(page.available, true);
  assert.equal(page.users.length, 1);
  assert.equal(page.hasMore, true);
  assert.equal(page.nextCursorId, "u1");
  assert.equal(page.users[0].passwordHash, undefined);
});
