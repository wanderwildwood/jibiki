package com.wanderwildwood.jibiki.words

import org.junit.Assert.assertEquals
import org.junit.Test

class WiktionaryTest {

    @Test
    fun `meanings and their examples come apart`() {
        val senses = wiktionarySenses(
            "Criminal neglect of duty.\u001fmisprision of heresy\u001fmisprision of treason\u001eA mistake.",
        )
        assertEquals(listOf("Criminal neglect of duty.", "A mistake."), senses.map { it.definition })
        assertEquals(listOf(listOf("misprision of heresy", "misprision of treason"), emptyList()), senses.map { it.examples })
    }

    @Test
    fun `a Wiktionary meaning has no other words`() {
        val sense = wiktionarySenses("The scent of the first rain.").single()
        assertEquals(emptyList<String>(), sense.synonyms + sense.antonyms + sense.related)
    }

    @Test
    fun `empty pieces are dropped`() {
        assertEquals(listOf("One."), wiktionarySenses("One.\u001f\u001e").map { it.definition })
        assertEquals(emptyList<Sense>(), wiktionarySenses(""))
    }

    @Test
    fun `a pronunciation with its own slashes gets no more`() {
        for (said in listOf("/\u02c8dum\u02ccsk\u0279o\u028al/", "/ji\u02d0t/", "/\u02c8h\u00e6\u014b\u0261\u0279i/")) {
            assertEquals(said, pronunciation(said))
        }
    }

    @Test
    fun `a bare pronunciation is put between slashes`() {
        assertEquals("/mun/", pronunciation("mun"))
        assertEquals("/(h)\u026a\u02c8st\u0254\u02d0\u0279\u026ak/", pronunciation("(h)\u026a\u02c8st\u0254\u02d0\u0279\u026ak "))
    }

    @Test
    fun `brackets, several in one field and a missing slash`() {
        assertEquals("[\u0279\u0251\u02d0li\u02d0z]", pronunciation("[\u0279\u0251\u02d0li\u02d0z]"))
        assertEquals("/a/, /b/", pronunciation("/a/, /b/"))
        assertEquals("/a/ [b]", pronunciation("/a/ [b]"))
        assertEquals("/a/", pronunciation("/a"))
        assertEquals(null, pronunciation(null))
        assertEquals(null, pronunciation("  "))
    }

    @Test
    fun `the spelling as selected leads`() {
        val lemmas = listOf("rizz", "Rizz", "RIZZ")
        assertEquals(listOf("Rizz", "rizz", "RIZZ"), lemmas.sortedBy { spellingRank(it, "Rizz", "rizz") })
        assertEquals(listOf("rizz", "Rizz", "RIZZ"), lemmas.sortedBy { spellingRank(it, "rizz", "rizz") })
    }
}
