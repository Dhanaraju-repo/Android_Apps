#!/usr/bin/env node
import { existsSync } from "node:fs";
import { readFile, writeFile } from "node:fs/promises";
import { createRequire } from "node:module";
import { resolve } from "node:path";

const ROOT = resolve(import.meta.dirname, "..");
const APP_ID = "andhra-pradesh-appsc-group-2";
const PLAN_IDS = ["1_month", "3_months", "6_months", "12_months"];
const API_BASE = "https://androidpublisher.googleapis.com/androidpublisher/v3";
const MANIFEST_PATH = resolve(ROOT, "config/google-play-billing.json");
const PRICING_CATALOG_PATH = resolve(
  ROOT,
  "app/src/main/assets/subscription_pricing_catalog.json",
);
const requireFromFunctions = createRequire(resolve(ROOT, "functions/package.json"));
const { GoogleAuth } = requireFromFunctions("google-auth-library");

function getApiClient() {
  const credentialsJson = process.env.GOOGLE_PLAY_SERVICE_ACCOUNT_JSON?.trim();
  const credentialsPath = process.env.GOOGLE_APPLICATION_CREDENTIALS?.trim();
  if (!credentialsJson && credentialsPath && !existsSync(credentialsPath)) {
    throw new Error("GOOGLE_APPLICATION_CREDENTIALS points to a credential file that does not exist.");
  }
  const authOptions = {
    scopes: ["https://www.googleapis.com/auth/androidpublisher"],
  };
  if (credentialsJson) {
    authOptions.credentials = JSON.parse(credentialsJson);
  }
  const auth = new GoogleAuth(authOptions);
  return {
    async getSubscriptionProduct(packageName, productId) {
      const client = await auth.getClient();
      const url =
        `${API_BASE}/applications/${encodeURIComponent(packageName)}` +
        `/subscriptions/${encodeURIComponent(productId)}`;
      const response = await client.request({ url, method: "GET" });
      return response.data;
    },
  };
}

function apiFailureCode(error) {
  const status = error?.response?.status ?? error?.status;
  if (Number.isInteger(status)) {
    const apiError = error?.response?.data?.error;
    const apiStatus =
      typeof apiError?.status === "string" ? apiError.status : "";
    const reason = Array.isArray(apiError?.errors)
      ? apiError.errors.find((item) =>
        typeof item?.reason === "string" && item.reason
      )?.reason || ""
      : "";
    const message = typeof apiError?.message === "string"
      ? apiError.message.replace(/\s+/g, " ").trim().slice(0, 300)
      : "";
    const details = [
      [apiStatus, reason].filter(Boolean).join("; "),
      message,
    ].filter(Boolean);
    return `HTTP_${status}${details.length ? ` (${details.join(": ")})` : ""}`;
  }
  if (typeof error?.code === "string" && error.code) return error.code;
  return "REQUEST_FAILED";
}

async function captureApiResult(request) {
  try {
    return { data: await request(), error: "" };
  } catch (error) {
    return { data: null, error: apiFailureCode(error) };
  }
}

export async function verifyAppscGroup2Plans(api, app) {
  return Promise.all(PLAN_IDS.map(async (planId) => {
    const plan = app.plans[planId];
    const productResult = await captureApiResult(() =>
      api.getSubscriptionProduct(app.packageName, plan.productId)
    );
    const basePlans = Array.isArray(productResult.data?.basePlans)
      ? productResult.data.basePlans
      : null;
    const matchingBasePlan = basePlans?.find((basePlan) =>
      basePlan?.basePlanId === plan.basePlanId
    );

    const productIdVerified = productResult.data
      ? productResult.data.productId === plan.productId
      : null;
    const basePlanIdVerified = productResult.data
      ? matchingBasePlan?.state === "ACTIVE"
      : null;

    return {
      planId,
      productId: plan.productId,
      productConsoleStatus: productResult.data
        ? productIdVerified ? "VERIFIED" : "MISMATCH"
        : `UNVERIFIED (${productResult.error})`,
      basePlanId: plan.basePlanId,
      basePlanConsoleStatus: matchingBasePlan
        ? matchingBasePlan.state || "UNKNOWN"
        : basePlans
          ? "NOT FOUND"
          : productResult.data
            ? "UNKNOWN"
            : `UNVERIFIED (${productResult.error})`,
      activeStatus: matchingBasePlan?.state || "UNKNOWN",
      productIdVerified,
      basePlanIdVerified,
      evidence: [
        productResult.data
          ? `subscriptions.get returned productId=${productResult.data.productId || "missing"}`
          : `subscriptions.get failed (${productResult.error})`,
        matchingBasePlan
          ? `subscriptions.get basePlans matched basePlanId=${matchingBasePlan.basePlanId}, state=${matchingBasePlan.state || "missing"}`
          : basePlans
            ? `subscriptions.get basePlans did not contain basePlanId=${plan.basePlanId}`
            : productResult.data
              ? "subscriptions.get response did not include a basePlans array"
              : `subscriptions.get failed (${productResult.error})`,
      ],
    };
  }));
}

export function applyAppscGroup2Verification(manifest, pricingCatalog, results) {
  const app = manifest.apps[APP_ID];
  const assetApp = pricingCatalog.apps?.[APP_ID];
  let changed = false;

  for (const result of results) {
    const plan = app.plans[result.planId];
    const assetPlan = assetApp?.plans?.[result.planId];
    const previousStatus = plan.configurationStatus;
    if (typeof result.productIdVerified === "boolean" &&
        plan.productIdVerified !== result.productIdVerified) {
      plan.productIdVerified = result.productIdVerified;
      changed = true;
    }
    if (typeof result.basePlanIdVerified === "boolean" &&
        plan.basePlanIdVerified !== result.basePlanIdVerified) {
      plan.basePlanIdVerified = result.basePlanIdVerified;
      changed = true;
    }

    const hasNegativeEvidence =
      result.productIdVerified === false || result.basePlanIdVerified === false;
    if (plan.productIdVerified === true && plan.basePlanIdVerified === true) {
      if (plan.configurationStatus !== "VERIFIED AGAINST PLAY CONSOLE") {
        plan.configurationStatus = "VERIFIED AGAINST PLAY CONSOLE";
        changed = true;
      }
    } else if (hasNegativeEvidence && plan.configurationStatus !== "CONFIGURED") {
      plan.configurationStatus = "CONFIGURED";
      changed = true;
    }

    if (assetPlan && previousStatus !== plan.configurationStatus &&
        assetPlan.st !== plan.configurationStatus) {
      assetPlan.st = plan.configurationStatus;
      changed = true;
    }
  }
  return changed;
}

async function main() {
  const apply = process.argv.includes("--apply");
  const [manifest, pricingCatalog] = await Promise.all([
    readFile(MANIFEST_PATH, "utf8").then(JSON.parse),
    readFile(PRICING_CATALOG_PATH, "utf8").then(JSON.parse),
  ]);
  const app = manifest.apps[APP_ID];
  if (!app || app.packageName !== "com.independent.examapps.andhrapradesh.appscgroup2") {
    throw new Error("APPSC Group-2 billing manifest identity is missing or mismatched.");
  }

  const results = await verifyAppscGroup2Plans(getApiClient(), app);
  console.log(JSON.stringify(results, null, 2));
  if (apply && applyAppscGroup2Verification(manifest, pricingCatalog, results)) {
    await Promise.all([
      writeFile(MANIFEST_PATH, `${JSON.stringify(manifest, null, 2)}\n`),
      writeFile(PRICING_CATALOG_PATH, JSON.stringify(pricingCatalog)),
    ]);
    console.log("Updated only APPSC Group-2 verification metadata.");
  } else if (apply) {
    console.log("No verification metadata was changed.");
  } else {
    console.log("Read-only verification. Pass --apply to persist API-backed metadata.");
  }

  if (results.some((result) =>
    result.productIdVerified !== true || result.basePlanIdVerified !== true
  )) {
    process.exitCode = 1;
  }
}

if (process.argv[1] && resolve(process.argv[1]) === resolve(import.meta.filename)) {
  main().catch((error) => {
    console.error(`Google Play verification failed: ${error.message}`);
    process.exitCode = 1;
  });
}
