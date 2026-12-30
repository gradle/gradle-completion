import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.TimeUnit

class BashCompletionScriptTests {

    @TempDir
    lateinit var tempDir: File

    private val template = File("../gradle-completion.bash.template").readText()

    @Test
    fun `bash returns descriptions with shell syntax unchanged`() {
        val marker = File(tempDir, "evaluated")
        val description = """Implies `touch $marker`, ${'$'}(touch $marker), ${'$'}{HOME}, """ +
            """C:\dir\, 'single' and "double"."""
        val script = File(tempDir, "gradle-completion.bash")
        script.writeText(
            BashCompletionScript.render(
                template,
                cliOptions = listOf(CliOption(twoDashOption = "long", oneDashOption = "s", description = description)),
                propertyOptions = listOf(CliOption(oneDashOption = "Dorg.gradle.prop=", description = description))
            )
        )

        bashExecutables().forEach { bash ->
            listOf("--long", "-s", "-Dorg.gradle.prop=").forEach { word ->
                val result = complete(bash, script, word)

                Assertions.assertEquals("", result.stderr, "$bash prints no error for $word")
                Assertions.assertFalse(marker.exists(), "$bash evaluates nothing for $word")
                Assertions.assertEquals(1, result.replies.size, "$bash completes $word to one line")
                Assertions.assertTrue(result.replies.single().startsWith(word), "$bash completes $word")
                Assertions.assertTrue(
                    result.replies.single().contains(description),
                    "$bash keeps the description of $word"
                )
            }
        }
    }

    @Test
    fun `render fails for a line that could end the heredoc`() {
        val option = CliOption(twoDashOption = "long\nGRADLE_COMPLETION_LINES", description = "description")

        val failure = Assertions.assertThrows(IllegalArgumentException::class.java) {
            BashCompletionScript.render(template, cliOptions = listOf(option), propertyOptions = listOf())
        }

        Assertions.assertTrue(failure.message!!.contains("GRADLE_COMPLETION_LINES"), failure.message)
    }

    private class Completion(val replies: List<String>, val stderr: String)

    /** Sources [script] in [bash] and returns what `_gradle` offers for [word]. */
    private fun complete(bash: String, script: File, word: String): Completion {
        val driver = File(tempDir, "driver.sh")
        driver.writeText(
            """
            _get_comp_words_by_ref() {
                while [[ ${'$'}# -gt 0 ]]; do
                    case "${'$'}1" in
                        -n) shift ;;
                        -p) shift; printf -v "${'$'}1" '%s' gradle ;;
                        *) printf -v "${'$'}1" '%s' "${'$'}WORD" ;;
                    esac
                    shift
                done
            }
            source "${'$'}1"
            IFS=${'$'}'\n'
            COMPREPLY=()
            case "${'$'}WORD" in
                --*) __gradle-long-options ;;
                -D*) __gradle-properties ;;
                *) __gradle-short-options ;;
            esac
            printf '%s\n' "${'$'}{COMPREPLY[@]}"
            """.trimIndent()
        )
        val stdout = File(tempDir, "stdout")
        val stderr = File(tempDir, "stderr")
        val process = ProcessBuilder(bash, "--noprofile", "--norc", driver.path, script.path)
            .directory(tempDir)
            .redirectOutput(stdout)
            .redirectError(stderr)
            .apply { environment()["WORD"] = word }
            .start()
        Assertions.assertTrue(process.waitFor(30, TimeUnit.SECONDS), "$bash finishes")
        return Completion(stdout.readLines().filter { it.isNotEmpty() }, stderr.readText())
    }

    private fun bashExecutables() =
        listOf("/bin/bash", "/opt/homebrew/bin/bash", "/usr/local/bin/bash", "/usr/bin/bash")
            .filter { File(it).canExecute() }
            .also { Assertions.assertTrue(it.isNotEmpty(), "bash is installed") }
}
