#!/usr/bin/env python3
"""Create tenant Firebase projects and register catalog apps without changing the legacy project."""

from __future__ import annotations

import argparse
import csv
import hashlib
import json
import os
import subprocess
import sys
import tempfile
import time
from pathlib import Path
from typing import Any


ROOT = Path(__file__).resolve().parents[1]
APP_DIR = ROOT / "app"
CATALOG = APP_DIR / "src/main/assets/apps_config.json"
BASE_CONFIG = APP_DIR / "google-services.json"
REPORT = ROOT / "firebase-project-allocation-plan.csv"
MAX_APPS_PER_PROJECT = 30
MAX_TENANT_PROJECTS = 18
UNRELATED_PROJECT_ID = ""
FIELDS = [
    "app_config_id",
    "app_name",
    "package_name",
    "firebase_project_name",
    "firebase_project_id",
    "firebase_app_id",
    "registration_status",
    "project_batch",
    "reason",
]


def parse_cli_json(output: str) -> dict[str, Any]:
    start = output.find("{")
    if start < 0:
        raise ValueError("Firebase CLI did not return JSON")
    payload = json.loads(output[start:])
    if not isinstance(payload, dict):
        raise ValueError("Firebase CLI returned an unexpected JSON response")
    return payload


def run_firebase(*args: str, project: str | None = None) -> subprocess.CompletedProcess[str]:
    command = ["firebase", "--json", *args]
    if project:
        command.extend(["--project", project])
    return subprocess.run(
        command,
        cwd=ROOT,
        text=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        check=False,
    )


def require_success(result: subprocess.CompletedProcess[str], operation: str) -> dict[str, Any]:
    if result.returncode:
        raise RuntimeError(f"{operation} failed: {result.stdout[-1200:]}")
    payload = parse_cli_json(result.stdout)
    if payload.get("status") != "success":
        raise RuntimeError(f"{operation} failed: {payload.get('error', 'unknown Firebase CLI error')}")
    return payload


def read_catalog() -> list[dict[str, str]]:
    source: Any = json.loads(CATALOG.read_text(encoding="utf-8"))
    if not isinstance(source, list):
        raise ValueError(f"{CATALOG} must contain a JSON array")
    entries: list[dict[str, str]] = []
    for index, value in enumerate(source):
        if not isinstance(value, dict):
            raise ValueError(f"Catalog entry {index} must be an object")
        entry = {
            "id": str(value.get("id", "")).strip(),
            "name": str(value.get("name", "")).strip(),
            "package": str(value.get("package", "")).strip(),
        }
        if not all(entry.values()):
            raise ValueError(f"Catalog entry {index} is missing id, name, or package")
        entries.append(entry)
    for field in ("id", "name", "package"):
        values = [entry[field].casefold() for entry in entries]
        if len(values) != len(set(values)):
            raise ValueError(f"Catalog contains duplicate {field} values")
    return entries


def list_projects() -> dict[str, str]:
    payload = require_success(run_firebase("projects:list"), "Firebase project listing")
    rows = payload.get("result") or []
    if not isinstance(rows, list):
        raise RuntimeError("Firebase project listing returned an unexpected result")
    projects: dict[str, str] = {}
    for row in rows:
        if isinstance(row, dict) and row.get("projectId"):
            projects[str(row["projectId"])] = str(row.get("displayName") or row["projectId"])
    return projects


def list_apps(project_id: str) -> tuple[list[dict[str, str]], list[dict[str, str]]]:
    all_payload = require_success(
        run_firebase("apps:list", project=project_id),
        f"Listing Firebase apps in {project_id}",
    )
    android_payload = require_success(
        run_firebase("apps:list", "ANDROID", project=project_id),
        f"Listing Android apps in {project_id}",
    )
    all_rows = all_payload.get("result") or []
    android_rows = android_payload.get("result") or []
    if isinstance(all_rows, dict):
        all_rows = all_rows.get("apps") or []
    if isinstance(android_rows, dict):
        android_rows = android_rows.get("apps") or []
    if not isinstance(all_rows, list) or not isinstance(android_rows, list):
        raise RuntimeError(f"Firebase returned an unexpected app list for {project_id}")
    return all_rows, android_rows


def app_map(rows: list[dict[str, str]]) -> dict[str, dict[str, str]]:
    return {
        str(row.get("packageName")): {
            "app_id": str(row.get("appId") or ""),
            "display_name": str(row.get("displayName") or ""),
        }
        for row in rows
        if row.get("packageName")
    }


def project_allocation(catalog: list[dict[str, str]], base_project_id: str) -> list[dict[str, str]]:
    _, base_android_apps = list_apps(base_project_id)
    base_packages = {str(app.get("packageName", "")) for app in base_android_apps}
    remaining = [
        entry
        for entry in catalog
        if entry["package"] not in base_packages
    ]
    planned: list[dict[str, str]] = []
    for entry in catalog:
        if entry["package"] not in {app["package"] for app in remaining}:
            planned.append({
                **entry,
                "firebase_project_name": "Android Apps",
                "firebase_project_id": base_project_id,
                "project_batch": "EXISTING",
            })
    # Preserve pre-existing deterministic batch hashes for batches 1..17 (30 apps each),
    # and place all remaining apps in the final authorized project (Tenant 18).
    max_normal_apps = (MAX_TENANT_PROJECTS - 1) * MAX_APPS_PER_PROJECT
    offset = 0
    while offset < len(remaining):
        batch_number = offset // MAX_APPS_PER_PROJECT + 1
        if batch_number >= MAX_TENANT_PROJECTS:
            batch_entries = remaining[offset:]
            batch_number = MAX_TENANT_PROJECTS
            # Deterministic project ID hash matches the initial Tenant 18 project creation.
            seed_entries = remaining[max_normal_apps : max_normal_apps + MAX_APPS_PER_PROJECT]
            digest = hashlib.sha256(
                "|".join(entry["package"] for entry in seed_entries).encode("utf-8")
            ).hexdigest()[:7]
            offset = len(remaining)
        else:
            batch_entries = remaining[offset : offset + MAX_APPS_PER_PROJECT]
            digest = hashlib.sha256(
                "|".join(entry["package"] for entry in batch_entries).encode("utf-8")
            ).hexdigest()[:7]
            offset += len(batch_entries)

        batch_id = f"NEW-{batch_number:02d}"
        project_id = f"exam-apps-tenant-{batch_number:02d}-{digest}"
        project_name = f"Exam Apps Tenant {batch_number:02d}"
        if UNRELATED_PROJECT_ID and project_id == UNRELATED_PROJECT_ID:
            raise RuntimeError(f"Refusing to target unrelated Firebase project {project_id}")
        planned.extend(
            {
                **entry,
                "firebase_project_name": project_name,
                "firebase_project_id": project_id,
                "project_batch": batch_id,
            }
            for entry in batch_entries
        )
    return planned


def write_report(rows: list[dict[str, str]]) -> None:
    REPORT.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.NamedTemporaryFile(
        "w", newline="", encoding="utf-8", dir=REPORT.parent, delete=False
    ) as stream:
        temporary = Path(stream.name)
        writer = csv.DictWriter(stream, fieldnames=FIELDS, lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)
    os.replace(temporary, REPORT)


def create_project(project_id: str, display_name: str) -> None:
    result = run_firebase(
        "projects:create",
        "--display-name",
        display_name,
        project_id,
    )
    payload = require_success(result, f"Creating Firebase project {project_id}")
    created_id = str((payload.get("result") or {}).get("projectId") or "")
    if created_id != project_id:
        raise RuntimeError(
            f"Firebase created unexpected project ID '{created_id}' for requested '{project_id}'"
        )


def register_app(project_id: str, entry: dict[str, str]) -> dict[str, str]:
    for attempt in range(4):
        result = run_firebase(
            "apps:create",
            "ANDROID",
            entry["name"],
            "--package-name",
            entry["package"],
            project=project_id,
        )
        try:
            payload = require_success(result, f"Registering {entry['package']} in {project_id}")
        except RuntimeError as error:
            if "Failed to create Android app" not in str(error):
                raise

            _, android_apps = list_apps(project_id)
            already_created = app_map(android_apps).get(entry["package"])
            if already_created and already_created["app_id"]:
                return already_created
            if attempt == 3:
                raise error
            print(
                f"Firebase app provisioning failed transiently for {entry['package']}; "
                "waiting 65 seconds before retry."
            )
            time.sleep(65)
            continue

        app = payload.get("result") or {}
        if app.get("projectId") != project_id or app.get("packageName") != entry["package"]:
            raise RuntimeError(f"Firebase returned a mismatched app registration for {entry['package']}")
        app_id = str(app.get("appId") or "")
        if not app_id:
            raise RuntimeError(f"Firebase did not return an App ID for {entry['package']}")
        return {"app_id": app_id, "display_name": str(app.get("displayName") or entry["name"])}

    raise RuntimeError(f"Firebase registration retries exhausted for {entry['package']}")


def config_matches(config: dict[str, Any], project_id: str, app_id: str, entry: dict[str, str]) -> bool:
    if config.get("project_info", {}).get("project_id") != project_id:
        return False
    return any(
        client.get("client_info", {}).get("android_client_info", {}).get("package_name") == entry["package"]
        and client.get("client_info", {}).get("mobilesdk_app_id") == app_id
        for client in config.get("client", [])
    )


def export_project_config(project_id: str, app_id: str) -> dict[str, Any]:
    with tempfile.TemporaryDirectory(prefix="tenant-firebase-") as directory:
        temporary = Path(directory) / "google-services.json"
        result = run_firebase(
            "apps:sdkconfig",
            "ANDROID",
            app_id,
            "--out",
            str(temporary),
            project=project_id,
        )
        if result.returncode:
            raise RuntimeError(f"Exporting Google Services config from {project_id} failed: {result.stdout[-1200:]}")
        if not temporary.is_file():
            raise RuntimeError(f"Firebase did not write Google Services config for {project_id}")
        config = json.loads(temporary.read_text(encoding="utf-8"))
        if config.get("project_info", {}).get("project_id") != project_id:
            raise RuntimeError(
                f"Exported Google Services config belongs to {config.get('project_info', {}).get('project_id')}, "
                f"not {project_id}"
            )
        return config


def ensure_project_configs(
    project_id: str,
    entries: list[dict[str, str]],
    apps: dict[str, dict[str, str]],
) -> None:
    missing: list[dict[str, str]] = []
    for entry in entries:
        app = apps.get(entry["package"])
        if app is None or not app["app_id"]:
            raise RuntimeError(f"Firebase listing omitted App ID for {entry['package']}")
        destination = APP_DIR / "src/tenantFirebase" / entry["id"] / "google-services.json"
        if destination.is_file():
            existing = json.loads(destination.read_text(encoding="utf-8"))
            if not config_matches(existing, project_id, app["app_id"], entry):
                raise RuntimeError(
                    f"Existing config for {entry['id']} does not match its assigned project, package, and App ID; "
                    "preserving the file and stopping."
                )
        else:
            missing.append(entry)

    if not missing:
        return

    export_app_id = apps[entries[0]["package"]]["app_id"]
    config = export_project_config(project_id, export_app_id)
    if any(not config_matches(config, project_id, apps[entry["package"]]["app_id"], entry) for entry in entries):
        raise RuntimeError(f"Exported project config from {project_id} is missing one or more assigned Android apps")

    for entry in missing:
        destination = APP_DIR / "src/tenantFirebase" / entry["id"] / "google-services.json"
        destination.parent.mkdir(parents=True, exist_ok=True)
        staged = destination.with_suffix(".json.tmp")
        staged.write_text(json.dumps(config, indent=2) + "\n", encoding="utf-8")
        try:
            os.link(staged, destination)
        except FileExistsError:
            existing = json.loads(destination.read_text(encoding="utf-8"))
            if not config_matches(existing, project_id, apps[entry["package"]]["app_id"], entry):
                raise RuntimeError(
                    f"Config for {entry['id']} was created concurrently with a different Firebase identity."
                )
        finally:
            staged.unlink(missing_ok=True)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--batch", type=int, help="Process only one new project batch (1-based)")
    parser.add_argument("--dry-run", action="store_true", help="Validate and print the plan without Firebase writes")
    args = parser.parse_args()
    if args.batch is not None and args.batch < 1:
        parser.error("--batch must be a positive integer")

    try:
        catalog = read_catalog()
        base_config = json.loads(BASE_CONFIG.read_text(encoding="utf-8"))
        base_project_id = str(base_config["project_info"]["project_id"])
        projects = list_projects()
        if base_project_id not in projects:
            raise RuntimeError(f"Authenticated Firebase account cannot access original project {base_project_id}")

        _, base_android_apps = list_apps(base_project_id)
        if len(base_android_apps) != MAX_APPS_PER_PROJECT:
            raise RuntimeError(
                f"Original Firebase project has {len(base_android_apps)} Android registrations, "
                f"expected {MAX_APPS_PER_PROJECT}; refusing to touch it."
            )
        base_registered = app_map(base_android_apps)
        prior_rows: dict[str, dict[str, str]] = {}
        if REPORT.is_file():
            with REPORT.open(newline="", encoding="utf-8") as stream:
                prior_rows = {
                    row.get("app_config_id", ""): row
                    for row in csv.DictReader(stream)
                    if row.get("app_config_id")
                }

        planned = project_allocation(catalog, base_project_id)
        for entry in planned:
            prior = prior_rows.get(entry["id"])
            if prior and prior.get("reason", "").startswith("CAPACITY_OVERRIDE:"):
                if not all(prior.get(field) for field in (
                    "firebase_project_name",
                    "firebase_project_id",
                    "project_batch",
                )) or not prior["project_batch"].startswith("NEW-"):
                    raise RuntimeError(f"Invalid capacity override for {entry['id']}")
                entry["firebase_project_name"] = prior["firebase_project_name"]
                entry["firebase_project_id"] = prior["firebase_project_id"]
                entry["project_batch"] = prior["project_batch"]

        catalog_packages = {entry["package"] for entry in catalog}
        base_catalog_packages = catalog_packages & set(base_registered)
        remaining_count = len(catalog) - len(base_catalog_packages)
        if len(catalog) != 270 or len(catalog_packages) != 270:
            raise RuntimeError(f"Expected 270 unique catalog apps; found {len(catalog)} entries")
        if len(base_catalog_packages) != 29:
            raise RuntimeError(
                f"Original project contains {len(base_catalog_packages)} catalog packages, expected 29; "
                "refusing to alter allocation."
            )
        if len(planned) != len(catalog):
            raise RuntimeError("Allocation plan does not cover the complete app catalog")

        report: list[dict[str, str]] = []
        for entry in planned:
            existing = base_registered.get(entry["package"]) if entry["project_batch"] == "EXISTING" else None
            row = {
                "app_config_id": entry["id"],
                "app_name": entry["name"],
                "package_name": entry["package"],
                "firebase_project_name": entry["firebase_project_name"],
                "firebase_project_id": entry["firebase_project_id"],
                "firebase_app_id": existing["app_id"] if existing else "",
                "registration_status": "REGISTERED" if existing else "PENDING",
                "project_batch": entry["project_batch"],
                "reason": "",
            }
            prior = prior_rows.get(entry["id"])
            if (
                prior
                and prior.get("firebase_project_id") == entry["firebase_project_id"]
                and prior.get("reason", "").startswith("CAPACITY_OVERRIDE:")
            ):
                row["reason"] = prior["reason"]
            if (
                prior
                and prior.get("firebase_project_id") == entry["firebase_project_id"]
                and prior.get("registration_status") == "REGISTERED"
                and prior.get("firebase_app_id")
            ):
                row["firebase_app_id"] = prior["firebase_app_id"]
                row["registration_status"] = "REGISTERED"
            report.append(row)
        if args.dry_run:
            new_projects = [row for row in report if row["project_batch"].startswith("NEW-")]
            batches = sorted({row["project_batch"] for row in new_projects})
            print(
                f"Validated {len(catalog)} apps: {len(base_catalog_packages)} already in the "
                f"preserved original project; {remaining_count} apps allocated to {len(batches)} new projects."
            )
            for batch in batches:
                members = [row for row in new_projects if row["project_batch"] == batch]
                print(f"{batch}: {len(members)} apps -> {members[0]['firebase_project_id']}")
            return 0

        selected_batches = sorted({
            row["project_batch"] for row in report if row["project_batch"].startswith("NEW-")
        })
        if args.batch is not None:
            selected_batches = [batch for batch in selected_batches if batch == f"NEW-{args.batch:02d}"]
            if not selected_batches:
                raise ValueError(f"New project batch {args.batch} does not exist")

        write_report(report)
        global_registered: dict[str, str] = {}
        for project_id in projects:
            if project_id == base_project_id:
                continue
            _, apps = list_apps(project_id)
            for app in apps:
                package = str(app.get("packageName") or "")
                if package in catalog_packages:
                    global_registered[package] = project_id

        existing_rows = [row for row in report if row["project_batch"] == "EXISTING"]
        existing_entries = [next(item for item in catalog if item["id"] == row["app_config_id"]) for row in existing_rows]
        ensure_project_configs(base_project_id, existing_entries, base_registered)
        for row in existing_rows:
            row["firebase_app_id"] = base_registered[row["package_name"]]["app_id"]
            row["registration_status"] = "REGISTERED"
        write_report(report)

        for batch in selected_batches:
            batch_rows = [row for row in report if row["project_batch"] == batch]
            project_id = batch_rows[0]["firebase_project_id"]
            project_name = batch_rows[0]["firebase_project_name"]
            if project_id not in projects:
                create_project(project_id, project_name)
                projects[project_id] = project_name
                print(f"Created Firebase project {project_name} ({project_id})")
            all_project_apps, android_apps = list_apps(project_id)
            registered = app_map(android_apps)
            if len(all_project_apps) > MAX_APPS_PER_PROJECT:
                raise RuntimeError(
                    f"{project_id} already has {len(all_project_apps)} Firebase apps; "
                    f"the maximum is {MAX_APPS_PER_PROJECT}."
                )
            for row in batch_rows:
                entry = next(item for item in catalog if item["id"] == row["app_config_id"])
                package = entry["package"]
                assigned_elsewhere = global_registered.get(package)
                if assigned_elsewhere and assigned_elsewhere != project_id:
                    raise RuntimeError(
                        f"{package} is already registered in {assigned_elsewhere}; "
                        f"refusing to create a duplicate in {project_id}."
                    )
                app = registered.get(package)
                is_final_tenant_project = (batch == f"NEW-{MAX_TENANT_PROJECTS:02d}")
                if app is None:
                    if not is_final_tenant_project and len(all_project_apps) >= MAX_APPS_PER_PROJECT:
                        raise RuntimeError(
                            f"Refusing to exceed {MAX_APPS_PER_PROJECT} Firebase apps in {project_id}."
                        )
                    app = register_app(project_id, entry)
                    registered[package] = app
                    all_project_apps.append({"appId": app["app_id"]})
                    print(f"Registered {entry['id']} in {project_id}")
                elif not app["app_id"]:
                    raise RuntimeError(f"Firebase app listing omitted App ID for {package}")
                row["firebase_app_id"] = app["app_id"]
                row["registration_status"] = "REGISTERED_CONFIG_PENDING"
                row["reason"] = ""
                write_report(report)
                global_registered[package] = project_id
            batch_entries = [next(item for item in catalog if item["id"] == row["app_config_id"]) for row in batch_rows]
            ensure_project_configs(project_id, batch_entries, registered)
            for row in batch_rows:
                row["registration_status"] = "REGISTERED"
                row["reason"] = ""
                write_report(report)
                print(f"Verified config for {row['app_config_id']} ({row['package_name']})")

        if args.batch is None:
            missing = [
                row for row in report
                if row["project_batch"].startswith("NEW-") and row["registration_status"] != "REGISTERED"
            ]
            if missing:
                raise RuntimeError(f"{len(missing)} app registrations/configurations remain incomplete")
        print(f"Registration report updated: {REPORT}")
        return 0
    except (OSError, KeyError, json.JSONDecodeError, ValueError, RuntimeError) as error:
        print(f"Firebase tenant registration stopped safely: {error}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
