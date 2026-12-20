#!/usr/bin/env python3
"""Register all configured Android tenants in the existing Firebase project."""

from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor, as_completed
import csv
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path
from typing import Any


ROOT = Path(__file__).resolve().parents[1]
APP_DIR = ROOT / "app"
CATALOG = APP_DIR / "src/main/assets/apps_config.json"
GOOGLE_SERVICES = APP_DIR / "google-services.json"
PROJECT_ID = json.loads(GOOGLE_SERVICES.read_text(encoding="utf-8"))["project_info"]["project_id"]
REPORT = APP_DIR / "build/reports/firebase-app-registration-report.csv"


def load_catalog() -> list[dict[str, str]]:
    entries: Any = json.loads(CATALOG.read_text(encoding="utf-8"))
    if not isinstance(entries, list):
        raise ValueError(f"{CATALOG} must contain a JSON array")
    result: list[dict[str, str]] = []
    for index, value in enumerate(entries):
        if not isinstance(value, dict):
            raise ValueError(f"Catalog entry {index} must be an object")
        entry = {
            "id": str(value.get("id", "")).strip(),
            "name": str(value.get("name", "")).strip(),
            "package": str(value.get("package", "")).strip(),
        }
        if not all(entry.values()):
            raise ValueError(f"Catalog entry {index} is missing id, name, or package")
        result.append(entry)
    for field in ("id", "name", "package"):
        values = [entry[field].casefold() for entry in result]
        if len(values) != len(set(values)):
            raise ValueError(f"Duplicate {field} values in {CATALOG}")
    return result


def run_firebase(*args: str) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        ["firebase", *args, "--project", PROJECT_ID, "--json"],
        cwd=ROOT,
        text=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        check=False,
    )


def parse_cli_json(output: str) -> dict[str, Any]:
    start = output.find("{")
    if start < 0:
        raise ValueError("Firebase CLI did not return JSON")
    value = json.loads(output[start:])
    if not isinstance(value, dict):
        raise ValueError("Firebase CLI returned an unexpected JSON response")
    return value


def list_registered_apps() -> tuple[dict[str, dict[str, str]], int]:
    result = run_firebase("apps:list")
    if result.returncode:
        raise RuntimeError(f"Firebase apps:list failed: {result.stdout[-1500:]}")
    payload = parse_cli_json(result.stdout)
    if payload.get("status") != "success":
        raise RuntimeError(f"Firebase apps:list failed: {payload.get('error', 'unknown error')}")
    rows = payload.get("result") or []
    if isinstance(rows, dict):
        rows = rows.get("apps") or []
    if not isinstance(rows, list):
        raise RuntimeError("Firebase apps:list returned an unexpected app list")
    android_result = run_firebase("apps:list", "ANDROID")
    if android_result.returncode:
        raise RuntimeError(f"Firebase Android apps:list failed: {android_result.stdout[-1500:]}")
    android_payload = parse_cli_json(android_result.stdout)
    if android_payload.get("status") != "success":
        raise RuntimeError(
            f"Firebase Android apps:list failed: {android_payload.get('error', 'unknown error')}"
        )
    android_rows = android_payload.get("result") or []
    if isinstance(android_rows, dict):
        android_rows = android_rows.get("apps") or []
    if not isinstance(android_rows, list):
        raise RuntimeError("Firebase Android apps:list returned an unexpected app list")
    apps: dict[str, dict[str, str]] = {}
    for row in android_rows:
        package = str(row.get("packageName", "")).strip()
        if package:
            apps[package] = {
                "app_id": str(row.get("appId", "")),
                "display_name": str(row.get("displayName", "")),
            }
    return apps, len(rows)


def create_app(entry: dict[str, str]) -> dict[str, str]:
    result = run_firebase(
        "apps:create",
        "ANDROID",
        entry["name"],
        "--package-name",
        entry["package"],
    )
    if result.returncode:
        raise RuntimeError(f"Firebase app creation failed: {result.stdout[-1500:]}")
    payload = parse_cli_json(result.stdout)
    if payload.get("status") != "success":
        raise RuntimeError(f"Firebase app creation failed: {payload.get('error', 'unknown error')}")
    app = payload.get("result") or {}
    if app.get("projectId") != PROJECT_ID:
        raise RuntimeError("Firebase returned an app from a different project")
    if app.get("packageName") != entry["package"]:
        raise RuntimeError("Firebase returned an app with a different package ID")
    return {
        "app_id": str(app.get("appId", "")),
        "display_name": str(app.get("displayName", "")),
    }


def save_report(report_path: Path, rows: list[dict[str, str]]) -> None:
    report_path.parent.mkdir(parents=True, exist_ok=True)
    with report_path.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.DictWriter(
            stream,
            fieldnames=["id", "name", "package", "firebase_app_id", "status", "reason"],
        )
        writer.writeheader()
        writer.writerows(rows)


def export_shared_config(expected_packages: set[str], firebase_app_id: str) -> None:
    existing = json.loads(GOOGLE_SERVICES.read_text(encoding="utf-8"))
    existing_project_id = existing["project_info"]["project_id"]
    existing_packages = {
        client.get("client_info", {}).get("android_client_info", {}).get("package_name")
        for client in existing.get("client", [])
    }

    with tempfile.TemporaryDirectory(prefix="firebase-apps-") as temp_dir:
        config_path = Path(temp_dir) / "google-services.json"
        result = run_firebase(
            "apps:sdkconfig",
            "ANDROID",
            firebase_app_id,
            "--out",
            str(config_path),
        )
        if result.returncode:
            raise RuntimeError(f"Firebase SDK config export failed: {result.stdout[-1500:]}")
        if not config_path.is_file():
            raise RuntimeError("Firebase CLI did not write the aggregate Google Services config")

        updated = json.loads(config_path.read_text(encoding="utf-8"))
        updated_project_id = updated.get("project_info", {}).get("project_id")
        updated_packages = {
            client.get("client_info", {}).get("android_client_info", {}).get("package_name")
            for client in updated.get("client", [])
        }
        if updated_project_id != existing_project_id:
            raise RuntimeError("Refusing to replace google-services.json with a different Firebase project")
        missing = expected_packages - updated_packages
        if missing:
            raise RuntimeError(
                f"Aggregate config is missing {len(missing)} Android apps; refusing to replace the current file"
            )
        if not existing_packages.issubset(updated_packages):
            raise RuntimeError("Aggregate config would remove an existing Android app; refusing to replace it")

        staged = GOOGLE_SERVICES.with_suffix(".json.tmp")
        staged.write_text(json.dumps(updated, indent=2) + "\n", encoding="utf-8")
        os.replace(staged, GOOGLE_SERVICES)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--app", help="Register one exact catalog app ID; defaults to all configured apps")
    parser.add_argument("--report", type=Path, default=REPORT)
    parser.add_argument("--workers", type=int, default=12, help="Maximum concurrent Firebase registrations")
    parser.add_argument(
        "--max-apps",
        type=int,
        default=30,
        help="Current approved total Firebase app limit for the project",
    )
    args = parser.parse_args()
    if args.workers < 1 or args.workers > 20:
        parser.error("--workers must be between 1 and 20")
    if args.max_apps < 1:
        parser.error("--max-apps must be at least 1")

    try:
        catalog = load_catalog()
        registered, registered_count = list_registered_apps()
    except (OSError, json.JSONDecodeError, ValueError, RuntimeError) as error:
        print(f"Firebase registration preflight failed: {error}", file=sys.stderr)
        return 2

    selected = catalog if not args.app else [entry for entry in catalog if entry["id"] == args.app]
    if not selected:
        print(f"Unknown app config ID: {args.app}", file=sys.stderr)
        return 2
    report_path = args.report if args.report.is_absolute() else ROOT / args.report
    available_slots = max(0, args.max_apps - registered_count)
    entries_to_register = [
        entry for entry in selected if entry["package"] not in registered
    ][:available_slots]
    packages_to_register = {entry["package"] for entry in entries_to_register}
    completed_rows: dict[str, dict[str, str]] = {}
    for entry in selected:
        existing_app = registered.get(entry["package"])
        if existing_app is not None:
            completed_rows[entry["id"]] = {
                "id": entry["id"],
                "name": entry["name"],
                "package": entry["package"],
                "firebase_app_id": existing_app["app_id"],
                "status": "EXISTING",
                "reason": "",
            }
        elif entry["package"] not in packages_to_register:
            completed_rows[entry["id"]] = {
                "id": entry["id"],
                "name": entry["name"],
                "package": entry["package"],
                "firebase_app_id": "",
                "status": "BLOCKED_QUOTA",
                "reason": (
                    f"Project already has {registered_count} Firebase apps; the approved limit is "
                    f"{args.max_apps}. Increase the Firebase app limit before registering this app."
                ),
            }

    def register(entry: dict[str, str]) -> dict[str, str]:
        row = {
            "id": entry["id"],
            "name": entry["name"],
            "package": entry["package"],
            "firebase_app_id": "",
            "status": "FAILED",
            "reason": "",
        }
        try:
            firebase_app = registered.get(entry["package"])
            if firebase_app is None:
                firebase_app = create_app(entry)
                row["status"] = "CREATED"
            else:
                row["status"] = "EXISTING"
            row["firebase_app_id"] = firebase_app["app_id"]
            if not row["firebase_app_id"]:
                raise RuntimeError("Firebase app listing did not include an app ID")
        except (OSError, RuntimeError, ValueError, json.JSONDecodeError) as error:
            row["reason"] = str(error)
        if row["status"] == "FAILED":
            print(f"FAILED {entry['id']} ({entry['package']}): {row['reason']}", file=sys.stderr)
        return row

    if completed_rows:
        save_report(
            report_path,
            [completed_rows[entry["id"]] for entry in selected if entry["id"] in completed_rows],
        )
    with ThreadPoolExecutor(max_workers=args.workers) as executor:
        futures = {
            executor.submit(register, entry): entry
            for entry in entries_to_register
        }
        for index, future in enumerate(as_completed(futures), start=1):
            entry = futures[future]
            try:
                row = future.result()
            except (OSError, RuntimeError, ValueError, json.JSONDecodeError) as error:
                row = {
                    "id": entry["id"],
                    "name": entry["name"],
                    "package": entry["package"],
                    "firebase_app_id": "",
                    "status": "FAILED",
                    "reason": str(error),
                }
                print(f"FAILED {entry['id']} ({entry['package']}): {row['reason']}", file=sys.stderr)
            if row["status"] != "FAILED":
                registered[entry["package"]] = {
                    "app_id": row["firebase_app_id"],
                    "display_name": row["name"],
                }
            completed_rows[entry["id"]] = row
            ordered_rows = [completed_rows[item["id"]] for item in selected if item["id"] in completed_rows]
            save_report(report_path, ordered_rows)
            if index % 10 == 0 or index == len(entries_to_register):
                print(f"Processed {index}/{len(entries_to_register)} apps selected for registration")

    rows = [completed_rows[entry["id"]] for entry in selected]

    created = sum(row["status"] == "CREATED" for row in rows)
    failed = sum(row["status"] == "FAILED" for row in rows)
    blocked = sum(row["status"] == "BLOCKED_QUOTA" for row in rows)
    existing = sum(row["status"] == "EXISTING" for row in rows)
    print(
        f"Firebase registrations: {created} created, {existing} already existed, "
        f"{blocked} blocked by app limit, {failed} failed."
    )

    if failed == 0 and not args.app and registered:
        registered_tenant_packages = {
            entry["package"] for entry in catalog if entry["package"] in registered
        }
        if registered_tenant_packages:
            try:
                export_app_id = next(
                    registered[package]["app_id"]
                    for package in sorted(registered_tenant_packages)
                    if registered[package]["app_id"]
                )
                export_shared_config(registered_tenant_packages, export_app_id)
                print(
                    f"Updated {GOOGLE_SERVICES.relative_to(ROOT)} with {len(registered_tenant_packages)} registered "
                    f"tenant configurations from Firebase project {PROJECT_ID}."
                )
            except (OSError, json.JSONDecodeError, RuntimeError) as error:
                print(f"Registration report generated, but aggregate config export failed: {error}", file=sys.stderr)
                return 1

    return 1 if failed or blocked else 0


if __name__ == "__main__":
    raise SystemExit(main())
