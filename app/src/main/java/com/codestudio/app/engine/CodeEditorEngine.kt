package com.codestudio.app.engine

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * VS Code-inspired editing engine for Day Coder:
 * - Smart auto-indentation on Enter (including expanding `{|}` blocks)
 * - Auto-closing brackets/quotes, over-type skip, and empty-pair Backspace delete
 * - Auto-dedent on typing closing `}`, `)`, `]`
 * - Smart Tab / Outdent (single cursor tab-stop or multi-line selection)
 * - Line/selection comment toggle per language
 * - Whole-file formatter / indenter (brace languages + JSON)
 * - String/comment-aware matching bracket finder
 * - Find & Replace helpers
 */
object CodeEditorEngine {
    const val INDENT = "    "
    const val INDENT_SIZE = 4

    private val OPEN_TO_CLOSE = mapOf('{' to '}', '(' to ')', '[' to ']', '"' to '"', '\'' to '\'', '`' to '`')
    private val CLOSE_TO_OPEN = mapOf('}' to '{', ')' to '(', ']' to '[')

    fun commentPrefix(lang: CodeLanguage): String = when (lang) {
        CodeLanguage.PYTHON, CodeLanguage.BASH -> "#"
        CodeLanguage.SQL -> "--"
        CodeLanguage.HTML -> "<!-- "
        else -> "//"
    }

    fun applySmartEdit(
        old: TextFieldValue,
        incoming: TextFieldValue,
        lang: CodeLanguage,
        autoIndent: Boolean,
        autoClose: Boolean
    ): TextFieldValue {
        val oldText = old.text
        val newText = incoming.text
        if (oldText == newText) return incoming

        val delta = newText.length - oldText.length
        val oldSelMin = old.selection.min.coerceIn(0, oldText.length)
        val oldSelMax = old.selection.max.coerceIn(oldSelMin, oldText.length)
        val hadSelection = oldSelMin != oldSelMax

        // 1) Smart Enter auto-indentation (single '\n' inserted)
        if (autoIndent && !hadSelection && delta == 1) {
            val insPos = incoming.selection.start - 1
            if (insPos in newText.indices && newText[insPos] == '\n') {
                return handleSmartEnter(oldText, insPos, lang)
            }
        }

        // 2) Single character typed (no selection replaced)
        if (autoClose && !hadSelection && delta == 1) {
            val insPos = incoming.selection.start - 1
            if (insPos in newText.indices) {
                val ch = newText[insPos]
                val afterCh = if (insPos < oldText.length) oldText[insPos] else '\u0000'
                val beforeCh = if (insPos > 0) oldText[insPos - 1] else '\u0000'

                // Over-type skip for closing brackets or matching quotes
                if ((ch in CLOSE_TO_OPEN || ch == '"' || ch == '\'' || ch == '`') && afterCh == ch) {
                    return TextFieldValue(oldText, TextRange(insPos + 1))
                }

                // Auto-dedent closing brace/bracket on whitespace-only line
                if (autoIndent && ch in CLOSE_TO_OPEN) {
                    val lineStart = oldText.lastIndexOf('\n', (insPos - 1).coerceAtLeast(0))
                        .let { if (it < 0) 0 else it + 1 }
                    val prefix = oldText.substring(lineStart, insPos)
                    if (prefix.isNotEmpty() && prefix.all { it == ' ' || it == '\t' }) {
                        val trimmed = removeOneIndentLevel(prefix)
                        if (trimmed.length < prefix.length) {
                            val updated = oldText.substring(0, lineStart) + trimmed + ch + oldText.substring(insPos)
                            return TextFieldValue(updated, TextRange(lineStart + trimmed.length + 1))
                        }
                    }
                }

                // Auto-close brackets & quotes
                val closeCh = OPEN_TO_CLOSE[ch]
                if (closeCh != null) {
                    val isQuote = (ch == '"' || ch == '\'' || ch == '`')
                    val shouldClose = if (isQuote) {
                        // Avoid closing apostrophes in words (e.g., don't) or immediately before alphanumerics
                        val afterIsWord = afterCh.isLetterOrDigit() || afterCh == '_'
                        val beforeIsWord = beforeCh.isLetterOrDigit() || beforeCh == '_'
                        !afterIsWord && !(ch == '\'' && beforeIsWord)
                    } else {
                        afterCh == '\u0000' || afterCh.isWhitespace() || afterCh in ")]},;:"
                    }
                    // Skip auto-closing backtick in non-JS/TS/SQL languages
                    val allowed = !(ch == '`' && lang != CodeLanguage.JAVASCRIPT && lang != CodeLanguage.TYPESCRIPT)
                    if (shouldClose && allowed) {
                        val updated = oldText.substring(0, insPos) + ch + closeCh + oldText.substring(insPos)
                        return TextFieldValue(updated, TextRange(insPos + 1))
                    }
                }
            }
        }

        // 3) Empty-pair Backspace delete
        if (autoClose && !hadSelection && delta == -1) {
            val delPos = incoming.selection.start
            if (delPos in oldText.indices && delPos + 1 < oldText.length) {
                val left = oldText[delPos]
                val right = oldText[delPos + 1]
                if (OPEN_TO_CLOSE[left] == right) {
                    val updated = oldText.substring(0, delPos) + oldText.substring(delPos + 2)
                    return TextFieldValue(updated, TextRange(delPos))
                }
            }
        }

        // 4) Replace '\t' pasted/typed by hardware keyboard with 4 spaces
        if (delta == 1 && !hadSelection) {
            val insPos = incoming.selection.start - 1
            if (insPos in newText.indices && newText[insPos] == '\t') {
                return insertTab(old)
            }
        }

        return incoming
    }

    private fun handleSmartEnter(oldText: String, cursor: Int, lang: CodeLanguage): TextFieldValue {
        val lineStart = oldText.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0))
            .let { if (it < 0) 0 else it + 1 }
        val lineBefore = oldText.substring(lineStart, cursor)
        val baseIndent = lineBefore.takeWhile { it == ' ' || it == '\t' }.replace("\t", INDENT)
        val trimmedBefore = lineBefore.trimEnd()
        val lastNonWs = trimmedBefore.lastOrNull()
        val nextChar = if (cursor < oldText.length) oldText[cursor] else '\u0000'

        val opensBlock = when (lang) {
            CodeLanguage.PYTHON -> lastNonWs == ':'
            CodeLanguage.SQL -> false
            CodeLanguage.HTML -> lastNonWs == '>' && !trimmedBefore.endsWith("/>") && !trimmedBefore.contains("</")
            else -> lastNonWs == '{' || lastNonWs == '(' || lastNonWs == '[' ||
                (lang == CodeLanguage.C || lang == CodeLanguage.CPP || lang == CodeLanguage.JAVA) &&
                trimmedBefore.endsWith(":") && (trimmedBefore.startsWith("case ") || trimmedBefore.startsWith("default"))
        }

        val isBracketPair = (lastNonWs == '{' && nextChar == '}') ||
            (lastNonWs == '(' && nextChar == ')') ||
            (lastNonWs == '[' && nextChar == ']')

        if (isBracketPair) {
            val middle = baseIndent + INDENT
            val insert = "\n$middle\n$baseIndent"
            val updated = oldText.substring(0, cursor) + insert + oldText.substring(cursor)
            return TextFieldValue(updated, TextRange(cursor + 1 + middle.length))
        }

        val targetIndent = if (opensBlock) baseIndent + INDENT else baseIndent
        val insert = "\n$targetIndent"
        val updated = oldText.substring(0, cursor) + insert + oldText.substring(cursor)
        return TextFieldValue(updated, TextRange(cursor + insert.length))
    }

    fun insertTab(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val s = value.selection.min.coerceIn(0, text.length)
        val e = value.selection.max.coerceIn(s, text.length)
        if (s == e) {
            // Align to next 4-space tab stop on current line
            val lineStart = text.lastIndexOf('\n', (s - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
            val col = s - lineStart
            val spaces = INDENT_SIZE - (col % INDENT_SIZE)
            val pad = " ".repeat(spaces)
            return TextFieldValue(text.substring(0, s) + pad + text.substring(e), TextRange(s + pad.length))
        }
        // Multi-line indent
        val blockStart = text.lastIndexOf('\n', (s - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val blockEnd = text.indexOf('\n', e).let { if (it < 0) text.length else it }
        val lines = text.substring(blockStart, blockEnd).split('\n')
        val indented = lines.joinToString("\n") { INDENT + it }
        val updated = text.substring(0, blockStart) + indented + text.substring(blockEnd)
        val added = lines.size * INDENT_SIZE
        return TextFieldValue(updated, TextRange(s + INDENT_SIZE, (e + added).coerceAtMost(updated.length)))
    }

    fun outdent(value: TextFieldValue): TextFieldValue {
        val text = value.text
        val s = value.selection.min.coerceIn(0, text.length)
        val e = value.selection.max.coerceIn(s, text.length)
        val blockStart = text.lastIndexOf('\n', (s - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val blockEnd = text.indexOf('\n', e).let { if (it < 0) text.length else it }
        val lines = text.substring(blockStart, blockEnd).split('\n')
        var firstRemoved = 0
        var totalRemoved = 0
        val outLines = lines.mapIndexed { idx, line ->
            val removed = countRemovableIndent(line)
            if (idx == 0) firstRemoved = removed
            totalRemoved += removed
            line.substring(removed)
        }
        val updated = text.substring(0, blockStart) + outLines.joinToString("\n") + text.substring(blockEnd)
        val newStart = (s - firstRemoved).coerceAtLeast(blockStart)
        val newEnd = (e - totalRemoved).coerceAtLeast(newStart)
        return TextFieldValue(updated, TextRange(newStart, newEnd))
    }

    fun toggleComment(value: TextFieldValue, lang: CodeLanguage): TextFieldValue {
        val text = value.text
        val s = value.selection.min.coerceIn(0, text.length)
        val e = value.selection.max.coerceIn(s, text.length)
        val blockStart = text.lastIndexOf('\n', (s - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val blockEnd = text.indexOf('\n', e).let { if (it < 0) text.length else it }
        val lines = text.substring(blockStart, blockEnd).split('\n')

        val newBlock = if (lang == CodeLanguage.HTML) {
            lines.joinToString("\n") { line ->
                val lead = line.takeWhile { it == ' ' || it == '\t' }
                val body = line.substring(lead.length)
                if (body.startsWith("<!--") && body.endsWith("-->")) {
                    lead + body.removePrefix("<!--").removeSuffix("-->").trim()
                } else if (body.isNotEmpty()) {
                    "$lead<!-- $body -->"
                } else line
            }
        } else {
            val prefix = commentPrefix(lang)
            val nonBlank = lines.filter { it.isNotBlank() }
            val allCommented = nonBlank.isNotEmpty() && nonBlank.all { it.trimStart().startsWith(prefix) }
            lines.joinToString("\n") { line ->
                val lead = line.takeWhile { it == ' ' || it == '\t' }
                val body = line.substring(lead.length)
                if (allCommented) {
                    when {
                        body.startsWith("$prefix ") -> lead + body.substring(prefix.length + 1)
                        body.startsWith(prefix) -> lead + body.substring(prefix.length)
                        else -> line
                    }
                } else if (body.isNotEmpty()) {
                    "$lead$prefix $body"
                } else line
            }
        }

        val updated = text.substring(0, blockStart) + newBlock + text.substring(blockEnd)
        val delta = newBlock.length - (blockEnd - blockStart)
        val newCursor = (e + delta).coerceIn(0, updated.length)
        return TextFieldValue(updated, TextRange(if (s == e) newCursor else blockStart, if (s == e) newCursor else (blockStart + newBlock.length)))
    }

    fun formatCode(raw: String, lang: CodeLanguage): String {
        if (raw.isEmpty()) return raw
        if (lang == CodeLanguage.JSON) {
            return runCatching {
                val t = raw.trim()
                when {
                    t.startsWith("{") -> JSONObject(t).toString(2)
                    t.startsWith("[") -> JSONArray(t).toString(2)
                    else -> raw
                }
            }.getOrDefault(raw)
        }
        if (lang == CodeLanguage.PYTHON || lang == CodeLanguage.SQL || lang == CodeLanguage.BASH) {
            // Normalize tabs to 4 spaces and strip trailing whitespace without altering Python indentation semantics
            return raw.lines().joinToString("\n") { it.replace("\t", INDENT).trimEnd() }
        }
        if (lang == CodeLanguage.HTML) {
            val out = StringBuilder()
            var level = 0
            val voidTags = setOf("br", "hr", "img", "input", "meta", "link", "!doctype")
            for (rawLine in raw.lines()) {
                val line = rawLine.trim()
                if (line.isEmpty()) { out.append('\n'); continue }
                val isClosing = line.startsWith("</")
                if (isClosing) level = (level - 1).coerceAtLeast(0)
                out.append(INDENT.repeat(level)).append(line).append('\n')
                val opensTag = line.startsWith("<") && !isClosing && !line.startsWith("<!--") &&
                    !line.endsWith("/>") && !line.contains("</")
                if (opensTag) {
                    val tagName = line.drop(1).takeWhile { it.isLetterOrDigit() || it == '!' }.lowercase()
                    if (tagName !in voidTags) level++
                }
            }
            return out.toString().trimEnd('\n')
        }

        // Brace-based languages (C, C++, Java, JS, TS, Go, Rust)
        val out = StringBuilder()
        var indentLevel = 0
        var inBlockComment = false
        val lines = raw.lines()
        for ((idx, rawLine) in lines.withIndex()) {
            val line = rawLine.trim()
            if (line.isEmpty()) {
                out.append('\n')
                continue
            }
            // Preprocessor directives stay flush left
            if ((lang == CodeLanguage.C || lang == CodeLanguage.CPP) && line.startsWith("#")) {
                out.append(line).append('\n')
                continue
            }
            val leadingCloses = line.takeWhile { it == '}' || it == ')' || it == ']' }.length
            val lineIndent = (indentLevel - leadingCloses).coerceAtLeast(0)
            val isSwitchLabel = Regex("^(case\\b.*:|default\\s*:)").containsMatchIn(line)
            val effectiveIndent = if (isSwitchLabel) (lineIndent - 1).coerceAtLeast(0) else lineIndent

            out.append(INDENT.repeat(effectiveIndent)).append(line)
            if (idx < lines.lastIndex) out.append('\n')

            // Count net brace delta ignoring strings & comments
            var i = 0
            while (i < line.length) {
                val c = line[i]
                if (inBlockComment) {
                    if (c == '*' && i + 1 < line.length && line[i + 1] == '/') {
                        inBlockComment = false; i += 2; continue
                    }
                    i++; continue
                }
                if (c == '/' && i + 1 < line.length && line[i + 1] == '/') break
                if (c == '/' && i + 1 < line.length && line[i + 1] == '*') {
                    inBlockComment = true; i += 2; continue
                }
                if (c == '"' || c == '\'' || c == '`') {
                    val q = c; i++
                    while (i < line.length && line[i] != q) {
                        if (line[i] == '\\' && i + 1 < line.length) i += 2 else i++
                    }
                    i++; continue
                }
                if (c == '{') indentLevel++
                else if (c == '}') indentLevel = (indentLevel - 1).coerceAtLeast(0)
                i++
            }
        }
        return out.toString()
    }

    /** Returns Pair(firstBracketIndex, matchingBracketIndex) or Pair(idx, -1) if unmatched. */
    fun findMatchingBracket(text: String, cursor: Int): Pair<Int, Int>? {
        if (text.isEmpty()) return null
        val candidates = listOf(cursor - 1, cursor)
        for (pos in candidates) {
            if (pos !in text.indices) continue
            val ch = text[pos]
            if (ch == '(' || ch == '{' || ch == '[') {
                val target = OPEN_TO_CLOSE[ch] ?: continue
                var depth = 0
                var i = pos
                while (i < text.length) {
                    val c = text[i]
                    if (c == '"' || c == '\'') {
                        val q = c; i++
                        while (i < text.length && text[i] != q) {
                            if (text[i] == '\\' && i + 1 < text.length) i += 2 else i++
                        }
                    } else if (c == ch) depth++
                    else if (c == target) {
                        depth--
                        if (depth == 0) return pos to i
                    }
                    i++
                }
                return pos to -1
            } else if (ch == ')' || ch == '}' || ch == ']') {
                val target = CLOSE_TO_OPEN[ch] ?: continue
                var depth = 0
                var i = pos
                while (i >= 0) {
                    val c = text[i]
                    if (c == ch) depth++
                    else if (c == target) {
                        depth--
                        if (depth == 0) return pos to i
                    }
                    i--
                }
                return pos to -1
            }
        }
        return null
    }

    fun cursorLineCol(text: String, offset: Int): Pair<Int, Int> {
        val safe = offset.coerceIn(0, text.length)
        var line = 1
        var lastNl = -1
        for (i in 0 until safe) {
            if (text[i] == '\n') {
                line++
                lastNl = i
            }
        }
        return line to (safe - lastNl)
    }

    fun moveCursorHorizontal(value: TextFieldValue, delta: Int, extendSelection: Boolean): TextFieldValue {
        val text = value.text
        val sel = value.selection
        val target = if (!extendSelection && !sel.collapsed) {
            if (delta < 0) sel.min else sel.max
        } else {
            (sel.end + delta).coerceIn(0, text.length)
        }
        return value.copy(selection = if (extendSelection) TextRange(sel.start, target) else TextRange(target))
    }

    fun moveCursorVertical(value: TextFieldValue, deltaLines: Int, extendSelection: Boolean): TextFieldValue {
        val text = value.text
        val sel = value.selection
        val cur = sel.end.coerceIn(0, text.length)
        val (line1Based, col1Based) = cursorLineCol(text, cur)
        val lines = text.split('\n')
        val targetLineIdx = (line1Based - 1 + deltaLines).coerceIn(0, (lines.size - 1).coerceAtLeast(0))
        if (targetLineIdx == line1Based - 1) {
            val edge = if (deltaLines < 0) 0 else text.length
            return value.copy(selection = if (extendSelection) TextRange(sel.start, edge) else TextRange(edge))
        }
        var offset = 0
        for (i in 0 until targetLineIdx) {
            offset += lines[i].length + 1
        }
        val targetCol = (col1Based - 1).coerceIn(0, lines[targetLineIdx].length)
        val target = (offset + targetCol).coerceIn(0, text.length)
        return value.copy(selection = if (extendSelection) TextRange(sel.start, target) else TextRange(target))
    }

    fun findMatches(text: String, query: String, matchCase: Boolean): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val results = mutableListOf<IntRange>()
        var from = 0
        while (from <= text.length - query.length) {
            val idx = text.indexOf(query, from, ignoreCase = !matchCase)
            if (idx < 0) break
            results.add(idx until (idx + query.length))
            from = idx + query.length
        }
        return results
    }

    fun currentLineRange(text: String, offset: Int): IntRange {
        val safe = offset.coerceIn(0, text.length)
        val start = text.lastIndexOf('\n', (safe - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val end = text.indexOf('\n', safe).let { if (it < 0) text.length else it }
        return start..end
    }

    private fun countRemovableIndent(line: String): Int {
        if (line.startsWith("\t")) return 1
        var n = 0
        while (n < line.length && n < INDENT_SIZE && line[n] == ' ') n++
        return n
    }

    private fun removeOneIndentLevel(ws: String): String {
        if (ws.endsWith("\t")) return ws.dropLast(1)
        val rem = ws.length % INDENT_SIZE
        val drop = if (rem == 0) INDENT_SIZE else rem
        return if (ws.length >= drop) ws.dropLast(drop) else ""
    }
}
