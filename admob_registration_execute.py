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
from googleapiclient.discovery import build
from googleapiclient.errors import HttpError


ROOT = Path(__file__).resolve().parent
REGISTRY_FILE = ROOT / "app" / "src" / "main" / "assets" / "apps_config.json"
MASTER_JSON = ROOT / "admob_270_apps_master_inventory.json"
MASTER_CSV = ROOT / "admob_270_apps_master_inventory.csv"
REGISTERED_CSV = ROOT / "admob_registered_apps.csv"
MISSING_CSV = ROOT / "admob_missing_apps.csv"
RESULTS_CSV = ROOT / "admob_creation_results.csv"
ERRORS_CSV = ROOT / "admob_creation_errors.csv"
REPORT_FILE = ROOT / "admob_registration_report.md"
TOKEN_FILE = (
    Path(os.environ.get("LOCALAPPDATA", str(Path.home())))
    / "LearningAcademyAdMob"
    / "admob-monetization-token.json"
)

READONLY_SCOPE = "https://www.googleapis.com/auth/admob.readonly"
MONETIZATION_SCOPE = "https://www.googleapis.com/auth/admob.monetization"
SCOPES = {READONLY_SCOPE, MONETIZATION_SCOPE}
PUBLISHER_ID = "pub-3955274649048436"
ACCOUNT_NAME = f"accounts/{PUBLISHER_ID}"
APPSC_APP_ID = "ca-app-pub-3955274649048436~5487222121"
APPSC_AD_UNIT_IDS = {
    "ca-app-pub-3955274649048436/1376586720",
    "ca-app-pub-3955274649048436/2846773035",
    "ca-app-pub-3955274649048436/3365647784",
}
BATCH_SIZES = [25, 25, 50, 50, 50, 50, 19]
EXPECTED_TOTAL = 270
APP_ID_PATTERN = re.compile(r"^ca-app-pub-(\d+)~(\d+)$")

MASTER_FIELDS = [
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
    "registration_timestamp",
    "batch_number",
]
RESULT_FIELDS = [
    "registry_id",
    "app_display_name",
    "package_name",
    "result",
    "admob_app_id",
    "registration_timestamp",
    "batch_number",
    "note",
]
ERROR_FIELDS = [
    "registry_id",
    "app_display_name",
    "package_name",
    "batch_number",
    "http_status",
    "reason",
    "message",
    "stop_condition",
]


def now_utc() -> str:
    return datetime.now(timezone.utc).isoformat()


def normalize_name(value: str) -> str:
    return " ".join(value.casefold().split())


def atomic_write(path: Path, content: str) -> None:
    descriptor, temporary_name = tempfile.mkstemp(
        prefix=f".{path.stem}-", suffix=".tmp", dir=path.parent
    )
    temporary_path = Path(temporary_name)
    try:
        with os.fdopen(descriptor, "w", encoding="utf-8", newline="") as stream:
            stream.write(content)
            stream.flush()
            os.fsync(stream.fileno())
        os.replace(temporary_path, path)
    finally:
        if temporary_path.exists():
            temporary_path.unlink()


def write_csv(path: Path, fields: list[str], rows: list[dict[str, Any]]) -> None:
    from io import StringIO

    buffer = StringIO(newline="")
    writer = csv.DictWriter(buffer, fieldnames=fields)
    writer.writeheader()
    writer.writerows(rows)
    atomic_write(path, buffer.getvalue())


def list_all(resource: Any, response_key: str, **kwargs: Any) -> tuple[list[dict[str, Any]], int]:
    records: list[dict[str, Any]] = []
    page_token = None
    page_count = 0
    while True:
        params = dict(kwargs, pageSize=100)
        if page_token:
            params["pageToken"] = page_token
        response = resource.list(**params).execute()
        page_count += 1
        records.extend(response.get(response_key, []))
        page_token = response.get("nextPageToken")
        if not page_token:
            return records, page_count


def get_remote_apps(service: Any) -> list[dict[str, Any]]:
    accounts, _ = list_all(service.accounts(), "account")
    matching_accounts = [
        item for item in accounts if item.get("publisherId") == PUBLISHER_ID
    ]
    if len(matching_accounts) != 1:
        raise RuntimeError(
            "The expected AdMob publisher account is missing or ambiguous."
        )
    account = matching_accounts[0]
    if account.get("name") != ACCOUNT_NAME:
        raise RuntimeError("The selected AdMob publisher account changed.")
    apps, _ = list_all(service.accounts().apps(), "apps", parent=ACCOUNT_NAME)
    for app in apps:
        app["accountName"] = ACCOUNT_NAME
        app["publisherId"] = PUBLISHER_ID
    return apps


def get_remote_ad_units(service: Any) -> list[dict[str, Any]]:
    units, _ = list_all(
        service.accounts().adUnits(), "adUnits", parent=ACCOUNT_NAME
    )
    return units


def app_display_name(app: dict[str, Any]) -> str:
    return (
        app.get("manualAppInfo", {}).get("displayName")
        or app.get("linkedAppInfo", {}).get("displayName")
        or ""
    )


def app_package(app: dict[str, Any]) -> str:
    return app.get("linkedAppInfo", {}).get("appStoreId", "") or ""


def match_remote(identity: dict[str, Any], remote_apps: list[dict[str, Any]]) -> list[dict[str, Any]]:
    package_matches = [
        app
        for app in remote_apps
        if app_package(app)
        and app_package(app).casefold() == identity["package"].casefold()
    ]
    name_matches = [
        app
        for app in remote_apps
        if normalize_name(app_display_name(app))
        == normalize_name(identity["name"])
    ]
    combined = {app.get("appId", app.get("name", "")): app for app in package_matches + name_matches}
    return list(combined.values())


def make_result_record(
    identity: dict[str, Any],
    result: str,
    app_id: str = "",
    registered_at: str = "",
    batch_number: int = 0,
    note: str = "",
) -> dict[str, Any]:
    return {
        "registry_id": identity["id"],
        "app_display_name": identity["name"],
        "package_name": identity["package"],
        "result": result,
        "admob_app_id": app_id,
        "registration_timestamp": registered_at,
        "batch_number": batch_number,
        "note": note,
    }


def error_record(
    identity: dict[str, Any],
    batch_number: int,
    status: Any,
    reason: str,
    message: str,
    stop_condition: str,
) -> dict[str, Any]:
    return {
        "registry_id": identity["id"],
        "app_display_name": identity["name"],
        "package_name": identity["package"],
        "batch_number": batch_number,
        "http_status": status or "",
        "reason": reason,
        "message": message,
        "stop_condition": stop_condition,
    }


def http_details(error: HttpError) -> tuple[int | None, str, str]:
    status = getattr(error.resp, "status", None)
    reason = f"HTTP {status}" if status else "HTTP error"
    message = "AdMob API request failed."
    try:
        payload = json.loads(error.content.decode("utf-8", errors="replace"))
        detail = payload.get("error", {})
        reason = detail.get("status", reason)
        message = detail.get("message", message)
    except (AttributeError, UnicodeError, json.JSONDecodeError, TypeError):
        message = "AdMob API error details could not be decoded."
    return status, reason, message


def save_state(data: dict[str, Any]) -> None:
    inventory = data["inventory"]
    data["updatedAt"] = now_utc()
    atomic_write(
        MASTER_JSON,
        json.dumps(data, indent=2, ensure_ascii=False) + "\n",
    )

    master_rows = [
        {
            "registry_id": item["registryId"],
            "app_display_name": item["displayName"],
            "package_name": item["packageName"],
            "platform": item.get("platform", "ANDROID"),
            "registration_status": item["registrationStatus"],
            "existing_admob_app_id": item.get("admobAppId", ""),
            "remote_display_name": item.get("remoteDisplayName", ""),
            "remote_package_name": item.get("remotePackageName", ""),
            "proposed_registration": item.get(
                "proposedRegistration", "MANUAL_UNPUBLISHED_ANDROID"
            ),
            "package_sent_to_admob": False,
            "plan_status": item.get("planStatus", ""),
            "registration_timestamp": item.get("registrationTimestamp", ""),
            "batch_number": item.get("batchNumber", ""),
        }
        for item in inventory
    ]
    write_csv(MASTER_CSV, MASTER_FIELDS, master_rows)
    write_csv(
        REGISTERED_CSV,
        MASTER_FIELDS,
        [row for row in master_rows if row["registration_status"] == "REGISTERED"],
    )
    write_csv(
        MISSING_CSV,
        MASTER_FIELDS,
        [row for row in master_rows if row["registration_status"] == "NOT_REGISTERED"],
    )
    write_csv(RESULTS_CSV, RESULT_FIELDS, data["creationResults"])
    write_csv(ERRORS_CSV, ERROR_FIELDS, data["creationErrors"])

    counts = Counter(item["registrationStatus"] for item in inventory)
    batch_lines = []
    for batch in data["batchSummaries"]:
        batch_lines.append(
            f"- Batch {batch['batchNumber']}: attempted={batch['attempted']}, "
            f"created={batch['created']}, failed={batch['failed']}, "
            f"skipped_existing={batch['skippedExisting']}, "
            f"remaining={batch['remaining']}."
        )
    report_lines = [
        "# AdMob 270-app registration report",
        "",
        f"- Updated (UTC): {data['updatedAt']}",
        f"- Publisher account: `{PUBLISHER_ID}`",
        "- Authoritative registry: `app/src/main/assets/apps_config.json`",
        f"- Registry identities: {len(inventory)} (required: 270)",
        f"- Registered identities: {counts['REGISTERED']}",
        f"- Not registered: {counts['NOT_REGISTERED']}",
        f"- Needs manual verification: {counts['NEEDS_MANUAL_VERIFICATION']}",
        f"- Creation requests attempted: {len([r for r in data['creationResults'] if r['result'] not in ('NOT_ATTEMPTED_APPROVAL_REQUIRED', 'SKIPPED_ALREADY_REGISTERED')])}",
        f"- POST requests sent: {sum(item.get('callsMade', 0) for item in data.get('apiRequests', []))}",
        f"- Stop condition: {data.get('stopCondition') or 'None'}",
        "",
        "## Protected APPSC Group 2 configuration",
        "",
        f"- App ID: `{APPSC_APP_ID}`",
        "- Existing Ad Units preserved:",
    ]
    for unit_id in sorted(APPSC_AD_UNIT_IDS):
        report_lines.append(f"  - `{unit_id}`")
    report_lines.extend(
        [
            "",
            "## Batch progress",
            "",
            *batch_lines,
            "",
            "## API access",
            "",
            "- Endpoint: `POST /v1beta/accounts/{account}/apps`.",
            "- Registration type: manual/unpublished Android app.",
            "- Package names remain in the local registry mapping; the API manual-app request does not accept package names.",
            "- No Ad Units were created.",
            "",
        ]
    )
    if data["creationErrors"]:
        report_lines.extend(["## Errors", ""])
        for error in data["creationErrors"]:
            report_lines.append(
                f"- {error['registry_id']} (batch {error['batch_number']}): "
                f"{error['reason']} — {error['message']} "
                f"Stop condition: {error['stop_condition']}."
            )
    else:
        report_lines.append("No creation errors.")
    report_lines.extend(
        [
            "",
            "Unattempted apps remain pending approval; the process stops on the first API, identity, duplicate, or response-validation issue.",
            "",
        ]
    )
    atomic_write(REPORT_FILE, "\n".join(report_lines))


def validate_api_app(
    created: dict[str, Any], identity: dict[str, Any]
) -> tuple[bool, str]:
    app_id = created.get("appId", "")
    parsed = APP_ID_PATTERN.fullmatch(app_id)
    if not parsed:
        return False, "API response did not contain a valid App ID."
    if parsed.group(1) != PUBLISHER_ID.removeprefix("pub-"):
        return False, "Returned App ID publisher did not match the authorized account."
    expected_name = f"{ACCOUNT_NAME}/apps/{parsed.group(2)}"
    if created.get("name") != expected_name:
        return False, "API response resource name did not match its returned App ID."
    if created.get("platform") != "ANDROID":
        return False, "API response platform was not ANDROID."
    if app_display_name(created) != identity["name"]:
        return False, "API response display name did not exactly match the registry."
    if not isinstance(created.get("manualAppInfo"), dict):
        return False, "API response did not confirm a manual/unpublished app."
    if created.get("linkedAppInfo"):
        return False, "API response unexpectedly linked the app to a store."
    return True, ""


def create_one(
    service: Any,
    identity: dict[str, Any],
    batch_number: int,
    data: dict[str, Any],
) -> tuple[str, str, list[dict[str, Any]]]:
    remote_apps = get_remote_apps(service)
    duplicates = match_remote(identity, remote_apps)
    if len(duplicates) > 1:
        return "STOP", "", remote_apps
    if duplicates:
        remote = duplicates[0]
        remote_package = app_package(remote)
        if remote_package and remote_package.casefold() != identity["package"].casefold():
            return "STOP", "", remote_apps
        remote_name = app_display_name(remote)
        if normalize_name(remote_name) != normalize_name(identity["name"]):
            return "STOP", "", remote_apps
        entry = next(item for item in data["inventory"] if item["registryId"] == identity["id"])
        entry.update(
            {
                "registrationStatus": "REGISTERED",
                "admobAppId": remote.get("appId", ""),
                "remoteDisplayName": remote_name,
                "remotePackageName": remote_package,
                "planStatus": "SKIPPED_ALREADY_REGISTERED",
            }
        )
        data["creationResults"].append(
            make_result_record(
                identity,
                "SKIPPED_ALREADY_REGISTERED",
                app_id=remote.get("appId", ""),
                batch_number=batch_number,
                note="Matched the latest remote inventory; no create request was sent.",
            )
        )
        return "SKIPPED", remote.get("appId", ""), remote_apps

    request_body = {
        "platform": "ANDROID",
        "manualAppInfo": {"displayName": identity["name"]},
    }
    request_log = {
        "method": "POST",
        "endpoint": f"https://admob.googleapis.com/v1beta/{ACCOUNT_NAME}/apps",
        "registryId": identity["id"],
        "displayName": identity["name"],
        "packageSent": False,
        "requestTimestamp": now_utc(),
        "outcome": "REQUEST_SENT",
    }
    data["creationRequestLog"].append(request_log)
    data["apiRequests"][0]["callsMade"] += 1
    save_state(data)
    try:
        created = (
            service.accounts()
            .apps()
            .create(parent=ACCOUNT_NAME, body=request_body)
            .execute()
        )
    except HttpError as error:
        status, reason, message = http_details(error)
        request_log.update(
            {
                "outcome": "HTTP_ERROR",
                "httpStatus": status,
                "reason": reason,
                "message": message,
            }
        )
        stop = "HTTP_403" if status == 403 else "API_ERROR"
        data["creationErrors"].append(
            error_record(
                identity,
                batch_number,
                status,
                reason,
                message,
                stop,
            )
        )
        data["stopCondition"] = stop
        data["creationResults"].append(
            make_result_record(
                identity,
                "FAILED",
                batch_number=batch_number,
                note=f"{reason}: {message}",
            )
        )
        save_state(data)
        return "FAILED", "", remote_apps
    except Exception as error:
        request_log.update(
            {
                "outcome": "AMBIGUOUS_RESPONSE",
                "reason": type(error).__name__,
            }
        )
        data["creationErrors"].append(
            error_record(
                identity,
                batch_number,
                "",
                type(error).__name__,
                "Creation response was ambiguous; no retry was attempted.",
                "AMBIGUOUS_RESPONSE",
            )
        )
        data["stopCondition"] = "AMBIGUOUS_RESPONSE"
        data["creationResults"].append(
            make_result_record(
                identity,
                "AMBIGUOUS_RESPONSE",
                batch_number=batch_number,
                note="No retry attempted; response status requires manual reconciliation.",
            )
        )
        save_state(data)
        return "FAILED", "", remote_apps

    created_at = now_utc()
    returned_app_id = created.get("appId", "") if isinstance(created, dict) else ""
    request_log.update(
        {
            "outcome": "RESPONSE_RECEIVED",
            "responseTimestamp": created_at,
            "returnedAppId": returned_app_id,
        }
    )
    result = make_result_record(
        identity,
        "CREATED_RESPONSE_PENDING_VERIFICATION",
        app_id=returned_app_id,
        registered_at=created_at,
        batch_number=batch_number,
        note="API response captured; validating before continuing.",
    )
    data["creationResults"].append(result)
    entry = next(item for item in data["inventory"] if item["registryId"] == identity["id"])
    entry.update(
        {
            "registrationStatus": "NEEDS_MANUAL_VERIFICATION",
            "admobAppId": returned_app_id,
            "remoteDisplayName": app_display_name(created) if isinstance(created, dict) else "",
            "remotePackageName": "",
            "planStatus": "CREATED_RESPONSE_PENDING_VERIFICATION",
            "registrationTimestamp": created_at,
            "batchNumber": batch_number,
        }
    )
    save_state(data)

    valid, validation_message = (
        validate_api_app(created, identity)
        if isinstance(created, dict)
        else (False, "API response was not a JSON app object.")
    )
    if not valid:
        result["result"] = "AMBIGUOUS_RESPONSE"
        result["note"] = validation_message
        data["creationErrors"].append(
            error_record(
                identity,
                batch_number,
                "",
                "API_RESPONSE_VALIDATION_FAILED",
                validation_message,
                "AMBIGUOUS_RESPONSE",
            )
        )
        data["stopCondition"] = "AMBIGUOUS_RESPONSE"
        save_state(data)
        return "FAILED", returned_app_id, remote_apps

    current_apps = get_remote_apps(service)
    returned_matches = [
        app for app in current_apps if app.get("appId") == returned_app_id
    ]
    if len(returned_matches) != 1:
        result["result"] = "AMBIGUOUS_RESPONSE"
        result["note"] = "Created App ID was not found exactly once in immediate remote verification."
        data["creationErrors"].append(
            error_record(
                identity,
                batch_number,
                "",
                "REMOTE_VERIFICATION_FAILED",
                result["note"],
                "AMBIGUOUS_RESPONSE",
            )
        )
        data["stopCondition"] = "AMBIGUOUS_RESPONSE"
        save_state(data)
        return "FAILED", returned_app_id, current_apps

    verified = returned_matches[0]
    if (
        verified.get("platform") != "ANDROID"
        or app_display_name(verified) != identity["name"]
        or app_package(verified)
    ):
        result["result"] = "AMBIGUOUS_RESPONSE"
        result["note"] = "Remote inventory did not exactly verify manual Android app name/platform."
        data["creationErrors"].append(
            error_record(
                identity,
                batch_number,
                "",
                "REMOTE_VERIFICATION_MISMATCH",
                result["note"],
                "AMBIGUOUS_RESPONSE",
            )
        )
        data["stopCondition"] = "AMBIGUOUS_RESPONSE"
        save_state(data)
        return "FAILED", returned_app_id, current_apps

    result["result"] = "CREATED_VERIFIED"
    result["note"] = "Returned App ID and immediate remote listing verified."
    entry.update(
        {
            "registrationStatus": "REGISTERED",
            "admobAppId": returned_app_id,
            "remoteDisplayName": app_display_name(verified),
            "remotePackageName": "",
            "planStatus": "CREATED_VERIFIED",
        }
    )
    data["remoteApps"] = current_apps
    save_state(data)
    return "CREATED", returned_app_id, current_apps


def preflight(data: dict[str, Any], service: Any) -> list[dict[str, Any]]:
    registry = json.loads(REGISTRY_FILE.read_text(encoding="utf-8"))
    if len(registry) != EXPECTED_TOTAL:
        raise ValueError("Authoritative registry must contain exactly 270 apps.")
    for field in ("id", "name", "package"):
        values = [item.get(field) for item in registry]
        if any(not isinstance(value, str) or not value.strip() for value in values):
            raise ValueError(f"Registry contains missing {field} values.")
        if len(set(values)) != EXPECTED_TOTAL:
            raise ValueError(f"Registry contains duplicate {field} values.")
    if any("nia inspector" in f"{item['id']} {item['name']} {item['package']}".casefold() for item in registry):
        raise ValueError("Unexpected NIA Inspector identity found in registry.")

    saved_plan = json.loads(MASTER_JSON.read_text(encoding="utf-8"))
    plan_csv = list(csv.DictReader(MASTER_CSV.open(encoding="utf-8-sig", newline="")))
    if saved_plan.get("registryCount") != EXPECTED_TOTAL or len(saved_plan.get("inventory", [])) != EXPECTED_TOTAL:
        raise ValueError("Latest master inventory does not contain exactly 270 identities.")
    if len(plan_csv) != EXPECTED_TOTAL:
        raise ValueError("Latest master inventory CSV does not contain exactly 270 rows.")
    saved_by_id = {item["registryId"]: item for item in saved_plan["inventory"]}
    registry_by_id = {item["id"]: item for item in registry}
    if set(saved_by_id) != set(registry_by_id):
        raise ValueError("Creation plan identities differ from the authoritative registry.")
    for app_id, identity in registry_by_id.items():
        saved = saved_by_id[app_id]
        if saved["packageName"] != identity["package"] or saved["displayName"] != identity["name"]:
            raise ValueError("Creation plan name/package differs from authoritative registry.")
    originally_missing = [
        item for item in saved_plan["inventory"]
        if item.get("registrationStatus") == "NOT_REGISTERED"
    ]
    if len(originally_missing) != 269:
        raise ValueError("Latest approved creation plan does not contain exactly 269 missing apps.")

    credentials_data = json.loads(TOKEN_FILE.read_text(encoding="utf-8"))
    if set(credentials_data.get("scopes", [])) != SCOPES:
        raise ValueError("OAuth token does not have exactly the required scopes.")
    credentials = Credentials.from_authorized_user_file(
        str(TOKEN_FILE), scopes=sorted(SCOPES)
    )
    if credentials.expired and credentials.refresh_token:
        credentials.refresh(Request())
    if not credentials.valid:
        raise GoogleAuthError("OAuth credentials are not valid.")
    service = build("admob", "v1beta", credentials=credentials, cache_discovery=False)

    accounts, _ = list_all(service.accounts(), "account")
    account_matches = [
        item for item in accounts if item.get("publisherId") == PUBLISHER_ID
    ]
    if len(account_matches) != 1 or account_matches[0].get("name") != ACCOUNT_NAME:
        raise RuntimeError("Expected publisher account is missing or changed.")

    live_apps = get_remote_apps(service)
    if len({item.get("appId") for item in live_apps}) != len(live_apps):
        raise RuntimeError("Duplicate remote AdMob App IDs detected.")
    live_appsc = [
        app for app in live_apps if app.get("appId") == APPSC_APP_ID
    ]
    if len(live_appsc) != 1:
        raise RuntimeError("Existing APPSC Group 2 App ID is missing or duplicated.")
    units = get_remote_ad_units(service)
    current_unit_ids = {
        unit.get("adUnitId")
        for unit in units
        if unit.get("appId") == APPSC_APP_ID
    }
    if current_unit_ids != APPSC_AD_UNIT_IDS:
        raise RuntimeError("APPSC Group 2 Ad Units changed from the approved baseline.")

    baseline_ids = {
        app.get("appId")
        for app in saved_plan.get("remoteApps", [])
        if app.get("appId")
    }
    new_remote = [
        app for app in live_apps if app.get("appId") not in baseline_ids
    ]
    matched_new = set()
    for remote in new_remote:
        matching_identities = []
        for identity in registry:
            if (
                app_package(remote)
                and app_package(remote).casefold() == identity["package"].casefold()
            ) or normalize_name(app_display_name(remote)) == normalize_name(identity["name"]):
                matching_identities.append(identity)
        if len(matching_identities) != 1:
            raise RuntimeError(
                "An unexpected remote app appeared since the last audit; manual reconciliation required."
            )
        matched_new.add(matching_identities[0]["id"])

    inventory = []
    for identity in registry:
        previous = saved_by_id[identity["id"]]
        matches = match_remote(identity, live_apps)
        if len(matches) > 1:
            raise RuntimeError(
                f"Duplicate or ambiguous remote app match for {identity['id']}."
            )
        if matches:
            remote = matches[0]
            linked_package = app_package(remote)
            if linked_package and linked_package.casefold() != identity["package"].casefold():
                raise RuntimeError(
                    f"Remote package mismatch for {identity['id']}; manual reconciliation required."
                )
            status = "REGISTERED"
            plan_status = (
                "PRESERVED_EXISTING"
                if remote.get("appId") == APPSC_APP_ID
                else "SKIPPED_ALREADY_REGISTERED"
            )
            app_id = remote.get("appId", "")
            remote_name = app_display_name(remote)
            remote_package = linked_package
            timestamp = previous.get("registrationTimestamp", "")
            batch_number = previous.get("batchNumber", "")
        else:
            status = "NOT_REGISTERED"
            plan_status = "PENDING_EXPLICIT_APPROVAL"
            app_id = ""
            remote_name = ""
            remote_package = ""
            timestamp = ""
            batch_number = ""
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
                    "MANUAL_UNPUBLISHED_ANDROID"
                    if status == "NOT_REGISTERED"
                    else "EXISTING"
                ),
                "packageSentToAdMob": False,
                "planStatus": plan_status,
                "registrationTimestamp": timestamp,
                "batchNumber": batch_number,
                "proposedManualRequestBody": (
                    {
                        "platform": "ANDROID",
                        "manualAppInfo": {"displayName": identity["name"]},
                    }
                    if status == "NOT_REGISTERED"
                    else None
                ),
            }
        )

    data.update(
        {
            "accounts": accounts,
            "account": {
                "name": ACCOUNT_NAME,
                "publisherId": PUBLISHER_ID,
            },
            "remoteApps": live_apps,
            "existingAdUnits": units,
            "inventory": inventory,
            "newRemoteAppIdsSincePreviousAudit": [
                app.get("appId", "") for app in new_remote
            ],
            "newRemoteAppsMatchedToRegistry": sorted(matched_new),
            "creationResults": [],
            "creationErrors": [],
            "batchSummaries": [],
            "stopCondition": "",
            "oauthScopes": sorted(SCOPES),
            "readOnlyTokenPreserved": True,
            "monetizationTokenSaved": True,
            "apiRequests": [
                {
                    "method": "POST",
                    "endpoint": "https://admob.googleapis.com/v1beta/accounts/{account}/apps",
                    "callsMade": 0,
                }
            ],
            "creationRequestLog": [],
        }
    )

    result_rows = list(csv.DictReader(RESULTS_CSV.open(encoding="utf-8-sig", newline="")))
    for row in result_rows:
        if row.get("result") == "NOT_ATTEMPTED_APPROVAL_REQUIRED":
            continue
        identity = registry_by_id.get(row.get("registry_id"))
        if identity:
            data["creationResults"].append(
                make_result_record(
                    identity,
                    row.get("result", ""),
                    row.get("admob_app_id", ""),
                    row.get("registration_timestamp", ""),
                    int(row["batch_number"]) if row.get("batch_number") else 0,
                    row.get("note", ""),
                )
            )
    error_rows = list(csv.DictReader(ERRORS_CSV.open(encoding="utf-8-sig", newline="")))
    data["creationErrors"] = error_rows
    save_state(data)
    return registry


def run() -> int:
    if not TOKEN_FILE.is_file():
        raise FileNotFoundError("Monetization OAuth token is missing.")
    data = json.loads(MASTER_JSON.read_text(encoding="utf-8"))
    if data.get("stopCondition"):
        raise RuntimeError(
            "A previous execution stopped; reconcile the recorded condition before any new run."
        )
    registry = preflight(data, None)
    registry_by_id = {item["id"]: item for item in registry}
    queue = [
        item
        for item in registry
        if next(
            row for row in data["inventory"]
            if row["registryId"] == item["id"]
        )["registrationStatus"] == "NOT_REGISTERED"
    ]

    credentials = Credentials.from_authorized_user_file(
        str(TOKEN_FILE), scopes=sorted(SCOPES)
    )
    if credentials.expired and credentials.refresh_token:
        credentials.refresh(Request())
    service = build("admob", "v1beta", credentials=credentials, cache_discovery=False)

    total_attempted = 0
    queue_index = 0
    stopped = False
    for batch_number, capacity in enumerate(BATCH_SIZES, start=1):
        if queue_index >= len(queue):
            break
        batch_items = queue[queue_index : queue_index + capacity]
        queue_index += len(batch_items)
        summary = {
            "batchNumber": batch_number,
            "planned": len(batch_items),
            "attempted": 0,
            "created": 0,
            "failed": 0,
            "skippedExisting": 0,
            "remaining": 0,
            "returnedAppIds": [],
            "verifiedAt": "",
        }

        fresh_apps = get_remote_apps(service)
        fresh_units = get_remote_ad_units(service)
        if {
            unit.get("adUnitId")
            for unit in fresh_units
            if unit.get("appId") == APPSC_APP_ID
        } != APPSC_AD_UNIT_IDS:
            data["stopCondition"] = "APPSC_AD_UNIT_BASELINE_CHANGED"
            data["creationErrors"].append(
                error_record(
                    batch_items[0],
                    batch_number,
                    "",
                    "APPSC_AD_UNIT_BASELINE_CHANGED",
                    "Protected APPSC Group 2 Ad Units changed before batch execution.",
                    data["stopCondition"],
                )
            )
            save_state(data)
            stopped = True
            break

        for identity in batch_items:
            summary["attempted"] += 1
            total_attempted += 1

            latest_apps = get_remote_apps(service)
            matches = match_remote(identity, latest_apps)
            if len(matches) > 1:
                data["stopCondition"] = "DUPLICATE_OR_AMBIGUOUS_REGISTRATION"
                data["creationErrors"].append(
                    error_record(
                        identity,
                        batch_number,
                        "",
                        "DUPLICATE_OR_AMBIGUOUS_REGISTRATION",
                        "More than one remote app matches this registry identity.",
                        data["stopCondition"],
                    )
                )
                summary["failed"] += 1
                stopped = True
            elif matches:
                remote = matches[0]
                package = app_package(remote)
                if package and package.casefold() != identity["package"].casefold():
                    data["stopCondition"] = "PACKAGE_IDENTITY_MISMATCH"
                    data["creationErrors"].append(
                        error_record(
                            identity,
                            batch_number,
                            "",
                            "PACKAGE_IDENTITY_MISMATCH",
                            "An exact-name remote app has a different linked package name.",
                            data["stopCondition"],
                        )
                    )
                    summary["failed"] += 1
                    stopped = True
                else:
                    entry = next(
                        item for item in data["inventory"]
                        if item["registryId"] == identity["id"]
                    )
                    entry.update(
                        {
                            "registrationStatus": "REGISTERED",
                            "admobAppId": remote.get("appId", ""),
                            "remoteDisplayName": app_display_name(remote),
                            "remotePackageName": package,
                            "planStatus": "SKIPPED_ALREADY_REGISTERED",
                        }
                    )
                    data["remoteApps"] = latest_apps
                    data["creationResults"].append(
                        make_result_record(
                            identity,
                            "SKIPPED_ALREADY_REGISTERED",
                            app_id=remote.get("appId", ""),
                            batch_number=batch_number,
                            note="App was already in the latest remote inventory; no POST sent.",
                        )
                    )
                    summary["skippedExisting"] += 1
                    save_state(data)
            else:
                outcome, app_id, verified_apps = create_one(
                    service, identity, batch_number, data
                )
                if outcome == "CREATED":
                    summary["created"] += 1
                    summary["returnedAppIds"].append(app_id)
                elif outcome == "SKIPPED":
                    summary["skippedExisting"] += 1
                else:
                    summary["failed"] += 1
                    stopped = True

            if stopped:
                break

        if not stopped:
            final_apps = get_remote_apps(service)
            final_units = get_remote_ad_units(service)
            final_app_ids = {app.get("appId") for app in final_apps}
            missing_batch_ids = [
                app_id
                for app_id in summary["returnedAppIds"]
                if app_id not in final_app_ids
            ]
            final_unit_ids = {
                unit.get("adUnitId")
                for unit in final_units
                if unit.get("appId") == APPSC_APP_ID
            }
            if missing_batch_ids or final_unit_ids != APPSC_AD_UNIT_IDS:
                data["stopCondition"] = (
                    "BATCH_REMOTE_VERIFICATION_FAILED"
                    if missing_batch_ids
                    else "APPSC_AD_UNIT_BASELINE_CHANGED"
                )
                data["creationErrors"].append(
                    error_record(
                        batch_items[-1],
                        batch_number,
                        "",
                        data["stopCondition"],
                        "Batch-end remote verification failed; no further creations will be attempted.",
                        data["stopCondition"],
                    )
                )
                summary["failed"] += 1
                stopped = True
            else:
                data["remoteApps"] = final_apps
                data["existingAdUnits"] = final_units
                summary["verifiedAt"] = now_utc()

        summary["remaining"] = sum(
            1
            for item in data["inventory"]
            if item["registrationStatus"] == "NOT_REGISTERED"
        )
        data["batchSummaries"].append(summary)
        save_state(data)
        print(
            f"Batch {batch_number}: attempted={summary['attempted']} "
            f"created={summary['created']} failed={summary['failed']} "
            f"skipped_existing={summary['skippedExisting']} "
            f"remaining={summary['remaining']} "
            f"returned_app_ids={','.join(summary['returnedAppIds']) or 'none'}",
            flush=True,
        )
        if stopped:
            break

    data["executionComplete"] = not stopped and not any(
        item["registrationStatus"] == "NOT_REGISTERED"
        for item in data["inventory"]
    )
    save_state(data)
    if stopped:
        print(f"STOPPED: {data['stopCondition']}", flush=True)
        return 1
    if queue_index < len(queue):
        print(
            "STOPPED: Batch schedule ended before all queue entries were processed.",
            flush=True,
        )
        return 1
    print(
        f"Execution complete: attempted={total_attempted}, "
        f"registered={sum(item['registrationStatus'] == 'REGISTERED' for item in data['inventory'])}, "
        f"remaining={sum(item['registrationStatus'] == 'NOT_REGISTERED' for item in data['inventory'])}.",
        flush=True,
    )
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(run())
    except HttpError as error:
        status, reason, message = http_details(error)
        print(
            f"STOPPED: AdMob API HTTP {status} ({reason}) — {message}",
            flush=True,
        )
        raise SystemExit(1)
    except Exception as error:
        print(
            f"STOPPED: {type(error).__name__}; no credential values were printed.",
            flush=True,
        )
        raise SystemExit(2)
