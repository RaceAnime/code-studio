package com.codestudio.app.engine

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Online Multi-Language Compiler Client powered by Wandbox (zero API key needed).
 * Supports real GCC 13 (C & C++), OpenJDK 21, CPython 3.13, Node 20, TypeScript,
 * Go, Rust, SQLite 3.46, and Bash with full stdin and compiler error diagnostics.
 */
object OnlineCodeRunner {
    private const val ENDPOINT = "https://wandbox.org/api/compile.json"

    fun execute(language: CodeLanguage, code: String, stdin: String = ""): CodeRunResult {
        val primary = language.wandboxCompiler
            ?: return CodeRunResult("", "${language.label} runs locally in Offline/Preview mode.", 0L, "Local")
        val first = runWithCompiler(primary, code, stdin, language.label)
        val fallback = language.wandboxFallback
        return if (first.error.contains("compiler", ignoreCase = true) && first.error.contains("not found", ignoreCase = true) && fallback != null) {
            runWithCompiler(fallback, code, stdin, language.label)
        } else {
            first
        }
    }

    private fun runWithCompiler(compiler: String, code: String, stdin: String, langLabel: String): CodeRunResult {
        val t0 = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            val payload = JSONObject()
                .put("compiler", compiler)
                .put("code", code)
                .put("stdin", stdin)
                .put("save", false)
                .toString()

            conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", "CodeStudioAndroid/1.0")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val httpCode = conn.responseCode
            val stream = if (httpCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()

            if (httpCode !in 200..299) {
                return CodeRunResult("", "HTTP $httpCode: ${body.take(300)}", System.currentTimeMillis() - t0, "Online ($compiler)")
            }

            val json = JSONObject(body)
            val compOut = json.optString("compiler_output")
            val compErr = json.optString("compiler_error")
            val progOut = json.optString("program_output")
            val progErr = json.optString("program_error")
            val status = json.optString("status", "0")

            val outText = buildString {
                if (progOut.isNotEmpty()) append(progOut)
                if (progOut.isEmpty() && compOut.isNotEmpty()) append(compOut)
            }.trimEnd()

            val errText = buildString {
                if (compErr.isNotEmpty()) append(compErr).append("\n")
                if (progErr.isNotEmpty()) append(progErr)
                if (isEmpty() && status != "0" && status.isNotBlank()) append("Exited with status $status")
            }.trimEnd()

            CodeRunResult(
                output = outText.ifEmpty { if (errText.isEmpty()) "(No output — exit code $status)" else "" },
                error = errText,
                elapsedMs = System.currentTimeMillis() - t0,
                engineLabel = "Online · $compiler"
            )
        } catch (e: Exception) {
            CodeRunResult(
                output = "",
                error = "Online $langLabel failed: ${e.localizedMessage ?: "No internet connection"}\nTip: Switch to Offline mode for instant local execution.",
                elapsedMs = System.currentTimeMillis() - t0,
                engineLabel = "Online (unreachable)"
            )
        } finally {
            conn?.disconnect()
        }
    }
}
