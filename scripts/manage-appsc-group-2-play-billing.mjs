#!/usr/bin/env node
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";
import { createSecretManagerPlayAuth, pages } from "./google-play-console.mjs";

const ROOT = resolve(import.meta.dirname, "..");
const API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications";
const ADC_SCOPE = "https://www.googleapis.com/auth/cloud-platform";
const SECRET_PROJECT = "android-apps-001";
export const PACKAGE_NAME = "com.independent.examapps.andhrapradesh.appscgroup2";
const APP_ID = "andhra-pradesh-appsc-group-2";
const REGIONS_VERSION = "2022/02";
export const REQUIRED_PLANS = Object.freeze([
  { planKey: "1_month", productId: "appsc_g2_sub_1m", basePlanId: "monthly-plan", period: "P1M", priceInr: 299 },
  { planKey: "3_months", productId: "appsc_g2_sub_3m", basePlanId: "quarterly-plan", period: "P3M", priceInr: 799 },
  { planKey: "6_months", productId: "appsc_g2_sub_6m", basePlanId: "half-yearly-plan", period: "P6M", priceInr: 1499 },
  { planKey: "12_months", productId: "appsc_g2_sub_12m", basePlanId: "appsc-g2-annual-plan", period: "P1Y", priceInr: 2499 },
]);
const ANNUAL_LEGACY_ID = "annual-plan";
const RETRY_STATUSES = new Set([429, 500, 502, 503, 504]);

const part = (value) => encodeURIComponent(value);
const resourceUrl = (suffix) => `${API}/${part(PACKAGE_NAME)}${suffix}`;
const stable = (value) => JSON.stringify(sort(value));
function sort(value) {
  if (Array.isArray(value)) return value.map(sort);
  if (value && typeof value === "object") {
    return Object.fromEntries(Object.keys(value).sort().map((key) => [key, sort(value[key])]));
  }
  return value;
}

function appEndpoint(productId) {
  return resourceUrl(`/subscriptions/${part(productId)}`);
}

function failure(error) {
  const status = error?.response?.status;
  const apiError = error?.response?.data?.error;
  return {
    ...(Number.isInteger(status) ? { httpStatus: status } : {}),
    ...(typeof apiError?.status === "string" ? { apiStatus: apiError.status } : {}),
    ...(Array.isArray(apiError?.errors)
      ? { reason: apiError.errors.find((entry) => typeof entry?.reason === "string")?.reason }
      : {}),
    message: typeof apiError?.message === "string"
      ? apiError.message
        .replace(/-----BEGIN [^-]*PRIVATE KEY-----[\s\S]*?-----END [^-]*PRIVATE KEY-----/gi, "[REDACTED PRIVATE KEY]")
        .replace(/\bBearer\s+\S+/gi, "Bearer [REDACTED]")
        .replace(/[\r\n\t]+/g, " ")
        .slice(0, 240)
      : "Request failed; check Google Play API access and connectivity.",
  };
}

function verifyRepositoryConfig(catalog, manifest) {
  const app = catalog.find((entry) => entry.id === APP_ID);
  if (app?.package !== PACKAGE_NAME) throw new Error("APPSC Group 2 catalog package mismatch; refusing any API operation.");
  const config = manifest.apps?.[APP_ID]?.plans;
  if (!config || Object.keys(config).length !== REQUIRED_PLANS.length) throw new Error("APPSC Group 2 billing manifest has unexpected plan entries.");
  for (const target of REQUIRED_PLANS) {
    const current = config[target.planKey];
    if (!current ||
        current.productId !== target.productId ||
        current.basePlanId !== target.basePlanId ||
        current.billingPeriod !== target.period ||
        current.priceInr !== target.priceInr ||
        current.planType !== "PREPAID" ||
        current.autoRenewal !== false ||
        current.countryAvailability !== "IN" ||
        current.currency !== "INR") {
      throw new Error(`APPSC Group 2 source configuration does not match the approved target for ${target.planKey}; refusing API writes.`);
    }
    if (current.offerId) {
      throw new Error(`Offer ${current.offerId} is not empty in the APPSC Group 2 manifest; explicit offer phases/regions are required before any writes.`);
    }
  }
  return config;
}

function validListings(value) {
  if (!Array.isArray(value) || !value.length) throw new Error("Creating a missing subscription requires approved localized listings.");
  if (!value.some((listing) => listing?.languageCode === "te")) throw new Error("New APPSC Group 2 subscriptions must include the app default language listing (te).");
  const languages = new Set();
  for (const listing of value) {
    if (!listing || typeof listing.languageCode !== "string" ||
        typeof listing.title !== "string" || !listing.title.trim() ||
        (listing.description !== undefined && typeof listing.description !== "string") ||
        (listing.benefits !== undefined && (!Array.isArray(listing.benefits) || listing.benefits.some((benefit) => typeof benefit !== "string")))) {
      throw new Error("Subscription listing entries require languageCode and title, with valid optional description/benefits.");
    }
    if (languages.has(listing.languageCode)) throw new Error("Subscription listings contain a duplicate language.");
    languages.add(listing.languageCode);
  }
  return value;
}

function expectedPrice(price, rupees) {
  return price?.currencyCode === "INR" &&
    String(price.units) === String(rupees) &&
    Number(price.nanos || 0) === 0;
}

function planMatches(plan, target) {
  if (plan?.basePlanId !== target.basePlanId ||
      plan?.prepaidBasePlanType?.billingPeriodDuration !== target.period ||
      plan.autoRenewingBasePlanType ||
      plan.installmentsBasePlanType) return false;

  const inRegion = plan.regionalConfigs?.find((region) => region.regionCode === "IN");
  const otherRegionsAvailable = (plan.regionalConfigs || [])
    .some((region) => region.regionCode !== "IN" && region.newSubscriberAvailability === true);
  return inRegion?.newSubscriberAvailability === true &&
    expectedPrice(inRegion.price, target.priceInr) &&
    !otherRegionsAvailable &&
    plan.otherRegionsConfig?.newSubscriberAvailability !== true;
}

function protectLegacyAnnual(product) {
  const legacy = product.basePlans?.find((plan) => plan.basePlanId === ANNUAL_LEGACY_ID);
  return legacy ? JSON.parse(JSON.stringify(legacy)) : null;
}

function assertAnnualPlan(product) {
  const target = REQUIRED_PLANS.find((plan) => plan.planKey === "12_months");
  const annual = product.basePlans?.find((plan) => plan.basePlanId === target.basePlanId);
  if (!annual || annual.state !== "ACTIVE" ||
      annual.prepaidBasePlanType?.billingPeriodDuration !== "P1Y" ||
      annual.autoRenewingBasePlanType ||
      annual.installmentsBasePlanType) {
    throw new Error("The protected appsc-g2-annual-plan must already be ACTIVE and prepaid P1Y; no annual state changes are allowed.");
  }
}

function targetBasePlan(target, existing) {
  const previousRegions = existing?.regionalConfigs || [];
  const india = previousRegions.find((region) => region.regionCode === "IN");
  const regionalConfigs = previousRegions
    .filter((region) => region.regionCode !== "IN")
    .map((region) => ({ ...region, newSubscriberAvailability: false }));
  const editableExisting = { ...(existing || {}) };
  delete editableExisting.state;
  regionalConfigs.push({
    ...(india || {}),
    regionCode: "IN",
    newSubscriberAvailability: true,
    price: { currencyCode: "INR", units: String(target.priceInr), nanos: 0 },
  });
  return {
    ...editableExisting,
    basePlanId: target.basePlanId,
    regionalConfigs,
    otherRegionsConfig: {
      ...(existing?.otherRegionsConfig || {}),
      newSubscriberAvailability: false,
    },
    ...(existing ? {} : { prepaidBasePlanType: { billingPeriodDuration: target.period } }),
  };
}

function immutableMismatch(plan, target) {
  return Boolean(plan && (
    plan.prepaidBasePlanType?.billingPeriodDuration !== target.period ||
    plan.autoRenewingBasePlanType ||
    plan.installmentsBasePlanType
  ));
}

export async function retryGet(api, call, { retries = 3, delay = (ms) => new Promise((resolveDelay) => setTimeout(resolveDelay, ms)) } = {}) {
  for (let attempt = 0; ; attempt++) {
    try {
      return await api(call);
    } catch (error) {
      if (attempt >= retries || !RETRY_STATUSES.has(error?.response?.status)) throw error;
      await delay(Math.min(250 * (2 ** attempt), 2000));
    }
  }
}

export async function reconcileAppscGroup2(api, { catalog, manifest, listingsByProduct = {}, apply = false, retry = retryGet } = {}) {
  verifyRepositoryConfig(catalog, manifest);
  const listingMap = listingsByProduct || {};
  for (const productId of Object.keys(listingMap)) {
    if (!REQUIRED_PLANS.some((plan) => plan.productId === productId)) throw new Error("Listings may only be supplied for APPSC Group 2 Product IDs.");
    validListings(listingMap[productId]);
  }

  const products = [];
  const seenTokens = new Set();
  let pageToken;
  do {
    const response = await retry(api, {
      method: "GET",
      url: resourceUrl("/subscriptions"),
      params: { pageSize: 1000, ...(pageToken ? { pageToken } : {}) },
    });
    if (!response || typeof response !== "object" ||
        (response.subscriptions !== undefined && !Array.isArray(response.subscriptions))) {
      throw new Error("Publisher API returned an invalid subscriptions page.");
    }
    products.push(...(response.subscriptions || []));
    pageToken = response.nextPageToken;
    if (pageToken && (typeof pageToken !== "string" || seenTokens.has(pageToken))) {
      throw new Error("Publisher API returned a repeated or invalid pagination token.");
    }
    if (pageToken) seenTokens.add(pageToken);
  } while (pageToken);

  const productById = new Map(products.map((product) => [product.productId, product]));
  if (productById.size !== products.length) throw new Error("Publisher API returned duplicate Product IDs; refusing writes.");
  const operations = [];
  const planned = [];
  const plannedListings = [];

  for (const target of REQUIRED_PLANS) {
    const product = productById.get(target.productId);
    if (!product) {
      if (target.planKey === "12_months") {
        operations.push({ planKey: target.planKey, productId: target.productId, basePlanId: target.basePlanId, status: "failed", reason: "The protected annual product is missing; creation cannot preserve its required ACTIVE state without activation." });
        continue;
      }
      const listings = listingMap[target.productId];
      if (!listings) {
        operations.push({ planKey: target.planKey, productId: target.productId, basePlanId: target.basePlanId, status: "failed", reason: "Product is missing; creation requires explicitly approved localized listing metadata." });
        continue;
      }
      planned.push({ target, action: "create_product", listings });
      continue;
    }
    if (product.packageName !== PACKAGE_NAME) throw new Error(`Publisher returned a product with unexpected package for ${target.productId}.`);
    if (product.archived) {
      operations.push({ planKey: target.planKey, productId: target.productId, status: "failed", reason: "Product is archived; refusing to unarchive or recreate it." });
      continue;
    }
    if (listingMap[target.productId] && stable(product.listings || []) !== stable(listingMap[target.productId])) {
      plannedListings.push({ target, listings: listingMap[target.productId] });
    }
    const matching = (product.basePlans || []).filter((plan) => plan.basePlanId === target.basePlanId);
    if (matching.length > 1) throw new Error(`Duplicate Base Plan ID ${target.basePlanId} returned; refusing writes.`);
    const existing = matching[0];

    if (target.planKey === "12_months") {
      assertAnnualPlan(product);
    }
    if (immutableMismatch(existing, target)) {
      operations.push({ planKey: target.planKey, productId: target.productId, basePlanId: target.basePlanId, status: "failed", reason: "Existing plan type or billing period is immutable and differs from the approved target; no plan was changed." });
      continue;
    }

    const legacyAnnual = target.planKey === "12_months" ? protectLegacyAnnual(product) : null;
    if (existing && planMatches(existing, target)) {
      operations.push({
        planKey: target.planKey, productId: target.productId, basePlanId: target.basePlanId,
        state: existing.state, status: "skipped_already_correct",
      });
      continue;
    }
    planned.push({ target, product, existing, legacyAnnual, action: existing ? "update_base_plan" : "create_base_plan" });
  }

  if (!apply) {
    for (const item of plannedListings) {
      operations.push({ productId: item.target.productId, status: "planned", action: "update_subscription_listings" });
    }
    for (const item of planned) {
      operations.push({
        planKey: item.target.planKey, productId: item.target.productId,
        basePlanId: item.target.basePlanId, status: "planned",
        action: item.action,
      });
    }
    return { packageName: PACKAGE_NAME, appId: APP_ID, applied: false, operations, offers: "skipped_not_configured" };
  }

  for (const item of plannedListings) {
    const { target, listings } = item;
    try {
      const request = {
        method: "PATCH",
        url: appEndpoint(target.productId),
        params: {
          updateMask: "listings",
          "regionsVersion.version": REGIONS_VERSION,
          allowMissing: false,
        },
        data: { packageName: PACKAGE_NAME, productId: target.productId, listings },
      };
      try {
        await api(request);
      } catch (error) {
        const refreshed = await retry(api, { method: "GET", url: appEndpoint(target.productId) });
        if (stable(refreshed.listings || []) === stable(listings)) {
          operations.push({ productId: target.productId, status: "resumed_after_verified_listing_update" });
          continue;
        }
        if (!RETRY_STATUSES.has(error?.response?.status)) throw error;
        await api(request);
      }
      const verified = await retry(api, { method: "GET", url: appEndpoint(target.productId) });
      if (stable(verified.listings || []) !== stable(listings)) throw new Error("Post-update subscription listing verification failed.");
      operations.push({ productId: target.productId, status: "updated_subscription_listings" });
    } catch (error) {
      operations.push({ productId: target.productId, status: "failed_subscription_listings", error: failure(error) });
    }
  }

  for (const item of planned) {
    const { target } = item;
    try {
      if (item.action === "create_product") {
        try {
          await api({
            method: "POST",
            url: resourceUrl("/subscriptions"),
            params: { productId: target.productId, "regionsVersion.version": REGIONS_VERSION },
            data: {
              packageName: PACKAGE_NAME,
              productId: target.productId,
              listings: item.listings,
            },
          });
        } catch (error) {
          const afterUncertainCreate = await retry(api, { method: "GET", url: appEndpoint(target.productId) });
          if (afterUncertainCreate?.productId !== target.productId ||
              afterUncertainCreate?.packageName !== PACKAGE_NAME ||
              stable(afterUncertainCreate.listings) !== stable(item.listings)) throw error;
        }
        item.product = await retry(api, { method: "GET", url: appEndpoint(target.productId) });
        if (item.product.productId !== target.productId || item.product.packageName !== PACKAGE_NAME ||
            stable(item.product.listings) !== stable(item.listings)) {
          throw new Error("Created subscription could not be verified for the exact package and Product ID.");
        }
        operations.push({ planKey: target.planKey, productId: target.productId, status: "created_product" });
      }

      const fresh = item.product
        ? item.product
        : await retry(api, { method: "GET", url: appEndpoint(target.productId) });
      if (target.planKey === "12_months") assertAnnualPlan(fresh);
      const basePlans = Array.isArray(fresh.basePlans) ? fresh.basePlans : [];
      const existing = basePlans.find((plan) => plan.basePlanId === target.basePlanId);
      if (immutableMismatch(existing, target)) throw new Error("Plan type or billing period changed since preflight; refusing update.");
      const previousLegacy = target.planKey === "12_months" ? protectLegacyAnnual(fresh) : null;
      const updatedBasePlans = existing
        ? basePlans.map((plan) => plan.basePlanId === target.basePlanId ? targetBasePlan(target, plan) : plan)
        : [...basePlans, targetBasePlan(target)];

      if (target.planKey === "12_months" && stable(previousLegacy) !== stable(item.legacyAnnual)) {
        throw new Error("Protected inactive annual-plan changed since preflight; refusing annual-product update.");
      }
      if (existing && planMatches(existing, target)) {
        operations.push({
          planKey: target.planKey, productId: target.productId, basePlanId: target.basePlanId,
          state: existing.state, status: "skipped_already_correct",
        });
        continue;
      }

      const patch = {
        method: "PATCH",
        url: appEndpoint(target.productId),
        params: {
          updateMask: "basePlans",
          "regionsVersion.version": REGIONS_VERSION,
          allowMissing: false,
        },
        data: { packageName: PACKAGE_NAME, productId: target.productId, basePlans: updatedBasePlans },
      };
      try {
        await api(patch);
      } catch (error) {
        const afterUncertainPatch = await retry(api, { method: "GET", url: appEndpoint(target.productId) });
        const recoveredPlan = afterUncertainPatch.basePlans?.find((plan) => plan.basePlanId === target.basePlanId);
        if (planMatches(recoveredPlan, target)) {
          operations.push({ planKey: target.planKey, productId: target.productId, basePlanId: target.basePlanId, status: "resumed_after_verified_write" });
          continue;
        }
        if (!RETRY_STATUSES.has(error?.response?.status)) throw error;
        const latestPlans = Array.isArray(afterUncertainPatch.basePlans) ? afterUncertainPatch.basePlans : [];
        const latestPlan = latestPlans.find((plan) => plan.basePlanId === target.basePlanId);
        if (immutableMismatch(latestPlan, target)) throw new Error("Plan changed during retry; immutable fields differ from target.");
        const retryBody = latestPlan
          ? latestPlans.map((plan) => plan.basePlanId === target.basePlanId ? targetBasePlan(target, plan) : plan)
          : [...latestPlans, targetBasePlan(target)];
        await api({ ...patch, data: { ...patch.data, basePlans: retryBody } });
      }

      const verifiedProduct = await retry(api, { method: "GET", url: appEndpoint(target.productId) });
      const verifiedPlan = verifiedProduct.basePlans?.find((plan) => plan.basePlanId === target.basePlanId);
      if (!planMatches(verifiedPlan, target)) throw new Error("Post-write verification did not match the approved plan.");
      if (target.planKey === "12_months" &&
          stable(protectLegacyAnnual(verifiedProduct)) !== stable(item.legacyAnnual)) {
        throw new Error("Post-write verification detected a change to the protected inactive annual-plan.");
      }
      operations.push({
        planKey: target.planKey, productId: target.productId,
        basePlanId: target.basePlanId, state: verifiedPlan.state,
        status: item.action === "create_product" ? "create_base_plan" : item.action,
      });
    } catch (error) {
      operations.push({
        planKey: target.planKey, productId: target.productId,
        basePlanId: target.basePlanId, status: "failed",
        error: failure(error),
      });
    }
  }

  return { packageName: PACKAGE_NAME, appId: APP_ID, applied: true, operations, offers: "skipped_not_configured" };
}

async function readJson(path) {
  try {
    return JSON.parse(await readFile(path, "utf8"));
  } catch {
    throw new Error("A requested JSON file could not be read or parsed.");
  }
}

async function createApi() {
  const { google } = await import("googleapis");
  const adc = new google.auth.GoogleAuth({ scopes: [ADC_SCOPE] });
  const secretManager = google.secretmanager({ version: "v1", auth: await adc.getClient() });
  const auth = await createSecretManagerPlayAuth(google, secretManager);
  const client = await auth.getClient();
  await auth.getAccessToken();
  return async (request) => {
    try {
      return (await client.request(request)).data;
    } catch (error) {
      const safe = new Error("Google Play Developer API request failed.");
      safe.response = {
        status: error?.response?.status,
        data: { error: {
          status: error?.response?.data?.error?.status,
          message: error?.response?.data?.error?.message,
          errors: error?.response?.data?.error?.errors,
        } },
      };
      throw safe;
    }
  };
}

function parseArgs(args) {
  const options = {};
  for (let index = 0; index < args.length; index++) {
    const arg = args[index];
    if (arg === "--apply") {
      if (options.apply) throw new Error("--apply may only be specified once.");
      options.apply = true;
    } else if (arg === "--package" || arg === "--listings-file") {
      const key = arg === "--package" ? "packageName" : "listingsFile";
      if (options[key] || !args[index + 1] || args[index + 1].startsWith("--")) throw new Error(`${arg} requires one value and may only be specified once.`);
      options[key] = args[++index];
    } else {
      throw new Error("Usage: node scripts/manage-appsc-group-2-play-billing.mjs --package <APPSC_PACKAGE> [--listings-file <path>] [--apply]");
    }
  }
  return options;
}

async function main(args) {
  const options = parseArgs(args);
  if (options.packageName !== PACKAGE_NAME) {
    throw new Error("The exact APPSC Group 2 package must be specified; no other package is supported.");
  }
  const catalog = await readJson(resolve(ROOT, "app/src/main/assets/apps_config.json"));
  const manifest = await readJson(resolve(ROOT, "config/google-play-billing.json"));
  verifyRepositoryConfig(catalog, manifest);
  const listingsByProduct = options.listingsFile ? await readJson(resolve(options.listingsFile)) : {};
  const api = await createApi();
  const result = await reconcileAppscGroup2(api, {
    catalog, manifest, listingsByProduct, apply: Boolean(options.apply),
  });
  console.log(JSON.stringify(result, null, 2));
  if (result.operations.some((operation) => operation.status === "failed")) process.exitCode = 1;
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  main(process.argv.slice(2)).catch((error) => {
    console.error(`Error: ${error.message}`);
    process.exitCode = 1;
  });
}
