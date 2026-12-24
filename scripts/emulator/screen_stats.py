#!/usr/bin/env python3
"""Victorious Framework · tells a blank (blacked-out) screen from a drawn one.

Reads a raw `adb exec-out screencap` dump (header + RGBA pixels), samples a grid of pixels and
prints a one-line verdict. Exit 0: drawn. Exit 2: blank. Exit 3: could not read.
"""
import struct
import sys


def main(path: str) -> int:
    try:
        data = open(path, "rb").read()
        w, h = struct.unpack("<II", data[:8])
    except Exception as exc:  # noqa: BLE001 - report and move on
        print(f"unreadable screencap: {exc}")
        return 3
    pixels = w * h * 4
    if w == 0 or h == 0 or len(data) < pixels:
        print(f"unreadable screencap: {w}x{h}, {len(data)} bytes")
        return 3
    body = data[len(data) - pixels:]
    colours, lit, total = set(), 0, 0
    step = 24
    for y in range(step // 2, h, step):
        row = y * w * 4
        for x in range(step // 2, w, step):
            i = row + x * 4
            r, g, b = body[i], body[i + 1], body[i + 2]
            colours.add((r & 0xF0, g & 0xF0, b & 0xF0))
            if r + g + b > 60:
                lit += 1
            total += 1
    drawn = len(colours) >= 8 and lit * 100 >= total
    print(f"{w}x{h} colours={len(colours)} lit={lit}/{total} -> {'drawn' if drawn else 'BLANK'}")
    return 0 if drawn else 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
