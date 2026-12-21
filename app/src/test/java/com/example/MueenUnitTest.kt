package com.example

import com.example.data.model.TasbeehPhrase
import com.example.domain.MasteryCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MueenUnitTest {

    @Test
    fun `mastery percent calculates weighted memorization and review accurately`() {
        assertEquals(
            100,
            MasteryCalculator.calculateMasteryPercent(
                memDone = 2, memTarget = 2,
                revDone = 4, revTarget = 4,
                unresolvedForgettingCount = 0
            )
        )
        assertEquals(
            55,
            MasteryCalculator.calculateMasteryPercent(
                memDone = 2, memTarget = 2,
                revDone = 0, revTarget = 4,
                unresolvedForgettingCount = 0
            )
        )
        assertEquals(
            45,
            MasteryCalculator.calculateMasteryPercent(
                memDone = 0, memTarget = 2,
                revDone = 4, revTarget = 4,
                unresolvedForgettingCount = 0
            )
        )
    }

    @Test
    fun `mastery percent caps forgetting penalty at twenty points`() {
        assertEquals(
            92,
            MasteryCalculator.calculateMasteryPercent(
                memDone = 1, memTarget = 1,
                revDone = 1, revTarget = 1,
                unresolvedForgettingCount = 2
            )
        )
        assertEquals(
            80,
            MasteryCalculator.calculateMasteryPercent(
                memDone = 1, memTarget = 1,
                revDone = 1, revTarget = 1,
                unresolvedForgettingCount = 10
            )
        )
    }

    @Test
    fun `mastery percent handles zero targets gracefully`() {
        assertEquals(
            0,
            MasteryCalculator.calculateMasteryPercent(
                memDone = 0, memTarget = 0,
                revDone = 0, revTarget = 0,
                unresolvedForgettingCount = 3
            )
        )
        assertEquals(
            100,
            MasteryCalculator.calculateMasteryPercent(
                memDone = 3, memTarget = 2,
                revDone = 0, revTarget = 0,
                unresolvedForgettingCount = 0
            )
        )
    }

    @Test
    fun `streak updates correctly across consecutive and skipped days`() {
        assertEquals(1, MasteryCalculator.calculateUpdatedStreak(0, 0L, 100L))
        assertEquals(5, MasteryCalculator.calculateUpdatedStreak(5, 100L, 100L))
        assertEquals(6, MasteryCalculator.calculateUpdatedStreak(5, 100L, 101L))
        assertEquals(1, MasteryCalculator.calculateUpdatedStreak(5, 100L, 103L))
    }

    @Test
    fun `all default tasbeeh phrases include non empty source references`() {
        assertTrue(TasbeehPhrase.defaultPhrases.isNotEmpty())
        TasbeehPhrase.defaultPhrases.forEach { phrase ->
            assertTrue(
                "Missing source_reference on tasbeeh phrase ${phrase.id}",
                phrase.sourceReference.isNotBlank()
            )
        }
    }

    @Test
    fun `source files contain no exposed API key patterns`() {
        val secretRegexes = listOf(
            Regex("""AIza[0-9A-Za-z\-_]{35}"""),
            Regex("""\bsk-[A-Za-z0-9]{20,}\b"""),
            Regex("""-----BEGIN (RSA |EC )?PRIVATE KEY-----""")
        )
        val mainDir = File("src/main")
        assertTrue("Expected src/main directory to exist", mainDir.exists())
        mainDir.walkTopDown()
            .filter { it.isFile && it.extension in setOf("kt", "java", "xml", "json") }
            .forEach { file ->
                val text = file.readText()
                secretRegexes.forEach { regex ->
                    assertTrue(
                        "Exposed secret pattern matched in ${file.path}",
                        !regex.containsMatchIn(text)
                    )
                }
            }
    }
}
