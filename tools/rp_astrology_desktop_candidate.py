#!/usr/bin/env python3
"""Validate RP Astrology desktop Phase 2 JVM, screenshot, and package candidates.

Only Python's standard library is used for the checks which can run on both
GitHub runners.  An MSI is validated by its OLE signature and by the jpackage
app-image which produced it; a DEB is additionally unpacked in memory and its
payload is inspected directly.
"""

from __future__ import annotations

import argparse
import ctypes
import ctypes.util
import hashlib
import io
import json
import lzma
import struct
import sys
import tarfile
import xml.etree.ElementTree as ET
import zipfile
import zlib
from pathlib import Path


EXPECTED_TESTS = {
    ("com.universalrp.rpastrology.desktop.SwissEphDesktopTest", "rameshPrathapVectorMatchesAndroidReference"),
    ("com.universalrp.rpastrology.desktop.SwissEphDesktopTest", "sasikalaVectorMatchesAndroidReference"),
    ("com.universalrp.rpastrology.desktop.SwissEphDesktopTest", "poruthamReferenceMatchesTheAndroidKotlinEngine"),
    ("com.universalrp.rpastrology.desktop.SwissEphDesktopTest", "bundledEphemerisIsExtractedAndPlaceAtlasIsReadable"),
    ("com.universalrp.rpastrology.desktop.Phase1ScreenshotTest", "renderEnglishAndTamilPngs"),
    ("com.universalrp.rpastrology.desktop.DesktopPhase2Test", "androidJsonSchemaAndDesktopPathsRoundTrip"),
    ("com.universalrp.rpastrology.desktop.DesktopPhase2Test", "poruthamGatesAndOverallVerdictStayAndroidCompatible"),
    ("com.universalrp.rpastrology.desktop.DesktopPhase2Test", "skyAndThreeDimensionalCameraMathHonorDesktopBounds"),
    ("com.universalrp.rpastrology.desktop.DesktopPhase2Test", "pdfExportsContainReadableTextAndEmbeddedTamilFont"),
    ("com.universalrp.rpastrology.desktop.DesktopPhase2Test", "poruthamPdfContainsVerdictAndComparisonSections"),
    ("com.universalrp.rpastrology.desktop.DesktopPhase2ScreenshotTest", "renderFiveDestinationsInEnglishAndTamil"),
}
REQUIRED_RESOURCES = {
    "ephe/semo_18.se1",
    "ephe/sepl_18.se1",
    "places_extended.tsv",
    "fonts/NotoSansTamil.ttf",
    "fonts/OFL.txt",
}
SCREENSHOT_SLUGS = ("horoscope", "porutham", "panchangam", "sky", "solar")
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
MSI_SIGNATURE = b"\xd0\xcf\x11\xe0\xa1\xb1\x1a\xe1"


class CandidateValidationError(ValueError):
    """A candidate artifact does not satisfy its Phase 2 contract."""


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
                require(int(suite.attrib.get(attribute, "0")) == 0,
                        f"{report.name}: testsuite reports {attribute}={suite.attrib.get(attribute)}")
        for case in root.iter("testcase"):
            classname = case.attrib.get("classname", "")
            name = case.attrib.get("name", "").removesuffix("()")
            require(case.find("failure") is None and case.find("error") is None
                    and case.find("skipped") is None,
                    f"{report.name}: unsuccessful or skipped test {classname}.{name}")
            cases.append((classname, name))
    missing = EXPECTED_TESTS - set(cases)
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
        length = struct.unpack(">I", data[position:position + 4])[0]
        kind = data[position + 4:position + 8]
        end = position + 12 + length
        require(end <= len(data), f"{path.name}: truncated {kind!r} chunk")
        payload = data[position + 8:position + 8 + length]
        expected_crc = struct.unpack(">I", data[position + 8 + length:end])[0]
        require(zlib.crc32(kind + payload) & 0xFFFFFFFF == expected_crc,
                f"{path.name}: bad {kind!r} CRC")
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
    return {"name": path.name, "width": width, "height": height, "bytes": len(data),
            "pixel_sha256": hashlib.sha256(pixels).hexdigest()}


def validate_phase1_screenshots(directory: Path, expected_size: tuple[int, int] = (1400, 1000)) -> list[dict]:
    summaries = [png_summary(directory / f"phase1-{language}.png", expected_size)
                 for language in ("en", "ta")]
    require(summaries[0]["pixel_sha256"] != summaries[1]["pixel_sha256"],
            "Phase 1 English and Tamil screenshots have identical pixel streams")
    return summaries


def validate_screenshots(directory: Path, expected_size: tuple[int, int] = (1400, 1000)) -> list[dict]:
    summaries = []
    for slug in SCREENSHOT_SLUGS:
        pair = [png_summary(directory / f"phase2-{slug}-{language}.png", expected_size)
                for language in ("en", "ta")]
        require(pair[0]["pixel_sha256"] != pair[1]["pixel_sha256"],
                f"{slug}: English and Tamil screenshots have identical pixel streams")
        summaries.extend(pair)
    require(len({item["pixel_sha256"] for item in summaries}) == len(summaries),
            "Phase 2 screenshots are not distinct across destinations/languages")
    return summaries


def _normalise_archive_name(name: str) -> str:
    while name.startswith("./"):
        name = name[2:]
    return name.lstrip("/")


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


def _validate_file_map(files: dict[str, bytes], platform: str, source: str) -> dict:
    native_name = "swisseph_jni.dll" if platform == "windows" else "libswisseph.so"
    native_entries = [name for name in files if Path(name).name == native_name]
    require(bool(native_entries), f"{source}: missing native library {native_name}")
    native = sorted(native_entries)[0]
    require(len(files[native]) > 1024, f"{source}: native library is unexpectedly small: {native}")
    if platform == "windows":
        require(files[native].startswith(b"MZ"), f"{source}: Windows native library is not a DLL")
    else:
        require(files[native].startswith(b"\x7fELF"), f"{source}: Linux native library is not ELF")

    application_jars = [name for name in files
                        if name.endswith(".jar") and "rpastrology-desktop" in Path(name).name.lower()]
    require(bool(application_jars), f"{source}: missing RP Astrology application jar")
    application_jar = sorted(application_jars)[0]
    entries = _jar_entries(files[application_jar], application_jar)
    missing = REQUIRED_RESOURCES - entries
    require(not missing, f"{source}: application jar lacks resources: {sorted(missing)}")

    licenses = [name for name in files
                if Path(name).name.lower() in {"license", "copying", "copyright", "ofl.txt"}]
    require(bool(licenses), f"{source}: missing license/copyright file")
    # jpackage may rename dependency jars. Inspect their contents, and reject
    # empty alias jars even when their filename looks like the real runtime.
    jar_names = [name for name in files if name.endswith(".jar")]
    runtime_jars = []
    for name in jar_names:
        if "androidx/compose/runtime/Composer.class" in _jar_entries(files[name], name):
            runtime_jars.append(name)
    require(bool(runtime_jars), f"{source}: no real Compose runtime jar found")

    # jpackage puts a private Java runtime beside the application.  Check the
    # actual launcher and modules as well as the Compose jars: a dependency jar
    # named "runtime" is not a bundled JRE.
    runtime_launchers = [name for name in files
                         if "runtime" in Path(name).parts
                         and Path(name).name in {"java", "java.exe", "javaw.exe"}]
    runtime_modules = [name for name in files
                       if "runtime" in Path(name).parts
                       and Path(name).name == "modules"
                       and Path(name).parent.name == "lib"]
    runtime_base_licenses = [name for name in files
                             if "runtime" in Path(name).parts
                             and "java.base" in Path(name).parts
                             and Path(name).name == "LICENSE"]
    require(len(runtime_launchers) <= 1,
            f"{source}: multiple bundled Java launchers found: {runtime_launchers}")
    require(len(runtime_modules) == 1,
            f"{source}: expected one bundled Java modules image, found {runtime_modules}; "
            f"runtime entries: {sorted(name for name in files if 'runtime' in Path(name).parts)[:80]}")
    require(bool(runtime_base_licenses),
            f"{source}: bundled Java runtime lacks its java.base license")
    modules = runtime_modules[0]
    require(len(files[modules]) > 1024, f"{source}: bundled Java modules image is unexpectedly small")
    for launcher in runtime_launchers:
        require(len(files[launcher]) > 1024,
                f"{source}: bundled Java launcher is unexpectedly small: {launcher}")
    return {"source": source, "native": native, "application_jar": application_jar,
            "resources": sorted(REQUIRED_RESOURCES), "licenses": sorted(licenses),
            "runtime_jars": sorted(runtime_jars),
            "bundled_jre": {"launchers": sorted(runtime_launchers), "modules": modules,
                            "java_base_licenses": sorted(runtime_base_licenses)}}


def validate_bundle(archive: Path, platform: str) -> dict:
    require(platform in {"windows", "ubuntu"}, f"Unsupported validation platform: {platform}")
    files = _archive_files(archive, platform)
    native_name = "swisseph_jni.dll" if platform == "windows" else "libswisseph.so"
    launcher_names = {
        "windows": {"rpastrology-desktop.bat", "rp-astrology-desktop.exe", "rp-astrology-desktop"},
        "ubuntu": {"rpastrology-desktop", "rp-astrology-desktop"},
    }[platform]
    launcher = next((name for name in sorted(files)
                     if Path(name).name.lower() in launcher_names), None)
    require(launcher is not None, f"Missing portable launcher ({sorted(launcher_names)})")
    require("LICENSE" in files, "Portable bundle is missing the repository LICENSE")
    summary = _validate_file_map(files, platform, archive.name)
    summary.update({"archive": archive.name, "archive_bytes": archive.stat().st_size,
                    "launcher": launcher})
    return summary


def _directory_files(root: Path) -> dict[str, bytes]:
    files: dict[str, bytes] = {}
    for path in root.rglob("*"):
        if not path.is_file():
            continue
        name = _normalise_archive_name(path.relative_to(root).as_posix())
        # Runtime images are large; only package metadata and nested jars are
        # needed for this validation. Native and license files are small.
        relative_parts = path.relative_to(root).parts
        is_runtime_file = ("runtime" in relative_parts
                           and path.name in {"java", "java.exe", "modules"})
        if (path.suffix.lower() in {".jar", ".dll", ".so"} or is_runtime_file or
                path.name.lower() in {"license", "copying", "copyright", "ofl.txt"}):
            files[name] = path.read_bytes()
    return files


def _decompress_zstd(payload: bytes) -> bytes:
    """Decode a zstd frame through the system library used by dpkg-deb."""
    try:
        library = ctypes.CDLL(ctypes.util.find_library("zstd") or "libzstd.so.1")
        library.ZSTD_getFrameContentSize.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
        library.ZSTD_getFrameContentSize.restype = ctypes.c_ulonglong
        library.ZSTD_decompressBound.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
        library.ZSTD_decompressBound.restype = ctypes.c_size_t
        library.ZSTD_decompress.argtypes = [ctypes.c_void_p, ctypes.c_size_t,
                                            ctypes.c_void_p, ctypes.c_size_t]
        library.ZSTD_decompress.restype = ctypes.c_size_t
        library.ZSTD_isError.argtypes = [ctypes.c_size_t]
        library.ZSTD_isError.restype = ctypes.c_uint
    except (OSError, AttributeError) as error:
        raise CandidateValidationError("Zstandard DEB support requires libzstd") from error

    source = ctypes.create_string_buffer(payload)
    content_size = library.ZSTD_getFrameContentSize(source, len(payload))
    unknown = (1 << 64) - 1
    invalid = (1 << 64) - 2
    if content_size == unknown:
        content_size = library.ZSTD_decompressBound(source, len(payload))
        if library.ZSTD_isError(content_size):
            raise CandidateValidationError("Cannot determine Zstandard payload size")
    elif content_size == invalid or library.ZSTD_isError(content_size):
        raise CandidateValidationError("Invalid Zstandard frame header")
    output = ctypes.create_string_buffer(max(1, content_size))
    written = library.ZSTD_decompress(output, content_size, source, len(payload))
    if library.ZSTD_isError(written):
        raise CandidateValidationError("Cannot decompress Zstandard DEB payload")
    return output.raw[:written]


def _deb_files(archive: Path) -> dict[str, bytes]:
    data = archive.read_bytes()
    require(data.startswith(b"!<arch>\n"), f"{archive.name}: not a Debian ar package")
    position = 8
    payloads = []
    while position + 60 <= len(data):
        header = data[position:position + 60]
        position += 60
        require(header[58:60] == b"`\n", f"{archive.name}: malformed ar header")
        raw_name = header[:16].decode("ascii", "replace").strip()
        try:
            size = int(header[48:58].decode("ascii").strip())
        except ValueError as error:
            raise CandidateValidationError(f"{archive.name}: invalid ar member size") from error
        require(position + size <= len(data), f"{archive.name}: truncated ar member {raw_name}")
        payload = data[position:position + size]
        position += size + (size % 2)
        name = raw_name.rstrip("/")
        if name.startswith("data.tar"):
            payloads.append((name, payload))
    require(bool(payloads), f"{archive.name}: no data.tar payload")
    files: dict[str, bytes] = {}
    for name, payload in payloads:
        try:
            if name.endswith(".xz"):
                payload = lzma.decompress(payload)
                mode = "r:"
            elif name.endswith(".zst"):
                payload = _decompress_zstd(payload)
                mode = "r:"
            elif name.endswith(".gz"):
                mode = "r:gz"
            else:
                mode = "r:*"
            with tarfile.open(fileobj=io.BytesIO(payload), mode=mode) as tar:
                for info in tar.getmembers():
                    if not info.isfile():
                        continue
                    extracted = tar.extractfile(info)
                    require(extracted is not None, f"Cannot read DEB entry {info.name}")
                    files[_normalise_archive_name(info.name)] = extracted.read()
        except (tarfile.TarError, lzma.LZMAError) as error:
            raise CandidateValidationError(f"{archive.name}: invalid {name}: {error}") from error
    return files


def validate_installer(installer: Path, platform: str, app_image: Path | None = None) -> dict:
    if platform == "windows":
        data = installer.read_bytes()
        require(data.startswith(MSI_SIGNATURE) and len(data) > 1024,
                f"{installer.name}: not a valid OLE MSI package")
        require(app_image is not None and app_image.is_dir(),
                "Windows MSI validation requires the jpackage app-image used to build it")
        summary = _validate_file_map(_directory_files(app_image), platform, installer.name)
        summary["format"] = "msi"
    else:
        files = _deb_files(installer)
        summary = _validate_file_map(files, platform, installer.name)
        summary["format"] = "deb"
    summary.update({"installer": installer.name, "installer_bytes": installer.stat().st_size})
    return summary


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--test-results", type=Path, required=True)
    parser.add_argument("--screenshots", type=Path, required=True)
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--platform", choices=("windows", "ubuntu"), required=True)
    parser.add_argument("--installer", type=Path)
    parser.add_argument("--app-image", type=Path)
    args = parser.parse_args(argv)
    summary = {
        "tests": validate_test_reports(args.test_results),
        "screenshots": {
            "phase1": validate_phase1_screenshots(args.screenshots),
            "phase2": validate_screenshots(args.screenshots),
        },
        "bundle": validate_bundle(args.archive, args.platform),
    }
    if args.installer:
        summary["installer"] = validate_installer(args.installer, args.platform, args.app_image)
    print("VALIDATION " + json.dumps(summary, sort_keys=True))
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (CandidateValidationError, FileNotFoundError, ET.ParseError, tarfile.TarError,
            zipfile.BadZipFile) as error:
        print(f"VALIDATION_ERROR: {error}", file=sys.stderr)
        raise SystemExit(1)
