package com.codestudio.app.engine

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class UpdateCheckResult(
    val latestTag: String,
    val releaseUrl: String,
    val hasUpdate: Boolean,
    val notes: String = "",
    val error: String = ""
)

/**
 * Resilient Multi-Provider Online Compiler Client (zero API key needed):
 *  - Go: Official Go Playground (go.dev/_/compile) -> Wandbox fallback
 *  - Rust: Official Rust Playground (play.rust-lang.org/execute) -> Godbolt -> Wandbox fallback
 *  - Java: Auto-strips `public` from `public class <Name>` (Wandbox/Godbolt use prog.java/example.java)
 *          -> Wandbox -> Godbolt fallback
 *  - C / C++ / Python / JS / SQL / TS / Bash: Wandbox -> Wandbox fallback -> Godbolt fallback
 */
object OnlineCodeRunner {
    private const val WANDBOX_ENDPOINT = "https://wandbox.org/api/compile.json"
    private const val GO_PLAYGROUND_ENDPOINT = "https://go.dev/_/compile?backend="
    private const val RUST_PLAYGROUND_ENDPOINT = "https://play.rust-lang.org/execute"
    private const val GODBOLT_BASE = "https://godbolt.org/api/compiler"
    const val GITHUB_REPO_URL = "https://github.com/RaceAnime/day-coder"
    private const val RELEASES_API = "https://api.github.com/repos/RaceAnime/day-coder/releases/latest"
    private const val USER_AGENT = "DayCoderAndroid/4.2.0"

    private val GODBOLT_MAP = mapOf(
        CodeLanguage.C to ("c" to "cg141"),
        CodeLanguage.CPP to ("c++" to "g141"),
        CodeLanguage.PYTHON to ("python" to "python313"),
        CodeLanguage.JAVA to ("java" to "java2102"),
        CodeLanguage.RUST to ("rust" to "r1990")
    )

    private fun prepareJavaSource(code: String): String {
        // Wandbox saves Java as prog.java and Godbolt as example.java, so `public class Main` fails javac.
        return Regex("""\bpublic\s+(final\s+|abstract\s+)?class\s+""").replaceFirst(code, "$1class ")
    }

    fun execute(language: CodeLanguage, code: String, stdin: String = ""): CodeRunResult {
        val preparedCode = if (language == CodeLanguage.JAVA) prepareJavaSource(code) else code
        val errors = mutableListOf<String>()

        fun isInfraFailure(r: CodeRunResult): Boolean =
            r.engineLabel.contains("unreachable", ignoreCase = true) ||
                r.engineLabel.contains("HTTP ", ignoreCase = true) ||
                (r.error.contains("compiler", ignoreCase = true) && r.error.contains("not found", ignoreCase = true))

        when (language) {
            CodeLanguage.HTML, CodeLanguage.JSON -> {
                return CodeRunResult("", "${language.label} runs locally in Offline/Preview mode.", 0L, "Local")
            }
            CodeLanguage.GO -> {
                val goRes = runGoPlayground(code)
                if (!isInfraFailure(goRes)) return goRes
                errors += goRes.error
            }
            CodeLanguage.RUST -> {
                val rustRes = runRustPlayground(code)
                if (!isInfraFailure(rustRes)) return rustRes
                errors += rustRes.error
                GODBOLT_MAP[language]?.let { (gbLang, gbId) ->
                    val gbRes = runGodbolt(gbLang, gbId, code, stdin, language.label)
                    if (!isInfraFailure(gbRes)) return gbRes
                    errors += gbRes.error
                }
            }
            else -> {}
        }

        val primary = language.wandboxCompiler
        if (primary != null) {
            val first = runWithWandbox(primary, preparedCode, stdin, language.label)
            if (!isInfraFailure(first)) return first
            errors += first.error

            val fallback = language.wandboxFallback
            if (fallback != null) {
                val second = runWithWandbox(fallback, preparedCode, stdin, language.label)
                if (!isInfraFailure(second)) return second
                errors += second.error
            }
        }

        // Godbolt fallback for C, C++, Python, Java (and Go/Rust if not tried)
        if (language != CodeLanguage.RUST) {
            GODBOLT_MAP[language]?.let { (gbLang, gbId) ->
                val gbRes = runGodbolt(gbLang, gbId, preparedCode, stdin, language.label)
                if (!isInfraFailure(gbRes)) return gbRes
                errors += gbRes.error
            }
        }

        return CodeRunResult(
            output = "",
            error = "Online ${language.label} failed: ${errors.firstOrNull() ?: "No internet connection"}\nTip: Check your connection or switch to Offline mode where available.",
            elapsedMs = 0L,
            engineLabel = "Online (unreachable)"
        )
    }

    private fun runGoPlayground(code: String): CodeRunResult {
        val t0 = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            val form = "version=2&withVet=false&body=${URLEncoder.encode(code, "UTF-8")}"
            conn = (URL(GO_PLAYGROUND_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val httpCode = conn.responseCode
            val stream = if (httpCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (httpCode !in 200..299) {
                return CodeRunResult("", "Go Playground HTTP $httpCode: ${body.take(240)}", System.currentTimeMillis() - t0, "Online (HTTP $httpCode)")
            }
            val json = JSONObject(body)
            val err = json.optString("Errors")
            val events = json.optJSONArray("Events") ?: JSONArray()
            val outSb = StringBuilder()
            val errSb = StringBuilder()
            if (err.isNotEmpty()) errSb.append(err).append("\n")
            for (i in 0 until events.length()) {
                val ev = events.optJSONObject(i) ?: continue
                val msg = ev.optString("Message")
                if (ev.optString("Kind") == "stderr") errSb.append(msg) else outSb.append(msg)
            }
            val outText = outSb.toString().trimEnd()
            val errText = errSb.toString().trimEnd()
            CodeRunResult(
                output = outText.ifEmpty { if (errText.isEmpty()) "(No output — exit code 0)" else "" },
                error = errText,
                elapsedMs = System.currentTimeMillis() - t0,
                engineLabel = "Online · go.dev"
            )
        } catch (e: Exception) {
            CodeRunResult("", e.localizedMessage ?: "Go Playground unreachable", System.currentTimeMillis() - t0, "Online (unreachable)")
        } finally {
            conn?.disconnect()
        }
    }

    private fun runRustPlayground(code: String): CodeRunResult {
        val t0 = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            val payload = JSONObject()
                .put("channel", "stable")
                .put("mode", "debug")
                .put("edition", "2021")
                .put("crateType", "bin")
                .put("tests", false)
                .put("code", code)
                .put("backtrace", false)
                .toString()
            conn = (URL(RUST_PLAYGROUND_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 25000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val httpCode = conn.responseCode
            val stream = if (httpCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (httpCode !in 200..299) {
                return CodeRunResult("", "Rust Playground HTTP $httpCode: ${body.take(240)}", System.currentTimeMillis() - t0, "Online (HTTP $httpCode)")
            }
            val json = JSONObject(body)
            val success = json.optBoolean("success", false)
            val stdout = json.optString("stdout").trimEnd()
            val stderr = json.optString("stderr").trimEnd()
            CodeRunResult(
                output = stdout.ifEmpty { if (success && stderr.isEmpty()) "(No output — exit code 0)" else "" },
                error = if (success && stdout.isNotEmpty() && stderr.lines().all { it.contains("Compiling") || it.contains("Finished") || it.contains("Running") || it.isBlank() }) "" else stderr,
                elapsedMs = System.currentTimeMillis() - t0,
                engineLabel = "Online · rust-lang"
            )
        } catch (e: Exception) {
            CodeRunResult("", e.localizedMessage ?: "Rust Playground unreachable", System.currentTimeMillis() - t0, "Online (unreachable)")
        } finally {
            conn?.disconnect()
        }
    }

    private fun runGodbolt(gbLang: String, gbId: String, code: String, stdin: String, langLabel: String): CodeRunResult {
        val t0 = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            val payload = JSONObject()
                .put("source", code)
                .put("lang", gbLang)
                .put("allowStoreCodeDebug", false)
                .put(
                    "options",
                    JSONObject()
                        .put("userArguments", "")
                        .put("executeParameters", JSONObject().put("args", "").put("stdin", stdin))
                        .put("compilerOptions", JSONObject().put("executorRequest", true))
                        .put("filters", JSONObject().put("execute", true))
                )
                .toString()
            conn = (URL("$GODBOLT_BASE/$gbId/compile").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val httpCode = conn.responseCode
            val stream = if (httpCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (httpCode !in 200..299) {
                return CodeRunResult("", "Godbolt HTTP $httpCode: ${body.take(240)}", System.currentTimeMillis() - t0, "Online (HTTP $httpCode)")
            }
            val json = JSONObject(body)
            val exitCode = json.optInt("code", 0)
            fun joinLines(arr: JSONArray?): String {
                if (arr == null) return ""
                val sb = StringBuilder()
                for (i in 0 until arr.length()) {
                    sb.append(arr.optJSONObject(i)?.optString("text").orEmpty()).append("\n")
                }
                return sb.toString().trimEnd()
            }
            val outText = joinLines(json.optJSONArray("stdout"))
            val errText = joinLines(json.optJSONArray("stderr"))
            val buildErr = joinLines(json.optJSONObject("buildResult")?.optJSONArray("stderr"))
            val fullErr = listOf(buildErr, errText).filter { it.isNotEmpty() }.joinToString("\n")
            CodeRunResult(
                output = outText.ifEmpty { if (fullErr.isEmpty()) "(No output — exit code $exitCode)" else "" },
                error = fullErr,
                elapsedMs = System.currentTimeMillis() - t0,
                engineLabel = "Online · Godbolt ($gbId)"
            )
        } catch (e: Exception) {
            CodeRunResult("", "Online $langLabel (Godbolt): ${e.localizedMessage ?: "unreachable"}", System.currentTimeMillis() - t0, "Online (unreachable)")
        } finally {
            conn?.disconnect()
        }
    }

    private fun runWithWandbox(compiler: String, code: String, stdin: String, langLabel: String): CodeRunResult {
        val t0 = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            val payload = JSONObject()
                .put("compiler", compiler)
                .put("code", code)
                .put("stdin", stdin)
                .put("save", false)
                .toString()

            conn = (URL(WANDBOX_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 9000
                readTimeout = 25000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }

            val httpCode = conn.responseCode
            val stream = if (httpCode in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()

            if (httpCode !in 200..299) {
                return CodeRunResult("", "HTTP $httpCode: ${body.take(300)}", System.currentTimeMillis() - t0, "Online (HTTP $httpCode)")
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
                error = "Online $langLabel failed: ${e.localizedMessage ?: "No internet connection"}",
                elapsedMs = System.currentTimeMillis() - t0,
                engineLabel = "Online (unreachable)"
            )
        } finally {
            conn?.disconnect()
        }
    }

    fun checkForUpdates(currentVersion: String): UpdateCheckResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(RELEASES_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() } }.orEmpty()
            if (code !in 200..299) {
                return UpdateCheckResult("", "$GITHUB_REPO_URL/releases", false, error = "GitHub returned HTTP $code")
            }
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").trim()
            val url = json.optString("html_url", "$GITHUB_REPO_URL/releases")
            val notes = json.optString("body", "").take(300)
            val hasNewer = isNewerVersion(tag, currentVersion)
            UpdateCheckResult(tag, url, hasNewer, notes)
        } catch (e: Exception) {
            UpdateCheckResult("", "$GITHUB_REPO_URL/releases", false, error = e.localizedMessage ?: "Could not reach GitHub")
        } finally {
            conn?.disconnect()
        }
    }

    private fun isNewerVersion(remoteTag: String, localVer: String): Boolean {
        val r = remoteTag.trimStart('v', 'V').split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val l = localVer.trimStart('v', 'V').split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val n = maxOf(r.size, l.size)
        for (i in 0 until n) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }
}
