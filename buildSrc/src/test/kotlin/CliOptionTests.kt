import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

class CliOptionTests {

    @Test
    fun `formats options correctly`() {
        Assertions.assertEquals("-h", CliOption(oneDashOption = "h", description = "H").formatOptionStr())
        Assertions.assertEquals("--help", CliOption(twoDashOption = "help", description = "Help").formatOptionStr())
        Assertions.assertEquals(
            "{-h,--help}",
            CliOption(twoDashOption = "help", oneDashOption = "h", description = "Help").formatOptionStr()
        )
    }

    @Test
    fun `escapes brackets`() {
        val option = CliOption(twoDashOption = "test", description = "Test [with] brackets")
        Assertions.assertEquals("Test \\[with\\] brackets", option.getZshCompatibleDescription())
    }

    @Test
    fun `repeatable option with exclusion group keeps the marker after the group`() {
        val option = CliOption(
            twoDashOption = "foo",
            description = "Foo desc",
            multipleOccurrencePossible = true,
            mutuallyExclusiveWith = mutableListOf("--bar")
        )
        Assertions.assertEquals("'(--bar)*--foo[Foo desc]'", option.getOptionLine(includeArgumentExpected = false))
    }

    @Test
    fun `repeatable braced option with exclusion group keeps the marker after the group`() {
        val option = CliOption(
            twoDashOption = "foo",
            oneDashOption = "f",
            description = "Foo desc",
            multipleOccurrencePossible = true,
            mutuallyExclusiveWith = mutableListOf("--bar")
        )
        Assertions.assertEquals(
            "'(--bar)'\\*{-f,--foo}'[Foo desc]'",
            option.getOptionLine(includeArgumentExpected = false)
        )
    }

    @Test
    fun `repeatable option without exclusion group keeps escaped marker`() {
        val option = CliOption(twoDashOption = "exclude-task", description = "X", multipleOccurrencePossible = true)
        Assertions.assertEquals("\\*'--exclude-task[X]'", option.getOptionLine(includeArgumentExpected = false))
    }

    @Test
    fun `grouped braced option keeps group quoted before braces`() {
        val option = CliOption(
            twoDashOption = "debug",
            oneDashOption = "d",
            description = "D",
            mutuallyExclusiveWith = mutableListOf("--quiet")
        )
        Assertions.assertEquals("'(--quiet)'{-d,--debug}'[D]'", option.getOptionLine(includeArgumentExpected = false))
    }

    @Test
    fun `grouped single option is quoted`() {
        val option = CliOption(
            twoDashOption = "build-cache",
            description = "B",
            mutuallyExclusiveWith = mutableListOf("--no-build-cache")
        )
        Assertions.assertEquals(
            "'(--no-build-cache)--build-cache[B]'",
            option.getOptionLine(includeArgumentExpected = false)
        )
    }

    @Test
    fun `plain option is unchanged`() {
        val option = CliOption(twoDashOption = "help", description = "H")
        Assertions.assertEquals("'--help[H]'", option.getOptionLine(includeArgumentExpected = false))
    }
}
