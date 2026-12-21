import csv
import json
import os
import re
import tempfile
from collections import Counter
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from google.auth.exceptions import GoogleAuthError
from google.auth.transport.requests import Request
from google.oauth2.credentials import Credentials
from google_auth_oauthlib.flow import InstalledAppFlow
from googleapiclient.discovery import build
from googleapiclient.errors import HttpError


ROOT = Path(__file__).resolve().parent
CLIENT_FILE = Path(
    os.environ.get(
        "ADMOB_OAUTH_CLIENT_FILE",
        str(ROOT / "secure-config" / "admob-oauth-client.json"),
    )
)
TOKEN_DIRECTORY = (
    Path(os.environ.get("LOCALAPPDATA", str(Path.home())))
    / "LearningAcademyAdMob"
)
READONLY_TOKEN_FILE = TOKEN_DIRECTORY / "admob-readonly-token.json"
MONETIZATION_TOKEN_FILE = TOKEN_DIRECTORY / "admob-monetization-token.json"
REGISTRY_FILE = ROOT / "app" / "src" / "main" / "assets" / "apps_config.json"
READONLY_SCOPE = "https://www.googleapis.com/auth/admob.readonly"
MONETIZATION_SCOPE = "https://www.googleapis.com/auth/admob.monetization"
SCOPES = [READONLY_SCOPE, MONETIZATION_SCOPE]
EXPECTED_PUBLISHER_ID = "pub-3955274649048436"
EXPECTED_APPSC_APP_ID = "ca-app-pub-3955274649048436~5487222121"
EXPECTED_APPSC_AD_UNIT_IDS = {
    "ca-app-pub-3955274649048436/1376586720",
    "ca-app-pub-3955274649048436/2846773035",
    "ca-app-pub-3955274649048436/3365647784",
}
EXPECTED_APP_COUNT = 270
EMAIL_LOGIN_HINT = "sobhadhanaraju1@gmail.com"
NIA_PATTERN = re.compile(r"\bnia\b", re.IGNORECASE)


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


def validate_registry() -> list[dict[str, Any]]:
    apps = json.loads(REGISTRY_FILE.read_text(encoding="utf-8"))
    if not isinstance(apps, list) or len(apps) != EXPECTED_APP_COUNT:
        raise ValueError("Authoritative registry does not contain exactly 270 apps.")
    for field in ("id", "name", "package"):
        values = [app.get(field) for app in apps]
        if any(not isinstance(value, str) or not value.strip() for value in values):
            raise ValueError(f"Registry contains missing {field} values.")
        if len(set(values)) != EXPECTED_APP_COUNT:
            raise ValueError(f"Registry contains duplicate {field} values.")
    return apps


def fetch_credentials() -> Credentials:
    if not CLIENT_FILE.is_file():
        raise FileNotFoundError("OAuth client file is not available.")
    if MONETIZATION_TOKEN_FILE.exists():
        raise FileExistsError(
            "A separate monetization token already exists; it was not overwritten."
        )

    flow = InstalledAppFlow.from_client_secrets_file(str(CLIENT_FILE), SCOPES)
    print("Opening Google's OAuth account chooser for the requested account.")
    credentials = flow.run_local_server(
        port=0,
        open_browser=True,
        prompt="select_account consent",
        login_hint=EMAIL_LOGIN_HINT,
        authorization_prompt_message="",
        success_message=(
            "Authorization complete. The AdMob account will now be verified."
        ),
    )
    granted_scopes = getattr(credentials, "granted_scopes", None)
    if granted_scopes is None:
        granted_scopes = credentials.scopes
    if set(granted_scopes or []) != set(SCOPES):
        raise GoogleAuthError(
            "Google did not grant exactly the requested AdMob scopes."
        )
    if not credentials.refresh_token:
        raise GoogleAuthError(
            "Google did not return a refresh token; the existing token was not changed."
        )
    return credentials


def list_all(resource: Any, response_key: str, **kwargs: Any) -> tuple[list[dict[str, Any]], int]:
    records: list[dict[str, Any]] = []
    page_token = None
    pages = 0
    while True:
        params = dict(kwargs, pageSize=100)
        if page_token:
            params["pageToken"] = page_token
        response = resource.list(**params).execute()
        pages += 1
        records.extend(response.get(response_key, []))
        page_token = response.get("nextPageToken")
        if not page_token:
            return records, pages


def save_new_token(credentials: Credentials) -> None:
    TOKEN_DIRECTORY.mkdir(parents=True, exist_ok=True)
    descriptor, temporary_name = tempfile.mkstemp(
        prefix=".admob-monetization-", suffix=".tmp", dir=TOKEN_DIRECTORY
    )
    temporary_path = Path(temporary_name)
    try:
        with os.fdopen(descriptor, "w", encoding="utf-8") as stream:
            stream.write(credentials.to_json())
            stream.flush()
            os.fsync(stream.fileno())
        os.link(temporary_path, MONETIZATION_TOKEN_FILE)
    finally:
        if temporary_path.exists():
            temporary_path.unlink()


def app_display_name(app: dict[str, Any]) -> str:
    return (
        app.get("manualAppInfo", {}).get("displayName")
        or app.get("linkedAppInfo", {}).get("displayName")
        or ""
    )


def app_package(app: dict[str, Any]) -> str:
    return app.get("linkedAppInfo", {}).get("appStoreId", "") or ""


def http_error(error: HttpError, stage: str) -> dict[str, Any]:
    status = getattr(error.resp, "status", None)
    message = "AdMob API request failed."
    reason = f"HTTP {status}" if status else "HTTP error"
    try:
        payload = json.loads(error.content.decode("utf-8", errors="replace"))
        detail = payload.get("error", {})
        message = detail.get("message", message)
        reason = detail.get("status", reason)
    except (AttributeError, UnicodeError, json.JSONDecodeError, TypeError):
        message = "AdMob API returned an error whose details could not be decoded."
    return {
        "stage": stage,
        "httpStatus": status,
        "reason": reason,
        "message": message,
    }


def write_csv(path: Path, fields: list[str], rows: list[dict[str, Any]]) -> None:
    with path.open("w", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


def produce_reports(data: dict[str, Any]) -> None:
    inventory = data["inventory"]
    (ROOT / "admob_270_apps_master_inventory.json").write_text(
        json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )

    columns = [
        "registry_id",
        "app_display_name",
        "package_name",
        "platform",
        "registration_status",
        "existing_admob_app_id",
        "remote_display_name",
        "remote_package_name",
        "proposed_registration",
        "package_sent_to_admob",
        "plan_status",
    ]
    rows = [
        {
            "registry_id": item["registryId"],
            "app_display_name": item["displayName"],
            "package_name": item["packageName"],
            "platform": item["platform"],
            "registration_status": item["registrationStatus"],
            "existing_admob_app_id": item["admobAppId"],
            "remote_display_name": item["remoteDisplayName"],
            "remote_package_name": item["remotePackageName"],
            "proposed_registration": item["proposedRegistration"],
            "package_sent_to_admob": item["packageSentToAdMob"],
            "plan_status": item["planStatus"],
        }
        for item in inventory
    ]
    write_csv(ROOT / "admob_270_apps_master_inventory.csv", columns, rows)

    registered = [row for row in rows if row["registration_status"] == "REGISTERED"]
    write_csv(ROOT / "admob_registered_apps.csv", columns, registered)

    missing = [
        row for row in rows if row["registration_status"] == "NOT_REGISTERED"
    ]
    write_csv(ROOT / "admob_missing_apps.csv", columns, missing)

    write_csv(
        ROOT / "admob_creation_results.csv",
        [
            "registry_id",
            "app_display_name",
            "package_name",
            "result",
            "admob_app_id",
            "note",
        ],
        [
            {
                "registry_id": row["registry_id"],
                "app_display_name": row["app_display_name"],
                "package_name": row["package_name"],
                "result": "NOT_ATTEMPTED_APPROVAL_REQUIRED",
                "admob_app_id": "",
                "note": "Creation is gated on explicit user approval.",
            }
            for row in missing
        ],
    )
    write_csv(
        ROOT / "admob_creation_errors.csv",
        ["registry_id", "app_display_name", "package_name", "http_status", "reason", "message"],
        [],
    )

    units = data["existingAdUnits"]
    lines = [
        "# AdMob 270-app registration dry run",
        "",
        f"- Generated (UTC): {data['generatedAt']}",
        f"- Authoritative registry: `{data['registryPath']}`",
        f"- Registry count: {data['registryCount']} (required: 270)",
        f"- Unique app identities: {data['uniqueIdentityCount']}",
        f"- Unique package names: {data['uniquePackageCount']}",
        f"- AdMob publisher account verified: {data['publisherAccountVerified']}",
        f"- Existing remote apps: {len(data['remoteApps'])}",
        f"- Registered registry identities: {len(registered)}",
        f"- Missing registry identities: {len(missing)}",
        f"- Extra remote apps: {len(data['extraRemoteApps'])}",
        f"- Duplicate remote App IDs: {len(data['duplicateRemoteAppIds'])}",
        "",
        "## Existing APPSC Group 2 registration",
        "",
        f"- Preserved App ID: `{EXPECTED_APPSC_APP_ID}`",
        f"- Existing Ad Units returned: {len(units)}",
    ]
    for unit in units:
        lines.append(
            f"- `{unit['adUnitId']}` — {unit.get('displayName', '')} "
            f"({unit.get('adFormat', 'format unavailable')})"
        )
    lines.extend(
        [
            "",
            "## Creation dry-run",
            "",
            f"- Apps in proposed plan: {len(missing)}",
            "- Proposed type: manual/unpublished Android app.",
            "- Proposed request body per app: `{ \"platform\": \"ANDROID\", "
            "\"manualAppInfo\": { \"displayName\": \"<registry name>\" } }`.",
            "- These apps are proposed as unpublished/manual, not publicly listed.",
            "- The `v1beta` create schema does not accept a package name for a "
            "manual app. Package names are retained in the plan for local identity "
            "mapping; they are not sent as store IDs or falsely represented as "
            "verified by AdMob.",
            "- API creation is documented as limited access. A 403 must stop the "
            "operation; no workaround or unofficial automation is permitted.",
            "- No create request was sent. Every result is "
            "`NOT_ATTEMPTED_APPROVAL_REQUIRED`.",
            "",
            "## Validation",
            "",
            f"- NIA Inspector in authoritative registry: {data['niaRegistryMatches']}",
            f"- API calls were read-only: {data['readOnlyApiCalls']}",
            f"- API errors during inventory: {len(data['errors'])}",
            "",
        ]
    )
    if data["errors"]:
        lines.extend(["### Errors", ""])
        for error in data["errors"]:
            code = (
                f"HTTP {error['httpStatus']}"
                if error.get("httpStatus")
                else error.get("reason", "Error")
            )
            lines.append(f"- {error['stage']}: {code} — {error['message']}")
    else:
        lines.append("No API errors.")
    lines.extend(
        [
            "",
            "**Awaiting explicit approval before any app creation. No Ad Units, "
            "Firebase configuration, Android source, or existing AdMob records "
            "were modified.**",
            "",
        ]
    )
    (ROOT / "admob_registration_report.md").write_text(
        "\n".join(lines), encoding="utf-8"
    )


def run() -> int:
    registry = validate_registry()
    registry_by_id = {app["id"]: app for app in registry}
    existing_readonly_token = READONLY_TOKEN_FILE.is_file()
    data: dict[str, Any] = {
        "generatedAt": utc_now(),
        "registryPath": REGISTRY_FILE.relative_to(ROOT).as_posix(),
        "registryCount": len(registry),
        "uniqueIdentityCount": len({app["id"] for app in registry}),
        "uniquePackageCount": len({app["package"] for app in registry}),
        "oauthScopes": SCOPES,
        "readOnlyTokenPreserved": existing_readonly_token,
        "monetizationTokenSaved": False,
        "publisherAccountVerified": False,
        "remoteApps": [],
        "existingAdUnits": [],
        "inventory": [],
        "extraRemoteApps": [],
        "duplicateRemoteAppIds": [],
        "apiRequests": [],
        "errors": [],
        "readOnlyApiCalls": True,
        "niaRegistryMatches": [
            app["id"]
            for app in registry
            if NIA_PATTERN.search(
                f"{app['id']} {app['name']} {app['package']}"
            )
        ],
    }

    try:
        credentials = fetch_credentials()
        service_v1 = build("admob", "v1", credentials=credentials, cache_discovery=False)
        accounts_request = {
            "method": "GET",
            "endpoint": "https://admob.googleapis.com/v1/accounts",
            "responseCollection": "account",
            "pages": 0,
        }
        data["apiRequests"].append(accounts_request)
        accounts, account_pages = list_all(service_v1.accounts(), "account")
        accounts_request["pages"] = account_pages

        target_account = next(
            (
                account
                for account in accounts
                if account.get("publisherId") == EXPECTED_PUBLISHER_ID
            ),
            None,
        )
        if target_account is None:
            raise ValueError(
                "The newly authorized credentials did not return the existing publisher account."
            )
        data["publisherAccountVerified"] = True
        parent = target_account["name"]

        apps_request = {
            "method": "GET",
            "endpoint": f"https://admob.googleapis.com/v1/{parent}/apps",
            "responseCollection": "apps",
            "pages": 0,
        }
        data["apiRequests"].append(apps_request)
        remote_apps, app_pages = list_all(
            service_v1.accounts().apps(), "apps", parent=parent
        )
        apps_request["pages"] = app_pages
        data["remoteApps"] = remote_apps

        units_request = {
            "method": "GET",
            "endpoint": f"https://admob.googleapis.com/v1/{parent}/adUnits",
            "responseCollection": "adUnits",
            "pages": 0,
        }
        data["apiRequests"].append(units_request)
        ad_units, unit_pages = list_all(
            service_v1.accounts().adUnits(), "adUnits", parent=parent
        )
        units_request["pages"] = unit_pages
        data["existingAdUnits"] = ad_units

        appsc_remote = [
            app for app in remote_apps if app.get("appId") == EXPECTED_APPSC_APP_ID
        ]
        if len(appsc_remote) != 1:
            raise ValueError(
                "Existing APPSC Group 2 App ID was not found exactly once; "
                "the new token was not saved."
            )
        appsc_unit_ids = {
            unit.get("adUnitId")
            for unit in ad_units
            if unit.get("appId") == EXPECTED_APPSC_APP_ID
        }
        if appsc_unit_ids != EXPECTED_APPSC_AD_UNIT_IDS:
            raise ValueError(
                "The existing APPSC Group 2 Ad Unit inventory did not match the "
                "verified set; the new token was not saved."
            )

        for account in accounts:
            if account.get("publisherId") == EXPECTED_PUBLISHER_ID:
                data["account"] = {
                    "name": account.get("name"),
                    "publisherId": account.get("publisherId"),
                }
                break

        app_by_id: dict[str, list[dict[str, Any]]] = {}
        for app in remote_apps:
            app_by_id.setdefault(app.get("appId", ""), []).append(app)
        if any(len(group) > 1 for group in app_by_id.values()):
            data["duplicateRemoteAppIds"] = [
                app_id for app_id, group in app_by_id.items() if app_id and len(group) > 1
            ]

        matched_remote_ids: set[str] = set()
        inventory = []
        for identity in registry:
            matches = [
                app
                for app in remote_apps
                if app_package(app).casefold() == identity["package"].casefold()
            ]
            if not matches:
                matches = [
                    app
                    for app in remote_apps
                    if app.get("appId") == EXPECTED_APPSC_APP_ID
                    and identity["id"] == "andhra-pradesh-appsc-group-2"
                ]
            if not matches and identity["id"] == "andhra-pradesh-appsc-group-2":
                matches = [
                    app
                    for app in remote_apps
                    if app_display_name(app).casefold()
                    == identity["name"].casefold()
                ]

            if len(matches) == 1:
                remote = matches[0]
                matched_remote_ids.add(remote.get("appId", ""))
                status = "REGISTERED"
                app_id = remote.get("appId", "")
                remote_name = app_display_name(remote)
                remote_package = app_package(remote)
            elif len(matches) > 1:
                raise ValueError(
                    f"Ambiguous remote registration for registry identity {identity['id']}."
                )
            else:
                status = "NOT_REGISTERED"
                app_id = ""
                remote_name = ""
                remote_package = ""

            missing = status == "NOT_REGISTERED"
            inventory.append(
                {
                    "registryId": identity["id"],
                    "displayName": identity["name"],
                    "packageName": identity["package"],
                    "platform": "ANDROID",
                    "registrationStatus": status,
                    "admobAppId": app_id,
                    "remoteDisplayName": remote_name,
                    "remotePackageName": remote_package,
                    "proposedRegistration": (
                        "MANUAL_UNPUBLISHED_ANDROID" if missing else "EXISTING"
                    ),
                    "packageSentToAdMob": False,
                    "planStatus": (
                        "PENDING_EXPLICIT_APPROVAL"
                        if missing
                        else "NO_CREATION_REQUIRED"
                    ),
                    "proposedManualRequestBody": (
                        {
                            "platform": "ANDROID",
                            "manualAppInfo": {"displayName": identity["name"]},
                        }
                        if missing
                        else None
                    ),
                }
            )

        data["inventory"] = inventory
        data["extraRemoteApps"] = [
            {
                "appId": app.get("appId", ""),
                "displayName": app_display_name(app),
                "packageName": app_package(app),
            }
            for app in remote_apps
            if app.get("appId") not in matched_remote_ids
        ]

        save_new_token(credentials)
        data["monetizationTokenSaved"] = True
    except HttpError as error:
        data["errors"].append(http_error(error, "AdMob read-only verification"))
    except (GoogleAuthError, FileExistsError, FileNotFoundError, OSError, ValueError, json.JSONDecodeError) as error:
        data["errors"].append(
            {
                "stage": "OAuth or inventory verification",
                "httpStatus": None,
                "reason": type(error).__name__,
                "message": str(error),
            }
        )

    if not data["inventory"]:
        data["inventory"] = [
            {
                "registryId": identity["id"],
                "displayName": identity["name"],
                "packageName": identity["package"],
                "platform": "ANDROID",
                "registrationStatus": "NEEDS_VERIFICATION",
                "admobAppId": "",
                "remoteDisplayName": "",
                "remotePackageName": "",
                "proposedRegistration": "MANUAL_UNPUBLISHED_ANDROID",
                "packageSentToAdMob": False,
                "planStatus": "NOT_READY_VERIFICATION_FAILED",
                "proposedManualRequestBody": {
                    "platform": "ANDROID",
                    "manualAppInfo": {"displayName": identity["name"]},
                },
            }
            for identity in registry
        ]

    produce_reports(data)
    status_counts = Counter(
        item["registrationStatus"] for item in data["inventory"]
    )
    print(
        "Dry run complete: "
        f"identities={len(data['inventory'])}, "
        f"registered={status_counts['REGISTERED']}, "
        f"missing={status_counts['NOT_REGISTERED']}, "
        f"extra_remote={len(data['extraRemoteApps'])}, "
        f"creation_requests=0."
    )
    return 1 if data["errors"] else 0


if __name__ == "__main__":
    try:
        raise SystemExit(run())
    except Exception as error:
        print(
            f"Dry run failed ({type(error).__name__}); credential values were not printed."
        )
        raise SystemExit(2)
