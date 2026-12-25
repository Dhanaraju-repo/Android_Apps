#!/usr/bin/env python3
"""Validate the authoritative Android app registry and create the build matrix."""

from __future__ import annotations

import argparse
import csv
import json
import re
from collections import Counter, defaultdict
from pathlib import Path
from typing import Any


EXPECTED_APP_COUNT = 268
EXPECTED_FIREBASE_PROJECT_COUNT = 9


def fail(message: str) -> None:
    raise SystemExit(f"ERROR: {message}")


def state_slug(category: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", category.lower()).strip("-")


def read_json(path: Path) -> Any:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        fail(f"Cannot read valid JSON from {path}: {exc}")


def validate_registry(
    registry_path: Path,
    catalog_path: Path,
    firebase_root: Path,
    projects_path: Path,
) -> tuple[list[dict[str, str]], dict[str, dict[str, str]]]:
    try:
        with registry_path.open(encoding="utf-8", newline="") as handle:
            rows = list(csv.DictReader(handle))
    except OSError as exc:
        fail(f"Cannot read registry {registry_path}: {exc}")

    app_ids = [str(row.get("app_id", "")).strip() for row in rows]
    duplicates = sorted(app_id for app_id, count in Counter(app_ids).items() if count > 1)
    if len(rows) != EXPECTED_APP_COUNT:
        fail(
            f"Registry must contain exactly {EXPECTED_APP_COUNT} apps; "
            f"found {len(rows)}"
        )
    if duplicates:
        fail(f"Duplicate app IDs in registry: {', '.join(duplicates)}")
    if len(set(app_ids)) != EXPECTED_APP_COUNT:
        fail("Registry contains duplicate or blank app IDs")

    missing_state = [
        app_id
        for app_id, row in zip(app_ids, rows)
        if not str(row.get("category", "")).strip()
    ]
    if missing_state:
        fail(f"Missing state mappings for: {', '.join(missing_state)}")

    required_fields = (
        "app_id",
        "category",
        "package_name",
        "firebase_project_id",
        "firebase_project_number",
        "firebase_auth_tenant_id",
    )
    missing_fields = [
        f"{row.get('app_id', '<blank>')}: {field}"
        for row in rows
        for field in required_fields
        if not str(row.get(field, "")).strip()
    ]
    if missing_fields:
        fail(f"Missing required registry fields: {', '.join(missing_fields)}")

    catalog = read_json(catalog_path)
    if not isinstance(catalog, list):
        fail(f"App catalog {catalog_path} must contain a JSON array")
    catalog_by_id = {
        str(item.get("id", "")).strip(): item
        for item in catalog
        if isinstance(item, dict)
    }
    catalog_mismatches: list[str] = []
    for row in rows:
        app_id = row["app_id"].strip()
        item = catalog_by_id.get(app_id)
        if item is None:
            catalog_mismatches.append(f"{app_id}: missing from app config")
            continue
        expected = {
            "package": row["package_name"].strip(),
            "category": row["category"].strip(),
            "firebaseProjectId": row["firebase_project_id"].strip(),
            "firebaseProjectNumber": row["firebase_project_number"].strip(),
            "firebaseAuthTenantId": row["firebase_auth_tenant_id"].strip(),
        }
        for key, value in expected.items():
            actual = str(item.get(key, "")).strip()
            if actual != value:
                catalog_mismatches.append(
                    f"{app_id}: {key} expected '{value}', found '{actual}'"
                )
    if catalog_mismatches:
        fail(
            "Authoritative registry does not match app configuration: "
            + "; ".join(catalog_mismatches)
        )

    projects_data = read_json(projects_path)
    projects = projects_data.get("projects") if isinstance(projects_data, dict) else None
    if not isinstance(projects, list):
        fail(f"Firebase project manifest {projects_path} is invalid")
    project_ids = {
        str(project.get("projectId", "")).strip()
        for project in projects
        if isinstance(project, dict)
    }
    if len(project_ids) != EXPECTED_FIREBASE_PROJECT_COUNT:
        fail(
            "Firebase project manifest must contain exactly "
            f"{EXPECTED_FIREBASE_PROJECT_COUNT} unique projects; "
            f"found {len(project_ids)}"
        )

    registry_projects = {
        row["firebase_project_id"].strip()
        for row in rows
    }
    if registry_projects != project_ids:
        fail(
            "Registry Firebase projects do not match firebase-projects.json: "
            f"missing={sorted(project_ids - registry_projects)}, "
            f"unexpected={sorted(registry_projects - project_ids)}"
        )

    firebase_packages: dict[str, set[str]] = {}
    missing_firebase: list[str] = []
    for project_id in sorted(project_ids):
        config_path = firebase_root / project_id / "google-services.json"
        config = read_json(config_path)
        project_info = config.get("project_info") if isinstance(config, dict) else None
        actual_project_id = (
            str(project_info.get("project_id", "")).strip()
            if isinstance(project_info, dict)
            else ""
        )
        if actual_project_id != project_id:
            missing_firebase.append(
                f"{project_id}: project_id expected '{project_id}', "
                f"found '{actual_project_id}'"
            )
        clients = config.get("client") if isinstance(config, dict) else None
        packages: set[str] = set()
        if isinstance(clients, list):
            for client in clients:
                if not isinstance(client, dict):
                    continue
                client_info = client.get("client_info")
                android_info = (
                    client_info.get("android_client_info")
                    if isinstance(client_info, dict)
                    else None
                )
                if isinstance(android_info, dict):
                    package_name = str(android_info.get("package_name", "")).strip()
                    if package_name:
                        packages.add(package_name)
        firebase_packages[project_id] = packages
    for row in rows:
        app_id = row["app_id"].strip()
        project_id = row["firebase_project_id"].strip()
        package_name = row["package_name"].strip()
        if package_name not in firebase_packages.get(project_id, set()):
            missing_firebase.append(
                f"{app_id}: package '{package_name}' missing from "
                f"{project_id}/google-services.json"
            )
    if missing_firebase:
        fail("Missing/invalid Firebase configurations: " + "; ".join(missing_firebase))

    normalized_rows = [
        {
            "app_id": row["app_id"].strip(),
            "category": row["category"].strip(),
            "package_name": row["package_name"].strip(),
            "firebase_project_id": row["firebase_project_id"].strip(),
            "firebase_project_number": row["firebase_project_number"].strip(),
            "firebase_auth_tenant_id": row["firebase_auth_tenant_id"].strip(),
        }
        for row in rows
    ]
    by_id = {row["app_id"]: row for row in normalized_rows}

    config_ids = set(catalog_by_id)
    registered_ids = set(by_id)
    ignored = sorted(config_ids - registered_ids)
    print(
        "Registry validation: "
        f"{len(normalized_rows)} unique registered apps; "
        f"{len(project_ids)} Firebase projects"
    )
    if ignored:
        print(
            "Non-registered app config entries ignored (preserved Firebase "
            f"registrations): {', '.join(ignored)}"
        )

    return normalized_rows, by_id


def parse_selected_apps(raw: str) -> list[str]:
    values = [value for value in re.split(r"[,\s]+", raw.strip()) if value]
    duplicates = sorted(app_id for app_id, count in Counter(values).items() if count > 1)
    if duplicates:
        fail(f"Duplicate selected app IDs: {', '.join(duplicates)}")
    return values


def create_matrix(
    rows: list[dict[str, str]],
    by_id: dict[str, dict[str, str]],
    scope: str,
    state: str,
    selected_raw: str,
) -> dict[str, Any]:
    state_groups: dict[str, list[dict[str, str]]] = defaultdict(list)
    for row in rows:
        state_groups[state_slug(row["category"])].append(row)

    if scope == "ALL_APPS":
        selected_rows = rows
    elif scope == "STATE_WISE":
        normalized_state = state.strip().lower()
        available = sorted(state_groups)
        if normalized_state not in state_groups:
            fail(
                f"Unknown STATE '{state}'. Available states: "
                + ", ".join(available)
            )
        selected_rows = state_groups[normalized_state]
    elif scope == "SELECTED_APPS":
        selected_ids = parse_selected_apps(selected_raw)
        if not selected_ids:
            fail("SELECTED_APPS must contain at least one app ID")
        invalid = sorted(set(selected_ids) - set(by_id))
        if invalid:
            fail(f"Invalid or unregistered selected app IDs: {', '.join(invalid)}")
        selected_rows = [by_id[app_id] for app_id in selected_ids]
    else:
        fail(f"Invalid BUILD_SCOPE '{scope}'")

    selected_states: dict[str, list[dict[str, str]]] = defaultdict(list)
    for row in selected_rows:
        selected_states[state_slug(row["category"])].append(row)

    include = []
    for state_name in sorted(selected_states):
        app_entries = [
            {
                "id": row["app_id"],
                "firebase_project_id": row["firebase_project_id"],
            }
            for row in selected_states[state_name]
        ]
        include.append(
            {
                "state": state_name,
                "apps": json.dumps(app_entries, separators=(",", ":")),
            }
        )

    matrix = {"include": include}
    print(
        f"Build selection: {len(selected_rows)} apps across "
        f"{len(include)} states ({scope})"
    )
    return matrix


def append_github_output(path: Path, name: str, value: str) -> None:
    with path.open("a", encoding="utf-8") as handle:
        handle.write(f"{name}={value}\n")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--registry", type=Path, required=True)
    parser.add_argument("--catalog", type=Path, required=True)
    parser.add_argument("--firebase-root", type=Path, required=True)
    parser.add_argument("--projects", type=Path, required=True)
    parser.add_argument("--scope", required=True)
    parser.add_argument("--state", default="")
    parser.add_argument("--selected-apps", default="")
    parser.add_argument("--github-output", type=Path)
    args = parser.parse_args()

    rows, by_id = validate_registry(
        args.registry,
        args.catalog,
        args.firebase_root,
        args.projects,
    )
    matrix = create_matrix(
        rows,
        by_id,
        args.scope,
        args.state,
        args.selected_apps,
    )
    matrix_json = json.dumps(matrix, separators=(",", ":"))
    if args.github_output:
        append_github_output(args.github_output, "matrix_json", matrix_json)
    else:
        print(matrix_json)


if __name__ == "__main__":
    main()
