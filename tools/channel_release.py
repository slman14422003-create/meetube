#!/usr/bin/env python3
"""Version and per-ABI update channels for release.yml.

  version   writes versionName / versionCode into mobile/build.gradle
  manifests writes channel-<abi>/meetube.json for every APK in dist/
"""
import json
import os
import pathlib
import re
import sys

from update_manifest import parse_changelog, plain, version_code

GRADLE = pathlib.Path("mobile/build.gradle")


def numbers(text):
    m = re.match(r"^\s*[vV]?(\d+)\.(\d+)\.(\d+)", text or "")
    return tuple(map(int, m.groups())) if m else None


def next_version(bump, custom, released, current):
    if custom:
        nums = numbers(custom)
        if not nums:
            sys.exit("custom version must look like 3.7.0")
    elif bump == "none":
        nums = current
    else:
        major, minor, patch = max(released + [current])
        nums = {"major": (major + 1, 0, 0), "minor": (major, minor + 1, 0)}.get(bump, (major, minor, patch + 1))
    if nums[1] > 99 or nums[2] > 99:
        sys.exit("minor and patch must be 0-99 (the version code is built from them)")
    return nums


def set_version():
    text = GRADLE.read_text(encoding="utf-8")
    i = text.rindex("versionCode ")
    head, tail = text[:i], text[i:]
    old = re.search(r'versionName "([^"]*)"', tail).group(1)
    tag = os.environ.get("REF_TAG", "")
    released = [numbers(t) for t in os.environ.get("RELEASED_TAGS", "").split() if numbers(t)]
    custom = tag or os.environ.get("CUSTOM_VERSION", "").strip()
    nums = next_version(os.environ.get("BUMP") or "patch", custom, released, numbers(old))
    number = ".".join(map(str, nums))
    code_name = os.environ.get("CODE_NAME", "").strip() or old.partition(" ")[2]
    code_name = re.sub(r"[^\w .-]", "", code_name)
    name = (number + " " + code_name).strip()
    tail = re.sub(r"versionCode \d+", "versionCode %d" % version_code(number), tail, count=1)
    tail = re.sub(r'versionName "[^"]*"', lambda m: 'versionName "%s"' % name, tail, count=1)
    GRADLE.write_text(head + tail, encoding="utf-8")
    with open(os.environ.get("GITHUB_OUTPUT", os.devnull), "a") as out:
        out.write("name=%s\nnumber=%s\n" % (name, number))
    print("version", name, version_code(number))


def lines(text):
    """One note per line; the form has a single line, so "|" separates them."""
    return [plain(x) for x in re.split(r"[|\n]", text or "") if x.strip()]


def manifests():
    number = os.environ["NUMBER"]
    repo = os.environ["GITHUB_REPOSITORY"]
    english = lines(os.environ.get("NOTES")) or parse_changelog(pathlib.Path("CHANGELOG.md")).get(number) \
        or ["New version " + number]
    entry = {"versionCode": version_code(number), "changelog": english}
    if lines(os.environ.get("NOTES_AR")):
        entry["changelog_ar"] = lines(os.environ.get("NOTES_AR"))
    apks = sorted(pathlib.Path("dist").glob("MeeTube_%s_*.apk" % number))
    if not apks:
        sys.exit("no APKs in dist/")
    for apk in apks:
        abi = apk.stem[len("MeeTube_%s_" % number):]
        url = "https://github.com/%s/releases/download/v%s/%s" % (repo, number, apk.name)
        folder = pathlib.Path("channels") / ("channel-" + abi)
        folder.mkdir(parents=True, exist_ok=True)
        manifest = {"package": {"downloadUrlList": [url], "downloadSize": apk.stat().st_size}, number: entry}
        (folder / "meetube.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")
    notes = ["- " + x for x in english] + [""] + ["- " + x for x in entry.get("changelog_ar", [])]
    pathlib.Path("notes.md").write_text("\n".join(notes) + "\n", encoding="utf-8")


if __name__ == "__main__":
    {"version": set_version, "manifests": manifests}[sys.argv[1]]()
