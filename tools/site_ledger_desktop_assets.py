#!/usr/bin/env python3
"""Render Site Ledger's Android vector launcher as PNG and multi-size ICO.

The renderer intentionally uses only Python's standard library.  It supports
the small SVG-path subset used by ic_sitekanakku.xml (lines, relative commands,
and elliptical arcs), so CI can reproduce the checked-in icons without a SVG
delegate or ImageMagick.  Run with --check to fail if the assets drift.
"""
from __future__ import annotations

import argparse
import math
import re
import struct
import sys
import xml.etree.ElementTree as ET
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "sitekanakku/app/src/main/res/drawable/ic_sitekanakku.xml"
OUTPUT = ROOT / "sitekanakku/desktop/src/main/resources/icons"
TOKEN = re.compile(r"[AaHhLlMmVvZz]|[-+]?(?:\d*\.\d+|\d+)")


def color(value: str) -> tuple[int, int, int, int]:
    value = value.lstrip("#")
    if len(value) == 6:
        return (int(value[0:2], 16), int(value[2:4], 16), int(value[4:6], 16), 255)
    if len(value) == 8:
        return (int(value[0:2], 16), int(value[2:4], 16), int(value[4:6], 16), int(value[6:8], 16))
    raise ValueError(f"Unsupported color: {value}")


def arc_points(start, end, rx, ry, rotation, large, sweep):
    """Flatten an SVG endpoint arc into line segments."""
    if rx == 0 or ry == 0 or start == end:
        return [end]
    rx, ry = abs(rx), abs(ry)
    phi = math.radians(rotation % 360)
    cp, sp = math.cos(phi), math.sin(phi)
    dx, dy = (start[0] - end[0]) / 2, (start[1] - end[1]) / 2
    x1 = cp * dx + sp * dy
    y1 = -sp * dx + cp * dy
    scale = x1 * x1 / (rx * rx) + y1 * y1 / (ry * ry)
    if scale > 1:
        factor = math.sqrt(scale)
        rx *= factor
        ry *= factor
    numerator = rx * rx * ry * ry - rx * rx * y1 * y1 - ry * ry * x1 * x1
    denominator = rx * rx * y1 * y1 + ry * ry * x1 * x1
    factor = math.sqrt(max(0.0, numerator / denominator)) if denominator else 0
    if large == sweep:
        factor = -factor
    cx1 = factor * rx * y1 / ry
    cy1 = -factor * ry * x1 / rx
    cx = cp * cx1 - sp * cy1 + (start[0] + end[0]) / 2
    cy = sp * cx1 + cp * cy1 + (start[1] + end[1]) / 2

    def angle(ux, uy, vx, vy):
        return math.atan2(ux * vy - uy * vx, ux * vx + uy * vy)

    theta = math.atan2((y1 - cy1) / ry, (x1 - cx1) / rx)
    delta = angle((x1 - cx1) / rx, (y1 - cy1) / ry,
                  (-x1 - cx1) / rx, (-y1 - cy1) / ry)
    if not sweep and delta > 0:
        delta -= 2 * math.pi
    elif sweep and delta < 0:
        delta += 2 * math.pi
    points = []
    for index in range(1, 17):
        t = theta + delta * index / 16
        points.append((cx + rx * cp * math.cos(t) - ry * sp * math.sin(t),
                       cy + rx * sp * math.cos(t) + ry * cp * math.sin(t)))
    points[-1] = end
    return points


def parse_path(data: str):
    tokens = TOKEN.findall(data)
    index = 0
    command = None
    current = (0.0, 0.0)
    start = current
    subpaths = []
    points = []

    def number():
        nonlocal index
        value = float(tokens[index])
        index += 1
        return value

    def finish():
        nonlocal points
        if points:
            subpaths.append(points)
            points = []

    while index < len(tokens):
        if tokens[index].isalpha():
            command = tokens[index]
            index += 1
        if command is None:
            raise ValueError(f"Path has no command: {data}")
        if command in "Zz":
            finish()
            current = start
            command = None
            continue
        relative = command.islower()
        kind = command.upper()
        if kind == "M":
            finish()
            x, y = number(), number()
            if relative:
                x, y = current[0] + x, current[1] + y
            current = start = (x, y)
            points = [current]
            command = "l" if relative else "L"
        elif kind == "L":
            x, y = number(), number()
            if relative:
                x, y = current[0] + x, current[1] + y
            current = (x, y)
            points.append(current)
        elif kind == "H":
            x = number()
            if relative:
                x += current[0]
            current = (x, current[1])
            points.append(current)
        elif kind == "V":
            y = number()
            if relative:
                y += current[1]
            current = (current[0], y)
            points.append(current)
        elif kind == "A":
            rx, ry, rotation = number(), number(), number()
            large, sweep = int(number()), int(number())
            x, y = number(), number()
            if relative:
                x, y = current[0] + x, current[1] + y
            end = (x, y)
            points.extend(arc_points(current, end, rx, ry, rotation, large, sweep))
            current = end
        else:
            raise ValueError(f"Unsupported path command {command}")
    finish()
    return subpaths


def inside(point, polygons):
    x, y = point
    result = False
    for polygon in polygons:
        for index, (x1, y1) in enumerate(polygon):
            x2, y2 = polygon[index - 1]
            if (y1 > y) != (y2 > y):
                crossing = (x2 - x1) * (y - y1) / (y2 - y1) + x1
                if x < crossing:
                    result = not result
    return result


def distance_to_segment(point, a, b):
    px, py = point
    ax, ay = a
    bx, by = b
    dx, dy = bx - ax, by - ay
    if dx == dy == 0:
        return math.hypot(px - ax, py - ay)
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def render(size: int = 256, supersample: int = 3):
    root = ET.parse(SOURCE).getroot()
    high = size * supersample
    pixels = bytearray(high * high * 4)

    def put(x, y, rgba):
        offset = (y * high + x) * 4
        pixels[offset:offset + 4] = bytes(rgba)

    for element in root.findall("{http://schemas.android.com/apk/res/android}path"):
        # Android attributes are unqualified in the XML parser's ElementTree
        # representation only when using the literal attribute names below.
        pass
    for element in root.iter():
        if not element.tag.endswith("path"):
            continue
        data = element.attrib.get("{http://schemas.android.com/apk/res/android}pathData")
        if data is None:
            continue
        subpaths = parse_path(data)
        fill = element.attrib.get("{http://schemas.android.com/apk/res/android}fillColor")
        stroke = element.attrib.get("{http://schemas.android.com/apk/res/android}strokeColor")
        if fill:
            rgba = color(fill)
            all_points = [point for path in subpaths for point in path]
            min_x = max(0, int(min(p[0] for p in all_points) / 48 * high) - 2)
            max_x = min(high - 1, int(max(p[0] for p in all_points) / 48 * high) + 2)
            min_y = max(0, int(min(p[1] for p in all_points) / 48 * high) - 2)
            max_y = min(high - 1, int(max(p[1] for p in all_points) / 48 * high) + 2)
            for py in range(min_y, max_y + 1):
                for px in range(min_x, max_x + 1):
                    if inside(((px + .5) * 48 / high, (py + .5) * 48 / high), subpaths):
                        put(px, py, rgba)
        if stroke:
            rgba = color(stroke)
            width = float(element.attrib.get("{http://schemas.android.com/apk/res/android}strokeWidth", "1"))
            radius = width / 2
            for path in subpaths:
                for a, b in zip(path, path[1:]):
                    min_x = max(0, int((min(a[0], b[0]) - radius) / 48 * high) - 1)
                    max_x = min(high - 1, int((max(a[0], b[0]) + radius) / 48 * high) + 1)
                    min_y = max(0, int((min(a[1], b[1]) - radius) / 48 * high) - 1)
                    max_y = min(high - 1, int((max(a[1], b[1]) + radius) / 48 * high) + 1)
                    for py in range(min_y, max_y + 1):
                        for px in range(min_x, max_x + 1):
                            point = ((px + .5) * 48 / high, (py + .5) * 48 / high)
                            if distance_to_segment(point, a, b) <= radius:
                                put(px, py, rgba)
    return resize(pixels, high, size, supersample)


def resize(pixels, high, size, factor):
    output = bytearray(size * size * 4)
    for y in range(size):
        for x in range(size):
            sums = [0, 0, 0, 0]
            for sy in range(factor):
                for sx in range(factor):
                    offset = (((y * factor + sy) * high) + x * factor + sx) * 4
                    for channel in range(4):
                        sums[channel] += pixels[offset + channel]
            offset = (y * size + x) * 4
            output[offset:offset + 4] = bytes(value // (factor * factor) for value in sums)
    return bytes(output)


def chunk(kind, payload):
    return struct.pack(">I", len(payload)) + kind + payload + struct.pack(">I", zlib.crc32(kind + payload) & 0xFFFFFFFF)


def png(rgba, size):
    rows = b"".join(b"\0" + rgba[y * size * 4:(y + 1) * size * 4] for y in range(size))
    header = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b"")


def icons():
    base = render(256)
    result = {}
    for size in (256, 128, 64, 48, 32, 16):
        if size == 256:
            rgba = base
        else:
            # Box-average the already anti-aliased 256px image.
            factor = 256 // size
            small = bytearray(size * size * 4)
            for y in range(size):
                for x in range(size):
                    sums = [0, 0, 0, 0]
                    for sy in range(factor):
                        for sx in range(factor):
                            offset = (((y * factor + sy) * 256) + x * factor + sx) * 4
                            for channel in range(4):
                                sums[channel] += base[offset + channel]
                    offset = (y * size + x) * 4
                    small[offset:offset + 4] = bytes(v // (factor * factor) for v in sums)
            rgba = bytes(small)
        result[size] = png(rgba, size)
    return result


def ico(images):
    header = struct.pack("<HHH", 0, 1, len(images))
    offset = 6 + 16 * len(images)
    entries = []
    payload = []
    for size, data in images.items():
        dimension = 0 if size == 256 else size
        entries.append(struct.pack("<BBBBHHII", dimension, dimension, 0, 0, 1, 32, len(data), offset))
        payload.append(data)
        offset += len(data)
    return header + b"".join(entries) + b"".join(payload)


def generate():
    images = icons()
    return {OUTPUT / "site-ledger.png": images[256], OUTPUT / "site-ledger.ico": ico(images)}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="compare generated assets without writing")
    args = parser.parse_args(argv)
    generated = generate()
    if args.check:
        for path, data in generated.items():
            if not path.is_file() or path.read_bytes() != data:
                raise SystemExit(f"Icon is stale or missing: {path}")
        print("Site Ledger icons match ic_sitekanakku.xml")
        return 0
    for path, data in generated.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        print(f"wrote {path} ({len(data)} bytes)")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (ET.ParseError, ValueError, IndexError) as error:
        print(f"ASSET_ERROR: {error}", file=sys.stderr)
        raise SystemExit(1)
