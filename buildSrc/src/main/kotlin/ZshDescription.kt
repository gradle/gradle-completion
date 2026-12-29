/**
 * Escapes [text] for the `[…]` part of an `_arguments` spec inside a Zsh single-quoted string.
 *
 * `_arguments` ends the description at a bare `]` and drops a single `\`, so `\`, `[` and `]` get a backslash.
 * Zsh ends the string at a `'`, so each becomes `'\''`. Zsh reads every other character as plain text.
 */
internal fun escapeZshDescription(text: String) =
    text.replace("\\", "\\\\")
        .replace("[", "\\[")
        .replace("]", "\\]")
        .replace("'", "'\\''")
