# Performance

**Status: the §3 budgets are not verified.** They are defined on a physical device with a release
build, and this build environment had no device and could not run an emulator (no hardware
virtualisation). Nothing below is an on-device number. By the brief's own rule the task does not
pass until the three device commands at the bottom have been run and meet the budgets.

## Budgets

| budget | target | measured on device |
|---|---|---|
| query → rendered results, 1–3 character prefixes | < 16 ms p95 | not measured |
| cold start to usable search field (TTFD) | < 400 ms | not measured |
| transitions | 150–220 ms | set to 150–220 ms in the motion tokens; frame timing not measured |

## What was measured (host JVM, not a device)

The real Kotlin search code against the final `dict.db` (476,198 entries, 1,539,326 search keys,
188.9 MB), under Robolectric with native SQLite on the build machine's x86 CPU.

| measurement | result |
|---|---|
| search over every distinct 1–3 character prefix, per query | p50 0.11 ms, p95 0.56 ms, max 21 ms (first query, cold cache) |
| Python reference ranking over the same 6,926 prefixes | p50 0.02 ms, p95 0.16 ms, max 2.0 ms |

This covers the database query and row decoding only — no Compose frame, no device storage, no ART.
It shows the query plan is sound (every hot prefix is a precomputed lookup, the rest are short index
range scans), and leaves most of a 16 ms frame for a phone that is several times slower; it does not
prove the budget.

## What is in place

- R8 full mode and resource shrinking on the release build. `classes.dex` is 2.6 MB.
- The dictionary is stored uncompressed in the APK and copied once to app storage on first run
  (188.9 MB sequential copy; this first-run cost is unmeasured). Later starts only open the file.
- Dictionary is opened and warmed on a background dispatcher from `Application.onCreate`; the first
  frame does not wait for it. The splash screen exits immediately. `reportFullyDrawn` fires when the
  dictionary is ready and the search field is usable.
- Search runs on a single dedicated thread; each keystroke cancels the previous query (`collectLatest`).
- Compose compiler report: 50 composables, 45 restartable, all 45 skippable. List rows have stable
  keys and content types.
- `:baselineprofile` has the profile generator (launch, typing, open entry, grammar hub; the launch
  journey also feeds the Startup Profile), a cold-start benchmark and a typing frame-timing benchmark.
  **The profile has not been generated**, so the APK carries only the libraries' own profiles.
- `:data` has an on-device microbenchmark of the search path with a p95 assertion.

## Sizes

| artefact | size |
|---|---|
| `dict.db` | 188.9 MB (search keys 60.6, entries 47.6, key index 40.6, senses 39.2, hot prefixes 0.9) |
| release APK | 192.2 MB |
| installed, after first run | about 380 MB (APK plus the copied database) |

The database is above the ~150 MB the pipeline aimed for; `DECISIONS.md` lists what could be cut.

## To finish on a device

Search microbenchmark (asserts p95 < 16 ms for 1–3 character prefixes):

```bash
./gradlew :data:connectedReleaseAndroidTest
```

Generate the Baseline and Startup Profiles into `app/src/release/generated/baselineProfiles/`, then rebuild:

```bash
./gradlew :app:generateReleaseBaselineProfile
```

Cold start (TTID/TTFD) and typing frame timing:

```bash
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
```

Record the results in the table at the top.
