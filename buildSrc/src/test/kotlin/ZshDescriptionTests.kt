import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.Assumptions
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.TimeUnit

class ZshDescriptionTests {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `zsh offers options and shows descriptions with shell syntax unchanged`() {
        val marker = File(tempDir, "evaluated")
        val description = """Runs '`touch $marker`', '${'$'}(touch $marker)', """ +
            """'${'$'}{HOME}', '*' [a] b: C:\dir\, 'one' and "two"."""
        val completionDir = File(tempDir, "completion").apply { mkdir() }
        File(completionDir, "_gradle").writeText(renderTemplate(description))

        forEachInstalledZsh { zsh ->
            listOf(
                "gradle --plain" to "--plain",
                "gradle --with-short" to "--with-short",
                "gradle --with-values" to "--with-values",
                "gradle -Dorg.gradle.prop" to "-Dorg.gradle.prop",
                "gradle build --plain" to "--plain",
                "gradle test --task-option" to "--task-option"
            ).forEach { (line, option) ->
                val screen = listChoices(zsh, completionDir, line)

                Assertions.assertFalse(marker.exists(), "$zsh evaluates nothing for '$line'")
                Assertions.assertTrue(
                    screen.lines().any { it.startsWith(option) && it.contains("-- $description") },
                    "$zsh offers $option with its description for '$line', but shows:\n$screen"
                )
            }
        }
    }

    @Test
    fun `zsh offers --tests from the checked-in script`() {
        val completionDir = File("..").canonicalFile

        forEachInstalledZsh { zsh ->
            val screen = listChoices(zsh, completionDir, "gradle test --tests")

            Assertions.assertTrue(
                screen.lines().any { it.startsWith("--tests") && it.contains("'*'") },
                "$zsh offers --tests with '*' in its description, but shows:\n$screen"
            )
        }
    }

    private fun renderTemplate(description: String): String {
        val options = listOf(
            CliOption(twoDashOption = "plain", description = description),
            CliOption(twoDashOption = "with-short", oneDashOption = "s", description = description),
            CliOption(
                twoDashOption = "with-values",
                description = description,
                argumentExpected = true,
                possibleValues = listOf("one", "two")
            ),
            CliOption(oneDashOption = "Dorg.gradle.prop=", description = description)
        ).joinToString(" ") { it.getOptionLine(includeArgumentExpected = true) }
        val taskOptions = TaskOptionExtractor.generateZshTaskOpts(
            listOf(TaskOptionDescriptor("task-option", description, emptyList(), null, true))
        )
        return File("../_gradle.template").readText()
            .replace("{{GENERATED_ZSH_MAIN_OPTIONS}}", options)
            .replace("{{GENERATED_ZSH_SUBCOMMAND_OPTIONS}}", options)
            .replace(Regex("""\{\{GENERATED_ZSH_\w+}}"""), Regex.escapeReplacement(taskOptions))
    }

    /**
     * Types [line] and a Tab into an interactive [zsh] and returns what the terminal shows.
     *
     * Zsh completes only in a terminal. So a driver zsh starts a second zsh in a pseudo-terminal (`zpty`),
     * types into it and reads its screen. The second zsh loads `_gradle` from [completionDir].
     */
    private fun listChoices(zsh: String, completionDir: File, line: String): String {
        val setup = File(tempDir, "setup.zsh")
        setup.writeText(
            """
            # Wide enough that zsh does not cut descriptions.
            stty cols 2000 rows 100
            PS1='READY>'
            fpath=("${'$'}COMPLETION_DIR" ${'$'}fpath)
            autoload -Uz compinit
            compinit -u -D
            # Tab lists the matches, even a single one, and prints <END> once the list is on the screen.
            list-and-report() { zle list-choices; zle -R; print -n '<END>' }
            zle -N list-and-report
            bindkey '^I' list-and-report
            """.trimIndent()
        )
        val driver = File(tempDir, "driver.zsh")
        driver.writeText(
            """
            zmodload zsh/zpty || exit 1
            zpty child "${'$'}{(q)ZSH_UNDER_TEST} -f -i"
            zpty -w child "source ${'$'}{(q)SETUP}"
            # Wait for the prompt that setup.zsh sets.
            zpty -r child output '*READY>'
            # Type the line and a Tab, without Enter (-n).
            zpty -w -n child "${'$'}LINE"${'$'}'\t'
            zpty -r child output '*<END>'
            print -r -- "${'$'}output"
            zpty -d child
            """.trimIndent()
        )
        val output = File(tempDir, "output")
        val process = ProcessBuilder(zsh, "-f", driver.path)
            .directory(tempDir)
            .redirectErrorStream(true)
            .redirectOutput(output)
            .apply {
                environment() += mapOf(
                    "TERM" to "dumb",
                    "COMPLETION_DIR" to completionDir.path,
                    "ZSH_UNDER_TEST" to zsh,
                    "SETUP" to setup.path,
                    "LINE" to line
                )
            }
            .start()
        val finished = process.waitFor(30, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        Assertions.assertTrue(finished, "$zsh finishes for '$line'")
        return output.readText().replace("\r", "")
    }

    /** Runs [check] with the path of each installed zsh. Skips the test if there is none. */
    private fun forEachInstalledZsh(check: (String) -> Unit) {
        val installed = listOf("/bin/zsh", "/opt/homebrew/bin/zsh", "/usr/local/bin/zsh", "/usr/bin/zsh")
            .filter { File(it).canExecute() }
        Assumptions.assumeTrue(installed.isNotEmpty(), "zsh is installed")
        installed.forEach(check)
    }
}
