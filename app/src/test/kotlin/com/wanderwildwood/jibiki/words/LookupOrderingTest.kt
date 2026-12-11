package com.wanderwildwood.jibiki.words

import org.junit.Assert.assertEquals
import org.junit.Test

class LookupOrderingTest {

    /**
     * Reproduces the sorting logic from Dictionary.entryIds: order (id, lemma) pairs
     * so the exact spelling the user typed leads, then the lowercased version,
     * then any case-insensitive match, then the rest by id.
     */
    private fun orderEntries(
        entries: List<Pair<Long, String>>,
        exact: String = "",
        lowered: String = "",
    ): List<Long> =
        entries.sortedWith(
            compareBy(
                {
                    when {
                        it.second == exact -> 0
                        it.second == lowered -> 1
                        it.second.equals(lowered, ignoreCase = true) -> 2
                        else -> 3
                    }
                },
                { it.first },
            ),
        ).map { it.first }

    @Test
    fun `lowercase input picks lowercase first`() {
        val entries = listOf(
            1L to "ice",
            2L to "ICE",
            3L to "IcE",
        )
        assertEquals(listOf(1L, 2L, 3L), orderEntries(entries, exact = "ice", lowered = "ice"))
    }

    @Test
    fun `uppercase input picks uppercase first`() {
        val entries = listOf(
            1L to "ice",
            2L to "ICE",
            3L to "IcE",
        )
        assertEquals(listOf(2L, 1L, 3L), orderEntries(entries, exact = "ICE", lowered = "ice"))
    }

    @Test
    fun `mixed case input picks exact match first, then lowercase`() {
        val entries = listOf(
            1L to "ice",
            2L to "ICE",
            3L to "Ice",
        )
        assertEquals(listOf(3L, 1L, 2L), orderEntries(entries, exact = "Ice", lowered = "ice"))
    }

    @Test
    fun `no exact match falls back to case-insensitive then id`() {
        val entries = listOf(
            1L to "ICE",
            2L to "iceberg",
            3L to "Ic",
        )
        // "Ic" is not "ice" in any casing, so it waits with "iceberg", in id order.
        assertEquals(listOf(1L, 2L, 3L), orderEntries(entries, exact = "Ice", lowered = "ice"))
    }

    @Test
    fun `accented input picks the accented spelling first`() {
        val entries = listOf(
            1L to "senor",
            2L to "Se\u00f1or",
        )
        assertEquals(listOf(2L, 1L), orderEntries(entries, exact = "Se\u00f1or", lowered = "senor"))
    }

    @Test
    fun `empty exact and lowered leaves entries by id`() {
        val entries = listOf(
            3L to "zebra",
            1L to "apple",
            2L to "banana",
        )
        assertEquals(listOf(1L, 2L, 3L), orderEntries(entries))
    }

    @Test
    fun `only the lowercased variant exists in the dictionary`() {
        val entries = listOf(
            1L to "ice",
        )
        assertEquals(listOf(1L), orderEntries(entries, exact = "ICE", lowered = "ice"))
    }
}
