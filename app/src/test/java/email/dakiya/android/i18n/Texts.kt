package email.dakiya.android.i18n

import java.io.File

/** The English of everything the app shows, read from the code: its own words, and those the server sends it. */
internal object Texts {
    private val sources = File("src/main/java")
    private val literal = "\"((?:[^\"\\\\]|\\\\.)*)\""
    private fun unescape(s: String) = Regex("\\\\(.)").replace(s) { if (it.groupValues[1] == "n") "\n" else it.groupValues[1] }

    /** The English of each t() and tn(), and for counts, their singular too. */
    fun app(): Pair<Set<String>, Map<String, String>> {
        val keys = mutableSetOf<String>()
        val plurals = mutableMapOf<String, String>()
        sources.walkTopDown().filter { it.extension == "kt" && it.name != "I18n.kt" }.forEach { file ->
            val code = file.readText()
            Regex("(?<![\\w.])t\\(\\s*$literal").findAll(code).forEach { keys += unescape(it.groupValues[1]) }
            Regex("(?<!\\w)(?:email\\.dakiya\\.android\\.i18n\\.)?tn\\(\\s*[^,]+,\\s*$literal\\s*,\\s*$literal").findAll(code).forEach {
                val other = unescape(it.groupValues[2])
                keys += other
                plurals[other] = unescape(it.groupValues[1])
            }
        }
        return keys to plurals
    }

    /** The server's code, a repository of its own (dakiya): beside this one, or where DAKIYA_SERVER says. */
    val server = File(System.getenv("DAKIYA_SERVER") ?: "../../dakiya", "apps/gateway/src")

    /** The server's messages, which serverText() shows translated. */
    fun server(): Set<String> {
        val keys = mutableSetOf<String>()
        // The server's fixed error messages, shown through serverText().
        server.walkTopDown().filter { it.extension == "ts" && !it.name.contains(".test.") }.forEach { file ->
            Regex("\\bfail\\(reply, [\\w.]+, (?:'[a-z_]+'|[\\w.]+), '((?:[^'\\\\]|\\\\.)*)'\\s*[,)]").findAll(file.readText()).forEach { keys += unescape(it.groupValues[1]) }
            Regex("\\bstatus: 'failed', message: '((?:[^'\\\\]|\\\\.)*)'\\s*\\}").findAll(file.readText()).forEach { keys += unescape(it.groupValues[1]) }
            // Those that reach fail() by way of a helper, a constant or a thrown error, marked with say(); and the outbox's.
            Regex("\\bsay\\(\\s*'((?:[^'\\\\]|\\\\.)*)'\\s*\\)").findAll(file.readText()).forEach { keys += unescape(it.groupValues[1]) }
            Regex("\\berror: '[a-z_]+', message: '((?:[^'\\\\]|\\\\.)*)'\\s*[,}]").findAll(file.readText()).forEach { keys += unescape(it.groupValues[1]) }
        }
        return keys
    }
}
