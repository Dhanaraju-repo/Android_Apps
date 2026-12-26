# Central identity architecture

This is an implementation record, not a claim that all 264 applications were runtime-verified.

## Audit

The previous design used Identity Platform tenants. `TenantAuthManager` set a per-app tenant and rejected a null tenant, so the same email received a different Firebase UID in each app.

Exactly 264 official apps are mapped across the nine existing projects `android-apps-001` through `android-apps-009` (30, 29, 30, 25, then 30 apps in each of projects 005–009). `android-apps-001` remains the central identity project. Each app also retains its assigned Firebase project and Auth tenant in the authoritative app registry; the Worker must not treat every app token as a project-001 token. A shared central login is represented by a project-001 token with no Auth tenant. Legacy tenant tokens must match the app's mapped project and tenant.

Privileged cross-project writes stay server-side. A project-001 ID token is not authorization to write another project's Firestore directly.

## Target versus previous

| Concern | Previous | Now |
|---|---|---|
| Identity | Per-app Auth tenant | Central project-001 login remains available; app-mapped tenant login remains compatible |
| App isolation | Tenant id | Canonical APP_ID, Firebase project, and tenant checked server-side |
| Subscription | Tenant-scoped records | Entitlement bound to UID, APP_ID, mapped project, tenant, status, and expiry |
| Authorization | Worker tenant check | Worker verifies token, app mapping, tenant/project claims, and entitlement |
| Existing users | Tenant session required | Legacy tenant login remains as fallback |

Purchasing one APP_ID does not unlock another. Client-supplied UIDs are ignored.

## What changed

- `cloudflare-worker/src/app-registry.json`: 264 canonical app IDs with package, Firebase project, tenant, and legacy-ID mappings, cross-checked against the official CSV and Android app registry.
- `cloudflare-worker/src/centralAuthorization.js`: canonical/legacy app-ID resolution, app token binding, and subscription-record validation.
- `cloudflare-worker/src/index.js`: project-aware Firebase token verification, tenant-bound admin authorization, app-scoped private PDF access, and `POST /api/authorize`.
- `functions/centralIdentity.js` and `functions/index.js`: per-app entitlement callables.
- `functions/tenantPayments.js`: central no-tenant tokens can create one app's order. Webhook replay still uses the existing idempotent transaction. Legacy tenant checks remain.
- `firestore.rules`: owner read/write under `examApps/{appId}/users/{uid}` except subscription documents, which clients cannot write. The empty duplicate rules function was removed.
- Android: `CentralIdentityAuthManager` uses a named FirebaseApp `central-identity` with `tenantId = null`. Email registration uses that app. Email login and password reset fall back to the legacy tenant auth without creating a user. Google fallback deletes a brand-new legacy user so a failed central Google sign-in does not mint a per-app account.
- `public/index.html`: the existing project-001 web auth explicitly clears `tenantId`.

No service-account key, payment secret, or Cloudflare secret was added.

## Not done

- Nothing was deployed. `.firebaserc` still points at `android-apps-009`; `android-apps-001` remains the central identity project.
- Not all 264 apps were installed, signed in, or purchase-tested. Repository mapping consistency is tested; live runtime integration is not.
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

- `cloudflare-worker`: 19 passed, 0 failed (registry consistency, all nine project mappings, token/project/tenant validation, admin authorization, subscription binding, private PDFs, and legacy aliases).
- `functions`: 12 passed, 0 failed (`centralIdentity.test.js`, `tenantPayments.test.js`).
- `node scripts/migrate-central-identity.mjs` printed a 270-app dry-run and made no Firebase writes.

These tests do not prove device login, payment capture, or all 270 apps. Android `TenantAuthIsolationTest` was updated for the null-tenant contract. Gradle was not run.
