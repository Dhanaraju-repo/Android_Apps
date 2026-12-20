/**
 * Non-destructive central-identity migration planner.
 *
 * Default mode is dry-run. It never deletes Firebase projects, accounts,
 * collections, or subscriptions. --apply is refused unless
 * GOOGLE_APPLICATION_CREDENTIALS is set, and even then it only merges the
 * additive examApps/{appId}/users/{uid}/subscription/current document.
 */
import { readFile } from "node:fs/promises";
import { resolve, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const root = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const registry = JSON.parse(
  await readFile(resolve(root, "functions", "app-registry.json"), "utf8")
);
const apply = process.argv.includes("--apply");
const ids = registry.apps.map((app) => app.appId);
const duplicateIds = ids.filter((id, index) => ids.indexOf(id) !== index);
const projectCounts = {};
for (const app of registry.apps) {
  projectCounts[app.firebaseProjectId] = (projectCounts[app.firebaseProjectId] || 0) + 1;
}

if (ids.length !== 270 || new Set(ids).size !== 270 || duplicateIds.length) {
  console.error("Refusing to continue: app registry is not 270 unique APP_IDs.");
  process.exit(1);
}

console.log(JSON.stringify({
  mode: apply ? "apply-requested" : "dry-run",
  identityProject: registry.centralIdentityProjectId,
  appCount: ids.length,
  projectCounts,
  writes: "examApps/{appId}/users/{uid}/subscription/current merge only",
  deletes: "none",
  note: "Existing apps/, users/, subscriptions/, and entitlements documents are left in place.",
}, null, 2));

if (!apply) {
  console.log("Dry-run only. No Firebase writes were attempted.");
  process.exit(0);
}

if (!process.env.GOOGLE_APPLICATION_CREDENTIALS) {
  console.error("Refusing --apply without GOOGLE_APPLICATION_CREDENTIALS. No data was changed.");
  process.exit(2);
}

console.error("Apply mode is intentionally not automated in this script. Copy verified entitlements with the Admin SDK merge shown in docs/CENTRAL_IDENTITY_ARCHITECTURE.md. No data was changed.");
process.exit(2);
