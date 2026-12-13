"""Download stage: fetch sources into cache/ and pin them in sources.lock.json."""

from __future__ import annotations

import hashlib
import json
import sys
import urllib.request
from email.utils import parsedate_to_datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CACHE = ROOT / "cache"
STAGE = CACHE / "stage"
OUT = ROOT / "out"
LOCK = ROOT / "sources.lock.json"
LICENSES = ROOT / "licenses"
REPO = ROOT.parents[1]
ASSET_DB = REPO / "data" / "src" / "main" / "assets" / "dict.db"
SHARED = REPO / "shared"

# name -> static facts. "version" for kaikki files is the server's Last-Modified date,
# captured into the lock file at download time (the URLs are not versioned).
SOURCES = {
    "kaikki-enwikt-German.jsonl.gz": {
        "title": "Wiktionary (English edition), German entries, via kaikki.org / wiktextract",
        "url": "https://kaikki.org/dictionary/German/kaikki.org-dictionary-German.jsonl.gz",
        "license": "CC BY-SA 4.0 (and GFDL)",
        "home": "https://kaikki.org/dictionary/German/",
    },
    "kaikki-enwikt-English.jsonl.gz": {
        "title": "Wiktionary (English edition), English entries, via kaikki.org / wiktextract",
        "url": "https://kaikki.org/dictionary/English/kaikki.org-dictionary-English.jsonl.gz",
        "license": "CC BY-SA 4.0 (and GFDL)",
        "home": "https://kaikki.org/dictionary/English/",
    },
    "kaikki-dewikt.jsonl.gz": {
        "title": "Wiktionary (German edition), via kaikki.org / wiktextract",
        "url": "https://kaikki.org/dictionary/downloads/de/de-extract.jsonl.gz",
        "license": "CC BY-SA 4.0 (and GFDL)",
        "home": "https://kaikki.org/dewiktionary/",
    },
    "freedict-deu-eng-1.9-fd1.src.tar.xz": {
        "title": "FreeDict German-English (Ding, TU Chemnitz)",
        "url": "https://download.freedict.org/dictionaries/deu-eng/1.9-fd1/freedict-deu-eng-1.9-fd1.src.tar.xz",
        "license": "GPL-3.0-or-later and AGPL-3.0-or-later (Ding source: GPL-2.0-or-later)",
        "home": "https://freedict.org/",
        "version": "1.9-fd1 (2022-04-15)",
    },
    "freedict-eng-deu-1.9-fd1.src.tar.xz": {
        "title": "FreeDict English-German (Ding, TU Chemnitz)",
        "url": "https://download.freedict.org/dictionaries/eng-deu/1.9-fd1/freedict-eng-deu-1.9-fd1.src.tar.xz",
        "license": "GPL-3.0-or-later and AGPL-3.0-or-later (Ding source: GPL-2.0-or-later)",
        "home": "https://freedict.org/",
        "version": "1.9-fd1 (2022-04-15)",
    },
    "freq-de_full.txt": {
        "title": "FrequencyWords 2018 (OpenSubtitles), German",
        "url": "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/de/de_full.txt",
        "license": "CC BY-SA 4.0 (content)",
        "home": "https://github.com/hermitdave/FrequencyWords",
        "version": "2018",
    },
    "freq-en_full.txt": {
        "title": "FrequencyWords 2018 (OpenSubtitles), English",
        "url": "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content/2018/en/en_full.txt",
        "license": "CC BY-SA 4.0 (content)",
        "home": "https://github.com/hermitdave/FrequencyWords",
        "version": "2018",
    },
}


def sha256_file(p: Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as f:
        while chunk := f.read(1 << 20):
            h.update(chunk)
    return h.hexdigest()


def load_lock() -> dict:
    return json.loads(LOCK.read_text()) if LOCK.exists() else {}


def _fetch(url: str, dest: Path) -> str | None:
    """Stream url to dest; returns the Last-Modified date (YYYY-MM-DD) if the server sent one."""
    tmp = dest.with_suffix(dest.suffix + ".part")
    req = urllib.request.Request(url, headers={"User-Agent": "build-dict/1"})
    with urllib.request.urlopen(req, timeout=120) as r, tmp.open("wb") as f:
        lm = r.headers.get("Last-Modified")
        while chunk := r.read(1 << 20):
            f.write(chunk)
    tmp.replace(dest)
    return parsedate_to_datetime(lm).strftime("%Y-%m-%d") if lm else None


def download(update: bool = False) -> dict:
    """Ensure every source is in cache/ and matches the lock.

    Without --update a file whose hash differs from the lock is an error: the upstream
    file changed (kaikki URLs are overwritten on every dump) and the build would no
    longer be the one that was pinned.
    """
    CACHE.mkdir(parents=True, exist_ok=True)
    lock = load_lock()
    changed = False
    for name, src in SOURCES.items():
        dest = CACHE / name
        pinned = lock.get(name)
        if dest.exists() and pinned and not update:
            digest = sha256_file(dest)
            if digest != pinned["sha256"]:
                sys.exit(f"{name}: cached file does not match sources.lock.json; "
                         f"delete it or run `build-dict download --update`")
            print(f"ok       {name}")
            continue
        last_modified = None
        if not dest.exists() or update:
            print(f"fetching {name} …", flush=True)
            last_modified = _fetch(src["url"], dest)
        digest = sha256_file(dest)
        if pinned and not update and digest != pinned["sha256"]:
            sys.exit(f"{name}: upstream no longer serves the pinned file "
                     f"(sha256 {digest[:12]}… != lock {pinned['sha256'][:12]}…). "
                     f"Run `build-dict download --update` to move the pin.")
        if pinned and digest == pinned["sha256"]:
            version = pinned["version"]  # same bytes: keep the recorded version, it ends up in the database
        else:
            version = src.get("version") or last_modified or (pinned or {}).get("version") or "unknown"
        entry = {"url": src["url"], "size": dest.stat().st_size, "sha256": digest, "version": version}
        if lock.get(name) != entry:
            lock[name] = entry
            changed = True
        print(f"pinned   {name}  {entry['size']:,} bytes  {version}")
    if changed:
        LOCK.write_text(json.dumps(lock, indent=2, sort_keys=True) + "\n")
    return lock


def verified_lock() -> dict:
    lock = load_lock()
    missing = [n for n in SOURCES if n not in lock or not (CACHE / n).exists()]
    if missing:
        sys.exit(f"missing sources {missing}; run `build-dict download` first")
    return lock
