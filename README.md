<img src="screenshots/icon-512.png" width="96" alt="">

# Dictionary

An English dictionary and thesaurus in the menu over selected text. For the [Mudita Kompakt](https://mudita.com/products/kompakt/) and other E Ink devices with Android 12 or later.

| | | | |
|---|---|---|---|
| ![Search](screenshots/1-search.png) | ![A word](screenshots/2-word.png) | ![Define from another app](screenshots/3-define.png) | ![Other forms](screenshots/4-forms.png) |

## Features

- **Define:** select a word in an app and read what it means.
- **Thesaurus:** press other words, opposites and broader words.
- **Swap a word:** put another word in place of the one you selected, where you are writing.
- **Word forms:** *ran* finds *run*, and *geese* finds *goose*.
- **Search:** look words up and see recent ones.
- **Languages:** add German, French, Spanish, Polish, Italian, Dutch, Swedish or Japanese as a file.
- **Word of the day:** a new word each day, if you turn it on.

Everything it does, in detail: [the guide](docs/GUIDE.md).

## Good to know

- It explains words one at a time. It does not translate sentences.
- Some apps do not show Define in their text menu.

## Install

Download [jibiki.apk](https://github.com/wanderwildwood/jibiki/releases/latest/download/jibiki.apk) and open it on the phone. For updates, use [InkWell](https://github.com/kongeskog/inkwell) or [Obtainium](https://github.com/ImranR98/Obtainium).

## Privacy

The app has no internet permission, and no permissions at all. No account, no ads and no tracking. The English words are inside the app. The full list is in the [privacy policy](PRIVACY.md).

## Building

```
./gradlew assembleRelease
```

Without a signing key of your own in `signing/`, the APK comes out unsigned.

## Credits and license

Words from [Open English WordNet](https://github.com/globalwordnet/english-wordnet) (CC BY 4.0), from Princeton WordNet, and the [English Wiktionary](https://en.wiktionary.org) (CC BY-SA 4.0) by its contributors, extracted by [Wiktextract](https://github.com/tatuylonen/wiktextract) and published by [kaikki.org](https://kaikki.org/dictionary/English/). Language files come from the German, French, Spanish and Polish Wiktionaries (CC BY-SA 4.0) by their contributors. Interface with Mudita's [MMD](https://github.com/mudita/MMD), icons from Material Symbols (Apache 2.0).

[GPL-3.0-only](LICENSE). Questions and ideas: [Discord](https://discord.gg/UMW8yJg7dQ).
