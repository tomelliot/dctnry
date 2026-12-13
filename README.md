<img src="app/src/test/screenshots/launcher-icon.png" width="96" alt="dctnry icon: a lowercase d with an umlaut on yellow">

# dctnry

A German and English dictionary for Android. It works offline and shows no ads.

<p>
  <picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/entry-noun-dark.png"><img src="app/src/test/screenshots/entry-noun-light.png" width="24%" alt="The entry for das Haus, with its plural, genitive and English translations"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/reference-noun-dark.png"><img src="app/src/test/screenshots/reference-noun-light.png" width="24%" alt="Declension table and example sentences for das Haus"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/reference-verb-dark.png"><img src="app/src/test/screenshots/reference-verb-light.png" width="24%" alt="Conjugation table for aufstehen"></picture>
  <picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/grammar-topic-dark.png"><img src="app/src/test/screenshots/grammar-topic-light.png" width="24%" alt="Grammar tables for German articles"></picture>
</p>

## How it is different

Many dictionary apps are built around ads, accounts and extra features. dctnry is for the moment when you meet a word in a book or a conversation and want to know what it means.

### Answers at a glance

<picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/search-typing-dark.png"><img src="app/src/test/screenshots/search-typing-light.png" width="300" align="right" alt="Search results for the letters ha, with German words on the left and English words on the right"></picture>

German is always on the left and English is always on the right. Colour shows the gender of a noun: blue for *der*, red for *die*, green for *das*. Plurals are ochre. The app uses no other colours.

The search box is at the bottom of the screen, near your fingers as you type. The closest matches appear at the bottom of the list, next to the search box.

Each search result shows the translation, so for most words you do not need to open the entry. If you open it, the main translations are at the top in large type, with the other meanings below.

### Speed

On a Pixel 9a, the app opens in about a fifth of a second with the keyboard ready. The results change with each letter you type. One search covers both languages, so you do not have to choose a direction first.

### Offline, with no ads

All 476,000 entries are on your phone. A search does not wait for a server or a signal, so it is as fast on a plane as it is at home.

The app does not have permission to use the internet. It cannot load ads or send your searches anywhere. You do not need an account, and there are no settings to change.

### German grammar

Type a word as you see it on the page: *ging* finds *gehen*. If you cannot type an umlaut, *schon* also finds *schön*. You can leave out the article.

Nouns show their plural and genitive. Verbs show their main forms. Tap once to see the full declension or conjugation table, and example sentences if the dictionary has them. The grammar section covers pronouns, articles, adjectives, prepositions, verbs, word order, nouns and reflexive verbs.

<br clear="right">

## Also included

- Favourites, and your last 30 words
- A home screen widget with a search bar and your last three words
- Light and dark themes that follow your phone

<img src="app/src/test/screenshots/widget-large-light.png" width="400" alt="The home screen widget with three recent words and a search bar">

## What you need

- A phone with Android 17 or later
- About 400 MB of free space

dctnry is not in an app store. To build and install it yourself, follow [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md). The app has no audio and no pronunciation guide.

## Sources and licences

The dictionary data comes from [Wiktionary](https://www.wiktionary.org/) through [kaikki.org](https://kaikki.org/) (CC BY-SA 4.0 and GFDL) and from [FreeDict](https://freedict.org/) (GPL). Word frequencies come from [FrequencyWords](https://github.com/hermitdave/FrequencyWords) (CC BY-SA 4.0). The font is Atkinson Hyperlegible Next (OFL) and the icons are Material Symbols (Apache 2.0).

The app code is GPL-3.0-or-later: see [LICENSE](LICENSE).
