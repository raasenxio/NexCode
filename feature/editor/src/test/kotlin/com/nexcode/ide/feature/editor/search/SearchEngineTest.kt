package com.nexcode.ide.feature.editor.search

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEngineTest {
    @Test
    fun literalSearchHonorsCaseAndWholeWords() = runTest {
        val text = "Cat catalog cat cat_id"
        assertEquals(4, SearchEngine.find(text, "cat", SearchOptions()).matches.size)
        assertEquals(listOf(0, 12), SearchEngine.find(text, "cat", SearchOptions(wholeWord = true)).matches.map { it.start })
        assertEquals(listOf(12), SearchEngine.find(text, "cat", SearchOptions(matchCase = true, wholeWord = true)).matches.map { it.start })
        assertTrue(SearchEngine.find(text, "dog", SearchOptions()).matches.isEmpty())
        assertEquals(1, SearchEngine.find("literal a.*", "a.*", SearchOptions()).matches.size)
    }

    @Test
    fun regexSupportsNamedAndNumberedReplacementAndReportsInvalidInputs() = runTest {
        val result = SearchEngine.find(
            "cat-1 dog-2", "(?<word>[a-z]+)-(\\d)", SearchOptions(regex = true), replacement = "$2:\${word}",
        )
        assertEquals("1:cat 2:dog", SearchEngine.apply("cat-1 dog-2", result.matches))
        assertNotNull(SearchEngine.find("cat", "(", SearchOptions(regex = true)).error)
        assertNotNull(SearchEngine.find("cat", "(cat)", SearchOptions(regex = true), replacement = "$9").error)
    }

    @Test
    fun zeroLengthMatchesProgressAndKeepTheirInsertionPositions() = runTest {
        val input = "first\nsecond"
        val result = SearchEngine.find(input, "(?m)^", SearchOptions(regex = true), replacement = "> ")
        assertEquals(listOf(0, 6), result.matches.map { it.start })
        assertTrue(result.matches.all { it.start == it.end })
        assertEquals("> first\n> second", SearchEngine.apply(input, result.matches))
    }

    @Test
    fun limitsAreReportedAndPathologicalPatternsCannotHangTheScan() = runTest {
        assertTrue(SearchEngine.find("cat cat", "cat", SearchOptions(), limit = 1).limited)
        assertNotNull(SearchEngine.find("a".repeat(SearchEngine.MAX_TEXT_LENGTH + 1), "a", SearchOptions()).error)
        val result = SearchEngine.find("a".repeat(160_000) + "!", "(a+)+$", SearchOptions(regex = true))
        assertTrue(result.matches.isEmpty())
    }
}

