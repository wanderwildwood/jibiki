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
    fun `the spelling as selected leads`() {
        val lemmas = listOf("rizz", "Rizz", "RIZZ")
        assertEquals(listOf("Rizz", "rizz", "RIZZ"), lemmas.sortedBy { spellingRank(it, "Rizz", "rizz") })
        assertEquals(listOf("rizz", "Rizz", "RIZZ"), lemmas.sortedBy { spellingRank(it, "rizz", "rizz") })
    }
}
