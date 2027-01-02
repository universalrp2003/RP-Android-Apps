import io
from pathlib import Path
import struct
import sys
import tarfile
import tempfile
import unittest
import zipfile
import zlib

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "tools"))
from rp_astrology_desktop_candidate import (  # noqa: E402
    EXPECTED_TESTS,
    REQUIRED_RESOURCES,
    CandidateValidationError,
    validate_bundle,
    validate_screenshots,
    validate_test_reports,
)


def png_chunk(kind, payload):
    return (
        struct.pack(">I", len(payload))
        + kind
        + payload
        + struct.pack(">I", zlib.crc32(kind + payload) & 0xFFFFFFFF)
    )


def make_png(width=2, height=2, seed=0):
    rows = []
    for y in range(height):
        row = bytearray([0])
        for x in range(width):
            row.extend(((seed + x + y) % 256,) * 4)
        rows.append(bytes(row))
    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    return (
        b"\x89PNG\r\n\x1a\n"
        + png_chunk(b"IHDR", header)
        + png_chunk(b"IDAT", zlib.compress(b"".join(rows)))
        + png_chunk(b"IEND", b"")
    )


def make_jar(entries):
    output = io.BytesIO()
    with zipfile.ZipFile(output, "w") as jar:
        for name, data in entries.items():
            jar.writestr(name, data)
    return output.getvalue()


def bundle_files(platform):
    application = make_jar({name: b"resource" for name in REQUIRED_RESOURCES})
    runtime = make_jar({"androidx/compose/runtime/Composer.class": b"runtime"})
    if platform == "windows":
        return {
            "bin/rpastrology-desktop.bat": b"@echo off",
            "lib/swisseph_jni.dll": b"MZ" + b"\0" * 2048,
            "lib/rpastrology-desktop.jar": application,
            "lib/runtime-desktop-1.9.0.jar": runtime,
        }
    return {
        "bin/rpastrology-desktop": b"#!/bin/sh\n",
        "lib/libswisseph.so": b"\x7fELF" + b"\0" * 2048,
        "lib/rpastrology-desktop.jar": application,
        "lib/runtime-desktop-1.9.0.jar": runtime,
    }


def write_archive(path, platform, files):
    if platform == "windows":
        with zipfile.ZipFile(path, "w") as archive:
            for name, data in files.items():
                archive.writestr(name, data)
    else:
        with tarfile.open(path, "w:gz") as archive:
            for name, data in files.items():
                info = tarfile.TarInfo(name)
                info.size = len(data)
                archive.addfile(info, io.BytesIO(data))


class RpAstrologyDesktopCandidateTest(unittest.TestCase):
    def test_expected_junit_cases_are_present_and_successful(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            cases = "".join(
                f'<testcase classname="{classname}" name="{name}"/>'
                for classname, name in sorted(EXPECTED_TESTS)
            )
            (root / "TEST-desktop.xml").write_text(
                '<testsuite tests="5" failures="0" errors="0" skipped="0">'
                + cases
                + "</testsuite>",
                encoding="utf-8",
            )
            self.assertEqual(validate_test_reports(root), {"reports": 1, "tests": 5})

    def test_missing_or_skipped_reference_test_fails_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            classname, name = sorted(EXPECTED_TESTS)[0]
            (root / "TEST-desktop.xml").write_text(
                '<testsuite tests="1" failures="0" errors="0" skipped="1">'
                f'<testcase classname="{classname}" name="{name}"><skipped/></testcase>'
                "</testsuite>",
                encoding="utf-8",
            )
            with self.assertRaises(CandidateValidationError):
                validate_test_reports(root)

    def test_english_and_tamil_pngs_must_be_valid_and_distinct(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "phase1-en.png").write_bytes(make_png(seed=1))
            (root / "phase1-ta.png").write_bytes(make_png(seed=2))
            summaries = validate_screenshots(root, expected_size=(2, 2))
            self.assertEqual([item["width"] for item in summaries], [2, 2])
            self.assertNotEqual(
                summaries[0]["pixel_sha256"], summaries[1]["pixel_sha256"]
            )
            (root / "phase1-ta.png").write_bytes(make_png(seed=1))
            with self.assertRaises(CandidateValidationError):
                validate_screenshots(root, expected_size=(2, 2))

    def test_windows_and_linux_bundles_contain_real_runtime_and_resources(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for platform in ("windows", "ubuntu"):
                with self.subTest(platform=platform):
                    archive = root / f"candidate-{platform}"
                    write_archive(archive, platform, bundle_files(platform))
                    summary = validate_bundle(archive, platform)
                    self.assertTrue(summary["runtime_jars"])
                    self.assertEqual(summary["native"].startswith("lib/"), True)
                    self.assertEqual(len(summary["resources"]), len(REQUIRED_RESOURCES))

    def test_empty_compose_alias_cannot_pass_as_real_runtime(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            files = bundle_files("windows")
            files["lib/runtime-desktop-1.9.0.jar"] = make_jar({"META-INF/MANIFEST.MF": b""})
            archive = root / "candidate.zip"
            write_archive(archive, "windows", files)
            with self.assertRaises(CandidateValidationError):
                validate_bundle(archive, "windows")


if __name__ == "__main__":
    unittest.main()
