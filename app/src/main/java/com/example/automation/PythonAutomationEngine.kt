package com.example.automation

import kotlinx.coroutines.delay

/**
 * Result of executing a Python automation script inside PRIYA's sandboxed interpreter.
 */
data class PythonExecutionResult(
    val success: Boolean,
    val outputLines: List<String>,
    val returnValue: String? = null,
    val error: String? = null,
    val requiresConfirmation: Boolean = false,
    val confirmationPrompt: String? = null,
    val executionTimeMs: Long = 0L
) {
    fun formatSummary(): String {
        return when {
            requiresConfirmation -> confirmationPrompt ?: "Confirmation required for messaging/calling inside Python script."
            !success -> "Python error: ${error ?: "Execution failed"}"
            outputLines.isNotEmpty() -> outputLines.joinToString("\n")
            !returnValue.isNullOrBlank() -> returnValue
            else -> "Python automation completed successfully."
        }
    }
}

data class PythonAutomationPreset(
    val id: String,
    val title: String,
    val description: String,
    val script: String
)

/**
 * Bridge connecting the pure-Kotlin Python 3 interpreter to real Android Phone, UI, Browser & Messaging actions.
 */
interface PriyaPythonHostBridge {
    suspend fun openApp(name: String): String
    suspend fun tap(target: String): Boolean
    suspend fun typeText(text: String, submit: Boolean): Boolean
    suspend fun scroll(direction: String): Boolean
    suspend fun back(): Boolean
    suspend fun home(): Boolean
    suspend fun recents(): Boolean
    suspend fun readScreen(): String
    suspend fun readNotifications(): String
    suspend fun searchWeb(query: String): String
    suspend fun fetchUrl(url: String): String
    suspend fun openUrl(url: String): Boolean
    suspend fun replyMessage(message: String, app: String, sender: String): String
    suspend fun sendMessage(platform: String, recipient: String, message: String): String
    fun getBatteryPercent(): Int
    suspend fun setTorch(on: Boolean): Boolean
    fun onSpeak(text: String)
}

/**
 * Pure-Kotlin Play-Policy-Compliant Python 3 Syntax Automation Engine (Zero DCL / Zero `.so` / Zero `.dex`).
 *
 * Supports:
 * - Variables, lists `[...]`, dicts `{...}`, f-strings `f"..."`, booleans, ints, doubles, strings
 * - Arithmetic `+ - * / // %`, comparisons `== != < <= > >= in not in`, logic `and or not`
 * - Indented blocks (`if`/`elif`/`else`, `for x in range(...)`, `while`, `def fn(...):`, `return`, `break`, `continue`)
 * - Built-ins: `print`, `len`, `str`, `int`, `float`, `range`, `sleep`, `lower`, `upper`, `strip`, `contains`
 * - Real PRIYA APIs: `open_app`, `tap`, `type_text`, `scroll`, `back`, `home`, `recents`, `read_screen`,
 *   `read_notifications`, `search_web`, `fetch_url`, `open_url`, `reply_message`, `send_message`, `battery`, `torch`, `speak`
 */
class PythonAutomationEngine(
    private val bridge: PriyaPythonHostBridge? = null,
    private val allowConsequentialActions: Boolean = false
) {
    companion object {
        private const val MAX_STATEMENTS = 2500
        private const val MAX_RUNTIME_MS = 25_000L

        val PRESETS = listOf(
            PythonAutomationPreset(
                id = "morning_status_digest",
                title = "Phone & Notification Check",
                description = "Checks battery level, unread messages, and speaks a morning status summary.",
                script = """
bat = battery()
notif = read_notifications()
print(f"Battery: {bat}%")
print(notif)
if bat < 25:
    print("Tip: Connect charger soon!")
speak(f"Boss, battery is {bat} percent. {notif}")
                """.trimIndent()
            ),
            PythonAutomationPreset(
                id = "web_digest_loop",
                title = "Live Web Topic Lookup",
                description = "Searches live topics in a Python loop and prints summaries.",
                script = """
topics = ["Nepal weather today", "Kathmandu gold price"]
for topic in topics:
    info = search_web(topic)
    print(f"[{topic}] -> {info}")
speak("Boss, maile live web updates nikalera display gare!")
                """.trimIndent()
            ),
            PythonAutomationPreset(
                id = "youtube_music_routine",
                title = "YouTube Song Routine",
                description = "Opens YouTube, searches a song, and selects the top result via Accessibility.",
                script = """
open_app("YouTube")
sleep(1.2)
type_text("Arijit Singh Kesariya", True)
sleep(1.4)
tap("first")
speak("YouTube ma song play gardai chhu Boss!")
                """.trimIndent()
            ),
            PythonAutomationPreset(
                id = "screen_inspect_scroll",
                title = "Auto Screen Scan + Scroll",
                description = "Reads the active screen, scrolls once, and inspects newly visible text.",
                script = """
first_view = read_screen()
print("View 1:", first_view)
scroll("down")
sleep(0.5)
second_view = read_screen()
print("View 2:", second_view)
                """.trimIndent()
            )
        )
    }

    private class BreakSignal : RuntimeException()
    private class ContinueSignal : RuntimeException()
    private class ReturnSignal(val value: Any?) : RuntimeException()
    private class ConfirmationPendingException(val prompt: String) : RuntimeException(prompt)

    private data class PyFunction(
        val params: List<Pair<String, Expr?>>,
        val body: List<Stmt>,
        val closureEnv: MutableMap<String, Any?>
    )

    suspend fun execute(script: String): PythonExecutionResult {
        val startMs = System.currentTimeMillis()
        val outputLines = mutableListOf<String>()
        var stepCounter = 0

        fun checkBudget() {
            stepCounter++
            if (stepCounter > MAX_STATEMENTS) {
                throw IllegalStateException("Script exceeded max step budget ($MAX_STATEMENTS steps).")
            }
            if (System.currentTimeMillis() - startMs > MAX_RUNTIME_MS) {
                throw IllegalStateException("Script exceeded max runtime (${MAX_RUNTIME_MS / 1000}s).")
            }
        }

        val tokens = try {
            tokenize(script)
        } catch (e: Exception) {
            return PythonExecutionResult(
                success = false,
                outputLines = outputLines,
                error = e.message ?: "Syntax error",
                executionTimeMs = System.currentTimeMillis() - startMs
            )
        }

        val statements = try {
            Parser(tokens).parseProgram()
        } catch (e: Exception) {
            return PythonExecutionResult(
                success = false,
                outputLines = outputLines,
                error = e.message ?: "Parse error",
                executionTimeMs = System.currentTimeMillis() - startMs
            )
        }

        val globalEnv = mutableMapOf<String, Any?>(
            "True" to true,
            "False" to false,
            "None" to null
        )

        val functions = mutableMapOf<String, PyFunction>()

        suspend fun callBuiltinOrUserFn(
            name: String,
            args: List<Any?>,
            kwargs: Map<String, Any?>
        ): Any? {
            checkBudget()
            val userFn = functions[name]
            if (userFn != null) {
                val localEnv = userFn.closureEnv.toMutableMap()
                userFn.params.forEachIndexed { idx, (pName, defaultExpr) ->
                    localEnv[pName] = when {
                        idx < args.size -> args[idx]
                        kwargs.containsKey(pName) -> kwargs[pName]
                        defaultExpr != null -> evalExpr(defaultExpr, localEnv, ::callBuiltinOrUserFn)
                        else -> throw IllegalArgumentException("Missing argument '$pName' for $name()")
                    }
                }
                try {
                    execBlock(userFn.body, localEnv, functions, ::checkBudget, ::callBuiltinOrUserFn)
                } catch (ret: ReturnSignal) {
                    return ret.value
                }
                return null
            }

            return when (name) {
                "print" -> {
                    val line = args.joinToString(" ") { pyStr(it) }
                    outputLines.add(line)
                    null
                }
                "len" -> {
                    val v = args.firstOrNull()
                    when (v) {
                        is String -> v.length
                        is List<*> -> v.size
                        is Map<*, *> -> v.size
                        else -> 0
                    }
                }
                "str" -> pyStr(args.firstOrNull())
                "int" -> when (val v = args.firstOrNull()) {
                    is Number -> v.toInt()
                    is String -> v.trim().toIntOrNull() ?: 0
                    is Boolean -> if (v) 1 else 0
                    else -> 0
                }
                "float" -> when (val v = args.firstOrNull()) {
                    is Number -> v.toDouble()
                    is String -> v.trim().toDoubleOrNull() ?: 0.0
                    else -> 0.0
                }
                "bool" -> isTruthy(args.firstOrNull())
                "list" -> when (val v = args.firstOrNull()) {
                    is List<*> -> v.toMutableList()
                    is String -> v.map { it.toString() }.toMutableList()
                    else -> mutableListOf<Any?>()
                }
                "range" -> {
                    val nums = args.map { (it as? Number)?.toInt() ?: 0 }
                    val (start, stop, step) = when (nums.size) {
                        1 -> Triple(0, nums[0], 1)
                        2 -> Triple(nums[0], nums[1], 1)
                        3 -> Triple(nums[0], nums[1], nums[2].takeIf { it != 0 } ?: 1)
                        else -> Triple(0, 0, 1)
                    }
                    val list = mutableListOf<Any?>()
                    if (step > 0) {
                        var i = start
                        while (i < stop && list.size < 500) {
                            list.add(i)
                            i += step
                        }
                    } else if (step < 0) {
                        var i = start
                        while (i > stop && list.size < 500) {
                            list.add(i)
                            i += step
                        }
                    }
                    list
                }
                "sleep" -> {
                    val sec = (args.firstOrNull() as? Number)?.toDouble() ?: 0.2
                    val ms = (sec * 1000.0).toLong().coerceIn(0L, 4000L)
                    delay(ms)
                    null
                }
                "lower" -> pyStr(args.firstOrNull()).lowercase()
                "upper" -> pyStr(args.firstOrNull()).uppercase()
                "strip" -> pyStr(args.firstOrNull()).trim()
                "split" -> {
                    val s = pyStr(args.firstOrNull())
                    val sep = args.getOrNull(1)?.let(::pyStr)
                    if (sep.isNullOrEmpty()) s.trim().split(Regex("\\s+")).toMutableList()
                    else s.split(sep).toMutableList()
                }
                "contains" -> {
                    val hay = args.getOrNull(0)
                    val needle = args.getOrNull(1)
                    when (hay) {
                        is String -> hay.contains(pyStr(needle), ignoreCase = true)
                        is List<*> -> hay.contains(needle)
                        is Map<*, *> -> hay.containsKey(needle)
                        else -> false
                    }
                }
                // --- Bound PRIYA Android & Browser Automation APIs ---
                "open_app" -> bridge?.openApp(pyStr(args.firstOrNull())) ?: "Opened ${pyStr(args.firstOrNull())}"
                "tap" -> bridge?.tap(pyStr(args.firstOrNull())) ?: false
                "type_text" -> {
                    val txt = pyStr(args.getOrNull(0))
                    val submit = isTruthy(args.getOrNull(1) ?: kwargs["submit"] ?: false)
                    bridge?.typeText(txt, submit) ?: false
                }
                "scroll" -> bridge?.scroll(pyStr(args.firstOrNull() ?: "down")) ?: false
                "back" -> bridge?.back() ?: false
                "home" -> bridge?.home() ?: false
                "recents" -> bridge?.recents() ?: false
                "read_screen" -> bridge?.readScreen() ?: ""
                "read_notifications" -> bridge?.readNotifications() ?: ""
                "search_web" -> bridge?.searchWeb(pyStr(args.firstOrNull())) ?: ""
                "fetch_url" -> bridge?.fetchUrl(pyStr(args.firstOrNull())) ?: ""
                "open_url" -> bridge?.openUrl(pyStr(args.firstOrNull())) ?: false
                "battery" -> bridge?.getBatteryPercent() ?: 100
                "torch" -> bridge?.setTorch(isTruthy(args.firstOrNull() ?: true)) ?: false
                "speak" -> {
                    val msg = pyStr(args.firstOrNull())
                    bridge?.onSpeak(msg)
                    msg
                }
                "reply_message" -> {
                    val msg = pyStr(args.getOrNull(0) ?: kwargs["message"])
                    val app = pyStr(args.getOrNull(1) ?: kwargs["app"])
                    val sender = pyStr(args.getOrNull(2) ?: kwargs["sender"])
                    if (!allowConsequentialActions) {
                        throw ConfirmationPendingException("Python script wants to reply '$msg'${if (sender.isNotBlank()) " to $sender" else ""}. Confirm sending?")
                    }
                    bridge?.replyMessage(msg, app, sender) ?: "Replied: $msg"
                }
                "send_message" -> {
                    val platform = pyStr(args.getOrNull(0) ?: kwargs["platform"] ?: "whatsapp")
                    val recipient = pyStr(args.getOrNull(1) ?: kwargs["recipient"])
                    val msg = pyStr(args.getOrNull(2) ?: kwargs["message"])
                    if (!allowConsequentialActions) {
                        throw ConfirmationPendingException("Python script wants to send $platform message to $recipient: \"$msg\". Confirm sending?")
                    }
                    bridge?.sendMessage(platform, recipient, msg) ?: "Sent to $recipient"
                }
                else -> throw IllegalArgumentException("Unknown Python function '$name'")
            }
        }

        return try {
            var lastVal: Any? = null
            for (stmt in statements) {
                lastVal = execStmt(stmt, globalEnv, functions, ::checkBudget, ::callBuiltinOrUserFn)
            }
            PythonExecutionResult(
                success = true,
                outputLines = outputLines,
                returnValue = lastVal?.let(::pyStr),
                executionTimeMs = System.currentTimeMillis() - startMs
            )
        } catch (conf: ConfirmationPendingException) {
            PythonExecutionResult(
                success = false,
                outputLines = outputLines,
                requiresConfirmation = true,
                confirmationPrompt = conf.prompt,
                executionTimeMs = System.currentTimeMillis() - startMs
            )
        } catch (e: Exception) {
            PythonExecutionResult(
                success = false,
                outputLines = outputLines,
                error = e.message ?: "Runtime error",
                executionTimeMs = System.currentTimeMillis() - startMs
            )
        }
    }

    // ==================== LEXER ====================

    private enum class TokType {
        IDENT, NUMBER, STRING, FSTRING,
        OP, LPAREN, RPAREN, LBRACK, RBRACK, LBRACE, RBRACE,
        COMMA, COLON, ASSIGN, AUG_ASSIGN, DOT,
        NEWLINE, INDENT, DEDENT, EOF
    }

    private data class Token(val type: TokType, val text: String, val line: Int)

    private fun tokenize(source: String): List<Token> {
        val tokens = mutableListOf<Token>()
        val indentStack = mutableListOf(0)
        val rawLines = source.replace("\r\n", "\n").split("\n")

        rawLines.forEachIndexed { lineIdx, rawLine ->
            val lineNum = lineIdx + 1
            // Strip leading whitespace and ignore empty / pure comment lines
            var indent = 0
            var pos = 0
            while (pos < rawLine.length && (rawLine[pos] == ' ' || rawLine[pos] == '\t')) {
                indent += if (rawLine[pos] == '\t') 4 else 1
                pos++
            }
            if (pos >= rawLine.length || rawLine[pos] == '#') {
                return@forEachIndexed
            }

            // Indentation tracking
            val topIndent = indentStack.last()
            if (indent > topIndent) {
                indentStack.add(indent)
                tokens.add(Token(TokType.INDENT, "", lineNum))
            } else {
                while (indent < indentStack.last()) {
                    indentStack.removeAt(indentStack.lastIndex)
                    tokens.add(Token(TokType.DEDENT, "", lineNum))
                }
                if (indent != indentStack.last()) {
                    throw IllegalArgumentException("IndentationError at line $lineNum")
                }
            }

            // Tokenize rest of line
            while (pos < rawLine.length) {
                val ch = rawLine[pos]
                when {
                    ch == ' ' || ch == '\t' -> pos++
                    ch == '#' -> break
                    (ch == 'f' || ch == 'F') && pos + 1 < rawLine.length && (rawLine[pos + 1] == '"' || rawLine[pos + 1] == '\'') -> {
                        val quote = rawLine[pos + 1]
                        pos += 2
                        val sb = StringBuilder()
                        while (pos < rawLine.length && rawLine[pos] != quote) {
                            if (rawLine[pos] == '\\' && pos + 1 < rawLine.length) {
                                sb.append(unescape(rawLine[pos + 1]))
                                pos += 2
                            } else {
                                sb.append(rawLine[pos])
                                pos++
                            }
                        }
                        if (pos >= rawLine.length) throw IllegalArgumentException("Unterminated f-string at line $lineNum")
                        pos++
                        tokens.add(Token(TokType.FSTRING, sb.toString(), lineNum))
                    }
                    ch == '"' || ch == '\'' -> {
                        val quote = ch
                        pos++
                        val sb = StringBuilder()
                        while (pos < rawLine.length && rawLine[pos] != quote) {
                            if (rawLine[pos] == '\\' && pos + 1 < rawLine.length) {
                                sb.append(unescape(rawLine[pos + 1]))
                                pos += 2
                            } else {
                                sb.append(rawLine[pos])
                                pos++
                            }
                        }
                        if (pos >= rawLine.length) throw IllegalArgumentException("Unterminated string at line $lineNum")
                        pos++
                        tokens.add(Token(TokType.STRING, sb.toString(), lineNum))
                    }
                    ch.isDigit() -> {
                        val start = pos
                        while (pos < rawLine.length && (rawLine[pos].isDigit() || rawLine[pos] == '.')) pos++
                        tokens.add(Token(TokType.NUMBER, rawLine.substring(start, pos), lineNum))
                    }
                    ch.isLetter() || ch == '_' -> {
                        val start = pos
                        while (pos < rawLine.length && (rawLine[pos].isLetterOrDigit() || rawLine[pos] == '_')) pos++
                        tokens.add(Token(TokType.IDENT, rawLine.substring(start, pos), lineNum))
                    }
                    pos + 1 < rawLine.length && rawLine.substring(pos, pos + 2) in listOf("==", "!=", "<=", ">=", "//", "+=", "-=", "*=") -> {
                        val two = rawLine.substring(pos, pos + 2)
                        val type = if (two in listOf("+=", "-=", "*=")) TokType.AUG_ASSIGN else TokType.OP
                        tokens.add(Token(type, two, lineNum))
                        pos += 2
                    }
                    ch == '=' -> {
                        tokens.add(Token(TokType.ASSIGN, "=", lineNum))
                        pos++
                    }
                    ch in charArrayOf('+', '-', '*', '/', '%', '<', '>') -> {
                        tokens.add(Token(TokType.OP, ch.toString(), lineNum))
                        pos++
                    }
                    ch == '(' -> { tokens.add(Token(TokType.LPAREN, "(", lineNum)); pos++ }
                    ch == ')' -> { tokens.add(Token(TokType.RPAREN, ")", lineNum)); pos++ }
                    ch == '[' -> { tokens.add(Token(TokType.LBRACK, "[", lineNum)); pos++ }
                    ch == ']' -> { tokens.add(Token(TokType.RBRACK, "]", lineNum)); pos++ }
                    ch == '{' -> { tokens.add(Token(TokType.LBRACE, "{", lineNum)); pos++ }
                    ch == '}' -> { tokens.add(Token(TokType.RBRACE, "}", lineNum)); pos++ }
                    ch == ',' -> { tokens.add(Token(TokType.COMMA, ",", lineNum)); pos++ }
                    ch == ':' -> { tokens.add(Token(TokType.COLON, ":", lineNum)); pos++ }
                    ch == '.' -> { tokens.add(Token(TokType.DOT, ".", lineNum)); pos++ }
                    else -> throw IllegalArgumentException("Unexpected character '$ch' at line $lineNum")
                }
            }
            tokens.add(Token(TokType.NEWLINE, "\n", lineNum))
        }

        while (indentStack.size > 1) {
            indentStack.removeAt(indentStack.lastIndex)
            tokens.add(Token(TokType.DEDENT, "", rawLines.size))
        }
        tokens.add(Token(TokType.EOF, "", rawLines.size + 1))
        return tokens
    }

    private fun unescape(c: Char): Char = when (c) {
        'n' -> '\n'
        't' -> '\t'
        'r' -> '\r'
        else -> c
    }

    // ==================== AST & PARSER ====================

    private sealed class Stmt
    private data class ExprStmt(val expr: Expr) : Stmt()
    private data class AssignStmt(val name: String, val value: Expr) : Stmt()
    private data class AugAssignStmt(val name: String, val op: String, val value: Expr) : Stmt()
    private data class IfStmt(val branches: List<Pair<Expr, List<Stmt>>>, val elseBody: List<Stmt>?) : Stmt()
    private data class ForStmt(val varName: String, val iterable: Expr, val body: List<Stmt>) : Stmt()
    private data class WhileStmt(val cond: Expr, val body: List<Stmt>) : Stmt()
    private data class DefStmt(val name: String, val params: List<Pair<String, Expr?>>, val body: List<Stmt>) : Stmt()
    private data class ReturnStmt(val value: Expr?) : Stmt()
    private object BreakStmt : Stmt()
    private object ContinueStmt : Stmt()
    private object PassStmt : Stmt()

    private sealed class Expr
    private data class LiteralExpr(val value: Any?) : Expr()
    private data class FStringExpr(val template: String) : Expr()
    private data class VarExpr(val name: String) : Expr()
    private data class ListExpr(val items: List<Expr>) : Expr()
    private data class DictExpr(val entries: List<Pair<Expr, Expr>>) : Expr()
    private data class UnaryExpr(val op: String, val expr: Expr) : Expr()
    private data class BinaryExpr(val left: Expr, val op: String, val right: Expr) : Expr()
    private data class CallExpr(val name: String, val posArgs: List<Expr>, val kwArgs: Map<String, Expr>) : Expr()
    private data class MethodCallExpr(val target: Expr, val method: String, val args: List<Expr>) : Expr()
    private data class IndexExpr(val target: Expr, val index: Expr) : Expr()

    private class Parser(private val tokens: List<Token>) {
        private var idx = 0

        private fun peek(offset: Int = 0): Token = tokens.getOrElse(idx + offset) { tokens.last() }
        private fun advance(): Token = tokens[idx++].also { }
        private fun match(type: TokType, text: String? = null): Boolean {
            val t = peek()
            if (t.type != type) return false
            if (text != null && t.text != text) return false
            idx++
            return true
        }
        private fun expect(type: TokType, text: String? = null): Token {
            val t = peek()
            if (t.type != type || (text != null && t.text != text)) {
                throw IllegalArgumentException("SyntaxError at line ${t.line}: expected $type ${text ?: ""}, found '${t.text}'")
            }
            return advance()
        }

        fun parseProgram(): List<Stmt> {
            val list = mutableListOf<Stmt>()
            while (peek().type != TokType.EOF) {
                while (match(TokType.NEWLINE)) {}
                if (peek().type == TokType.EOF) break
                list.add(parseStmt())
            }
            return list
        }

        private fun parseBlock(): List<Stmt> {
            expect(TokType.COLON)
            expect(TokType.NEWLINE)
            expect(TokType.INDENT)
            val list = mutableListOf<Stmt>()
            while (peek().type != TokType.DEDENT && peek().type != TokType.EOF) {
                if (match(TokType.NEWLINE)) continue
                list.add(parseStmt())
            }
            if (peek().type == TokType.DEDENT) advance()
            return list
        }

        private fun parseStmt(): Stmt {
            val t = peek()
            if (t.type == TokType.IDENT) {
                when (t.text) {
                    "if" -> {
                        advance()
                        val branches = mutableListOf<Pair<Expr, List<Stmt>>>()
                        val cond = parseExpr()
                        branches.add(cond to parseBlock())
                        while (peek().type == TokType.IDENT && peek().text == "elif") {
                            advance()
                            val ec = parseExpr()
                            branches.add(ec to parseBlock())
                        }
                        val elseBody = if (peek().type == TokType.IDENT && peek().text == "else") {
                            advance()
                            parseBlock()
                        } else null
                        return IfStmt(branches, elseBody)
                    }
                    "for" -> {
                        advance()
                        val varName = expect(TokType.IDENT).text
                        expect(TokType.IDENT, "in")
                        val iter = parseExpr()
                        return ForStmt(varName, iter, parseBlock())
                    }
                    "while" -> {
                        advance()
                        val cond = parseExpr()
                        return WhileStmt(cond, parseBlock())
                    }
                    "def" -> {
                        advance()
                        val fnName = expect(TokType.IDENT).text
                        expect(TokType.LPAREN)
                        val params = mutableListOf<Pair<String, Expr?>>()
                        while (peek().type != TokType.RPAREN) {
                            val pName = expect(TokType.IDENT).text
                            val defVal = if (match(TokType.ASSIGN)) parseExpr() else null
                            params.add(pName to defVal)
                            if (!match(TokType.COMMA)) break
                        }
                        expect(TokType.RPAREN)
                        return DefStmt(fnName, params, parseBlock())
                    }
                    "return" -> {
                        advance()
                        val valExpr = if (peek().type != TokType.NEWLINE && peek().type != TokType.EOF) parseExpr() else null
                        if (peek().type == TokType.NEWLINE) advance()
                        return ReturnStmt(valExpr)
                    }
                    "break" -> {
                        advance()
                        if (peek().type == TokType.NEWLINE) advance()
                        return BreakStmt
                    }
                    "continue" -> {
                        advance()
                        if (peek().type == TokType.NEWLINE) advance()
                        return ContinueStmt
                    }
                    "pass" -> {
                        advance()
                        if (peek().type == TokType.NEWLINE) advance()
                        return PassStmt
                    }
                }
            }

            if (t.type == TokType.IDENT && peek(1).type == TokType.ASSIGN) {
                val varName = advance().text
                advance()
                val valExpr = parseExpr()
                if (peek().type == TokType.NEWLINE) advance()
                return AssignStmt(varName, valExpr)
            }
            if (t.type == TokType.IDENT && peek(1).type == TokType.AUG_ASSIGN) {
                val varName = advance().text
                val op = advance().text
                val valExpr = parseExpr()
                if (peek().type == TokType.NEWLINE) advance()
                return AugAssignStmt(varName, op, valExpr)
            }

            val expr = parseExpr()
            if (peek().type == TokType.NEWLINE) advance()
            return ExprStmt(expr)
        }

        private fun parseExpr(): Expr = parseOr()

        private fun parseOr(): Expr {
            var left = parseAnd()
            while (peek().type == TokType.IDENT && peek().text == "or") {
                advance()
                left = BinaryExpr(left, "or", parseAnd())
            }
            return left
        }

        private fun parseAnd(): Expr {
            var left = parseNot()
            while (peek().type == TokType.IDENT && peek().text == "and") {
                advance()
                left = BinaryExpr(left, "and", parseNot())
            }
            return left
        }

        private fun parseNot(): Expr {
            if (peek().type == TokType.IDENT && peek().text == "not") {
                advance()
                return UnaryExpr("not", parseNot())
            }
            return parseComparison()
        }

        private fun parseComparison(): Expr {
            var left = parseAdd()
            while (true) {
                val t = peek()
                when {
                    t.type == TokType.OP && t.text in listOf("==", "!=", "<", "<=", ">", ">=") -> {
                        advance()
                        left = BinaryExpr(left, t.text, parseAdd())
                    }
                    t.type == TokType.IDENT && t.text == "in" -> {
                        advance()
                        left = BinaryExpr(left, "in", parseAdd())
                    }
                    t.type == TokType.IDENT && t.text == "not" && peek(1).type == TokType.IDENT && peek(1).text == "in" -> {
                        advance(); advance()
                        left = BinaryExpr(left, "not in", parseAdd())
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseAdd(): Expr {
            var left = parseMul()
            while (peek().type == TokType.OP && peek().text in listOf("+", "-")) {
                val op = advance().text
                left = BinaryExpr(left, op, parseMul())
            }
            return left
        }

        private fun parseMul(): Expr {
            var left = parseUnary()
            while (peek().type == TokType.OP && peek().text in listOf("*", "/", "//", "%")) {
                val op = advance().text
                left = BinaryExpr(left, op, parseUnary())
            }
            return left
        }

        private fun parseUnary(): Expr {
            if (peek().type == TokType.OP && peek().text == "-") {
                advance()
                return UnaryExpr("-", parseUnary())
            }
            return parsePostfix()
        }

        private fun parsePostfix(): Expr {
            var expr = parsePrimary()
            while (true) {
                when {
                    match(TokType.DOT) -> {
                        val member = expect(TokType.IDENT).text
                        expect(TokType.LPAREN)
                        val args = mutableListOf<Expr>()
                        while (peek().type != TokType.RPAREN) {
                            args.add(parseExpr())
                            if (!match(TokType.COMMA)) break
                        }
                        expect(TokType.RPAREN)
                        expr = MethodCallExpr(expr, member, args)
                    }
                    match(TokType.LBRACK) -> {
                        val idxExpr = parseExpr()
                        expect(TokType.RBRACK)
                        expr = IndexExpr(expr, idxExpr)
                    }
                    else -> break
                }
            }
            return expr
        }

        private fun parsePrimary(): Expr {
            val t = peek()
            return when (t.type) {
                TokType.NUMBER -> {
                    advance()
                    val num: Any = if (t.text.contains('.')) t.text.toDouble() else t.text.toInt()
                    LiteralExpr(num)
                }
                TokType.STRING -> {
                    advance()
                    LiteralExpr(t.text)
                }
                TokType.FSTRING -> {
                    advance()
                    FStringExpr(t.text)
                }
                TokType.IDENT -> {
                    advance()
                    if (match(TokType.LPAREN)) {
                        val posArgs = mutableListOf<Expr>()
                        val kwArgs = mutableMapOf<String, Expr>()
                        while (peek().type != TokType.RPAREN) {
                            if (peek().type == TokType.IDENT && peek(1).type == TokType.ASSIGN) {
                                val k = advance().text
                                advance()
                                kwArgs[k] = parseExpr()
                            } else {
                                posArgs.add(parseExpr())
                            }
                            if (!match(TokType.COMMA)) break
                        }
                        expect(TokType.RPAREN)
                        CallExpr(t.text, posArgs, kwArgs)
                    } else {
                        VarExpr(t.text)
                    }
                }
                TokType.LPAREN -> {
                    advance()
                    val inner = parseExpr()
                    expect(TokType.RPAREN)
                    inner
                }
                TokType.LBRACK -> {
                    advance()
                    val items = mutableListOf<Expr>()
                    while (peek().type != TokType.RBRACK) {
                        items.add(parseExpr())
                        if (!match(TokType.COMMA)) break
                    }
                    expect(TokType.RBRACK)
                    ListExpr(items)
                }
                TokType.LBRACE -> {
                    advance()
                    val entries = mutableListOf<Pair<Expr, Expr>>()
                    while (peek().type != TokType.RBRACE) {
                        val k = parseExpr()
                        expect(TokType.COLON)
                        val v = parseExpr()
                        entries.add(k to v)
                        if (!match(TokType.COMMA)) break
                    }
                    expect(TokType.RBRACE)
                    DictExpr(entries)
                }
                else -> throw IllegalArgumentException("SyntaxError near '${t.text}' at line ${t.line}")
            }
        }
    }

    // ==================== EVALUATOR ====================

    private suspend fun execBlock(
        stmts: List<Stmt>,
        env: MutableMap<String, Any?>,
        functions: MutableMap<String, PyFunction>,
        checkBudget: () -> Unit,
        callFn: suspend (String, List<Any?>, Map<String, Any?>) -> Any?
    ): Any? {
        var last: Any? = null
        for (stmt in stmts) {
            last = execStmt(stmt, env, functions, checkBudget, callFn)
        }
        return last
    }

    private suspend fun execStmt(
        stmt: Stmt,
        env: MutableMap<String, Any?>,
        functions: MutableMap<String, PyFunction>,
        checkBudget: () -> Unit,
        callFn: suspend (String, List<Any?>, Map<String, Any?>) -> Any?
    ): Any? {
        checkBudget()
        return when (stmt) {
            is ExprStmt -> evalExpr(stmt.expr, env, callFn)
            is AssignStmt -> {
                val v = evalExpr(stmt.value, env, callFn)
                env[stmt.name] = v
                v
            }
            is AugAssignStmt -> {
                val curr = env[stmt.name]
                val rhs = evalExpr(stmt.value, env, callFn)
                val updated = when (stmt.op) {
                    "+=" -> applyAdd(curr, rhs)
                    "-=" -> applySub(curr, rhs)
                    "*=" -> applyMul(curr, rhs)
                    else -> rhs
                }
                env[stmt.name] = updated
                updated
            }
            is IfStmt -> {
                for ((cond, body) in stmt.branches) {
                    if (isTruthy(evalExpr(cond, env, callFn))) {
                        return execBlock(body, env, functions, checkBudget, callFn)
                    }
                }
                stmt.elseBody?.let { execBlock(it, env, functions, checkBudget, callFn) }
            }
            is ForStmt -> {
                val iter = evalExpr(stmt.iterable, env, callFn)
                val items: List<Any?> = when (iter) {
                    is List<*> -> iter
                    is String -> iter.map { it.toString() }
                    is Map<*, *> -> iter.keys.toList()
                    else -> emptyList()
                }
                for (item in items) {
                    env[stmt.varName] = item
                    try {
                        execBlock(stmt.body, env, functions, checkBudget, callFn)
                    } catch (_: ContinueSignal) {
                        continue
                    } catch (_: BreakSignal) {
                        break
                    }
                }
                null
            }
            is WhileStmt -> {
                while (isTruthy(evalExpr(stmt.cond, env, callFn))) {
                    checkBudget()
                    try {
                        execBlock(stmt.body, env, functions, checkBudget, callFn)
                    } catch (_: ContinueSignal) {
                        continue
                    } catch (_: BreakSignal) {
                        break
                    }
                }
                null
            }
            is DefStmt -> {
                functions[stmt.name] = PyFunction(stmt.params, stmt.body, env)
                null
            }
            is ReturnStmt -> {
                val v = stmt.value?.let { evalExpr(it, env, callFn) }
                throw ReturnSignal(v)
            }
            BreakStmt -> throw BreakSignal()
            ContinueStmt -> throw ContinueSignal()
            PassStmt -> null
        }
    }

    private suspend fun evalExpr(
        expr: Expr,
        env: MutableMap<String, Any?>,
        callFn: suspend (String, List<Any?>, Map<String, Any?>) -> Any?
    ): Any? {
        return when (expr) {
            is LiteralExpr -> expr.value
            is FStringExpr -> interpolateFString(expr.template, env, callFn)
            is VarExpr -> if (env.containsKey(expr.name)) env[expr.name]
            else throw IllegalArgumentException("NameError: name '${expr.name}' is not defined")
            is ListExpr -> expr.items.map { evalExpr(it, env, callFn) }.toMutableList()
            is DictExpr -> {
                val m = linkedMapOf<Any?, Any?>()
                for ((k, v) in expr.entries) {
                    m[evalExpr(k, env, callFn)] = evalExpr(v, env, callFn)
                }
                m
            }
            is UnaryExpr -> {
                val v = evalExpr(expr.expr, env, callFn)
                when (expr.op) {
                    "not" -> !isTruthy(v)
                    "-" -> if (v is Double) -v else -((v as? Number)?.toInt() ?: 0)
                    else -> v
                }
            }
            is BinaryExpr -> {
                if (expr.op == "and") {
                    val l = evalExpr(expr.left, env, callFn)
                    if (!isTruthy(l)) l else evalExpr(expr.right, env, callFn)
                } else if (expr.op == "or") {
                    val l = evalExpr(expr.left, env, callFn)
                    if (isTruthy(l)) l else evalExpr(expr.right, env, callFn)
                } else {
                    val l = evalExpr(expr.left, env, callFn)
                    val r = evalExpr(expr.right, env, callFn)
                    when (expr.op) {
                        "+" -> applyAdd(l, r)
                        "-" -> applySub(l, r)
                        "*" -> applyMul(l, r)
                        "/" -> (l as Number).toDouble() / (r as Number).toDouble()
                        "//" -> (l as Number).toInt() / (r as Number).toInt()
                        "%" -> (l as Number).toInt() % (r as Number).toInt()
                        "==" -> l == r || (l is Number && r is Number && l.toDouble() == r.toDouble())
                        "!=" -> !(l == r || (l is Number && r is Number && l.toDouble() == r.toDouble()))
                        "<" -> compareNumsOrStrs(l, r) < 0
                        "<=" -> compareNumsOrStrs(l, r) <= 0
                        ">" -> compareNumsOrStrs(l, r) > 0
                        ">=" -> compareNumsOrStrs(l, r) >= 0
                        "in" -> containsCheck(r, l)
                        "not in" -> !containsCheck(r, l)
                        else -> null
                    }
                }
            }
            is CallExpr -> {
                val pArgs = expr.posArgs.map { evalExpr(it, env, callFn) }
                val kArgs = expr.kwArgs.mapValues { evalExpr(it.value, env, callFn) }
                callFn(expr.name, pArgs, kArgs)
            }
            is MethodCallExpr -> {
                val obj = evalExpr(expr.target, env, callFn)
                val args = expr.args.map { evalExpr(it, env, callFn) }
                evalMethodCall(obj, expr.method, args)
            }
            is IndexExpr -> {
                val obj = evalExpr(expr.target, env, callFn)
                val key = evalExpr(expr.index, env, callFn)
                when (obj) {
                    is List<*> -> {
                        val i = (key as Number).toInt()
                        val realIdx = if (i < 0) obj.size + i else i
                        obj.getOrNull(realIdx)
                    }
                    is Map<*, *> -> obj[key]
                    is String -> {
                        val i = (key as Number).toInt()
                        val realIdx = if (i < 0) obj.length + i else i
                        obj.getOrNull(realIdx)?.toString()
                    }
                    else -> null
                }
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun evalMethodCall(obj: Any?, method: String, args: List<Any?>): Any? {
        return when (obj) {
            is String -> when (method) {
                "lower" -> obj.lowercase()
                "upper" -> obj.uppercase()
                "strip" -> obj.trim()
                "split" -> {
                    val sep = args.firstOrNull()?.let(::pyStr)
                    if (sep.isNullOrEmpty()) obj.trim().split(Regex("\\s+")).toMutableList()
                    else obj.split(sep).toMutableList()
                }
                "replace" -> obj.replace(pyStr(args.getOrNull(0)), pyStr(args.getOrNull(1)))
                else -> obj
            }
            is MutableList<*> -> when (method) {
                "append" -> {
                    (obj as MutableList<Any?>).add(args.firstOrNull())
                    null
                }
                "join" -> obj.joinToString("")
                else -> null
            }
            else -> null
        }
    }

    private suspend fun interpolateFString(
        template: String,
        env: MutableMap<String, Any?>,
        callFn: suspend (String, List<Any?>, Map<String, Any?>) -> Any?
    ): String {
        val sb = StringBuilder()
        var i = 0
        while (i < template.length) {
            if (template[i] == '{') {
                val end = template.indexOf('}', i + 1)
                if (end > i) {
                    val innerCode = template.substring(i + 1, end).trim()
                    val expr = Parser(tokenize(innerCode)).let { p ->
                        val stmts = p.parseProgram()
                        (stmts.firstOrNull() as? ExprStmt)?.expr
                    }
                    val valResult = expr?.let { evalExpr(it, env, callFn) } ?: env[innerCode]
                    sb.append(pyStr(valResult))
                    i = end + 1
                    continue
                }
            }
            sb.append(template[i])
            i++
        }
        return sb.toString()
    }

    private fun applyAdd(l: Any?, r: Any?): Any? = when {
        l is String || r is String -> pyStr(l) + pyStr(r)
        l is List<*> && r is List<*> -> (l + r).toMutableList()
        l is Double || r is Double -> (l as Number).toDouble() + (r as Number).toDouble()
        l is Number && r is Number -> l.toInt() + r.toInt()
        else -> pyStr(l) + pyStr(r)
    }

    private fun applySub(l: Any?, r: Any?): Any? = when {
        l is Double || r is Double -> (l as Number).toDouble() - (r as Number).toDouble()
        else -> (l as Number).toInt() - (r as Number).toInt()
    }

    private fun applyMul(l: Any?, r: Any?): Any? = when {
        l is String && r is Number -> l.repeat(r.toInt().coerceIn(0, 100))
        l is Double || r is Double -> (l as Number).toDouble() * (r as Number).toDouble()
        else -> (l as Number).toInt() * (r as Number).toInt()
    }

    private fun compareNumsOrStrs(l: Any?, r: Any?): Int {
        if (l is Number && r is Number) return l.toDouble().compareTo(r.toDouble())
        return pyStr(l).compareTo(pyStr(r))
    }

    private fun containsCheck(container: Any?, item: Any?): Boolean = when (container) {
        is String -> container.contains(pyStr(item), ignoreCase = true)
        is List<*> -> container.contains(item)
        is Map<*, *> -> container.containsKey(item)
        else -> false
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Number -> v.toDouble() != 0.0
        is String -> v.isNotEmpty()
        is Collection<*> -> v.isNotEmpty()
        is Map<*, *> -> v.isNotEmpty()
        else -> true
    }

    private fun pyStr(v: Any?): String = when (v) {
        null -> ""
        is Boolean -> if (v) "True" else "False"
        is Double -> if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()
        else -> v.toString()
    }
}
