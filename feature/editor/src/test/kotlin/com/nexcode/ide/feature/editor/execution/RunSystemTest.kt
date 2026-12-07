package com.nexcode.ide.feature.editor.execution

import com.nexcode.ide.core.common.NexcodeDispatchers
import com.nexcode.ide.core.model.OpenDocument
import com.nexcode.ide.core.model.SupportedLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class RunSystemTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = UnconfinedTestDispatcher()
    private val testDispatchers = NexcodeDispatchers(
        io = testDispatcher,
        default = testDispatcher,
        main = testDispatcher,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `FileTypeDetector classifies supported, runtime-probed, and unsupported extensions`() {
        assertEquals(ExecutionCapability.HtmlPreview, FileTypeDetector.detectCapability("index.html"))
        assertEquals(ExecutionCapability.HtmlPreview, FileTypeDetector.detectCapability("page.HTM"))
        assertEquals(ExecutionCapability.CssPreview, FileTypeDetector.detectCapability("styles.css"))
        assertEquals(ExecutionCapability.JavaScriptRuntime, FileTypeDetector.detectCapability("app.js"))
        assertEquals(ExecutionCapability.JsonValidation, FileTypeDetector.detectCapability("package.json"))
        assertEquals(ExecutionCapability.MarkdownPreview, FileTypeDetector.detectCapability("README.md"))
        assertEquals(
            ExecutionCapability.ExternalRuntime(SupportedLanguage.PYTHON),
            FileTypeDetector.detectCapability("main.py"),
        )
        assertEquals(
            ExecutionCapability.ExternalRuntime(SupportedLanguage.JAVA),
            FileTypeDetector.detectCapability("Main.java"),
        )
        assertEquals(
            ExecutionCapability.ExternalRuntime(SupportedLanguage.KOTLIN),
            FileTypeDetector.detectCapability("Main.kt"),
        )
        assertEquals(
            ExecutionCapability.ExternalRuntime(SupportedLanguage.C),
            FileTypeDetector.detectCapability("main.c"),
        )
        assertEquals(
            ExecutionCapability.ExternalRuntime(SupportedLanguage.CPP),
            FileTypeDetector.detectCapability("main.cpp"),
        )
        assertEquals(ExecutionCapability.Unsupported, FileTypeDetector.detectCapability("archive.zip"))
    }

    @Test
    fun `JsonValidator validates RFC 8259 documents and reports line and column on error`() {
        val valid = JsonValidator.validate(
            fileName = "config.json",
            content = "{\n  \"name\": \"NEXCODE\",\n  \"version\": 3,\n  \"features\": [\"run\", \"lint\"]\n}",
        )
        assertTrue(valid is ExecutionResult.ValidationSuccess)
        assertEquals("Root type: Object (3 keys)", (valid as ExecutionResult.ValidationSuccess).details)

        val empty = JsonValidator.validate("empty.json", "   ")
        assertTrue(empty is ExecutionResult.ValidationError)
        assertEquals(1, (empty as ExecutionResult.ValidationError).line)

        val trailingComma = JsonValidator.validate(
            fileName = "bad.json",
            content = "{\n  \"a\": 1,\n}",
        )
        assertTrue(trailingComma is ExecutionResult.ValidationError)
        val err = trailingComma as ExecutionResult.ValidationError
        assertEquals(3, err.line)
        assertTrue(err.message.contains("Trailing comma"))

        val leadingZero = JsonValidator.validate("zero.json", "{\"n\": 01}")
        assertTrue(leadingZero is ExecutionResult.ValidationError)
        assertEquals(1, (leadingZero as ExecutionResult.ValidationError).line)
        assertEquals(8, leadingZero.column)
    }

    @Test
    fun `MarkdownParser parses headings, lists, code blocks, quotes, and links`() {
        val md = """
            # Title
            
            Paragraph with **bold**, *italic*, `code`, and [link](https://example.com).
            
            - First item
            1. Ordered item
            
            > Quote line
            
            ```kotlin
            fun test() = 42
            ```
            ---
        """.trimIndent()

        val result = MarkdownParser.parse("README.md", md)
        assertEquals("README.md", result.title)
        assertEquals(7, result.blocks.size)
        assertTrue(result.blocks[0] is MarkdownBlock.Heading)
        assertEquals(1, (result.blocks[0] as MarkdownBlock.Heading).level)
        assertTrue(result.blocks[1] is MarkdownBlock.Paragraph)
        assertTrue(result.blocks[2] is MarkdownBlock.BulletItem)
        assertTrue(result.blocks[3] is MarkdownBlock.OrderedItem)
        assertTrue(result.blocks[4] is MarkdownBlock.Blockquote)
        val codeBlock = result.blocks[5] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", codeBlock.language)
        assertEquals("fun test() = 42", codeBlock.code)
        assertEquals(MarkdownBlock.Divider, result.blocks[6])

        val paraSpans = (result.blocks[1] as MarkdownBlock.Paragraph).spans
        assertTrue(paraSpans.any { it is MarkdownSpan.Bold && it.text == "bold" })
        assertTrue(paraSpans.any { it is MarkdownSpan.Italic && it.text == "italic" })
        assertTrue(paraSpans.any { it is MarkdownSpan.InlineCode && it.text == "code" })
        assertTrue(paraSpans.any { it is MarkdownSpan.Link && it.label == "link" && it.url == "https://example.com" })
    }

    @Test
    fun `CssProjectResolver finds associated HTML and injects live CSS or reports missing HTML`() {
        val projectDir = tempFolder.newFolder("web_project")
        val htmlFile = projectDir.resolve("home.html").apply {
            writeText(
                """
                <!DOCTYPE html>
                <html>
                <head><link rel="stylesheet" href="styles.css"></head>
                <body><h1>Hello</h1></body>
                </html>
                """.trimIndent(),
            )
        }
        val cssFile = projectDir.resolve("styles.css").apply {
            writeText("h1 { color: red; }")
        }

        val cssDoc = OpenDocument(
            id = cssFile.absolutePath,
            uri = cssFile.absolutePath,
            fileName = "styles.css",
            language = SupportedLanguage.CSS,
            content = "h1 { color: #1689E8; }",
            savedContent = "h1 { color: red; }",
            workspaceRootUri = projectDir.absolutePath,
        )

        val resolved = CssProjectResolver.resolveForCss(cssDoc, listOf(cssDoc))
        assertTrue(resolved is ExecutionResult.PreviewHtml)
        val preview = resolved as ExecutionResult.PreviewHtml
        assertTrue(preview.htmlContent.contains("color: #1689E8;"))
        assertFalse(preview.htmlContent.contains("<link rel=\"stylesheet\" href=\"styles.css\">"))
        assertEquals(htmlFile.parentFile?.absolutePath, preview.baseDirectoryPath)

        // Isolated folder without any HTML must report MissingPrerequisite
        val isolatedDir = tempFolder.newFolder("css_only")
        val isolatedCss = isolatedDir.resolve("orphan.css").apply { writeText("body {}") }
        val isolatedDoc = OpenDocument(
            id = isolatedCss.absolutePath,
            uri = isolatedCss.absolutePath,
            fileName = "orphan.css",
            language = SupportedLanguage.CSS,
            content = "body {}",
            savedContent = "body {}",
            workspaceRootUri = isolatedDir.absolutePath,
        )

        val missing = CssProjectResolver.resolveForCss(isolatedDoc, listOf(isolatedDoc))
        assertTrue(missing is ExecutionResult.MissingPrerequisite)
        assertEquals(
            "No HTML document found for CSS preview.",
            (missing as ExecutionResult.MissingPrerequisite).message,
        )
    }

    @Test
    fun `RunManager dispatches all file types honestly without faking compiled runtimes`() = runTest {
        val fakeJsExecutor = object : JavaScriptExecutor {
            override suspend fun execute(fileName: String, code: String): ExecutionResult {
                return ExecutionResult.ConsoleOutput(
                    title = fileName,
                    runtimeLabel = "JavaScript (WebView Runtime)",
                    stdout = listOf("hello from js"),
                    stderr = emptyList(),
                    returnValue = "42",
                    isSuccess = true,
                )
            }
        }
        val manager = RunManager(
            runtimeRegistry = RuntimeRegistry(null),
            javaScriptExecutor = fakeJsExecutor,
            dispatchers = testDispatchers,
        )

        // No active file
        val noDoc = manager.runDocument(null, emptyList())
        assertTrue(noDoc is ExecutionResult.MissingPrerequisite)

        // HTML uses live unsaved content
        val htmlDoc = OpenDocument(
            id = "/tmp/index.html",
            uri = "/tmp/index.html",
            fileName = "index.html",
            language = SupportedLanguage.HTML,
            content = "<h1>Live</h1>",
            savedContent = "<h1>Saved</h1>",
        )
        val htmlRes = manager.runDocument(htmlDoc, listOf(htmlDoc))
        assertTrue(htmlRes is ExecutionResult.PreviewHtml)
        assertEquals("<h1>Live</h1>", (htmlRes as ExecutionResult.PreviewHtml).htmlContent)

        // JS delegates to real JavaScriptExecutor
        val jsDoc = OpenDocument(
            id = "/tmp/app.js",
            uri = "/tmp/app.js",
            fileName = "app.js",
            language = SupportedLanguage.JAVASCRIPT,
            content = "console.log('hello from js'); 42",
            savedContent = "",
        )
        val jsRes = manager.runDocument(jsDoc, listOf(jsDoc))
        assertTrue(jsRes is ExecutionResult.ConsoleOutput)
        assertEquals(listOf("hello from js"), (jsRes as ExecutionResult.ConsoleOutput).stdout)

        // Unsupported file
        val txtDoc = OpenDocument(
            id = "/tmp/notes.txt",
            uri = "/tmp/notes.txt",
            fileName = "notes.txt",
            language = SupportedLanguage.PLAIN_TEXT,
            content = "plain text",
            savedContent = "plain text",
        )
        val txtRes = manager.runDocument(txtDoc, listOf(txtDoc))
        assertTrue(txtRes is ExecutionResult.UnsupportedFile)

        // External runtimes without device toolchain must honestly report UnavailableRuntime
        val externalCases = listOf(
            Triple("script.py", SupportedLanguage.PYTHON, "Python runtime is not installed."),
            Triple("Main.java", SupportedLanguage.JAVA, "No compatible Java runtime found."),
            Triple("Main.kt", SupportedLanguage.KOTLIN, "Kotlin compiler/runtime is not available on-device."),
            Triple("main.c", SupportedLanguage.C, "C compiler is not available."),
            Triple("main.cpp", SupportedLanguage.CPP, "C++ compiler is not available."),
        )
        for ((name, lang, expectedMsg) in externalCases) {
            val doc = OpenDocument(
                id = "/tmp/$name",
                uri = "/tmp/$name",
                fileName = name,
                language = lang,
                content = "",
                savedContent = "",
            )
            val res = manager.runDocument(doc, listOf(doc))
            assertTrue("Expected UnavailableRuntime for $name", res is ExecutionResult.UnavailableRuntime)
            assertEquals(expectedMsg, (res as ExecutionResult.UnavailableRuntime).message)
        }
    }
}
