import csv
import argparse
import json
import os
import re
import sys
import tempfile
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
).expanduser()
DATA_HOME = Path(os.environ.get("LOCALAPPDATA", str(Path.home())))
TOKEN_FILE = DATA_HOME / "LearningAcademyAdMob" / "admob-readonly-token.json"
SCOPE = "https://www.googleapis.com/auth/admob.readonly"
SCOPES = [SCOPE]
EXPECTED_ACCOUNT = "sobhadhanaraju1@gmail.com"


def timestamp() -> str:
    return datetime.now(timezone.utc).isoformat()


def local_admob_ids() -> dict[str, list[str]]:
    files = [
        Path("app/src/main/AndroidManifest.xml"),
        Path("app/src/main/java/com/example/util/SubscriptionAdManager.kt"),
    ]
    result: dict[str, list[str]] = {}
    pattern = re.compile(r"ca-app-pub-\d+(?:~|/)\d+")
    for relative_path in files:
        path = ROOT / relative_path
        if path.is_file():
            result[relative_path.as_posix()] = sorted(
                set(pattern.findall(path.read_text(encoding="utf-8")))
            )
    return result


def http_error_summary(error: HttpError) -> dict[str, Any]:
    status = getattr(error.resp, "status", None)
    reason = f"HTTP {status}" if status else "HTTP error"
    message = "AdMob API request was rejected."
    try:
        content = error.content.decode("utf-8", errors="replace")
        payload = json.loads(content)
        details = payload.get("error", {})
        reasons = [
            item.get("reason")
            for item in details.get("errors", [])
            if item.get("reason")
        ]
        if reasons:
            reason = ", ".join(sorted(set(reasons)))
        elif details.get("status"):
            reason = str(details["status"])
        if details.get("message"):
            message = str(details["message"])
    except (AttributeError, UnicodeError, json.JSONDecodeError, TypeError):
        reason = f"HTTP {status}" if status else "HTTP error"
        message = "AdMob API returned an error whose details could not be decoded."
    return {"http_status": status, "reason": reason, "message": message}


def request_new_credentials() -> Credentials:
    if not CLIENT_FILE.is_file():
        raise FileNotFoundError("OAuth client JSON file was not found.")

    client = json.loads(CLIENT_FILE.read_text(encoding="utf-8"))
    if not isinstance(client, dict) or not isinstance(client.get("installed"), dict):
        raise ValueError("OAuth client JSON is not an installed-app client.")

    flow = InstalledAppFlow.from_client_secrets_file(str(CLIENT_FILE), SCOPES)
    print("Opening account selection for the requested Google account.")
    credentials = flow.run_local_server(
        port=0,
        open_browser=True,
        prompt="select_account consent",
        login_hint=EXPECTED_ACCOUNT,
        authorization_prompt_message="",
        success_message="Authorization complete. You may close this browser window.",
    )
    granted_scopes = getattr(credentials, "granted_scopes", None)
    if granted_scopes is None:
        granted_scopes = credentials.scopes
    if set(granted_scopes or []) != set(SCOPES):
        raise GoogleAuthError(
            "Google did not grant exactly the requested AdMob read-only scope."
        )
    return credentials


def get_credentials(reauthorize: bool) -> tuple[Credentials, bool]:
    if TOKEN_FILE.exists() and not reauthorize:
        token_data = json.loads(TOKEN_FILE.read_text(encoding="utf-8"))
        stored_scopes = token_data.get("scopes", [])
        if set(stored_scopes) != set(SCOPES):
            raise ValueError(
                "Existing token does not have exactly the requested read-only scope; "
                "it was left unchanged."
            )
        credentials = Credentials.from_authorized_user_file(
            str(TOKEN_FILE), scopes=SCOPES
        )
        if credentials.expired and credentials.refresh_token:
            credentials.refresh(Request())
        if not credentials.valid:
            raise GoogleAuthError(
                "Existing token is invalid; it was left unchanged."
            )
        return credentials, False

    return request_new_credentials(), True


def persist_credentials(credentials: Credentials) -> None:
    TOKEN_FILE.parent.mkdir(parents=True, exist_ok=True)
    descriptor, temporary_name = tempfile.mkstemp(
        prefix=".admob-token-", suffix=".tmp", dir=TOKEN_FILE.parent
    )
    temporary_path = Path(temporary_name)
    try:
        with os.fdopen(descriptor, "w", encoding="utf-8") as token_stream:
            token_stream.write(credentials.to_json())
            token_stream.flush()
            os.fsync(token_stream.fileno())
        os.replace(temporary_path, TOKEN_FILE)
    finally:
        if temporary_path.exists():
            temporary_path.unlink()


def list_all(
    resource: Any, response_key: str, **kwargs: Any
) -> tuple[list[dict[str, Any]], int]:
    records: list[dict[str, Any]] = []
    page_token = None
    page_count = 0
    while True:
        request_args = dict(kwargs, pageSize=100)
        if page_token:
            request_args["pageToken"] = page_token
        response = resource.list(**request_args).execute()
        page_count += 1
        records.extend(response.get(response_key, []))
        page_token = response.get("nextPageToken")
        if not page_token:
            return records, page_count


def write_reports(data: dict[str, Any]) -> None:
    (ROOT / "admob_existing_apps.json").write_text(
        json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
    )

    with (ROOT / "admob_connection_audit.csv").open(
        "w", encoding="utf-8-sig", newline=""
    ) as stream:
        writer = csv.DictWriter(
            stream,
            fieldnames=[
                "record_type",
                "oauth_authenticated",
                "api_availability",
                "publisher_account_retrieved",
                "account_count",
                "app_count",
                "expected_account",
                "authorized_account",
                "reauthorization_attempted",
                "reauthorization_succeeded",
                "replacement_token_saved",
                "previous_token_preserved",
                "http_method",
                "endpoint",
                "response_collection",
                "pages",
                "account_name",
                "publisher_id",
                "app_name",
                "app_id",
                "ad_unit_id",
                "platform",
                "http_status",
                "error_reason",
                "error_message",
            ],
        )
        writer.writeheader()
        writer.writerow(
            {
                "record_type": "connection_summary",
                "oauth_authenticated": data["oauthAuthenticated"],
                "api_availability": data["apiAvailability"],
                "publisher_account_retrieved": data["publisherAccountRetrieved"],
                "account_count": len(data["accounts"]),
                "app_count": len(data["apps"]),
                "expected_account": EXPECTED_ACCOUNT,
                "authorized_account": "Not exposed by requested scope",
                "reauthorization_attempted": data["reauthorizationAttempted"],
                "reauthorization_succeeded": data["reauthorizationSucceeded"],
                "replacement_token_saved": data["replacementTokenSaved"],
                "previous_token_preserved": data["previousTokenPreserved"],
            }
        )
        for account in data["accounts"]:
            writer.writerow(
                {
                    "record_type": "publisher_account",
                    "account_name": account.get("name", ""),
                    "publisher_id": account.get("publisherId", ""),
                }
            )
        for app in data["apps"]:
            writer.writerow(
                {
                    "record_type": "app",
                    "account_name": app.get("accountName", ""),
                    "publisher_id": app.get("publisherId", ""),
                    "app_name": app.get("displayName", ""),
                    "app_id": app.get("appId", ""),
                    "platform": app.get("platform", ""),
                }
            )
        for source, ids in data["localAdmobIds"].items():
            for admob_id in ids:
                writer.writerow(
                    {
                        "record_type": "local_admob_id",
                        "app_name": source,
                        "app_id": admob_id if "~" in admob_id else "",
                        "ad_unit_id": admob_id if "/" in admob_id else "",
                        "platform": "sample/test ID",
                    }
                )
        for request in data["apiRequests"]:
            writer.writerow(
                {
                    "record_type": "api_request",
                    "http_method": request["method"],
                    "endpoint": request["endpoint"],
                    "response_collection": request["responseCollection"],
                    "pages": request["pages"],
                }
            )
        for error in data["errors"]:
            writer.writerow(
                {
                    "record_type": error.get("stage", "error"),
                    "http_status": error.get("http_status", ""),
                    "error_reason": error.get("reason", ""),
                    "error_message": error.get("message", ""),
                }
            )

    appsc_apps = [
        app for app in data["apps"] if app.get("isAppscGroup2", False)
    ]
    lines = [
        "# AdMob read-only connection report",
        "",
        f"- Generated (UTC): {data['generatedAt']}",
        f"- OAuth authentication succeeded: {data['oauthAuthenticated']}",
        f"- Requested OAuth scope: `{SCOPE}`",
        f"- Expected Google account (user-provided): {EXPECTED_ACCOUNT}",
        "- Authorized Google account independently verified: No; the requested "
        "AdMob read-only scope does not expose the signed-in email address.",
        f"- Reauthorization attempted: {data['reauthorizationAttempted']}",
        f"- Reauthorization completed: {data['reauthorizationSucceeded']}",
        f"- Replacement token saved: {data['replacementTokenSaved']}",
        f"- Previous token preserved: {data['previousTokenPreserved']}",
        f"- AdMob API availability: {data['apiAvailability']}",
        f"- Publisher account retrieved: {data['publisherAccountRetrieved']}",
        f"- Publisher accounts found: {len(data['accounts'])}",
        f"- Existing AdMob apps found: {len(data['apps'])}",
        f"- Existing App IDs: {', '.join(app.get('appId', '') for app in data['apps']) or 'None'}",
        f"- APPSC Group 2 app found: {bool(appsc_apps)}",
        f"- APPSC Group 2 remote App IDs: {', '.join(app.get('appId', '') for app in appsc_apps) or 'None'}",
        "",
        "## Existing local AdMob configuration",
        "",
        "No Android source or AdMob settings were changed. The read-only local "
        "scan found these existing IDs:",
    ]
    for source, ids in data["localAdmobIds"].items():
        lines.append(f"- `{source}`: {', '.join(ids) if ids else 'No AdMob IDs found'}")
    lines.extend(
        [
            "",
            "The local values are reported as found; they were not replaced, "
                "recreated, or synchronized with the remote account. The observed "
                "IDs use Google's sample test publisher ID, not an account-specific "
                "publisher ID.",
            "",
            "## API/authentication errors",
            "",
        ]
    )
    if data["errors"]:
        for error in data["errors"]:
            status = (
                f"HTTP {error['http_status']}"
                if error.get("http_status")
                else error.get("reason", "Error")
            )
            lines.append(
                f"- {error.get('stage', 'request')}: {status} — "
                f"{error.get('message', 'No further details available.')}"
            )
    else:
        lines.append("- None.")
    lines.extend(
        [
            "",
            "Only read-only account and app-list endpoints were called. No apps, "
            "Ad Units, or monetization settings were created or changed.",
            "",
        ]
    )
    (ROOT / "admob_connection_status.md").write_text(
        "\n".join(lines), encoding="utf-8"
    )

    diagnostic_lines = [
        "# AdMob API discrepancy diagnostic",
        "",
        f"- Generated (UTC): {data['generatedAt']}",
        "- Confirmed API method: `GET https://admob.googleapis.com/v1/accounts`.",
        "- Confirmed accounts response collection: `account` (singular).",
        "- Confirmed apps response collection: `apps`.",
        "- Pagination uses `nextPageToken`; every page is requested.",
        "- The previous client parsed `accounts` (plural) instead of the API's "
        "`account` field. A successful response therefore appeared to contain "
        "zero publisher accounts. This is the confirmed cause of the earlier "
        "zero-account report.",
        f"- Granted OAuth scope: `{SCOPE}` only.",
        "- Account email cannot be read with this scope. Reauthorization uses "
        "`select_account` with the supplied email as a login hint; Google displays "
        "the account chooser for the user to confirm.",
        f"- Reauthorization attempted: {data['reauthorizationAttempted']}",
        f"- Reauthorization completed: {data['reauthorizationSucceeded']}",
        f"- Publisher accounts returned after authorization: {len(data['accounts'])}",
        f"- Apps returned: {len(data['apps'])}",
        f"- APPSC Group 2 identified: {bool(appsc_apps)}",
        f"- APPSC Group 2 App IDs: {', '.join(app.get('appId', '') for app in appsc_apps) or 'None'}",
        f"- Replacement token saved: {data['replacementTokenSaved']}",
        f"- Previous token preserved: {data['previousTokenPreserved']}",
        "",
        "No write endpoint was called. Existing apps, Ad Units, and Android "
        "configuration were not changed.",
        "",
    ]
    if data["errors"]:
        diagnostic_lines.extend(["## Errors", ""])
        for error in data["errors"]:
            diagnostic_lines.append(
                f"- {error.get('stage', 'request')}: "
                f"{error.get('reason', 'Error')} — "
                f"{error.get('message', 'No further details available.')}"
            )
        diagnostic_lines.append("")
    (ROOT / "admob_discrepancy_diagnostic.md").write_text(
        "\n".join(diagnostic_lines), encoding="utf-8"
    )


def normalize_name(value: str) -> str:
    return re.sub(r"[^a-z0-9]", "", value.lower())


def run(reauthorize: bool = False) -> int:
    token_existed = TOKEN_FILE.exists()
    data: dict[str, Any] = {
        "generatedAt": timestamp(),
        "oauthAuthenticated": False,
        "authorizedAccount": None,
        "expectedAccount": EXPECTED_ACCOUNT,
        "requestedScopes": SCOPES,
        "reauthorizationAttempted": reauthorize,
        "reauthorizationSucceeded": False,
        "replacementTokenSaved": False,
        "previousTokenPreserved": token_existed,
        "apiAvailability": "not checked",
        "publisherAccountRetrieved": False,
        "accounts": [],
        "apps": [],
        "apiRequests": [],
        "errors": [],
        "localAdmobIds": local_admob_ids(),
        "readOnly": True,
    }

    try:
        credentials, is_new_credentials = get_credentials(reauthorize)
        data["oauthAuthenticated"] = True
        data["reauthorizationSucceeded"] = reauthorize and is_new_credentials
    except (GoogleAuthError, OSError, ValueError, json.JSONDecodeError) as error:
        data["errors"].append(
            {
                "stage": "oauth",
                "reason": type(error).__name__,
                "message": "OAuth authorization could not be completed. "
                "The credential file and token values were not included.",
            }
        )
        write_reports(data)
        print(f"OAuth failed ({type(error).__name__}); reports were written.")
        return 1

    try:
        service = build("admob", "v1", credentials=credentials, cache_discovery=False)
        account_request = {
            "method": "GET",
            "endpoint": "https://admob.googleapis.com/v1/accounts",
            "responseCollection": "account",
            "pages": 0,
        }
        data["apiRequests"].append(account_request)
        accounts, account_pages = list_all(service.accounts(), "account")
        account_request["pages"] = account_pages
        data["accounts"] = accounts
        data["publisherAccountRetrieved"] = bool(accounts)
        data["apiAvailability"] = "available"
        for account in accounts:
            account_name = account.get("name", "")
            apps_request = {
                "method": "GET",
                "endpoint": f"https://admob.googleapis.com/v1/{account_name}/apps",
                "responseCollection": "apps",
                "pages": 0,
            }
            data["apiRequests"].append(apps_request)
            apps, app_pages = list_all(
                service.accounts().apps(), "apps", parent=account_name
            )
            apps_request["pages"] = app_pages
            for app in apps:
                display_name = (
                    app.get("manualAppInfo", {}).get("displayName")
                    or app.get("linkedAppInfo", {}).get("displayName")
                    or ""
                )
                data["apps"].append(
                    {
                        "accountName": account_name,
                        "publisherId": account.get("publisherId", ""),
                        "name": app.get("name", ""),
                        "appId": app.get("appId", ""),
                        "platform": app.get("platform", ""),
                        "displayName": display_name,
                        "isAppscGroup2": normalize_name(display_name).startswith(
                            "appscgroup2"
                        ),
                    }
                )
    except HttpError as error:
        summary = http_error_summary(error)
        data["apiAvailability"] = (
            "unavailable or not authorized"
            if summary.get("http_status") in (401, 403, 404)
            else "request failed"
        )
        data["errors"].append({"stage": "AdMob API", **summary})
    except (GoogleAuthError, OSError, TimeoutError, ValueError) as error:
        data["apiAvailability"] = "request failed"
        data["errors"].append(
            {
                "stage": "AdMob API",
                "reason": type(error).__name__,
                "message": "The read-only API request could not be completed.",
            }
        )

    if is_new_credentials:
        target_app_found = any(
            app.get("isAppscGroup2", False) for app in data["apps"]
        )
        if target_app_found and credentials.refresh_token:
            try:
                persist_credentials(credentials)
                data["replacementTokenSaved"] = True
                data["previousTokenPreserved"] = False
            except OSError as error:
                data["errors"].append(
                    {
                        "stage": "token storage",
                        "reason": type(error).__name__,
                        "message": "New authorization was not saved; the existing token was left in place.",
                    }
                )
        elif not credentials.refresh_token:
            data["errors"].append(
                {
                    "stage": "token storage",
                    "reason": "RefreshTokenNotReturned",
                    "message": "Google did not return a refresh token; the existing token was left in place.",
                }
            )
        else:
            data["errors"].append(
                {
                    "stage": "token storage",
                    "reason": "TargetAppNotConfirmed",
                    "message": "APPSC Group 2 was not found in this authorization, so the existing token was left in place.",
                }
            )

    write_reports(data)
    print(
        "Read-only AdMob check complete: "
        f"OAuth={data['oauthAuthenticated']}, "
        f"API={data['apiAvailability']}, "
        f"accounts={len(data['accounts'])}, apps={len(data['apps'])}, "
        f"token_replaced={data['replacementTokenSaved']}."
    )
    if data["errors"]:
        print(f"Errors recorded: {len(data['errors'])}.")
        return 1
    return 0


if __name__ == "__main__":
    try:
        parser = argparse.ArgumentParser()
        parser.add_argument(
            "--reauthorize",
            action="store_true",
            help="Open Google's account chooser and stage a new read-only token.",
        )
        sys.exit(run(reauthorize=parser.parse_args().reauthorize))
    except Exception as error:
        print(
            f"Unexpected {type(error).__name__}; no credential values were printed.",
            file=sys.stderr,
        )
        sys.exit(2)
