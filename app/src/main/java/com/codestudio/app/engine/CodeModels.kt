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
console.log(greet("Code Studio"));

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
        offlineCapable = false, wandboxCompiler = "typescript-5.6.2", wandboxFallback = null,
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
  "app": "Code Studio",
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
        CodeLanguage.C to setOf("int", "float", "double", "char", "void", "long", "short", "unsigned", "signed", "struct", "typedef", "const", "static", "return", "if", "else", "for", "while", "do", "switch", "case", "break", "continue", "default", "sizeof", "NULL", "enum", "union"),
        CodeLanguage.CPP to setOf("int", "float", "double", "char", "void", "bool", "auto", "long", "short", "unsigned", "class", "struct", "public", "private", "protected", "namespace", "using", "template", "typename", "const", "static", "return", "if", "else", "for", "while", "do", "switch", "case", "break", "continue", "new", "delete", "true", "false", "nullptr", "try", "catch", "throw", "virtual", "override", "vector", "string", "cout", "cin", "endl"),
        CodeLanguage.JAVA to setOf("public", "private", "protected", "class", "interface", "extends", "implements", "static", "final", "void", "int", "long", "double", "float", "boolean", "char", "byte", "short", "return", "if", "else", "for", "while", "do", "switch", "case", "break", "continue", "new", "this", "super", "try", "catch", "finally", "throw", "throws", "true", "false", "null", "import", "package", "String", "System"),
        CodeLanguage.PYTHON to setOf("def", "return", "if", "elif", "else", "for", "in", "while", "break", "continue", "pass", "import", "from", "as", "class", "and", "or", "not", "True", "False", "None", "try", "except", "finally", "with", "lambda", "yield", "global", "assert"),
        CodeLanguage.JAVASCRIPT to setOf("const", "let", "var", "function", "return", "if", "else", "for", "while", "do", "switch", "case", "break", "continue", "new", "class", "extends", "import", "export", "from", "true", "false", "null", "undefined", "try", "catch", "finally", "async", "await", "throw", "typeof", "this"),
        CodeLanguage.TYPESCRIPT to setOf("const", "let", "var", "function", "return", "if", "else", "for", "while", "interface", "type", "class", "extends", "implements", "number", "string", "boolean", "any", "void", "true", "false", "null", "import", "export", "async", "await"),
        CodeLanguage.GO to setOf("package", "import", "func", "var", "const", "type", "struct", "interface", "return", "if", "else", "for", "range", "switch", "case", "default", "break", "continue", "go", "defer", "chan", "map", "int", "string", "bool", "float64", "true", "false", "nil"),
        CodeLanguage.RUST to setOf("fn", "let", "mut", "const", "struct", "enum", "impl", "trait", "pub", "use", "mod", "return", "if", "else", "for", "in", "while", "loop", "match", "break", "continue", "true", "false", "Some", "None", "Ok", "Err", "i32", "i64", "f64", "bool", "String", "Vec"),
        CodeLanguage.SQL to setOf("SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "SET", "DELETE", "CREATE", "TABLE", "DROP", "ALTER", "PRIMARY", "KEY", "INTEGER", "INT", "TEXT", "REAL", "NULL", "NOT", "AND", "OR", "ORDER", "BY", "ASC", "DESC", "GROUP", "HAVING", "LIMIT", "JOIN", "LEFT", "INNER", "ON", "AS", "DISTINCT", "COUNT", "SUM", "AVG", "MIN", "MAX"),
        CodeLanguage.BASH to setOf("if", "then", "elif", "else", "fi", "for", "in", "do", "done", "while", "case", "esac", "function", "return", "exit", "export", "local", "echo", "read", "cd", "ls", "grep", "sed", "awk", "cat", "true", "false"),
        CodeLanguage.JSON to setOf("true", "false", "null"),
        CodeLanguage.HTML to emptySet()
    )

    fun highlight(code: String, lang: CodeLanguage, isDark: Boolean): AnnotatedString {
        val kwColor = if (isDark) Color(0xFF38BDF8) else Color(0xFF0369A1)
        val strColor = if (isDark) Color(0xFF86EFAC) else Color(0xFF0F766E)
        val cmtColor = if (isDark) Color(0xFF64748B) else Color(0xFF7B93A0)
        val numColor = if (isDark) Color(0xFFFBBF24) else Color(0xFFB45309)
        val dirColor = if (isDark) Color(0xFFC084FC) else Color(0xFF7C3AED)
        val tagColor = if (isDark) Color(0xFFFB7185) else Color(0xFFBE123C)
        val kwSet = KW[lang].orEmpty()
        val isSql = lang == CodeLanguage.SQL
        val hashComment = lang == CodeLanguage.PYTHON || lang == CodeLanguage.BASH
        val slashComment = lang !in listOf(CodeLanguage.PYTHON, CodeLanguage.BASH, CodeLanguage.SQL, CodeLanguage.HTML, CodeLanguage.JSON)

        return buildAnnotatedString {
            append(code)
            val n = code.length
            var i = 0
            while (i < n) {
                val ch = code[i]
                if ((hashComment && ch == '#') ||
                    (slashComment && ch == '/' && i + 1 < n && code[i + 1] == '/') ||
                    (isSql && ch == '-' && i + 1 < n && code[i + 1] == '-')
                ) {
                    val s = i; while (i < n && code[i] != '\n') i++
                    addStyle(SpanStyle(color = cmtColor), s, i); continue
                }
                if (slashComment && ch == '/' && i + 1 < n && code[i + 1] == '*') {
                    val s = i; val e = code.indexOf("*/", i + 2)
                    i = if (e == -1) n else e + 2
                    addStyle(SpanStyle(color = cmtColor), s, i); continue
                }
                if (lang == CodeLanguage.HTML && ch == '<') {
                    if (code.startsWith("<!--", i)) {
                        val e = code.indexOf("-->", i + 4)
                        val stop = if (e == -1) n else e + 3
                        addStyle(SpanStyle(color = cmtColor), i, stop); i = stop; continue
                    }
                    val s = i; i++
                    if (i < n && code[i] == '/') i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '-' || code[i] == '!')) i++
                    addStyle(SpanStyle(color = tagColor, fontWeight = FontWeight.SemiBold), s, i); continue
                }
                if (((lang == CodeLanguage.C || lang == CodeLanguage.CPP) && ch == '#') || ch == '@') {
                    val s = i; i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                    addStyle(SpanStyle(color = dirColor, fontWeight = FontWeight.Medium), s, i); continue
                }
                if (ch == '"' || ch == '\'' || ((lang == CodeLanguage.JAVASCRIPT || lang == CodeLanguage.TYPESCRIPT) && ch == '`')) {
                    val q = ch; val s = i; i++
                    while (i < n && code[i] != q) { if (code[i] == '\\' && i + 1 < n) i += 2 else i++ }
                    if (i < n) i++
                    addStyle(SpanStyle(color = strColor), s, i); continue
                }
                if (ch.isDigit() && (i == 0 || (!code[i - 1].isLetterOrDigit() && code[i - 1] != '_'))) {
                    val s = i; i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '.')) i++
                    addStyle(SpanStyle(color = numColor), s, i); continue
                }
                if (ch.isLetter() || ch == '_') {
                    val s = i; i++
                    while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
                    val w = code.substring(s, i)
                    if (w in kwSet || (isSql && w.uppercase() in kwSet)) {
                        addStyle(SpanStyle(color = kwColor, fontWeight = FontWeight.SemiBold), s, i)
                    }
                    continue
                }
                i++
            }
        }
    }
}
