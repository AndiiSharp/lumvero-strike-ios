#!/usr/bin/env python3
"""Pick a plain iPhone simulator, preferring the newest iOS runtime."""
import json
import sys


def version_key(runtime: str) -> tuple:
    tail = runtime.split("iOS-")[-1]
    parts = []
    for piece in tail.replace("-", ".").split("."):
        parts.append(int(piece) if piece.isdigit() else 0)
    return tuple(parts)


def main() -> int:
    data = json.load(sys.stdin)
    ranked = []
    for runtime, rows in data.get("devices", {}).items():
        if "iOS" not in runtime:
            continue
        for row in rows:
            if not row.get("isAvailable", True):
                continue
            name = row.get("name", "")
            if not name.startswith("iPhone"):
                continue
            score = 10
            for token in ("Pro", "Plus", "Max", "SE", "mini"):
                if token in name:
                    score = 0
                    break
            ranked.append((score, version_key(runtime), name, row["udid"]))
    if not ranked:
        print("no iPhone simulator", file=sys.stderr)
        return 1
    ranked.sort(key=lambda item: (item[0], item[1]), reverse=True)
    score, _, name, udid = ranked[0]
    print(f"{name} score={score}", file=sys.stderr)
    print(udid)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
