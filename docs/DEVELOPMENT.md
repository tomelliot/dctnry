# Development

## Where things are

| Path | Contents |
|---|---|
| `app/` | The app: Compose UI, design system, Glance widget |
| `data/` | Dictionary access, search, normaliser, recents and favourites |
| `baselineprofile/` | Profile generator and Macrobenchmarks |
| `tools/build-dict/` | Python pipeline that builds `dict.db` from Wiktionary and FreeDict |
| `shared/` | Test vectors for the Python pipeline and the Kotlin code |
| `design/` | Information architecture, tokens, HTML mock-ups, critiques, [`DESIGN.md`](../design/DESIGN.md) |
| [`CONTRACTS.md`](CONTRACTS.md) | Normalisation, database schema, ranking and grammar data |
| [`DECISIONS.md`](../DECISIONS.md) | Design and engineering choices, with reasons |
| [`PERF.md`](../PERF.md) | Performance budgets and measurements |

The application id and the Kotlin package are `app.wortlaut`, the first name of the app.

## Build and install

You need JDK 21 or later, the Android SDK (platform 37.2, build-tools 37.0.0) and a `local.properties` file with `sdk.dir=…`.

1. Build the dictionary (see below), or copy an existing `dict.db` to `data/src/main/assets/dict.db`. Git ignores this file. Without it the app builds, but has nothing to search.

2. Create the signing key. Do this once. The script writes `wortlaut.keystore` and `keystore.properties`, which git ignores. Keep a backup: you need the same key to update an installed app.

   ```bash
   tools/make-keystore.sh
   ```

3. Build the release APK.

   ```bash
   ./gradlew :app:assembleRelease
   ```

4. Install it.

   ```bash
   adb install -r app/build/outputs/apk/release/app-release.apk
   ```

5. Open the app once, then apply the Baseline Profile. Android does this by itself later, usually overnight. Until then the app starts more slowly.

   ```bash
   adb shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE app.wortlaut/androidx.profileinstaller.ProfileInstallReceiver
   ```

   ```bash
   adb shell cmd package compile -m speed-profile -f app.wortlaut
   ```

`minSdk` is 37. For a phone on an older release, use the API level of the phone (`adb shell getprop ro.build.version.sdk`):

```bash
./gradlew :app:assembleRelease -Pwortlaut.minSdk=35
```

## Rebuild the dictionary

You need [uv](https://docs.astral.sh/uv/), a 1 GB download and a few minutes of processing.

```bash
cd tools/build-dict && uv run build-dict all
```

The pipeline downloads the sources, checks them against `sources.lock.json`, and writes `dict.db` and `REPORT.md`. It also copies `dict.db` to `data/src/main/assets/`. To move to the newest source files, use `uv run build-dict download --update`. [`tools/build-dict/README.md`](../tools/build-dict/README.md) describes each stage.

The same pinned inputs give the same `dict.db`. Between machines, only the SQLite version number in the file header (bytes 96 to 99) can differ, and the file's hash with it.

## Tests

Normaliser, ranking and a timing run of every prefix of 1 to 3 characters. These tests need the real `dict.db`.

```bash
./gradlew :data:testReleaseUnitTest
```

Screenshots of every screen in light and dark. The README uses the same images.

```bash
./gradlew :app:verifyRoborazziDebug
```

To record new images, use `recordRoborazziDebug`. Then `python3 tools/compare-screens.py` puts each one next to its HTML mock-up in `design/compare/`. On macOS, some entry and search screenshots come out blank at random and fail the check. Look at each changed image before you commit it.

Pipeline unit tests:

```bash
cd tools/build-dict && uv run pytest
```

## Benchmarks

Connect a phone that is unlocked, charging and above 25% battery. The Gradle benchmark tasks uninstall the app when they finish, and that deletes favourites and recents. `PERF.md` has the results.

```bash
./gradlew :data:connectedReleaseAndroidTest
```

```bash
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
```

To record the Baseline Profile again:

```bash
./gradlew :app:generateReleaseBaselineProfile
```

## Performance log

The app writes frame times, search times and start times to a file on the phone. It never sends them anywhere. With the phone connected, this command copies the log to `perf-logs/` and prints a summary. `PERF.md` describes the events.

```bash
tools/perf.py
```

## Design tokens

`design/tokens.json` is the only source. This command writes `design/tokens.css` and the app's `Theme.kt`:

```bash
python3 design/build_tokens.py
```
