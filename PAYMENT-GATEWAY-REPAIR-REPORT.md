# Payment Gateway Repair Report

**Project:** `android-apps-001`
**Scope:** local source repair and read-only production verification
**Result:** code changes and offline tests completed; sandbox validation, IAM cutover, and deployment blocked

## 1. Problems discovered

- The deployed Firebase Functions source contained Razorpay order creation, signature verification, webhooks, and subscription entitlements, but no Cashfree integration or Cashfree secret bindings.
- Razorpay payment activation set a new subscription expiry from the current time, which could discard remaining paid time on a renewal.
- Razorpay webhook replays were idempotent at the Firestore payment transaction, but the webhook still called the provider again for already-processed deliveries. Failed events were silently ignored.
- The local Express/Android demo is separate from the deployed Firebase backend. It has no Firebase tenant authentication, persistent entitlement fulfillment, or production deployment configuration and must not be used as a production entitlement service.
- The configured Razorpay key ID (Secret Manager version 3) and `CASHFREE_ENV` (version 1) classify as **production**. Values were classified in memory only; values were not printed, logged, copied to source, or included here. No provider API requests or payments were made.
- An attempt to access a secret as the Compute runtime identity failed because the active local identity could not mint an impersonated access token. Runtime secret access remains unverified.
- This workspace had no Firebase Functions source, Firebase project config, Android Firebase config, web/PWA source, or Cloudflare Worker source. The deployed Firebase source was recovered from the project source archive; the Android sample is not wired to the deployed callable API.
- The local Firebase Admin module-load check is blocked by a stale `GOOGLE_APPLICATION_CREDENTIALS` path pointing to a missing local file. This is a local credential setup issue, not a Functions source syntax error.

## 2. Problems fixed in source

- Added Cashfree order creation using a server-derived subscription plan amount, authenticated tenant/app/user scope, validated customer fields, Cashfree sandbox/production endpoint selection, idempotency header, and Firestore order records.
- Added Cashfree verification which checks the Cashfree order and successful payment against the stored order ID, amount, and currency before calling the shared entitlement activation transaction.
- Added Cashfree webhook handling with raw-body HMAC-SHA256 signature validation, payment-status confirmation against Cashfree's API, scoped order lookup, and idempotent Firestore fulfillment. Failed and user-dropped events do not grant entitlements.
- Added explicit Cashfree secret references and selected a dedicated Cashfree runtime identity in the function definitions. That identity and its permissions have **not** been created or granted; the new endpoints are not deployable until that IAM prerequisite is completed.
- Updated shared entitlement activation to extend an unexpired subscription from its current expiry, while starting an expired subscription immediately. Existing transaction records prevent duplicate activation/extension.
- Added explicit provider markers to new Razorpay orders, early handling for repeated Razorpay webhooks, and acknowledgement of failed Razorpay payment events without fulfillment.
- Separated `CASHFREE_ENV` selection from the local demo's `PAYMENT_MODE`, and documented that the Android/Express demo is not production wired.

These are source changes only. They do not prove the live payment configuration, Firebase project, or merchant dashboard is correctly configured.

## 3. Files changed

- `functions/index.js`
- `functions/tenantPayments.js`
- `functions/paymentProviders.js`
- `functions/paymentProviders.test.js`
- `functions/tenantPayments.test.js`
- `functions/package.json`
- `firebase.json`
- `backend/src/server.js`
- `backend/src/validation.js`
- `backend/src/validation.test.js`
- `backend/.env.example`
- `README.md`
- `IAM-SECURITY-AUDIT-android-apps-001.md` (adds the follow-up verification status)

The `functions/` source tree was restored locally from the deployed Gen 2 source archive before editing. The archive and deployed production functions were not changed.

## 4. IAM permissions changed

**None.** No IAM policy or role was changed, and no existing Editor binding was removed. The Compute and App Engine default runtime identities remain unchanged. IAM changes are deferred until sandbox validation and a staged runtime migration can be performed.

### Exact Cashfree IAM prerequisite for a later approved deployment

The source assigns the three Cashfree functions to:

`fn-cashfree-payment-runtime@android-apps-001.iam.gserviceaccount.com`

That account does not exist yet. The least-privilege implementation requires:

1. Create that service account in `android-apps-001`.
2. Grant it the reviewed Firestore document role (`runtimeFirestoreEntities` proposed in [the IAM audit](C:/Android_Apps/Android_Apps/IAM-SECURITY-AUDIT-android-apps-001.md)), after verifying the role is supported and sufficient.
3. Grant `roles/secretmanager.secretAccessor` on only `CASHFREE_APP_ID`, `CASHFREE_SECRET_KEY`, and `CASHFREE_ENV`.
4. Grant the deployment identity `iam.serviceAccounts.actAs` for this account if it does not already have it.
5. Deploy only the Cashfree functions to a sandbox-capable staging target, verify runtime identity/secret references and behavior, and retain the existing Editor bindings until validation succeeds.

No commands for these grants were executed. The remaining dedicated runtime identities and staged Editor-removal plan are in the linked IAM audit.

## 5. Service accounts created or updated

**None.** The source refers to the planned Cashfree runtime account above. No service account was created, modified, disabled, or deleted. The source change cannot be deployed successfully until the referenced account exists and has the reviewed grants.

## 6. Secret references configured

The local Firebase source now declares references to the existing secret names:

- `CASHFREE_APP_ID`
- `CASHFREE_SECRET_KEY`
- `CASHFREE_ENV`

These are source declarations, not deployed Secret Manager bindings. The current inventory showed enabled version 1 for each of these Cashfree secrets; no versions were created, enabled, disabled, rotated, or destroyed. The Firebase Functions parameter API in this source binds the secret by name/latest enabled version; an explicit version pin for the new Cashfree functions has **not** been configured or verified.

Existing Razorpay references and deployed version 3 bindings were not changed in cloud. No secret payloads were included in logs, reports, or source.

## 7. Razorpay test results

**Offline tests passed; live sandbox tests not run.**

- Order creation returns the public Key ID and does not return the Key Secret: passed with a mocked provider.
- Invalid payment signature is rejected before provider lookup: passed.
- Duplicate webhook delivery does not repeat provider lookup or fulfillment: passed with a mocked provider/Firestore store.
- Existing backend HMAC/input tests: passed.
- Provider sandbox order/payment, live webhook delivery, and production entitlement behavior: not tested. The currently configured key mode is production, so calling the provider would not be a sandbox test.

## 8. Cashfree test results

**Offline tests passed; live sandbox tests not run.**

- Sandbox endpoint selection and production endpoint selection: passed using isolated unit tests.
- Order creation, expected amount/currency, and customer validation: passed with mocked HTTP.
- Status verification, amount/currency mismatch rejection, and pending-payment no-fulfillment behavior: passed with mocked HTTP.
- Raw-body signature verification and invalid-signature rejection: passed.
- Duplicate verification/webhook handling, user isolation, and failed/user-dropped no-fulfillment handling: passed using a mock Firestore store.
- No request was sent to Cashfree. Current `CASHFREE_ENV` classifies as production; sandbox credentials/mode were not available for a real sandbox check.

## 9. Firebase deployment results

**Not deployed.** No Firebase Function, Cloud Run service, IAM binding, or runtime identity was changed remotely. The account's configured provider modes are production, the Cashfree runtime service account/grants are missing, and this workspace has no Android Firebase config or deployed client source to verify compatibility. A production deployment without sandbox validation would risk existing payment and customer behavior.

The Firebase CLI read-only function inventory still reports the existing 23 deployed functions. Firebase Admin module loading from this local shell could not be completed because its configured local credentials file is missing. JavaScript syntax checks and the targeted payment function tests passed.

## 10. Subscription verification results

- In-memory Firestore transaction tests verified that both providers use the same verified-payment activation path, preserve tenant/app/user scope, reject unpaid or mismatched payments, and extend a current subscription from its existing expiry.
- Duplicate test payments do not extend entitlement twice.
- Production Firestore data, Firebase Auth claims, subscription expiry jobs, paid renewals, content/admin functions, and entitlement isolation were not exercised against the live project.

## 11. Validation summary and remaining blockers

Commands/results:

- `npm --prefix functions test`: **19 passed, 0 failed**.
- `node --test` in `backend/`: **5 passed, 0 failed**.
- JavaScript syntax checks and `firebase.json` parsing: **passed**.
- Firebase function source module-load check: **blocked** by the missing local ADC file described above.
- Functions deployment, IAM runtime access, provider sandbox API calls, and production Firestore validation: **not run**.
- `npm audit --omit=dev --audit-level=high` reported 9 moderate transitive `uuid` advisories in the existing Firebase Admin dependency tree; no dependency upgrade was made because the suggested forced remediation would make a breaking Firebase Admin upgrade.

Before any deployment:

1. Configure valid Razorpay and Cashfree sandbox credentials/modes in the existing secret system without rotating or overwriting production credentials.
2. Create and grant the dedicated Cashfree runtime identity as described above; independently test secret access without printing values.
3. Decide and configure an explicit Cashfree secret-version binding strategy.
4. Restore the Android app's intended Firebase configuration and connect its authenticated client to the deployed callable Functions; the included Android demo currently calls only the local Express API.
5. Validate webhook endpoint registration in the Cashfree sandbox dashboard and run provider sandbox orders/webhooks; never use real-money transactions.
6. Canary-deploy only after the above checks, then verify existing Razorpay, subscription, admin, Auth, Firestore, storage, and publishing flows.
7. Migrate remaining runtimes and remove the two runtime Editor grants only after their replacements are exercised and monitored. Do not remove the Cloud Services default account's Editor grant under the existing plan.

## 12. Rollback

No cloud changes were made, so no remote rollback is required. Keep the currently deployed revisions and IAM policies as-is until the blockers above are cleared.

For local source changes after they have been committed, use a normal revert of the repair commit:

```powershell
git -C C:\Android_Apps\ revert <repair-commit>
```

If a later staged IAM rollout is performed and must be rolled back, first redeploy the last known-good source/runtime identity, then remove only the grants that were added to the new Cashfree identity:

```powershell
gcloud secrets remove-iam-policy-binding CASHFREE_APP_ID --project=android-apps-001 --member=serviceAccount:fn-cashfree-payment-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding CASHFREE_SECRET_KEY --project=android-apps-001 --member=serviceAccount:fn-cashfree-payment-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud secrets remove-iam-policy-binding CASHFREE_ENV --project=android-apps-001 --member=serviceAccount:fn-cashfree-payment-runtime@android-apps-001.iam.gserviceaccount.com --role=roles/secretmanager.secretAccessor
gcloud projects remove-iam-policy-binding android-apps-001 --member=serviceAccount:fn-cashfree-payment-runtime@android-apps-001.iam.gserviceaccount.com --role=projects/android-apps-001/roles/runtimeFirestoreEntities
```

Those are conditional rollback commands only; they were not run. Never delete the service account, secrets, or secret versions as part of rollback. Do not remove any existing Editor binding as a rollback or cleanup shortcut.
