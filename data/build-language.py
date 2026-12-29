#!/usr/bin/env python3
"""Turn one language's own Wiktionary into the language file Dictionary can open.

    ./build-language.py de raw-wiktextract-data.jsonl.gz german.db

The input is that Wiktionary as Wiktextract publishes it at kaikki.org ("-" reads it from
standard input, already unpacked). Kept: the words of the language itself, their part of speech
and gender, how they are said, their meanings, up to two short examples that are not quotations,
and the English translations. Forms of other words ("Häuser", "ging") get no entry of their own;
they go in a table that leads to the word they belong to.
"""
import gzip
import json
import sqlite3
import sys
import unicodedata

NAMES = {"de": ("Deutsch", "German"), "fr": ("Français", "French"), "es": ("Español", "Spanish"), "pl": ("Polski", "Polish")}
EDITION = 1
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
}
# Left over where a translation of several words was taken apart.
STRAY = {"the", "a", "an", "to", "of", "in", "on", "at", "by", "-", "—"}
_SPECIAL = {"ß": "ss", "æ": "ae", "œ": "oe", "ø": "o", "đ": "d", "ł": "l", "ı": "i"}


def fold(text):
    """The key a search is matched on; the same as Forms.fold in the app and fold in build-db.py."""
    plain = "".join(c for c in unicodedata.normalize("NFD", text.lower()) if unicodedata.category(c) != "Mn")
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
        examples = [tidy(e["text"]) for e in s.get("examples", []) if e.get("text") and not e.get("ref") and len(e["text"]) <= EXAMPLE_MAX][:EXAMPLES]
        out.append("\x1f".join([(f"({', '.join(labels)}) " if labels else "") + gloss] + examples))
    return out, bases


def read(code, lines):
    words, forms, dropped = {}, set(), {}
    for line in lines:
        e = json.loads(line)
        if e.get("lang_code") != code or not e.get("word"):
            continue
        lemma = e["word"]
        found, bases = meanings(code, e)
        for b in bases:
            forms.add((fold(lemma), fold(b)))
        if not found:
            dropped[e.get("pos")] = dropped.get(e.get("pos"), 0) + 1
            continue
        genders = [GENDER[t] for t in e.get("tags", []) if t in GENDER] if e.get("pos") == "noun" else []
        kind = tidy(e.get("pos_title") or e.get("pos") or "")
        # Spanish says it in the name already: "Sustantivo femenino".
        if genders and not any(w in kind.lower() for w in ("masculin", "femenin", "féminin", "neutr")):
            kind += ", " + "/".join(dict.fromkeys(genders))
        ipa = next((x["ipa"] for x in e.get("sounds", []) if x.get("ipa") and "…" not in x["ipa"]), None)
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
        for f in e.get("forms", []):
            form = (f.get("form") or "").strip()
            if form and " " not in form and len(form) < 60 and "romanization" not in f.get("tags", []):
                forms.add((fold(form), fold(lemma)))
    keys = {k for k, _ in words}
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
    db.execute("INSERT INTO about VALUES (?,?,?,?,?)", (code, *NAMES[code], EDITION, len(words)))
    db.executemany("INSERT INTO word VALUES (?,?,?,?,?,?,?)",
                   ((k, lemma, i, r[0], r[1], "\x1e".join(r[2]), "\x1f".join(r[3])) for (k, lemma), rows in sorted(words.items()) for i, r in enumerate(rows)))
    db.executemany("INSERT INTO form VALUES (?,?)", sorted(forms))
    db.execute(f"PRAGMA user_version = {EDITION}")
    db.commit()
    db.execute("VACUUM")
    db.close()
    print(code, len(words), "words,", sum(len(r[2]) for v in words.values() for r in v), "meanings,", len(forms), "forms,",
          sum(1 for v in words.values() if any(r[3] for r in v)), "with English,", "left out (forms of other words, or nothing to say):", sum(dropped.values()))


if __name__ == "__main__":
    main(*sys.argv[1:4])
