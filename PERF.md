# Performance

**Status: cold start meets its budget. Search does not.** On a Pixel 9a, results for 1 to 3 letters are drawn 19 to 20 ms after the keystroke at p95, and the budget is 16 ms.

## Budgets

| budget | target | measured on device | met |
|---|---|---|---|
| query to rendered results, 1 to 3 character prefixes | < 16 ms p95 | 19.4 to 20.1 ms p95, 13.8 to 15.0 ms p50 | no |
| cold start to usable search field (TTFD) | < 400 ms | 182 ms median, 205 ms max | yes |
| transitions | 150 to 220 ms | 150 to 220 ms in the motion tokens, duration on screen not measured | not verified |

Pixel 9a, Android 17 (API 37), 60 Hz, release code with R8 and the Baseline Profile, measured on 2026-12-13.

## Benchmarks

Cold start, 15 starts each:

| | first frame (TTID) median | usable search field (TTFD) median | TTFD min to max |
|---|---|---|---|
| with Baseline Profile | 168 ms | 182 ms | 169 to 205 ms |
| without | 185 ms | 204 ms | 189 to 241 ms |

Frames, 10 runs each:

| | frame CPU time p50 | p95 | p99 | frame overrun p95 |
|---|---|---|---|---|
| type "verstehen" | 7.4 ms | 14.7 ms | 16.2 ms | -0.3 ms |
| open an entry and go back | 5.6 ms | 10.7 ms | 20.1 ms | 7.1 ms |

A positive overrun means that the frame missed its deadline. Typing stays inside the deadline at p95. Opening an entry and going back misses it on more than 5% of frames.

Search query without drawing:

| | median |
|---|---|
| 1 letter | 0.22 ms |
| 2 letters | 0.21 ms |
| 3 letters | 0.16 ms |
| long prefix | 0.19 ms |
| exact word | 0.18 ms |
| all prefixes of 1 to 3 letters | p50 0.12 ms, p95 0.48 ms, max 1.74 ms |

## Where the search time goes

The 16 ms budget is compared with the app's own work, from the keystroke to the end of the frame that draws the results. These times come from the performance log on the phone, over typed words. A 60 Hz screen can add up to 16.7 ms before that frame is visible, and this wait is not included.

- The query takes about 2 ms in the running app, including the thread switches. In the benchmark loop above it takes 0.2 ms.
- Drawing the rows takes about 10 ms at p50 and 14 to 15 ms at p95. The remaining work to meet the budget is here.

The first start after an install also copies the dictionary to app storage, which takes about 2.3 s. This happens once per dictionary version.

## What is in place

- R8 full mode and resource shrinking on the release build.
- A Baseline Profile and a Startup Profile, recorded on the Pixel 9a and committed in `app/src/release/generated/baselineProfiles/`. An APK installed with `adb` does not apply the profile by itself: `docs/DEVELOPMENT.md` has the commands.
- The finished result lists for all prefixes of 1 to 3 characters are precomputed (`short_prefix`) and held in memory.
- The dictionary is stored uncompressed in the APK and copied once to app storage. Later starts open the file and read it once in the background, so that longer queries find their pages in the file cache.
- The dictionary opens on a background dispatcher from `Application.onCreate`, and the first frame does not wait for it. `reportFullyDrawn` fires when the dictionary is ready and the search field is usable.
- Search runs on a single dedicated thread. Each keystroke cancels the previous query (`collectLatest`).
- List rows have stable keys and content types.

## Monitoring during normal use

The app keeps a performance log on the device. Nothing is sent anywhere, and the app has no network permission. The search times and the app-side start times above come from this log.

- **Where:** `/sdcard/Android/data/app.wortlaut/files/perf/perf-<date>.jsonl`, one JSON object per line,
  one file per day, 30 days kept. The same lines go to logcat under the tag `WortlautPerf`.
- **Frames:** AndroidX JankStats (the platform's FrameMetrics). Every frame is counted per screen and
  per transition (`search>entry`); each segment is written as a `frames` event with count, jank count
  and p50/p95/p99/max. Each janky frame is also written as a `jank` event with UI, CPU and total time.
- **Search:** one `search` event per completed query: text, hit count, time queued, query time, and
  keystroke to end of the UI thread's frame. Cancelled queries are not logged.
- **Actions:** `action` events for back, new search, opening a screen, favourite on/off and removing a
  recent, each with the time to the answering frame; `entry_load` for tap to entry body.
- **Start:** `session`, `first_frame` (cold or not), `fully_drawn`, and `dict_open` with the first-run
  copy time.
- **Tracing:** searches remain a `wortlaut.search` section for Perfetto / Android Studio.

"Frame done" in search and action timings means the UI thread finished that frame; rasterisation
follows and is covered by the frame events. Search events contain the words typed, so the log is a
lookup history: it sits in the app's own external folder and is removed with the app.

Pull and summarise with the phone plugged in:

```bash
tools/perf.py
```

Raw events, for example every search slower than one frame:

```bash
tools/perf.py --no-pull --events search --min-ms 16
```

Live:

```bash
adb logcat -s WortlautPerf
```

The platform's own counters work too: `adb shell dumpsys gfxinfo app.wortlaut`.

## Sizes

| artefact | size |
|---|---|
| `dict.db` | 198.6 MB (search keys 60.6, entries 47.6, key index 40.6, senses 39.2, short prefixes 9.7, hot prefixes 0.9) |
| release APK | 202.1 MB |
| installed, after first run | about 400 MB (APK plus the copied database) |

The database is above the ~150 MB the pipeline aimed for. `DECISIONS.md` lists what could be cut.

## Run the benchmarks

`docs/DEVELOPMENT.md` has the commands. The Gradle tasks uninstall the app when they finish, and that deletes favourites and recents. To keep them, install the APKs with `adb install -r -t` and start the tests with `adb shell am instrument`. The test APK of `:data` then needs `adb shell cmd package compile -m speed -f app.wortlaut.data.test` first, or the benchmarks stop with `NOT-AOT-COMPILED`.
