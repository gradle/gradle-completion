import org.junit.jupiter.api.Assertions
import java.io.File

internal fun bashExecutables() =
    listOf("/bin/bash", "/opt/homebrew/bin/bash", "/usr/local/bin/bash", "/usr/bin/bash")
        .filter { File(it).canExecute() }
        .also { Assertions.assertTrue(it.isNotEmpty(), "bash is installed") }
