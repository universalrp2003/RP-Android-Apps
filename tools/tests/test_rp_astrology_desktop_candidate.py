import ctypes
import ctypes.util
import gzip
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
    SCREENSHOT_SLUGS,
    CandidateValidationError,
    validate_bundle,
    validate_installer,
    validate_phase1_screenshots,
    validate_screenshots,
    validate_test_reports,
)


def png_chunk(kind, payload):
    return (struct.pack(">I", len(payload)) + kind + payload
            + struct.pack(">I", zlib.crc32(kind + payload) & 0xFFFFFFFF))


def make_png(width=2, height=2, seed=0):
    rows = []
    for y in range(height):
        row = bytearray([0])
        for x in range(width):
            row.extend(((seed + x + y) % 256,) * 4)
        rows.append(bytes(row))
    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    return (b"\x89PNG\r\n\x1a\n" + png_chunk(b"IHDR", header)
            + png_chunk(b"IDAT", zlib.compress(b"".join(rows))) + png_chunk(b"IEND", b""))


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
            "runtime/bin/java.exe": b"MZ" + b"\0" * 2048,
            "runtime/lib/modules": b"modules" + b"\0" * 2048,
            "runtime/legal/java.base/LICENSE": b"java license",
            "LICENSE": b"license",
        }
    return {
        "bin/rpastrology-desktop": b"#!/bin/sh\n",
        "lib/libswisseph.so": b"\x7fELF" + b"\0" * 2048,
        "lib/rpastrology-desktop.jar": application,
        "lib/runtime-desktop-1.9.0.jar": runtime,
        "lib/runtime/bin/java": b"\x7fELF" + b"\0" * 2048,
        "lib/runtime/lib/modules": b"modules" + b"\0" * 2048,
        "lib/runtime/legal/java.base/LICENSE": b"java license",
        "LICENSE": b"license",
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


def zstd_compress(data):
    """Create a streaming frame without a pledged/original content size."""
    library = ctypes.CDLL(ctypes.util.find_library("zstd"))
    library.ZSTD_createCCtx.restype = ctypes.c_void_p
    library.ZSTD_CCtx_setParameter.argtypes = [ctypes.c_void_p, ctypes.c_int, ctypes.c_int]
    library.ZSTD_CCtx_setParameter.restype = ctypes.c_size_t
    library.ZSTD_compressBound.argtypes = [ctypes.c_size_t]
    library.ZSTD_compressBound.restype = ctypes.c_size_t
    library.ZSTD_compress2.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_size_t,
                                       ctypes.c_void_p, ctypes.c_size_t]
    library.ZSTD_compress2.restype = ctypes.c_size_t
    library.ZSTD_isError.argtypes = [ctypes.c_size_t]
    library.ZSTD_isError.restype = ctypes.c_uint
    library.ZSTD_freeCCtx.argtypes = [ctypes.c_void_p]
    context = library.ZSTD_createCCtx()
    # ZSTD_c_contentSizeFlag = 200; zero matches dpkg-deb streaming frames.
    if library.ZSTD_isError(library.ZSTD_CCtx_setParameter(context, 200, 0)):
        raise RuntimeError("Could not configure zstd test payload")
    source = ctypes.create_string_buffer(data)
    output = ctypes.create_string_buffer(library.ZSTD_compressBound(len(data)))
    written = library.ZSTD_compress2(context, output, len(output), source, len(data))
    library.ZSTD_freeCCtx(context)
    if library.ZSTD_isError(written):
        raise RuntimeError("Could not create zstd test payload")
    return output.raw[:written]


def write_deb(path, files, compression="gz"):
    payload = io.BytesIO()
    with tarfile.open(fileobj=payload, mode="w") as tar:
        for name, data in files.items():
            info = tarfile.TarInfo(name)
            info.size = len(data)
            tar.addfile(info, io.BytesIO(data))
    raw = payload.getvalue()
    if compression == "zst":
        compressed = zstd_compress(raw)
        member = b"data.tar.zst"
    else:
        compressed = gzip.compress(raw)
        member = b"data.tar.gz"
    members = [(b"debian-binary", b"2.0\n"), (member, compressed)]
    with path.open("wb") as output:
        output.write(b"!<arch>\n")
        for name, data in members:
            header = (name.ljust(16) + b"0".ljust(12) + b"0".ljust(6) + b"0".ljust(6)
                      + b"100644".ljust(8) + str(len(data)).encode().ljust(10) + b"`\n")
            output.write(header + data + (b"\n" if len(data) % 2 else b""))


class RpAstrologyDesktopCandidateTest(unittest.TestCase):
    def test_expected_junit_cases_are_present_and_successful(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            cases = "".join(f'<testcase classname="{classname}" name="{name}"/>'
                            for classname, name in sorted(EXPECTED_TESTS))
            (root / "TEST-desktop.xml").write_text(
                f'<testsuite tests="{len(EXPECTED_TESTS)}" failures="0" errors="0" skipped="0">'
                + cases + "</testsuite>", encoding="utf-8")
            self.assertEqual(validate_test_reports(root),
                             {"reports": 1, "tests": len(EXPECTED_TESTS)})

    def test_missing_or_skipped_reference_test_fails_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            classname, name = sorted(EXPECTED_TESTS)[0]
            (root / "TEST-desktop.xml").write_text(
                '<testsuite tests="1" failures="0" errors="0" skipped="1">'
                f'<testcase classname="{classname}" name="{name}"><skipped/></testcase>'
                "</testsuite>", encoding="utf-8")
            with self.assertRaises(CandidateValidationError):
                validate_test_reports(root)

    def test_five_destinations_have_distinct_english_and_tamil_pngs(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            seed = 1
            for slug in SCREENSHOT_SLUGS:
                for language in ("en", "ta"):
                    (root / f"phase2-{slug}-{language}.png").write_bytes(make_png(seed=seed))
                    seed += 1
            summaries = validate_screenshots(root, expected_size=(2, 2))
            self.assertEqual(len(summaries), 10)
            self.assertEqual(len({item["pixel_sha256"] for item in summaries}), 10)
            (root / "phase2-sky-ta.png").write_bytes(
                (root / "phase2-sky-en.png").read_bytes())
            with self.assertRaises(CandidateValidationError):
                validate_screenshots(root, expected_size=(2, 2))

    def test_phase1_screenshots_are_still_required_and_distinct(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "phase1-en.png").write_bytes(make_png(seed=1))
            (root / "phase1-ta.png").write_bytes(make_png(seed=2))
            self.assertEqual(len(validate_phase1_screenshots(root, expected_size=(2, 2))), 2)
            (root / "phase1-ta.png").write_bytes((root / "phase1-en.png").read_bytes())
            with self.assertRaises(CandidateValidationError):
                validate_phase1_screenshots(root, expected_size=(2, 2))

    def test_windows_and_linux_bundles_contain_real_runtime_resources_and_license(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for platform in ("windows", "ubuntu"):
                with self.subTest(platform=platform):
                    archive = root / f"candidate-{platform}"
                    write_archive(archive, platform, bundle_files(platform))
                    summary = validate_bundle(archive, platform)
                    self.assertTrue(summary["runtime_jars"])
                    self.assertTrue(summary["native"].startswith("lib/"))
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

    def test_missing_bundled_jre_fails_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            files = bundle_files("ubuntu")
            del files["lib/runtime/bin/java"]
            del files["lib/runtime/lib/modules"]
            archive = root / "candidate.tar.gz"
            write_archive(archive, "ubuntu", files)
            with self.assertRaises(CandidateValidationError):
                validate_bundle(archive, "ubuntu")

    def test_deb_payload_and_msi_app_image_are_validated(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            files = bundle_files("ubuntu")
            deb = root / "RP-Astrology-Desktop-linux-x64.deb"
            write_deb(deb, files)
            summary = validate_installer(deb, "ubuntu")
            self.assertEqual(summary["format"], "deb")
            self.assertTrue(summary["native"].endswith("libswisseph.so"))

            app_image = root / "app-image"
            app_image.mkdir()
            windows_files = bundle_files("windows")
            for name, data in windows_files.items():
                target = app_image / name
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(data)
            msi = root / "RP-Astrology-Desktop-windows-x64.msi"
            msi.write_bytes(b"\xd0\xcf\x11\xe0\xa1\xb1\x1a\xe1" + b"\0" * 2048)
            summary = validate_installer(msi, "windows", app_image)
            self.assertEqual(summary["format"], "msi")

    @unittest.skipUnless(ctypes.util.find_library("zstd"), "libzstd is not available")
    def test_zstd_deb_payload_is_decoded(self):
        with tempfile.TemporaryDirectory() as directory:
            deb = Path(directory) / "RP-Astrology-Desktop-linux-x64.deb"
            write_deb(deb, bundle_files("ubuntu"), compression="zst")
            summary = validate_installer(deb, "ubuntu")
            self.assertEqual(summary["format"], "deb")
            self.assertTrue(summary["native"].endswith("libswisseph.so"))


if __name__ == "__main__":
    unittest.main()
