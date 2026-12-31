#!/usr/bin/env python3
"""Turn one language's own Wiktionary into the language file Dictionary can open.

    ./build-language.py de raw-wiktextract-data.jsonl.gz german.db

The input is that Wiktionary as Wiktextract publishes it at kaikki.org ("-" reads it from
standard input, already unpacked). Kept: the words of the language itself, their part of speech
and gender, how they are said, their meanings, up to two short examples that are not quotations,
and the English translations. Forms of other words ("Häuser", "ging") get no entry of their own;
they go in a table that leads to the word they belong to.

Swedish and Japanese have no Wiktionary of their own that is published this way, or none a learner
could read, so theirs is the English Wiktionary's part on the language: the words are explained in
English. A Japanese word is kept under its spelling, its kana and its romaji, so any of them finds it.
"""
import gzip
import json
import re
import sqlite3
import sys
import unicodedata

NAMES = {"de": ("Deutsch", "German"), "fr": ("Français", "French"), "es": ("Español", "Spanish"), "pl": ("Polski", "Polish"),
         "it": ("Italiano", "Italian"), "nl": ("Nederlands", "Dutch"), "sv": ("Svenska", "Swedish"), "ja": ("日本語", "Japanese")}
# Explained in English, from the English Wiktionary.
IN_ENGLISH = {"sv", "ja"}
EDITION = 1
# Read only by a Dictionary that keeps か and が apart when it searches.
EDITIONS = {"ja": 2}
EXAMPLES, EXAMPLE_MAX, TRANSLATIONS = 2, 120, 6
GENDER = {"masculine": "m", "feminine": "f", "neuter": "n"}
# The labels Wiktextract turned into English, back in the language itself. The rest are left out.
LABELS = {
    "de": {"colloquial": "umgangssprachlich", "obsolete": "veraltet", "outdated": "veraltend", "figuratively": "übertragen",
           "derogatory": "abwertend", "regional": "landschaftlich", "transitive": "transitiv", "intransitive": "intransitiv",
           "reflexive": "reflexiv", "historical": "historisch", "jocular": "scherzhaft", "vulgar": "vulgär", "archaic": "veraltet",
           "Austrian German": "österreichisch", "Swiss German": "schweizerisch", "ironic": "ironisch", "elevated": "gehoben", "uncountable": "ohne Plural", "plural": "Plural"},
    "fr": {"colloquial": "familier", "familiar": "familier", "obsolete": "désuet", "dated": "vieilli", "archaic": "archaïque",
           "figuratively": "sens figuré", "derogatory": "péjoratif", "pejorative": "péjoratif", "transitive": "transitif", "intransitive": "intransitif",
           "slang": "argot", "vulgar": "vulgaire", "rare": "rare", "literary": "littéraire", "historical": "histoire", "regional": "régionalisme", "plural": "au pluriel"},
    "es": {"colloquial": "coloquial", "obsolete": "desusado", "outdated": "anticuado", "archaic": "arcaico", "figuratively": "figurado",
           "derogatory": "despectivo", "transitive": "transitivo", "intransitive": "intransitivo", "vulgar": "malsonante", "rare": "poco usado", "slang": "jerga"},
    "pl": {"colloquial": "potoczne", "obsolete": "przestarzałe", "dated": "dawne", "archaic": "dawne", "metaphoric": "przenośnie", "figuratively": "przenośnie",
           "derogatory": "pogardliwe", "formal": "oficjalne", "literary": "książkowe", "regional": "regionalne", "slang": "slang", "vulgar": "wulgarne", "historical": "historyczne", "rare": "rzadkie"},
    "it": {"broadly": "per estensione", "figuratively": "senso figurato", "slang": "gergale", "rare": "raro", "pejorative": "spregiativo",
           "literary": "letterario", "archaic": "arcaico", "obsolete": "obsoleto", "vulgar": "volgare", "regional": "regionale", "neologism": "neologismo", "colloquial": "colloquiale"},
    "nl": {"transitive": "overgankelijk", "intransitive": "onovergankelijk", "reflexive": "wederkerend", "impersonal": "onpersoonlijk",
           "figuratively": "figuurlijk", "obsolete": "verouderd", "historical": "historisch", "informal": "informeel", "formal": "formeel",
           "pejorative": "pejoratief", "vulgar": "vulgair", "euphemistic": "eufemistisch", "humorous": "schertsend", "abbreviation": "afkorting"},
}
_PLAIN = ("colloquial", "informal", "slang", "formal", "literary", "obsolete", "archaic", "dated", "historical", "rare", "dialectal", "regional",
          "figuratively", "idiomatic", "derogatory", "vulgar", "humorous", "euphemistic", "transitive", "intransitive", "reflexive", "uncountable", "in-plural")
LABELS["sv"] = LABELS["ja"] = {t: t.replace("in-plural", "in the plural") for t in _PLAIN}
PARTS = {"adj": "adjective", "adv": "adverb", "intj": "interjection", "num": "numeral", "pron": "pronoun", "prep": "preposition", "conj": "conjunction",
         "det": "determiner", "name": "name", "prep_phrase": "phrase", "character": "kanji", "abbrev": "abbreviation"}
# What the English Wiktionary keeps an entry for but a reader has no use of: the bare romaji or kana, pointing at the word.
POINTERS = {"romanization", "soft-redirect", "syllable"}
# Whose tables of forms are other words, not forms of this one: "jag" is given with "du", "han" and the rest.
NO_TABLE = {"pron", "det", "article", "particle", "conj", "suffix", "prefix", "affix", "character", "symbol"}
# Notes on a table of forms, not forms.
NO_FORM = {"romanization", "table-tags", "inflection-template", "class"}
# Left over where a translation of several words was taken apart.
STRAY = {"the", "a", "an", "to", "of", "in", "on", "at", "by", "-", "—"}
_SPECIAL = {"ß": "ss", "æ": "ae", "œ": "oe", "ø": "o", "đ": "d", "ł": "l", "ı": "i"}


def fold(text):
    """The key a search is matched on; the same as Forms.fold in the app and fold in build-db.py."""
    plain = "".join(c for c in unicodedata.normalize("NFD", text.lower()) if unicodedata.category(c) != "Mn" or c in "\u3099\u309a")
    return unicodedata.normalize("NFC", "".join(_SPECIAL.get(c, c) for c in plain))


def tidy(text):
    return " ".join(text.replace("\x1e", " ").replace("\x1f", " ").split())


def meanings(code, entry):
    """(meanings as stored, words this entry is a form of)"""
    out, bases = [], []
    for s in entry.get("senses", []):
        tags = s.get("tags", [])
        if s.get("form_of") or "form-of" in tags:
            bases += [b["word"] for b in s.get("form_of", []) if b.get("word")]
            continue
        if not s.get("glosses") or not (gloss := tidy(s["glosses"][-1])):
            continue
        labels = [LABELS[code][t] for t in tags if t in LABELS[code]] + [tidy(t).strip("()") for t in s.get("raw_tags", []) if len(t) <= 40]
        labels = list(dict.fromkeys(l for l in labels if l))[:3]
        examples = [tidy(e["text"]) + (" — " + tidy(e["english"]) if code in IN_ENGLISH and e.get("english") else "")
                    for e in s.get("examples", []) if e.get("text") and not e.get("ref") and len(e["text"]) <= EXAMPLE_MAX][:EXAMPLES]
        out.append("\x1f".join([(f"({', '.join(labels)}) " if labels else "") + gloss] + examples))
    return out, bases


KANA = {"きゃ": "kya", "きゅ": "kyu", "きょ": "kyo", "しゃ": "sha", "しゅ": "shu", "しょ": "sho", "ちゃ": "cha", "ちゅ": "chu", "ちょ": "cho",
        "にゃ": "nya", "にゅ": "nyu", "にょ": "nyo", "ひゃ": "hya", "ひゅ": "hyu", "ひょ": "hyo", "みゃ": "mya", "みゅ": "myu", "みょ": "myo",
        "りゃ": "rya", "りゅ": "ryu", "りょ": "ryo", "ぎゃ": "gya", "ぎゅ": "gyu", "ぎょ": "gyo", "じゃ": "ja", "じゅ": "ju", "じょ": "jo",
        "びゃ": "bya", "びゅ": "byu", "びょ": "byo", "ぴゃ": "pya", "ぴゅ": "pyu", "ぴょ": "pyo"}
KANA.update(zip("あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをんがぎぐげござじずぜぞだぢづでどばびぶべぼぱぴぷぺぽ",
                "a i u e o ka ki ku ke ko sa shi su se so ta chi tsu te to na ni nu ne no ha hi fu he ho ma mi mu me mo ya yu yo ra ri ru re ro wa o n "
                "ga gi gu ge go za ji zu ze zo da ji zu de do ba bi bu be bo pa pi pu pe po".split()))


def hiragana(text):
    return "".join(chr(ord(c) - 0x60) if "ァ" <= c <= "ヶ" else c for c in text)


def typed(kana):
    """Kana as it is typed on a plain keyboard: ありがとう is arigatou. None for what is not all kana."""
    text, out, i, double = hiragana(kana), "", 0, False
    while i < len(text):
        c = text[i]
        if c == "っ": double, i = True, i + 1; continue
        if c == "ー": out, i = out + out[-1:], i + 1; continue
        roman = KANA.get(text[i:i + 2]) or KANA.get(c)
        if not roman: return None
        out += (roman[0] if double and roman[0] not in "aeiou" else "") + roman
        i, double = i + (2 if text[i:i + 2] in KANA else 1), False
    return out or None


def readings(entry):
    """(kana, romaji) of a Japanese entry, each a list in the order given."""
    if entry.get("pos") == "character":
        return [], []
    kana = [entry["word"]]
    for f in entry.get("forms", []):
        # The small kana printed over the spelling, put in its place: 学校 with がっ and こう.
        if "canonical" in f.get("tags", []) and f.get("ruby"):
            text, at = f["form"], 0
            for base, small in f["ruby"]:
                i = text.find(base, at)
                if i >= 0:
                    text, at = text[:i] + small + text[i + len(base):], i + len(small)
            kana.append(text)
    if not any(typed(k.replace(" ", "")) for k in kana):
        kana += [x["other"] for x in entry.get("sounds", []) if x.get("other")]
    kana = [k for k in dict.fromkeys(tidy(k) for k in kana) if typed(k.replace(" ", ""))]
    romaji = [f["form"] for f in entry.get("forms", []) if "romanization" in f.get("tags", []) and f.get("form")]
    return kana, list(dict.fromkeys(tidy(r) for r in romaji))


def in_kana(form, lemma, kana):
    """An ending in kana throughout: 食べました of 食べる, たべる is たべました. None when the form does not begin as the word does."""
    same = 0
    while same < min(len(lemma), len(kana)) and lemma[-1 - same] == kana[-1 - same]:
        same += 1
    stem = lemma[:len(lemma) - same]
    return kana[:len(kana) - same] + form[len(stem):] if stem and form.startswith(stem) else None


def read(code, lines):
    words, forms, dropped, keys_of = {}, set(), {}, {}
    for line in lines:
        e = json.loads(line)
        if e.get("lang_code") != code or not e.get("word"):
            continue
        if e.get("pos") in POINTERS:
            continue
        lemma = e["word"]
        if code == "ja" and e.get("pos") == "name" and all(re.search(r"given name|surname", g) for x in e.get("senses", []) for g in x.get("glosses", [])[-1:]):
            continue  # thousands of people's names, a page of them under every short reading
        found, bases = meanings(code, e)
        for b in bases:
            forms.add((fold(lemma), fold(b)))
        if not found:
            dropped[e.get("pos")] = dropped.get(e.get("pos"), 0) + 1
            continue
        genders = [GENDER[t] for t in e.get("tags", []) if t in GENDER] if e.get("pos") == "noun" else []
        kind = tidy(e.get("pos_title") or PARTS.get(e.get("pos"), e.get("pos")) or "")
        if code == "sv" and e.get("pos") == "noun":
            # What a learner needs is which word goes before it.
            tags = [t for s in e.get("senses", []) for t in s.get("tags", [])] + e.get("tags", [])
            genders = [w for t, w in (("common-gender", "en"), ("neuter", "ett")) if t in tags]
        if code == "ja":
            genders = []
            kana, romaji = readings(e)
            kind = ", ".join([kind] + [k for k in kana[:2] if k != lemma] + romaji[:1])
            keys_of.setdefault(lemma, set()).update(fold(k.replace(" ", "")) for k in kana + [hiragana(k) for k in kana] + [typed(k.replace(" ", "")) for k in kana])
            keys_of[lemma].update(fold(r) for r in romaji)
        # Spanish says it in the name already: "Sustantivo femenino".
        if genders and not any(w in kind.lower() for w in ("masculin", "femenin", "féminin", "neutr")):
            kind += ", " + "/".join(dict.fromkeys(genders))
        ipa = None if code == "ja" else next((x["ipa"] for x in e.get("sounds", []) if x.get("ipa") and "…" not in x["ipa"]), None)
        # French Wiktionary writes \\ʃa\\, at times with a remark before them; the app puts its own.
        if ipa and "\\" in ipa:
            ipa = next((x.strip() for x in ipa.split("\\")[1:] if x.strip()), None)
        english = list(dict.fromkeys(w for t in e.get("translations", []) if t.get("lang_code") == "en" and t.get("word")
                                     and (w := tidy(t["word"]).replace(" '", "'")).lower() not in STRAY))[:TRANSLATIONS]
        row = words.setdefault((fold(lemma), lemma), [])
        same = next((r for r in row if r[0] == kind), None)
        if same:
            same[1] = same[1] or ipa
            same[2] += found
            same[3] = list(dict.fromkeys(same[3] + english))[:TRANSLATIONS]
        else:
            row.append([kind, ipa, found, english])
        for f in e.get("forms", []) if e.get("pos") not in NO_TABLE or code not in IN_ENGLISH else ():
            form = (f.get("form") or "").strip()
            if code == "ja" and (roman := (f.get("roman") or "").strip()) and " " not in roman:
                forms.add((fold(roman), fold(lemma)))
            if code == "ja":
                forms.update((fold(k), fold(lemma)) for k in (in_kana(form, lemma, x) for x in kana) if k and fold(k) != fold(lemma))
            if form.strip("-—") and " " not in form and len(form) < 60 and not NO_FORM & set(f.get("tags", [])):
                forms.add((fold(form), fold(lemma)))
    keys = {k for k, _ in words}
    # The same page again under each reading, so a list of beginnings has it too.
    for (key, lemma), rows in list(words.items()):
        for other in keys_of.get(lemma, ()):
            if other and other != key:
                words[(other, lemma)] = rows
    # A reading has the page itself; leading there as well would show it twice.
    for lemma, own in keys_of.items():
        forms -= {(k, fold(lemma)) for k in own}
    return words, {(f, b) for f, b in forms if f != b and f and b in keys}, dropped


def main(code, src, dst):
    if src == "-":
        lines = sys.stdin.buffer
    else:
        lines = gzip.open(src) if src.endswith(".gz") else open(src, "rb")
    words, forms, dropped = read(code, lines)
    db = sqlite3.connect(dst)
    db.executescript("""
        PRAGMA page_size = 4096;
        CREATE TABLE about (code TEXT NOT NULL, name TEXT NOT NULL, english TEXT NOT NULL, edition INTEGER NOT NULL, words INTEGER NOT NULL);
        CREATE TABLE word (key TEXT NOT NULL, lemma TEXT NOT NULL, part INTEGER NOT NULL, kind TEXT NOT NULL, ipa TEXT,
                           senses TEXT NOT NULL, english TEXT NOT NULL, PRIMARY KEY (key, lemma, part)) WITHOUT ROWID;
        CREATE TABLE form (key TEXT NOT NULL, base TEXT NOT NULL, PRIMARY KEY (key, base)) WITHOUT ROWID;
        PRAGMA application_id = 0x4A494249;
    """)
    db.execute("INSERT INTO about VALUES (?,?,?,?,?)", (code, *NAMES[code], EDITIONS.get(code, EDITION), len({l for _, l in words})))
    db.executemany("INSERT INTO word VALUES (?,?,?,?,?,?,?)",
                   ((k, lemma, i, r[0], r[1], "\x1e".join(r[2]), "\x1f".join(r[3])) for (k, lemma), rows in sorted(words.items()) for i, r in enumerate(rows)))
    db.executemany("INSERT INTO form VALUES (?,?)", sorted(forms))
    db.execute(f"PRAGMA user_version = {EDITIONS.get(code, EDITION)}")
    db.commit()
    db.execute("VACUUM")
    db.close()
    print(code, len({l for _, l in words}), "words,", len(words), "rows,", sum(len(r[2]) for v in words.values() for r in v), "meanings,", len(forms), "forms,",
          sum(1 for v in words.values() if any(r[3] for r in v)), "with English,", "left out (forms of other words, or nothing to say):", sum(dropped.values()))


if __name__ == "__main__":
    main(*sys.argv[1:4])
