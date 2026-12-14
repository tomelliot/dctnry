# Decisions

Choices made where the brief was silent or left a choice open, with the reasoning. Newest facts about the
data are in `tools/build-dict/REPORT.md`; measurements are in `PERF.md`; design reasoning is in `design/`.

## Environment this was built in

- The first version was built in a cloud container without an Android device. It was then installed, tested and measured on a Pixel 9a (Android 17, API 37, 60 Hz). `PERF.md` has the results.
- JVM tests cover the rest: Robolectric with native SQLite runs the real search code against the real dictionary, and Roborazzi renders every screen.

## Versions (checked against Maven metadata and the SDK repository on 2026-12-13)

| Component | Version | Note |
|---|---|---|
| Android SDK platform | 37.2 (`compileSdk` 37 minor 2), `targetSdk` 37 | newest stable platform in the SDK repository |
| `minSdk` | 37 | the API level of the Pixel 9a and the current stable release. One line to change: `wortlaut.minSdk` in `gradle.properties` |
| Build tools | 37.0.0 | |
| Android Gradle Plugin | 9.5.3 | built-in Kotlin (no `kotlin-android` plugin) |
| Gradle | 9.9.4 (wrapper) | AGP 9.5 needs ≥ 9.6.0 |
| Kotlin | 2.5.0 | via the Compose compiler plugin version |
| Compose BOM | 2026.12.00 | Compose 1.13.1, Material 3 1.5.0 |
| Activity Compose | 1.13.0 | |
| Core KTX / SplashScreen | 1.19.1 / 1.2.0 | |
| Glance AppWidget | 1.2.0 | |
| WorkManager | 2.12.0 | only because Glance depends on it, see below |
| ProfileInstaller | 1.4.1 | |
| Benchmark (micro, macro, baseline profile plugin) | 1.5.0 | |
| kotlinx.coroutines | 1.11.0 | |
| Robolectric / Roborazzi | 4.18.1 / 1.82.0 | Robolectric 4.18 is the first with an Android 17 (API 37) runtime |
| JUnit / AndroidX Test ext / runner / UI Automator | 4.13.2 / 1.3.0 / 1.7.0 / 2.4.1 | |
| JDK | 21 (toolchain), bytecode target 17 | |
| Python / uv | 3.13 / current | data pipeline and token generator |

## Naming

- The app is named **dctnry** (first built as Wortlaut). Application id, root package and class names stay `app.wortlaut`: the user never sees them, and a new id would install as a second app without the existing favourites and recents.

## Architecture

- **Modules:** `:app` (UI, widget), `:data` (normaliser, dictionary access, search, recents/favourites),
  `:baselineprofile` (profile generator and macrobenchmarks). The on-device search microbenchmark lives in
  `:data`'s `androidTest` so no fourth module is needed. `tools/` is outside Gradle.
- **No DI framework.** `WortlautApp` is the container: it owns the dictionary `Deferred`, the user store
  and the single `AppModel`.
- **No navigation library, no ViewModel, no kotlinx.serialization, no Room.** Navigation is a
  `SnapshotStateList<Screen>` rendered through `AnimatedContent` inside a `SharedTransitionLayout`; JSON is
  parsed with the platform's `org.json`. Each of the omitted libraries would add classes to load at
  startup for something a few dozen lines cover at this size.
- **The activity handles all configuration changes itself** (`android:configChanges`), so rotation or a
  dark-mode switch recomposes instead of recreating, and all state can live in one process-scoped model.
- **One dictionary thread.** A single-thread dispatcher owns both SQLite files. Queries take well under a
  millisecond on a desktop CPU, so a pool would only add contention; `collectLatest` drops a stale query's
  result as soon as a newer keystroke arrives.
- **Fuzzy matching hook:** `Dictionary` takes a list of `FallbackStage`s that run only when exact + prefix
  search returns nothing. It is empty in v1.

## Search and ranking

- **Normalisation removes separators instead of collapsing them to one space** ("E-Mail", "e mail" and
  "email" all become `email`; "guten Morgen" becomes `gutenmorgen`). The brief says "collapse whitespace
  and hyphens"; removing them makes hyphenation and compound spacing irrelevant to a lookup, and prefix
  search across a space still works ("guten m" → `gutenm`).
- **The output alphabet is exactly `[a-z0-9]`**, produced by NFD decomposition plus a small explicit map
  (ß, æ, œ, ø, ł, …). No locale-dependent or Unicode-version-dependent call is involved, which is what
  makes the Python and Kotlin implementations provably identical on the shared vectors.
- **A leading article is stripped only when something follows it**, so "der", "die", "a", "to" are still
  findable as words. Consequence: an English query such as "die hard" loses its "die". Accepted.
- **`prefix_top` table.** A plain range scan cannot meet 16 ms for one-letter prefixes: "s" matches
  hundreds of thousands of keys that would all have to be sorted by weight. So the pipeline precomputes
  the top 50 for every prefix with more than 256 matching keys (about 4 000 prefixes); every other prefix
  is a range scan that sorts at most 256 rows. The B-tree index on `(key, weight)` from the brief is still
  what serves exact matches (already in rank order) and the short range scans.
- **`weight = kind × 10 000 000 + frequency rank`**, with `entry.freq` a unique total order (words missing
  from the frequency list follow the known ones, shorter first). Exact-vs-prefix is decided by which query
  found the row, so the four-tier ranking in the brief falls out of two index-ordered queries.
- **`short_prefix` table, loaded into memory.** It holds the finished result list for all 6,926 prefixes of 1 to 3 characters (9.7 MB), and the app reads it in slices after the dictionary opens. On a Pixel 9a a keystroke otherwise touched 40 to 70 scattered pages, and reading them from storage took most of the frame. The lists come from the same ranking code, and a test checks that they equal the answer from the tables.
- **The dictionary file is read once on every start**, in the background, so that longer queries find their pages in the system's file cache. Android drops that cache when memory is short.
- **The top hit's entry is loaded with the results when it is an exact match**, so the "best" row can show
  plural/genitive or principal parts. One extra primary-key read per keystroke at most.
- **Recents and favourites are stored by (language, lemma, part of speech, gender)**, not entry id, because
  ids change when the dictionary is rebuilt. They also store the summary line so the widget never has to
  open the 200 MB dictionary.

## Shipping the dictionary

- **Uncompressed asset + one-time copy** to `noBackupFilesDir`, keyed by a hash of the DB that Gradle bakes
  into the build (`DictStamp`). Later launches do one `stat`. The copy is a kernel-side
  `FileChannel.transferFrom` from the asset's file descriptor.
- **The file-descriptor approach was not benchmarked because it is not available with the fixed stack:**
  framework `SQLiteDatabase` can only open a path, and a DB stored inside the APK lives at an offset in
  the zip, which needs a custom SQLite VFS (i.e. a bundled SQLite build). That would add a native library
  to load at startup to save a one-off copy. The brief asked for both to be benchmarked; only the copy
  path exists. It takes about 2.3 s on a Pixel 9a, once per dictionary version.
- **`dict.db` is not committed** (about 200 MB, over GitHub's file limit). `tools/build-dict` rebuilds it
  byte-identically from the pinned sources in `sources.lock.json`.

## Widget and permissions

- Glance depends on WorkManager, which would initialise at every process start and add four permissions
  (`ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`, `FOREGROUND_SERVICE`). Both are removed:
  the `WorkManagerInitializer` is taken out of the manifest and `WortlautApp` implements
  `Configuration.Provider`, so WorkManager starts only when the widget needs a session; the permissions
  are stripped with `tools:node="remove"`. I checked WorkManager 2.12.0's bytecode: wake locks are only
  taken for foreground work, jobs are scheduled non-persisted, and the network tracker catches the
  `SecurityException`; Glance uses none of those paths. **The widget has not been tested on a device.**
- The resulting APK declares no permissions except androidx.core's internal signature permission.
- The widget's book icon opens the grammar hub; rows open their entry; the bar opens focused search.

## Design

- **Impeccable could not be installed.** GitHub access from the build container is limited to this
  repository, and the `impeccable` npm package turned out to be a launcher for a closed binary with no
  readable skill text. Its `shape`, `critique`, `audit`, `polish` and `extract` steps were therefore
  applied by hand from the public command documentation; `design/DESIGN.md` ("Provenance") maps each
  artefact to the command it stands in for. If you have the skill installed locally, re-running
  `critique` on `design/final/` would be a cheap independent check.
- **The interactive accent is ink, not a colour.** `accent` equals the text colour, so the four gender hues
  are the only hue anywhere, as the brief requires of gender. Focus, selection and the favourite star are
  shown by weight and fill.
- **Feminine is crimson and plural is ochre**, keeping the m/f/n/pl hues at least 50° apart with ≥ 4.5:1
  contrast in both themes; `design/build_tokens.py` fails if either regresses.
- **Font: Atkinson Hyperlegible Next** (variable, OFL): built for legibility at small sizes, has ẞ and
  tabular figures. It has no arrow glyphs, so arrows are Material Symbols.
- **Search results are bottom-anchored** (best match directly above the field) and the search field sits
  in a persistent dock at the bottom of every screen. From any depth a new lookup is one tap.
- **No DE/EN badge.** Side + edge was unambiguous in every critique round.
- **Deviations from the mock-ups in the Compose build** (all visible in `design/compare/`):
  the dock swaps content instantly instead of cross-fading; the dock casts no shadow over scrolling
  content; conjugation tables do not bold the endings (declension tables do); the entry's secondary
  translations are the first translation of the next senses rather than more from the first sense.
- **Grammar tile icons** follow the design's icon set (`person`, `view_column`, `text_format`, `explore`,
  `autorenew`, `reorder`, `stacks`, `replay`) and hints were shortened to fit one line.
- **Type under every word in a list.** Rows for the same word, such as *arm* (adj) and *arm* (adv), looked like duplicates. The short type is under the word on both sides, so it has one place and takes no width from the translations. `design/mock/pos/` compares the sizes.
- **German and English entries are not joined into one row.** *die Hand* and *hand* are each other's first translation and could share a row. A second line then puts *Ufer* (riverbank) under *die Bank*, and one line hides the other meanings. `design/mock/joined/` has the cases.
- **Launcher icon:** a lowercase d with an umlaut, ink `#1A1D21` on yellow `#FFCB2E`. The d is for dctnry, the umlaut is for German, and yellow is the familiar colour of German dictionaries. It replaces the `translate` symbol, which contains a CJK character. The yellow is used only on the launcher, so gender stays the only hue inside the app. The same one-colour drawable is the themed icon.
- **About screen:** name, version and licence are stacked, because the real source names are too long for columns.
- **Window-level colours** (`res/values/colors.xml`: splash and window background) are copied from the
  tokens by hand; they are the only two colour values not generated.

## Dictionary data

- **Sources:** kaikki.org extracts of English Wiktionary (German and English entries) and German
  Wiktionary, dump 2026-10-01; FreeDict deu-eng and eng-deu 1.9-fd1; hermitdave/FrequencyWords 2018
  (subtitle counts) for ranking. Pinned by checksum in `tools/build-dict/sources.lock.json`.
  Licences: CC BY-SA 4.0 / GFDL, GPL-3.0+ / AGPL-3.0+, CC BY-SA 4.0. Because FreeDict is GPL, the
  app is GPL-3.0-or-later.
- **Result:** 476,198 entries (345,981 German, 130,217 English), 1,539,326 search keys, 198.6 MB.
  The build is byte-reproducible (`uv run build-dict verify-determinism`).
- **Size is over the ~150 MB aim.** About 217k English multi-word FreeDict headwords were already
  dropped. Getting lower means losing content: dropping FreeDict-only German compounds with no corpus
  frequency (~160k entries, ~40 MB) or dropping inflected-form keys of zero-frequency words (~25 MB).
  Kept both: for a personal tool with storage to spare, finding a rare compound is worth more than 40 MB.
- **Weight bands:** lemma of a common word, then form of a common word, then everything else. This is
  what makes "ging" return gehen ahead of the obscure English noun "ging". See `docs/CONTRACTS.md` §2.
- **Typed umlauts win ties:** "schön" and "schon" fold to the same key. If the query contains ä, ö or ü,
  exact hits spelled as typed go first. ASCII input is left to frequency, since it may be typed
  without the umlaut at hand.
- **Known weak spots:** subtitle frequencies are lower-cased, so homographs share a count; FreeDict's
  reversed list adds some odd supplementary senses (shown after the Wiktionary ones); about 4,000
  German entries have only a trimmed English definition as translation; "wurde" lists Würde before werden.

## Performance log (added on request)

- Frame data comes from AndroidX JankStats 1.0.0 rather than a home-made frame callback: it is the
  standard wrapper over FrameMetrics and reports the same numbers as `dumpsys gfxinfo`.
- Events are JSON Lines in the app's external files directory, mirrored to logcat. External rather
  than internal storage because a release build is not debuggable, so `adb` cannot read internal files.
  Plain files rather than SQLite: appends are cheap, and `jq`/`grep` work without a schema.
- Always on, no switch: there are no settings, and the cost per event is a posted lambda on a
  background-priority thread. Thirty daily files are kept.
- Search events include the typed text, because a slow query is only reproducible with it.
- Screens are attributed by a simple "current screen" marker plus a 240 ms transition window, not by
  JankStats' per-view state API; good enough to separate transitions from settled screens.

## Testing

- Screenshot tests feed the screens the same content as the HTML mock-ups (fixtures, no dictionary file),
  at 412 dp wide and 2× like the renders. `tools/compare-screens.py` puts each pair side by side in
  `design/compare/`; the comparison is visual, not a pixel diff, because browser and Android text
  rasterisation differ by a pixel or two.
- The Glance widget is rendered to `RemoteViews` and inflated in a Robolectric activity for its screenshot.
- Golden-query and timing tests run the real Kotlin search code against the real `dict.db` on the JVM.

## Not done

- The widget has not been tested on a device.
- Search does not meet the 16 ms budget yet, see `PERF.md`. The remaining cost is drawing the rows.
- Some entry and search screenshot tests fail at random on macOS because the capture is blank. The cause is not known.
- No pronunciation, audio, settings, analytics, localisation or accessibility work, per the brief.
