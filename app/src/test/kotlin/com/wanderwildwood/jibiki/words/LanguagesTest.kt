package com.wanderwildwood.jibiki.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagesTest {
    @Test
    fun aFileIsKnownByItsFirstBytes() {
        assertEquals(Languages.Kind.Gzip, Languages.kind(byteArrayOf(0x1f, 0x8b.toByte(), 8, 0)))
        assertEquals(Languages.Kind.Database, Languages.kind("SQLite format 3\u0000".toByteArray()))
        assertEquals(Languages.Kind.Other, Languages.kind("<!DOCTYPE html><html>".toByteArray()))
        assertEquals(Languages.Kind.Other, Languages.kind(ByteArray(0)))
    }

    @Test
    fun aCodeNeverNamesAnotherFile() {
        assertTrue(Languages.codeOk("de"))
        for (bad in listOf("", "d", "../x", "de/x", "DE", "a.b")) assertFalse(bad, Languages.codeOk(bad))
    }

    @Test
    fun aRunTogetherArticleIsTriedWithout() {
        assertEquals("eau", Languages.spellings(Forms.clean("l’eau")).last())
        assertEquals(listOf("garten"), Languages.spellings("garten"))
        assertFalse("hui" in Languages.spellings("aujourd'hui"))
    }

    @Test
    fun theWordMeantComesBeforeNamesAndPhrases() {
        fun word(name: String, meanings: Int) =
            Found(name, listOf(Entry(name, "", null, List(meanings) { Sense("x", emptyList(), emptyList(), emptyList(), emptyList()) })), "Polski")
        val found = listOf(word("Ida", 1), word("iść na dno", 3), word("ida", 1), word("iść", 9))
        assertEquals(listOf("iść", "ida", "Ida", "iść na dno"), Languages.inOrder(found, "idę").map { it.word })
        assertEquals("Ida", Languages.inOrder(found, "Ida").first().word)
        assertEquals(listOf("schön", "schon"), Languages.inOrder(listOf(word("schon", 9), word("schön", 2)), "schönes").map { it.word })
    }

    @Test
    fun listsOfSeveralLanguagesAreOneAlphabet() {
        val merged = Languages.merged(
            listOf("gar", "garble", "garden"),
            listOf("gar" to "gar", "garbe" to "Garbe", "garben" to "gärben"),
        )
        assertEquals(listOf("gar", "Garbe", "gärben", "garble", "garden"), merged)
        assertEquals(listOf("a", "b"), Languages.merged(listOf("a", "b"), emptyList()))
    }
}
