#!/usr/bin/env python3
"""Which components have a version without a tag, and what a release says about itself.

ops/releases.py pending            the tags that are missing, one per line
ops/releases.py title <tag>        e.g. "XCore 5.20.0"
ops/releases.py notes <tag>        the release's Markdown text

Used by .github/workflows/tag.yml and release.yml. Needs the full git history with tags.
"""

import re
import subprocess
import sys
from pathlib import Path
from typing import NamedTuple

ROOT = Path(__file__).resolve().parent.parent
REPO = "https://github.com/XCore-mindustry/xcore"
GRADLE = r"""^\s*version = ["']([^"']+)["']"""
JSON = r'"version": "([^"]+)"'


class Component(NamedTuple):
    title: str
    version_file: str
    pattern: str
    directory: str
    changelog: str | None = None


# The keys are the tag prefixes. The Releasing table of README.md lists the same files.
COMPONENTS = {
    "protocol": Component("Protocol", "protocol/pyproject.toml", GRADLE, "protocol", "protocol/CHANGELOG.md"),
    "flubundle": Component("FluBundle", "libs/flubundle/build.gradle", GRADLE, "libs/flubundle"),
    "cloud-mindustry": Component("cloud-mindustry", "libs/cloud-mindustry/build.gradle.kts", GRADLE, "libs/cloud-mindustry"),
    "xcore-ui": Component("xcore-ui", "libs/xcore-ui/build.gradle.kts", GRADLE, "libs/xcore-ui"),
    "testkit": Component("mindustry-testkit", "libs/mindustry-testkit/build.gradle.kts", GRADLE, "libs/mindustry-testkit"),
    "crucible": Component("Crucible", "libs/crucible/build.gradle.kts", GRADLE, "libs/crucible"),
    "xcore-scene": Component("xcore-scene", "libs/xcore-scene/build.gradle.kts", GRADLE, "libs/xcore-scene"),
    "xcore": Component("XCore", "plugins/xcore/build.gradle.kts", GRADLE, "plugins/xcore", "plugins/xcore/CHANGELOG.md"),
    "tilelogger": Component("TileLogger", "plugins/tilelogger/plugin.json", JSON, "plugins/tilelogger"),
    "admin-tools": Component("AdminTools", "mods/admin-tools/mod.json", JSON, "mods/admin-tools"),
}


def git(*args: str) -> str:
    return subprocess.run(["git", "-C", ROOT, *args], check=True, capture_output=True, text=True).stdout.strip()


def number(version: str) -> tuple[int, ...]:
    return tuple(map(int, version.split(".")))


def released(name: str) -> list[str]:
    """The component's released versions, oldest first."""
    tags = git("tag", "--list", f"{name}/v*").splitlines()
    versions = [tag.removeprefix(f"{name}/v") for tag in tags]
    return sorted((v for v in versions if re.fullmatch(r"\d+\.\d+\.\d+", v)), key=number)


def pending() -> list[str]:
    tags = []
    for name, component in COMPONENTS.items():
        found = re.search(component.pattern, (ROOT / component.version_file).read_text(), re.MULTILINE)
        if not found:
            sys.exit(f"No version in {component.version_file}")
        version, known = found[1], released(name)
        # A version that is not X.Y.Z is not for release, and one that went back was taken back.
        if re.fullmatch(r"\d+\.\d+\.\d+", version) and (not known or number(version) > number(known[-1])):
            tags.append(f"{name}/v{version}")
    return tags


def changelog(path: str, version: str) -> str:
    """The section of this version, without its heading."""
    text = (ROOT / path).read_text()
    found = re.search(rf"^## \[?{re.escape(version)}(?![\d.])[^\n]*\n(.*?)(?=^## |\Z)", text, re.MULTILINE | re.DOTALL)
    return found[1].strip() if found else ""


def notes(name: str, version: str) -> str:
    component, tag = COMPONENTS[name], f"{name}/v{version}"
    before = [v for v in released(name) if number(v) < number(version)]
    text = changelog(component.changelog, version) if component.changelog else ""
    if before and not text:
        subjects = git("log", "--format=%s", f"{name}/v{before[-1]}..HEAD", "--", component.directory).splitlines()
        text = "\n".join(f"- {s}" for s in subjects if not s.startswith("Release "))
    if before:
        text += f"\n\n[All changes since {before[-1]}]({REPO}/compare/{name}/v{before[-1]}...{tag})"
    return text.strip()


def main(args: list[str]) -> None:
    if args == ["pending"]:
        print(*pending(), sep="\n")
        return
    found = re.fullmatch(r"([a-z-]+)/v(\d+\.\d+\.\d+)", args[1]) if len(args) == 2 else None
    if not found or found[1] not in COMPONENTS or args[0] not in ("title", "notes"):
        sys.exit(__doc__)
    name, version = found.groups()
    print(f"{COMPONENTS[name].title} {version}" if args[0] == "title" else notes(name, version))


if __name__ == "__main__":
    main(sys.argv[1:])
