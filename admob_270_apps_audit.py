import csv
import json
import os
import re
from collections import Counter, defaultdict
from datetime import datetime, timezone
from difflib import SequenceMatcher
from pathlib import Path
from typing import Any

from google.auth.exceptions import GoogleAuthError
from google.auth.transport.requests import Request
from google.oauth2.credentials import Credentials
from googleapiclient.discovery import build
from googleapiclient.errors import HttpError


ROOT = Path(__file__).resolve().parent
REGISTRY_FILE = ROOT / "app" / "src" / "main" / "assets" / "apps_config.json"
TOKEN_FILE = (
    Path(os.environ.get("LOCALAPPDATA", str(Path.home())))
    / "LearningAcademyAdMob"
    / "admob-readonly-token.json"
)
SCOPE = "https://www.googleapis.com/auth/admob.readonly"
EXPECTED_REGISTRY_COUNT = 270
SAMPLE_PUBLISHER_ID = "3940256099942544"
ADMOB_ID_PATTERN = re.compile(r"ca-app-pub-\d+(?:~|/)\d+")
SOURCE_EXTENSIONS = {".xml", ".kt", ".java", ".json", ".properties", ".gradle", ".kts"}


def utc_now() -> str:
    return datetime.now(timezone.utc).isoformat()


def normalize(value: str) -> str:
    return re.sub(r"[^a-z0-9]", "", value.casefold())


def number_tokens(value: str) -> list[str]:
    return re.findall(r"\d+", value)


def load_credentials() -> Credentials:
    if not TOKEN_FILE.is_file():
        raise FileNotFoundError("Read-only AdMob token file was not found.")
    token_data = json.loads(TOKEN_FILE.read_text(encoding="utf-8"))
    if set(token_data.get("scopes", [])) != {SCOPE}:
        raise ValueError("Stored token does not have exactly the AdMob read-only scope.")
    credentials = Credentials.from_authorized_user_file(
        str(TOKEN_FILE), scopes=[SCOPE]
    )
    if credentials.expired and credentials.refresh_token:
        credentials.refresh(Request())
    if not credentials.valid:
        raise GoogleAuthError("Stored AdMob read-only credentials are not valid.")
    return credentials


def list_all(
    resource: Any, response_key: str, **kwargs: Any
) -> tuple[list[dict[str, Any]], int]:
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


def error_summary(stage: str, error: Exception) -> dict[str, Any]:
    if isinstance(error, HttpError):
        status = getattr(error.resp, "status", None)
        reason = f"HTTP {status}" if status else "HTTP error"
        message = "AdMob API request failed."
        try:
            payload = json.loads(error.content.decode("utf-8", errors="replace"))
            detail = payload.get("error", {})
            reason = detail.get("status", reason)
            message = detail.get("message", message)
        except (AttributeError, UnicodeError, json.JSONDecodeError, TypeError):
            message = "AdMob API returned an error whose details could not be decoded."
        return {
            "stage": stage,
            "httpStatus": status,
            "reason": reason,
            "message": message,
        }
    return {
        "stage": stage,
        "httpStatus": None,
        "reason": type(error).__name__,
        "message": "The read-only operation could not be completed.",
    }


def scan_source_ids() -> tuple[list[dict[str, Any]], list[dict[str, Any]]]:
    occurrences: dict[str, list[dict[str, Any]]] = defaultdict(list)
    scanned_files = 0
    source_root = ROOT / "app" / "src"
    for path in source_root.rglob("*"):
        if not path.is_file() or path.suffix.casefold() not in SOURCE_EXTENSIONS:
            continue
        scanned_files += 1
        try:
            lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
        except OSError:
            continue
        relative = path.relative_to(ROOT).as_posix()
        for line_number, line in enumerate(lines, start=1):
            for admob_id in ADMOB_ID_PATTERN.findall(line):
                occurrences[admob_id].append(
                    {"file": relative, "line": line_number}
                )

    audit_rows = []
    for admob_id, locations in sorted(occurrences.items()):
        is_sample = admob_id.startswith(f"ca-app-pub-{SAMPLE_PUBLISHER_ID}")
        audit_rows.append(
            {
                "admobId": admob_id,
                "idType": "app_id" if "~" in admob_id else "ad_unit_id",
                "googleSampleTestId": is_sample,
                "occurrences": len(locations),
                "duplicateSourceOccurrences": len(locations) > 1,
                "sourceLocations": locations,
            }
        )
    scan_metadata = [{"sourceFilesScanned": scanned_files}]
    return audit_rows, scan_metadata


def app_display_name(app: dict[str, Any]) -> str:
    return (
        app.get("manualAppInfo", {}).get("displayName")
        or app.get("linkedAppInfo", {}).get("displayName")
        or ""
    )


def app_package(app: dict[str, Any]) -> str:
    return app.get("linkedAppInfo", {}).get("appStoreId", "") or ""


def duplicate_groups(records: list[dict[str, Any]], field: str) -> list[dict[str, Any]]:
    grouped: dict[str, list[dict[str, Any]]] = defaultdict(list)
    for record in records:
        value = record.get(field)
        if value:
            grouped[value].append(record)
    return [
        {"id": value, "count": len(items), "records": items}
        for value, items in sorted(grouped.items())
        if len(items) > 1
    ]


def classify_registry_apps(
    registry: list[dict[str, Any]],
    remote_apps: list[dict[str, Any]],
    ad_units: list[dict[str, Any]],
    app_inventory_complete: bool,
) -> list[dict[str, Any]]:
    by_app_id: dict[str, list[dict[str, Any]]] = defaultdict(list)
    for ad_unit in ad_units:
        by_app_id[ad_unit.get("appId", "")].append(ad_unit)

    output = []
    for identity in registry:
        package = identity.get("package", "")
        normalized_name = normalize(identity.get("name", ""))
        package_matches = [
            app for app in remote_apps if app_package(app).casefold() == package.casefold()
        ]
        name_matches = [
            app
            for app in remote_apps
            if normalize(app_display_name(app)) == normalized_name
        ]
        fuzzy_matches = [
            app
            for app in remote_apps
            if normalized_name
            and number_tokens(identity.get("name", ""))
            == number_tokens(app_display_name(app))
            and SequenceMatcher(
                None, normalized_name, normalize(app_display_name(app))
            ).ratio()
            >= 0.88
        ]

        match = None
        reason = ""
        status = "NOT_REGISTERED"
        candidates: list[dict[str, Any]] = []
        if not app_inventory_complete:
            status = "NEEDS_MANUAL_VERIFICATION"
            reason = "The remote app listing was incomplete."
        elif len(package_matches) == 1:
            match = package_matches[0]
            status = "REGISTERED"
            reason = "Exact package ID match."
        elif len(package_matches) > 1:
            candidates = package_matches
            status = "NEEDS_MANUAL_VERIFICATION"
            reason = "Multiple remote apps share this package ID."
        elif len(name_matches) == 1:
            candidate = name_matches[0]
            remote_package = app_package(candidate)
            if remote_package and remote_package.casefold() != package.casefold():
                candidates = [candidate]
                status = "NEEDS_MANUAL_VERIFICATION"
                reason = "Exact name match but linked package ID differs."
            else:
                match = candidate
                status = "REGISTERED"
                reason = (
                    "Exact normalized name match; remote package ID is unavailable."
                    if not remote_package
                    else "Exact normalized name and package ID match."
                )
        elif len(name_matches) > 1:
            candidates = name_matches
            status = "NEEDS_MANUAL_VERIFICATION"
            reason = "Multiple remote apps have the same normalized name."
        elif fuzzy_matches:
            candidates = fuzzy_matches
            status = "NEEDS_MANUAL_VERIFICATION"
            reason = "A similar remote app name requires manual confirmation."
        else:
            reason = "No remote app matched by package ID or normalized name."

        app_id = match.get("appId", "") if match else ""
        matching_units = by_app_id.get(app_id, [])
        output.append(
            {
                "registryId": identity.get("id", ""),
                "name": identity.get("name", ""),
                "packageId": package,
                "status": status,
                "matchReason": reason,
                "admobAppId": app_id,
                "remoteAppName": app_display_name(match) if match else "",
                "remotePackageId": app_package(match) if match else "",
                "remoteAppApprovalState": match.get("appApprovalState", "") if match else "",
                "candidateRemoteAppIds": [
                    candidate.get("appId", "") for candidate in candidates
                ],
                "adUnitIds": [unit.get("adUnitId", "") for unit in matching_units],
                "adUnitCount": len(matching_units),
            }
        )
    return output


def write_csv(path: Path, fields: list[str], rows: list[dict[str, Any]]) -> None:
    with path.open("w", encoding="utf-8-sig", newline="") as stream:
        writer = csv.DictWriter(stream, fieldnames=fields)
        writer.writeheader()
        writer.writerows(rows)


def write_reports(data: dict[str, Any]) -> None:
    inventory = data["inventory"]
    (ROOT / "admob_270_apps_inventory.json").write_text(
        json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )

    inventory_rows = []
    for item in inventory:
        inventory_rows.append(
            {
                "registry_id": item["registryId"],
                "app_name": item["name"],
                "package_id": item["packageId"],
                "classification": item["status"],
                "match_reason": item["matchReason"],
                "admob_app_id": item["admobAppId"],
                "remote_app_name": item["remoteAppName"],
                "remote_package_id": item["remotePackageId"],
                "remote_app_approval_state": item["remoteAppApprovalState"],
                "candidate_remote_app_ids": ";".join(item["candidateRemoteAppIds"]),
                "ad_unit_count": item["adUnitCount"],
                "ad_unit_ids": ";".join(item["adUnitIds"]),
            }
        )
    write_csv(
        ROOT / "admob_270_apps_inventory.csv",
        [
            "registry_id",
            "app_name",
            "package_id",
            "classification",
            "match_reason",
            "admob_app_id",
            "remote_app_name",
            "remote_package_id",
            "remote_app_approval_state",
            "candidate_remote_app_ids",
            "ad_unit_count",
            "ad_unit_ids",
        ],
        inventory_rows,
    )

    missing_rows = [
        {
            "registry_id": item["registryId"],
            "app_name": item["name"],
            "package_id": item["packageId"],
            "classification": item["status"],
            "reason": item["matchReason"],
            "candidate_remote_app_ids": ";".join(item["candidateRemoteAppIds"]),
        }
        for item in inventory
        if item["status"] != "REGISTERED"
    ]
    write_csv(
        ROOT / "admob_missing_app_ids.csv",
        [
            "registry_id",
            "app_name",
            "package_id",
            "classification",
            "reason",
            "candidate_remote_app_ids",
        ],
        missing_rows,
    )

    test_rows = [
        {
            "admob_id": item["admobId"],
            "id_type": item["idType"],
            "google_sample_test_id": item["googleSampleTestId"],
            "occurrences": item["occurrences"],
            "duplicate_source_occurrences": item["duplicateSourceOccurrences"],
            "source_locations": ";".join(
                f"{location['file']}:{location['line']}"
                for location in item["sourceLocations"]
            ),
            "remote_match": item.get("remoteMatch", ""),
            "assessment": item.get("assessment", ""),
        }
        for item in data["sourceAdmobIds"]
    ]
    write_csv(
        ROOT / "admob_test_ids_audit.csv",
        [
            "admob_id",
            "id_type",
            "google_sample_test_id",
            "occurrences",
            "duplicate_source_occurrences",
            "source_locations",
            "remote_match",
            "assessment",
        ],
        test_rows,
    )

    counts = Counter(item["status"] for item in inventory)
    registered_appsc = [
        item
        for item in inventory
        if item["registryId"] == "andhra-pradesh-appsc-group-2"
    ]
    appsc = registered_appsc[0] if registered_appsc else {}
    appsc_ad_units = [
        unit
        for unit in data["remoteAdUnits"]
        if unit.get("appId") == appsc.get("admobAppId")
    ]
    lines = [
        "# Learning Academy AdMob configuration audit",
        "",
        f"- Generated (UTC): {data['generatedAt']}",
        f"- Authoritative registry: `{data['registryPath']}`",
        f"- Registry identities: {len(inventory)} (required: {EXPECTED_REGISTRY_COUNT})",
        f"- Remote AdMob apps retrieved: {len(data['remoteApps'])}",
        f"- Remote Ad Units retrieved: {len(data['remoteAdUnits'])}",
        f"- API app listing complete: {data['appInventoryComplete']}",
        f"- API Ad Unit listing complete: {data['adUnitInventoryComplete']}",
        f"- Classification totals: REGISTERED={counts['REGISTERED']}, "
        f"NOT_REGISTERED={counts['NOT_REGISTERED']}, "
        f"NEEDS_MANUAL_VERIFICATION={counts['NEEDS_MANUAL_VERIFICATION']}",
        "",
        "## APPSC Group 2",
        "",
        f"- Classification: {appsc.get('status', 'NEEDS_MANUAL_VERIFICATION')}",
        f"- Existing AdMob App ID: {appsc.get('admobAppId') or 'Unavailable'}",
        f"- Remote app approval state: {appsc.get('remoteAppApprovalState') or 'Unavailable'}",
        f"- Linked package ID from AdMob: {appsc.get('remotePackageId') or 'Not exposed for this manually added app'}",
        f"- Existing Ad Units returned by AdMob API: {len(appsc_ad_units)}",
        "- App and Ad Unit IDs were only read; none were created, deleted, or changed.",
        "",
        "Existing APPSC Group 2 Ad Units:",
    ]
    for unit in appsc_ad_units:
        lines.append(
            f"- `{unit.get('adUnitId', '')}` — {unit.get('displayName', '')} "
            f"({unit.get('adFormat', 'format unavailable')})"
        )
    if not appsc_ad_units:
        lines.append("- None returned.")
    lines.extend(
        [
            "",
        "## Android source configuration",
        "",
        f"- Source files scanned: {data['sourceFilesScanned']}",
        f"- Distinct AdMob IDs found: {len(data['sourceAdmobIds'])}",
        f"- Google sample test IDs found: "
        f"{sum(item['googleSampleTestId'] for item in data['sourceAdmobIds'])}",
        f"- Source mismatch groups against APPSC Group 2 production IDs: "
        f"{len(data['sourceMismatches'])}",
        "",
        "The source scan is read-only. Google sample IDs are reported as configured "
        "values and were not replaced.",
        "",
        "## Duplicate and mismatch checks",
        "",
        f"- Duplicate remote App IDs: {len(data['duplicateRemoteAppIds'])}",
        f"- Duplicate remote Ad Unit IDs: {len(data['duplicateRemoteAdUnitIds'])}",
        f"- Distinct source ID values repeated in code: "
        f"{sum(item['duplicateSourceOccurrences'] for item in data['sourceAdmobIds'])}",
        f"- Unmatched remote AdMob apps: {len(data['unmatchedRemoteApps'])}",
        "",
        "## API/authentication errors",
        "",
        ]
    )
    if data["errors"]:
        for error in data["errors"]:
            code = (
                f"HTTP {error['httpStatus']}"
                if error.get("httpStatus")
                else error.get("reason", "Error")
            )
            lines.append(f"- {error['stage']}: {code} — {error['message']}")
    else:
        lines.append("- None.")
    if data["sourceMismatches"]:
        lines.extend(["", "## Source/production ID mismatches", ""])
        for mismatch in data["sourceMismatches"]:
            remote_ids = mismatch.get("remoteIds", [mismatch.get("remoteId", "")])
            lines.append(
                f"- {mismatch['type']}: remote ID(s) `{', '.join(remote_ids)}`; "
                f"source ID(s) `{', '.join(mismatch.get('sourceIds', []))}`. "
                f"{mismatch['reason']}"
            )
    if data["duplicateRemoteAppIds"] or data["duplicateRemoteAdUnitIds"]:
        lines.extend(["", "## Duplicate remote IDs", ""])
        for group in data["duplicateRemoteAppIds"]:
            lines.append(f"- App ID `{group['id']}` appears {group['count']} times.")
        for group in data["duplicateRemoteAdUnitIds"]:
            lines.append(
                f"- Ad Unit ID `{group['id']}` appears {group['count']} times."
            )
    manual = [item for item in inventory if item["status"] == "NEEDS_MANUAL_VERIFICATION"]
    if manual:
        lines.extend(["", "## Needs manual verification", ""])
        for item in manual:
            lines.append(
                f"- {item['name']} (`{item['registryId']}`): {item['matchReason']} "
                f"Candidates: {', '.join(item['candidateRemoteAppIds']) or 'none'}."
            )
    lines.extend(
        [
            "",
            "No AdMob write endpoint was called. Firebase configuration and Android "
            "source files were not modified.",
            "",
        ]
    )
    (ROOT / "admob_configuration_report.md").write_text(
        "\n".join(lines), encoding="utf-8"
    )


def run_audit() -> int:
    registry = json.loads(REGISTRY_FILE.read_text(encoding="utf-8"))
    if not isinstance(registry, list) or len(registry) != EXPECTED_REGISTRY_COUNT:
        raise ValueError(
            f"Authoritative registry must contain exactly {EXPECTED_REGISTRY_COUNT} identities."
        )
    registry_ids = [item.get("id", "") for item in registry]
    registry_packages = [item.get("package", "") for item in registry]
    if len(set(registry_ids)) != EXPECTED_REGISTRY_COUNT:
        raise ValueError("Registry contains duplicate identity IDs.")
    if len(set(registry_packages)) != EXPECTED_REGISTRY_COUNT:
        raise ValueError("Registry contains duplicate or missing package IDs.")

    data: dict[str, Any] = {
        "generatedAt": utc_now(),
        "registryPath": REGISTRY_FILE.relative_to(ROOT).as_posix(),
        "registryIdentityCount": len(registry),
        "oauthScopes": [SCOPE],
        "apiRequests": [],
        "apiAvailability": "not checked",
        "appInventoryComplete": False,
        "adUnitInventoryComplete": False,
        "accounts": [],
        "remoteApps": [],
        "remoteAdUnits": [],
        "inventory": [],
        "sourceAdmobIds": [],
        "sourceFilesScanned": 0,
        "sourceMismatches": [],
        "duplicateRemoteAppIds": [],
        "duplicateRemoteAdUnitIds": [],
        "unmatchedRemoteApps": [],
        "errors": [],
        "readOnly": True,
    }

    source_ids, scan_metadata = scan_source_ids()
    data["sourceAdmobIds"] = source_ids
    data["sourceFilesScanned"] = scan_metadata[0]["sourceFilesScanned"]

    try:
        credentials = load_credentials()
        service = build("admob", "v1", credentials=credentials, cache_discovery=False)
    except (GoogleAuthError, OSError, ValueError, json.JSONDecodeError) as error:
        data["errors"].append(error_summary("OAuth/client setup", error))
        data["inventory"] = classify_registry_apps(registry, [], [], False)
        write_reports(data)
        return 1

    accounts_request = {
        "method": "GET",
        "endpoint": "https://admob.googleapis.com/v1/accounts",
        "responseCollection": "account",
        "pages": 0,
    }
    data["apiRequests"].append(accounts_request)
    try:
        accounts, account_pages = list_all(service.accounts(), "account")
        accounts_request["pages"] = account_pages
        data["accounts"] = accounts
        data["apiAvailability"] = "available"
        data["appInventoryComplete"] = bool(accounts)
        data["adUnitInventoryComplete"] = bool(accounts)
        for account in accounts:
            parent = account.get("name", "")
            apps_request = {
                "method": "GET",
                "endpoint": f"https://admob.googleapis.com/v1/{parent}/apps",
                "responseCollection": "apps",
                "pages": 0,
            }
            data["apiRequests"].append(apps_request)
            try:
                apps, pages = list_all(
                    service.accounts().apps(), "apps", parent=parent
                )
                apps_request["pages"] = pages
                for app in apps:
                    app["accountName"] = parent
                    app["publisherId"] = account.get("publisherId", "")
                data["remoteApps"].extend(apps)
            except HttpError as error:
                data["appInventoryComplete"] = False
                data["errors"].append(error_summary("apps.list", error))

            ad_units_request = {
                "method": "GET",
                "endpoint": f"https://admob.googleapis.com/v1/{parent}/adUnits",
                "responseCollection": "adUnits",
                "pages": 0,
            }
            data["apiRequests"].append(ad_units_request)
            try:
                units, pages = list_all(
                    service.accounts().adUnits(), "adUnits", parent=parent
                )
                ad_units_request["pages"] = pages
                for unit in units:
                    unit["accountName"] = parent
                data["remoteAdUnits"].extend(units)
            except HttpError as error:
                data["adUnitInventoryComplete"] = False
                data["errors"].append(error_summary("adUnits.list", error))
    except HttpError as error:
        data["apiAvailability"] = "unavailable or not authorized"
        data["errors"].append(error_summary("accounts.list", error))
    except (GoogleAuthError, OSError, TimeoutError, ValueError) as error:
        data["apiAvailability"] = "request failed"
        data["errors"].append(error_summary("AdMob API", error))

    data["inventory"] = classify_registry_apps(
        registry,
        data["remoteApps"],
        data["remoteAdUnits"],
        data["appInventoryComplete"],
    )

    data["duplicateRemoteAppIds"] = duplicate_groups(data["remoteApps"], "appId")
    data["duplicateRemoteAdUnitIds"] = duplicate_groups(
        data["remoteAdUnits"], "adUnitId"
    )
    matched_remote_ids = {
        item["admobAppId"] for item in data["inventory"] if item["admobAppId"]
    }
    data["unmatchedRemoteApps"] = [
        {
            "appId": app.get("appId", ""),
            "displayName": app_display_name(app),
            "packageId": app_package(app),
        }
        for app in data["remoteApps"]
        if app.get("appId") not in matched_remote_ids
    ]

    appsc = next(
        (
            item
            for item in data["inventory"]
            if item["registryId"] == "andhra-pradesh-appsc-group-2"
        ),
        {},
    )
    source_app_ids = {
        item["admobId"]
        for item in data["sourceAdmobIds"]
        if item["idType"] == "app_id"
    }
    source_ad_unit_ids = {
        item["admobId"]
        for item in data["sourceAdmobIds"]
        if item["idType"] == "ad_unit_id"
    }
    appsc_remote_unit_ids = {
        unit.get("adUnitId", "")
        for unit in data["remoteAdUnits"]
        if unit.get("appId") == appsc.get("admobAppId")
    }
    remote_app_ids = {app.get("appId", "") for app in data["remoteApps"]}
    remote_unit_ids = {unit.get("adUnitId", "") for unit in data["remoteAdUnits"]}
    for source_id in data["sourceAdmobIds"]:
        source_id["remoteMatch"] = (
            source_id["admobId"] in remote_app_ids
            if source_id["idType"] == "app_id"
            else source_id["admobId"] in remote_unit_ids
        )
    if appsc.get("admobAppId") and appsc["admobAppId"] not in source_app_ids:
        data["sourceMismatches"].append(
            {
                "type": "app_id",
                "remoteId": appsc["admobAppId"],
                "sourceIds": sorted(source_app_ids),
                "reason": "The APPSC Group 2 production App ID is not present in the scanned Android source.",
            }
        )
    missing_source_units = sorted(appsc_remote_unit_ids - source_ad_unit_ids)
    if missing_source_units:
        data["sourceMismatches"].append(
            {
                "type": "ad_unit_id",
                "remoteIds": missing_source_units,
                "sourceIds": sorted(source_ad_unit_ids),
                "reason": "Existing APPSC Group 2 Ad Unit IDs are not present in the scanned Android source.",
            }
        )
    for source_id in data["sourceAdmobIds"]:
        if source_id["googleSampleTestId"]:
            source_id["assessment"] = "Google sample test ID; not a production ID."
        elif source_id["idType"] == "app_id" and source_id["admobId"] not in {
            app.get("appId") for app in data["remoteApps"]
        }:
            source_id["assessment"] = "No exact match in the retrieved AdMob app inventory."
        elif source_id["idType"] == "ad_unit_id" and source_id["admobId"] not in {
            unit.get("adUnitId") for unit in data["remoteAdUnits"]
        }:
            source_id["assessment"] = "No exact match in the retrieved AdMob Ad Unit inventory."
        else:
            source_id["assessment"] = "Exact ID match found in remote inventory."

    write_reports(data)
    print(
        "Read-only audit complete: "
        f"registry={len(data['inventory'])}, remote_apps={len(data['remoteApps'])}, "
        f"remote_ad_units={len(data['remoteAdUnits'])}, errors={len(data['errors'])}."
    )
    return 1 if data["errors"] else 0


if __name__ == "__main__":
    try:
        raise SystemExit(run_audit())
    except Exception as error:
        print(
            f"Audit failed ({type(error).__name__}); no credential values were printed."
        )
        raise SystemExit(2)
