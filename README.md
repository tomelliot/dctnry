<img src="app/src/test/screenshots/launcher-icon.png" width="96" alt="dctnry icon: a lowercase d with an umlaut on yellow">

# dctnry

A German and English dictionary for Android. It works offline. No ads.

<p>
  <picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/entry-noun-dark.png"><img src="app/src/test/screenshots/entry-noun-light.png" width="24%" alt="The entry for das Haus, with its plural, genitive and English translations"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/reference-noun-dark.png"><img src="app/src/test/screenshots/reference-noun-light.png" width="24%" alt="Declension table and example sentences for das Haus"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/reference-verb-dark.png"><img src="app/src/test/screenshots/reference-verb-light.png" width="24%" alt="Conjugation table for aufstehen"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/grammar-topic-dark.png"><img src="app/src/test/screenshots/grammar-topic-light.png" width="24%" alt="Grammar tables for German articles"></picture>
</p>

## How it is different

Many dictionary apps have ads, accounts and extra features. dctnry is mostly a fast, nice looking, offline search box.

### Answers at a glance

<picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/search-typing-dark.png"><img src="app/src/test/screenshots/search-typing-light.png" width="300" align="right" alt="Search results for the letters ha, with German words on the left and English words on the right"></picture>

German is always on the left, English on the right. Colour shows a noun's gender: blue for *der*, red for *die*, green for *das*. Plurals are ochre.

The search box is at the bottom of the screen, near your fingers as you type. The closest matches appear at the bottom of the list, next to the search box.

Exact matches come first, then common words before rare ones. How common a word is comes from counts in film and TV subtitles.

Translations are in the search results. For most words you don't need to open the entry. In an entry, the main translations are at the top in large type. Other meanings are below.

### Speed

The app opens in about a fifth of a second on a Pixel 9a, with the keyboard ready. Results change with each letter you type. Search covers both languages at once. You don't pick a direction first.

### Offline

All 476,000 entries are on your phone. You never wait for a server, and it works on a plane.

The app has no internet permission. It can't load ads or send your searches anywhere. No account. No settings.

### German grammar

Type a word as you see it on the page: *ging* finds *gehen*. *schon* also finds *schön*. You can leave out the article.

Nouns show their plural and genitive. Verbs show their main forms. Tap once for the full declension or conjugation table. Some entries have example sentences. The grammar section covers pronouns, articles, adjectives, prepositions, verbs, word order, nouns and reflexive verbs.

<br clear="right">

## Also included

- Favourites, and your last 30 words
- A home screen widget with a search bar and your last three words
- Light and dark themes that follow your phone

<img src="app/src/test/screenshots/widget-large-light.png" width="400" alt="The home screen widget with three recent words and a search bar">

## What you need

- A phone with Android 17 or later
- About 400 MB of free space

No audio. No pronunciation guide.

dctnry is not in an app store. To build and install it yourself, follow [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md).

## Sources and licences

The dictionary data comes from [Wiktionary](https://www.wiktionary.org/) through [kaikki.org](https://kaikki.org/) (CC BY-SA 4.0 and GFDL) and from [FreeDict](https://freedict.org/) (GPL). Word frequencies come from [FrequencyWords](https://github.com/hermitdave/FrequencyWords) (CC BY-SA 4.0), which counts words in OpenSubtitles. The font is Atkinson Hyperlegible Next (OFL) and the icons are Material Symbols (Apache 2.0).

The app code is GPL-3.0-or-later: see [LICENSE](LICENSE).
