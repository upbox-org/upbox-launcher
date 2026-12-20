#!/usr/bin/env python3
"""Validate Wobblechair-owned Android string resources (Python 3 stdlib only).

Checks:
  1. Every translatable string, plurals and string-array defined in a base
     values/ directory of the Wobblechair overlay or with an upbox_* name in
     the applied tree exists in the matching values-de/ directory. Failures
     list the resource name, source file and English text.
  2. Placeholders (%s, %1$d, ...) match between English and German for strings,
     plural quantities and string-array items.
  3. Values containing "Lawnchair" must be listed with a reason in
     scripts/strings-allowlist.txt (attribution and About credits only).
"""
from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OVERLAY = ROOT / "overlay" / "upbox"
ALLOWLIST_FILE = ROOT / "scripts" / "strings-allowlist.txt"
WORK = ROOT / "work"

RESOURCE_TAGS = ("string", "plurals", "string-array")
PLACEHOLDER_RE = re.compile(
    r"%(?:(?P<pos>\d+)\$)?[-+ 0#']*\d*(?:\.\d+)?(?P<conv>[a-zA-Z%])"
)


@dataclass(frozen=True)
class Resource:
    kind: str
    name: str
    file: Path
    translatable: bool
    text: str
    data: object


class Checker:
    def __init__(self) -> None:
        self.errors: list[str] = []
        self.checked_resources = 0
        self.allowlist = self.load_allowlist()
        self.used_allowlist: set[str] = set()

    def fail(self, message: str) -> None:
        self.errors.append(message)
        print(f"FAIL: {message}")

    def rel(self, path: Path) -> str:
        return path.resolve().relative_to(ROOT).as_posix()

    def load_allowlist(self) -> dict[str, str]:
        allowlist: dict[str, str] = {}
        if not ALLOWLIST_FILE.is_file():
            self.fail(f"missing allowlist file: {self.rel(ALLOWLIST_FILE)}")
            return allowlist
        for lineno, raw in enumerate(
            ALLOWLIST_FILE.read_text(encoding="utf-8").splitlines(), 1
        ):
            line = raw.strip()
            if not line or line.startswith("#"):
                continue
            name, sep, reason = line.partition(":")
            name = name.strip()
            reason = reason.strip()
            if not sep or not name or not reason:
                self.fail(
                    f"{self.rel(ALLOWLIST_FILE)}:{lineno}: expected "
                    "'<resource-name>: <reason>'"
                )
                continue
            if not re.fullmatch(r"[A-Za-z0-9_.]+", name):
                self.fail(
                    f"{self.rel(ALLOWLIST_FILE)}:{lineno}: invalid resource name {name!r}"
                )
                continue
            if name in allowlist:
                self.fail(
                    f"{self.rel(ALLOWLIST_FILE)}:{lineno}: duplicate allowlist entry {name}"
                )
                continue
            allowlist[name] = reason
        return allowlist

    def parse_file(self, path: Path) -> list[Resource]:
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError as exc:
            self.fail(f"{self.rel(path)}: XML parse error: {exc}")
            return []
        resources: list[Resource] = []
        for element in root:
            if element.tag not in RESOURCE_TAGS:
                continue
            name = element.get("name")
            if not name:
                self.fail(f"{self.rel(path)}: {element.tag} without name")
                continue
            translatable = element.get("translatable") != "false"
            if element.tag == "string":
                text = self.join_text(element)
                data: object = text
            elif element.tag == "plurals":
                items = {
                    item.get("quantity", ""): self.join_text(item)
                    for item in element
                    if item.tag == "item"
                }
                data = items
                text = " | ".join(f"{q}={v}" for q, v in items.items())
            else:
                items = [self.join_text(item) for item in element if item.tag == "item"]
                data = items
                text = "[" + " | ".join(items) + "]"
            resources.append(Resource(element.tag, name, path, translatable, text, data))
        return resources

    @staticmethod
    def join_text(element: ET.Element) -> str:
        return "".join(element.itertext()).strip()

    def dir_resources(self, values_dir: Path) -> dict[str, Resource]:
        result: dict[str, Resource] = {}
        if not values_dir.is_dir():
            return result
        for path in sorted(values_dir.glob("*.xml")):
            for resource in self.parse_file(path):
                if resource.name in result:
                    self.fail(
                        f"{self.rel(resource.file)}: duplicate {resource.kind} "
                        f"name {resource.name} in {self.rel(values_dir)}"
                    )
                result[resource.name] = resource
        return result

    def placeholders(self, text: str) -> list[tuple[int, str]]:
        """Return (argument index, conversion) pairs; literal %% is ignored."""
        result: list[tuple[int, str]] = []
        implicit = 0
        for match in PLACEHOLDER_RE.finditer(text):
            conv = match.group("conv")
            if conv == "%":
                continue
            pos = match.group("pos")
            if pos is not None:
                index = int(pos)
            else:
                implicit += 1
                index = implicit
            result.append((index, conv))
        return sorted(result)

    def placeholder_failure(
        self, resource: Resource, german: Resource, label: str = ""
    ) -> None:
        en_values: list[str]
        de_values: list[str]
        if resource.kind == "string":
            en_values = [resource.text]
            de_values = [german.text]
        elif resource.kind == "plurals":
            en_items = resource.data
            de_items = german.data
            assert isinstance(en_items, dict) and isinstance(de_items, dict)
            for quantity, en_text in en_items.items():
                if quantity not in de_items:
                    self.fail(
                        f"missing German plural quantity '{quantity}': {resource.name} "
                        f"({self.rel(resource.file)}): \"{en_text}\""
                    )
                    continue
                if self.placeholders(en_text) != self.placeholders(de_items[quantity]):
                    self.fail(
                        f"placeholder mismatch: {resource.name}[{quantity}] "
                        f"({self.rel(resource.file)}): EN \"{en_text}\" "
                        f"DE \"{de_items[quantity]}\""
                    )
            return
        else:
            en_items = resource.data
            de_items = german.data
            assert isinstance(en_items, list) and isinstance(de_items, list)
            if len(en_items) != len(de_items):
                self.fail(
                    f"placeholder mismatch: {resource.name} string-array has "
                    f"{len(en_items)} English and {len(de_items)} German items "
                    f"({self.rel(resource.file)})"
                )
                return
            en_values = en_items
            de_values = de_items
        for en_text, de_text in zip(en_values, de_values):
            if self.placeholders(en_text) != self.placeholders(de_text):
                suffix = f" {label}" if label else ""
                self.fail(
                    f"placeholder mismatch: {resource.name}{suffix} "
                    f"({self.rel(resource.file)}): EN \"{en_text}\" "
                    f"DE \"{de_text}\""
                )

    def check_completeness(
        self,
        base: dict[str, Resource],
        german_dirs: list[tuple[Path, dict[str, Resource]]],
        target_dir: Path,
        only_upbox: bool = False,
    ) -> None:
        _, de_resources = german_dirs[0]
        for name, resource in sorted(base.items()):
            if only_upbox and not name.startswith("upbox_"):
                continue
            if not resource.translatable:
                continue
            self.checked_resources += 1
            german = de_resources.get(name)
            if german is None:
                self.fail(
                    f"missing German translation: {name} "
                    f"({self.rel(resource.file)}): \"{resource.text}\" "
                    f"[missing in {self.rel(target_dir)}]"
                )
                continue
            if german.kind != resource.kind:
                self.fail(
                    f"German resource kind mismatch: {name} "
                    f"({self.rel(resource.file)} {resource.kind}): "
                    f"\"{resource.text}\" vs {self.rel(german.file)} {german.kind}"
                )
                continue
            self.placeholder_failure(resource, german)
        # Check partial regional overrides (values-de-rDE) as well.
        for extra_dir, extra_resources in german_dirs[1:]:
            for name, german in sorted(extra_resources.items()):
                if only_upbox and not name.startswith("upbox_"):
                    continue
                resource = base.get(name)
                if resource is None or not resource.translatable:
                    continue
                if german.kind != resource.kind:
                    self.fail(
                        f"German resource kind mismatch: {name} "
                        f"({self.rel(resource.file)} {resource.kind}) vs "
                        f"{self.rel(german.file)} {german.kind}"
                    )
                    continue
                self.placeholder_failure(resource, german, f"({self.rel(extra_dir)})")

    def check_branding(self, resources: list[Resource]) -> None:
        for resource in resources:
            if "Lawnchair" not in resource.text:
                continue
            if resource.name in self.allowlist:
                self.used_allowlist.add(resource.name)
                continue
            self.fail(
                f"stray Lawnchair branding: {resource.name} "
                f"({self.rel(resource.file)}): \"{resource.text}\""
            )

    def scan_values_tree(self, res_dir: Path) -> list[Resource]:
        """All resources in values*/ XML files of one res directory."""
        resources: list[Resource] = []
        for values_dir in sorted(res_dir.glob("values*")):
            if not values_dir.is_dir():
                continue
            for path in sorted(values_dir.glob("*.xml")):
                resources.extend(self.parse_file(path))
        return resources

    def check_overlay(self) -> None:
        overlay_res_dirs = sorted(
            d
            for d in OVERLAY.iterdir()
            if d.is_dir()
            and (d.name == "res" or d.name.startswith("res-"))
            and (d / "values").is_dir()
        )
        if not overlay_res_dirs:
            self.fail("no Wobblechair overlay resource directory found")
            return
        for res_dir in overlay_res_dirs:
            base = self.dir_resources(res_dir / "values")
            german_dirs: list[tuple[Path, dict[str, Resource]]] = []
            for locale in ("values-de", "values-de-rDE"):
                locale_dir = res_dir / locale
                resources = self.dir_resources(locale_dir)
                if locale == "values-de":
                    german_dirs.append((locale_dir, resources))
                elif resources:
                    german_dirs.append((locale_dir, resources))
            if not german_dirs:
                german_dirs = [(res_dir / "values-de", {})]
            self.check_completeness(
                base, german_dirs, res_dir / "values-de", only_upbox=False
            )
            self.check_branding(self.scan_values_tree(res_dir))

    def check_work_upbox_names(self) -> None:
        if not WORK.is_dir():
            print("INFO: work/ not checked (run scripts/apply.sh first)")
            return
        for res_dir in sorted(WORK.glob("*/res")) + sorted(WORK.glob("*/src/*/res")):
            if res_dir.resolve() == (OVERLAY / "res").resolve():
                continue
            if res_dir.is_relative_to(WORK / "upbox"):
                continue
            base_dir = res_dir / "values"
            if not base_dir.is_dir():
                continue
            base = {
                name: resource
                for name, resource in self.dir_resources(base_dir).items()
                if name.startswith("upbox_")
            }
            if not base:
                continue
            de_dir = res_dir / "values-de"
            de_de_rde = res_dir / "values-de-rDE"
            german_dirs: list[tuple[Path, dict[str, Resource]]] = [
                (de_dir, self.dir_resources(de_dir))
            ]
            extra = self.dir_resources(de_de_rde)
            if extra:
                german_dirs.append((de_de_rde, extra))
            self.check_completeness(base, german_dirs, de_dir, only_upbox=True)
            owned: list[Resource] = []
            for values_dir in sorted(res_dir.glob("values*")):
                if not values_dir.is_dir():
                    continue
                for path in sorted(values_dir.glob("*.xml")):
                    owned.extend(
                        resource
                        for resource in self.parse_file(path)
                        if resource.name.startswith("upbox_")
                    )
            self.check_branding(owned)

    def check_unused_allowlist(self) -> None:
        for name in sorted(set(self.allowlist) - self.used_allowlist):
            self.fail(
                f"unused allowlist entry: {name} "
                f"({self.rel(ALLOWLIST_FILE)}); remove it or update the reason"
            )

    def run(self) -> int:
        self.check_overlay()
        self.check_work_upbox_names()
        self.check_unused_allowlist()
        if self.errors:
            print(f"FAIL: strings checks: {len(self.errors)} failure(s)")
            return 1
        print(
            f"PASS: strings checks: {self.checked_resources} Wobblechair resources "
            f"with German translations, {len(self.allowlist)} allowlisted Lawnchair mentions"
        )
        return 0


if __name__ == "__main__":
    sys.exit(Checker().run())
