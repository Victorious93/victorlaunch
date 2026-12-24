#!/usr/bin/env python3
"""Victorious Framework · turns `am instrument -r` output into a pass/fail table.

Usage: instrument_report.py <instrument-output.txt> <summary.md>
Exit 0 when every test passed or was skipped, 1 otherwise (failures, crash, no result).
"""
import re
import sys

CODES = {0: "pass", -1: "ERROR", -2: "FAIL", -3: "ignored", -4: "skipped"}


def main(src: str, dst: str) -> int:
    text = open(src, encoding="utf-8", errors="replace").read()
    results, current, last = [], {}, None
    for line in text.splitlines():
        m = re.match(r"INSTRUMENTATION_STATUS: (\w+)=(.*)", line)
        if m:
            last = m.group(1)
            current[last] = m.group(2)
            continue
        m = re.match(r"INSTRUMENTATION_STATUS_CODE: (-?\d+)", line)
        if m:
            code = int(m.group(1))
            if code != 1:
                key = (current.get("class", "?"), current.get("test", "?"))
                results.append((key, CODES.get(code, str(code)), current.get("stack", "")))
            current, last = {}, None
            continue
        if last and not line.startswith("INSTRUMENTATION_"):
            current[last] += "\n" + line
    crashed = "Process crashed" in text or "INSTRUMENTATION_FAILED" in text
    timed_out = "timed out after" in text
    ok_line = re.search(r"^OK \((\d+) tests?\)", text, re.M)
    failed = [r for r in results if r[1] in ("FAIL", "ERROR")]
    lines = ["### Device smoke tests", ""]
    if timed_out:
        lines.append("**The tests hung and were stopped** (a test never finished). See logcat-full.txt.")
    elif crashed:
        lines.append("**VictorLaunch crashed during the tests** (the run stopped early). See logcat-full.txt.")
        lines.append("")
    lines += ["| Test | Result |", "|---|---|"]
    for (cls, test), res, _ in results:
        lines.append(f"| {cls.rsplit('.', 1)[-1]}.{test} | {res} |")
    for (cls, test), res, trace in failed:
        first = "\n".join(trace.strip().splitlines()[:6])
        lines += ["", f"<details><summary>{test}: {res}</summary>", "", "```", first, "```", "</details>"]
    if not results:
        lines.append("| (no results) | ERROR |")
    open(dst, "w", encoding="utf-8").write("\n".join(lines) + "\n")
    passed = ok_line is not None and not failed and not crashed
    print(f"smoke tests: {len(results)} results, {len(failed)} failed, crashed={crashed}, ok_line={bool(ok_line)}")
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1], sys.argv[2]))
