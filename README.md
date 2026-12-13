# dctnry

A personal, fully offline German ⇄ English dictionary for Android. Type a word, see the answer.
No network permission, no accounts, no settings.

- `app/` — the app (Compose, own design system, Glance widget)
- `data/` — dictionary access, search, normaliser, user data (recents, favourites)
- `baselineprofile/` — Baseline/Startup Profile generator and Macrobenchmarks
- `tools/build-dict/` — Python pipeline that builds `dict.db` from Wiktionary and FreeDict
- `shared/` — test vectors used by both the Python pipeline and the Kotlin code
- `design/` — information architecture, tokens, HTML mock-ups, renders, critiques, `DESIGN.md`
- `docs/CONTRACTS.md` — normalisation, database schema, ranking and grammar-data contracts
- `DECISIONS.md` — every choice the brief left open; `PERF.md` — measurements and what is still unmeasured

## Build and install

Needs JDK 21+, the Android SDK (platform 37.2, build-tools 37.0.0) and a `local.properties` with `sdk.dir=…`.

1. Build the dictionary (see below) or copy an existing `dict.db` to `data/src/main/assets/dict.db`.
   The file is git-ignored; without it the app builds but has nothing to search.
2. Create the local signing key once. It writes `wortlaut.keystore` and `keystore.properties`, both git-ignored.

```bash
tools/make-keystore.sh
```

3. Build the signed release APK.

```bash
./gradlew :app:assembleRelease
```

4. Install it.

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

`minSdk` defaults to 37. For a device on an older release, set it to that device's API level
(`adb shell getprop ro.build.version.sdk`):

```bash
./gradlew :app:assembleRelease -Pwortlaut.minSdk=35
```

## Rebuild the dictionary

Needs [uv](https://docs.astral.sh/uv/), a 1 GB download and a few minutes of processing.

```bash
cd tools/build-dict && uv run build-dict all
```

That downloads the sources (pinned by checksum in `sources.lock.json`), parses, merges, writes
`out/dict.db` plus `REPORT.md`, and the result is copied to `data/src/main/assets/dict.db`.
`uv run build-dict download --update` moves the pins to the newest dumps. Details, stages and
licences are in `tools/build-dict/README.md`.

The build is deterministic: the same pinned inputs give the same `dict.db`. Between machines, only the SQLite version number in the file header (bytes 96–99) can differ, and the file's hash with it.

## Tests

```bash
./gradlew :data:testReleaseUnitTest
```

Normaliser against `shared/normalize_vectors.json`, ranking against `shared/golden_queries.json`,
and a host-side timing run of every 1–3 character prefix. These need the real `dict.db`.

```bash
./gradlew :app:verifyRoborazziDebug
```

Screenshot tests for every screen in light and dark. Use `recordRoborazziDebug` to re-record;
`python3 tools/compare-screens.py` then lays each one beside its HTML render in `design/compare/`.

```bash
cd tools/build-dict && uv run pytest
```

Pipeline unit tests, including the same normaliser vectors.

## On-device performance

These need a connected device and have not been run yet — see `PERF.md`.

```bash
./gradlew :data:connectedReleaseAndroidTest
```

```bash
./gradlew :app:generateReleaseBaselineProfile
```

```bash
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
```

## Performance log

The app logs frame timing, search latency, action latency and start-up times to a file on the device
(never off it). With the phone plugged in, this pulls the log into `perf-logs/` and prints a summary
against the budgets; `PERF.md` describes the events.

```bash
tools/perf.py
```

## Design tokens

`design/tokens.json` is the single source. Regenerate `design/tokens.css` and
`app/src/main/kotlin/app/wortlaut/ui/theme/Theme.kt` with:

```bash
python3 design/build_tokens.py
```

## Licences

App code: GPL-3.0-or-later (`LICENSE`). Dictionary data: Wiktionary (CC BY-SA 4.0 / GFDL) via
kaikki.org, FreeDict deu-eng and eng-deu (GPL), plus a word-frequency list; all credited on the
in-app About screen. Font: Atkinson Hyperlegible Next (OFL). Icons: Material Symbols (Apache 2.0).
