package com.codestudio.app.engine

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class CodeLanguage(
    val id: String,
    val label: String,
    val ext: String,
    val accentHex: String,
    val offlineCapable: Boolean,
    val wandboxCompiler: String?,
    val wandboxFallback: String?,
    val template: String
) {
    C(
        id = "c", label = "C", ext = "c", accentHex = "#38BDF8",
        offlineCapable = true, wandboxCompiler = "gcc-13.2.0-c", wandboxFallback = "gcc-head-c",
        template = """#include <stdio.h>

int main() {
    printf("Hello from C!\n");
    for (int i = 1; i <= 5; i++) {
        printf("%d^2 = %d\n", i, i * i);
    }
    return 0;
}
"""
    ),
    CPP(
        id = "cpp", label = "C++", ext = "cpp", accentHex = "#60A5FA",
        offlineCapable = true, wandboxCompiler = "gcc-13.2.0", wandboxFallback = "gcc-head",
        template = """#include <iostream>
using namespace std;

int fact(int n) {
    if (n <= 1) return 1;
    return n * fact(n - 1);
}

int main() {
    cout << "Hello from C++!" << endl;
    cout << "5! = " << fact(5) << endl;
    return 0;
}
"""
    ),
    JAVA(
        id = "java", label = "Java", ext = "java", accentHex = "#F97316",
        offlineCapable = true, wandboxCompiler = "openjdk-jdk-21+35", wandboxFallback = "openjdk-jdk-22+36",
        template = """public class Main {
    static int fib(int n) {
        if (n <= 1) return n;
        return fib(n - 1) + fib(n - 2);
    }

    public static void main(String[] args) {
        System.out.println("Hello from Java!");
        for (int i = 0; i < 8; i++) {
            System.out.print(fib(i) + " ");
        }
        System.out.println();
    }
}
"""
    ),
    PYTHON(
        id = "python", label = "Python", ext = "py", accentHex = "#22D3EE",
        offlineCapable = true, wandboxCompiler = "cpython-3.13.18", wandboxFallback = "cpython-head",
        template = """import math

def fib(n):
    if n <= 1:
        return n
    return fib(n - 1) + fib(n - 2)

nums = [fib(i) for i in range(10)]
print("Fibonacci:", nums)
print("sqrt(144) =", math.sqrt(144))
"""
    ),
    JAVASCRIPT(
        id = "javascript", label = "JS", ext = "js", accentHex = "#FBBF24",
        offlineCapable = true, wandboxCompiler = "nodejs-20.17.0", wandboxFallback = "nodejs-18.20.4",
        template = """const greet = (name) => `Hello, ${'$'}{name}!`;
console.log(greet("Day Coder"));

const sq = [1, 2, 3, 4, 5].map(x => x * x);
console.log("Squares:", sq);
console.log("Sum:", sq.reduce((a, b) => a + b, 0));
"""
    ),
    HTML(
        id = "html", label = "HTML", ext = "html", accentHex = "#FB7185",
        offlineCapable = true, wandboxCompiler = null, wandboxFallback = null,
        template = """<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <style>
    body { font-family: sans-serif; padding: 20px; background: #0c1926; color: #e2f1f8; }
    .card { background: #13283a; border: 1px solid #22d3ee44; border-radius: 16px; padding: 18px; }
    button { background: #22d3ee; color: #04222b; border: 0; padding: 10px 16px; border-radius: 10px; font-weight: bold; }
  </style>
</head>
<body>
  <div class="card">
    <h2>Live HTML / CSS / JS</h2>
    <p id="msg">Tap the button to test live JS.</p>
    <button onclick="document.getElementById('msg').textContent='Clicked at '+new Date().toLocaleTimeString()">Tap Me</button>
  </div>
</body>
</html>
"""
    ),
    SQL(
        id = "sql", label = "SQL", ext = "sql", accentHex = "#2DD4BF",
        offlineCapable = true, wandboxCompiler = "sqlite-3.46.1", wandboxFallback = "sqlite-3.35.5",
        template = """CREATE TABLE students (id INTEGER PRIMARY KEY, name TEXT, score INT);
INSERT INTO students VALUES (1, 'Aarav', 92);
INSERT INTO students VALUES (2, 'Diya', 87);
INSERT INTO students VALUES (3, 'Kabir', 96);

SELECT name, score FROM students WHERE score >= 90 ORDER BY score DESC;
"""
    ),
    GO(
        id = "go", label = "Go", ext = "go", accentHex = "#06B6D4",
        offlineCapable = false, wandboxCompiler = "go-1.24.13", wandboxFallback = "go-1.23.12",
        template = """package main

import "fmt"

func main() {
    fmt.Println("Hello from Go!")
    for i := 1; i <= 5; i++ {
        fmt.Printf("%d^2 = %d\n", i, i*i)
    }
}
"""
    ),
    RUST(
        id = "rust", label = "Rust", ext = "rs", accentHex = "#F59E0B",
        offlineCapable = false, wandboxCompiler = "rust-1.99.1", wandboxFallback = "rust-1.98.1",
        template = """fn main() {
    println!("Hello from Rust!");
    let sum: i32 = (1..=10).sum();
    println!("Sum 1..=10 = {}", sum);
}
"""
    ),
    TYPESCRIPT(
        id = "typescript", label = "TS", ext = "ts", accentHex = "#3B82F6",
        offlineCapable = true, wandboxCompiler = "typescript-5.6.2", wandboxFallback = null,
        template = """const add = (a: number, b: number): number => a + b;
console.log("7 + 35 =", add(7, 35));
"""
    ),
    BASH(
        id = "bash", label = "Bash", ext = "sh", accentHex = "#10B981",
        offlineCapable = false, wandboxCompiler = "bash", wandboxFallback = null,
        template = """#!/bin/bash
echo "Hello from Bash!"
for i in 1 2 3 4 5; do
  echo "Step ${'$'}i"
done
"""
    ),
    JSON(
        id = "json", label = "JSON", ext = "json", accentHex = "#A78BFA",
        offlineCapable = true, wandboxCompiler = null, wandboxFallback = null,
        template = """{
  "app": "Day Coder",
  "modes": ["Offline Interpreter", "Online Wandbox Compiler"],
  "languages": 12
}
"""
    );

    companion object {
        fun fromId(id: String): CodeLanguage = entries.firstOrNull { it.id == id } ?: C
        fun fromFileName(name: String): CodeLanguage {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { it.ext == ext } ?: when (ext) {
                "cc", "cxx", "hpp", "h" -> CPP
                "htm" -> HTML
                "mjs", "cjs" -> JAVASCRIPT
                "zsh" -> BASH
                else -> PYTHON
            }
        }
    }

    fun activeEngineHint(
        mode: RunMode,
        nativeCAvailable: Boolean,
        nativePythonAvailable: Boolean,
        offlineTsAvailable: Boolean
    ): String {
        val online = when (mode) {
            RunMode.ONLINE -> wandboxCompiler != null
            RunMode.OFFLINE -> false
            RunMode.AUTO -> when (this) {
                TYPESCRIPT -> !offlineTsAvailable
                else -> !offlineCapable && wandboxCompiler != null
            }
        }
        if (online) {
            return when (this) {
                GO -> "Online Go (go.dev Playground)"
                RUST -> "Online Rust (rust-lang Playground)"
                BASH -> "Online Bash (Wandbox)"
                JAVA -> "Online Java (JDK 21 · Wandbox/Godbolt)"
                TYPESCRIPT -> "Online TypeScript (Wandbox)"
                else -> "Online ${label} (${wandboxCompiler ?: "cloud"})"
            }
        }
        return when (this) {
            C -> if (nativeCAvailable) "Offline C (TinyCC + Full Bionic)" else "Offline C (Core Subset)"
            CPP -> "Offline C++ (Core Subset · Online for GCC 13)"
            JAVA -> "Offline Java (Core Subset · Online for JDK 21)"
            PYTHON -> if (nativePythonAvailable) "Offline Python 3.14 (Full CPython)" else "Offline Python (Core Subset)"
            JAVASCRIPT -> "Offline JS (ES6+ WebView)"
            TYPESCRIPT -> if (offlineTsAvailable) "Offline TS (tsc 5.6 + WebView)" else "Requires Online mode"
            HTML -> "Offline HTML/CSS/JS Preview"
            SQL -> "Offline SQLite (Full built-in)"
            JSON -> "Offline JSON Validator"
            else -> "Requires Online mode"
        }
    }
}

enum class RunMode(val label: String) {
    AUTO("Auto"),
    OFFLINE("Offline"),
    ONLINE("Online")
}

data class CodeFile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val language: CodeLanguage,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class CodeRunResult(
    val output: String,
    val error: String = "",
    val elapsedMs: Long = 0L,
    val engineLabel: String = "",
    val isInfo: Boolean = false
)

class CodeRepository(context: Context) {
    private val dir = File(context.filesDir, "workspace").apply { mkdirs() }
    private val storeFile = File(dir, "files.json")
    private val prefsFile = File(dir, "prefs.json")

    fun loadFiles(): List<CodeFile> {
        val loaded = runCatching {
            if (!storeFile.exists()) return@runCatching emptyList()
            val arr = JSONArray(storeFile.readText(Charsets.UTF_8))
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                CodeFile(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    name = o.optString("name", "main.c"),
                    language = CodeLanguage.fromId(o.optString("lang", "c")),
                    content = o.optString("content", ""),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
        if (loaded.isNotEmpty()) return loaded
        val starters = listOf(
            CodeFile(name = "main.c", language = CodeLanguage.C, content = CodeLanguage.C.template),
            CodeFile(name = "main.cpp", language = CodeLanguage.CPP, content = CodeLanguage.CPP.template),
            CodeFile(name = "Main.java", language = CodeLanguage.JAVA, content = CodeLanguage.JAVA.template),
            CodeFile(name = "hello.py", language = CodeLanguage.PYTHON, content = CodeLanguage.PYTHON.template),
            CodeFile(name = "app.js", language = CodeLanguage.JAVASCRIPT, content = CodeLanguage.JAVASCRIPT.template),
            CodeFile(name = "index.html", language = CodeLanguage.HTML, content = CodeLanguage.HTML.template),
            CodeFile(name = "query.sql", language = CodeLanguage.SQL, content = CodeLanguage.SQL.template)
        )
        saveFiles(starters)
        return starters
    }

    fun saveFiles(files: List<CodeFile>) {
        runCatching {
            val arr = JSONArray()
            files.forEach { f ->
                arr.put(
                    JSONObject()
                        .put("id", f.id)
                        .put("name", f.name)
                        .put("lang", f.language.id)
                        .put("content", f.content)
                        .put("updatedAt", f.updatedAt)
                )
            }
            storeFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    fun loadPrefs(): Triple<Boolean, RunMode, Int> = runCatching {
        if (!prefsFile.exists()) return Triple(true, RunMode.AUTO, 13)
        val o = JSONObject(prefsFile.readText())
        Triple(
            o.optBoolean("darkMode", true),
            RunMode.entries.firstOrNull { it.name == o.optString("runMode") } ?: RunMode.AUTO,
            o.optInt("fontSize", 13).coerceIn(10, 22)
        )
    }.getOrDefault(Triple(true, RunMode.AUTO, 13))

    fun savePrefs(darkMode: Boolean, runMode: RunMode, fontSize: Int) {
        runCatching {
            prefsFile.writeText(
                JSONObject()
                    .put("darkMode", darkMode)
                    .put("runMode", runMode.name)
                    .put("fontSize", fontSize)
                    .toString()
            )
        }
    }
}

object LocalDbRunner {
    fun runSql(sql: String): CodeRunResult {
        val start = System.currentTimeMillis()
        var db: SQLiteDatabase? = null
        return try {
            db = SQLiteDatabase.create(null)
            val stmts = splitSql(sql)
            val out = StringBuilder()
            for (raw in stmts) {
                val s = raw.trim()
                if (s.isEmpty()) continue
                val up = s.uppercase()
                if (up.startsWith("SELECT") || up.startsWith("PRAGMA") || up.startsWith("WITH") || up.startsWith("EXPLAIN")) {
                    db.rawQuery(s, null).use { c ->
                        val cols = c.columnNames
                        val rows = mutableListOf<List<String>>()
                        while (c.moveToNext() && rows.size < 200) {
                            rows.add(cols.indices.map { i -> if (c.isNull(i)) "NULL" else c.getString(i).orEmpty() })
                        }
                        if (cols.isNotEmpty()) {
                            val widths = cols.indices.map { i -> maxOf(cols[i].length, rows.maxOfOrNull { it[i].length } ?: 0).coerceAtMost(28) }
                            fun fmt(r: List<String>) = r.indices.joinToString(" | ") { i -> r[i].take(28).padEnd(widths[i]) }
                            out.append(fmt(cols.toList())).append("\n")
                            out.append(widths.joinToString("-+-") { "-".repeat(it) }).append("\n")
                            rows.forEach { out.append(fmt(it)).append("\n") }
                            out.append("(${rows.size} row${if (rows.size == 1) "" else "s"})\n\n")
                        }
                    }
                } else {
                    db.execSQL(s)
                    out.append("OK: ").append(s.lines().first().take(64)).append("\n")
                }
            }
            CodeRunResult(out.toString().trimEnd().ifEmpty { "Executed." }, "", System.currentTimeMillis() - start, "Offline SQLite")
        } catch (e: Exception) {
            CodeRunResult("", e.localizedMessage ?: "SQL error", System.currentTimeMillis() - start, "Offline SQLite")
        } finally {
            runCatching { db?.close() }
        }
    }

    private fun splitSql(sql: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inS = false; var inD = false; var i = 0
        while (i < sql.length) {
            val ch = sql[i]
            if (!inS && !inD && ch == '-' && i + 1 < sql.length && sql[i + 1] == '-') {
                while (i < sql.length && sql[i] != '\n') i++; continue
            }
            if (!inS && !inD && ch == '/' && i + 1 < sql.length && sql[i + 1] == '*') {
                val end = sql.indexOf("*/", i + 2)
                i = if (end == -1) sql.length else end + 2
                continue
            }
            if (ch == '\'' && !inD) inS = !inS
            else if (ch == '"' && !inS) inD = !inD
            if (ch == ';' && !inS && !inD) { out.add(cur.toString()); cur.setLength(0) } else cur.append(ch)
            i++
        }
        if (cur.isNotBlank()) out.add(cur.toString())
        return out
    }

    fun validateJson(raw: String): CodeRunResult {
        val t0 = System.currentTimeMillis()
        val tr = raw.trim()
        if (tr.isEmpty()) return CodeRunResult("", "Empty JSON", 0L, "Offline JSON")
        return try {
            val pretty = when {
                tr.startsWith("{") -> JSONObject(tr).toString(2)
                tr.startsWith("[") -> JSONArray(tr).toString(2)
                else -> error("Must start with '{' or '['")
            }
            CodeRunResult("Valid JSON!\n\n$pretty", "", System.currentTimeMillis() - t0, "Offline JSON")
        } catch (e: Exception) {
            CodeRunResult("", e.localizedMessage ?: "Invalid JSON", System.currentTimeMillis() - t0, "Offline JSON")
        }
    }
}

object SyntaxHighlighter {
    private val KW = mapOf(
        CodeLanguage.C to setOf("auto", "break", "case", "const", "continue", "default", "do", "else", "enum", "extern", "for", "goto", "if", "inline", "register", "restrict", "return", "sizeof", "static", "struct", "switch", "typedef", "union", "volatile", "while", "NULL"),
        CodeLanguage.CPP to setOf("alignas", "alignof", "auto", "break", "case", "catch", "class", "const", "constexpr", "continue", "default", "delete", "do", "else", "enum", "explicit", "extern", "false", "for", "friend", "goto", "if", "inline", "namespace", "new", "noexcept", "nullptr", "operator", "override", "private", "protected", "public", "return", "sizeof", "static", "struct", "switch", "template", "this", "throw", "true", "try", "typedef", "typename", "using", "virtual", "volatile", "while", "cout", "cin", "cerr", "endl", "std"),
        CodeLanguage.JAVA to setOf("abstract", "assert", "break", "case", "catch", "class", "continue", "default", "do", "else", "enum", "extends", "final", "finally", "for", "if", "implements", "import", "instanceof", "interface", "native", "new", "null", "package", "private", "protected", "public", "return", "static", "super", "switch", "synchronized", "this", "throw", "throws", "transient", "true", "false", "try", "volatile", "while", "var"),
        CodeLanguage.PYTHON to setOf("False", "None", "True", "and", "as", "assert", "async", "await", "break", "class", "continue", "def", "del", "elif", "else", "except", "finally", "for", "from", "global", "if", "import", "in", "is", "lambda", "nonlocal", "not", "or", "pass", "raise", "return", "try", "while", "with", "yield", "self", "match", "case"),
        CodeLanguage.JAVASCRIPT to setOf("async", "await", "break", "case", "catch", "class", "const", "continue", "debugger", "default", "delete", "do", "else", "export", "extends", "false", "finally", "for", "function", "if", "import", "in", "instanceof", "let", "new", "null", "of", "return", "static", "super", "switch", "this", "throw", "true", "try", "typeof", "undefined", "var", "void", "while", "yield"),
        CodeLanguage.TYPESCRIPT to setOf("abstract", "as", "async", "await", "break", "case", "catch", "class", "const", "continue", "declare", "default", "do", "else", "enum", "export", "extends", "false", "finally", "for", "from", "function", "if", "implements", "import", "in", "interface", "keyof", "let", "namespace", "new", "null", "of", "private", "protected", "public", "readonly", "return", "static", "super", "switch", "this", "throw", "true", "try", "type", "typeof", "undefined", "var", "while", "yield"),
        CodeLanguage.GO to setOf("break", "case", "chan", "const", "continue", "default", "defer", "else", "fallthrough", "false", "for", "func", "go", "goto", "if", "import", "interface", "map", "nil", "package", "range", "return", "select", "struct", "switch", "true", "type", "var"),
        CodeLanguage.RUST to setOf("as", "async", "await", "break", "const", "continue", "crate", "dyn", "else", "enum", "extern", "false", "fn", "for", "if", "impl", "in", "let", "loop", "match", "mod", "move", "mut", "pub", "ref", "return", "self", "Self", "static", "struct", "super", "trait", "true", "type", "unsafe", "use", "where", "while"),
        CodeLanguage.SQL to setOf("SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE", "DROP", "ALTER", "PRIMARY", "KEY", "FOREIGN", "REFERENCES", "NOT", "NULL", "AND", "OR", "ORDER", "BY", "ASC", "DESC", "GROUP", "HAVING", "LIMIT", "OFFSET", "JOIN", "LEFT", "RIGHT", "INNER", "OUTER", "ON", "AS", "DISTINCT", "UNION", "EXISTS", "BETWEEN", "LIKE", "IN", "IS", "CASE", "WHEN", "THEN", "ELSE", "END", "PRAGMA", "WITH", "EXPLAIN", "INDEX", "UNIQUE", "DEFAULT"),
        CodeLanguage.BASH to setOf("if", "then", "elif", "else", "fi", "for", "in", "do", "done", "while", "until", "case", "esac", "function", "return", "exit", "export", "local", "echo", "printf", "read", "cd", "ls", "grep", "sed", "awk", "cat", "chmod", "mkdir", "rm", "cp", "mv", "true", "false", "unset", "source"),
        CodeLanguage.JSON to setOf("true", "false", "null"),
        CodeLanguage.HTML to emptySet()
    )

    private val TYPES = mapOf(
        CodeLanguage.C to setOf("int", "float", "double", "char", "void", "long", "short", "unsigned", "signed", "size_t", "ssize_t", "uint8_t", "uint16_t", "uint32_t", "uint64_t", "int8_t", "int16_t", "int32_t", "int64_t", "bool", "FILE"),
        CodeLanguage.CPP to setOf("int", "float", "double", "char", "void", "bool", "long", "short", "unsigned", "signed", "size_t", "string", "vector", "map", "unordered_map", "set", "pair", "queue", "stack", "array", "unique_ptr", "shared_ptr"),
        CodeLanguage.JAVA to setOf("int", "long", "double", "float", "boolean", "char", "byte", "short", "void", "String", "Integer", "Long", "Double", "Boolean", "Object", "List", "ArrayList", "Map", "HashMap", "Set", "HashSet", "Scanner", "System", "Math"),
        CodeLanguage.PYTHON to setOf("int", "float", "str", "bool", "list", "dict", "set", "tuple", "bytes", "object", "Exception"),
        CodeLanguage.TYPESCRIPT to setOf("number", "string", "boolean", "any", "void", "never", "unknown", "object", "Promise", "Array", "Record"),
        CodeLanguage.GO to setOf("int", "int8", "int16", "int32", "int64", "uint", "uint8", "uint16", "uint32", "uint64", "float32", "float64", "string", "bool", "byte", "rune", "error"),
        CodeLanguage.RUST to setOf("i8", "i16", "i32", "i64", "i128", "isize", "u8", "u16", "u32", "u64", "u128", "usize", "f32", "f64", "bool", "char", "str", "String", "Vec", "Option", "Result", "Some", "None", "Ok", "Err", "Box"),
        CodeLanguage.SQL to setOf("INTEGER", "INT", "TEXT", "REAL", "BLOB", "NUMERIC", "VARCHAR", "CHAR", "BOOLEAN", "DATE", "DATETIME", "COUNT", "SUM", "AVG", "MIN", "MAX", "COALESCE")
    )

    fun highlight(
        code: String,
        lang: CodeLanguage,
        isDark: Boolean,
        cursorOffset: Int = -1,
        highlightActiveLine: Boolean = true,
        searchMatches: List<IntRange> = emptyList(),
        activeMatchIdx: Int = -1
    ): AnnotatedString {
        val kwColor = if (isDark) Color(0xFF38BDF8) else Color(0xFF0369A1)
        val typeColor = if (isDark) Color(0xFF4EC9B0) else Color(0xFF0F766E)
        val fnColor = if (isDark) Color(0xFFDCDCAA) else Color(0xFF854D0E)
        val strColor = if (isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
        val cmtColor = if (isDark) Color(0xFF64748B) else Color(0xFF7B93A0)
        val numColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
        val dirColor = if (isDark) Color(0xFFC084FC) else Color(0xFF7C3AED)
        val tagColor = if (isDark) Color(0xFFFB7185) else Color(0xFFBE123C)
        val attrColor = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
        val opColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
        val activeLineBg = if (isDark) Color(0x1822D3EE) else Color(0x1400899D)
        val bracketBg = if (isDark) Color(0x3D22D3EE) else Color(0x3300899D)
        val badBracketBg = Color(0x44EF4444)
        val matchBg = if (isDark) Color(0x55FBBF24) else Color(0x44F59E0B)
        val activeMatchBg = if (isDark) Color(0x8822D3EE) else Color(0x6606B6D4)

        val kwSet = KW[lang].orEmpty()
        val typeSet = TYPES[lang].orEmpty()
        val isSql = lang == CodeLanguage.SQL
        val hashComment = lang == CodeLanguage.PYTHON || lang == CodeLanguage.BASH
        val slashComment = lang !in listOf(CodeLanguage.PYTHON, CodeLanguage.BASH, CodeLanguage.SQL, CodeLanguage.HTML, CodeLanguage.JSON)

        return buildAnnotatedString {
            append(code)
            val n = code.length

            // Current line subtle highlight
            if (highlightActiveLine && cursorOffset in 0..n && n > 0) {
                val range = CodeEditorEngine.currentLineRange(code, cursorOffset)
                if (range.last > range.first) {
                    addStyle(SpanStyle(background = activeLineBg), range.first, range.last)
                }
            }

            // Search matches highlight
            searchMatches.forEachIndexed { idx, r ->
                val s = r.first.coerceIn(0, n)
                val e = (r.last + 1).coerceIn(s, n)
                if (e > s) {
                    addStyle(SpanStyle(background = if (idx == activeMatchIdx) activeMatchBg else matchBg), s, e)
                }
            }

            var i = 0
            while (i < n) {
                val ch = code[i]

                // Line comments
                if ((hashComment && ch == '#') ||
                    (slashComment && ch == '/' && i + 1 < n && code[i + 1] == '/') ||
                    (isSql && ch == '-' && i + 1 < n && code[i + 1] == '-')
                ) {
                    val s = i; while (i < n && code[i] != '\n') i++
                    addStyle(SpanStyle(color = cmtColor, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), s, i)
                    continue
                }

                // Block comments
                if (slashComment && ch == '/' && i + 1 < n && code[i + 1] == '*') {
                    val s = i; val e = code.indexOf("*/", i + 2)
                    i = if (e == -1) n else e + 2
                    addStyle(SpanStyle(color = cmtColor, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), s, i)
                    continue
                }

                // HTML comments, tags, attributes, attribute values
                if (lang == CodeLanguage.HTML && ch == '<') {
                    if (code.startsWith("<!--", i)) {
                        val e = code.indexOf("-->", i + 4)
                        val stop = if (e == -1) n else e + 3
                        addStyle(SpanStyle(color = cmtColor, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), i, stop)
                        i = stop; continue
                    }
                    val s = i; i++
                    if (i < n && code[i] == '/') i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '-' || code[i] == '!')) i++
                    addStyle(SpanStyle(color = tagColor, fontWeight = FontWeight.SemiBold), s, i)
                    // Parse attributes inside tag
                    while (i < n && code[i] != '>') {
                        if (code[i] == '"' || code[i] == '\'') {
                            val q = code[i]; val vs = i; i++
                            while (i < n && code[i] != q) i++
                            if (i < n) i++
                            addStyle(SpanStyle(color = strColor), vs, i)
                        } else if (code[i].isLetter() || code[i] == '-' || code[i] == ':') {
                            val as_ = i
                            while (i < n && (code[i].isLetterOrDigit() || code[i] == '-' || code[i] == ':' || code[i] == '_')) i++
                            addStyle(SpanStyle(color = attrColor), as_, i)
                        } else {
                            i++
                        }
                    }
                    if (i < n && code[i] == '>') {
                        addStyle(SpanStyle(color = tagColor), i, i + 1)
                        i++
                    }
                    continue
                }

                // C/C++ preprocessor directives (#include <stdio.h>, #define ...)
                if ((lang == CodeLanguage.C || lang == CodeLanguage.CPP) && ch == '#') {
                    val s = i; i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                    val directive = code.substring(s, i)
                    addStyle(SpanStyle(color = dirColor, fontWeight = FontWeight.SemiBold), s, i)
                    if (directive == "#include") {
                        while (i < n && (code[i] == ' ' || code[i] == '\t')) i++
                        if (i < n && (code[i] == '<' || code[i] == '"')) {
                            val close = if (code[i] == '<') '>' else '"'
                            val hs = i; i++
                            while (i < n && code[i] != close && code[i] != '\n') i++
                            if (i < n && code[i] == close) i++
                            addStyle(SpanStyle(color = strColor), hs, i)
                        }
                    }
                    continue
                }

                // Decorators / annotations
                if (ch == '@' && (lang == CodeLanguage.PYTHON || lang == CodeLanguage.JAVA || lang == CodeLanguage.TYPESCRIPT)) {
                    val s = i; i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '_' || code[i] == '.')) i++
                    addStyle(SpanStyle(color = dirColor, fontWeight = FontWeight.Medium), s, i)
                    continue
                }

                // Python triple-quoted strings (""" / ''')
                if (lang == CodeLanguage.PYTHON &&
                    (code.startsWith("\"\"\"", i) || code.startsWith("'''", i))
                ) {
                    val delim = code.substring(i, i + 3)
                    val s = i; i += 3
                    val end = code.indexOf(delim, i)
                    i = if (end == -1) n else end + 3
                    addStyle(SpanStyle(color = strColor), s, i)
                    continue
                }

                // Strings (with optional Python r/f/b prefix)
                val pyStrPrefix = lang == CodeLanguage.PYTHON && ch in "rRfFbBuU" &&
                    i + 1 < n && (code[i + 1] == '"' || code[i + 1] == '\'') &&
                    (i == 0 || (!code[i - 1].isLetterOrDigit() && code[i - 1] != '_'))
                if (pyStrPrefix) {
                    val s = i; i++
                    val q = code[i]
                    if (code.startsWith("$q$q$q", i)) {
                        i += 3
                        val end = code.indexOf("$q$q$q", i)
                        i = if (end == -1) n else end + 3
                    } else {
                        i++
                        while (i < n && code[i] != q && code[i] != '\n') {
                            if (code[i] == '\\' && i + 1 < n) i += 2 else i++
                        }
                        if (i < n && code[i] == q) i++
                    }
                    addStyle(SpanStyle(color = strColor), s, i)
                    continue
                }

                if (ch == '"' || ch == '\'' || ((lang == CodeLanguage.JAVASCRIPT || lang == CodeLanguage.TYPESCRIPT) && ch == '`')) {
                    val q = ch; val s = i; i++
                    val allowMultiline = (q == '`')
                    while (i < n && code[i] != q && (allowMultiline || code[i] != '\n')) {
                        if (code[i] == '\\' && i + 1 < n) i += 2 else i++
                    }
                    if (i < n && code[i] == q) i++
                    addStyle(SpanStyle(color = strColor), s, i)
                    continue
                }

                // Numbers (decimal, hex, binary, octal, floats, suffixes)
                if (ch.isDigit() && (i == 0 || (!code[i - 1].isLetterOrDigit() && code[i - 1] != '_'))) {
                    val s = i; i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '.' || code[i] == '_')) i++
                    addStyle(SpanStyle(color = numColor), s, i)
                    continue
                }

                // Identifiers, keywords, types, function calls
                if (ch.isLetter() || ch == '_') {
                    val s = i; i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                    val w = code.substring(s, i)
                    val isRustMacro = lang == CodeLanguage.RUST && i < n && code[i] == '!'
                    if (isRustMacro) i++
                    var j = i
                    while (j < n && code[j] == ' ') j++
                    val isCall = j < n && code[j] == '('

                    when {
                        w in kwSet || (isSql && w.uppercase() in kwSet) ->
                            addStyle(SpanStyle(color = kwColor, fontWeight = FontWeight.SemiBold), s, i)
                        w in typeSet || (isSql && w.uppercase() in typeSet) ->
                            addStyle(SpanStyle(color = typeColor), s, i)
                        isCall || isRustMacro ->
                            addStyle(SpanStyle(color = fnColor), s, i)
                    }
                    continue
                }

                // JSON keys styling
                if (ch in "=+-*/%&|^!<>?:") {
                    addStyle(SpanStyle(color = opColor), i, i + 1)
                }
                i++
            }

            // Matching bracket pair highlight
            if (cursorOffset in 0..n) {
                val match = CodeEditorEngine.findMatchingBracket(code, cursorOffset)
                if (match != null) {
                    val (a, b) = match
                    if (a in 0 until n) {
                        val bg = if (b >= 0) bracketBg else badBracketBg
                        addStyle(SpanStyle(background = bg, fontWeight = FontWeight.Bold), a, a + 1)
                    }
                    if (b in 0 until n) {
                        addStyle(SpanStyle(background = bracketBg, fontWeight = FontWeight.Bold), b, b + 1)
                    }
                }
            }
        }
    }
}
