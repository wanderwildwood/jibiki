package com.wanderwildwood.jibiki.words

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

/** One meaning of a word, with the words that share it. */
data class Sense(
    val definition: String,
    val examples: List<String>,
    /** Other words for this same meaning, in WordNet's own order. */
    val synonyms: List<String>,
    /** Words for the opposite meaning. */
    val antonyms: List<String>,
    /** For an adjective, words close to this meaning; for a noun or verb, what it is a kind of. */
    val related: List<String>,
)

/** A word as one part of speech: "bank" the noun and "bank" the verb are two of these. */
data class Entry(
    val lemma: String,
    /** n, v, a or r; empty for a word of another language, which has its [kind]. */
    val pos: String,
    val ipa: String?,
    val senses: List<Sense>,
    /** The part of speech in the word's own language, with its gender: "Substantiv, m". */
    val kind: String? = null,
    /** The word in English, for a word of another language. */
    val english: List<String> = emptyList(),
)

/** What a lookup found: the word it settled on, and every part of speech it is. */
data class Found(
    val word: String,
    val entries: List<Entry>,
    /** The language it is from, in that language's own name; null for English. */
    val language: String? = null,
)

/**
 * One meaning per entry of a word the English Wiktionary has and WordNet does not, as
 * `data/build-db.py` stores them: meanings apart by U+001E, and within one the definition and
 * then its examples apart by U+001F. Such a meaning has no other words and no relations.
 */
internal fun wiktionarySenses(stored: String): List<Sense> =
    stored.split('\u001e').filter { it.isNotBlank() }.map { meaning ->
        val parts = meaning.split('\u001f')
        Sense(parts.first(), parts.drop(1).filter { it.isNotBlank() }, emptyList(), emptyList(), emptyList())
    }

/**
 * A stored pronunciation as the page shows it. WordNet's come bare and are put between
 * slashes. Wiktionary's already carry their own marks, /.../ or [...], sometimes several
 * in one field, and are shown as they are; a few lack the closing slash.
 */
internal fun pronunciation(stored: String?): String? {
    val said = stored?.trim().orEmpty()
    return when {
        said.isEmpty() -> null
        said.first() == '/' -> if (said.count { it == '/' } == 1) "$said/" else said
        said.first() == '[' || said.first() == '\u2afd' -> said
        else -> "/$said/"
    }
}

/**
 * Which of several entries spelled alike leads: the spelling as selected, then all lower case,
 * then any other casing, then the rest.
 */
internal fun spellingRank(lemma: String, exact: String, lowered: String): Int = when {
    lemma == exact -> 0
    lemma == lowered -> 1
    lemma.equals(lowered, ignoreCase = true) -> 2
    else -> 3
}

/**
 * The word list: Open English WordNet, with the words it lacks from the English Wiktionary
 * (table `wikt`, one row per word and part of speech), built into SQLite by
 * `data/build-db.py` and shipped compressed in the APK. It is unpacked once into the app's own storage, because SQLite cannot
 * open a file inside an APK, and again only when a new edition ships.
 */
class Dictionary private constructor(private val db: SQLiteDatabase) {

    /**
     * Everything the word list has for [selection]: the word itself, the irregular forms the
     * list knows ("geese" → goose), and the bases [Forms.bases] gives. Several words can come
     * back: "better" is itself an adjective and a verb, and also a form of "good" and "well".
     * The word as selected comes first.
     */
    fun lookUp(selection: String): List<Found> {
        val found = LinkedHashMap<String, MutableList<Hit>>()
        fun add(key: String, ids: List<Hit>) {
            if (ids.isEmpty()) return
            val list = found.getOrPut(key) { mutableListOf() }
            ids.forEach { if (it !in list) list += it }
        }
        // Accents are folded to find a word, but the entry spelled as typed leads ("Señor"
        // before "Senor") and gives the page its heading.
        val tidySelection = Forms.tidy(selection)
        val lowered = tidySelection.lowercase()
        for (spelling in Forms.spellings(Forms.clean(selection))) {
            add(spelling, entryIds(spelling, exact = tidySelection, lowered = lowered))
            // The entry that owns the form first: "ran" is "run" the verb before "run" the noun.
            for ((base, owner) in irregular(spelling)) add(base, listOf(Hit.WordNet(owner)) + entryIds(base, exact = tidySelection, lowered = lowered))
            for (base in Forms.bases(spelling)) add(base.word, entryIds(base.word, base.pos, exact = tidySelection, lowered = lowered))
            // "etc." is a word; only when the selection as given is not does "end." become "end".
            if (found.isNotEmpty()) break
        }
        return found.map { (_, hits) ->
            val entries = hits.map { hit ->
                when (hit) {
                    is Hit.WordNet -> entry(hit.id)
                    is Hit.Wiktionary -> hit.entry
                }
            }
            Found(entries.first().lemma, entries)
        }
    }

    /** Words beginning with [prefix], for the list under the search field. */
    fun startingWith(prefix: String, limit: Int = 40): List<String> {
        val key = Forms.clean(prefix)
        if (key.isEmpty()) return emptyList()
        // Each table gives its first few in order, so a short prefix never sorts thousands.
        return db.rawQuery(
            """SELECT lemma FROM (
                   SELECT * FROM (SELECT key, lemma FROM entry WHERE key >= ?1 AND key < ?2 ORDER BY key, lemma LIMIT ?3)
                   UNION
                   SELECT * FROM (SELECT key, lemma FROM wikt WHERE key >= ?1 AND key < ?2 ORDER BY key, lemma LIMIT ?3)
               ) ORDER BY key, lemma LIMIT ?3""",
            arrayOf(key, key + "\uFFFF", limit.toString()),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) }.distinct() }
    }

    /** An entry a lookup found: WordNet's by its id, read when the page is made; Wiktionary's read whole. */
    private sealed interface Hit {
        data class WordNet(val id: Long) : Hit
        data class Wiktionary(val entry: Entry) : Hit
    }

    private fun entryIds(key: String, pos: String? = null, exact: String = "", lowered: String = ""): List<Hit> {
        val wordNet = (
            if (pos == null) db.rawQuery("SELECT id, lemma FROM entry WHERE key = ? ORDER BY id", arrayOf(key))
            else db.rawQuery("SELECT id, lemma FROM entry WHERE key = ? AND pos = ? ORDER BY id", arrayOf(key, pos))
        ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to c.getString(1)) } }
            .sortedWith(compareBy({ spellingRank(it.second, exact, lowered) }, { it.first }))
            .map { Hit.WordNet(it.first) }
        // build-db.py takes from Wiktionary only words WordNet has no entry or form for, so a
        // key is in one table or the other, never both.
        if (wordNet.isNotEmpty()) return wordNet
        return (
            if (pos == null) db.rawQuery("SELECT lemma, pos, ipa, senses FROM wikt WHERE key = ?", arrayOf(key))
            else db.rawQuery("SELECT lemma, pos, ipa, senses FROM wikt WHERE key = ? AND pos = ?", arrayOf(key, pos))
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Entry(c.getString(0), c.getString(1), if (c.isNull(2)) null else c.getString(2), wiktionarySenses(c.getString(3))))
                }
            }
        }
            .withIndex()
            .sortedWith(compareBy({ spellingRank(it.value.lemma, exact, lowered) }, { posOrder.indexOf(it.value.pos) }, { it.index }))
            .map { Hit.Wiktionary(it.value) }
    }

    /** The words [key] is an irregular form of, each with the entry that lists it. */
    private fun irregular(key: String): List<Pair<String, Long>> =
        db.rawQuery(
            "SELECT e.key, e.id FROM form f JOIN entry e ON e.id = f.entry WHERE f.key = ? ORDER BY e.id",
            arrayOf(key),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getLong(1)) } }

    private fun entry(id: Long): Entry {
        val (lemma, pos, ipa) = db.rawQuery("SELECT lemma, pos, ipa FROM entry WHERE id = ?", arrayOf(id.toString())).use { c ->
            c.moveToFirst()
            Triple(c.getString(0), c.getString(1), if (c.isNull(2)) null else c.getString(2))
        }
        val senses = db.rawQuery(
            """SELECT s.id, s.synset, y.definition, y.examples FROM sense s
               JOIN synset y ON y.id = s.synset WHERE s.entry = ? ORDER BY s.rank""",
            arrayOf(id.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val sense = c.getLong(0)
                    val synset = c.getLong(1)
                    add(
                        Sense(
                            definition = c.getString(2),
                            examples = c.getString(3).split('\n').filter { it.isNotBlank() },
                            synonyms = words(
                                "SELECT e.lemma FROM sense s JOIN entry e ON e.id = s.entry WHERE s.synset = ? AND s.entry != ? ORDER BY s.member",
                                synset, id,
                            ),
                            antonyms = words(
                                "SELECT e.lemma FROM antonym a JOIN sense s ON s.id = a.target JOIN entry e ON e.id = s.entry WHERE a.sense = ?",
                                sense,
                            ),
                            related = words(
                                // The first-listed word of each related meaning stands for it.
                                """SELECT e.lemma FROM relation r JOIN sense s ON s.synset = r.target AND s.member = 0
                                   JOIN entry e ON e.id = s.entry WHERE r.synset = ? AND r.kind IN (1, 2) ORDER BY r.rowid""",
                                synset,
                            ),
                        ),
                    )
                }
            }
        }
        return Entry(lemma, pos, ipa, senses)
    }

    private fun words(sql: String, vararg args: Long): List<String> =
        db.rawQuery(sql, args.map { it.toString() }.toTypedArray()).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }.distinct()

    companion object {
        /** Wiktionary's parts of speech in the order a page shows them, as WordNet lists them. */
        private val posOrder = listOf("n", "v", "a", "r")

        /** Bumped with each edition `data/build-db.py` is run on; it is the database's user_version. */
        private const val EDITION = 2026001
        /**
         * ⚠ The source tree holds `assets/wordnet.db.gz`, to keep it smaller in git, but the
         * Android asset packer un-gzips any `.gz` asset and stores it under the name without
         * the extension, deflated like everything else in the APK. So it is read by this name,
         * and with no GZIPInputStream.
         */
        private const val ASSET = "wordnet.db"

        @Volatile private var opened: Dictionary? = null

        /**
         * The dictionary, unpacking it first if this is the first run or a new edition. Slow
         * the first time (tens of megabytes), so never call it on the main thread.
         */
        fun open(context: Context): Dictionary {
            opened?.let { return it }
            synchronized(this) {
                opened?.let { return it }
                val file = File(context.noBackupFilesDir, "wordnet.db")
                if (edition(file) != EDITION) unpack(context, file)
                val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
                return Dictionary(db).also { opened = it }
            }
        }

        /**
         * After a read from [broken] failed: it is closed and forgotten, and, if it was the
         * word list in use, its file is removed, so the next [open] unpacks a fresh copy
         * instead of handing back a damaged one. A page still holding an older handle only
         * closes it: the file in place by then may be a new, whole one.
         */
        fun discard(context: Context, broken: Dictionary) {
            synchronized(this) {
                val current = opened === broken
                if (current) opened = null
                runCatching { broken.db.close() }
                if (current) File(context.noBackupFilesDir, "wordnet.db").delete()
            }
        }

        /** Whether [open] will have to unpack first, so the screen can say why it is slow. */
        fun needsUnpacking(context: Context): Boolean =
            opened == null && edition(File(context.noBackupFilesDir, "wordnet.db")) != EDITION

        private fun edition(file: File): Int {
            if (!file.isFile) return -1
            return runCatching {
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { it.version }
            }.getOrDefault(-1)
        }

        /**
         * Into a temporary file and then renamed, so a run killed halfway leaves no
         * half-written database that would pass for a whole one.
         */
        private fun unpack(context: Context, file: File) {
            val partial = File(file.parentFile, "wordnet.db.partial")
            try {
                context.assets.open(ASSET).use { input ->
                    java.io.FileOutputStream(partial).use { out ->
                        input.copyTo(out, 1 shl 16)
                        // On the disk before the rename, or a power cut could leave a file
                        // whose header passes the edition check with pages missing behind it.
                        out.fd.sync()
                    }
                }
                check(partial.renameTo(file)) { "could not put the word list in place" }
            } finally {
                partial.delete()
            }
        }
    }
}
