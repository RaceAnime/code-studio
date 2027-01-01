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
    private const val SYSROOT_BUNDLE_ID = "bionic-tcc-v2"
    private val stdinExecutor = Executors.newSingleThreadExecutor()

    private val KNOWN_ARCH_DIRS = setOf(
        "aarch64-linux-android",
        "arm-linux-androideabi",
        "x86_64-linux-android",
        "i686-linux-android"
    )

    private fun activeArchIncludeDir(): String {
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
        return when {
            abi.startsWith("arm64") -> "aarch64-linux-android"
            abi.startsWith("armeabi") -> "arm-linux-androideabi"
            abi.startsWith("x86_64") -> "x86_64-linux-android"
            abi.startsWith("x86") -> "i686-linux-android"
            else -> "aarch64-linux-android"
        }
    }

    private fun requiredFiles(archDir: String): List<String> = listOf(
        "BUNDLE_VERSION",
        "tcc/libtcc1.a",
        "tcc/runmain.o",
        "tcc/coderace_compat.h",
        "tcc/include/stdarg.h",
        "tcc/include/stdbool.h",
        "include/stdio.h",
        "include/stdlib.h",
        "include/string.h",
        "include/math.h",
        "include/ctype.h",
        "include/limits.h",
        "include/stdint.h",
        "include/time.h",
        "include/$archDir/asm/types.h"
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
        return File(context.applicationInfo.nativeLibraryDir, "libtcc.so").exists()
    }

    private fun isSysrootIntact(dir: File, expectedMarker: String, archDir: String): Boolean {
        val marker = File(dir, ".version")
        if (!dir.isDirectory || !marker.exists()) return false
        if (runCatching { marker.readText().trim() }.getOrNull() != expectedMarker) return false
        return requiredFiles(archDir).all { File(dir, it).isFile }
    }

    @Synchronized
    private fun ensureSysroot(context: Context): File {
        val dir = File(context.filesDir, SYSROOT_DIR)
        val archDir = activeArchIncludeDir()
        val expectedMarker = "$SYSROOT_BUNDLE_ID:$archDir:${BuildConfig.VERSION_CODE}"
        if (isSysrootIntact(dir, expectedMarker, archDir)) {
            return dir
        }

        // Atomic extraction: unpack to temp folder, verify, then swap so partial installs never brick C
        val tmpDir = File(context.filesDir, "${SYSROOT_DIR}.tmp")
        if (tmpDir.exists()) tmpDir.deleteRecursively()
        tmpDir.mkdirs()
        val baseCanonical = tmpDir.canonicalPath + File.separator

        context.assets.open(SYSROOT_ASSET).use { raw ->
            ZipInputStream(raw.buffered()).use { zis ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val norm = entry.name.replace('\\', '/')
                    // Extract only the active ABI's arch-specific include subtree if multiple ABIs are bundled
                    val skipOtherArch = KNOWN_ARCH_DIRS.any { other ->
                        other != archDir && (norm == "include/$other" || norm.startsWith("include/$other/"))
                    }
                    if (skipOtherArch) {
                        zis.closeEntry()
                        continue
                    }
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

        val workDir = File(context.cacheDir, "daycoder_run").apply { mkdirs() }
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
