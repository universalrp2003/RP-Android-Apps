#!/usr/bin/env python3
"""Validate the generated RP Astrology desktop Phase 1 CI candidate.

This deliberately uses only the Python standard library so the same check can
run on the Windows and Ubuntu GitHub runners without downloading a PDF/image
stack. It validates artifacts, not a release or store publication.
"""

from __future__ import annotations

import argparse
import hashlib
import io
import json
import struct
import sys
import tarfile
import xml.etree.ElementTree as ET
import zipfile
import zlib
from pathlib import Path


EXPECTED_TESTS = {
    (
        "com.universalrp.rpastrology.desktop.SwissEphDesktopTest",
        "rameshPrathapVectorMatchesAndroidReference",
    ),
    (
        "com.universalrp.rpastrology.desktop.SwissEphDesktopTest",
        "sasikalaVectorMatchesAndroidReference",
    ),
    (
        "com.universalrp.rpastrology.desktop.SwissEphDesktopTest",
        "poruthamReferenceMatchesTheAndroidKotlinEngine",
    ),
    (
        "com.universalrp.rpastrology.desktop.SwissEphDesktopTest",
        "bundledEphemerisIsExtractedAndPlaceAtlasIsReadable",
    ),
    (
        "com.universalrp.rpastrology.desktop.Phase1ScreenshotTest",
        "renderEnglishAndTamilPngs",
    ),
}
REQUIRED_RESOURCES = {
    "ephe/semo_18.se1",
    "ephe/sepl_18.se1",
    "places_extended.tsv",
    "fonts/NotoSansTamil.ttf",
    "fonts/OFL.txt",
}
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"


class CandidateValidationError(ValueError):
    """A candidate artifact does not satisfy its Phase 1 contract."""


def require(condition: bool, message: str) -> None:
    if not condition:
        raise CandidateValidationError(message)


def validate_test_reports(directory: Path) -> dict:
    reports = sorted(directory.glob("TEST-*.xml"))
    require(bool(reports), f"No JUnit XML reports in {directory}")
    cases = []
    for report in reports:
        root = ET.parse(report).getroot()
        for suite in root.iter("testsuite"):
            for attribute in ("failures", "errors", "skipped"):
                require(
                    int(suite.attrib.get(attribute, "0")) == 0,
                    f"{report.name}: testsuite reports {attribute}={suite.attrib.get(attribute)}",
                )
        for case in root.iter("testcase"):
            classname = case.attrib.get("classname", "")
            name = case.attrib.get("name", "").removesuffix("()")
            require(
                case.find("failure") is None
                and case.find("error") is None
                and case.find("skipped") is None,
                f"{report.name}: unsuccessful or skipped test {classname}.{name}",
            )
            cases.append((classname, name))
    actual = set(cases)
    missing = EXPECTED_TESTS - actual
    require(not missing, f"Missing expected JVM tests: {sorted(missing)}")
    return {"reports": len(reports), "tests": len(cases)}


def png_summary(path: Path, expected_size: tuple[int, int]) -> dict:
    data = path.read_bytes()
    require(data.startswith(PNG_SIGNATURE), f"{path.name}: not a PNG")
    position = len(PNG_SIGNATURE)
    width = height = None
    compressed = []
    ended = False
    while position < len(data):
        require(position + 12 <= len(data), f"{path.name}: truncated PNG chunk")
        length = struct.unpack(">I", data[position : position + 4])[0]
        kind = data[position + 4 : position + 8]
        end = position + 12 + length
        require(end <= len(data), f"{path.name}: truncated {kind!r} chunk")
        payload = data[position + 8 : position + 8 + length]
        expected_crc = struct.unpack(">I", data[position + 8 + length : end])[0]
        require(
            zlib.crc32(kind + payload) & 0xFFFFFFFF == expected_crc,
            f"{path.name}: bad {kind!r} CRC",
        )
        if kind == b"IHDR":
            require(length == 13, f"{path.name}: invalid IHDR")
            width, height = struct.unpack(">II", payload[:8])
        elif kind == b"IDAT":
            compressed.append(payload)
        elif kind == b"IEND":
            ended = True
        position = end
    require(ended and position == len(data), f"{path.name}: missing IEND or trailing data")
    require((width, height) == expected_size, f"{path.name}: unexpected dimensions {(width, height)}")
    require(bool(compressed), f"{path.name}: no IDAT data")
    try:
        pixels = zlib.decompress(b"".join(compressed))
    except zlib.error as error:
        raise CandidateValidationError(f"{path.name}: invalid compressed pixels: {error}") from error
    require(bool(pixels), f"{path.name}: empty pixel stream")
    return {
        "name": path.name,
        "width": width,
        "height": height,
        "bytes": len(data),
        "pixel_sha256": hashlib.sha256(pixels).hexdigest(),
    }


def validate_screenshots(directory: Path, expected_size: tuple[int, int] = (1400, 1000)) -> list[dict]:
    summaries = [
        png_summary(directory / f"phase1-{language}.png", expected_size)
        for language in ("en", "ta")
    ]
    require(
        len({item["pixel_sha256"] for item in summaries}) == 2,
        "English and Tamil screenshots have identical pixel streams",
    )
    return summaries


def _normalise_archive_name(name: str) -> str:
    while name.startswith("./"):
        name = name[2:]
    return name


def _archive_files(archive: Path, platform: str) -> dict[str, bytes]:
    files: dict[str, bytes] = {}
    if platform == "windows":
        with zipfile.ZipFile(archive) as source:
            for info in source.infolist():
                if info.is_dir():
                    continue
                name = _normalise_archive_name(info.filename)
                require(name not in files, f"Duplicate archive entry: {name}")
                files[name] = source.read(info)
    else:
        with tarfile.open(archive, "r:gz") as source:
            for info in source.getmembers():
                if not info.isfile():
                    continue
                name = _normalise_archive_name(info.name)
                require(name not in files, f"Duplicate archive entry: {name}")
                extracted = source.extractfile(info)
                require(extracted is not None, f"Cannot read archive entry: {name}")
                files[name] = extracted.read()
    return files


def _jar_entries(data: bytes, name: str) -> set[str]:
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as jar:
            return set(jar.namelist())
    except zipfile.BadZipFile as error:
        raise CandidateValidationError(f"{name}: invalid nested jar") from error


def validate_bundle(archive: Path, platform: str) -> dict:
    require(platform in {"windows", "ubuntu"}, f"Unsupported validation platform: {platform}")
    files = _archive_files(archive, platform)
    native = "lib/swisseph_jni.dll" if platform == "windows" else "lib/libswisseph.so"
    launcher = "bin/rpastrology-desktop.bat" if platform == "windows" else "bin/rpastrology-desktop"
    require(native in files, f"Missing native library {native}")
    require(launcher in files, f"Missing portable launcher {launcher}")
    require(len(files[native]) > 1024, f"Native library is unexpectedly small: {native}")
    if platform == "windows":
        require(files[native].startswith(b"MZ"), "Windows native library is not a DLL")
    else:
        require(files[native].startswith(b"\x7fELF"), "Linux native library is not ELF")

    application_jars = [
        name
        for name in files
        if name.startswith("lib/")
        and Path(name).name.startswith("rpastrology-desktop")
        and name.endswith(".jar")
    ]
    require(bool(application_jars), "Missing RP Astrology application jar")
    application_jar = sorted(application_jars)[0]
    application_entries = _jar_entries(files[application_jar], application_jar)
    missing_resources = REQUIRED_RESOURCES - application_entries
    require(not missing_resources, f"Application jar lacks resources: {sorted(missing_resources)}")

    runtime_jars = [
        name
        for name in files
        if name.startswith("lib/")
        and Path(name).name.startswith("runtime-desktop-")
        and name.endswith(".jar")
    ]
    require(bool(runtime_jars), "Missing Compose runtime desktop jar")
    for name in runtime_jars:
        entries = _jar_entries(files[name], name)
        require(
            "androidx/compose/runtime/Composer.class" in entries,
            f"{name} is an empty Compose alias, not the real runtime jar",
        )
    return {
        "archive": archive.name,
        "archive_bytes": archive.stat().st_size,
        "native": native,
        "launcher": launcher,
        "application_jar": application_jar,
        "runtime_jars": sorted(runtime_jars),
        "resources": sorted(REQUIRED_RESOURCES),
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--test-results", type=Path, required=True)
    parser.add_argument("--screenshots", type=Path, required=True)
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--platform", choices=("windows", "ubuntu"), required=True)
    args = parser.parse_args(argv)
    summary = {
        "tests": validate_test_reports(args.test_results),
        "screenshots": validate_screenshots(args.screenshots),
        "bundle": validate_bundle(args.archive, args.platform),
    }
    print("VALIDATION " + json.dumps(summary, sort_keys=True))
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (CandidateValidationError, FileNotFoundError, ET.ParseError, tarfile.TarError) as error:
        print(f"VALIDATION_ERROR: {error}", file=sys.stderr)
        raise SystemExit(1)
