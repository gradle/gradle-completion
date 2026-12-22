import java.util.Locale

/**
 * Renders the Bash completion script from its template.
 *
 * The template puts each list of options in a quoted heredoc, so Bash reads descriptions as plain text.
 * Each line starts with `-`, so none can end the heredoc.
 */
object BashCompletionScript {

    fun render(template: String, cliOptions: List<CliOption>, propertyOptions: List<CliOption>) =
        template
            .replace("{{GENERATED_BASH_LONG_OPTIONS}}", heredocBody(longOptions(cliOptions)))
            .replace("{{GENERATED_BASH_SHORT_OPTIONS}}", heredocBody(shortOptions(cliOptions)))
            .replace("{{GENERATED_GRADLE_PROPERTIES}}", heredocBody(properties(propertyOptions)))

    private fun longOptions(options: List<CliOption>) =
        options.filter { it.twoDashOption != null }
            .sortedBy { it.twoDashOption }
            .map { it.getSuggestionLine("--${it.twoDashOption}") }

    private fun shortOptions(options: List<CliOption>) =
        options.filter { it.oneDashOption != null }
            .sortedBy { it.oneDashOption?.lowercase(Locale.getDefault()) }
            .map { it.getSuggestionLine("-${it.oneDashOption}") }

    private fun properties(options: List<CliOption>) =
        options.filter { it.oneDashOption != null }
            .map {
                val paddingOption = "-${it.oneDashOption!!.padEnd(40)}"
                "$paddingOption - ${it.description?.lineSequence()?.first() ?: ""}"
            }

    private fun heredocBody(lines: List<String>) = lines.joinToString("\n").trimEnd()
}
