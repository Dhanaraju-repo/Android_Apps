# AdMob 270-app registration report

- Updated (UTC): 2026-12-21T09:16:48.019582+00:00
- Publisher account: `pub-3955274649048436`
- Authoritative registry: `app/src/main/assets/apps_config.json`
- Registry identities: 270 (required: 270)
- Registered identities: 1
- Not registered: 269
- Needs manual verification: 0
- Creation requests attempted: 1
- POST requests sent: 1
- Stop condition: HTTP_403

## Protected APPSC Group 2 configuration

- App ID: `ca-app-pub-3955274649048436~5487222121`
- Existing Ad Units preserved:
  - `ca-app-pub-3955274649048436/1376586720`
  - `ca-app-pub-3955274649048436/2846773035`
  - `ca-app-pub-3955274649048436/3365647784`

## Batch progress

- Batch 1: attempted=1, created=0, failed=1, skipped_existing=0, remaining=269.

## API access

- Endpoint: `POST /v1beta/accounts/{account}/apps`.
- Registration type: manual/unpublished Android app.
- Package names remain in the local registry mapping; the API manual-app request does not accept package names.
- No Ad Units were created.

## Errors

- andhra-pradesh-ap-tet (batch 1): PERMISSION_DENIED — The caller does not have permission Stop condition: HTTP_403.

Unattempted apps remain pending approval; the process stops on the first API, identity, duplicate, or response-validation issue.
