# 字引 jibiki — Dictionary

An English dictionary and thesaurus that lives in the menu over selected text. Select a word in
any app, choose **Define**, and read what it means; press one of the other words for it, and
that word goes back into what you were writing. Built for the
[Mudita Kompakt](https://mudita.com/products/kompakt/), and it will install on any Android 12
device.

*Jibiki* is 字引 — the character-puller, the plain old word for the book you pull a word out of.

Not a fork. Written from scratch in Kotlin and Jetpack Compose, using Mudita's own
[MMD](https://github.com/mudita/MMD) design system so it looks like the apps the phone already
ships with.

| | |
|---|---|
| ![The word of the day under the search field, over the words looked up lately](../screenshots/1-search.png) | ![What the word means, and its other words](../screenshots/2-word.png) |
| ![Define, from a word chosen in another app](../screenshots/3-define.png) | ![A word with its other forms on the same page](../screenshots/4-forms.png) |

## What it does

- **Define, in the menu over selected text** in any app that offers other apps' text actions.
  The word's page opens over the app it came from, and Back returns there.
- **What a word means**, sense by sense, as a noun, a verb or whatever else it is, with
  examples of it in use and how it is said.
- **A thesaurus on the same page.** Under each meaning: other words for it, the opposite, words
  close to it, and the broader word it is a kind of. Every one of them can be pressed.
- **Swaps a word in.** When the selection came from a field you are writing in, pressing a word
  offers to put it there in place of the one you selected, capitalized the same way.
- **Finds the word under its endings.** *Ran* opens *run*, *geese* opens *goose*, *stopped*
  opens *stop*, and *running* shows both *running* and *run*, with a line at the top to jump
  between them.
- **A search field of its own**, with the words that begin with what you have typed and the
  ones you looked up lately.
- **Translate, for a word it does not have.** A word that is not in the dictionary gets one
  row under the near words that hands it to Translate, when Translate is on the phone.
- **Other languages, if you add them.** German, French, Spanish, Polish, Italian, Dutch, Swedish and Japanese each come as a file:
  *Settings*, *Get a language file*, then *Open a language file*. One search then looks in
  English and in every language you have added, finds a word under its endings (*fui* opens
  *ir*, *Häuser* opens *Haus*), explains it in its own language, and gives the English for it
  where the Wiktionary has it. Swedish and Japanese are explained in English, and Japanese shows how each word is read.
- **A word of the day, if you want one.** Off until you turn it on in Settings; then a word and
  its meaning sit under the search field, a new one each day, from a list of about 500 chosen
  by hand. It is picked on the phone by the date: no internet, no notification.

## What it does not do

- **Nothing leaves the phone.** The English word list, about 557,000 words, is inside the
  app; another language is a file you open in it.
  The app asks for no permissions at all, not even the internet. A word goes to Translate only
  when you press that row.
- **No translation of sentences.** It explains words, one at a time.
- **No history synced anywhere, no account.** The recent list is kept on the phone and goes
  when the app does.

## Which apps show Define

Since Android 11, an app sees other apps' text actions only if it says in its manifest that it
wants to. Most apps built on Android's ordinary text views do; some do not, and there is
nothing this app can do about that from its side.

Among the apps made alongside it, Mailbox ([tayori](https://github.com/wanderwildwood/tayori)),
Feeds ([kirinuki](https://github.com/wanderwildwood/kirinuki)), Typewriter
([dajiki](https://github.com/wanderwildwood/dajiki)) and Memo
([oboegaki](https://github.com/wanderwildwood/oboegaki)) offer it. Swapping
a word in works where the app asks for the answer back: Mailbox's compose screen and Typewriter
both do. Memo, being Jetpack Compose, opens Define to read only, which is Compose's own
default.

## The word list

[Open English WordNet](https://github.com/globalwordnet/english-wordnet) 2025, the maintained
continuation of Princeton WordNet, under CC BY 4.0: about 136,000 words, with their other words,
opposites and broader words.

The words WordNet does not have (*misprision*, *petrichor*, *doomscroll*, about 421,000 of
them) come from the [English Wiktionary](https://en.wiktionary.org), under CC BY-SA 4.0, as
[Wiktextract](https://github.com/tatuylonen/wiktextract) extracts it and
[kaikki.org](https://kaikki.org/dictionary/English/) publishes it. Only one-word nouns, verbs,
adjectives and adverbs are taken, with their meanings, short examples and how they are said;
quotations and forms of other words are left out. A word from Wiktionary has no other words
listed under it, since Wiktionary does not keep them the way WordNet does. That part of the
word list stays under CC BY-SA 4.0.

`data/build-db.py` turns both into the SQLite file the app ships, keeping only what the app
shows:

    ./data/build-db.py english-wordnet-2025.xml.gz wordnet.db kaikki.org-dictionary-English.jsonl.gz
    gzip -9 -n -c wordnet.db > app/src/main/assets/wordnet.db.gz

The language files are made the same way by `data/build-language.py`, each from the Wiktionary
written in that language (Swedish and Japanese from the English Wiktionary), under CC BY-SA 4.0, as Wiktextract extracts it and kaikki.org
publishes it: the meanings, short examples without a source, how a word is said, its other
forms, and the English for it. They are on the
[languages page](https://github.com/wanderwildwood/jibiki/releases/tag/languages), and stay
under CC BY-SA 4.0.

The file is unpacked into the app's own storage the first time it opens, which takes a moment
once and never again until a new edition ships.

## Building

```
./gradlew assembleDebug
```

A release build needs a keystore at `signing/signing.keystore` with a matching
`signing/signing.properties`. There is no fallback key in this repository: without one, a
release build comes out unsigned rather than wrongly signed.

## Getting it, and keeping it

Download <https://github.com/wanderwildwood/jibiki/releases/latest/download/jibiki.apk> and
sideload it. That address always points at the newest release, and every release publishes a
`.sha256` beside the APK if you would rather check than trust.

For updates without doing this by hand, add this repository to
[Obtainium](https://github.com/ImranR98/Obtainium):

    https://github.com/wanderwildwood/jibiki

Questions, ideas, or just saying hello: the wander the dev Discord, <https://discord.gg/UMW8yJg7dQ>

## Privacy

Privacy: what the app stores and what it sends is set out in [PRIVACY.md](../PRIVACY.md).

## License

GPL-3.0-only. See [LICENSE](../LICENSE).

Copyright (C) 2026 wander wildwood

This program is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, version 3.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See
the GNU General Public License for more details.

You should have received a copy of the GNU General Public License along with this program. If
not, see <https://www.gnu.org/licenses/>.

The word list is Open English WordNet 2025, CC BY 4.0, from Princeton WordNet 3.0, and the
English Wiktionary, CC BY-SA 4.0, by its contributors. The language files are from the German,
French, Spanish, Polish, Italian and Dutch Wiktionaries, and for Swedish and Japanese the English one,
CC BY-SA 4.0, by their contributors. Icons are
from Material Symbols, Apache 2.0.
