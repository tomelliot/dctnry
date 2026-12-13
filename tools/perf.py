#!/usr/bin/env python3
"""Pull dctnry's on-device performance log over adb and summarise it.

    tools/perf.py                 pull from the connected device into ./perf-logs/, then summarise
    tools/perf.py --no-pull       summarise what is already in ./perf-logs/
    tools/perf.py --since 2026-12-01
    tools/perf.py --events search --min-ms 16     print raw events (here: searches slower than a frame)

The log is JSON Lines, one event per line, so jq/grep work on it directly too.
"""
import argparse, glob, json, os, subprocess, sys
from collections import defaultdict

REMOTE = "/sdcard/Android/data/app.wortlaut/files/perf/."


def pct(values, p):
    s = sorted(values)
    return s[min(len(s) - 1, int(len(s) * p / 100))]


def row(label, values, budget=None):
    if not values:
        return
    p95 = pct(values, 95)
    flag = "" if budget is None else ("  ok" if p95 < budget else f"  OVER {budget} ms")
    print(f"  {label:<28} n={len(values):<6} p50={pct(values, 50):8.2f}  p95={p95:8.2f}  max={max(values):8.2f} ms{flag}")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--dir", default="perf-logs")
    ap.add_argument("--no-pull", action="store_true")
    ap.add_argument("--since", help="YYYY-MM-DD, inclusive")
    ap.add_argument("--events", help="print raw events of this type instead of the summary")
    ap.add_argument("--min-ms", type=float, default=0, help="with --events: only those at least this slow")
    a = ap.parse_args()

    if not a.no_pull:
        os.makedirs(a.dir, exist_ok=True)
        r = subprocess.run(["adb", "pull", REMOTE, a.dir], capture_output=True, text=True)
        if r.returncode != 0:
            sys.exit("adb pull failed: " + (r.stderr or r.stdout).strip())

    events = []
    for path in sorted(glob.glob(os.path.join(a.dir, "perf-*.jsonl"))):
        if a.since and os.path.basename(path)[5:15] < a.since:
            continue
        with open(path, encoding="utf-8") as f:
            for line in f:
                try:
                    events.append(json.loads(line))
                except ValueError:
                    pass  # a line cut short by the process being killed
    if not events:
        sys.exit(f"no events in {a.dir}/")

    if a.events:
        for e in events:
            if e["ev"] != a.events:
                continue
            slowest = max((v for k, v in e.items() if k.endswith("_ms") and isinstance(v, (int, float))), default=0)
            if slowest >= a.min_ms:
                print(json.dumps(e, ensure_ascii=False))
        return

    by = defaultdict(list)
    for e in events:
        by[e["ev"]].append(e)
    print(f"{len(events)} events, {len(by['session'])} sessions, {events[0]['t'][:10]} to {events[-1]['t'][:10]}\n")

    print("Start (ms since process start)")
    row("first frame, cold", [e["since_process_start_ms"] for e in by["first_frame"] if e.get("cold")])
    row("fully drawn", [e["since_process_start_ms"] for e in by["fully_drawn"]], budget=400)
    row("dictionary open", [e["open_ms"] for e in by["dict_open"]])
    row("short prefixes into memory", [e["load_ms"] for e in by["short_prefixes"]])
    row("dictionary into file cache", [e["read_ms"] for e in by["page_cache"]])
    row("first-run copy", [e["install_ms"] for e in by["dict_open"] if e.get("copied")])

    # Work = everything the app does; the rest of the total is waiting for the display's next refresh.
    work = lambda e: e["total_ms"] - e.get("vsync_ms", 0)
    print("\nSearch, app work from keystroke to frame done (budget: p95 < 16 ms for 1-3 characters)")
    row("1-3 characters", [work(e) for e in by["search"] if e["len"] <= 3], budget=16)
    row("4+ characters", [work(e) for e in by["search"] if e["len"] > 3])
    row("  of which query", [e["db_ms"] for e in by["search"]])
    row("  of which frame", [e["frame_ms"] for e in by["search"] if "frame_ms" in e])
    row("  of which queue wait", [e["wait_ms"] for e in by["search"]])
    print("\nSearch, as seen (the same, plus waiting for the display)")
    row("1-3 characters", [e["total_ms"] for e in by["search"] if e["len"] <= 3])
    row("4+ characters", [e["total_ms"] for e in by["search"] if e["len"] > 3])

    print("\nActions, tap to frame done")
    names = defaultdict(list)
    for e in by["action"]:
        names[e["name"]].append(e["frame_ms"])
    for name in sorted(names):
        row(name, names[name])
    row("entry body loaded", [e["total_ms"] for e in by["entry_load"]])

    print("\nFrames by screen (a>b = during the transition from a to b)")
    seg = defaultdict(lambda: [0, 0, 0.0, 0.0])
    for e in by["frames"]:
        s = seg[e["screen"]]
        s[0] += e["n"]; s[1] += e["jank"]; s[2] = max(s[2], e["p95_ms"]); s[3] = max(s[3], e["max_ms"])
    for name in sorted(seg):
        n, jank, p95, mx = seg[name]
        print(f"  {name:<28} frames={n:<7} jank={jank:<5} ({100 * jank / n:4.1f}%)  worst p95={p95:7.2f}  max={mx:7.2f} ms")
    if by["jank"]:
        worst = sorted(by["jank"], key=lambda e: -e["total_ms"])[:5]
        print("\nSlowest frames")
        for e in worst:
            print(f"  {e['t']}  {e['screen']:<20} total={e['total_ms']:.1f} ms  ui={e['ui_ms']:.1f} ms")


if __name__ == "__main__":
    main()
