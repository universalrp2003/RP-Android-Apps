#!/usr/bin/env python3
"""Validate Site Ledger Desktop JVM, screenshot, icon, bundle and installer candidates.

Only Python's standard library is required.  DEB data.tar.zst payloads are
 decoded through the system libzstd, just as dpkg-deb does.  Windows MSI
validation inspects the exact jpackage app-image used to produce the MSI.
"""
from __future__ import annotations

import argparse
import ctypes
import ctypes.util
import hashlib
import io
import lzma
import struct
import sys
import tarfile
import xml.etree.ElementTree as ET
import zipfile
import zlib
from pathlib import Path

EXPECTED_TESTS = {
    ("com.universalrp.sitekanakku.desktop.DesktopLedgerTest", "androidJsonSchemaAndDesktopPathsRoundTrip"),
    ("com.universalrp.sitekanakku.desktop.DesktopLedgerTest", "storeAndDesktopMutationsPreserveHistoryAndDeleteSafely"),
    ("com.universalrp.sitekanakku.desktop.DesktopLedgerTest", "csvIsUtf8QuotedSearchableAndFiltered"),
    ("com.universalrp.sitekanakku.desktop.DesktopLedgerTest", "totalsAndWorkerSummariesUseAndroidRateSnapshots"),
    ("com.universalrp.sitekanakku.desktop.DesktopPdfTest", "pdfBoxExportsContainReadableTextAndEmbeddedUnicodeFonts"),
    ("com.universalrp.sitekanakku.desktop.DesktopScreenshotTest", "renderNonBlankEnglishTamilAndDarkScreenshots"),
    ("com.universalrp.sitekanakku.SettlementCalculatorTest", "multiSiteWagesAdvancesAndCarryForwardAreCalculatedTogether"),
    ("com.universalrp.sitekanakku.LedgerCodecTest", "jsonBackupRoundTripPreservesTheWholeLedger"),
}
REQUIRED_RESOURCES = {
    "fonts/NotoSansTamil.ttf", "fonts/DejaVuSans.ttf", "fonts/OFL.txt",
    "icons/site-ledger.png", "icons/site-ledger.ico",
}
SCREENSHOTS = tuple(f"{screen}-{language}.png" for screen in ("dashboard", "attendance", "settings-dark")
                    for language in ("en", "ta"))
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
MSI_SIGNATURE = b"\xd0\xcf\x11\xe0\xa1\xb1\x1a\xe1"


class CandidateValidationError(ValueError):
    pass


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
                        f"{report.name}: {attribute}={suite.attrib.get(attribute)}")
        for case in root.iter("testcase"):
            name = case.attrib.get("name", "").removesuffix("()")
            require(case.find("failure") is None and case.find("error") is None
                    and case.find("skipped") is None,
                    f"Unsuccessful or skipped test {case.attrib.get('classname')}.{name}")
            cases.append((case.attrib.get("classname", ""), name))
    missing = EXPECTED_TESTS - set(cases)
    require(not missing, f"Missing expected tests: {sorted(missing)}")
    return {"reports": len(reports), "tests": len(cases)}


def _paeth(a, b, c):
    p = a + b - c
    pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
    return a if pa <= pb and pa <= pc else b if pb <= pc else c


def png_summary_bytes(data: bytes, name: str = "png") -> dict:
    require(data.startswith(PNG_SIGNATURE), f"{name}: not a PNG")
    position = len(PNG_SIGNATURE)
    compressed = []
    width = height = depth = color_type = None
    ended = False
    while position < len(data):
        require(position + 12 <= len(data), f"{name}: truncated chunk")
        length = struct.unpack(">I", data[position:position + 4])[0]
        kind = data[position + 4:position + 8]
        end = position + 12 + length
        require(end <= len(data), f"{name}: truncated {kind!r}")
        payload = data[position + 8:position + 8 + length]
        crc = struct.unpack(">I", data[position + 8 + length:end])[0]
        require(zlib.crc32(kind + payload) & 0xFFFFFFFF == crc, f"{name}: bad CRC")
        if kind == b"IHDR":
            width, height, depth, color_type = struct.unpack(">IIBB", payload[:10])
        elif kind == b"IDAT":
            compressed.append(payload)
        elif kind == b"IEND":
            ended = True
        position = end
    require(ended and position == len(data) and compressed, f"{name}: invalid PNG ending")
    require(depth == 8 and color_type in (0, 2, 4, 6), f"{name}: unsupported PNG format")
    channels = {0: 1, 2: 3, 4: 2, 6: 4}[color_type]
    stride = width * channels
    try:
        raw = zlib.decompress(b"".join(compressed))
    except zlib.error as error:
        raise CandidateValidationError(f"{name}: invalid pixels: {error}") from error
    require(len(raw) == height * (stride + 1), f"{name}: unexpected pixel stream size")
    previous = bytearray(stride)
    pixels = bytearray()
    cursor = 0
    for _ in range(height):
        filter_type = raw[cursor]
        cursor += 1
        row = bytearray(raw[cursor:cursor + stride])
        cursor += stride
        for x in range(stride):
            left = row[x - channels] if x >= channels else 0
            up = previous[x]
            upper_left = previous[x - channels] if x >= channels else 0
            if filter_type == 1:
                row[x] = (row[x] + left) & 255
            elif filter_type == 2:
                row[x] = (row[x] + up) & 255
            elif filter_type == 3:
                row[x] = (row[x] + ((left + up) // 2)) & 255
            elif filter_type == 4:
                row[x] = (row[x] + _paeth(left, up, upper_left)) & 255
            else:
                require(filter_type == 0, f"{name}: invalid PNG filter")
        pixels.extend(row)
        previous = row
    # Do not use a coarse grid here: a sparse but valid Compose screen can
    # have its text/cards between grid points. Stop as soon as non-blank is
    # proven; a genuinely blank image still scans every pixel.
    colors = set()
    for offset in range(0, len(pixels), channels):
        colors.add(bytes(pixels[offset:offset + channels]))
        if len(colors) > 20:
            break
    return {"name": name, "width": width, "height": height, "bytes": len(data),
            "colors": len(colors), "pixel_sha256": hashlib.sha256(pixels).hexdigest()}


def png_summary(path: Path, expected_size: tuple[int, int] | None = None) -> dict:
    summary = png_summary_bytes(path.read_bytes(), path.name)
    if expected_size:
        require((summary["width"], summary["height"]) == expected_size,
                f"{path.name}: unexpected dimensions {summary['width']}x{summary['height']}")
    return summary


def validate_screenshots(directory: Path) -> list[dict]:
    summaries = [png_summary(directory / name, (1400, 1000)) for name in SCREENSHOTS]
    for summary in summaries:
        require(summary["colors"] > 20, f"{summary['name']}: screenshot appears blank")
    for screen in ("dashboard", "attendance", "settings-dark"):
        en = next(item for item in summaries if item["name"] == f"{screen}-en.png")
        ta = next(item for item in summaries if item["name"] == f"{screen}-ta.png")
        require(en["pixel_sha256"] != ta["pixel_sha256"], f"{screen}: EN/TA screenshots are identical")
    return summaries


def _normalise(name: str) -> str:
    while name.startswith("./"):
        name = name[2:]
    return name.lstrip("/")


def _archive_files(archive: Path, platform: str) -> dict[str, bytes]:
    files = {}
    if platform == "windows":
        with zipfile.ZipFile(archive) as source:
            for info in source.infolist():
                if not info.is_dir():
                    name = _normalise(info.filename)
                    require(name not in files, f"Duplicate archive entry: {name}")
                    files[name] = source.read(info)
    else:
        with tarfile.open(archive, "r:gz") as source:
            for info in source.getmembers():
                if info.isfile():
                    name = _normalise(info.name)
                    require(name not in files, f"Duplicate archive entry: {name}")
                    extracted = source.extractfile(info)
                    require(extracted is not None, f"Cannot read {name}")
                    files[name] = extracted.read()
    return files


def _jar_entries(data: bytes, name: str) -> set[str]:
    try:
        with zipfile.ZipFile(io.BytesIO(data)) as jar:
            return set(jar.namelist())
    except zipfile.BadZipFile as error:
        raise CandidateValidationError(f"{name}: invalid nested jar") from error


def _validate_icons(files: dict[str, bytes], source: str) -> None:
    png = next((data for name, data in files.items() if name.endswith("icons/site-ledger.png")), None)
    ico = next((data for name, data in files.items() if name.endswith("icons/site-ledger.ico")), None)
    require(png is not None and ico is not None, f"{source}: launcher icons are missing")
    summary = png_summary_bytes(png, "site-ledger.png")
    require(summary["width"] == 256 and summary["height"] == 256 and summary["colors"] > 5,
            f"{source}: launcher PNG is blank or has wrong dimensions")
    require(ico.startswith(b"\0\0\1\0") and len(ico) > 1000, f"{source}: invalid ICO")
    count = struct.unpack_from("<H", ico, 4)[0]
    require(count >= 2, f"{source}: ICO has too few sizes")


def _validate_file_map(files: dict[str, bytes], source: str) -> dict:
    application_jars = [name for name in files if name.endswith(".jar")
                        and ("sitekanakku" in Path(name).name.lower() or "site-ledger" in Path(name).name.lower())]
    require(bool(application_jars), f"{source}: missing Site Ledger application jar")
    application = sorted(application_jars)[0]
    entries = _jar_entries(files[application], application)
    missing = REQUIRED_RESOURCES - entries
    require(not missing, f"{source}: application jar lacks {sorted(missing)}")
    for resource in ("fonts/NotoSansTamil.ttf", "fonts/DejaVuSans.ttf"):
        with zipfile.ZipFile(io.BytesIO(files[application])) as jar:
            require(len(jar.read(resource)) > 1000, f"{source}: empty font {resource}")
    # Icons are resources in the application jar, not loose runtime files.
    with zipfile.ZipFile(io.BytesIO(files[application])) as jar:
        icon_files = {name: jar.read(name) for name in REQUIRED_RESOURCES if name.startswith("icons/")}
    _validate_icons(icon_files, source)
    runtime_jars = []
    for name in [name for name in files if name.endswith(".jar")]:
        if "androidx/compose/runtime/Composer.class" in _jar_entries(files[name], name):
            runtime_jars.append(name)
    require(bool(runtime_jars), f"{source}: no real Compose runtime jar")
    launchers = [name for name in files if "runtime" in Path(name).parts
                 and Path(name).name in {"java", "java.exe", "javaw.exe"}]
    modules = [name for name in files if "runtime" in Path(name).parts
               and Path(name).name == "modules" and Path(name).parent.name == "lib"]
    base_licenses = [name for name in files if "runtime" in Path(name).parts
                     and "java.base" in Path(name).parts and Path(name).name == "LICENSE"]
    runtime_entries = sorted(name for name in files if "runtime" in Path(name).parts)
    require(bool(launchers), f"{source}: bundled JRE has no Java launcher; runtime entries: {runtime_entries[:80]}")
    require(len(modules) == 1,
            f"{source}: expected one bundled Java modules image, found {modules}; runtime entries: {runtime_entries[:80]}")
    require(bool(base_licenses),
            f"{source}: bundled JRE lacks its java.base license; runtime entries: {runtime_entries[:80]}")
    require(len(files[modules[0]]) > 1024 and
            all(len(files[launcher]) > 1024 for launcher in launchers),
            f"{source}: bundled JRE files are unexpectedly small")
    licenses = [name for name in files if Path(name).name.lower() in
                {"license", "copying", "copyright", "ofl.txt", "dejavusans-license.txt"}]
    require(bool(licenses), f"{source}: missing license notices")
    return {"source": source, "application_jar": application,
            "resources": sorted(REQUIRED_RESOURCES), "runtime_jars": sorted(runtime_jars),
            "bundled_jre": {"launchers": sorted(launchers), "modules": modules[0]},
            "licenses": sorted(licenses)}


def validate_bundle(archive: Path, platform: str) -> dict:
    require(platform in {"windows", "ubuntu"}, "Unsupported platform")
    files = _archive_files(archive, platform)
    launchers = [name for name in files if "site" in Path(name).name.lower()
                 and "ledger" in Path(name).name.lower()
                 and (Path(name).suffix.lower() in {".bat", ".exe"} or Path(name).parent.name == "bin")]
    require(bool(launchers), f"{archive.name}: missing portable launcher")
    require("LICENSE" in files, f"{archive.name}: missing LICENSE")
    summary = _validate_file_map(files, archive.name)
    summary.update({"archive": archive.name, "archive_bytes": archive.stat().st_size,
                    "launcher": sorted(launchers)[0]})
    return summary


def _directory_files(root: Path) -> dict[str, bytes]:
    files = {}
    for path in root.rglob("*"):
        if not path.is_file():
            continue
        relative = path.relative_to(root)
        is_runtime = "runtime" in relative.parts and path.name in {"java", "java.exe", "javaw.exe", "modules", "LICENSE"}
        if path.suffix.lower() in {".jar", ".png", ".ico", ".ttf", ".txt"} or is_runtime:
            files[_normalise(relative.as_posix())] = path.read_bytes()
    return files


def _decompress_zstd(payload: bytes) -> bytes:
    try:
        library = ctypes.CDLL(ctypes.util.find_library("zstd") or "libzstd.so.1")
        library.ZSTD_getFrameContentSize.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
        library.ZSTD_getFrameContentSize.restype = ctypes.c_ulonglong
        library.ZSTD_decompressBound.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
        library.ZSTD_decompressBound.restype = ctypes.c_size_t
        library.ZSTD_decompress.argtypes = [ctypes.c_void_p, ctypes.c_size_t, ctypes.c_void_p, ctypes.c_size_t]
        library.ZSTD_decompress.restype = ctypes.c_size_t
        library.ZSTD_isError.argtypes = [ctypes.c_size_t]
        library.ZSTD_isError.restype = ctypes.c_uint
    except (OSError, AttributeError) as error:
        raise CandidateValidationError("Zstandard DEB support requires libzstd") from error
    source = ctypes.create_string_buffer(payload)
    size = library.ZSTD_getFrameContentSize(source, len(payload))
    unknown, invalid = (1 << 64) - 1, (1 << 64) - 2
    if size == unknown:
        size = library.ZSTD_decompressBound(source, len(payload))
    require(size != invalid and not library.ZSTD_isError(size), "Invalid Zstandard frame")
    output = ctypes.create_string_buffer(max(1, size))
    written = library.ZSTD_decompress(output, size, source, len(payload))
    require(not library.ZSTD_isError(written), "Cannot decompress Zstandard payload")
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
        name = header[:16].decode("ascii", "replace").strip().rstrip("/")
        try:
            size = int(header[48:58].decode("ascii").strip())
        except ValueError as error:
            raise CandidateValidationError(f"{archive.name}: invalid ar size") from error
        require(position + size <= len(data), f"{archive.name}: truncated ar member")
        if name.startswith("data.tar"):
            payloads.append((name, data[position:position + size]))
        position += size + size % 2
    require(bool(payloads), f"{archive.name}: no data.tar payload")
    files = {}
    for name, payload in payloads:
        if name.endswith(".zst"):
            payload, mode = _decompress_zstd(payload), "r:"
        elif name.endswith(".xz"):
            payload, mode = lzma.decompress(payload), "r:"
        elif name.endswith(".gz"):
            mode = "r:gz"
        else:
            mode = "r:*"
        try:
            with tarfile.open(fileobj=io.BytesIO(payload), mode=mode) as tar:
                for info in tar.getmembers():
                    if info.isfile():
                        extracted = tar.extractfile(info)
                        require(extracted is not None, f"Cannot read DEB entry {info.name}")
                        files[_normalise(info.name)] = extracted.read()
        except (tarfile.TarError, lzma.LZMAError) as error:
            raise CandidateValidationError(f"{archive.name}: invalid {name}: {error}") from error
    return files


def validate_installer(installer: Path, platform: str, app_image: Path | None = None) -> dict:
    if platform == "windows":
        data = installer.read_bytes()
        require(data.startswith(MSI_SIGNATURE) and len(data) > 1024, f"{installer.name}: invalid MSI")
        require(app_image is not None and app_image.is_dir(), "Windows MSI requires app-image")
        summary = _validate_file_map(_directory_files(app_image), installer.name)
        summary["format"] = "msi"
    else:
        summary = _validate_file_map(_deb_files(installer), installer.name)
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
        "screenshots": validate_screenshots(args.screenshots),
        "bundle": validate_bundle(args.archive, args.platform),
    }
    if args.installer:
        summary["installer"] = validate_installer(args.installer, args.platform, args.app_image)
    print("VALIDATION " + __import__("json").dumps(summary, sort_keys=True))
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (CandidateValidationError, FileNotFoundError, ET.ParseError, tarfile.TarError,
            zipfile.BadZipFile) as error:
        print(f"VALIDATION_ERROR: {error}", file=sys.stderr)
        raise SystemExit(1)
