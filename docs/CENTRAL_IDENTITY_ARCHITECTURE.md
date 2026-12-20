# Central identity architecture

This is an implementation record, not a claim that all 270 applications were runtime-verified.

## Audit

The previous design used Identity Platform tenants. `TenantAuthManager` set a per-app tenant and rejected a null tenant, so the same email received a different Firebase UID in each app.

Nine Firebase projects already exist: `android-apps-001` through `android-apps-009`, 30 apps each. No new project was created. Firebase's 30-app registration limit means all 270 Android packages cannot be registered in one Auth project. The shared UID therefore comes from signing in to `android-apps-001` with no Auth tenant. The other eight projects remain data projects.

Privileged cross-project writes stay server-side. A project-001 ID token is not authorization to write another project's Firestore directly.

## Target versus previous

| Concern | Previous | Now |
|---|---|---|
| Identity | Per-app Auth tenant | One Auth project, no tenant, one UID |
| App isolation | Tenant id | Permanent APP_ID checked server-side |
| Subscription | Tenant-scoped records | Same records, plus additive `examApps/{appId}/users/{uid}/subscription/current` |
| Authorization | Worker tenant check | Worker verifies token, APP_ID, and that app's entitlement |
| Existing users | Tenant session required | Legacy tenant login remains as fallback |

Purchasing one APP_ID does not unlock another. Client-supplied UIDs are ignored.

## What changed

- `cloudflare-worker/src/app-registry.json` and `functions/app-registry.json`: 270 APP_IDs.
- `cloudflare-worker/src/centralAuthorization.js`: token, APP_ID, entitlement, and payment guards.
- `cloudflare-worker/src/index.js`: `POST /api/authorize`. UID comes from the verified token.
- `functions/centralIdentity.js` and `functions/index.js`: per-app entitlement callables.
- `functions/tenantPayments.js`: central no-tenant tokens can create one app's order. Webhook replay still uses the existing idempotent transaction. Legacy tenant checks remain.
- `firestore.rules`: owner read/write under `examApps/{appId}/users/{uid}` except subscription documents, which clients cannot write. The empty duplicate rules function was removed.
- Android: `CentralIdentityAuthManager` uses a named FirebaseApp `central-identity` with `tenantId = null`. Email registration uses that app. Email login and password reset fall back to the legacy tenant auth without creating a user. Google fallback deletes a brand-new legacy user so a failed central Google sign-in does not mint a per-app account.
- `public/index.html`: the existing project-001 web auth explicitly clears `tenantId`.

No service-account key, payment secret, or Cloudflare secret was added.

## Not done

- Nothing was deployed. `.firebaserc` still points at `android-apps-009`; the worker default remains `android-apps-001`.
- All 270 apps were not installed, signed in, or purchase-tested. Registry uniqueness was checked. Runtime integration was not.
- Google Sign-In cannot be unified for every package. `android-apps-001/google-services.json` has an Android OAuth client only for AP DSC and no web client in that file. The public site already has a web client id, but packages that are not registered in project 001 cannot exchange a Google ID token there. Email/password can share the UID. Do not invent OAuth clients.
- `app/firebase-configs/android-apps-003/google-services.json` was already missing. It was not fabricated.
- Existing tenant users keep their old UID until they register on the central project. Local progress stays with the UID that created it. This change does not merge UIDs and does not delete old documents.
- Admin UI still calls the existing per-app subscription function. New admin callables are `adminGetUserEntitlements` and `adminSetAppEntitlement`. One call changes one APP_ID.

## Migration and rollback

Run `node scripts/migrate-central-identity.mjs`. It is dry-run only. It does not connect to Firebase and does not delete anything. `--apply` is refused.

When a controlled copy is approved, merge — do not move or delete — each verified legacy subscription into `examApps/{appId}/users/{uid}/subscription/current` for that APP_ID only. Keep `apps/{appId}/users/{uid}`, `users/{appId}__{uid}`, `subscriptions`, and `entitlements`.

Rollback is to stop calling `/api/authorize` and the new callables. Old documents and tenant login fallback remain.

## Tests

Node tests that passed in this workspace:

- `cloudflare-worker`: 25 passed, 0 failed (`centralAuthorization.test.mjs`, `upload.test.mjs`).
- `functions`: 12 passed, 0 failed (`centralIdentity.test.js`, `tenantPayments.test.js`).
- `node scripts/migrate-central-identity.mjs` printed a 270-app dry-run and made no Firebase writes.

These tests do not prove device login, payment capture, or all 270 apps. Android `TenantAuthIsolationTest` was updated for the null-tenant contract. Gradle was not run.
