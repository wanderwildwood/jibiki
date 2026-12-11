#!/usr/bin/env python3
"""Turn Open English WordNet (WN-LMF XML) into the small SQLite file jibiki ships.

    ./build-db.py english-wordnet-2025.xml.gz wordnet.db [kaikki.org-dictionary-English.jsonl.gz]

Only what the app shows is kept: words, irregular forms, pronunciation,
senses in their usual order, definitions, examples, and four relations
(antonym between senses; broader, similar and see-also between synsets).

The optional third file is the English Wiktionary as Wiktextract publishes it at
kaikki.org. From it come only the words WordNet does not have at all: one-word
nouns, verbs, adjectives and adverbs, their meanings and short made-up examples
(no quotations), and how they are said. Forms of other words ("misprisions",
"spelt") and other spellings are left out; the app finds those under their
endings. They go in a table of their own, one row per word and part of speech
with its meanings packed in one column: no relations to keep, and about half the
size the WordNet tables would take for them.
"""
import gzip
import json
import sqlite3
import sys
import unicodedata
import xml.etree.ElementTree as ET

POS = {"n": "n", "v": "v", "a": "a", "s": "a", "r": "r"}
SYNSET_RELS = {"hypernym": 1, "instance_hypernym": 1, "similar": 2, "also": 3}


_SPECIAL = {"ß": "ss", "æ": "ae", "œ": "oe", "ø": "o", "đ": "d", "ł": "l", "ı": "i"}


def fold(text):
    """Lower-case letters without accents: the key a search is matched on.

    Must stay the same as Forms.fold in the app: both sides of a lookup are folded alike.
    """
    # Every nonspacing mark (Unicode category Mn), as \p{Mn} in the app, not only U+0300-036F.
    plain = "".join(c for c in unicodedata.normalize("NFD", text.lower()) if unicodedata.category(c) != "Mn")
    return unicodedata.normalize("NFC", "".join(_SPECIAL.get(c, c) for c in plain))


WIKT_POS = {"noun": "n", "verb": "v", "adj": "a", "adv": "r"}
WIKT_EXAMPLE_MAX = 120   # characters; longer ones are quotations in all but name
WIKT_EXAMPLES = 2        # per meaning


def wiktionary(src, known):
    """(lemma, pos, ipa, [(definition, examples)]) for each Wiktionary word whose key is not in known."""
    words = {}   # (lemma, pos) -> [ipa, senses]; entries of one word split by etymology are joined
    with gzip.open(src, "rt", encoding="utf-8") if src.endswith(".gz") else open(src, encoding="utf-8") as f:
        for line in f:
            d = json.loads(line)
            pos = WIKT_POS.get(d.get("pos"))
            lemma = d.get("word", "")
            if not pos or not lemma or " " in lemma or d.get("lang_code") != "en" or fold(lemma) in known:
                continue
            senses = []
            for s in d.get("senses", []):
                tags = s.get("tags", [])
                if not s.get("glosses") or s.get("form_of") or s.get("alt_of") \
                        or "form-of" in tags or "alt-of" in tags:
                    continue
                gloss = " ".join(s["glosses"][-1].split())
                raw = s.get("raw_glosses", [])
                # "(law, chiefly historical)" comes as a raw gloss of its own before the meaning.
                if len(raw) == len(s["glosses"]) + 1 and raw[0].startswith("(") and raw[0].endswith(")"):
                    gloss = raw[0] + " " + gloss
                examples = [" ".join(e["text"].split()) for e in s.get("examples", [])
                            if e.get("type") == "example" and e.get("text")
                            and len(e["text"]) <= WIKT_EXAMPLE_MAX][:WIKT_EXAMPLES]
                senses.append((gloss, "\n".join(examples)))
            if not senses:
                continue
            ipas = [x for x in d.get("sounds", []) if x.get("ipa")]
            ipa = next((x["ipa"] for x in ipas if "General-American" in x.get("tags", [])), None) \
                or (ipas[0]["ipa"] if ipas else None)
            word = words.setdefault((lemma, pos), [ipa, []])
            word[0] = word[0] or ipa
            word[1].extend(senses)
    return [(lemma, pos, ipa, senses) for (lemma, pos), (ipa, senses) in words.items()]


def main(src, dst, wikt=None):
    entries = []      # (lemma, pos, ipa)
    forms = []        # (form, entry index)
    senses = []       # (sense id, entry index, synset id, rank)
    antonyms = []     # (sense id, target sense id)
    synsets = {}      # synset id -> (pos, definition, examples, members)
    synrels = []      # (src synset, type, dst synset)

    with gzip.open(src) if src.endswith(".gz") else open(src, "rb") as f:
        for _, el in ET.iterparse(f, events=("end",)):
            if el.tag == "LexicalEntry":
                lemma = el.find("Lemma")
                text = lemma.get("writtenForm")
                prons = lemma.findall("Pronunciation")
                ipa = next((p.text for p in prons if p.get("variety") in (None, "US")), None) \
                    or (prons[0].text if prons else None)
                idx = len(entries)
                entries.append((text, POS[lemma.get("partOfSpeech")], ipa, el.get("id")))
                for form in el.findall("Form"):
                    forms.append((form.get("writtenForm"), idx))
                for rank, sense in enumerate(el.findall("Sense")):
                    senses.append((sense.get("id"), idx, sense.get("synset"), rank))
                    for rel in sense.findall("SenseRelation"):
                        if rel.get("relType") == "antonym":
                            antonyms.append((sense.get("id"), rel.get("target")))
                el.clear()
            elif el.tag == "Synset":
                definition = el.findtext("Definition") or ""
                examples = "\n".join(e.text for e in el.findall("Example") if e.text)
                synsets[el.get("id")] = (POS[el.get("partOfSpeech")], definition, examples,
                                         el.get("members", "").split())
                for rel in el.findall("SynsetRelation"):
                    kind = SYNSET_RELS.get(rel.get("relType"))
                    if kind:
                        synrels.append((el.get("id"), kind, rel.get("target")))
                el.clear()

    synset_num = {sid: i + 1 for i, sid in enumerate(synsets)}
    entry_num = {e[3]: i + 1 for i, e in enumerate(entries)}
    sense_num = {s[0]: i + 1 for i, s in enumerate(senses)}

    db = sqlite3.connect(dst)
    db.executescript("""
        PRAGMA page_size = 4096;
        CREATE TABLE entry (id INTEGER PRIMARY KEY, lemma TEXT NOT NULL, key TEXT NOT NULL,
                            pos TEXT NOT NULL, ipa TEXT);
        CREATE TABLE form (key TEXT NOT NULL, entry INTEGER NOT NULL);
        CREATE TABLE synset (id INTEGER PRIMARY KEY, pos TEXT NOT NULL,
                             definition TEXT NOT NULL, examples TEXT NOT NULL);
        CREATE TABLE sense (id INTEGER PRIMARY KEY, entry INTEGER NOT NULL,
                            synset INTEGER NOT NULL, rank INTEGER NOT NULL, member INTEGER NOT NULL);
        CREATE TABLE antonym (sense INTEGER NOT NULL, target INTEGER NOT NULL);
        CREATE TABLE relation (synset INTEGER NOT NULL, kind INTEGER NOT NULL, target INTEGER NOT NULL);
        CREATE TABLE wikt (key TEXT NOT NULL, lemma TEXT NOT NULL, pos TEXT NOT NULL, ipa TEXT,
                           senses TEXT NOT NULL, PRIMARY KEY (key, lemma, pos)) WITHOUT ROWID;
    """)
    db.executemany("INSERT INTO entry VALUES (?,?,?,?,?)",
                   ((i + 1, e[0], fold(e[0]), e[1], e[2]) for i, e in enumerate(entries)))
    db.executemany("INSERT INTO form VALUES (?,?)", ((fold(f), i + 1) for f, i in forms))
    db.executemany("INSERT INTO synset VALUES (?,?,?,?)",
                   ((synset_num[k], v[0], v[1], v[2]) for k, v in synsets.items()))

    def member_rank(entry_idx, synset_id):
        members = synsets[synset_id][3]
        eid = entries[entry_idx][3]
        return members.index(eid) if eid in members else len(members)

    db.executemany("INSERT INTO sense VALUES (?,?,?,?,?)",
                   ((sense_num[s[0]], s[1] + 1, synset_num[s[2]], s[3], member_rank(s[1], s[2]))
                    for s in senses))
    db.executemany("INSERT INTO antonym VALUES (?,?)",
                   ((sense_num[a], sense_num[b]) for a, b in antonyms if b in sense_num))
    db.executemany("INSERT INTO relation VALUES (?,?,?)",
                   ((synset_num[a], k, synset_num[b]) for a, k, b in synrels if b in synset_num))
    added = []
    if wikt:
        known = {fold(e[0]) for e in entries} | {fold(f) for f, _ in forms}
        # Meanings apart by U+001E; in each, the definition, then its examples, apart by U+001F.
        # Dictionary.kt's wiktionarySenses reads them back.
        added = sorted((fold(lemma), lemma, pos, ipa,
                        "\x1e".join("\x1f".join([d] + (ex.split("\n") if ex else [])) for d, ex in word_senses))
                       for lemma, pos, ipa, word_senses in wiktionary(wikt, known))
        db.executemany("INSERT INTO wikt VALUES (?,?,?,?,?)", added)
    db.executescript("""
        CREATE INDEX entry_key ON entry(key);
        CREATE INDEX form_key ON form(key);
        CREATE INDEX sense_entry ON sense(entry);
        CREATE INDEX sense_synset ON sense(synset);
        CREATE INDEX antonym_sense ON antonym(sense);
        CREATE INDEX relation_synset ON relation(synset);
        PRAGMA user_version = 2026001;
    """)
    db.commit()
    db.execute("VACUUM")
    db.close()
    print(f"{len(entries)} entries, {len(senses)} senses, {len(synsets)} synsets, "
          f"{len(forms)} forms, {len(antonyms)} antonyms, {len(synrels)} relations, "
          f"{len(added)} words from Wiktionary")


if __name__ == "__main__":
    main(*sys.argv[1:4])
