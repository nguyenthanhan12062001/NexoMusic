#!/usr/bin/env python3
"""
Nexo Music — GitHub Workflow Lifecycle Validator & Independent Rollback Utility.
Manages .github/workflows/, .github/actions/, .github/workflow-version.json, and scripts/ci/
independently from application source code and app release tags.
"""

import argparse
import json
import re
import subprocess
import sys
from pathlib import Path

WORKFLOW_PATHS = [".github/workflows", ".github/actions", ".github/workflow-version.json", "scripts/ci"]


def check_yaml_basic(path: Path) -> list[str]:
    errors: list[str] = []
    text = path.read_text(encoding="utf-8")
    try:
        import yaml  # type: ignore
        parsed = yaml.safe_load(text)
        if not isinstance(parsed, dict):
            errors.append(f"{path}: top-level YAML must be a mapping.")
            return errors
    except ImportError:
        parsed = None

    if "\t" in text:
        errors.append(f"{path}: tabs are invalid in YAML.")
    if "permissions:" not in text and path.parent.name == "workflows":
        errors.append(f"{path}: explicit least-privilege 'permissions:' block is required.")

    # Verify job needs references when PyYAML is available
    if isinstance(parsed, dict) and "jobs" in parsed and isinstance(parsed["jobs"], dict):
        jobs = parsed["jobs"]
        for job_id, job_cfg in jobs.items():
            if not isinstance(job_cfg, dict):
                continue
            needs = job_cfg.get("needs", [])
            if isinstance(needs, str):
                needs = [needs]
            for dep in needs:
                if dep not in jobs:
                    errors.append(f"{path}: job '{job_id}' depends on undefined job '{dep}'.")

    # Flag unpinned external actions (must use @<40-char-sha> or explicit major tag if documented)
    for idx, line in enumerate(text.splitlines(), start=1):
        m = re.search(r"uses:\s*([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)?)@([^\s#]+)", line)
        if m:
            action_name, ref = m.group(1), m.group(2)
            if ref in ("main", "master", "latest", "HEAD"):
                errors.append(f"{path}:{idx}: external action '{action_name}@{ref}' must be pinned to a release tag or commit SHA.")

    return errors


def check_workflows(repo_root: Path, base_ref: str | None) -> int:
    meta_file = repo_root / ".github" / "workflow-version.json"
    if not meta_file.exists():
        print("ERROR: Missing .github/workflow-version.json", file=sys.stderr)
        return 1

    meta = json.loads(meta_file.read_text(encoding="utf-8"))
    errors: list[str] = []

    workflows_dir = repo_root / ".github" / "workflows"
    actions_dir = repo_root / ".github" / "actions"

    yaml_files = sorted(list(workflows_dir.glob("*.yml")) + list(workflows_dir.glob("*.yaml")))
    if actions_dir.exists():
        yaml_files.extend(sorted(actions_dir.rglob("action.yml")))

    if not yaml_files:
        errors.append("No workflow YAML files found under .github/workflows/.")

    for yf in yaml_files:
        errors.extend(check_yaml_basic(yf))

    for wf_name in meta.get("workflows", {}):
        if not (workflows_dir / wf_name).exists():
            errors.append(f"Registered workflow '{wf_name}' in workflow-version.json does not exist.")

    if base_ref:
        proc = subprocess.run(
            ["git", "diff", "--name-only", f"{base_ref}..HEAD", "--", *WORKFLOW_PATHS],
            cwd=str(repo_root),
            capture_output=True,
            text=True,
            check=False,
        )
        if proc.returncode == 0 and proc.stdout.strip():
            print("Changed workflow infrastructure files:")
            for f in proc.stdout.strip().splitlines():
                print(f"  - {f}")

    if errors:
        for e in errors:
            print(f"ERROR: {e}", file=sys.stderr)
        return 1

    print(f"OK: Workflow lifecycle verified (workflowVersion={meta.get('workflowVersion')}, files={len(yaml_files)})")
    return 0


def rollback_workflow(repo_root: Path, target_ref: str, apply: bool) -> int:
    cmd = ["git", "checkout", target_ref, "--", *WORKFLOW_PATHS]
    print(f"Target rollback ref: {target_ref}")
    print(f"Scoped paths (app source untouched): {', '.join(WORKFLOW_PATHS)}")
    if not apply:
        print(f"Dry-run command: {' '.join(cmd)}")
        print("Re-run with --apply to stage workflow rollback without altering app code or tags.")
        return 0
    proc = subprocess.run(cmd, cwd=str(repo_root), check=False)
    return proc.returncode


def main() -> int:
    parser = argparse.ArgumentParser(description="Nexo Music Workflow Lifecycle Validator & Rollback.")
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--base-ref", default=None)
    parser.add_argument("--rollback", default=None, help="Git ref/commit/ci-workflow-tag to restore workflows from.")
    parser.add_argument("--apply", action="store_true", help="Apply rollback (default is dry-run).")
    args = parser.parse_args()

    repo_root = Path(__file__).resolve().parents[2]
    if args.rollback:
        return rollback_workflow(repo_root, args.rollback, args.apply)
    return check_workflows(repo_root, args.base_ref)


if __name__ == "__main__":
    sys.exit(main())
