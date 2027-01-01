package com.codestudio.app.engine

import android.content.Context

/**
 * Loads the bundled official TypeScript 5.6.2 compiler (`assets/typescript.js`)
 * strictly offline from app assets so TypeScript transpiles and runs locally inside
 * Day Coder's sandboxed WebView with zero network calls.
 * (Android's APK packager automatically compresses `typescript.js` to ~1.6 MB.)
 */
object TypeScriptTranspiler {
    private const val ASSET_NAME = "typescript.js"

    @Volatile
    private var cachedSource: String? = null

    fun isAvailable(context: Context): Boolean = runCatching {
        context.assets.open(ASSET_NAME).use { true }
    }.getOrDefault(false)

    @Synchronized
    fun loadCompilerScript(context: Context): String? {
        cachedSource?.let { return it }
        return runCatching {
            context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { r ->
                r.readText()
            }.also { cachedSource = it }
        }.getOrNull()
    }
}
