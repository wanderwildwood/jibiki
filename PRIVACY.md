# Dictionary — Privacy Policy

Last updated 29 December 2026.

## The short version

Dictionary collects nothing and sends nothing anywhere. It has no internet permission, and no permission of any kind, so no data can leave your phone even in principle. The English word list is inside the app, and any other language is a file you download yourself and open in it. There is no account, no sign-up, no analytics, no advertising and no crash reporting. The developer never receives anything about you or your use of the app, and has no way to.

<!-- shared-about privacy section -->
## Who we are

Dictionary is made by wander wildwood, an independent developer: one person, not a company. wander wildwood is the data controller for anything the app itself handles, and that is very little. Dictionary keeps what you put in it on your phone and sends nothing to the developer, so the developer holds no data about you.

## How to contact us

Write to email@wanderthe.dev about your data, this policy or anything else. The same address is in the app, under About.

## Your rights

If you are in the EU, the EEA or the UK, the GDPR gives you the right to:

- see the personal data held about you (access)
- have it corrected (rectification) or deleted (erasure)
- limit how it is used (restriction)
- object to its use (objection)
- get a copy to take elsewhere (portability)
- withdraw your consent at any time, where something rests on it
- complain to a data protection supervisory authority, for example the one where you live

Similar laws elsewhere, such as the CCPA in California, give you the right to know, delete and correct, and to opt out of the sale or sharing of your data. Nothing from Dictionary is sold or shared.

Since Dictionary keeps what it stores only on your phone, you can exercise most of these rights yourself: remove the remembered words with Clear this list in the search screen, clear the app's data in Android's settings, or uninstall the app, which deletes all of it. For anything you cannot do yourself, write to the address above.
<!-- /shared-about privacy section -->

<!-- shared-about legal section -->
## How long data is kept

What the app keeps on this phone stays until you delete it, clear the app's data in Android's settings or uninstall the app. Anything saved, shared or synced outside the app stays there until it is removed there.
<!-- /shared-about legal section -->

## What the app stores, and where

In its own private storage on the phone: a copy of the word list, unpacked from the app on first use, and the last 30 words you looked up, so the search field can offer them again (the "Clear this list" line in the search screen removes them), whether dark mode is on, whether the word of the day is on, and a copy of each language file you open in Settings (Remove, beside the language, deletes it). Nothing else. The app is left out of Android's backups (`allowBackup="false"`), the word lists sit in a folder Android does not back up, and uninstalling the app removes all of it. There is no cloud copy and no copy held by the developer.

The word list is Open English WordNet 2025 (CC BY 4.0) and the English Wiktionary (CC BY-SA 4.0), bundled in the app. The language files are made from the Wiktionary in each language, or for Swedish and Japanese from the English one (CC BY-SA 4.0). Looking a word up reads these files on the phone and talks to nothing.

When you press "Open a language file", you choose the file yourself, and the app reads that one file and no other.

## Define, and the text you select

Define appears in the menu over text selected in another app. When you choose it, Android hands this app the selected text, and only that text, for the lookup. If the selection came from a field you can edit and you press a word to swap it in, the app hands that word back to the app you came from, which puts it in the field. The app does not read the rest of the screen or the field, and does not keep the selection beyond the last-30 list above.

## Permissions, and what each is for

None. The manifest has no `uses-permission` line. It carries five `queries` entries, which let the app see whether these are installed and grant no access to anything on the phone:

- Home, the author's launcher, whose dark mode switch the app follows when Home is on the phone, as it follows the phone's own dark setting. The app asks Home only whether dark mode is on, and the answer is read and kept on the phone.
- A browser, so About can say when there is none to open its links.
- Apps that offer a text action, so the search field's selection menu can list them behind its ⋮.
- Translate, so a word not found can offer to open it in Translate.
- Files, so a language file can be chosen in it when it is on the phone.

## Who else receives anything

No one. The app contacts no host.

Text goes to another app on the phone only when you send it there: pressing Translate under a word not found opens that word in the Translate app, and choosing another app's action from the search field's selection menu hands it the selected text. That app then handles the text under its own terms and privacy policy. The email address in About opens your mail app, only when you press it.

In About, "feed the llamas" opens a donation page (square.link) and wanderthe.dev opens the author's website; in Settings, "Get a language file" opens this app's page on GitHub, all in your browser and only when you press them. The app does not fetch these pages and learns nothing about whether you went.

No data is sold, rented, or shared. There is no profiling, no personalization, and no automated decision-making about you.

## Legal basis (EU / EEA and UK)

No personal data is collected, transmitted or processed by the developer, so no legal basis under Article 6 GDPR is engaged on the developer's part. Processing that happens wholly on your own device, for your own purposes, is outside the scope of the Regulation (Article 2(2)(c)).

## Children

The app is suitable for all ages and does not collect anything from anyone, of any age.

## Changes

If a later version changes what the app stores or starts contacting anything, this policy is updated in the same release and the change is described in the release notes. The source is public, so any claim here can be checked against the code: <https://github.com/wanderwildwood/jibiki>. It is released under GPL-3.0-only.
