package com.wanderwildwood.jibiki.words

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** A language put on the phone beside English: [name] in the language itself, [english] in English. */
data class Language(val code: String, val name: String, val english: String, val words: Int)

/** What became of a file someone opened as a language. */
sealed interface Added {
    data class Done(val language: Language) : Added
    /** Not a language file of this app, or one made for a later version of it. */
    data object NotOne : Added
    /** It could not be read or kept: a full phone, or a file gone meanwhile. */
    data object Failed : Added
}

/**
 * The languages on the phone, each one a file made by `data/build-language.py` and opened by
 * hand: the app itself never fetches anything. A copy is kept in the app's own storage, so the
 * downloaded file can be deleted.
 */
object Languages {
    /** The files this version reads, by their user_version. In 2 the kana of Japanese are kept apart (か, が); the layout is the same. */
    private val EDITIONS = 1..2
    /** Their application_id, the letters "JIBI". */
    private const val MARK = 0x4A494249
    /** What a language file holds and nothing else; one with a view or a trigger is not ours. */
    private val TABLES = setOf("about", "word", "form")
    /** No language comes near this unpacked; past it the file is something else. */
    private const val MAX_BYTES = 600L shl 20

    private val opened = LinkedHashMap<String, Pair<Language, SQLiteDatabase>>()

    private fun folder(context: Context) = File(context.noBackupFilesDir, "languages")

    /** The languages on the phone, by name. Reads files, so never on the main thread. */
    fun list(context: Context): List<Language> = all(context).map { it.first }

    @Synchronized
    private fun all(context: Context): List<Pair<Language, SQLiteDatabase>> {
        for (file in folder(context).listFiles { f -> f.name.endsWith(".db") }.orEmpty()) {
            val code = file.name.removeSuffix(".db")
            if (code !in opened) read(file)?.let { opened[code] = it }
        }
        return opened.values.sortedBy { it.first.name }
    }

    /** Copies [uri] in as a language, in place of an older copy of the same one. Slow. */
    fun add(context: Context, uri: Uri): Added {
        val dir = folder(context).apply { mkdirs() }
        val partial = File(dir, "new.partial")
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return Added.Failed
            input.buffered().use { if (!unpack(it, partial)) return Added.NotOne }
            val (language, db) = read(partial) ?: return Added.NotOne
            db.close()
            synchronized(this) {
                opened.remove(language.code)?.second?.close()
                if (!partial.renameTo(File(dir, "${language.code}.db"))) return Added.Failed
            }
            return Added.Done(language)
        } catch (_: java.io.IOException) {
            return Added.Failed
        } catch (_: SecurityException) {
            return Added.Failed
        } finally {
            partial.delete()
        }
    }

    @Synchronized
    fun remove(context: Context, language: Language) {
        opened.remove(language.code)?.second?.close()
        File(folder(context), "${language.code}.db").delete()
    }

    /** Gzipped, as it is downloaded, or already unpacked by a browser. False when it is neither. */
    private fun unpack(input: InputStream, into: File): Boolean {
        input.mark(16)
        val head = ByteArray(16)
        var read = 0
        while (read < head.size) { val n = input.read(head, read, head.size - read); if (n < 0) break; read += n }
        input.reset()
        val source = when (kind(head)) {
            Kind.Gzip -> GZIPInputStream(input, 1 shl 16)
            Kind.Database -> input
            Kind.Other -> return false
        }
        into.outputStream().use { out ->
            val buffer = ByteArray(1 shl 16)
            var total = 0L
            while (true) {
                val n = source.read(buffer)
                if (n < 0) break
                total += n
                if (total > MAX_BYTES) return false
                out.write(buffer, 0, n)
            }
            out.fd.sync()
        }
        return true
    }

    internal enum class Kind { Gzip, Database, Other }

    internal fun kind(head: ByteArray): Kind = when {
        head.size >= 2 && head[0] == 0x1f.toByte() && head[1] == 0x8b.toByte() -> Kind.Gzip
        head.size >= 16 && String(head, 0, 15, Charsets.US_ASCII) == "SQLite format 3" -> Kind.Database
        else -> Kind.Other
    }

    private fun read(file: File): Pair<Language, SQLiteDatabase>? = runCatching {
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        val language = runCatching {
            val mark = db.rawQuery("PRAGMA application_id", null).use { it.moveToFirst(); it.getInt(0) }
            val holds = db.rawQuery("SELECT type, name FROM sqlite_master", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) }
            }
            if (mark != MARK || db.version !in EDITIONS || holds.any { it.first != "table" } || holds.map { it.second }.toSet() != TABLES) null
            else db.rawQuery("SELECT code, name, english, words FROM about", null).use { c ->
                if (!c.moveToFirst()) null
                else Language(c.getString(0), c.getString(1), c.getString(2), c.getInt(3)).takeIf { codeOk(it.code) }
            }
        }.getOrNull()
        if (language == null) { db.close(); null } else language to db
    }.getOrNull()

    /** The code names the file kept, so nothing but a plain language code will do. */
    internal fun codeOk(code: String) = code.length in 2..3 && code.all { it in 'a'..'z' }

    /** What every language on the phone has for [selection], each word marked with its language. */
    fun lookUp(context: Context, selection: String): List<Found> =
        all(context).flatMap { (language, db) -> runCatching { lookUp(language, db, selection) }.getOrDefault(emptyList()) }

    private fun lookUp(language: Language, db: SQLiteDatabase, selection: String): List<Found> {
        val exact = Forms.tidy(selection)
        for (spelling in spellings(Forms.clean(selection))) {
            val keys = LinkedHashSet<String>()
            keys += spelling
            db.rawQuery("SELECT base FROM form WHERE key = ? ORDER BY base LIMIT 6", arrayOf(spelling))
                .use { c -> while (c.moveToNext()) keys += c.getString(0) }
            val found = keys.flatMap { words(language, db, it) }
            if (found.isNotEmpty()) return inOrder(found, exact)
        }
        return emptyList()
    }

    private fun words(language: Language, db: SQLiteDatabase, key: String): List<Found> {
        val byLemma = LinkedHashMap<String, MutableList<Entry>>()
        db.rawQuery("SELECT lemma, kind, ipa, senses, english FROM word WHERE key = ? ORDER BY lemma, part", arrayOf(key)).use { c ->
            while (c.moveToNext()) {
                byLemma.getOrPut(c.getString(0)) { mutableListOf() } += Entry(
                    lemma = c.getString(0),
                    pos = "",
                    ipa = if (c.isNull(2)) null else c.getString(2),
                    senses = wiktionarySenses(c.getString(3)),
                    kind = c.getString(1),
                    english = c.getString(4).split('\u001f').filter { it.isNotBlank() },
                )
            }
        }
        return byLemma.map { (lemma, entries) -> Found(lemma, entries, language.name) }
    }

    /**
     * The word as typed first; then single words before phrases, common words before names when
     * no capital was typed, a word whose accents are the typed ones before its double without
     * them ("schönes" is "schön" before "schon"), and the word with more to say first: "idę" is
     * "iść" before "Ida".
     */
    internal fun inOrder(found: List<Found>, exact: String): List<Found> {
        val typedLower = exact.firstOrNull()?.isLowerCase() == true
        fun begins(word: String) = exact.startsWith(word, ignoreCase = true)
        val begun = found.filter { begins(it.word) }.map { Forms.clean(it.word) to it.word.lowercase() }
        fun otherAccents(word: String) = !begins(word) && begun.any { (key, _) -> key == Forms.clean(word) }
        return found.sortedWith(
            compareBy(
                { spellingRank(it.word, exact, exact.lowercase()) },
                { ' ' in it.word },
                { typedLower && it.word.first().isUpperCase() },
                { otherAccents(it.word) },
                { -it.entries.sumOf { e -> e.senses.size } },
            ),
        )
    }

    /**
     * The ways a cleaned selection may be keyed. A short word run into the next with an
     * apostrophe is tried without it: "l'eau" is "eau", "dell'acqua" is "acqua".
     */
    internal fun spellings(key: String): List<String> {
        val out = LinkedHashSet(Forms.spellings(key))
        val cut = key.indexOf('\'')
        if (cut in 1..4 && cut < key.length - 1) out += key.substring(cut + 1)
        return out.toList()
    }

    /** Words beginning with [prefix], in every language on the phone, with their keys to sort on. */
    fun startingWith(context: Context, prefix: String, limit: Int = 40): List<Pair<String, String>> {
        val key = Forms.clean(prefix)
        if (key.isEmpty()) return emptyList()
        return all(context).flatMap { (_, db) ->
            runCatching {
                db.rawQuery(
                    "SELECT DISTINCT key, lemma FROM word WHERE key >= ? AND key < ? ORDER BY key, lemma LIMIT ?",
                    arrayOf(key, key + "\uFFFF", limit.toString()),
                ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) } }
            }.getOrDefault(emptyList())
        }
    }

    /** English's list and the others' made one, in the order of the alphabet, each word once. */
    fun merged(english: List<String>, others: List<Pair<String, String>>, limit: Int = 40): List<String> =
        if (others.isEmpty()) english
        else (english.map { Forms.fold(it.lowercase()) to it } + others)
            .sortedWith(compareBy({ it.first }, { it.second })).map { it.second }.distinct().take(limit)
}
