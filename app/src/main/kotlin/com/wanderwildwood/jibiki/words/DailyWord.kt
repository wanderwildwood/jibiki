package com.wanderwildwood.jibiki.words

import android.content.Context
import java.time.LocalDate

/** The word of the day as the search screen shows it: the word, and its first meaning. */
data class Daily(val word: String, val meaning: String)

/**
 * The word of the day, picked by the date from a list chosen by hand (`assets/daily-words.txt`,
 * one word a line, already shuffled). The list is worked through in order, so no word comes
 * back until every other has had its day. Nothing is fetched and nothing is remembered.
 */
object DailyWord {
    private const val ASSET = "daily-words.txt"

    /** The words of a list file: one a line, blank lines skipped. */
    fun parse(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    /** The word for [date], or null when there are none to pick from. */
    fun pick(words: List<String>, date: LocalDate): String? =
        if (words.isEmpty()) null else words[Math.floorMod(date.toEpochDay(), words.size.toLong()).toInt()]

    /** The word for [date] with its first meaning. Reads files, so never on the main thread. */
    fun on(context: Context, dictionary: Dictionary, date: LocalDate): Daily? {
        val words = parse(context.assets.open(ASSET).bufferedReader().use { it.readText() })
        val word = pick(words, date) ?: return null
        val meaning = dictionary.lookUp(word).firstOrNull()?.entries?.firstOrNull()?.senses?.firstOrNull() ?: return null
        return Daily(word, meaning.definition)
    }
}
