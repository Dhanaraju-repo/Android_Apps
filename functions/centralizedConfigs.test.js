"use strict";

const assert = require("node:assert/strict");
const test = require("node:test");
const { normalizeAuditLogLimit } = require("./centralizedConfigs");

test("normalizes valid audit log limits", () => {
  assert.equal(normalizeAuditLogLimit(1), 1);
  assert.equal(normalizeAuditLogLimit(40), 40);
  assert.equal(normalizeAuditLogLimit("25"), 25);
  assert.equal(normalizeAuditLogLimit(101), 100);
});

test("defaults invalid audit log limits to 40", () => {
  for (const value of [
    undefined,
    null,
    "",
    " ",
    "invalid",
    -1,
    0,
    1.5,
    true,
    {},
    NaN,
    Infinity
  ]) {
    assert.equal(normalizeAuditLogLimit(value), 40);
  }
});
