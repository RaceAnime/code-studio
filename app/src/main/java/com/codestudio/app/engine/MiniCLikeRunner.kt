package com.codestudio.app.engine

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Lightweight 100% offline interpreter for core C, C++, and Java programs.
 * Covers variables, arrays, arithmetic/logic/ternary, if/else, for/while/do-while,
 * break/continue, functions/methods with recursion, printf/puts/scanf,
 * cout/cin, System.out.println/print/printf, and math.h / Math.* helpers.
 * For full native GCC/G++/OpenJDK 21 stdlib, switch to Online mode (Wandbox).
 */
object MiniCLikeRunner {

    private class ReturnSig(val value: Any?) : RuntimeException(null, null, false, false)
    private class BreakSig : RuntimeException(null, null, false, false)
    private class ContinueSig : RuntimeException(null, null, false, false)

    private data class FuncDef(
        val name: String,
        val params: List<Pair<String, String>>, // (name, type)
        val body: String
    )

    fun run(
        lang: CodeLanguage,
        code: String,
        stdin: String = "",
        onOutput: ((String) -> Unit)? = null,
        onWaitInput: (() -> String?)? = null,
        echoInput: Boolean = true
    ): CodeRunResult {
        val startMs = System.currentTimeMillis()
        var waitTotalMs = 0L
        val maxExecMs = 5000L
        var steps = 0
        val maxSteps = 260_000
        val stdout = StringBuilder()
        val tokenQueue = ArrayDeque<String>()
        stdin.trim().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }.forEach { tokenQueue.addLast(it) }

        fun emit(chunk: String) {
            if (chunk.isEmpty()) return
            stdout.append(chunk)
            onOutput?.invoke(stdout.toString())
        }

        fun tick() {
            val activeMs = (System.currentTimeMillis() - startMs) - waitTotalMs
            if (++steps > maxSteps || activeMs > maxExecMs) {
                error("Execution limit reached (possible infinite loop)")
            }
        }

        val label = when (lang) {
            CodeLanguage.C -> "Offline C (Core Subset)"
            CodeLanguage.CPP -> "Offline C++ (Core Subset)"
            else -> "Offline Java (Core Subset)"
        }

        val cleaned = stripCommentsAndPreprocessor(code, lang)
        val bodyForScan = if (lang == CodeLanguage.JAVA) unwrapJavaClass(cleaned) else cleaned
        val funcs = mutableMapOf<String, FuncDef>()
        val globals = mutableMapOf<String, Any?>()

        // Parse top-level functions & global variables
        extractTopLevel(bodyForScan, funcs, globals)

        val mainFunc = funcs["main"] ?: return CodeRunResult(
            "",
            "No main() function found.\nTip: Switch to Online mode for full compiler diagnostics.",
            System.currentTimeMillis() - startMs,
            label
        )

        var execStmtRef: (String, MutableMap<String, Any?>) -> Unit = { _, _ -> }

        fun readNextToken(asLine: Boolean = false): String {
            if (tokenQueue.isNotEmpty()) {
                return if (asLine) {
                    val line = tokenQueue.joinToString(" ")
                    tokenQueue.clear()
                    line
                } else tokenQueue.removeFirst()
            }
            if (onWaitInput != null) {
                onOutput?.invoke(stdout.toString())
                val tWait = System.currentTimeMillis()
                val entered = onWaitInput()
                waitTotalMs += (System.currentTimeMillis() - tWait)
                if (entered == null) error("Execution cancelled while waiting for input")
                // Echo user input only when the terminal hasn't already echoed it inline
                if (echoInput) emit("$entered\n")
                else stdout.append("$entered\n")
                if (asLine) return entered
                val parts = entered.trim().split(Regex("[\\s,]+")).filter { it.isNotEmpty() }
                if (parts.isEmpty()) return ""
                parts.forEach { tokenQueue.addLast(it) }
                return tokenQueue.removeFirst()
            }
            error("Missing input — enter all required values in the Terminal input bar or wait for the prompt")
        }

        fun evalExpr(raw: String, env: MutableMap<String, Any?>): Any? {
            tick()
            var s = raw.trim()
            if (s.isEmpty()) return 0L
            while (s.startsWith("(") && matchBracket(s, 0, '(', ')') == s.lastIndex) {
                s = s.substring(1, s.lastIndex).trim()
            }

            // Ternary cond ? a : b
            findTernary(s)?.let { (cond, tExpr, fExpr) ->
                return if (asBool(evalExpr(cond, env))) evalExpr(tExpr, env) else evalExpr(fExpr, env)
            }

            // Assignment inside expression (skip ==, !=, <=, >=)
            val eqIdx = findTopLevelAssign(s)
            if (eqIdx > 0) {
                val lhs = s.substring(0, eqIdx).trim()
                val rhs = evalExpr(s.substring(eqIdx + 1), env)
                assignVar(lhs, rhs, env, globals, ::evalExpr)
                return rhs
            }

            // Logical OR / AND
            splitRight(s, listOf("||"))?.let { (l, _, r) -> return asBool(evalExpr(l, env)) || asBool(evalExpr(r, env)) }
            splitRight(s, listOf("&&"))?.let { (l, _, r) -> return asBool(evalExpr(l, env)) && asBool(evalExpr(r, env)) }

            // Comparisons
            splitRight(s, listOf("==", "!=", "<=", ">=", "<", ">"))?.let { (l, op, r) ->
                val lv = evalExpr(l, env); val rv = evalExpr(r, env)
                return when (op) {
                    "==" -> valsEqual(lv, rv)
                    "!=" -> !valsEqual(lv, rv)
                    "<" -> cmpVals(lv, rv) < 0
                    "<=" -> cmpVals(lv, rv) <= 0
                    ">" -> cmpVals(lv, rv) > 0
                    ">=" -> cmpVals(lv, rv) >= 0
                    else -> false
                }
            }

            // Additive
            splitRight(s, listOf("+", "-"))?.let { (l, op, r) ->
                if (l.isNotEmpty()) {
                    val lv = evalExpr(l, env); val rv = evalExpr(r, env)
                    return if (op == "+") addVals(lv, rv) else subVals(lv, rv)
                }
            }

            // Multiplicative
            splitRight(s, listOf("*", "/", "%"))?.let { (l, op, r) ->
                val lv = evalExpr(l, env); val rv = evalExpr(r, env)
                return when (op) {
                    "*" -> mulVals(lv, rv)
                    "/" -> if (lv is Long && rv is Long) (if (rv == 0L) error("Division by zero") else lv / rv) else asDouble(lv) / asDouble(rv)
                    "%" -> asLong(lv) % asLong(rv)
                    else -> 0L
                }
            }

            // Prefix / Postfix ++ / --
            if (s.startsWith("++")) {
                val name = s.substring(2).trim()
                val next = asLong(env[name] ?: globals[name] ?: 0L) + 1L
                setVar(name, next, env, globals); return next
            }
            if (s.startsWith("--")) {
                val name = s.substring(2).trim()
                val next = asLong(env[name] ?: globals[name] ?: 0L) - 1L
                setVar(name, next, env, globals); return next
            }
            if (s.endsWith("++")) {
                val name = s.dropLast(2).trim()
                val cur = asLong(env[name] ?: globals[name] ?: 0L)
                setVar(name, cur + 1L, env, globals); return cur
            }
            if (s.endsWith("--")) {
                val name = s.dropLast(2).trim()
                val cur = asLong(env[name] ?: globals[name] ?: 0L)
                setVar(name, cur - 1L, env, globals); return cur
            }

            // Unary !, -, +, (type) cast
            if (s.startsWith("!")) return !asBool(evalExpr(s.substring(1), env))
            if (s.startsWith("-")) {
                val v = evalExpr(s.substring(1), env)
                return if (v is Long) -v else -asDouble(v)
            }
            if (s.startsWith("+")) return evalExpr(s.substring(1), env)
            if (s.startsWith("(") && s.contains(")")) {
                val close = matchBracket(s, 0, '(', ')')
                if (close > 0 && close < s.lastIndex) {
                    val cast = s.substring(1, close).trim()
                    if (cast in listOf("int", "long", "double", "float", "char")) {
                        val v = evalExpr(s.substring(close + 1), env)
                        return when (cast) {
                            "int", "long" -> asLong(v)
                            "double", "float" -> asDouble(v)
                            else -> asLong(v)
                        }
                    }
                }
            }

            // String / Char literal
            if (s.length >= 2 && s.first() == '"' && s.last() == '"' && isSingleQuotedToken(s, '"')) {
                return unescape(s.substring(1, s.lastIndex))
            }
            if (s.length >= 2 && s.first() == '\'' && s.last() == '\'' && isSingleQuotedToken(s, '\'')) {
                val chStr = unescape(s.substring(1, s.lastIndex))
                return if (lang == CodeLanguage.JAVA) chStr else (chStr.firstOrNull()?.code?.toLong() ?: 0L)
            }

            // Booleans / Null
            when (s) {
                "true" -> return true
                "false" -> return false
                "NULL", "nullptr", "null" -> return null
                "endl" -> return "\n"
                "Math.PI", "M_PI" -> return Math.PI
                "Math.E", "M_E" -> return Math.E
            }

            // Numeric literal
            s.removeSuffix("L").removeSuffix("l").toLongOrNull()?.let { return it }
            s.removeSuffix("f").removeSuffix("F").removeSuffix("d").removeSuffix("D").toDoubleOrNull()?.let { return it }

            // Array initializer {1, 2, 3}
            if (s.startsWith("{") && s.endsWith("}")) {
                val inner = s.substring(1, s.lastIndex).trim()
                if (inner.isEmpty()) return mutableListOf<Any?>()
                return splitComma(inner).map { evalExpr(it, env) }.toMutableList()
            }

            // Array indexing: arr[i]
            if (s.endsWith("]")) {
                val br = findOpeningBracket(s, '[', ']')
                if (br > 0) {
                    val name = s.substring(0, br).trim()
                    val idx = asLong(evalExpr(s.substring(br + 1, s.lastIndex), env)).toInt()
                    val obj = env[name] ?: globals[name]
                    return when (obj) {
                        is List<*> -> obj.getOrElse(idx) { 0L }
                        is String -> obj.getOrNull(idx)?.toString().orEmpty()
                        else -> 0L
                    }
                }
            }

            // Java .length / .length()
            if (s.endsWith(".length")) {
                val obj = evalExpr(s.removeSuffix(".length"), env)
                return when (obj) {
                    is List<*> -> obj.size.toLong()
                    is String -> obj.length.toLong()
                    else -> 0L
                }
            }

            // Function / method call
            if (s.endsWith(")")) {
                val paren = findOpeningBracket(s, '(', ')')
                if (paren > 0) {
                    val fnName = s.substring(0, paren).trim()
                    val argStr = s.substring(paren + 1, s.lastIndex).trim()
                    val rawArgs = if (argStr.isEmpty()) emptyList() else splitComma(argStr)

                    // Special C scanf("%d %d", &a, &b) with format-aware parsing & array targets!
                    if (fnName == "scanf" && rawArgs.isNotEmpty()) {
                        val fmt = evalExpr(rawArgs[0], env)?.toString().orEmpty()
                        val specs = Regex("%[-+0# .0-9lL]*([diufgscxX])").findAll(fmt).map { it.groupValues[1] }.toList()
                        var count = 0L
                        rawArgs.drop(1).forEachIndexed { idx, target ->
                            val cleanTarget = target.trim().removePrefix("&").trim()
                            val spec = specs.getOrNull(idx) ?: "s"
                            val tok = readNextToken(asLine = false)
                            val parsed: Any = when (spec) {
                                "d", "i", "u", "x", "X" -> tok.trim().toLongOrNull() ?: tok.trim().toDoubleOrNull()?.toLong() ?: 0L
                                "f", "g" -> tok.trim().toDoubleOrNull() ?: 0.0
                                "c" -> tok.firstOrNull()?.code?.toLong() ?: 0L
                                else -> tok.toLongOrNull() ?: tok.toDoubleOrNull() ?: tok
                            }
                            assignVar(cleanTarget, parsed, env, globals, ::evalExpr)
                            count++
                        }
                        return count
                    }

                    val args = rawArgs.map { evalExpr(it, env) }
                    when (fnName) {
                        "printf", "System.out.printf" -> {
                            emit(formatPrintf(args.firstOrNull()?.toString().orEmpty(), args.drop(1)))
                            return 0L
                        }
                        "puts", "System.out.println" -> {
                            emit((if (args.isEmpty()) "" else fmtVal(args[0])) + "\n")
                            return 0L
                        }
                        "System.out.print" -> {
                            emit(args.joinToString("") { fmtVal(it) })
                            return 0L
                        }
                        "putchar" -> {
                            val ch = args.firstOrNull()?.let { (asLong(it).toInt()).toChar() } ?: ' '
                            emit(ch.toString()); return ch.code.toLong()
                        }
                        "getchar" -> {
                            val tok = readNextToken(asLine = false)
                            return tok.firstOrNull()?.code?.toLong() ?: 0L
                        }
                        "sqrt", "Math.sqrt" -> return sqrt(asDouble(args[0]))
                        "pow", "Math.pow" -> return asDouble(args[0]).pow(asDouble(args[1]))
                        "abs", "fabs", "Math.abs" -> {
                            val v = args[0]
                            return if (v is Long) abs(v) else abs(asDouble(v))
                        }
                        "floor", "Math.floor" -> return floor(asDouble(args[0]))
                        "ceil", "Math.ceil" -> return ceil(asDouble(args[0]))
                        "round", "Math.round" -> return asDouble(args[0]).roundToLong()
                        "sin", "Math.sin" -> return sin(asDouble(args[0]))
                        "cos", "Math.cos" -> return cos(asDouble(args[0]))
                        "tan", "Math.tan" -> return tan(asDouble(args[0]))
                        "log", "Math.log" -> return ln(asDouble(args[0]))
                        "max", "Math.max" -> return if (cmpVals(args[0], args[1]) >= 0) args[0] else args[1]
                        "min", "Math.min" -> return if (cmpVals(args[0], args[1]) <= 0) args[0] else args[1]
                        "strlen" -> return args.firstOrNull()?.toString()?.length?.toLong() ?: 0L
                    }
                    if (fnName.endsWith(".length")) {
                        val obj = evalExpr(fnName.removeSuffix(".length"), env)
                        return if (obj is String) obj.length.toLong() else (obj as? List<*>)?.size?.toLong() ?: 0L
                    }
                    if (fnName.endsWith(".nextInt") || fnName.endsWith(".nextLong")) {
                        return readNextToken().toLongOrNull() ?: 0L
                    }
                    if (fnName.endsWith(".nextDouble")) {
                        return readNextToken().toDoubleOrNull() ?: 0.0
                    }
                    if (fnName.endsWith(".next")) {
                        return readNextToken(asLine = false)
                    }
                    if (fnName.endsWith(".nextLine")) {
                        return readNextToken(asLine = true)
                    }

                    val targetFn = funcs[fnName] ?: funcs[fnName.substringAfterLast('.')]
                    if (targetFn != null) {
                        val callEnv = mutableMapOf<String, Any?>()
                        targetFn.params.forEachIndexed { idx, (pName, _) ->
                            callEnv[pName] = args.getOrNull(idx) ?: 0L
                        }
                        return try {
                            execStmtRef(targetFn.body, callEnv)
                            null
                        } catch (r: ReturnSig) { r.value }
                    }
                    error("Unknown function '$fnName' — switch to Online mode for full standard library!")
                }
            }

            if (isIdent(s)) {
                if (env.containsKey(s)) return env[s]
                if (globals.containsKey(s)) return globals[s]
                return 0L
            }
            error("Cannot evaluate '$s' — switch to Online mode for full compiler support!")
        }

        fun execStmt(block: String, env: MutableMap<String, Any?>) {
            val stmts = splitStatements(block)
            for (raw in stmts) {
                tick()
                val s = raw.trim()
                if (s.isEmpty() || s == ";") continue

                when {
                    s.startsWith("{") && matchBracket(s, 0, '{', '}') == s.lastIndex -> {
                        execStmt(s.substring(1, s.lastIndex), env)
                    }
                    s == "break" || s == "break;" -> throw BreakSig()
                    s == "continue" || s == "continue;" -> throw ContinueSig()
                    s.startsWith("return") && (s.length == 6 || !s[6].isLetterOrDigit()) -> {
                        val rest = s.removePrefix("return").trim().removeSuffix(";").trim()
                        throw ReturnSig(if (rest.isEmpty()) null else evalExpr(rest, env))
                    }
                    s.startsWith("if") && s.length > 2 && (s[2] == '(' || s[2] == ' ') -> {
                        val branches = parseIfChain(s)
                        for ((cond, body) in branches) {
                            if (cond == null || asBool(evalExpr(cond, env))) {
                                execStmt(body, env); break
                            }
                        }
                    }
                    s.startsWith("while") && s.length > 5 && (s[5] == '(' || s[5] == ' ') -> {
                        val pStart = s.indexOf('(')
                        val pEnd = matchBracket(s, pStart, '(', ')')
                        val cond = s.substring(pStart + 1, pEnd)
                        val body = s.substring(pEnd + 1).trim()
                        while (asBool(evalExpr(cond, env))) {
                            tick()
                            try { execStmt(body, env) }
                            catch (_: BreakSig) { break }
                            catch (_: ContinueSig) { continue }
                        }
                    }
                    s.startsWith("do") && s.length > 2 && (s[2] == '{' || s[2] == ' ') -> {
                        val whileIdx = s.lastIndexOf("while")
                        if (whileIdx > 0) {
                            val body = s.substring(2, whileIdx).trim()
                            val pStart = s.indexOf('(', whileIdx)
                            val pEnd = matchBracket(s, pStart, '(', ')')
                            val cond = s.substring(pStart + 1, pEnd)
                            do {
                                tick()
                                try { execStmt(body, env) }
                                catch (_: BreakSig) { break }
                                catch (_: ContinueSig) { continue }
                            } while (asBool(evalExpr(cond, env)))
                        }
                    }
                    s.startsWith("for") && s.length > 3 && (s[3] == '(' || s[3] == ' ') -> {
                        val pStart = s.indexOf('(')
                        val pEnd = matchBracket(s, pStart, '(', ')')
                        val header = s.substring(pStart + 1, pEnd)
                        val body = s.substring(pEnd + 1).trim()
                        val parts = splitTopLevelSemicolon(header)
                        if (parts.size == 3) {
                            if (parts[0].isNotBlank()) execStmt(parts[0] + ";", env)
                            while (parts[1].isBlank() || asBool(evalExpr(parts[1], env))) {
                                tick()
                                try { execStmt(body, env) }
                                catch (_: BreakSig) { break }
                                catch (_: ContinueSig) {
                                    if (parts[2].isNotBlank()) evalExpr(parts[2], env)
                                    continue
                                }
                                if (parts[2].isNotBlank()) evalExpr(parts[2], env)
                            }
                        }
                    }
                    s.startsWith("cout") -> {
                        val clean = s.removeSuffix(";").trim()
                        val chunk = buildString {
                            splitStream(clean.removePrefix("cout"), "<<").forEach { part ->
                                val t = part.trim()
                                if (t.isNotEmpty()) append(fmtVal(evalExpr(t, env)))
                            }
                        }
                        emit(chunk)
                    }
                    s.startsWith("cin") -> {
                        val clean = s.removeSuffix(";").trim()
                        splitStream(clean.removePrefix("cin"), ">>").forEach { part ->
                            val target = part.trim()
                            if (target.isNotEmpty()) {
                                val tok = readNextToken(asLine = false)
                                val parsed: Any = tok.toLongOrNull() ?: tok.toDoubleOrNull() ?: tok
                                assignVar(target, parsed, env, globals, ::evalExpr)
                            }
                        }
                    }
                    s.startsWith("std::cout") -> execStmt(s.removePrefix("std::"), env)
                    s.startsWith("std::cin") -> execStmt(s.removePrefix("std::"), env)
                    s.startsWith("Scanner ") -> { /* handled via .nextInt()/.next() */ }
                    else -> {
                        val clean = s.removeSuffix(";").trim()
                        if (isVarDecl(clean)) {
                            handleVarDecl(clean, env, ::evalExpr)
                        } else {
                            // Compound assignment (+=, -=, *=, /=, %=)
                            val aug = listOf("+=", "-=", "*=", "/=", "%=").firstOrNull { findTopLevelStr(clean, it) > 0 }
                            if (aug != null) {
                                val idx = findTopLevelStr(clean, aug)
                                val lhs = clean.substring(0, idx).trim()
                                val rhs = evalExpr(clean.substring(idx + aug.length), env)
                                val cur = evalExpr(lhs, env)
                                val updated = when (aug) {
                                    "+=" -> addVals(cur, rhs)
                                    "-=" -> subVals(cur, rhs)
                                    "*=" -> mulVals(cur, rhs)
                                    "/=" -> if (cur is Long && rhs is Long) cur / rhs else asDouble(cur) / asDouble(rhs)
                                    "%=" -> asLong(cur) % asLong(rhs)
                                    else -> rhs
                                }
                                assignVar(lhs, updated, env, globals, ::evalExpr)
                            } else {
                                evalExpr(clean, env)
                            }
                        }
                    }
                }
            }
        }

        return try {
            execStmtRef = ::execStmt
            execStmt(mainFunc.body, mutableMapOf())
            CodeRunResult(stdout.toString().trimEnd().ifEmpty { "(Program finished with no output)" }, "", (System.currentTimeMillis() - startMs - waitTotalMs).coerceAtLeast(0L), label)
        } catch (r: ReturnSig) {
            CodeRunResult(stdout.toString().trimEnd().ifEmpty { "(Program finished · return ${r.value ?: 0})" }, "", (System.currentTimeMillis() - startMs - waitTotalMs).coerceAtLeast(0L), label)
        } catch (e: Exception) {
            CodeRunResult(
                stdout.toString().trimEnd(),
                (e.localizedMessage ?: "Runtime error") + "\nTip: Switch to Online mode for full GCC/OpenJDK support.",
                (System.currentTimeMillis() - startMs - waitTotalMs).coerceAtLeast(0L),
                label
            )
        }
    }

    // -----------------------------------------------------------------
    // Parsing Helpers
    // -----------------------------------------------------------------
    private fun stripCommentsAndPreprocessor(code: String, lang: CodeLanguage): String {
        val sb = StringBuilder()
        var i = 0; var inS = false; var inD = false
        while (i < code.length) {
            val c = code[i]
            if (c == '\\' && (inS || inD) && i + 1 < code.length) { sb.append(c).append(code[i + 1]); i += 2; continue }
            if (c == '"' && !inS) inD = !inD
            else if (c == '\'' && !inD) inS = !inS
            else if (!inS && !inD) {
                if (c == '/' && i + 1 < code.length && code[i + 1] == '/') {
                    while (i < code.length && code[i] != '\n') i++; continue
                }
                if (c == '/' && i + 1 < code.length && code[i + 1] == '*') {
                    val e = code.indexOf("*/", i + 2)
                    i = if (e == -1) code.length else e + 2; continue
                }
            }
            sb.append(c); i++
        }
        return sb.toString().lines().filterNot { line ->
            val t = line.trim()
            t.startsWith("#include") || t.startsWith("#define") || t.startsWith("using namespace") ||
                (lang == CodeLanguage.JAVA && (t.startsWith("import ") || t.startsWith("package ")))
        }.joinToString("\n")
    }

    private fun unwrapJavaClass(code: String): String {
        val classIdx = code.indexOf("class ")
        if (classIdx == -1) return code
        val brace = code.indexOf('{', classIdx)
        if (brace == -1) return code
        val end = matchBracket(code, brace, '{', '}')
        return if (end > brace) code.substring(brace + 1, end) else code
    }

    private fun extractTopLevel(code: String, funcs: MutableMap<String, FuncDef>, globals: MutableMap<String, Any?>) {
        var i = 0
        while (i < code.length) {
            while (i < code.length && code[i].isWhitespace()) i++
            if (i >= code.length) break
            // Scan until '{' or ';' at top level
            var start = i; var parenDepth = 0
            while (i < code.length) {
                val c = code[i]
                if (c == '(') parenDepth++
                else if (c == ')') parenDepth = (parenDepth - 1).coerceAtLeast(0)
                else if (c == '{' && parenDepth == 0) {
                    val header = code.substring(start, i).trim()
                    val end = matchBracket(code, i, '{', '}')
                    val body = if (end > i) code.substring(i + 1, end) else ""
                    val pOpen = header.indexOf('(')
                    val pClose = if (pOpen >= 0) matchBracket(header, pOpen, '(', ')') else -1
                    if (pOpen > 0 && pClose > pOpen) {
                        val before = header.substring(0, pOpen).trim()
                        val fnName = before.split(Regex("\\s+")).last().removePrefix("*")
                        val paramsStr = header.substring(pOpen + 1, pClose).trim()
                        val params = if (paramsStr.isEmpty() || paramsStr == "void") emptyList()
                        else splitComma(paramsStr).map { p ->
                            val tok = p.trim().removeSuffix("[]").split(Regex("\\s+"))
                            val pName = tok.last().removePrefix("*").removePrefix("&").substringBefore('[')
                            pName to tok.dropLast(1).joinToString(" ")
                        }
                        funcs[fnName] = FuncDef(fnName, params, body)
                    }
                    i = if (end > i) end + 1 else code.length
                    start = i; break
                } else if (c == ';' && parenDepth == 0) {
                    val decl = code.substring(start, i).trim()
                    if (isVarDecl(decl)) {
                        val eq = findTopLevelAssign(decl)
                        if (eq > 0) {
                            val name = decl.substring(0, eq).trim().split(Regex("\\s+")).last().substringBefore('[')
                            val v = decl.substring(eq + 1).trim()
                            globals[name] = v.toLongOrNull() ?: v.toDoubleOrNull() ?: v.trim('"')
                        }
                    }
                    i++; start = i; break
                }
                i++
            }
        }
    }

    private fun isVarDecl(s: String): Boolean {
        val t = s.trim()
        val prefixes = listOf("int ", "long ", "float ", "double ", "char ", "bool ", "boolean ", "auto ", "String ", "string ", "const ", "unsigned ", "static ")
        return prefixes.any { t.startsWith(it) } && !t.contains("(") || (prefixes.any { t.startsWith(it) } && t.contains("="))
    }

    private fun handleVarDecl(stmt: String, env: MutableMap<String, Any?>, eval: (String, MutableMap<String, Any?>) -> Any?) {
        val cleaned = stmt.replace(Regex("^(const|static|unsigned|final)\\s+"), "")
        val firstSpace = cleaned.indexOf(' ')
        if (firstSpace == -1) return
        val rest = cleaned.substring(firstSpace + 1).trim()
        splitComma(rest).forEach { part ->
            val eq = findTopLevelAssign(part)
            if (eq > 0) {
                val lhs = part.substring(0, eq).trim().substringBefore('[').removePrefix("*")
                env[lhs] = eval(part.substring(eq + 1), env)
            } else {
                val br = part.indexOf('[')
                if (br > 0) {
                    val name = part.substring(0, br).trim()
                    val sizeStr = part.substring(br + 1, part.indexOf(']', br)).trim()
                    val sz = sizeStr.toIntOrNull()?.coerceIn(0, 1000) ?: 16
                    env[name] = MutableList<Any?>(sz) { 0L }
                } else {
                    val name = part.trim().removePrefix("*")
                    if (isIdent(name)) env[name] = 0L
                }
            }
        }
    }

    private fun splitStatements(block: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0; val n = block.length
        while (i < n) {
            while (i < n && block[i].isWhitespace()) i++
            if (i >= n) break
            val start = i
            if (block.startsWith("if", i) && i + 2 < n && (block[i + 2] == '(' || block[i + 2].isWhitespace())) {
                var pos = i
                while (true) {
                    val pStart = block.indexOf('(', pos)
                    if (pos == i || block.startsWith("else if", pos)) {
                        val pEnd = matchBracket(block, pStart, '(', ')')
                        pos = skipWhitespace(block, pEnd + 1)
                    } else {
                        pos = skipWhitespace(block, pos + 4)
                    }
                    pos = skipSingleStatement(block, pos)
                    val after = skipWhitespace(block, pos)
                    if (block.startsWith("else", after) && (after + 4 >= n || !block[after + 4].isLetterOrDigit())) {
                        pos = after
                        val eAfter = skipWhitespace(block, after + 4)
                        if (block.startsWith("if", eAfter)) { pos = eAfter; continue }
                        else { pos = skipSingleStatement(block, eAfter); break }
                    }
                    break
                }
                out.add(block.substring(start, pos)); i = pos; continue
            }
            if ((block.startsWith("for", i) && i + 3 < n && (block[i + 3] == '(' || block[i + 3].isWhitespace())) ||
                (block.startsWith("while", i) && i + 5 < n && (block[i + 5] == '(' || block[i + 5].isWhitespace()))
            ) {
                val pStart = block.indexOf('(', i)
                val pEnd = matchBracket(block, pStart, '(', ')')
                val bodyEnd = skipSingleStatement(block, skipWhitespace(block, pEnd + 1))
                out.add(block.substring(start, bodyEnd)); i = bodyEnd; continue
            }
            val end = skipSingleStatement(block, i)
            out.add(block.substring(start, end))
            i = end
        }
        return out
    }

    private fun skipSingleStatement(s: String, start: Int): Int {
        var i = skipWhitespace(s, start)
        if (i >= s.length) return i
        if (s[i] == '{') {
            val e = matchBracket(s, i, '{', '}')
            return if (e >= i) e + 1 else s.length
        }
        var inS = false; var inD = false; var pDepth = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && (inS || inD)) { i += 2; continue }
            if (c == '\'' && !inD) inS = !inS
            else if (c == '"' && !inS) inD = !inD
            else if (!inS && !inD) {
                if (c == '(') pDepth++
                else if (c == ')') pDepth = (pDepth - 1).coerceAtLeast(0)
                else if (c == ';' && pDepth == 0) return i + 1
            }
            i++
        }
        return s.length
    }

    private fun parseIfChain(s: String): List<Pair<String?, String>> {
        val list = mutableListOf<Pair<String?, String>>()
        var pos = 0; val n = s.length
        while (pos < n) {
            pos = skipWhitespace(s, pos)
            if (s.startsWith("if", pos)) {
                val pStart = s.indexOf('(', pos)
                val pEnd = matchBracket(s, pStart, '(', ')')
                val cond = s.substring(pStart + 1, pEnd)
                val bStart = skipWhitespace(s, pEnd + 1)
                val bEnd = skipSingleStatement(s, bStart)
                list.add(cond to s.substring(bStart, bEnd).trim())
                pos = skipWhitespace(s, bEnd)
                if (s.startsWith("else", pos)) {
                    pos = skipWhitespace(s, pos + 4)
                    if (!s.startsWith("if", pos)) {
                        val ebEnd = skipSingleStatement(s, pos)
                        list.add(null to s.substring(pos, ebEnd).trim())
                        break
                    }
                } else break
            } else break
        }
        return list
    }

    private fun formatPrintf(fmt: String, args: List<Any?>): String {
        val out = StringBuilder()
        var ai = 0; var i = 0
        while (i < fmt.length) {
            if (fmt[i] == '%' && i + 1 < fmt.length) {
                val start = i; i++
                if (fmt[i] == '%') { out.append('%'); i++; continue }
                while (i < fmt.length && fmt[i] in "-+0# .0123456789lL") i++
                if (i >= fmt.length) { out.append(fmt.substring(start)); break }
                val spec = fmt[i++]
                val arg = args.getOrNull(ai++)
                when (spec) {
                    'd', 'i', 'u' -> out.append(asLong(arg ?: 0L))
                    'f', 'g' -> {
                        val prec = Regex("\\.(\\d+)").find(fmt.substring(start, i))?.groupValues?.get(1)?.toIntOrNull() ?: 6
                        out.append(String.format("%.${prec}f", asDouble(arg ?: 0.0)))
                    }
                    'c' -> out.append(if (arg is String) arg.firstOrNull() ?: ' ' else asLong(arg ?: 0L).toInt().toChar())
                    's' -> out.append(fmtVal(arg))
                    'x' -> out.append(java.lang.Long.toHexString(asLong(arg ?: 0L)))
                    'X' -> out.append(java.lang.Long.toHexString(asLong(arg ?: 0L)).uppercase())
                    else -> out.append(fmtVal(arg))
                }
            } else {
                out.append(fmt[i++])
            }
        }
        return out.toString()
    }

    private fun fmtVal(v: Any?): String = when (v) {
        null -> "null"
        is Boolean -> if (v) "true" else "false"
        is Double -> if (v % 1.0 == 0.0 && abs(v) < 1e12) v.toLong().toString() else v.toString()
        else -> v.toString()
    }

    @Suppress("UNCHECKED_CAST")
    private fun assignVar(
        lhs: String,
        value: Any?,
        env: MutableMap<String, Any?>,
        globals: MutableMap<String, Any?>,
        eval: (String, MutableMap<String, Any?>) -> Any?
    ) {
        if (lhs.endsWith("]")) {
            val br = lhs.indexOf('[')
            if (br > 0) {
                val name = lhs.substring(0, br).trim()
                val idx = asLong(eval(lhs.substring(br + 1, lhs.lastIndex), env)).toInt()
                val list = (env[name] ?: globals[name]) as? MutableList<Any?> ?: return
                while (list.size <= idx && list.size < 2000) list.add(0L)
                if (idx in list.indices) list[idx] = value
                return
            }
        }
        setVar(lhs, value, env, globals)
    }

    private fun setVar(name: String, value: Any?, env: MutableMap<String, Any?>, globals: MutableMap<String, Any?>) {
        if (env.containsKey(name) || !globals.containsKey(name)) env[name] = value else globals[name] = value
    }

    private fun asBool(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Long -> v != 0L
        is Double -> v != 0.0
        is String -> v.isNotEmpty()
        else -> true
    }

    private fun asDouble(v: Any?): Double = when (v) {
        is Double -> v
        is Long -> v.toDouble()
        is Boolean -> if (v) 1.0 else 0.0
        is String -> v.trim().toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    private fun asLong(v: Any?): Long = when (v) {
        is Long -> v
        is Double -> v.toLong()
        is Boolean -> if (v) 1L else 0L
        is String -> v.trim().toLongOrNull() ?: v.firstOrNull()?.code?.toLong() ?: 0L
        else -> 0L
    }

    private fun addVals(a: Any?, b: Any?): Any? = when {
        a is String || b is String -> "${fmtVal(a)}${fmtVal(b)}"
        a is Long && b is Long -> a + b
        else -> asDouble(a) + asDouble(b)
    }
    private fun subVals(a: Any?, b: Any?): Any? = if (a is Long && b is Long) a - b else asDouble(a) - asDouble(b)
    private fun mulVals(a: Any?, b: Any?): Any? = if (a is Long && b is Long) a * b else asDouble(a) * asDouble(b)
    private fun valsEqual(a: Any?, b: Any?): Boolean =
        if ((a is Long || a is Double) && (b is Long || b is Double)) asDouble(a) == asDouble(b) else a == b
    private fun cmpVals(a: Any?, b: Any?): Int =
        if ((a is Long || a is Double) && (b is Long || b is Double)) asDouble(a).compareTo(asDouble(b)) else fmtVal(a).compareTo(fmtVal(b))

    private fun skipWhitespace(s: String, start: Int): Int { var i = start; while (i < s.length && s[i].isWhitespace()) i++; return i }
    private fun isIdent(s: String): Boolean = s.isNotEmpty() && (s[0].isLetter() || s[0] == '_') && s.all { it.isLetterOrDigit() || it == '_' }

    private fun isSingleQuotedToken(s: String, q: Char): Boolean {
        var i = 1
        while (i < s.lastIndex) { if (s[i] == '\\') { i += 2; continue }; if (s[i] == q) return false; i++ }
        return true
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder(); var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                sb.append(when (s[i + 1]) { 'n' -> '\n'; 't' -> '\t'; 'r' -> '\r'; '\\' -> '\\'; '\'' -> '\''; '"' -> '"'; else -> s[i + 1] })
                i += 2
            } else { sb.append(s[i++]) }
        }
        return sb.toString()
    }

    private fun matchBracket(s: String, start: Int, open: Char, close: Char): Int {
        if (start < 0 || start >= s.length) return -1
        var depth = 0; var inS = false; var inD = false; var i = start
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && (inS || inD)) { i += 2; continue }
            if (c == '\'' && !inD) inS = !inS
            else if (c == '"' && !inS) inD = !inD
            else if (!inS && !inD) {
                if (c == open) depth++
                else if (c == close) { depth--; if (depth == 0) return i }
            }
            i++
        }
        return -1
    }

    private fun findOpeningBracket(s: String, open: Char, close: Char): Int {
        var depth = 0; var inS = false; var inD = false
        for (i in s.lastIndex downTo 0) {
            val c = s[i]
            if (c == '\'' && !inD && (i == 0 || s[i - 1] != '\\')) inS = !inS
            else if (c == '"' && !inS && (i == 0 || s[i - 1] != '\\')) inD = !inD
            else if (!inS && !inD) {
                if (c == close) depth++
                else if (c == open) { depth--; if (depth == 0) return i }
            }
        }
        return -1
    }

    private fun splitComma(s: String): List<String> {
        val out = mutableListOf<String>(); var depth = 0; var inS = false; var inD = false; var start = 0; var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && (inS || inD)) { i += 2; continue }
            if (c == '\'' && !inD) inS = !inS
            else if (c == '"' && !inS) inD = !inD
            else if (!inS && !inD) {
                if (c in "([{") depth++
                else if (c in ")]}") depth--
                else if (c == ',' && depth == 0) { out.add(s.substring(start, i).trim()); start = i + 1 }
            }
            i++
        }
        out.add(s.substring(start).trim()); return out
    }

    private fun splitTopLevelSemicolon(s: String): List<String> {
        val out = mutableListOf<String>(); var pDepth = 0; var start = 0
        for (i in s.indices) {
            if (s[i] == '(') pDepth++
            else if (s[i] == ')') pDepth--
            else if (s[i] == ';' && pDepth == 0) { out.add(s.substring(start, i).trim()); start = i + 1 }
        }
        out.add(s.substring(start).trim()); return out
    }

    private fun splitStream(s: String, op: String): List<String> {
        val out = mutableListOf<String>(); var depth = 0; var inS = false; var inD = false; var start = 0; var i = 0
        while (i <= s.length - op.length) {
            val c = s[i]
            if (c == '\\' && (inS || inD)) { i += 2; continue }
            if (c == '\'' && !inD) inS = !inS
            else if (c == '"' && !inS) inD = !inD
            else if (!inS && !inD) {
                if (c in "([{") depth++
                else if (c in ")]}") depth--
                else if (depth == 0 && s.startsWith(op, i)) {
                    out.add(s.substring(start, i).trim()); i += op.length; start = i; continue
                }
            }
            i++
        }
        out.add(s.substring(start).trim()); return out
    }

    private fun findTopLevelStr(s: String, op: String): Int {
        var depth = 0; var inS = false; var inD = false; var i = 0
        while (i <= s.length - op.length) {
            val c = s[i]
            if (c == '\\' && (inS || inD)) { i += 2; continue }
            if (c == '\'' && !inD) inS = !inS
            else if (c == '"' && !inS) inD = !inD
            else if (!inS && !inD) {
                if (c in "([{") depth++
                else if (c in ")]}") depth--
                else if (depth == 0 && s.startsWith(op, i)) return i
            }
            i++
        }
        return -1
    }

    private fun findTopLevelAssign(s: String): Int {
        var depth = 0; var inS = false; var inD = false; var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && (inS || inD)) { i += 2; continue }
            if (c == '\'' && !inD) inS = !inS
            else if (c == '"' && !inS) inD = !inD
            else if (!inS && !inD) {
                if (c in "([{") depth++
                else if (c in ")]}") depth--
                else if (c == '=' && depth == 0) {
                    val prev = s.getOrNull(i - 1) ?: ' '
                    val next = s.getOrNull(i + 1) ?: ' '
                    if (prev !in "<>!=+-*/%" && next != '=') return i
                }
            }
            i++
        }
        return -1
    }

    private fun findTernary(s: String): Triple<String, String, String>? {
        var depth = 0; var inS = false; var inD = false; var qPos = -1; var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && (inS || inD)) { i += 2; continue }
            if (c == '\'' && !inD) inS = !inS
            else if (c == '"' && !inS) inD = !inD
            else if (!inS && !inD) {
                if (c in "([{") depth++
                else if (c in ")]}") depth--
                else if (depth == 0 && c == '?' && qPos == -1) qPos = i
                else if (depth == 0 && c == ':' && qPos != -1) {
                    return Triple(s.substring(0, qPos).trim(), s.substring(qPos + 1, i).trim(), s.substring(i + 1).trim())
                }
            }
            i++
        }
        return null
    }

    private fun splitRight(s: String, ops: List<String>): Triple<String, String, String>? {
        var depth = 0; var inS = false; var inD = false; var i = s.lastIndex
        while (i >= 1) {
            val c = s[i]
            if (c == '\'' && !inD && (i == 0 || s[i - 1] != '\\')) inS = !inS
            else if (c == '"' && !inS && (i == 0 || s[i - 1] != '\\')) inD = !inD
            else if (!inS && !inD) {
                if (c in ")]}") depth++
                else if (c in "([{") depth--
                else if (depth == 0) {
                    for (op in ops) {
                        val st = i - op.length + 1
                        if (st > 0 && s.startsWith(op, st)) {
                            val prev = s[st - 1]
                            if (op.length == 1 && op[0] in "+-*/%<>" && prev in "+-*/%(,[{=<>!&|") continue
                            if (op == "<" && s.getOrNull(st + 1) == '<') continue
                            if (op == ">" && s.getOrNull(st + 1) == '>') continue
                            return Triple(s.substring(0, st).trim(), op, s.substring(st + op.length).trim())
                        }
                    }
                }
            }
            i--
        }
        return null
    }
}
