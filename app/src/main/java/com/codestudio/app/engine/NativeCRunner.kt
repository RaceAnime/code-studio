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
 * Real 100% offline C compiler & runner powered by TinyCC (`libtcc.so`) + full
 * Android NDK Bionic C standard library headers (stdio, stdlib, string, math,
 * ctype, limits, float, stdint, inttypes, stdbool, time, errno, assert, signal,
 * setjmp, locale, unistd, fcntl, dirent, pthread, regex, sys/..., etc.).
 *
 * Executes user code in an isolated child process with unbuffered real OS pipes
 * so prompts appear instantly and segfaults/loops can never crash the app.
 */
object NativeCRunner {

    private const val SYSROOT_ASSET = "tcc_sysroot.zip"
    private const val SYSROOT_DIR = "tcc_sysroot"
    private val stdinExecutor = Executors.newSingleThreadExecutor()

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
        return File(context.applicationInfo.nativeLibraryDir, "libtcc.so").exists()
    }

    @Synchronized
    private fun ensureSysroot(context: Context): File {
        val dir = File(context.filesDir, SYSROOT_DIR)
        val marker = File(dir, ".version")
        val expectedVersion = BuildConfig.VERSION_CODE.toString()
        if (dir.isDirectory && marker.exists() && marker.readText().trim() == expectedVersion) {
            return dir
        }

        if (dir.exists()) dir.deleteRecursively()
        dir.mkdirs()
        val baseCanonical = dir.canonicalPath + File.separator

        context.assets.open(SYSROOT_ASSET).use { raw ->
            ZipInputStream(raw.buffered()).use { zis ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val outFile = File(dir, entry.name)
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
        marker.writeText(expectedVersion)
        return dir
    }

    /**
     * Compiles and runs [code] synchronously on the calling background thread,
     * streaming stdout/stderr immediately as chunks arrive.
     */
    fun run(
        context: Context,
        code: String,
        initialStdin: String = "",
        onSessionReady: (Session) -> Unit,
        onStdoutChunk: (String) -> Unit,
        onStderrChunk: (String) -> Unit
    ): CodeRunResult {
        val t0 = System.currentTimeMillis()
        val libtcc = File(context.applicationInfo.nativeLibraryDir, "libtcc.so")
        if (!libtcc.exists()) {
            return CodeRunResult(
                "",
                "Offline native C compiler (libtcc.so) is not bundled for this CPU ABI.",
                0L,
                "Offline C"
            )
        }

        val sysroot = try {
            ensureSysroot(context)
        } catch (e: Exception) {
            return CodeRunResult(
                "",
                "Failed to unpack C standard headers: ${e.localizedMessage}",
                System.currentTimeMillis() - t0,
                "Offline C (TCC)"
            )
        }

        val workDir = File(context.cacheDir, "coderace_run").apply { mkdirs() }
        val srcFile = File(workDir, "main.c")
        srcFile.writeText(code, Charsets.UTF_8)

        val process = try {
            ProcessBuilder(libtcc.absolutePath, sysroot.absolutePath, srcFile.absolutePath)
                .directory(workDir)
                .start()
        } catch (e: Exception) {
            return CodeRunResult(
                "",
                "Could not launch offline C compiler: ${e.localizedMessage}",
                System.currentTimeMillis() - t0,
                "Offline C (TCC)"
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
            "Offline C (TCC + Bionic)"
        } else {
            "Offline C (TCC · exit $exitCode)"
        }

        return CodeRunResult(outStr, errStr, elapsed, label)
    }
}
