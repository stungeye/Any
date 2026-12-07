package com.stungeye.any.generator

import com.stungeye.any.apps.AppManifest
import com.stungeye.any.apps.MAX_HTML_BYTES
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratorReplyTest {

    @Test
    fun systemPrompt_asksForEachBlockThisReads() {
        val prompt = File("src/main/assets/generator/system.md").readText()

        listOf("app-json", "spec-md", "app-html", "edit", "find", "replace").forEach { tag ->
            assertTrue(tag, "<$tag>" in prompt && "</$tag>" in prompt)
        }
    }

    @Test
    fun systemPrompt_saysAnysCssMakesTheFrame_soTheAppDoesNotStyleItForLayout() {
        val prompt = File("src/main/assets/generator/system.md").readText()

        assertTrue(
            prompt,
            "Any's CSS already makes this frame, so do not style `body`, `header`, `main`, or " +
                "`footer` for layout" in prompt,
        )
    }

    @Test
    fun parseChange_readsTheSpecAndEachEdit_inOrder_withoutTheSpaceRoundThem() {
        val reply = parseChange(CHANGE)

        assertEquals(
            GeneratorReply.Change(
                manifest = null,
                spec = "# Pomodoro\n\nA focus timer with a pause.",
                edits =
                    listOf(
                        Edit(
                            "<button>Start</button>",
                            "<button>Start</button>\n<button>Pause</button>",
                        ),
                        Edit("start();", "start();\npause();"),
                    ),
            ),
            reply,
        )
    }

    @Test
    fun parseChange_withAnAppJson_readsIt() {
        val reply = parseChange("""<app-json>{ "name": "Timer" }</app-json>$CHANGE""")

        assertEquals(AppManifest(name = "Timer"), (reply as GeneratorReply.Change).manifest)
    }

    // Such as a whole new app.html, which a change must not send.
    @Test
    fun parseChange_withNoEdits_failsAsMissingPart() {
        val reply = parseChange("<spec-md># Pomodoro</spec-md><app-html><main></main></app-html>")

        assertEquals(failed(ReplyProblem.MISSING_PART), reply)
    }

    @Test
    fun parseChange_withAnEmptyReplace_readsItAsDeletingTheText() {
        val reply =
            parseChange(
                "<spec-md># Pomodoro</spec-md><edit><find>x</find><replace>\n</replace></edit>"
            )

        assertEquals(listOf(Edit("x", "")), (reply as GeneratorReply.Change).edits)
    }

    @Test
    fun parseChange_ignoresTextRoundTheBlocks_thatNamesATag() {
        val reply = parseChange("I will use <edit> blocks.\n$CHANGE\nDone.")

        assertEquals(parseChange(CHANGE), reply)
    }

    @Test
    fun parseChange_takesACodeFenceOffTheInsideOfAFind() {
        val fenced =
            CHANGE.replace("<find>start();</find>", "<find>\n```js\nstart();\n```\n</find>")

        assertEquals(parseChange(CHANGE), parseChange(fenced))
    }

    @Test
    fun parseChange_withNoSpec_failsAsMissingPart() {
        val reply = CHANGE.replace(Regex("<spec-md>.*</spec-md>", RegexOption.DOT_MATCHES_ALL), "")

        assertEquals(failed(ReplyProblem.MISSING_PART), parseChange(reply))
    }

    @Test
    fun parseChange_withAnEditWithNoReplace_failsAsMissingPart() {
        val reply = "$CHANGE<edit><find>stop();</find></edit>"

        assertEquals(failed(ReplyProblem.MISSING_PART), parseChange(reply))
    }

    @Test
    fun parseChange_withAnEditNotClosed_failsAsMissingPart() {
        val cutOff = CHANGE.substringBeforeLast("</edit>")

        assertEquals(failed(ReplyProblem.MISSING_PART), parseChange(cutOff))
    }

    @Test
    fun parseChange_withAnAppJsonWithNoName_failsAsBadAppJson() {
        val reply = parseChange("""<app-json>{ "description": "x" }</app-json>$CHANGE""")

        assertEquals(failed(ReplyProblem.BAD_APP_JSON), reply)
    }

    @Test
    fun parseNewApp_readsEachBlock_withoutTheSpaceRoundIt() {
        val reply = parseNewApp(REPLY)

        assertEquals(
            GeneratorReply.NewApp(
                AppManifest(name = "Pomodoro", description = "A focus timer."),
                spec = "# Pomodoro\n\nA focus timer.",
                html = "<main><button>Start</button></main>\n<script>start();</script>",
            ),
            reply,
        )
    }

    @Test
    fun parseNewApp_ignoresTextRoundTheBlocks() {
        val reply = parseNewApp("Here is your app.\n\n$REPLY\n\nEnjoy!")

        assertEquals(parseNewApp(REPLY), reply)
    }

    @Test
    fun parseNewApp_ignoresACodeFenceRoundTheBlocks() {
        val reply = parseNewApp("```html\n$REPLY\n```")

        assertEquals(parseNewApp(REPLY), reply)
    }

    @Test
    fun parseNewApp_takesACodeFenceOffTheInsideOfABlock() {
        val fenced =
            REPLY.replace("<app-html>\n", "<app-html>\n```html\n")
                .replace("\n</app-html>", "\n```\n</app-html>")

        assertEquals(parseNewApp(REPLY), parseNewApp(fenced))
    }

    @Test
    fun parseNewApp_takesOffACodeFenceThatClosesOnTheLastLine() {
        val fenced =
            REPLY.replace("<app-html>\n", "<app-html>\n```html\n")
                .replace("\n</app-html>", "```\n</app-html>")

        assertEquals(parseNewApp(REPLY), parseNewApp(fenced))
    }

    @Test
    fun parseNewApp_withATagNamedInTheTextBefore_readsTheBlockItself() {
        val reply = parseNewApp("I put the page in <app-html> below.\n$REPLY")

        assertEquals(parseNewApp(REPLY), reply)
    }

    @Test
    fun parseNewApp_withAnEmptyBlock_failsAsMissingPart() {
        listOf("spec-md", "app-html").forEach { tag ->
            val reply =
                REPLY.replace(Regex("<$tag>.*</$tag>", RegexOption.DOT_MATCHES_ALL)) {
                    "<$tag>\n```\n```\n</$tag>"
                }

            assertEquals(tag, failed(ReplyProblem.MISSING_PART), parseNewApp(reply))
        }
    }

    @Test
    fun parseNewApp_withANullDescription_hasNoDescription() {
        val reply = parseNewApp(REPLY.replace("\"A focus timer.\"", "null"))

        assertEquals(AppManifest(name = "Pomodoro"), (reply as GeneratorReply.NewApp).manifest)
    }

    @Test
    fun parseNewApp_withABlockMissing_failsAsMissingPart() {
        listOf("app-json", "spec-md", "app-html").forEach { tag ->
            val reply = REPLY.replace("<$tag>", "").replace("</$tag>", "")

            assertEquals(tag, failed(ReplyProblem.MISSING_PART), parseNewApp(reply))
        }
    }

    @Test
    fun parseNewApp_withABlockNotClosed_failsAsMissingPart() {
        val cutOff = REPLY.substringBefore("</app-html>")

        assertEquals(failed(ReplyProblem.MISSING_PART), parseNewApp(cutOff))
    }

    @Test
    fun parseNewApp_withAnAppJsonWithNoName_failsAsBadAppJson() {
        val reply = REPLY.replace(""""name": "Pomodoro", """, "")

        assertEquals(failed(ReplyProblem.BAD_APP_JSON), parseNewApp(reply))
    }

    @Test
    fun parseNewApp_withAnAppJsonThatDoesNotParse_failsAsBadAppJson() {
        val reply = REPLY.replace("A focus timer.\" }", "A focus timer.\"")

        assertEquals(failed(ReplyProblem.BAD_APP_JSON), parseNewApp(reply))
    }

    @Test
    fun parseNewApp_withAWholePage_failsAsWholePage() {
        val reply = REPLY.replace("<app-html>\n", "<app-html>\n<!DOCTYPE html>\n")

        assertEquals(failed(ReplyProblem.WHOLE_PAGE), parseNewApp(reply))
    }

    @Test
    fun parseNewApp_withAppHtmlOverOneMegabyte_failsAsTooBig() {
        val html = "a".repeat(MAX_HTML_BYTES + 1)
        val reply =
            REPLY.replace(Regex("<app-html>.*</app-html>", RegexOption.DOT_MATCHES_ALL)) {
                "<app-html>$html</app-html>"
            }

        assertEquals(failed(ReplyProblem.HTML_TOO_BIG), parseNewApp(reply))
    }

    private fun failed(problem: ReplyProblem) = GeneratorReply.Failed(problem)

    private companion object {
        val REPLY =
            """
            <app-json>{ "name": "Pomodoro", "description": "A focus timer." }</app-json>
            <spec-md>
            # Pomodoro

            A focus timer.
            </spec-md>
            <app-html>
            <main><button>Start</button></main>
            <script>start();</script>
            </app-html>
            """
                .trimIndent()

        /** A change to [REPLY]'s app: a Pause button. */
        val CHANGE =
            """
            <spec-md>
            # Pomodoro

            A focus timer with a pause.
            </spec-md>
            <edit>
            <find>
            <button>Start</button>
            </find>
            <replace>
            <button>Start</button>
            <button>Pause</button>
            </replace>
            </edit>
            <edit><find>start();</find><replace>start();
            pause();</replace></edit>
            """
                .trimIndent()
    }
}
