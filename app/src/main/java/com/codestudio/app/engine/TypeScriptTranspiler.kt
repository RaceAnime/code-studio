package com.codestudio.app.engine

import android.content.Context
import java.util.zip.GZIPInputStream

/**
 * Loads the bundled official TypeScript 5.6.2 compiler (`assets/typescript.js.gz`)
 * strictly offline from app assets so TypeScript transpiles and runs locally inside
 * Day Coder's sandboxed WebView with zero network calls.
 */
object TypeScriptTranspiler {
    private const val ASSET_NAME = "typescript.js.gz"

    @Volatile
    private var cachedSource: String? = null

    fun isAvailable(context: Context): Boolean = runCatching {
        context.assets.open(ASSET_NAME).use { true }
    }.getOrDefault(false)

    @Synchronized
    fun loadCompilerScript(context: Context): String? {
        cachedSource?.let { return it }
        return runCatching {
            context.assets.open(ASSET_NAME).use { raw ->
                GZIPInputStream(raw.buffered()).bufferedReader(Charsets.UTF_8).use { r ->
                    r.readText()
                }
            }.also { cachedSource = it }
        }.getOrNull()
    }
}
