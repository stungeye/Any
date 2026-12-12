package com.stungeye.any.generator

import com.stungeye.any.apps.MAX_SPEC_BYTES
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** `docs/shared-repo-guide.md` sends its reader to the generator prompt for the app format. */
class SharedRepoGuideTest {

    private val guide = File("../docs/shared-repo-guide.md").readText()

    @Test
    fun guide_linksToThePromptAndTheBaseCss_whereTheyAre() {
        val linked = ASSET_URL.findAll(guide).map { it.groupValues[1] }.toList()

        assertEquals(listOf(PROMPT) + BASE_CSS, linked)
        linked.forEach { assertTrue(it, File(it).isFile) }
    }

    @Test
    fun guide_namesEachSectionOfThePrompt_andNoOther() {
        val prompt = File(PROMPT).readText()
        val sections = HEADING.findAll(prompt.replace(CODE_BLOCK, "")).map { it.value }.toSet()

        assertEquals(sections, NAMED_HEADING.findAll(guide).map { it.groupValues[1] }.toSet())
    }

    @Test
    fun guide_givesTheSpecSizeLimit() {
        assertTrue("${MAX_SPEC_BYTES / 1024} KB" in guide)
    }

    private companion object {
        const val PROMPT = "src/main/assets/generator/system.md"
        val BASE_CSS = listOf("pico.classless.min.css", "any.css").map { "src/main/assets/any/$it" }
        val ASSET_URL = Regex("https://raw\\.githubusercontent\\.com/stungeye/Any/main/app/(\\S+)")
        val CODE_BLOCK =
            Regex("^```.*?^```", setOf(RegexOption.MULTILINE, RegexOption.DOT_MATCHES_ALL))
        val HEADING = Regex("^# .+$", RegexOption.MULTILINE)
        val NAMED_HEADING = Regex("`(# [^`]+)`")
    }
}
