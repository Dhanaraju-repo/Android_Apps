"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  cleanId,
  cleanStoragePath,
  countAndValidateJsonQuestions,
  getPackageId,
  validateMultiAppPublishRequest
} = require("../contentLifecycle");

test("content identifiers reject path traversal and nested paths", () => {
  assert.throws(() => cleanId("../questions", "resourceId"));
  assert.throws(() => cleanId("apps/app/questions", "resourceId"));
  assert.equal(cleanId("question-123", "resourceId"), "question-123");
});

test("storage paths reject traversal and preserve valid app-scoped paths", () => {
  assert.throws(() => cleanStoragePath("json_packages/app/../other/file.json"));
  assert.throws(() => cleanStoragePath("json_packages\\app\\file.json"));
  assert.equal(cleanStoragePath("json_packages/app/subject/file.json"), "json_packages/app/subject/file.json");
});

test("JSON package validation accepts flat and nested MCQs and rejects malformed packages", () => {
  const packageData = {
    topics: [{
      questions: [{
        question: "Which river flows through Egypt?",
        options: { A: "Nile", B: "Amazon" },
        answer: "A"
      }]
    }]
  };
  assert.equal(countAndValidateJsonQuestions(packageData), 1);
  assert.throws(() => countAndValidateJsonQuestions({ questions: [{ question: "No answer or options" }] }));
  assert.throws(() => countAndValidateJsonQuestions({ subjects: [] }));
});

test("destination package IDs are stable and isolated by destination", () => {
  const first = getPackageId("app-a", "history", "unit-1", "topic-1", "TOPIC");
  assert.equal(first, getPackageId("app-a", "history", "unit-1", "topic-1", "TOPIC"));
  assert.notEqual(first, getPackageId("app-a", "history", "unit-1", "topic-2", "TOPIC"));
  assert.notEqual(first, getPackageId("app-b", "history", "unit-1", "topic-1", "TOPIC"));
});

test("multi-app publishing requires Super Admin claim, tenant ID, valid contentType, and concrete target apps", () => {
  assert.throws(
    () => validateMultiAppPublishRequest(
      { admin: true, superAdmin: false },
      "tn-andhra-pradesh-appsc-group-2-en",
      { contentType: "POSTER", resourceId: "poster_1", targetAppIds: ["app-a"], payload: { title: "Sale" } }
    ),
    /superAdmin=true/i
  );

  assert.throws(
    () => validateMultiAppPublishRequest(
      { admin: false, superAdmin: true },
      "tn-andhra-pradesh-appsc-group-2-en",
      { contentType: "POSTER", resourceId: "poster_1", targetAppIds: ["app-a"], payload: { title: "Sale" } }
    ),
    /administrator is required/i
  );

  assert.throws(
    () => validateMultiAppPublishRequest(
      { admin: true, superAdmin: true },
      "",
      { contentType: "POSTER", resourceId: "poster_1", targetAppIds: ["app-a"], payload: { title: "Sale" } }
    ),
    /tenant-scoped Super Admin/i
  );

  assert.throws(
    () => validateMultiAppPublishRequest(
      { admin: true, superAdmin: true },
      "tn-andhra-pradesh-appsc-group-2-en",
      { contentType: "POSTER", resourceId: "poster_1", targetAppIds: ["ALL"], payload: { title: "Sale" } }
    ),
    /targetAppIds/i
  );

  const parsed = validateMultiAppPublishRequest(
    { admin: true, superAdmin: true },
    "tn-andhra-pradesh-appsc-group-2-en",
    {
      contentType: "monthly_current_affairs",
      resourceId: "Oct_2026",
      targetAppIds: ["andhra-pradesh-appsc-group-2-en", "andhra-pradesh-ap-dsc-en", "andhra-pradesh-appsc-group-2-en"],
      payload: { month: "October", year: 2026 }
    }
  );
  assert.equal(parsed.contentType, "MONTHLY_CURRENT_AFFAIRS");
  assert.equal(parsed.action, "UPSERT");
  assert.deepEqual(parsed.targetAppIds, ["andhra-pradesh-appsc-group-2-en", "andhra-pradesh-ap-dsc-en"]);
});
