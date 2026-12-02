#!/usr/bin/env python3
"""
Nexo Music — Channel-Isolated Changelog Generator.
Generates CHANGELOG.md or channel-specific release notes from version.json and Git commits,
strictly separating Stable and Beta release histories.
"""

import argparse
import json
import subprocess
import sys
from pathlib import Path


def git_commits_since_prev(repo_root: Path, current_tag: str, prev_tag: str | None) -> list[str]:
    rc, inside = subprocess.run(
        ["git", "rev-parse", "--is-inside-work-tree"],
        cwd=str(repo_root),
        capture_output=True,
        text=True,
        check=False,
    ).returncode, ""
    if rc != 0:
        return []
    rev_range = f"{prev_tag}..{current_tag}" if prev_tag else current_tag
    proc = subprocess.run(
        ["git", "log", "--no-merges", "--format=- %s (%h)", rev_range],
        cwd=str(repo_root),
        capture_output=True,
        text=True,
        check=False,
    )
    if proc.returncode != 0:
        return []
    return [line for line in proc.stdout.splitlines() if line.strip()]


def render_entries(entries: list[dict], repo_root: Path) -> list[str]:
    lines: list[str] = []
    sorted_entries = sorted(entries, key=lambda e: e.get("versionCode", 0), reverse=True)
    for idx, entry in enumerate(sorted_entries):
        vn = entry.get("versionName", "unknown")
        vc = entry.get("versionCode", 0)
        ch = entry.get("channel", "stable").upper()
        date = entry.get("releaseDate", "TBD")
        tag = entry.get("tag", f"v{vn}")
        prev_tag = sorted_entries[idx + 1].get("tag") if idx + 1 < len(sorted_entries) else None

        lines.append(f"### [{vn}] (versionCode: {vc}) — {ch} — {date}")
        lines.append(f"- Tag: `{tag}`")
        for note in entry.get("notes", []):
            lines.append(f"- {note}")
        git_lines = git_commits_since_prev(repo_root, tag, prev_tag)
        if git_lines:
            lines.append("- Commits:")
            lines.extend([f"  {c}" for c in git_lines])
        lines.append("")
    return lines


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate Nexo Music changelog.")
    parser.add_argument("--version-file", default="version.json")
    parser.add_argument("--channel", choices=["stable", "beta", ""], default="")
    parser.add_argument("--output", default="CHANGELOG.md")
    args = parser.parse_args()

    version_path = Path(args.version_file).resolve()
    repo_root = version_path.parent
    with version_path.open("r", encoding="utf-8") as f:
        data = json.load(f)

    history = data.get("history", [])
    stable_entries = [e for e in history if e.get("channel") == "stable"]
    beta_entries = [e for e in history if e.get("channel") == "beta"]

    out_lines = ["# Nexo Music — Release Changelog", ""]
    if args.channel in ("", "stable"):
        out_lines.append("## Stable Releases")
        out_lines.append("")
        out_lines.extend(render_entries(stable_entries, repo_root) or ["_No stable releases recorded yet._", ""])

    if args.channel in ("", "beta"):
        out_lines.append("## Beta Releases")
        out_lines.append("")
        out_lines.extend(render_entries(beta_entries, repo_root) or ["_No beta releases recorded yet._", ""])

    out_path = repo_root / args.output
    out_path.write_text("\n".join(out_lines), encoding="utf-8")
    print(f"Generated {out_path}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
