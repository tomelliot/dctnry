"""build-dict command line. Stages: download -> parse -> build (merge + emit) -> report."""

from __future__ import annotations

import argparse
import json
import sys
import time
from concurrent.futures import ProcessPoolExecutor


def _run_parse_job(name: str):
    from . import parse_freedict, parse_wikt
    mod = parse_wikt if name in parse_wikt.JOBS else parse_freedict
    return mod.run_job(name)


def cmd_download(args) -> None:
    from .sources import download
    download(update=args.update)


def cmd_parse(args) -> None:
    from . import parse_freedict, parse_wikt
    from .sources import STAGE, verified_lock
    verified_lock()
    names = list(parse_wikt.JOBS) + list(parse_freedict.JOBS)
    if args.only:
        names = [n for n in names if n in args.only]
    t0 = time.time()
    stats = {}
    with ProcessPoolExecutor(max_workers=min(4, len(names))) as pool:
        for name, st in pool.map(_run_parse_job, names):
            stats[name] = st
            print(f"parsed {name}: {st}  ({time.time() - t0:.0f}s)", flush=True)
    path = STAGE / "parse_stats.json"
    old = json.loads(path.read_text()) if path.exists() else {}
    old.update(stats)
    path.write_text(json.dumps(old, indent=2, sort_keys=True))


def cmd_build(args) -> None:
    from .merge import build
    build()


def cmd_report(args) -> None:
    from .report import write_report
    write_report()


def cmd_all(args) -> None:
    args.update = False
    args.only = None
    cmd_download(args)
    cmd_parse(args)
    cmd_build(args)
    cmd_report(args)


def cmd_verify(args) -> None:
    from .merge import verify_determinism
    sys.exit(0 if verify_determinism() else 1)


def cmd_query(args) -> None:
    from .rank import open_db, search, describe
    con = open_db()
    for q in args.q:
        print(f"== {q!r}")
        for r in search(con, q, limit=args.n):
            print("  ", describe(con, r))


def cmd_show(args) -> None:
    import json as _json
    from .rank import open_db
    con = open_db()
    for w in args.w:
        for e in con.execute("SELECT id, lang, lemma, pos, gender, plural, genitive, freq, summary, data "
                             "FROM entry WHERE lemma = ? ORDER BY id", (w,)):
            print(f"== #{e[0]} {e[1]}:{e[2]}:{e[3]} gender={e[4]} plural={e[5]} genitive={e[6]}\n   summary: {e[8]}")
            if e[9]:
                print("   data:", e[9][:700])
            for ord_, label, tr in con.execute(
                    "SELECT ord, label, translations FROM sense WHERE entry_id = ? ORDER BY ord", (e[0],)):
                items = ", ".join(f"{t}{'·' + g if g else ''}{'' if i else '?'}" for t, i, g in _json.loads(tr))
                print(f"   {ord_}. [{label or ''}] {items}")
            n = con.execute("SELECT count(*) FROM search_key WHERE entry_id = ?", (e[0],)).fetchone()[0]
            print(f"   {n} search keys")


def main(argv: list[str] | None = None) -> None:
    ap = argparse.ArgumentParser(prog="build-dict", description=__doc__)
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("download", help="fetch sources into cache/ and check them against sources.lock.json")
    p.add_argument("--update", action="store_true", help="re-download and move the pins")
    p.set_defaults(fn=cmd_download)
    p = sub.add_parser("parse", help="reduce the raw dumps to cache/stage/*.jsonl")
    p.add_argument("--only", nargs="*", help="job names (de_enwikt en_enwikt dewikt freedict_de freedict_en)")
    p.set_defaults(fn=cmd_parse)
    sub.add_parser("build", help="merge the staged data and write the SQLite file").set_defaults(fn=cmd_build)
    sub.add_parser("report", help="write REPORT.md from the built database").set_defaults(fn=cmd_report)
    sub.add_parser("all", help="download, parse, build, report").set_defaults(fn=cmd_all)
    sub.add_parser("verify-determinism", help="build twice and compare sha256").set_defaults(fn=cmd_verify)
    p = sub.add_parser("query", help="run the runtime ranking against the built database")
    p.add_argument("q", nargs="+")
    p.add_argument("-n", type=int, default=10)
    p.set_defaults(fn=cmd_query)
    p = sub.add_parser("show", help="print entries (senses, grammar) for exact lemmas")
    p.add_argument("w", nargs="+")
    p.set_defaults(fn=cmd_show)
    args = ap.parse_args(argv)
    args.fn(args)


if __name__ == "__main__":
    main()
