#!/usr/bin/env python3
"""
Autonomous CI Auto-Fix helper script for GitHub Actions.
Reads Gradle/CI failure logs, extracts referenced source & build files,
queries Gemini API for surgical JSON edits, validates paths, and applies fixes.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path

GEMINI_MODELS = ("gemini-2.5-flash", "gemini-2.5-pro")

PROTECTED_PATHS = {
    ".github/workflows/gemini-autofix.yml",
    "scripts/auto_fix.py",
    "debug.keystore",
    "debug.keystore.base64",
    "app/google-services.json",
    ".env",
}

ALWAYS_INCLUDE_FILES = (
    "gradle/libs.versions.toml",
    "app/build.gradle.kts",
    "build.gradle.kts",
    "settings.gradle.kts",
)

FILE_PATH_PATTERN = re.compile(
    r"(?:app/src/[^\s:()'\"`]+?\.(?:kt|java|xml|kts)|"
    r"\.github/workflows/[^\s:()'\"`]+?\.ya?ml|"
    r"gradle/[^\s:()'\"`]+?\.(?:toml|properties|kts))"
)

ERROR_LINE_MARKERS = (
    "e:",
    "error:",
    "FAILURE:",
    "Execution failed for task",
    "FAILED",
    "Exception",
    "Unresolved reference",
    "Type mismatch",
    "Compilation error",
)


def extract_focused_error(raw_log: str, max_chars: int = 12000) -> str:
    lines = raw_log.splitlines()
    if len(raw_log) <= max_chars:
        return raw_log

    important_indices = [
        i for i, line in enumerate(lines)
        if any(marker in line for marker in ERROR_LINE_MARKERS)
    ]
    selected: list[str] = []
    seen: set[int] = set()
    for idx in important_indices[:35]:
        start = max(0, idx - 3)
        end = min(len(lines), idx + 6)
        for j in range(start, end):
            if j not in seen:
                seen.add(j)
                selected.append(lines[j])

    tail = lines[-120:]
    combined = "\n".join(selected) + "\n\n--- LOG TAIL ---\n" + "\n".join(tail)
    return combined[-max_chars:]


def normalize_rel_path(raw: str) -> str | None:
    cleaned = raw.strip().replace("\\", "/")
    while cleaned.startswith("./"):
        cleaned = cleaned[2:]
    if not cleaned or cleaned.startswith("/"):
        return None
    parts = [p for p in cleaned.split("/") if p]
    if ".." in parts:
        return None
    return "/".join(parts)


def collect_context_files(repo_root: Path, error_log: str, max_total_chars: int = 45000) -> dict[str, str]:
    candidates: list[str] = []
    for match in FILE_PATH_PATTERN.findall(error_log):
        rel = normalize_rel_path(match)
        if rel and rel not in candidates:
            candidates.append(rel)

    for rel in ALWAYS_INCLUDE_FILES:
        if rel not in candidates:
            candidates.append(rel)

    files_content: dict[str, str] = {}
    used_chars = 0
    for rel in candidates:
        p = (repo_root / rel).resolve()
        if not p.is_file() or not p.is_relative_to(repo_root.resolve()):
            continue
        if rel in PROTECTED_PATHS:
            continue
        try:
            text = p.read_text(encoding="utf-8")
        except OSError:
            continue
        if len(text) > 18000:
            text = text[:18000] + "\n/* ... truncated ... */\n"
        if used_chars + len(text) > max_total_chars:
            break
        files_content[rel] = text
        used_chars += len(text)
    return files_content


def call_gemini(api_key: str, error_excerpt: str, files_context: dict[str, str]) -> dict:
    files_block = "\n\n".join(
        f"=== FILE: {path} ===\n{content}" for path, content in files_context.items()
    )
    prompt = (
        "You are an expert Android (Kotlin/Jetpack Compose/Gradle 9/AGP 9) & CI engineer.\n"
        "Analyze the CI failure log and affected files below, then return ONLY valid JSON matching the schema.\n"
        "Rules:\n"
        "1. Prefer mode='replace' with an exact unique 'search' substring and minimal 'content' replacement.\n"
        "2. Use mode='overwrite' ONLY if updating an entire small file.\n"
        "3. Never touch signingConfigs, debug.keystore*, google-services.json, scripts/auto_fix.py, or gemini-autofix.yml.\n"
        "4. Fix root causes cleanly with zero placeholders or TODOs.\n\n"
        f"--- ERROR LOG ---\n{error_excerpt}\n\n"
        f"--- CONTEXT FILES ---\n{files_block}\n"
    )

    schema = {
        "type": "OBJECT",
        "properties": {
            "summary": {"type": "STRING"},
            "edits": {
                "type": "ARRAY",
                "items": {
                    "type": "OBJECT",
                    "properties": {
                        "path": {"type": "STRING"},
                        "mode": {"type": "STRING", "enum": ["replace", "overwrite"]},
                        "search": {"type": "STRING"},
                        "content": {"type": "STRING"},
                    },
                    "required": ["path", "mode", "content"],
                },
            },
        },
        "required": ["summary", "edits"],
    }

    payload = json.dumps({
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {
            "temperature": 0.1,
            "responseMimeType": "application/json",
            "responseSchema": schema,
        },
    }).encode("utf-8")

    last_err: Exception | None = None
    for model in GEMINI_MODELS:
        url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
        req = urllib.request.Request(
            url,
            data=payload,
            method="POST",
            headers={
                "Content-Type": "application/json",
                "x-goog-api-key": api_key,
            },
        )
        try:
            with urllib.request.urlopen(req, timeout=90) as resp:
                data = json.loads(resp.read().decode("utf-8"))
            text = data["candidates"][0]["content"]["parts"][0]["text"]
            return json.loads(text)
        except urllib.error.HTTPError as err:
            last_err = err
            if err.code in (400, 404, 429, 503):
                continue
            raise
        except Exception as err:
            last_err = err
            continue

    raise RuntimeError(f"Gemini API call failed across fallback models: {last_err}")


def apply_edits(repo_root: Path, response_obj: dict) -> int:
    root = repo_root.resolve()
    applied = 0
    for edit in response_obj.get("edits", []):
        raw_path = str(edit.get("path", ""))
        rel_path = normalize_rel_path(raw_path)
        mode = str(edit.get("mode", "replace")).strip()
        search = edit.get("search", "")
        content = edit.get("content", "")

        if not rel_path or rel_path in PROTECTED_PATHS:
            print(f"Skipping protected/invalid path: {raw_path}")
            continue

        target = (root / rel_path).resolve()
        if not target.is_relative_to(root):
            print(f"Skipping out-of-repo path: {rel_path}")
            continue

        if mode == "overwrite":
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_text(content, encoding="utf-8")
            print(f"Overwrote {rel_path}")
            applied += 1
        elif mode == "replace":
            if not target.is_file() or not search:
                print(f"Skipping invalid replace edit for {rel_path}")
                continue
            original = target.read_text(encoding="utf-8")
            occurrences = original.count(search)
            if occurrences != 1:
                print(f"Skipping ambiguous/missing search block in {rel_path} (matches={occurrences})")
                continue
            updated = original.replace(search, content, 1)
            target.write_text(updated, encoding="utf-8")
            print(f"Patched {rel_path}")
            applied += 1
        else:
            print(f"Unknown edit mode '{mode}' for {rel_path}")

    return applied


def main() -> int:
    parser = argparse.ArgumentParser(description="Gemini CI Auto-Fix runner")
    parser.add_argument("--error-log", required=True, help="Path to CI/Gradle error log")
    parser.add_argument("--repo-root", default=".", help="Repository root directory")
    parser.add_argument("--summary-out", default="", help="Optional path to write fix summary")
    args = parser.parse_args()

    api_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if not api_key:
        print("Error: GEMINI_API_KEY environment variable is empty.", file=sys.stderr)
        return 2

    log_path = Path(args.error_log)
    if not log_path.is_file():
        print(f"Error: log file not found: {log_path}", file=sys.stderr)
        return 2

    raw_log = log_path.read_text(encoding="utf-8", errors="replace")
    error_excerpt = extract_focused_error(raw_log)
    repo_root = Path(args.repo_root)
    context_files = collect_context_files(repo_root, raw_log)

    if not context_files:
        print("No context files found to inspect.", file=sys.stderr)
        return 1

    print(f"Sending error excerpt ({len(error_excerpt)} chars) + {len(context_files)} files to Gemini...")
    result = call_gemini(api_key, error_excerpt, context_files)

    applied = apply_edits(repo_root, result)
    summary = str(result.get("summary", "Automated CI fix")).strip() or "Automated CI fix"
    if args.summary_out:
        Path(args.summary_out).write_text(summary + "\n", encoding="utf-8")

    print(f"Summary: {summary} | Applied edits: {applied}")
    return 0 if applied > 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
