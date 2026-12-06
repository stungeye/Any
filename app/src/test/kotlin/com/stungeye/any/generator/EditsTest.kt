package com.stungeye.any.generator

import org.junit.Assert.assertEquals
import org.junit.Test

class EditsTest {

    @Test
    fun applyEdits_replacesTheTextEachFindMatches() {
        val result = applyEdits(HTML, listOf(Edit("Start", "Go"), Edit("stop()", "halt()")))

        assertEquals(
            EditsResult.Applied("<main><button>Go</button></main>\n<script>halt();</script>"),
            result,
        )
    }

    @Test
    fun applyEdits_appliesEachEdit_toTheTextTheOnesBeforeLeft() {
        val result = applyEdits(HTML, listOf(Edit("Start", "Begin"), Edit("Begin", "Go")))

        assertEquals(
            EditsResult.Applied("<main><button>Go</button></main>\n<script>stop();</script>"),
            result,
        )
    }

    @Test
    fun applyEdits_withNoEdits_leavesTheTextAsItWas() {
        assertEquals(EditsResult.Applied(HTML), applyEdits(HTML, emptyList()))
    }

    @Test
    fun applyEdits_takesTheReplacementAsItIs() {
        val result = applyEdits(HTML, listOf(Edit("Start", "$1 \\n")))

        assertEquals(
            EditsResult.Applied("<main><button>$1 \\n</button></main>\n<script>stop();</script>"),
            result,
        )
    }

    @Test
    fun applyEdits_withAFindThatMatchesNothing_failsNamingIt() {
        val result = applyEdits(HTML, listOf(Edit("Start", "Go"), Edit("Pause", "Wait")))

        assertEquals(EditsResult.Failed(listOf(FailedEdit(2, "Pause", matches = 0))), result)
    }

    @Test
    fun applyEdits_withAFindThatMatchesMoreThanOnce_failsNamingIt() {
        val result = applyEdits(HTML, listOf(Edit("main>", "section>")))

        assertEquals(EditsResult.Failed(listOf(FailedEdit(1, "main>", matches = 2))), result)
    }

    @Test
    fun applyEdits_countsMatchesThatOverlap() {
        val result = applyEdits("aaa", listOf(Edit("aa", "b")))

        assertEquals(EditsResult.Failed(listOf(FailedEdit(1, "aa", matches = 2))), result)
    }

    @Test
    fun applyEdits_withAnEmptyFind_fails_sinceItMatchesEverywhere() {
        val result = applyEdits("abc", listOf(Edit("", "x")))

        assertEquals(EditsResult.Failed(listOf(FailedEdit(1, "", matches = 4))), result)
    }

    @Test
    fun applyEdits_namesEveryEditThatFails_andGoesOnPastThem() {
        val result =
            applyEdits(
                HTML,
                listOf(
                    Edit("Pause", "Wait"),
                    Edit("Start", "Go"),
                    Edit("Go", "Run"),
                    Edit("x", ""),
                ),
            )

        assertEquals(
            EditsResult.Failed(
                listOf(FailedEdit(1, "Pause", matches = 0), FailedEdit(4, "x", matches = 0))
            ),
            result,
        )
    }

    private companion object {
        const val HTML = "<main><button>Start</button></main>\n<script>stop();</script>"
    }
}
