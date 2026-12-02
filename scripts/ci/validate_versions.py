#!/usr/bin/env python3
"""
Nexo Music — Application Version & Git History Integrity Validator.
Reads version.json and verifies:
1. Schema & channel separation (stable / beta).
2. Monotonic versionCode without reuse or regressions.
3. No identity mutation (versionCode / versionName) on previously released versions.
4. Git history completeness and Git tag integrity when running inside a Git repo.
"""

import argparse
import json
import os
import re
import subprocess
import sys
from pathlib import Path

SEMVER_PATTERN = re.compile(r"^\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?(?:\+[0-9A-Za-z.-]+)?$")


def run_git(args: list[str], cwd: Path) -> tuple[int, str]:
    proc = subprocess.run(
        ["git", *args],
        cwd=str(cwd),
        capture_output=True,
        text=True,
        check=False,
    )
    return proc.returncode, proc.stdout.strip()


def validate_structure(data: dict) -> list[str]:
    errors: list[str] = []
    required_top = ["schemaVersion", "appId", "activeChannel", "minimumSupportedVersionCode", "stable", "beta", "history"]
    for key in required_top:
        if key not in data:
            errors.append(f"Missing required field '{key}' in version.json.")

    if data.get("activeChannel") not in ("stable", "beta"):
        errors.append("activeChannel must be 'stable' or 'beta'.")

    min_vc = data.get("minimumSupportedVersionCode", 0)
    if not isinstance(min_vc, int) or min_vc < 1:
        errors.append("minimumSupportedVersionCode must be an integer >= 1.")

    seen_codes: dict[int, str] = {}
    for channel in ("stable", "beta"):
        block = data.get(channel, {})
        vc = block.get("versionCode")
        vn = block.get("versionName", "")
        tag = block.get("tag", "")
        if not isinstance(vc, int) or vc < 1:
            errors.append(f"{channel}.versionCode must be an integer >= 1.")
        else:
            if vc in seen_codes:
                errors.append(f"Duplicate versionCode {vc} shared between '{seen_codes[vc]}' and '{channel}'.")
            seen_codes[vc] = channel
            if isinstance(min_vc, int) and vc < min_vc:
                errors.append(f"{channel}.versionCode ({vc}) cannot be lower than minimumSupportedVersionCode ({min_vc}).")
        if not SEMVER_PATTERN.match(vn):
            errors.append(f"{channel}.versionName '{vn}' does not follow semantic versioning.")
        if channel == "stable" and "-" in vn:
            errors.append(f"stable.versionName '{vn}' must not include a prerelease suffix.")
        if channel == "beta" and "-beta" not in vn:
            errors.append(f"beta.versionName '{vn}' should contain '-beta' to isolate beta releases.")
        if tag != f"v{vn}":
            errors.append(f"{channel}.tag '{tag}' must match 'v{vn}'.")

    history = data.get("history", [])
    if not isinstance(history, list) or not history:
        errors.append("history must be a non-empty list.")
        return errors

    prev_vc = 0
    history_codes: dict[int, str] = {}
    history_names: dict[str, int] = {}
    sorted_history = sorted(history, key=lambda item: item.get("versionCode", 0))
    for entry in sorted_history:
        vc = entry.get("versionCode")
        vn = entry.get("versionName", "")
        ch = entry.get("channel")
        if ch not in ("stable", "beta"):
            errors.append(f"History entry '{vn}' has invalid channel '{ch}'.")
        if not isinstance(vc, int) or vc <= prev_vc:
            errors.append(f"History versionCode {vc} is not strictly monotonic (previous: {prev_vc}).")
        prev_vc = vc if isinstance(vc, int) else prev_vc
        if vn in history_names and history_names[vn] != vc:
            errors.append(f"History versionName '{vn}' changed versionCode ({history_names[vn]} -> {vc}).")
        if isinstance(vc, int):
            history_names[vn] = vc
            history_codes[vc] = vn

    max_hist_vc = max(history_codes.keys(), default=0)
    for channel in ("stable", "beta"):
        block = data.get(channel, {})
        vc = block.get("versionCode")
        vn = block.get("versionName")
        status = block.get("status", "draft")
        if status == "released" and vc not in history_codes:
            errors.append(f"Released {channel} version {vn} ({vc}) must be recorded in history.")
        if isinstance(vc, int) and vc < max_hist_vc and status != "released":
            errors.append(f"Current {channel}.versionCode ({vc}) is lower than max issued history versionCode ({max_hist_vc}).")

    return errors


def validate_git_history(data: dict, repo_root: Path, require_git: bool) -> tuple[list[str], list[str]]:
    errors: list[str] = []
    warnings: list[str] = []

    rc, inside = run_git(["rev-parse", "--is-inside-work-tree"], repo_root)
    if rc != 0 or inside != "true":
        msg = "Git repository not initialized; skipping Git history and tag checks."
        if require_git:
            errors.append(msg)
        else:
            warnings.append(msg)
        return errors, warnings

    rc, is_shallow = run_git(["rev-parse", "--is-shallow-repository"], repo_root)
    if rc == 0 and is_shallow == "true":
        msg = "Shallow Git repository detected; fetch full history (fetch-depth: 0) to validate version history."
        if require_git:
            errors.append(msg)
        else:
            warnings.append(msg)
        return errors, warnings

    rel_path = "version.json"
    rc, commits_raw = run_git(["log", "--format=%H", "--", rel_path], repo_root)
    historical_versions: dict[str, int] = {}
    historical_codes: dict[int, str] = {}

    if rc == 0 and commits_raw:
        commits = [c for c in commits_raw.splitlines() if c.strip()]
        for sha in reversed(commits):
            rc_show, content = run_git(["show", f"{sha}:{rel_path}"], repo_root)
            if rc_show != 0 or not content:
                continue
            try:
                past = json.loads(content)
            except json.JSONDecodeError:
                continue
            for ch in ("stable", "beta"):
                b = past.get(ch, {})
                if b.get("status") == "released":
                    p_vn = b.get("versionName")
                    p_vc = b.get("versionCode")
                    if p_vn and isinstance(p_vc, int):
                        if p_vn in historical_versions and historical_versions[p_vn] != p_vc:
                            errors.append(f"Git history violation: released version '{p_vn}' altered versionCode ({historical_versions[p_vn]} -> {p_vc}).")
                        if p_vc in historical_codes and historical_codes[p_vc] != p_vn:
                            errors.append(f"Git history violation: versionCode {p_vc} reused for '{p_vn}' (previously '{historical_codes[p_vc]}').")
                        historical_versions[p_vn] = p_vc
                        historical_codes[p_vc] = p_vn

    max_released_vc = max(historical_codes.keys(), default=0)
    for ch in ("stable", "beta"):
        b = data.get(ch, {})
        vc = b.get("versionCode")
        vn = b.get("versionName")
        status = b.get("status", "draft")
        if vn in historical_versions and historical_versions[vn] != vc:
            errors.append(f"Channel '{ch}' changed versionCode for released versionName '{vn}' ({historical_versions[vn]} -> {vc}).")
        if status != "released" and isinstance(vc, int) and vc <= max_released_vc:
            errors.append(f"Channel '{ch}' versionCode {vc} must be greater than highest released versionCode {max_released_vc}.")
        if status == "released":
            tag = b.get("tag", f"v{vn}")
            rc_tag, tag_sha = run_git(["rev-list", "-n", "1", tag], repo_root)
            if rc_tag != 0 or not tag_sha:
                errors.append(f"Released {ch} tag '{tag}' does not exist in Git.")

    return errors, warnings


def main() -> int:
    parser = argparse.ArgumentParser(description="Validate Nexo Music version.json and Git history.")
    parser.add_argument("--version-file", default="version.json")
    parser.add_argument("--require-git-history", action="store_true")
    args = parser.parse_args()

    version_path = Path(args.version_file).resolve()
    if not version_path.exists():
        print(f"ERROR: {version_path} not found.", file=sys.stderr)
        return 1

    with version_path.open("r", encoding="utf-8") as f:
        data = json.load(f)

    errors = validate_structure(data)
    git_errors, warnings = validate_git_history(data, version_path.parent, args.require_git_history)
    errors.extend(git_errors)

    for w in warnings:
        print(f"WARNING: {w}")

    if errors:
        for e in errors:
            print(f"ERROR: {e}", file=sys.stderr)
        return 1

    print(
        f"OK: version.json validated (stable={data['stable']['versionName']}[{data['stable']['versionCode']}], "
        f"beta={data['beta']['versionName']}[{data['beta']['versionCode']}])"
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
