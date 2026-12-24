# Read-only IAM and Secret Manager audit

**Project:** `android-apps-001` (`131264500567`)
**Audited identity:** `sobhadhanaraju2@gmail.com`
**Audit date:** 2026-12-24
**Status:** Audit and proposed plan only. No project IAM, service account, function, Cloud Run, or Secret Manager configuration was changed. No Secret Manager payload was read.

**Payment-repair follow-up:** The later repair work read only the current `RAZORPAY_KEY_ID` and `CASHFREE_ENV` values into process memory to classify each configured mode as production. Neither value was printed, logged, or written to a report. A separate attempt to impersonate the Compute Engine runtime account was denied because the active identity could not mint its access token; runtime secret access was therefore not verified. The follow-up restored the deployed Functions source locally and changed only local source/configuration files; it did not deploy or change cloud IAM, service accounts, or secret versions.

## Executive summary

- The requested project and active gcloud account match.
- Found 23 active Cloud Functions in `us-central1`: 14 Gen 2 and 9 Gen 1, all Node.js 22.
- Found 14 Cloud Run services in `us-central1`; they correspond one-for-one with the Gen 2 functions. Each uses the Compute Engine default service account.
- All 14 Gen 2 functions use the Compute Engine default service account. All 9 Gen 1 functions use the App Engine default service account.
- Both runtime accounts have project-level `roles/editor`. That shared, broad role creates a large blast radius across unrelated functions and services.
- All 14 Gen 2 Run services grant `roles/run.invoker` to `allUsers`. All 9 Gen 1 functions grant `roles/cloudfunctions.invoker` to `allUsers`. The inspected callable handlers check Firebase auth/tenant/admin claims; the public Razorpay webhook verifies its HMAC signature. Preserve these invocation policies during an IAM-only runtime migration unless a separate application-access review approves a change.
- All 14 secrets have at least one enabled version. Four secrets have a direct `roles/secretmanager.secretAccessor` grant to the shared Compute Engine default account. Deployed functions bind only the versions listed in the matrix below.
- The deployed Firebase source includes Razorpay, encrypted centralized configuration, tenant subscriptions/entitlements, Auth claims, Firestore, and Firebase Storage workflows. It does not use Cashfree credentials or Android signing secrets as deployed function secret bindings.
- The local `backend/` starter is not one of the deployed Cloud Run services. Its source reads Razorpay and Cashfree credentials from local/process environment variables; it is not evidence that the corresponding Secret Manager secrets are consumed in production.
- Do not remove either Editor binding until the replacement identities and every retained behavior have passed the staged validation below.

## Audit scope and evidence

Read-only inspection used the active gcloud identity and explicitly scoped commands to `android-apps-001`. Inspected:

- Project IAM bindings, service account list, and user-managed service-account key metadata.
- All project secrets and version metadata/state. **Secret payload access was not called.**
- Each secret's IAM policy.
- All Cloud Functions, runtime settings, secret references, source object metadata, and function invoker policies.
- Cloud Run regions, services, runtime identities, and service invoker policies.
- The Firebase function source archives in the project's `gcf-sources-...` and `gcf-v2-sources-...` buckets. Archives were downloaded read-only to a temporary local folder; source was reviewed with string literals redacted. Source archives within each generation had matching hashes. No source was deployed or modified.
- The local `backend/src/server.js`, `.env.example`, and Android payment client.

The Cloud Asset Inventory API is disabled in this project. The audit did **not** enable it. Cloud Run services were enumerated directly across the regions returned by the Cloud Run regions command; 14 services were found, all in `us-central1`. Only the specified project was queried.

## Existing project IAM

Project-level bindings observed:

| Role | Bound member(s) |
|---|---|
| `roles/artifactregistry.serviceAgent` | `serviceAccount:service-131264500567@gcp-sa-artifactregistry.iam.gserviceaccount.com` |
| `roles/cloudbuild.builds.builder` | `serviceAccount:131264500567@cloudbuild.gserviceaccount.com` |
| `roles/cloudbuild.serviceAgent` | `serviceAccount:service-131264500567@gcp-sa-cloudbuild.iam.gserviceaccount.com` |
| `roles/cloudfunctions.admin` | `serviceAccount:firebase-adminsdk-fbsvc@android-apps-001.iam.gserviceaccount.com` |
| `roles/cloudfunctions.standardServiceAgent` | `serviceAccount:service-131264500567@gcf-admin-robot.iam.gserviceaccount.com` |
| `roles/containerregistry.ServiceAgent` | `serviceAccount:service-131264500567@containerregistry.iam.gserviceaccount.com` |
| `roles/editor` | Compute Engine default SA, Cloud Services default SA, App Engine default SA |
| `roles/firebase.managementServiceAgent` | `serviceAccount:service-131264500567@gcp-sa-firebase.iam.gserviceaccount.com` |
| `roles/firebase.sdkAdminServiceAgent` | `serviceAccount:firebase-adminsdk-fbsvc@android-apps-001.iam.gserviceaccount.com` |
| `roles/firebaseappcheck.admin` | `serviceAccount:firebase-adminsdk-fbsvc@android-apps-001.iam.gserviceaccount.com` |
| `roles/firebaseauth.admin` | `serviceAccount:firebase-adminsdk-fbsvc@android-apps-001.iam.gserviceaccount.com` |
| `roles/firebasedatabase.admin` | `serviceAccount:firebase-adminsdk-fbsvc@android-apps-001.iam.gserviceaccount.com` |
| `roles/firebasemods.serviceAgent` | `serviceAccount:service-131264500567@gcp-sa-firebasemods.iam.gserviceaccount.com` |
| `roles/firebaserules.system` | `serviceAccount:service-131264500567@firebase-rules.iam.gserviceaccount.com` |
| `roles/firebasestorage.serviceAgent` | `serviceAccount:service-131264500567@gcp-sa-firebasestorage.iam.gserviceaccount.com` |
| `roles/firestore.serviceAgent` | `serviceAccount:service-131264500567@gcp-sa-firestore.iam.gserviceaccount.com` |
| `roles/iam.serviceAccountTokenCreator` | `serviceAccount:firebase-adminsdk-fbsvc@android-apps-001.iam.gserviceaccount.com` |
| `roles/owner` | `user:sobhadhanaraju2@gmail.com` |
| `roles/run.serviceAgent` | `serviceAccount:service-131264500567@serverless-robot-prod.iam.gserviceaccount.com` |
| `roles/storage.admin` | `serviceAccount:firebase-adminsdk-fbsvc@android-apps-001.iam.gserviceaccount.com` |

The `roles/editor` binding is on three different principals. The two runtime accounts in scope are:

| Service account | Current project role | Current runtime use |
|---|---|---|
| `131264500567-compute@developer.gserviceaccount.com` | `roles/editor` | All 14 Gen 2 functions and all 14 corresponding Cloud Run services |
| `android-apps-001@appspot.gserviceaccount.com` | `roles/editor` | All 9 Gen 1 functions |
| `131264500567@cloudservices.gserviceaccount.com` | `roles/editor` | Project default service identity; not a function/Run runtime in this inventory |

The only service accounts listed in the project are the three above. None of the three has a user-managed key. The Firebase Admin SDK service account has the additional project roles listed above; it is not a deployed runtime identity in the inspected function/Run inventory. Do not conflate it with either runtime account.

`roles/editor` contains 12,634 permissions in the current role definition. Among other broad access, it includes Cloud Functions and Cloud Run update/delete, Firestore entity read/write/delete, Firebase Auth user update/delete, Secret Manager secret/version administration (including adding, disabling, enabling, and destroying versions). The inspected Editor definition does **not** include `secretmanager.versions.access`; the four direct secret-level accessor grants below are what currently allow the Compute default account to read those secret payloads.

### Firebase Storage bucket IAM

Bucket `gs://android-apps-001.firebasestorage.app` has:

- `roles/storage.legacyBucketOwner` for the `projectEditor` and `projectOwner` principals.
- `roles/storage.legacyBucketReader` for the `projectViewer` principal.
- No direct binding to the App Engine default service account.

The Gen 1 content workflows use the default Firebase Storage bucket. Removing the App Engine account from project Editors will also remove its effective `projectEditor`-derived bucket access. A replacement content runtime identity therefore needs an explicit, bucket-scoped object permission before any Gen 1 runtime identity cutover.

## Function and Cloud Run runtime identity inventory

All listed functions were `ACTIVE`, runtime `nodejs22`, region `us-central1`.

### Gen 2 functions and matching Cloud Run services

Every function below uses `131264500567-compute@developer.gserviceaccount.com`. The Cloud Run service name is the lowercase function name; each service is in `us-central1` and also uses that same account.

| Function / Cloud Run service | Secret references configured on function |
|---|---|
| `createRazorpayOrder` / `createrazorpayorder` | `RAZORPAY_KEY_ID:3`, `RAZORPAY_KEY_SECRET:3` |
| `deleteCentralizedConfig` / `deletecentralizedconfig` | None |
| `getConfigAuditLogs` / `getconfigauditlogs` | None |
| `getCurrentTenantEntitlement` / `getcurrenttenantentitlement` | None |
| `listCentralizedConfigs` / `listcentralizedconfigs` | None |
| `manageTenantSubscription` / `managetenantsubscription` | None |
| `razorpayWebhook` / `razorpaywebhook` | `RAZORPAY_KEY_ID:3`, `RAZORPAY_KEY_SECRET:3`, `RAZORPAY_WEBHOOK_SECRET:3` |
| `revealCentralizedConfigSecret` / `revealcentralizedconfigsecret` | `CONFIG_ENCRYPTION_MASTER_KEY:1` |
| `setCentralizedConfigStatus` / `setcentralizedconfigstatus` | None |
| `setTenantAdminRole` / `settenantadminrole` | None |
| `syncSuperAdminClaims` / `syncsuperadminclaims` | None |
| `upsertCentralizedConfig` / `upsertcentralizedconfig` | `CONFIG_ENCRYPTION_MASTER_KEY:1` |
| `validateCentralizedConfig` / `validatecentralizedconfig` | None |
| `verifyRazorpayPayment` / `verifyrazorpaypayment` | `RAZORPAY_KEY_ID:3`, `RAZORPAY_KEY_SECRET:3` |

All 14 matching Cloud Run services grant `roles/run.invoker` to `allUsers`.

### Gen 1 functions

All nine use `android-apps-001@appspot.gserviceaccount.com`. They have no configured Secret Manager environment-variable bindings.

| Function | Source module / main data access |
|---|---|
| `discardStagedJsonPackage` | `contentLifecycle.js`; Firestore and Firebase Storage |
| `moveFileToTrash` | `contentLifecycle.js`; Firestore and Firebase Storage |
| `restoreFromTrash` | `contentLifecycle.js`; Firestore and Firebase Storage |
| `permanentlyDeleteFromTrash` | `contentLifecycle.js`; Firestore and Firebase Storage |
| `getActiveJsonPackage` | `contentLifecycle.js`; Firestore and Firebase Storage |
| `publishMultiAppContent` | `contentLifecycle.js`; Firestore and Firebase Storage |
| `publishJsonPackage` | `contentLifecycle.js`; Firestore and Firebase Storage |
| `listAdminTrash` | `contentLifecycle.js`; Firestore and Firebase Storage |
| `validateStagedJsonPackage` | `contentLifecycle.js`; Firestore and Firebase Storage |

All nine grant `roles/cloudfunctions.invoker` to `allUsers`. Their ingress is `ALLOW_ALL`; source inspection found Firebase Auth, tenant, admin, and/or super-admin checks in callable handlers.

## Secret inventory, versions, IAM, and dependency matrix

Only secret metadata and version states were read. **No Secret Manager payload value was accessed or included in this report.**

| Secret | Existing versions (state) | Deployed function consumer(s) |
|---|---|---|
| `ADMIN_EMAIL` | `1` enabled | None as a Secret Manager environment binding. The source has an admin-email data/config token, but no `process.env.ADMIN_EMAIL` or secret binding. |
| `ADMIN_PASSWORD` | `1` enabled | No deployed function binding or source environment reference found. |
| `ANDROID_KEYSTORE_BASE64` | `1` enabled | No deployed function binding or source reference found. |
| `CASHFREE_APP_ID` | `1` enabled | No deployed function binding or Firebase source reference found. |
| `CASHFREE_ENV` | `1` enabled | No deployed function binding or Firebase source reference found. |
| `CASHFREE_SECRET_KEY` | `1` enabled | No deployed function binding or Firebase source reference found. |
| `CONFIG_ENCRYPTION_MASTER_KEY` | `1` enabled | `upsertCentralizedConfig:1`; `revealCentralizedConfigSecret:1` |
| `KEYSTORE_FILE` | `1` enabled | No deployed function binding or source reference found. |
| `KEYSTORE_PASSWORD` | `1` enabled | No deployed function binding or source reference found. |
| `KEY_ALIAS` | `1` enabled | No deployed function binding or source reference found. |
| `KEY_PASSWORD` | `1` enabled | No deployed function binding or source reference found. |
| `RAZORPAY_KEY_ID` | `1` destroyed; `2`, `3` enabled | `createRazorpayOrder:3`; `verifyRazorpayPayment:3`; `razorpayWebhook:3` |
| `RAZORPAY_KEY_SECRET` | `1`, `2`, `3` enabled | `createRazorpayOrder:3`; `verifyRazorpayPayment:3`; `razorpayWebhook:3` |
| `RAZORPAY_WEBHOOK_SECRET` | `1`, `2`, `3` enabled | `razorpayWebhook:3` |

**Version totals:** 20 versions observed, 19 enabled, 1 destroyed, 0 disabled. All 14 secrets have at least one enabled version. The three Razorpay secrets have older enabled versions in addition to version 3; deployed functions pin version 3. Do not disable or destroy older versions until rollback/pinned-version dependencies have been confirmed. No new or duplicate secrets/versions are proposed.

**Direct secret IAM:** `roles/secretmanager.secretAccessor` is granted to the Compute Engine default account on exactly these four secrets: `CONFIG_ENCRYPTION_MASTER_KEY`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET`. No secret-level IAM bindings were found on the other ten secrets. No project-level `roles/secretmanager.secretAccessor` binding was found.

Because all Gen 2 functions share the Compute Engine account, any one of them can call Secret Manager for any of those four secrets, even if its own declared function configuration does not inject that secret. This is a material cross-function secret-isolation risk.

### Other credential/configuration findings

- Deployed Firebase source defines the Razorpay and configuration-encryption secrets with Firebase Functions secret parameters. The configuration module uses an encryption key for stored configuration secrets; only the upsert and reveal functions declare that key.
- The Razorpay webhook is an HTTP handler and validates the incoming HMAC signature. It also declares the Razorpay API key ID and API secret.
- The admin/auth functions use Firebase Auth claims and tenant-scoped user lookups. The inspected deployment does not bind `ADMIN_EMAIL` or `ADMIN_PASSWORD` from Secret Manager to these functions.
- The Android signing-related secrets have no reference in the deployed Firebase source or local repository workflow files available for inspection. A separate CI/build consumer may exist outside this workspace; determine that owner before considering any access or lifecycle change.
- The local `backend/src/server.js` demo reads Razorpay and Cashfree credentials from environment variables. Its `.env.example` contains placeholders only. It is not among the 14 deployed Cloud Run services, and no deployment mapping from this local backend to the project was found. The local code uses `PAYMENT_MODE`; it does not read the `CASHFREE_ENV` secret.

## Source-derived function dependency groups

The deployed source archives contain the same five JavaScript modules in both generations; module hashes matched between the two extracted bundles. The Gen 2 exports and secret bindings map as follows:

| Function group | Functions | Source-confirmed dependency |
|---|---|---|
| Content lifecycle | 9 Gen 1 functions listed above | Firestore reads/writes/transactions and Firebase Storage object reads, writes/copies, lists, and deletes |
| Razorpay payment order/verification | `createRazorpayOrder`, `verifyRazorpayPayment` | Firestore payment/order/subscription records; Razorpay API; key ID and API secret |
| Razorpay webhook | `razorpayWebhook` | Firestore payment/entitlement records; Razorpay API; key ID, API secret, and webhook-signature secret |
| Subscription/entitlement | `manageTenantSubscription`, `getCurrentTenantEntitlement` | Firestore subscription, entitlement, user, app, and tenant configuration records |
| Tenant/admin Auth claims | `setTenantAdminRole`, `syncSuperAdminClaims` | Firestore tenant/app configuration plus Firebase Auth tenant user lookup and custom-claim updates |
| Centralized-config administration | `listCentralizedConfigs`, `validateCentralizedConfig`, `deleteCentralizedConfig`, `getConfigAuditLogs`, `setCentralizedConfigStatus` | Firestore config, encrypted-secret metadata, and audit records |
| Config encryption/write | `upsertCentralizedConfig` | Firestore config/audit records and `CONFIG_ENCRYPTION_MASTER_KEY:1` |
| Config secret reveal | `revealCentralizedConfigSecret` | Firestore config/secret records and `CONFIG_ENCRYPTION_MASTER_KEY:1` |

Callable handlers contain Firebase auth/tenant/admin checks. The webhook is the intentionally public HTTP endpoint and validates the Razorpay HMAC signature. Infrastructure-level public invocation remains a risk boundary: keep it only with these application checks, request validation, and signature verification intact.

## Security risks and constraints

1. **Over-privileged shared runtimes:** Compute and App Engine defaults each have project Editor. A compromise of any function in a generation inherits a large project-wide role, including service/function updates and destructive data/auth operations.
2. **Secret cross-access:** All Gen 2 services share one service account with direct access to four high-value secrets. A function without a declared secret binding can still access them through the Secret Manager API.
3. **Storage access is inherited through a broad principal:** The Firebase bucket grants legacy bucket-owner access to `projectEditor`. The Gen 1 appspot account currently benefits through its Editor membership. Removing Editor without an explicit replacement bucket grant will break content publishing/trash operations.
4. **Public invoker policies:** All 23 HTTP function endpoints are invokable by `allUsers`. The code has application-level guards, but IAM does not provide an outer caller restriction. The webhook requires its signature guard. Do not change these bindings as a side effect of runtime account migration.
5. **Broad deployment/Admin SDK identity:** The Firebase Admin SDK account has Firebase/Cloud Functions/storage admin roles and project-level Service Account Token Creator. It is distinct from runtime. Review its deployment/impersonation need separately; changing it is outside this staged runtime plan.
6. **Old enabled Razorpay versions:** Versions 2 remain enabled for all three Razorpay secrets; version 1 remains enabled for the API secret and webhook secret. They may be required for rollback or another consumer. Do not alter versions as part of this IAM change.
7. **Unmapped secrets:** Cashfree, admin-login, and Android signing secrets have no observed deployed function bindings. The audit cannot rule out external CI, Apps Script, or other consumers outside this project/workspace inventory. Do not revoke or rotate based solely on absence from these function bundles.
8. **Database scope:** The only Firestore database listed is `projects/android-apps-001/databases/(default)` in `asia-south1`. The installed stable gcloud command surface did not expose a database IAM-policy subcommand. The proposed Firestore runtime role below is therefore project-bound unless database-level IAM support is independently verified before implementation.
9. **No live-payment test was performed.** No device/payment credentials were accessed and no provider API was called.

## Proposed dedicated runtime service accounts

Create these only after approval. Each is a new account; do not delete any existing account. Assign only the listed functions to each account.

| Proposed account (local part) | Functions | Minimum proposed grants |
|---|---|---|
| `fn-content-runtime` | All 9 Gen 1 content lifecycle functions | Custom Firestore entity role; custom object role on `gs://android-apps-001.firebasestorage.app` |
| `fn-razorpay-payment-runtime` | `createRazorpayOrder`, `verifyRazorpayPayment` | Custom Firestore entity role; Secret Accessor on only `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET` |
| `fn-razorpay-webhook-runtime` | `razorpayWebhook` | Custom Firestore entity role; Secret Accessor on only the three Razorpay secrets |
| `fn-subscription-runtime` | `manageTenantSubscription`, `getCurrentTenantEntitlement` | Custom Firestore entity role |
| `fn-admin-auth-runtime` | `setTenantAdminRole`, `syncSuperAdminClaims` | Custom Firestore entity role; custom Firebase Auth role containing only `firebaseauth.users.get` and `firebaseauth.users.update` |
| `fn-config-runtime` | `listCentralizedConfigs`, `validateCentralizedConfig`, `deleteCentralizedConfig`, `getConfigAuditLogs`, `setCentralizedConfigStatus` | Custom Firestore entity role |
| `fn-config-upsert-runtime` | `upsertCentralizedConfig` | Custom Firestore entity role; Secret Accessor on only `CONFIG_ENCRYPTION_MASTER_KEY` |
| `fn-config-reveal-runtime` | `revealCentralizedConfigSecret` | Custom Firestore entity role; Secret Accessor on only `CONFIG_ENCRYPTION_MASTER_KEY` |

This keeps the secret-reveal path separate from ordinary config administration and isolates the Razorpay webhook signing secret from payment-order functions. No Cashfree account or binding is proposed because there is no deployed Cashfree function/service in the observed inventory.

### Candidate custom roles (must be validated before creation)

Use custom roles instead of giving every runtime `roles/editor`:

- `runtimeFirestoreEntities`: `datastore.databases.get`, `datastore.databases.getMetadata`, `datastore.entities.create`, `datastore.entities.delete`, `datastore.entities.get`, `datastore.entities.list`, `datastore.entities.update`. These cover the observed document queries, writes, deletes, and transactions. Validate actual SDK operations in staging; add no permissions without an observed denial and review.
- `runtimeFirebaseAuthClaims`: `firebaseauth.users.get`, `firebaseauth.users.update`, for the observed tenant user lookup and custom-claim update path. Validate tenant-scoped Auth API behavior in staging.
- `runtimeContentObjects`: `storage.objects.create`, `storage.objects.delete`, `storage.objects.get`, `storage.objects.list`, `storage.objects.update`, bound only on the Firebase Storage bucket. This avoids `roles/storage.objectAdmin` permissions such as changing object IAM policies.

If custom-role permissions or tenant-scoped APIs fail validation, use the narrowest supported predefined role as a temporary, documented exception; do not restore project Editor by default.

## Proposed implementation plan (approval required)

**None of the commands in this report have been executed.** Each permission-changing command below requires explicit approval before it is run. Execute in small stages and retain the current Editor bindings until the new identity path is proven.

### Stage 0 — preserve a rollback baseline

Before any change, export project IAM and the four current secret IAM policies to a restricted local audit location; do not include secret payloads. Record current function descriptions, runtime service accounts, secret reference names/version numbers, Cloud Run invoker policies, and bucket IAM. The `gcloud` commands in this audit used read-only access and did not export a secret version payload.

### Stage 1 — create proposed accounts and custom roles

**Impact:** Creates new IAM principals and role definitions; no workload uses them until a grant and function configuration change is made.

```powershell
gcloud iam service-accounts create fn-content-runtime --project=android-apps-001 --display-name="Function content runtime"
gcloud iam service-accounts create fn-razorpay-payment-runtime --project=android-apps-001 --display-name="Function Razorpay payment runtime"
gcloud iam service-accounts create fn-razorpay-webhook-runtime --project=android-apps-001 --display-name="Function Razorpay webhook runtime"
gcloud iam service-accounts create fn-subscription-runtime --project=android-apps-001 --display-name="Function subscription runtime"
gcloud iam service-accounts create fn-admin-auth-runtime --project=android-apps-001 --display-name="Function admin Auth runtime"
gcloud iam service-accounts create fn-config-runtime --project=android-apps-001 --display-name="Function config runtime"
gcloud iam service-accounts create fn-config-upsert-runtime --project=android-apps-001 --display-name="Function config upsert runtime"
gcloud iam service-accounts create fn-config-reveal-runtime --project=android-apps-001 --display-name="Function config reveal runtime"
```

**Impact:** Adds reusable custom role definitions to the project; role creation alone grants no permissions.

```powershell
gcloud iam roles create runtimeFirestoreEntities --project=android-apps-001 --title="Runtime Firestore entity access" --description="Firestore document access for approved function runtimes" --permissions=datastore.databases.get,datastore.databases.getMetadata,datastore.entities.create,datastore.entities.delete,datastore.entities.get,datastore.entities.list,datastore.entities.update --stage=GA
gcloud iam roles create runtimeFirebaseAuthClaims --project=android-apps-001 --title="Runtime Firebase Auth claims" --description="Read users and update custom claims for approved functions" --permissions=firebaseauth.users.get,firebaseauth.users.update --stage=GA
gcloud iam roles create runtimeContentObjects --project=android-apps-001 --title="Runtime content object access" --description="Read, list, create, update and delete content objects" --permissions=storage.objects.create,storage.objects.delete,storage.objects.get,storage.objects.list,storage.objects.update --stage=GA
```

Before creation, verify every permission is supported in project custom roles. Before binding, verify Firestore database-level IAM availability; prefer binding the Firestore role to the `(default)` database if the supported API permits it, otherwise the project-bound role applies to current and future Firestore databases.

### Stage 2 — grant replacement permissions

**Impact:** Gives the named account the listed data/secret permissions. This is additive but still security-sensitive. Keep each binding limited to its intended account and resource.

Bind the candidate Firestore role to all eight new runtime accounts:

```powershell
$accounts = @("fn-content-runtime","fn-razorpay-payment-runtime","fn-razorpay-webhook-runtime","fn-subscription-runtime","fn-admin-auth-runtime","fn-config-runtime","fn-config-upsert-runtime","fn-config-reveal-runtime")
foreach ($account in $accounts) {
    gcloud projects add-iam-policy-binding android-apps-001 --member="serviceAccount:$account@android-apps-001.iam.gserviceaccount.com" --role=projects/android-apps-001/roles/runtimeFirestoreEntities
}
```

**Impact:** Grants Firestore document access to all eight replacement runtimes, scoped to this project (and therefore the current database). Review this scope before execution.

Bind Firebase Auth claim access only to the Auth runtime:

```powershell
gcloud projects add-iam-policy-binding android-apps-001 --member=serviceAccount:fn-admin-auth-runtime@android-apps-001.iam.gserviceaccount.com --role=projects/android-apps-001/roles/runtimeFirebaseAuthClaims
```

Bind content object access only to the Firebase bucket:

```powershell
gcloud storage buckets add-iam-policy-binding gs://android-apps-001.firebasestorage.app --member=serviceAccount:fn-content-runtime@android-apps-001.iam.gserviceaccount.com --role=projects/android-apps-001/roles/runtimeContentObjects
```

Add secret access only for the function groups that require it:

```powershell
gcloud secrets add-iam-policy-binding RAZORPAY_KEY_ID --project=android-apps-001 --member=serviceAccount:fn-razorpay-payment-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets add-iam-policy-binding RAZORPAY_KEY_SECRET --project=android-apps-001 --member=serviceAccount:fn-razorpay-payment-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor

gcloud secrets add-iam-policy-binding RAZORPAY_KEY_ID --project=android-apps-001 --member=serviceAccount:fn-razorpay-webhook-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets add-iam-policy-binding RAZORPAY_KEY_SECRET --project=android-apps-001 --member=serviceAccount:fn-razorpay-webhook-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets add-iam-policy-binding RAZORPAY_WEBHOOK_SECRET --project=android-apps-001 --member=serviceAccount:fn-razorpay-webhook-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor

gcloud secrets add-iam-policy-binding CONFIG_ENCRYPTION_MASTER_KEY --project=android-apps-001 --member=serviceAccount:fn-config-upsert-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets add-iam-policy-binding CONFIG_ENCRYPTION_MASTER_KEY --project=android-apps-001 --member=serviceAccount:fn-config-reveal-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
```

### Stage 3 — change function runtime identities, then validate

This requires a reviewed Firebase Functions source tree and a controlled function deployment/configuration update. The current workspace has the local payment demo but not the complete Firebase Functions source tree as an editable project. Do not use the temporary audit copy as a production deployment source.

1. In the authoritative Firebase source, set the runtime identity per function group in the function options. Preserve Node.js 22, region, memory, timeout, trigger behavior, secret bindings (including exact pinned version numbers), and current public invoker policies. Do not change payment mode or provider credentials.
2. Deploy one low-risk canary per group only after explicit deployment approval. Do not redeploy all 23 at once.
3. Confirm the new service account in `gcloud functions describe` and the matching Cloud Run revision. Confirm only the expected secret reference names/version numbers, not values.
4. Test Firestore reads/writes/transactions, Firebase Auth tenant lookups and claims, storage publish/trash/restore, entitlement/subscription behavior, Razorpay order/verification, encrypted config upsert/reveal, and signed webhook handling with approved test data. Use provider sandbox only if that is already the configured mode; do not alter credentials/mode.
5. Monitor Cloud Logging for permission-denied errors and business-level failures. Keep old Editor and secret bindings until tests and production monitoring pass.

### Stage 4 — remove only the two runtime Editor bindings

**Impact:** Immediately removes broad project permissions from every workload still using each account. The App Engine account also loses its projectEditor-derived bucket-owner access. This can break any un-migrated function/workload; run only after all replacement identities are verified. Do not remove the Cloud Services default account's Editor binding as part of this plan.

```powershell
gcloud projects remove-iam-policy-binding android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/editor
```

```powershell
gcloud projects remove-iam-policy-binding android-apps-001 --member=serviceAccount:android-apps-001@appspot.gserviceaccount.com --role=roles/editor
```

After Editor removal and successful monitoring, remove the old Compute account's direct secret-access grants. Each command affects only that one secret/account binding:

```powershell
gcloud secrets remove-iam-policy-binding CONFIG_ENCRYPTION_MASTER_KEY --project=android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding RAZORPAY_KEY_ID --project=android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding RAZORPAY_KEY_SECRET --project=android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding RAZORPAY_WEBHOOK_SECRET --project=android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/secretmanager.secretAccessor
```

Do not delete or disable any secret version or existing service account during this implementation.

## Rollback commands and procedure

Rollback only the specific binding that was removed. Restore the old function runtime identity from the preserved authoritative source/deployment revision before removing replacement grants. Keep all newly created service accounts; this plan never deletes service accounts.

**Impact:** Restores the broad Editor privilege. Use only as an emergency rollback for a verified outage, then re-plan the least-privilege cutover.

```powershell
gcloud projects add-iam-policy-binding android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/editor
gcloud projects add-iam-policy-binding android-apps-001 --member=serviceAccount:android-apps-001@appspot.gserviceaccount.com --role=roles/editor
```

**Impact:** Restores only the old Compute default account's ability to access that specific secret payload. Run only if rollback requires the old Gen 2 runtime.

```powershell
gcloud secrets add-iam-policy-binding CONFIG_ENCRYPTION_MASTER_KEY --project=android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets add-iam-policy-binding RAZORPAY_KEY_ID --project=android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets add-iam-policy-binding RAZORPAY_KEY_SECRET --project=android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets add-iam-policy-binding RAZORPAY_WEBHOOK_SECRET --project=android-apps-001 --member=serviceAccount:131264500567-compute@developer.gserviceaccount.com --role=roles/secretmanager.secretAccessor
```

For code-deployed runtime-identity rollback, redeploy the last known-good source revision with the prior service account and preserved secret references/versions. This is a deployment operation and requires separate explicit approval; no deployment command was run in this audit.

If a cutover is rolled back to the old runtime identity, remove only the newly added grants after confirming no replacement function still uses them. **Impact:** Removes the replacement runtimes' application data/secret permissions; do this only after reverting the function identity. Do not delete the service accounts or custom role definitions.

```powershell
$accounts = @("fn-content-runtime","fn-razorpay-payment-runtime","fn-razorpay-webhook-runtime","fn-subscription-runtime","fn-admin-auth-runtime","fn-config-runtime","fn-config-upsert-runtime","fn-config-reveal-runtime")
foreach ($account in $accounts) {
    gcloud projects remove-iam-policy-binding android-apps-001 --member="serviceAccount:$account@android-apps-001.iam.gserviceaccount.com" --role=projects/android-apps-001/roles/runtimeFirestoreEntities
}
gcloud projects remove-iam-policy-binding android-apps-001 --member=serviceAccount:fn-admin-auth-runtime@android-apps-001.iam.gserviceaccount.com --role=projects/android-apps-001/roles/runtimeFirebaseAuthClaims
gcloud storage buckets remove-iam-policy-binding gs://android-apps-001.firebasestorage.app --member=serviceAccount:fn-content-runtime@android-apps-001.iam.gserviceaccount.com --role=projects/android-apps-001/roles/runtimeContentObjects
gcloud secrets remove-iam-policy-binding RAZORPAY_KEY_ID --project=android-apps-001 --member=serviceAccount:fn-razorpay-payment-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding RAZORPAY_KEY_SECRET --project=android-apps-001 --member=serviceAccount:fn-razorpay-payment-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding RAZORPAY_KEY_ID --project=android-apps-001 --member=serviceAccount:fn-razorpay-webhook-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding RAZORPAY_KEY_SECRET --project=android-apps-001 --member=serviceAccount:fn-razorpay-webhook-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding RAZORPAY_WEBHOOK_SECRET --project=android-apps-001 --member=serviceAccount:fn-razorpay-webhook-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding CONFIG_ENCRYPTION_MASTER_KEY --project=android-apps-001 --member=serviceAccount:fn-config-upsert-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding CONFIG_ENCRYPTION_MASTER_KEY --project=android-apps-001 --member=serviceAccount:fn-config-reveal-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
```

## Validation checklist

- [ ] Confirm active account and project before each stage; every command must remain scoped to `android-apps-001`.
- [ ] Confirm new SAs are enabled and have no user-managed keys.
- [ ] Confirm each custom role contains only reviewed permissions and the Firestore binding scope is understood.
- [ ] Confirm secret IAM contains only the intended service-account bindings; do not call `secrets versions access`.
- [ ] Confirm each function's runtime SA and expected secret reference/version metadata without printing values.
- [ ] Confirm the 14 Cloud Run services still match Gen 2 functions and retain their `allUsers` invoker binding.
- [ ] Test admin/Auth claims, subscription entitlements, Firestore transactions, content publish/trash/restore, and encrypted config operations with approved test data.
- [ ] Test Razorpay order, verification, and signed webhook flows without changing the configured payment mode or credentials.
- [ ] Review logs and error rates after each canary and each cutover group.
- [ ] Remove the two Editor bindings only after every relevant workload is on a tested replacement account and all required business flows pass.
- [ ] Retain old secret versions and service accounts for the rollback window; review lifecycle separately after consumer inventory.

## Explicit non-actions

- No IAM policy or role was changed.
- No service account was created, modified, disabled, or deleted.
- No Cloud Function or Cloud Run configuration was changed or deployed.
- No Secret Manager payload value was accessed; no secret/version was created, enabled, disabled, rotated, or destroyed.
- No payment credential or payment mode was changed.
- No other Firebase/Google Cloud project was queried or modified.
