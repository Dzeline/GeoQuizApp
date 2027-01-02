package com.example.geoquiz.security

/**
 * The SMS pieces used to set up encryption between two phones.
 *
 * - A `K: <public key>` line that the app adds to ride requests and "ride accepted" messages
 *   until it knows the other phone has its key. Stripped before the message is shown.
 * - A standalone key message, sent from the chat's security screen:
 *
 * ```
 * GEOQUIZ KEY
 * K: 7m2x…(43 characters)
 * R: 1
 * Secure location sharing for the GeoQuiz app.
 * ```
 *
 * `R: 1` asks the other phone to answer automatically with its own key (the answer carries no
 * `R:` line, so the two phones never ping-pong).
 */
object SecureSms {

    const val KEY_HEADER = "GEOQUIZ KEY"
    private const val KEY_LINE = "K:"
    private const val REPLY_LINE = "R: 1"
    private const val KEY_FOOTER = "Secure location sharing for the GeoQuiz app."

    /** Chat notes stored (never sent) to show what happened. */
    const val NOTE_KEY_SENT = "\uD83D\uDD10 Security key sent"
    const val NOTE_KEY_RECEIVED = "\uD83D\uDD10 Security key received: locations you share are now encrypted"
    const val NOTE_KEY_CHANGED = "\uD83D\uDD10 This contact's security key changed (new phone or reinstall?). Compare safety codes again."
    const val NOTE_LOCKED = "\uD83D\uDD12 Encrypted location that couldn't be opened. Ask them to share it again."

    private val KEY_PATTERN = Regex("^[A-Za-z0-9_-]{43}$")

    fun keyLine(key: String): String = "$KEY_LINE $key"

    /** The sender's public key from a `K:` line in [body], if any. */
    fun extractKey(body: String): String? = body.lines()
        .map { it.trim() }
        .firstOrNull { it.startsWith(KEY_LINE) }
        ?.removePrefix(KEY_LINE)
        ?.trim()
        ?.takeIf { KEY_PATTERN.matches(it) }

    /** [body] without its `K:` line. */
    fun stripKey(body: String): String =
        body.lines().filterNot { it.trim().startsWith(KEY_LINE) }.joinToString("\n").trimEnd()

    fun encodeKeyMessage(key: String, wantReply: Boolean): String = buildString {
        append(KEY_HEADER).append('\n').append(keyLine(key))
        if (wantReply) append('\n').append(REPLY_LINE)
        append('\n').append(KEY_FOOTER)
    }

    fun isKeyMessage(body: String): Boolean = body.trimStart().startsWith(KEY_HEADER, ignoreCase = true)

    /** The key and whether a reply is wanted, or null if [body] isn't a valid key message. */
    fun parseKeyMessage(body: String): Pair<String, Boolean>? {
        if (!isKeyMessage(body)) return null
        val key = extractKey(body) ?: return null
        return key to body.lines().any { it.trim() == REPLY_LINE }
    }

    /** True for the chat notes above. */
    fun isNote(text: String): Boolean = text.startsWith("\uD83D\uDD10") || text.startsWith("\uD83D\uDD12")
}
