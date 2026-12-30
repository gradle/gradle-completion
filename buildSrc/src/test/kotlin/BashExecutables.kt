import org.junit.jupiter.api.Assertions
import java.io.File

/** Runs [check] with the path of each installed bash. Fails if there is none. */
internal fun forAllBashExecutables(check: (String) -> Unit) {
    val installed = listOf("/bin/bash", "/opt/homebrew/bin/bash", "/usr/local/bin/bash", "/usr/bin/bash")
        .filter { File(it).canExecute() }
    Assertions.assertTrue(installed.isNotEmpty(), "bash is installed")
    installed.forEach(check)
}
