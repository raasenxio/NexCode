package com.nexcode.ide.feature.editor.search

import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import com.google.re2j.Matcher
import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException

data class SearchOptions(
    val matchCase: Boolean = false,
    val wholeWord: Boolean = false,
    val regex: Boolean = false,
)

data class SearchMatch(val start: Int, val end: Int, val replacement: String? = null)

internal data class SearchResult(
    val matches: List<SearchMatch> = emptyList(),
    val error: String? = null,
    val limited: Boolean = false,
)

internal object SearchEngine {
    const val MAX_TEXT_LENGTH = 2 * 1024 * 1024
    const val LOCAL_MATCH_LIMIT = 5_000
    const val MAX_QUERY_LENGTH = 512
    const val MAX_REPLACEMENT_LENGTH = 4_096

    fun compile(query: String, options: SearchOptions): Pattern {
        require(query.length <= MAX_QUERY_LENGTH) { "Search text is limited to $MAX_QUERY_LENGTH characters." }
        val flags = if (options.matchCase) 0 else Pattern.CASE_INSENSITIVE
        return Pattern.compile(if (options.regex) query else Pattern.quote(query), flags).also {
            require(it.programSize() <= 2_048) { "This expression is too complex. Try a simpler expression." }
        }
    }

    suspend fun find(
        text: String,
        query: String,
        options: SearchOptions,
        limit: Int = LOCAL_MATCH_LIMIT,
        replacement: String? = null,
        compiledPattern: Pattern? = null,
    ): SearchResult {
        if (query.isEmpty()) return SearchResult()
        if (text.length > MAX_TEXT_LENGTH) return SearchResult(error = "File exceeds the search size limit.")
        return try {
            require(replacement == null || replacement.length <= MAX_REPLACEMENT_LENGTH) {
                "Replacement text is limited to $MAX_REPLACEMENT_LENGTH characters."
            }
            val pattern = compiledPattern ?: compile(query, options)
            val budget = SearchBudget(currentCoroutineContext()[Job]).also { it.check() }
            val matcher = pattern.matcher(CheckedText(text, budget))
            val matches = mutableListOf<SearchMatch>()
            var replacementSize = 0
            while (matcher.find()) {
                budget.check()
                val start = matcher.start()
                val end = matcher.end()
                if (options.wholeWord && !isWholeWord(text, start, end)) continue
                if (matches.size >= limit) return SearchResult(matches, limited = true)
                val expanded = if (replacement != null && options.regex) {
                    expandReplacement(matcher, text, replacement)
                } else {
                    replacement
                }
                replacementSize += expanded?.length ?: 0
                require(replacementSize <= MAX_TEXT_LENGTH) { "The replacement output is too large." }
                matches.add(SearchMatch(start, end, expanded))
            }
            SearchResult(matches)
        } catch (error: PatternSyntaxException) {
            SearchResult(error = "Invalid regular expression: ${error.description}.")
        } catch (_: SearchBudgetExceeded) {
            SearchResult(error = "This search took too long. Try a simpler expression.")
        } catch (_: StackOverflowError) {
            SearchResult(error = "This expression is too complex. Try a simpler expression.")
        } catch (error: IllegalArgumentException) {
            SearchResult(error = error.message ?: "Invalid replacement.")
        }
    }

    fun apply(text: String, matches: List<SearchMatch>): String {
        val length = text.length.toLong() + matches.sumOf {
            requireNotNull(it.replacement).length.toLong() - (it.end - it.start)
        }
        require(length <= MAX_TEXT_LENGTH) { "The resulting document exceeds the editing size limit." }
        return buildString(length.toInt()) {
            var offset = 0
            for (match in matches) {
                append(text, offset, match.start)
                append(requireNotNull(match.replacement))
                offset = match.end
            }
            append(text, offset, text.length)
        }
    }

    private fun isWholeWord(text: String, start: Int, end: Int): Boolean =
        (start == 0 || !isWordCharacter(text.codePointBefore(start))) &&
            (end == text.length || !isWordCharacter(text.codePointAt(end)))

    private fun isWordCharacter(codePoint: Int): Boolean =
        codePoint == '_'.code || Character.isLetterOrDigit(codePoint) ||
            Character.getType(codePoint) == Character.NON_SPACING_MARK.toInt()

    private fun expandReplacement(matcher: Matcher, text: String, replacement: String): String = buildString {
        var index = 0
        while (index < replacement.length) {
            when (val character = replacement[index++]) {
                '\\' -> {
                    require(index < replacement.length) { "A replacement escape needs a character after it." }
                    append(replacement[index++])
                }
                '$' -> {
                    require(index < replacement.length) { "A capture reference needs a group number or name." }
                    val start: Int
                    val end: Int
                    if (replacement[index] == '{') {
                        val closing = replacement.indexOf('}', index + 1)
                        require(closing > index + 1) { "Invalid named capture reference." }
                        val name = replacement.substring(index + 1, closing)
                        start = matcher.start(name)
                        end = matcher.end(name)
                        index = closing + 1
                    } else {
                        var group = replacement[index++].digitToIntOrNull()
                            ?: throw IllegalArgumentException("Invalid capture reference.")
                        require(group <= matcher.groupCount()) { "Capture group $group does not exist." }
                        while (index < replacement.length) {
                            val digit = replacement[index].digitToIntOrNull() ?: break
                            val candidate = group.toLong() * 10 + digit
                            if (candidate > matcher.groupCount()) break
                            group = candidate.toInt()
                            index++
                        }
                        start = matcher.start(group)
                        end = matcher.end(group)
                    }
                    if (start >= 0) {
                        require(length + end - start <= MAX_TEXT_LENGTH) { "The replacement output is too large." }
                        append(text, start, end)
                    }
                }
                else -> append(character)
            }
        }
    }

    private class SearchBudget(private val job: Job?) {
        private val stopAt = System.nanoTime() + 200_000_000L
        private var accesses = 0

        fun access() {
            if (++accesses and 255 == 0) check()
        }

        fun check() {
            job?.ensureActive()
            if (System.nanoTime() - stopAt >= 0L) throw SearchBudgetExceeded()
        }
    }

    private class SearchBudgetExceeded : RuntimeException()

    private class CheckedText(
        private val text: String,
        private val budget: SearchBudget,
        private val start: Int = 0,
        private val end: Int = text.length,
    ) : CharSequence {
        override val length: Int
            get() {
                budget.access()
                return end - start
            }

        override fun get(index: Int): Char {
            budget.access()
            return text[start + index]
        }

        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence {
            budget.access()
            return CheckedText(text, budget, start + startIndex, start + endIndex)
        }

        override fun toString(): String = text.substring(start, end)
    }
}
