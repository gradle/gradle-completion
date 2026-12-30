import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.TimeUnit

class BashTerminalTests {

    @TempDir
    lateinit var tempDir: File

    private val marker by lazy { File(tempDir, "evaluated") }

    // The shell syntax stands outside of quotes, because `compgen -W` expands nothing inside '…'.
    private val description by lazy {
        "Runs `touch $marker`, \$(touch $marker), \${HOME}, * [a] b: C:\\dir\\, 'one' and \"two\"."
    }

    @Test
    fun `bash lists options with shell syntax in descriptions unchanged`() {
        val script = renderTemplate()

        bashExecutables().forEach { bash ->
            listOf(
                "gradle --plain" to listOf("--plain-one", "--plain-two"),
                "gradle -s" to listOf("-sa", "-sb"),
                "gradle -Dorg.gradle.prop" to listOf("-Dorg.gradle.prop.a=", "-Dorg.gradle.prop.b="),
                "gradle build --plain" to listOf("--plain-one", "--plain-two")
            ).forEach { (line, options) ->
                val screen = typeTabAndEnter(bash, script, line)

                assertNothingRan(bash, line, screen)
                options.forEach { option ->
                    Assertions.assertTrue(
                        Regex("${Regex.escape(option)} +- ${Regex.escape(description)}").containsMatchIn(screen),
                        "$bash offers $option with its description for '$line', but shows:\n$screen"
                    )
                }
            }
        }
    }

    @Test
    fun `bash inserts a single match without its description`() {
        val script = renderTemplate()

        bashExecutables().forEach { bash ->
            listOf(
                "gradle --sing" to "gradle --single",
                "gradle -Dorg.gradle.sing" to "gradle -Dorg.gradle.single="
            ).forEach { (line, completed) ->
                val screen = typeTabAndEnter(bash, script, line)

                assertNothingRan(bash, line, screen)
                Assertions.assertTrue(
                    screen.contains("<RAN $completed>"),
                    "$bash completes '$line' to '$completed', but shows:\n$screen"
                )
            }
        }
    }

    @Test
    fun `bash completes options from the checked-in script without an error`() {
        val script = File("../gradle-completion.bash").canonicalFile

        bashExecutables().forEach { bash ->
            listOf(
                "gradle --build" to "--build-cache",
                "gradle --isolated" to "--isolated-projects"
            ).forEach { (line, option) ->
                val screen = typeTabAndEnter(bash, script, line)

                assertNoError(bash, line, screen)
                Assertions.assertTrue(
                    screen.contains(option),
                    "$bash offers $option for '$line', but shows:\n$screen"
                )
            }
        }
    }

    private fun assertNothingRan(bash: String, line: String, screen: String) {
        Assertions.assertFalse(marker.exists(), "$bash evaluates nothing for '$line', but shows:\n$screen")
        assertNoError(bash, line, screen)
    }

    /** Bash starts each of its error messages with `bash: `. */
    private fun assertNoError(bash: String, line: String, screen: String) =
        Assertions.assertFalse(screen.contains("bash: "), "$bash shows no error for '$line', but shows:\n$screen")

    private fun renderTemplate(): File {
        val script = File(tempDir, "gradle-completion.bash")
        script.writeText(
            BashCompletionScript.render(
                File("../gradle-completion.bash.template").readText(),
                cliOptions = listOf(
                    CliOption(twoDashOption = "plain-one", oneDashOption = "sa", description = description),
                    CliOption(twoDashOption = "plain-two", oneDashOption = "sb", description = description),
                    CliOption(twoDashOption = "single", description = description)
                ),
                propertyOptions = listOf("prop.a", "prop.b", "single").map {
                    CliOption(oneDashOption = "Dorg.gradle.$it=", description = description)
                }
            )
        )
        return script
    }

    /**
     * Types [line], Tab and Enter into an interactive [bash] that has sourced [script].
     * Returns what the terminal shows.
     *
     * Readline completes only in a terminal, so Python's `pty.spawn` runs bash in a pseudo-terminal and
     * passes our input and its output through. Enter calls a stand-in for `gradle` that prints
     * `<RAN …>` with the completed line. This also tells us that the completion is done.
     */
    private fun typeTabAndEnter(bash: String, script: File, line: String): String {
        val setup = File(tempDir, "setup.sh")
        setup.writeText(
            """
            unset HISTFILE
            # Wide enough that the typed line does not wrap.
            stty cols 2000
            # List the matches on the first Tab, without a pager or a question.
            bind 'set show-all-if-ambiguous on'
            bind 'set page-completions off'
            bind 'set completion-query-items 0'
            # Stand-in for the bash-completion package. It does not join words at ':', so type no ':'.
            _get_comp_words_by_ref() {
                while [[ ${'$'}# -gt 0 ]]; do
                    case "${'$'}1" in
                        -n) shift ;;
                        -p) shift; printf -v "${'$'}1" '%s' "${'$'}{COMP_WORDS[COMP_CWORD-1]}" ;;
                        *) printf -v "${'$'}1" '%s' "${'$'}{COMP_WORDS[COMP_CWORD]}" ;;
                    esac
                    shift
                done
            }
            source "${'$'}SCRIPT"
            gradle() { printf '<RAN gradle %s>' "${'$'}*"; }
            PS1='READY>'
            """.trimIndent()
        )
        val output = File(tempDir, "output")
        val process = ProcessBuilder(
            "python3", "-c", "import pty, sys; pty.spawn(sys.argv[1:])", bash, "--rcfile", setup.path, "-i"
        )
            .directory(tempDir)
            .redirectErrorStream(true)
            .redirectOutput(output)
            .apply {
                environment() += mapOf("TERM" to "dumb", "HOME" to tempDir.path, "SCRIPT" to script.path)
            }
            .start()
        try {
            process.awaitOutput(output, "READY>")
            process.outputStream.apply { write("$line\t\n".toByteArray()) }.flush()
            return process.awaitOutput(output, Regex.escape("<RAN ") + ".*>")
        } finally {
            // This closes the terminal, which ends bash.
            process.destroyForcibly().waitFor()
        }
    }

    /** Waits until [output] holds a match for [pattern] and returns all of it. Fails after 30 seconds. */
    private fun Process.awaitOutput(output: File, pattern: String): String {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
        while (true) {
            val ended = !isAlive
            val screen = output.readText().replace("\r", "")
            if (Regex(pattern).containsMatchIn(screen)) return screen
            if (ended || System.nanoTime() > deadline) {
                Assertions.fail<Unit>("The terminal shows '$pattern', but shows:\n$screen")
            }
            Thread.sleep(10)
        }
    }
}
