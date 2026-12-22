package com.wanderwildwood.jibiki.words

import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyWordTest {
    private val day = LocalDate.of(2026, 12, 21)
    private val shipped = DailyWord.parse(File("src/main/assets/daily-words.txt").readText())

    @Test fun `the same day always gives the same word`() =
        assertEquals(DailyWord.pick(shipped, day), DailyWord.pick(shipped, LocalDate.of(2026, 12, 21)))

    @Test fun `the next day gives another`() =
        assertNotEquals(DailyWord.pick(shipped, day), DailyWord.pick(shipped, day.plusDays(1)))

    @Test fun `no word comes back until every other has had its day`() {
        val round = (0L until shipped.size).map { DailyWord.pick(shipped, day.plusDays(it)) }
        assertEquals(shipped.toSet(), round.toSet())
        assertEquals(DailyWord.pick(shipped, day), DailyWord.pick(shipped, day.plusDays(shipped.size.toLong())))
    }

    @Test fun `a phone whose clock is before 1970 still gets a word`() =
        assertEquals("c", DailyWord.pick(listOf("a", "b", "c"), LocalDate.of(1969, 12, 31)))

    @Test fun `an empty list gives none`() = assertNull(DailyWord.pick(emptyList(), day))

    @Test fun `the shipped list is over a year of plain words, none twice`() {
        assertTrue(shipped.size > 366)
        assertEquals(shipped.size, shipped.toSet().size)
        assertTrue(shipped.all { word -> word.all { it in 'a'..'z' } })
    }
}
