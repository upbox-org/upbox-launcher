#!/usr/bin/env python3
"""Validate Wobblechair Markdown docs (Python 3 stdlib only).

Rules:
  1. No U+2013/U+2014 in lines changed since git merge-base origin/dev.
  2. Relative links and Markdown anchors resolve (GitHub slug algorithm).
  3. No multi-word `adb shell su -c '...'` quoting bug.
  4. No bare `grep MANAGE_ACTIVITY_TASKS` without `granted`.
"""
from __future__ import annotations

import html
import re
import subprocess
import sys
import unicodedata
from pathlib import Path
from urllib.parse import unquote, urlsplit

ROOT = Path(__file__).resolve().parent.parent
DOC_FILES = [
    "README.md",
    "README.de.md",
    "tools/kernelsu/upbox_recents/README.md",
    "tools/kernelsu/upbox_recents_overlay/README.md",
    "docs/quickswitch.md",
    "docs/direct-boot.md",
]

DASHES = {"\u2013": "U+2013", "\u2014": "U+2014"}
HUNK_RE = re.compile(r"^@@ -\d+(?:,\d+)? \+(\d+)(?:,(\d+))? @@")
ATX_RE = re.compile(r"^[ \t]{0,3}(#{1,6})(?:[ \t]+(.*?))?[ \t]*$")
FENCE_RE = re.compile(r"^[ \t]{0,3}(`{3,}|~{3,})")
INLINE_CODE_RE = re.compile(r"(`+)(.+?)\1")
LINK_RE = re.compile(
    r"!?\[[^\]]*\]\(\s*(<[^>]*>|[^)\s]+?)"
    r"(?:\s+(?:\"[^\"]*\"|'[^']*'|\([^)]*\)))?\s*\)"
)
BAD_ADB_RE = re.compile(r"adb\s+shell\s+su\s+-c\s+(['\"])(.*?)\1")
GREP_RE = re.compile(r"\bgrep\b")


def git(*args: str) -> str:
    return subprocess.run(
        ["git", "-C", str(ROOT), *args],
        check=True,
        capture_output=True,
        text=True,
    ).stdout


def changed_lines(relpath: str) -> set[int]:
    base = git("merge-base", "origin/dev", "HEAD").strip()
    diff = git("diff", "--unified=0", base, "--", relpath)
    changed: set[int] = set()
    for line in diff.splitlines():
        match = HUNK_RE.match(line)
        if not match:
            continue
        start = int(match.group(1))
        count = int(match.group(2)) if match.group(2) is not None else 1
        if count > 0:
            changed.update(range(start, start + count))
    return changed


def fenced_lines(lines: list[str]) -> list[bool]:
    masked = [False] * len(lines)
    fence_char = ""
    fence_len = 0
    for index, line in enumerate(lines):
        match = FENCE_RE.match(line)
        if not fence_char:
            if match:
                fence_char = match.group(1)[0]
                fence_len = len(match.group(1))
                masked[index] = True
            continue
        masked[index] = True
        stripped = line.strip()
        if (
            stripped
            and set(stripped) == {fence_char}
            and len(stripped) >= fence_len
        ):
            fence_char = ""
            fence_len = 0
    return masked


def slugify(text: str) -> str:
    text = re.sub(r"<[^>]+>", "", text)
    text = re.sub(r"!?\[([^\]]*)\]\([^)]*\)", r"\1", text)
    text = html.unescape(text).strip().lower()
    out: list[str] = []
    for char in text:
        if char.isspace():
            out.append("-")
        elif char in "-_":
            out.append(char)
        elif unicodedata.category(char)[0] in ("L", "N", "M"):
            out.append(char)
    return "".join(out)


def markdown_anchors(path: Path) -> set[str]:
    lines = path.read_text(encoding="utf-8").splitlines()
    masked = fenced_lines(lines)
    anchors: set[str] = set()
    for index, line in enumerate(lines):
        if masked[index]:
            continue
        match = ATX_RE.match(line)
        if not match:
            continue
        content = match.group(2) or ""
        content = re.sub(r"[ \t]+#+[ \t]*$", "", content)
        base = slugify(content)
        if not base:
            continue
        slug = base
        suffix = 1
        while slug in anchors:
            slug = f"{base}-{suffix}"
            suffix += 1
        anchors.add(slug)
    return anchors


def remove_inline_code(line: str) -> str:
    return INLINE_CODE_RE.sub(lambda m: " " * len(m.group(0)), line)


def check_dashes(relpath: str, lines: list[str]) -> tuple[list[str], list[str]]:
    changed = changed_lines(relpath)
    failures: list[str] = []
    infos: list[str] = []
    for lineno, line in enumerate(lines, 1):
        for char, label in DASHES.items():
            if char not in line:
                continue
            if lineno in changed:
                failures.append(
                    f"{relpath}:{lineno}: changed line contains {label}; "
                    f"fix: replace {label} with an ASCII hyphen or colon"
                )
            else:
                infos.append(
                    f"{relpath}:{lineno}: existing untouched line contains {label}"
                )
    return failures, infos


def check_links(relpath: str, lines: list[str]) -> tuple[list[str], list[str]]:
    source = ROOT / relpath
    masked = fenced_lines(lines)
    anchor_cache: dict[Path, set[str]] = {}
    failures: list[str] = []

    def anchors_for(path: Path) -> set[str]:
        if path not in anchor_cache:
            anchor_cache[path] = markdown_anchors(path)
        return anchor_cache[path]

    for lineno, raw_line in enumerate(lines, 1):
        if masked[lineno - 1]:
            continue
        line = remove_inline_code(raw_line)
        for match in LINK_RE.finditer(line):
            target = match.group(1).strip()
            if target.startswith("<") and target.endswith(">"):
                target = target[1:-1].strip()
            if not target or target.startswith("//"):
                continue
            parsed = urlsplit(target)
            if parsed.scheme:
                continue
            path_part, _, anchor = target.partition("#")
            path_part = path_part.split("?", 1)[0]
            path_part = unquote(path_part)
            anchor = unquote(anchor)
            if path_part:
                target_path = (source.parent / path_part).resolve()
                if not target_path.exists():
                    failures.append(
                        f"{relpath}:{lineno}: broken relative link '{target}'; "
                        f"fix: correct the path to an existing file"
                    )
                    continue
            else:
                target_path = source.resolve()
            if anchor:
                if target_path.suffix.lower() != ".md":
                    failures.append(
                        f"{relpath}:{lineno}: anchor '{target}' targets a non-Markdown file; "
                        f"fix: link the file without the anchor or use a Markdown heading"
                    )
                    continue
                if anchor not in anchors_for(target_path):
                    failures.append(
                        f"{relpath}:{lineno}: broken anchor '{target}'; "
                        f"fix: update the anchor to match a heading slug in "
                        f"{target_path.relative_to(ROOT).as_posix()}"
                    )
    return failures, []


def check_adb_quoting(relpath: str, lines: list[str]) -> tuple[list[str], list[str]]:
    failures: list[str] = []
    for lineno, line in enumerate(lines, 1):
        for match in BAD_ADB_RE.finditer(line):
            if len(match.group(2).split()) > 1:
                failures.append(
                    f"{relpath}:{lineno}: broken root quoting in '{match.group(0)}'; "
                    "fix: use adb shell \"su -c '...'\" or adb shell 'su -c \"...\"' "
                    "(or a heredoc via adb shell su) so adb passes one argument to su"
                )
    return failures, []


def check_permission_grep(relpath: str, lines: list[str]) -> tuple[list[str], list[str]]:
    failures: list[str] = []
    for lineno, line in enumerate(lines, 1):
        if GREP_RE.search(line) and "MANAGE_ACTIVITY_TASKS" in line:
            if "granted" not in line:
                failures.append(
                    f"{relpath}:{lineno}: grep MANAGE_ACTIVITY_TASKS without granted; "
                    "fix: grep 'MANAGE_ACTIVITY_TASKS: granted' (PASS: granted=true)"
                )
    return failures, []


def main() -> int:
    errors = 0
    checks = [
        ("dashes", check_dashes),
        ("links", check_links),
        ("adb-root-quoting", check_adb_quoting),
        ("permission-grep", check_permission_grep),
    ]
    for relpath in DOC_FILES:
        path = ROOT / relpath
        if not path.is_file():
            print(f"FAIL: missing file: {relpath}; fix: restore the documented file")
            errors += 1
            continue
        lines = path.read_text(encoding="utf-8").splitlines()
        for name, check in checks:
            failures, infos = check(relpath, lines)
            for info in infos:
                print(f"INFO: {name}: {info}")
            for failure in failures:
                print(f"FAIL: {name}: {failure}")
            if failures:
                errors += len(failures)
            else:
                print(f"PASS: {name}: {relpath}")
    if errors:
        print(f"FAIL: docs checks: {errors} failure(s)")
        return 1
    print(f"PASS: docs checks: {len(DOC_FILES)} files")
    return 0


if __name__ == "__main__":
    sys.exit(main())
