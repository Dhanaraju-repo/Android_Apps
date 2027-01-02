#!/usr/bin/env node
import { readFile, writeFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";

const ROOT = resolve(import.meta.dirname, "..");
const API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications";
const SCOPE = "https://www.googleapis.com/auth/androidpublisher";
const CLOUD_SCOPE = "https://www.googleapis.com/auth/cloud-platform";
const SECRET_PROJECT = "android-apps-001";
const SECRET_NAME = "GOOGLE_PLAY_SERVICE_ACCOUNT_JSON";
const PACKAGE = /^[a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z][a-zA-Z0-9_]*)+$/;

const json = (value) => JSON.stringify(value, null, 2);
const part = (value) => encodeURIComponent(value);

function object(value, label) {
  if (!value || typeof value !== "object" || Array.isArray(value)) throw new Error(`${label} must be an object.`);
}

export function validateCatalog(catalog) {
  if (!Array.isArray(catalog) || catalog.length !== 264) throw new Error("The catalog must contain exactly 264 apps.");
  const ids = new Set();
  const packages = new Set();
  for (const app of catalog) {
    if (!app || typeof app.id !== "string" || !app.id.trim() || !PACKAGE.test(app.package || "")) {
      throw new Error("The catalog contains an invalid app ID or package name.");
    }
    if (ids.has(app.id) || packages.has(app.package)) throw new Error("The catalog contains duplicate app IDs or package names.");
    ids.add(app.id);
    packages.add(app.package);
  }
  return catalog.map(({ id, name, package: packageName }) => ({ id, name, packageName }));
}

function apiPath(app, suffix) {
  return `${API}/${part(app.packageName)}${suffix}`;
}

export async function pages(api, url, field) {
  const result = [];
  const seen = new Set();
  let token;
  do {
    const params = { pageSize: 1000 };
    if (token) params.pageToken = token;
    const response = await api({ method: "GET", url, params });
    object(response, "API response");
    if (response[field] !== undefined && !Array.isArray(response[field])) throw new Error(`Invalid ${field} response.`);
    result.push(...(response[field] || []));
    token = response.nextPageToken;
    if (token && (typeof token !== "string" || seen.has(token))) throw new Error("Invalid or repeated page token.");
    if (token) seen.add(token);
  } while (token);
  return result;
}

function safeError(error) {
  const status = error?.response?.status;
  const apiError = error?.response?.data?.error;
  const reason = Array.isArray(apiError?.errors)
    ? apiError.errors.find((entry) => typeof entry?.reason === "string")?.reason
    : undefined;
  const message = typeof apiError?.message === "string"
    ? apiError.message
      .replace(/-----BEGIN [^-]*PRIVATE KEY-----[\s\S]*?-----END [^-]*PRIVATE KEY-----/gi, "[REDACTED PRIVATE KEY]")
      .replace(/\bBearer\s+\S+/gi, "Bearer [REDACTED]")
      .replace(/("private_key"\s*:\s*")[^"]+(")/gi, "$1[REDACTED]$2")
      .replace(/[\r\n\t]+/g, " ")
      .slice(0, 240)
    : undefined;
  const category = status === 401 ? "authentication" :
    status === 403 ? "permission_denied" :
      status === 404 ? "not_found_or_inaccessible" :
        status === 429 ? "rate_limited" : "api_failure";
  return {
    source: "google_play_api",
    category,
    ...(Number.isInteger(status) ? { httpStatus: status } : {}),
    ...(typeof apiError?.status === "string" ? { apiStatus: apiError.status } : {}),
    ...(reason ? { reason } : {}),
    ...(message ? { message } : {}),
  };
}

export function parseServiceAccountSecret(encoded) {
  if (typeof encoded !== "string" || !encoded) throw new Error("Secret Manager returned no credential payload.");
  let credentials;
  try {
    credentials = JSON.parse(Buffer.from(encoded, "base64").toString("utf8"));
  } catch {
    throw new Error("Secret Manager credential payload is not valid JSON.");
  }
  if (credentials?.type !== "service_account" ||
      typeof credentials.client_email !== "string" ||
      !credentials.client_email.includes("@") ||
      typeof credentials.private_key !== "string" ||
      !credentials.private_key.includes("PRIVATE KEY")) {
    throw new Error("Secret Manager payload is not a valid service account credential.");
  }
  return credentials;
}

export async function createSecretManagerPlayAuth(google, secretManager) {
  let response;
  try {
    [response] = await secretManager.projects.secrets.versions.access({
      name: `projects/${SECRET_PROJECT}/secrets/${SECRET_NAME}/versions/latest`,
    });
  } catch (error) {
    const status = error?.response?.status;
    throw new Error(status === 403
      ? "Secret Manager access denied; grant the runtime identity Secret Accessor on the configured secret."
      : `Could not access the Google Play service account secret${Number.isInteger(status) ? ` (HTTP ${status})` : ""}.`);
  }
  const credentials = parseServiceAccountSecret(response?.data?.payload?.data);
  return new google.auth.GoogleAuth({ credentials, scopes: [SCOPE] });
}

export async function inspectApp(api, app, editId) {
  const result = { ...app };
  let failed = false;
  const editList = async (endpoint, field) => {
    const data = await api({ method: "GET", url: apiPath(app, `/edits/${part(editId)}/${endpoint}`) });
    object(data, "API response");
    if (data[field] !== undefined && !Array.isArray(data[field])) throw new Error(`Invalid ${field} response.`);
    return data[field] || [];
  };
  try {
    result.subscriptions = await pages(api, apiPath(app, "/subscriptions"), "subscriptions");
    result.productStatus = result.subscriptions.length ? "products_found" : "no_products";
  } catch (error) {
    failed = true;
    result.productStatus = "not_inspected";
    result.subscriptions = { error: safeError(error) };
  }

  const offers = [];
  if (Array.isArray(result.subscriptions)) {
    for (const subscription of result.subscriptions) {
      if (!Array.isArray(subscription?.basePlans)) continue;
      for (const basePlan of subscription.basePlans) {
        if (typeof subscription.productId !== "string" || typeof basePlan?.basePlanId !== "string") continue;
        const entry = { productId: subscription.productId, basePlanId: basePlan.basePlanId };
        try {
          entry.offers = await pages(
            api,
            apiPath(app, `/subscriptions/${part(subscription.productId)}/basePlans/${part(basePlan.basePlanId)}/offers`),
            "subscriptionOffers",
          );
        } catch (error) {
          failed = true;
          entry.error = safeError(error);
        }
        offers.push(entry);
      }
    }
    result.offers = offers;
  } else {
    result.offers = { error: result.subscriptions.error };
  }

  for (const [key, action] of [
    ["tracks", editId ? () => editList("tracks", "tracks") : null],
    ["storeListings", editId ? () => editList("listings", "listings") : null],
  ]) {
    if (!action) {
      result[key] = { skipped: "An existing edit ID is required." };
      continue;
    }
    try {
      result[key] = await action();
    } catch (error) {
      failed = true;
      result[key] = { error: safeError(error) };
    }
  }
  const errors = [
    ...(result.subscriptions?.error ? [result.subscriptions.error] : []),
    ...(Array.isArray(result.offers) ? result.offers.filter((entry) => entry.error).map((entry) => entry.error) : []),
    ...(result.tracks?.error ? [result.tracks.error] : []),
    ...(result.storeListings?.error ? [result.storeListings.error] : []),
  ];
  const status = errors.some((error) => ["permission_denied", "not_found_or_inaccessible"].includes(error.category))
    ? "inaccessible"
    : errors.length ? "failed" : "successful";
  result.auditStatus = status;
  return { result, failed, status };
}

function parseArgs(args) {
  const command = args.shift();
  const options = {};
  const flags = new Set(["all"]);
  const values = new Set(["app", "edit-map", "jsonl", "summary"]);
  while (args.length) {
    const arg = args.shift();
    if (!arg.startsWith("--")) throw new Error(`Unexpected argument: ${arg}`);
    const key = arg.slice(2);
    if (key in options || (!flags.has(key) && !values.has(key))) throw new Error(`Unknown or duplicate option: ${arg}`);
    if (flags.has(key)) options[key] = true;
    else {
      const value = args.shift();
      if (!value || value.startsWith("--")) throw new Error(`${arg} requires a value.`);
      options[key] = value;
    }
  }
  const allowed = {
    catalog: [], inspect: ["all", "app", "edit-map"],
    audit: ["jsonl", "summary"],
  };
  if (!(command in allowed) || Object.keys(options).some((key) => !allowed[command].includes(key))) throw new Error("Invalid command or options. See README.");
  return { command, options };
}

async function readJson(path) {
  const content = await readFile(path, "utf8");
  try {
    return JSON.parse(content);
  } catch {
    throw new Error("A JSON input file is invalid.");
  }
}

async function createApi() {
  const { google } = await import("googleapis");
  const adc = new google.auth.GoogleAuth({ scopes: [CLOUD_SCOPE] });
  let secretManager;
  try {
    secretManager = google.secretmanager({ version: "v1", auth: await adc.getClient() });
  } catch {
    throw new Error("Could not initialize Application Default Credentials for Secret Manager.");
  }
  const playAuth = await createSecretManagerPlayAuth(google, secretManager);
  let client;
  try {
    client = await playAuth.getClient();
    await playAuth.getAccessToken();
  } catch {
    throw new Error("Could not authenticate the service account credentials retrieved from Secret Manager.");
  }
  return async (options) => {
    try {
      return (await client.request(options)).data;
    } catch (error) {
      const sanitized = new Error("Google Play API request failed.");
      sanitized.response = {
        status: error?.response?.status,
        data: {
          error: {
            status: error?.response?.data?.error?.status,
            message: error?.response?.data?.error?.message,
            errors: error?.response?.data?.error?.errors,
          },
        },
      };
      throw sanitized;
    }
  };
}

export function summarizeAudit(records) {
  const byStatus = Object.fromEntries(["successful", "inaccessible", "failed"].map((status) => [
    status,
    records.filter((record) => record.auditStatus === status).map(({ id: appId, packageName }) => ({ appId, packageName })),
  ]));
  const subscriptions = records.reduce((total, record) =>
    total + (Array.isArray(record.subscriptions) ? record.subscriptions.length : 0), 0);
  const basePlans = records.reduce((total, record) =>
    total + (Array.isArray(record.subscriptions)
      ? record.subscriptions.reduce((sum, subscription) => sum + (subscription.basePlans?.length || 0), 0)
      : 0), 0);
  const offers = records.reduce((total, record) =>
    total + (Array.isArray(record.offers)
      ? record.offers.reduce((sum, item) => sum + (item.offers?.length || 0), 0)
      : 0), 0);
  const offerPlansAttempted = records.reduce((total, record) =>
    total + (Array.isArray(record.offers) ? record.offers.length : 0), 0);
  const offerPlanErrors = records.reduce((total, record) =>
    total + (Array.isArray(record.offers) ? record.offers.filter((item) => item.error).length : 0), 0);
  const errors = records.flatMap((record) => {
    const found = [];
    if (record.subscriptions?.error?.source === "google_play_api") {
      found.push({ appId: record.id, packageName: record.packageName, resource: "subscriptions", ...record.subscriptions.error });
    }
    if (Array.isArray(record.offers)) {
      for (const item of record.offers) {
        if (item.error?.source === "google_play_api") {
          found.push({ appId: record.id, packageName: record.packageName, resource: `offers:${item.productId}/${item.basePlanId}`, ...item.error });
        }
      }
    }
    return found;
  });
  const missingProducts = records
    .filter((record) => record.productStatus === "no_products")
    .map(({ id: appId, packageName }) => ({ appId, packageName }));
  return {
    totalApps: records.length,
    inspectedApps: records.filter((record) => record.productStatus !== "not_inspected").length,
    notInspectedApps: records.filter((record) => record.productStatus === "not_inspected").length,
    authenticationStatus: "not_verified",
    counts: { successful: byStatus.successful.length, inaccessible: byStatus.inaccessible.length, failed: byStatus.failed.length },
    byStatus,
    missingProducts,
    subscriptions,
    basePlans,
    offers,
    offerPlansAttempted,
    offerPlanErrors,
    offersRetrievalStatus: offerPlansAttempted === 0
      ? records.some((record) => record.productStatus === "not_inspected") ? "not_attempted" : "no_base_plans"
      : offerPlanErrors ? "partial_failure" : "completed",
    apiErrors: errors,
  };
}

async function runAudit(options, apps) {
  const jsonl = resolve(options.jsonl);
  const summaryPath = resolve(options.summary);
  if (jsonl === summaryPath) throw new Error("JSONL and summary output paths must be different.");
  const records = [];
  let authenticationError;
  try {
    const api = await createApi();
    for (const app of apps) {
      const { result } = await inspectApp(api, app);
      records.push({ ...result, auditTimestamp: new Date().toISOString() });
    }
  } catch (error) {
    authenticationError = error.message;
    for (const app of apps) {
      records.push({
        ...app,
        auditStatus: "failed",
        productStatus: "not_inspected",
        subscriptions: { error: { category: "authentication", message: error.message } },
        offers: { error: { category: "authentication", message: "Not attempted because authentication failed." } },
        auditTimestamp: new Date().toISOString(),
      });
    }
  }
  const summary = summarizeAudit(records);
  summary.authenticationStatus = authenticationError ? "not_verified" : "authenticated";
  await writeFile(jsonl, `${records.map((record) => JSON.stringify(record)).join("\n")}\n`, { mode: 0o600, flag: "wx" });
  await writeFile(summaryPath, `${json({ ...summary, ...(authenticationError ? { authenticationError } : {}) })}\n`, { mode: 0o600, flag: "wx" });
  console.log(json({
    totalApps: summary.totalApps,
    authenticationStatus: authenticationError ? "not_verified" : "authenticated",
    counts: summary.counts,
    subscriptions: summary.subscriptions,
    basePlans: summary.basePlans,
    offers: summary.offers,
    offerPlansAttempted: summary.offerPlansAttempted,
    offerPlanErrors: summary.offerPlanErrors,
    offersRetrievalStatus: summary.offersRetrievalStatus,
    jsonl,
    summary: summaryPath,
    apiErrorCount: summary.apiErrors.length,
  }));
  if (summary.counts.inaccessible || summary.counts.failed) process.exitCode = 1;
}

async function main() {
  const { command, options } = parseArgs(process.argv.slice(2));
  const apps = validateCatalog(await readJson(resolve(ROOT, "app/src/main/assets/apps_config.json")));
  if (command === "catalog") {
    console.log(json(apps));
    return;
  }
  if (command === "audit") {
    if (!options.jsonl || !options.summary) throw new Error("Audit requires --jsonl and --summary output paths.");
    await runAudit(options, apps);
    return;
  }
  if (command === "inspect") {
    if (Boolean(options.all) === Boolean(options.app)) throw new Error("Specify exactly one of --all or --app.");
    const selected = options.all ? apps : apps.filter((app) => app.id === options.app);
    if (!selected.length) throw new Error("App ID is not in the catalog.");
    const editMap = options["edit-map"] ? await readJson(options["edit-map"]) : {};
    object(editMap, "Edit map");
    for (const [id, edit] of Object.entries(editMap)) {
      if (!apps.some((app) => app.id === id) || typeof edit !== "string" || !/^[a-zA-Z0-9_-]+$/.test(edit)) throw new Error("Edit map contains an invalid app ID or edit ID.");
    }
    const api = await createApi();
    let failed = false;
    for (const app of selected) {
      const outcome = await inspectApp(api, app, editMap[app.id]);
      console.log(JSON.stringify(outcome.result));
      failed ||= outcome.failed;
    }
    if (failed) process.exitCode = 1;
    return;
  }
  throw new Error("Unsupported read-only command.");
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  main().catch((error) => {
    console.error(`Error: ${error?.response ? json(safeError(error)) : error.message}`);
    process.exitCode = 1;
  });
}
