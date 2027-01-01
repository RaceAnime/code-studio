package com.codestudio.app.engine

import android.content.Context
import com.codestudio.app.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream

/**
 * Real 100% offline CPython 3.14.0 runner (PEP 738 official Android build).
 * Runs `libdaypy.so` linked against `libpython3.14.so` with the full Python 3.14
 * standard library (json, re, random, statistics, collections, itertools,
 * functools, datetime, decimal, fractions, heapq, bisect, csv, sqlite3,
 * hashlib, struct, pickle, asyncio, ctypes, math, cmath, zlib, etc.).
 *
 * All native extension modules (`lib-dynload/*.so`) live in nativeLibraryDir as
 * `libpydyn_<mod>.so` (Android 10+ W^X compliant) and are resolved seamlessly via
 * `sitecustomize.py`'s MetaPathFinder.
 */
object NativePythonRunner {

    private const val STDLIB_ASSET = "python314_stdlib.zip"
    private const val STDLIB_DIR = "py314_stdlib"
    private const val BUNDLE_ID = "cpython-3.14.0-arm64-v8a-v1"
    private val stdinExecutor = Executors.newSingleThreadExecutor()

    private val REQUIRED_FILES = listOf(
        "BUNDLE_VERSION",
        "lib/python3.14/os.py",
        "lib/python3.14/re/__init__.py",
        "lib/python3.14/json/__init__.py",
        "lib/python3.14/random.py",
        "lib/python3.14/collections/__init__.py",
        "lib/python3.14/datetime.py",
        "lib/python3.14/sitecustomize.py"
    )

    class Session internal constructor(
        private val process: Process
    ) {
        private val stopped = AtomicBoolean(false)

        fun sendLine(line: String) {
            if (stopped.get()) return
            stdinExecutor.execute {
                runCatching {
                    val out = process.outputStream
                    out.write((line + "\n").toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            }
        }

        fun closeStdin() {
            stdinExecutor.execute {
                runCatching { process.outputStream.close() }
            }
        }

        fun stop() {
            if (stopped.compareAndSet(false, true)) {
                runCatching { process.destroyForcibly() }
            }
        }
    }

    fun isAvailable(context: Context): Boolean {
        val libDir = File(context.applicationInfo.nativeLibraryDir)
        return File(libDir, "libdaypy.so").exists() && File(libDir, "libpython3.14.so").exists()
    }

    private fun isStdlibIntact(dir: File, expectedMarker: String): Boolean {
        val marker = File(dir, ".version")
        if (!dir.isDirectory || !marker.exists()) return false
        if (runCatching { marker.readText().trim() }.getOrNull() != expectedMarker) return false
        return REQUIRED_FILES.all { File(dir, it).isFile }
    }

    @Synchronized
    private fun ensureStdlib(context: Context): File {
        val dir = File(context.filesDir, STDLIB_DIR)
        val expectedMarker = "$BUNDLE_ID:${BuildConfig.VERSION_CODE}"
        if (isStdlibIntact(dir, expectedMarker)) return dir

        val tmpDir = File(context.filesDir, "${STDLIB_DIR}.tmp")
        if (tmpDir.exists()) tmpDir.deleteRecursively()
        tmpDir.mkdirs()
        val baseCanonical = tmpDir.canonicalPath + File.separator

        context.assets.open(STDLIB_ASSET).use { raw ->
            ZipInputStream(raw.buffered()).use { zis ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val outFile = File(tmpDir, entry.name)
                    if (!outFile.canonicalPath.startsWith(baseCanonical)) {
                        zis.closeEntry()
                        continue
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            var read: Int
                            while (zis.read(buf).also { read = it } != -1) {
                                fos.write(buf, 0, read)
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        }
        File(tmpDir, ".version").writeText(expectedMarker)

        if (dir.exists()) dir.deleteRecursively()
        if (!tmpDir.renameTo(dir)) {
            tmpDir.copyRecursively(dir, overwrite = true)
            tmpDir.deleteRecursively()
        }
        return dir
    }

    fun run(
        context: Context,
        code: String,
        initialStdin: String = "",
        onSessionReady: (Session) -> Unit,
        onStdoutChunk: (String) -> Unit,
        onStderrChunk: (String) -> Unit
    ): CodeRunResult {
        val t0 = System.currentTimeMillis()
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val launcher = File(nativeDir, "libdaypy.so")
        if (!launcher.exists()) {
            return CodeRunResult(
                "",
                "Offline CPython 3.14 (libdaypy.so) is not bundled for this CPU ABI.",
                0L,
                "Offline Python"
            )
        }

        val stdlibDir = try {
            ensureStdlib(context)
        } catch (e: Exception) {
            return CodeRunResult(
                "",
                "Failed to unpack Python 3.14 standard library: ${e.localizedMessage}",
                System.currentTimeMillis() - t0,
                "Offline Python 3.14"
            )
        }

        val workDir = File(context.cacheDir, "daycoder_py_run").apply { mkdirs() }
        val srcFile = File(workDir, "main.py")
        srcFile.writeText(code, Charsets.UTF_8)

        val process = try {
            val pb = ProcessBuilder(
                launcher.absolutePath,
                stdlibDir.absolutePath,
                nativeDir.absolutePath,
                srcFile.absolutePath
            ).directory(workDir)
            val env = pb.environment()
            val curLd = env["LD_LIBRARY_PATH"].orEmpty()
            env["LD_LIBRARY_PATH"] = if (curLd.isBlank()) nativeDir.absolutePath else "${nativeDir.absolutePath}:$curLd"
            env["TMPDIR"] = workDir.absolutePath
            env["HOME"] = workDir.absolutePath
            pb.start()
        } catch (e: Exception) {
            return CodeRunResult(
                "",
                "Could not launch offline Python 3.14: ${e.localizedMessage}",
                System.currentTimeMillis() - t0,
                "Offline Python 3.14"
            )
        }

        val session = Session(process)
        onSessionReady(session)

        if (initialStdin.isNotEmpty()) {
            stdinExecutor.execute {
                runCatching {
                    val text = if (initialStdin.endsWith("\n")) initialStdin else "$initialStdin\n"
                    process.outputStream.write(text.toByteArray(Charsets.UTF_8))
                    process.outputStream.flush()
                }
            }
        }

        val stdoutBuf = StringBuilder()
        val stderrBuf = StringBuilder()

        val outThread = Thread {
            runCatching {
                InputStreamReader(process.inputStream, Charsets.UTF_8).use { reader ->
                    val chars = CharArray(1024)
                    while (true) {
                        val n = reader.read(chars)
                        if (n <= 0) break
                        val chunk = String(chars, 0, n)
                        synchronized(stdoutBuf) { stdoutBuf.append(chunk) }
                        onStdoutChunk(chunk)
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        val errThread = Thread {
            runCatching {
                InputStreamReader(process.errorStream, Charsets.UTF_8).use { reader ->
                    val chars = CharArray(1024)
                    while (true) {
                        val n = reader.read(chars)
                        if (n <= 0) break
                        val chunk = String(chars, 0, n)
                        synchronized(stderrBuf) { stderrBuf.append(chunk) }
                        onStderrChunk(chunk)
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        val exitCode = try {
            process.waitFor()
        } catch (_: InterruptedException) {
            session.stop()
            -1
        }

        outThread.join(1500)
        errThread.join(1500)

        val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(0L)
        val outStr = synchronized(stdoutBuf) { stdoutBuf.toString() }
        val errStr = synchronized(stderrBuf) { stderrBuf.toString() }
        val label = if (exitCode == 0) {
            "Offline Python 3.14 (CPython)"
        } else {
            "Offline Python 3.14 · exit $exitCode"
        }

        return CodeRunResult(outStr, errStr, elapsed, label)
    }
}
