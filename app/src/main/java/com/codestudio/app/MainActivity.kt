package com.codestudio.app

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.FormatIndentDecrease
import androidx.compose.material.icons.rounded.FormatIndentIncrease
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.WrapText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.codestudio.app.engine.CodeEditorEngine
import com.codestudio.app.engine.CodeFile
import com.codestudio.app.engine.CodeLanguage
import com.codestudio.app.engine.CodeRepository
import com.codestudio.app.engine.CodeRunResult
import com.codestudio.app.engine.LocalDbRunner
import com.codestudio.app.engine.MiniCLikeRunner
import com.codestudio.app.engine.MiniPythonRunner
import com.codestudio.app.engine.NativeCRunner
import com.codestudio.app.engine.NativePythonRunner
import com.codestudio.app.engine.OnlineCodeRunner
import com.codestudio.app.engine.RunMode
import com.codestudio.app.engine.SyntaxHighlighter
import com.codestudio.app.engine.TypeScriptTranspiler
import com.codestudio.app.engine.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.LinkedBlockingQueue

private val QUICK_SYMBOLS = listOf(
    "__TAB__" to "Tab",
    "__OUTDENT__" to "⇤",
    "{" to "{", "}" to "}", "(" to "(", ")" to ")", "[" to "[", "]" to "]",
    ";" to ";", ":" to ":", "=" to "=", "\"" to "\"", "'" to "'",
    "#" to "#", "_" to "_", "&" to "&", "<" to "<", ">" to ">",
    "->" to "->", "=>" to "=>", "<<" to "<<", ">>" to ">>",
    "&&" to "&&", "||" to "||", "!=" to "!=", "==" to "==", "<=" to "<=", ">=" to ">=",
    "++" to "++", "--" to "--"
)

private class JsConsoleBridge(
    private val handler: Handler,
    private val onFinish: (String, String, Long) -> Unit
) {
    @JavascriptInterface
    fun finish(out: String, err: String, ms: Long) {
        handler.post { onFinish(out, err, ms) }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = CodeRepository(this)
        val incomingText = readIncomingText(intent)

        setContent {
            val prefs = remember { repo.loadPrefs() }
            var darkMode by remember { mutableStateOf(prefs.first) }
            var runMode by remember { mutableStateOf(prefs.second) }
            var fontSize by remember { mutableIntStateOf(prefs.third) }
            var files by remember { mutableStateOf(repo.loadFiles()) }

            LaunchedEffect(darkMode) {
                val style = if (darkMode) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                repo.savePrefs(darkMode, runMode, fontSize)
            }
            LaunchedEffect(runMode, fontSize) {
                repo.savePrefs(darkMode, runMode, fontSize)
            }
            LaunchedEffect(incomingText) {
                if (incomingText != null) {
                    val (name, body) = incomingText
                    val fresh = CodeFile(name = name, language = CodeLanguage.fromFileName(name), content = body)
                    files = listOf(fresh) + files
                    repo.saveFiles(files)
                }
            }

            val scheme = if (darkMode) {
                darkColorScheme(
                    primary = Color(0xFF22D3EE),
                    onPrimary = Color(0xFF04222B),
                    background = Color(0xFF08121A),
                    onBackground = Color(0xFFE6F4F8),
                    surface = Color(0xFF0F202C),
                    onSurface = Color(0xFFE6F4F8)
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF00899D),
                    onPrimary = Color.White,
                    background = Color(0xFFF0F8FB),
                    onBackground = Color(0xFF083344),
                    surface = Color.White,
                    onSurface = Color(0xFF083344)
                )
            }

            MaterialTheme(colorScheme = scheme) {
                DayCoderRoot(
                    files = files,
                    darkMode = darkMode,
                    runMode = runMode,
                    fontSizeSp = fontSize,
                    onToggleDark = { darkMode = !darkMode },
                    onChangeMode = { runMode = it },
                    onChangeFontSize = { fontSize = it.coerceIn(10, 22) },
                    onSaveFile = { updated ->
                        files = files.map { if (it.id == updated.id) updated else it }
                        repo.saveFiles(files)
                    },
                    onCreateFile = { name, lang, content ->
                        val f = CodeFile(name = name, language = lang, content = content)
                        files = listOf(f) + files
                        repo.saveFiles(files)
                    },
                    onDeleteFile = { id ->
                        files = files.filterNot { it.id == id }
                        repo.saveFiles(files)
                    }
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun readIncomingText(intent: Intent?): Pair<String, String>? {
        if (intent == null) return null
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else intent.getParcelableExtra(Intent.EXTRA_STREAM)
            else -> null
        }
        if (uri != null) {
            return runCatching {
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "imported.txt"
                val txt = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                name to txt
            }.getOrNull()
        }
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT)
        return if (!shared.isNullOrBlank()) "shared.txt" to shared else null
    }
}

private fun saveToDownloads(context: Context, name: String, content: String): Boolean = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DayCoder")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "DayCoder").apply { mkdirs() }
        File(dir, name).writeText(content, Charsets.UTF_8)
    }
    true
}.getOrDefault(false)

private fun shareCode(context: Context, name: String, content: String) {
    runCatching {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
        FileOutputStream(file).use { it.write(content.toByteArray(Charsets.UTF_8)) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share $name"))
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }.onFailure {
        Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DayCoderRoot(
    files: List<CodeFile>,
    darkMode: Boolean,
    runMode: RunMode,
    fontSizeSp: Int,
    onToggleDark: () -> Unit,
    onChangeMode: (RunMode) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onSaveFile: (CodeFile) -> Unit,
    onCreateFile: (String, CodeLanguage, String) -> Unit,
    onDeleteFile: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val bgBrush = if (darkMode) {
        Brush.verticalGradient(listOf(Color(0xFF061017), Color(0xFF0A1924), Color(0xFF07121A)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFE7F5FA), Color(0xFFF3FAFC), Color(0xFFEBF3F9)))
    }
    val cardBg = if (darkMode) Color(0xDF10222E) else Color(0xECFFFFFF)
    val cardBorder = if (darkMode) Color(0x3367E8F9) else Color(0x3300899D)
    val editorBg = if (darkMode) Color(0xFF09141D) else Color(0xFFF9FCFE)
    val gutterBg = if (darkMode) Color(0xFF0D1C28) else Color(0xFFEEF6F9)
    val ink = if (darkMode) Color(0xFFE6F4F8) else Color(0xFF083344)
    val muted = if (darkMode) Color(0xFF7EA0AE) else Color(0xFF607E8B)
    val accent = if (darkMode) Color(0xFF22D3EE) else Color(0xFF00899D)
    val onAccent = if (darkMode) Color(0xFF04222B) else Color.White

    var activeId by remember(files.firstOrNull()?.id) { mutableStateOf(files.firstOrNull()?.id.orEmpty()) }
    val activeFile = files.firstOrNull { it.id == activeId } ?: files.firstOrNull()
    var editorValue by remember(activeFile?.id) { mutableStateOf(TextFieldValue(activeFile?.content.orEmpty())) }
    var activeLang by remember(activeFile?.id) { mutableStateOf(activeFile?.language ?: CodeLanguage.C) }

    // Smart editor states
    var autoIndent by remember { mutableStateOf(true) }
    var autoClose by remember { mutableStateOf(true) }
    var wordWrap by remember { mutableStateOf(false) }
    var showFind by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var findMatchCase by remember { mutableStateOf(false) }
    var activeMatchIdx by remember { mutableIntStateOf(0) }
    var undoStack by remember(activeFile?.id) { mutableStateOf(listOf<TextFieldValue>()) }
    var redoStack by remember(activeFile?.id) { mutableStateOf(listOf<TextFieldValue>()) }
    val searchMatches = remember(editorValue.text, findQuery, findMatchCase, showFind) {
        if (showFind && findQuery.isNotEmpty()) CodeEditorEngine.findMatches(editorValue.text, findQuery, findMatchCase)
        else emptyList()
    }

    // Unified integrated terminal state (NO separate input bar!)
    var committedOutput by remember { mutableStateOf("") }
    var pendingInput by remember { mutableStateOf("") }
    var terminalSelection by remember { mutableStateOf(TextRange.Zero) }
    var errRanges by remember { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    var activeNativeSession by remember { mutableStateOf<NativeCRunner.Session?>(null) }
    var activePySession by remember { mutableStateOf<NativePythonRunner.Session?>(null) }
    var waitingForInput by remember { mutableStateOf(false) }
    val inputQueue = remember { LinkedBlockingQueue<String>() }
    val cancelSignal = remember { "__CANCEL__" }
    var result by remember { mutableStateOf<CodeRunResult?>(null) }
    var running by remember { mutableStateOf(false) }
    var showHtmlPreview by remember { mutableStateOf(false) }
    var htmlPreview by remember { mutableStateOf("") }

    val editorFocus = remember { FocusRequester() }
    val terminalFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val nativeCAvailable = remember { NativeCRunner.isAvailable(context) }
    val nativePyAvailable = remember { NativePythonRunner.isAvailable(context) }
    val offlineTsAvailable = remember { TypeScriptTranspiler.isAvailable(context) }

    var showFiles by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("main.c") }
    var newLang by remember { mutableStateOf(CodeLanguage.C) }
    var jsWebView by remember { mutableStateOf<WebView?>(null) }

    // Update checker state inside Settings
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<UpdateCheckResult?>(null) }

    val termScroll = rememberScrollState()
    LaunchedEffect(committedOutput, pendingInput, waitingForInput) {
        termScroll.animateScrollTo(termScroll.maxValue)
    }
    LaunchedEffect(running, waitingForInput) {
        if (running || waitingForInput) {
            runCatching {
                terminalFocus.requestFocus()
                keyboardController?.show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val n = uri.lastPathSegment?.substringAfterLast('/') ?: "imported.txt"
                val txt = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                onCreateFile(n, CodeLanguage.fromFileName(n), txt)
            }.onFailure {
                Toast.makeText(context, "Could not open file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun persist() {
        activeFile?.let {
            onSaveFile(it.copy(language = activeLang, content = editorValue.text, updatedAt = System.currentTimeMillis()))
        }
    }

    fun appendTerminalChunk(chunk: String, isError: Boolean = false) {
        if (chunk.isEmpty()) return
        val start = committedOutput.length
        committedOutput += chunk
        if (isError) {
            errRanges = errRanges + (start to committedOutput.length)
        }
        terminalSelection = TextRange((committedOutput + pendingInput).length)
    }

    fun stopExecution() {
        activeNativeSession?.stop()
        activeNativeSession = null
        activePySession?.stop()
        activePySession = null
        if (waitingForInput) {
            inputQueue.offer(cancelSignal)
        }
        waitingForInput = false
        running = false
    }

    fun submitTerminalLine(line: String) {
        val cSess = activeNativeSession
        val pySess = activePySession
        when {
            cSess != null -> cSess.sendLine(line)
            pySess != null -> pySess.sendLine(line)
            else -> {
                waitingForInput = false
                inputQueue.offer(line)
            }
        }
    }

    fun runJsOffline(code: String, engineLabel: String = "Offline JS (ES6+)") {
        val wv = jsWebView ?: run {
            running = false
            result = CodeRunResult("", "JS engine initializing — tap Run again", 0L, engineLabel)
            return
        }
        val esc = JSONObject.quote(code)
        val html = """
            <!DOCTYPE html><html><body><script>
            (function(){
              var logs=[], errs=[], t0=Date.now();
              function f(a){ if(typeof a==='object'&&a!==null){ try{return JSON.stringify(a);}catch(e){return String(a);} } return String(a); }
              console.log=function(){ logs.push(Array.prototype.slice.call(arguments).map(f).join(' ')); };
              console.info=console.log;
              console.warn=function(){ logs.push('[warn] '+Array.prototype.slice.call(arguments).map(f).join(' ')); };
              console.error=function(){ errs.push(Array.prototype.slice.call(arguments).map(f).join(' ')); };
              try { eval($esc); } catch(e){ errs.push((e.name?e.name+': ':'')+(e.message||String(e))); }
              if(window.CsJs) window.CsJs.finish(logs.join('\n'), errs.join('\n'), Date.now()-t0);
            })();
            </script></body></html>
        """.trimIndent()
        wv.tag = engineLabel
        wv.loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
    }

    fun runTsOffline(code: String) {
        val wv = jsWebView ?: run {
            running = false
            result = CodeRunResult("", "TypeScript engine initializing — tap Run again", 0L, "Offline TS (tsc 5.6)")
            return
        }
        scope.launch {
            val tsSrc = withContext(Dispatchers.IO) { TypeScriptTranspiler.loadCompilerScript(context) }
            if (tsSrc == null) {
                running = false
                val msg = "Offline TypeScript compiler bundle missing. Switch to Online mode."
                result = CodeRunResult("", msg, 0L, "Offline TS")
                appendTerminalChunk(msg, isError = true)
                return@launch
            }
            val esc = JSONObject.quote(code)
            val safeTs = tsSrc.replace("</script", "<\\/script", ignoreCase = true)
            val html = """
                <!DOCTYPE html><html><body>
                <script>$safeTs</script>
                <script>
                (function(){
                  var logs=[], errs=[], t0=Date.now();
                  function f(a){ if(typeof a==='object'&&a!==null){ try{return JSON.stringify(a);}catch(e){return String(a);} } return String(a); }
                  console.log=function(){ logs.push(Array.prototype.slice.call(arguments).map(f).join(' ')); };
                  console.info=console.log;
                  console.warn=function(){ logs.push('[warn] '+Array.prototype.slice.call(arguments).map(f).join(' ')); };
                  console.error=function(){ errs.push(Array.prototype.slice.call(arguments).map(f).join(' ')); };
                  try {
                    var res = ts.transpileModule($esc, {
                      compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None, strict: false },
                      reportDiagnostics: true
                    });
                    if (res.diagnostics && res.diagnostics.length) {
                      res.diagnostics.forEach(function(d){
                        var msg = ts.flattenDiagnosticMessageText(d.messageText, '\n');
                        errs.push('[TS' + d.code + '] ' + msg);
                      });
                    }
                    eval(res.outputText);
                  } catch(e){ errs.push((e.name?e.name+': ':'')+(e.message||String(e))); }
                  if(window.CsJs) window.CsJs.finish(logs.join('\n'), errs.join('\n'), Date.now()-t0);
                })();
                </script></body></html>
            """.trimIndent()
            wv.tag = "Offline TS (tsc 5.6 + ES2022)"
            wv.loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
        }
    }

    fun executeOffline(lang: CodeLanguage, code: String, preTypedStdin: String) {
        when (lang) {
            CodeLanguage.JAVASCRIPT -> runJsOffline(code)
            CodeLanguage.TYPESCRIPT -> if (offlineTsAvailable) {
                runTsOffline(code)
            } else {
                running = false
                val msg = "TypeScript offline bundle not found. Switch to Online mode."
                result = CodeRunResult("", msg, 0L, "Offline TS")
                appendTerminalChunk(msg, isError = true)
            }
            CodeLanguage.PYTHON -> if (nativePyAvailable) {
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        NativePythonRunner.run(
                            context = context,
                            code = code,
                            initialStdin = preTypedStdin,
                            onSessionReady = { session ->
                                mainHandler.post { activePySession = session }
                            },
                            onStdoutChunk = { chunk ->
                                mainHandler.post { appendTerminalChunk(chunk, isError = false) }
                            },
                            onStderrChunk = { chunk ->
                                mainHandler.post { appendTerminalChunk(chunk, isError = true) }
                            }
                        )
                    }
                    activePySession = null
                    result = res
                    running = false
                }
            } else {
                scope.launch {
                    val res = withContext(Dispatchers.Default) {
                        MiniPythonRunner.run(
                            code = code,
                            stdin = preTypedStdin,
                            onOutput = { txt ->
                                mainHandler.post {
                                    committedOutput = txt
                                    terminalSelection = TextRange((committedOutput + pendingInput).length)
                                }
                            },
                            onWaitInput = {
                                mainHandler.post { waitingForInput = true }
                                val v = inputQueue.take()
                                mainHandler.post { waitingForInput = false }
                                if (v == cancelSignal) null else v
                            },
                            echoInput = false
                        ).copy(engineLabel = "Offline Python (Core Subset)")
                    }
                    result = res
                    committedOutput = res.output
                    if (res.error.isNotEmpty()) {
                        if (committedOutput.isNotEmpty() && !committedOutput.endsWith("\n")) appendTerminalChunk("\n")
                        appendTerminalChunk(res.error, isError = true)
                    }
                    waitingForInput = false
                    running = false
                }
            }
            CodeLanguage.C -> if (nativeCAvailable) {
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        NativeCRunner.run(
                            context = context,
                            code = code,
                            initialStdin = preTypedStdin,
                            onSessionReady = { session ->
                                mainHandler.post { activeNativeSession = session }
                            },
                            onStdoutChunk = { chunk ->
                                mainHandler.post { appendTerminalChunk(chunk, isError = false) }
                            },
                            onStderrChunk = { chunk ->
                                mainHandler.post { appendTerminalChunk(chunk, isError = true) }
                            }
                        )
                    }
                    activeNativeSession = null
                    result = res
                    running = false
                }
            } else {
                scope.launch {
                    val res = withContext(Dispatchers.Default) {
                        MiniCLikeRunner.run(
                            lang = lang,
                            code = code,
                            stdin = preTypedStdin,
                            onOutput = { txt ->
                                mainHandler.post {
                                    committedOutput = txt
                                    terminalSelection = TextRange((committedOutput + pendingInput).length)
                                }
                            },
                            onWaitInput = {
                                mainHandler.post { waitingForInput = true }
                                val v = inputQueue.take()
                                mainHandler.post { waitingForInput = false }
                                if (v == cancelSignal) null else v
                            },
                            echoInput = false
                        )
                    }
                    result = res
                    committedOutput = res.output
                    if (res.error.isNotEmpty()) {
                        if (committedOutput.isNotEmpty() && !committedOutput.endsWith("\n")) appendTerminalChunk("\n")
                        appendTerminalChunk(res.error, isError = true)
                    }
                    waitingForInput = false
                    running = false
                }
            }
            CodeLanguage.CPP, CodeLanguage.JAVA -> scope.launch {
                val res = withContext(Dispatchers.Default) {
                    MiniCLikeRunner.run(
                        lang = lang,
                        code = code,
                        stdin = preTypedStdin,
                        onOutput = { txt ->
                            mainHandler.post {
                                committedOutput = txt
                                terminalSelection = TextRange((committedOutput + pendingInput).length)
                            }
                        },
                        onWaitInput = {
                            mainHandler.post { waitingForInput = true }
                            val v = inputQueue.take()
                            mainHandler.post { waitingForInput = false }
                            if (v == cancelSignal) null else v
                        },
                        echoInput = false
                    )
                }
                result = res
                committedOutput = res.output
                if (res.error.isNotEmpty()) {
                    if (committedOutput.isNotEmpty() && !committedOutput.endsWith("\n")) appendTerminalChunk("\n")
                    appendTerminalChunk(res.error, isError = true)
                }
                waitingForInput = false
                running = false
            }
            CodeLanguage.SQL -> scope.launch {
                val res = withContext(Dispatchers.Default) { LocalDbRunner.runSql(code) }
                result = res
                if (res.output.isNotEmpty()) appendTerminalChunk(res.output)
                if (res.error.isNotEmpty()) appendTerminalChunk(res.error, isError = true)
                running = false
            }
            else -> {
                running = false
                val msg = "${lang.label} requires Online mode. Tap the Online pill above."
                result = CodeRunResult("", msg, 0L, "Offline")
                appendTerminalChunk(msg, isError = true)
            }
        }
    }

    fun execute() {
        if (running) stopExecution()
        persist()
        val code = editorValue.text
        val lang = activeLang
        val preTypedStdin = pendingInput
        inputQueue.clear()
        waitingForInput = false
        activeNativeSession?.stop()
        activeNativeSession = null
        activePySession?.stop()
        activePySession = null
        committedOutput = ""
        pendingInput = ""
        terminalSelection = TextRange.Zero
        errRanges = emptyList()
        result = null

        if (lang == CodeLanguage.HTML) {
            htmlPreview = code
            showHtmlPreview = true
            val info = "Live HTML/CSS/JS preview updated."
            committedOutput = info
            result = CodeRunResult(info, "", 0L, "Local Preview", isInfo = true)
            return
        }
        showHtmlPreview = false
        if (lang == CodeLanguage.JSON) {
            val res = LocalDbRunner.validateJson(code)
            result = res
            if (res.output.isNotEmpty()) appendTerminalChunk(res.output)
            if (res.error.isNotEmpty()) appendTerminalChunk(res.error, isError = true)
            return
        }
        val canOffline = when (lang) {
            CodeLanguage.TYPESCRIPT -> offlineTsAvailable
            else -> lang.offlineCapable
        }
        val useOnline = when (runMode) {
            RunMode.ONLINE -> lang.wandboxCompiler != null
            RunMode.OFFLINE -> false
            RunMode.AUTO -> !canOffline && lang.wandboxCompiler != null
        }
        running = true
        if (useOnline) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { OnlineCodeRunner.execute(lang, code, preTypedStdin) }
                if (runMode == RunMode.AUTO && canOffline && res.engineLabel.contains("unreachable", ignoreCase = true)) {
                    appendTerminalChunk("Online runner unreachable — falling back to offline engine.\n", isError = true)
                    executeOffline(lang, code, preTypedStdin)
                    return@launch
                }
                result = res
                if (res.output.isNotEmpty()) appendTerminalChunk(res.output)
                if (res.error.isNotEmpty()) {
                    if (committedOutput.isNotEmpty() && !committedOutput.endsWith("\n")) appendTerminalChunk("\n")
                    appendTerminalChunk(res.error, isError = true)
                }
                running = false
            }
        } else {
            executeOffline(lang, code, preTypedStdin)
        }
    }

    fun applyEditorChange(next: TextFieldValue, pushUndo: Boolean = true) {
        if (pushUndo && next.text != editorValue.text) {
            undoStack = (undoStack + editorValue).takeLast(60)
            redoStack = emptyList()
        }
        editorValue = next
    }

    fun insertSym(sym: String) {
        when (sym) {
            "__TAB__" -> applyEditorChange(CodeEditorEngine.insertTab(editorValue))
            "__OUTDENT__" -> applyEditorChange(CodeEditorEngine.outdent(editorValue))
            else -> {
                val c = editorValue
                val s = c.selection.min.coerceIn(0, c.text.length)
                val e = c.selection.max.coerceIn(s, c.text.length)
                val raw = TextFieldValue(c.text.substring(0, s) + sym + c.text.substring(e), TextRange(s + sym.length))
                val smart = if (sym.length == 1 && s == e) {
                    CodeEditorEngine.applySmartEdit(c, raw, activeLang, autoIndent, autoClose)
                } else raw
                applyEditorChange(smart)
            }
        }
    }

    val curCursor = editorValue.selection.start
    val highlighter = remember(activeLang, darkMode, curCursor, searchMatches, activeMatchIdx) {
        VisualTransformation { text ->
            TransformedText(
                SyntaxHighlighter.highlight(
                    code = text.text,
                    lang = activeLang,
                    isDark = darkMode,
                    cursorOffset = curCursor,
                    highlightActiveLine = true,
                    searchMatches = searchMatches,
                    activeMatchIdx = activeMatchIdx
                ),
                OffsetMapping.Identity
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopExecution()
            persist()
            jsWebView?.destroy()
        }
    }

    // Invisible strictly-offline JS runner WebView
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }
                addJavascriptInterface(JsConsoleBridge(mainHandler) { out, err, ms ->
                    running = false
                    committedOutput = out
                    if (err.isNotEmpty()) {
                        if (committedOutput.isNotEmpty() && !committedOutput.endsWith("\n")) appendTerminalChunk("\n")
                        appendTerminalChunk(err, isError = true)
                    }
                    val engineLbl = (jsWebView?.tag as? String)?.trim('"').takeUnless { it.isNullOrBlank() } ?: "Offline JS (ES6+)"
                    result = CodeRunResult(out, err, ms, engineLbl)
                }, "CsJs")
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(v: WebView?, r: WebResourceRequest?): WebResourceResponse? =
                        WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onConsoleMessage(msg: ConsoleMessage?): Boolean = true
                }
                jsWebView = this
            }
        },
        modifier = Modifier.size(0.dp)
    )

    Box(modifier = Modifier.fillMaxSize().background(bgBrush).statusBarsPadding().navigationBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(8.dp))

            // Top bar
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF06B6D4), Color(0xFF6366F1)))),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Rounded.Code, null, tint = Color.White, modifier = Modifier.size(21.dp)) }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f).clickable { showFiles = true }) {
                    Text(
                        "Day Coder",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = ink,
                        maxLines = 1
                    )
                    Text(
                        "${activeFile?.name ?: "main.c"} · ${activeLang.label}",
                        fontSize = 10.sp,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { showFiles = true }) {
                    Icon(Icons.Rounded.FolderOpen, "Files", tint = ink, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = {
                    persist()
                    activeFile?.let {
                        val ok = saveToDownloads(context, it.name, editorValue.text)
                        Toast.makeText(context, if (ok) "Saved to Downloads/DayCoder" else "Save failed", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(Icons.Rounded.Download, "Save", tint = ink, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = {
                    persist()
                    activeFile?.let { shareCode(context, it.name, editorValue.text) }
                }) {
                    Icon(Icons.Rounded.Share, "Share", tint = ink, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { showSettings = true }) {
                    Icon(Icons.Rounded.Settings, "Settings", tint = ink, modifier = Modifier.size(20.dp))
                }
            }

            Spacer(Modifier.height(6.dp))

            // Runner mode pills + Run/Stop button
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RunMode.entries.forEach { mode ->
                    val sel = runMode == mode
                    val icon = when (mode) {
                        RunMode.AUTO -> Icons.Rounded.Bolt
                        RunMode.OFFLINE -> Icons.Rounded.Terminal
                        RunMode.ONLINE -> Icons.Rounded.Cloud
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (sel) accent.copy(alpha = 0.2f) else cardBg,
                        border = BorderStroke(1.dp, if (sel) accent else cardBorder),
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onChangeMode(mode) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Icon(icon, null, tint = if (sel) accent else muted, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(mode.label, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, color = if (sel) accent else ink)
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                if (running) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFEF4444))
                            .clickable { stopExecution() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Stop, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Stop", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent)
                            .clickable { execute() }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = onAccent, modifier = Modifier.size(18.dp))
                            Text("Run", color = onAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Languages row
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CodeLanguage.entries.forEach { l ->
                    val sel = activeLang == l
                    val badgeColor = runCatching { Color(android.graphics.Color.parseColor(l.accentHex)) }.getOrDefault(accent)
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (sel) badgeColor.copy(alpha = 0.22f) else cardBg,
                        border = BorderStroke(1.dp, if (sel) badgeColor else cardBorder),
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                            activeLang = l
                            if (l == CodeLanguage.HTML) { htmlPreview = editorValue.text; showHtmlPreview = true }
                            else showHtmlPreview = false
                        }
                    ) {
                        Text(
                            if (l.offlineCapable) "● ${l.label}" else l.label,
                            color = if (sel) badgeColor else ink,
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Open file tabs bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                files.forEach { f ->
                    val isCur = f.id == activeFile?.id
                    val tabAccent = runCatching { Color(android.graphics.Color.parseColor(f.language.accentHex)) }.getOrDefault(accent)
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                            .background(if (isCur) editorBg else cardBg.copy(alpha = 0.7f))
                            .border(
                                1.dp,
                                if (isCur) tabAccent.copy(alpha = 0.55f) else cardBorder,
                                RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
                            )
                            .clickable {
                                if (!isCur) {
                                    persist()
                                    activeId = f.id
                                    editorValue = TextFieldValue(f.content)
                                    activeLang = f.language
                                    showHtmlPreview = f.language == CodeLanguage.HTML
                                }
                            }
                    ) {
                        if (isCur) {
                            Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(tabAccent))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tabAccent))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                f.name,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = if (isCur) FontWeight.Bold else FontWeight.Normal,
                                color = if (isCur) ink else muted,
                                maxLines = 1
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(cardBg)
                        .border(0.5.dp, cardBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            newLang = activeLang
                            newName = "program.${activeLang.ext}"
                            showNew = true
                        }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Icon(Icons.Rounded.Add, "New file", tint = accent, modifier = Modifier.size(14.dp))
                }
            }

            Spacer(Modifier.height(4.dp))

            // Code editor panel (toolbar, find bar, auto-gutter, syntax highlight, status bar)
            val lineCount = editorValue.text.count { it == '\n' } + 1
            val (curLine, curCol) = CodeEditorEngine.cursorLineCol(editorValue.text, editorValue.selection.start)
            val gutterWidth = (18 + lineCount.toString().length * 9).dp
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            Box(
                modifier = Modifier
                    .weight(0.56f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(editorBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Editor action toolbar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(gutterBg)
                            .border(0.5.dp, cardBorder)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val toolTint = ink.copy(alpha = 0.85f)
                        IconButton(
                            onClick = {
                                if (undoStack.isNotEmpty()) {
                                    redoStack = (redoStack + editorValue).takeLast(60)
                                    editorValue = undoStack.last()
                                    undoStack = undoStack.dropLast(1)
                                }
                            },
                            enabled = undoStack.isNotEmpty(),
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Rounded.Undo, "Undo", tint = if (undoStack.isNotEmpty()) toolTint else muted.copy(alpha = 0.35f), modifier = Modifier.size(16.dp)) }

                        IconButton(
                            onClick = {
                                if (redoStack.isNotEmpty()) {
                                    undoStack = (undoStack + editorValue).takeLast(60)
                                    editorValue = redoStack.last()
                                    redoStack = redoStack.dropLast(1)
                                }
                            },
                            enabled = redoStack.isNotEmpty(),
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Rounded.Redo, "Redo", tint = if (redoStack.isNotEmpty()) toolTint else muted.copy(alpha = 0.35f), modifier = Modifier.size(16.dp)) }

                        IconButton(
                            onClick = { applyEditorChange(CodeEditorEngine.outdent(editorValue)) },
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Rounded.FormatIndentDecrease, "Outdent", tint = toolTint, modifier = Modifier.size(16.dp)) }

                        IconButton(
                            onClick = { applyEditorChange(CodeEditorEngine.insertTab(editorValue)) },
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Rounded.FormatIndentIncrease, "Indent", tint = toolTint, modifier = Modifier.size(16.dp)) }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { applyEditorChange(CodeEditorEngine.toggleComment(editorValue, activeLang)) }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                if (activeLang == CodeLanguage.PYTHON || activeLang == CodeLanguage.BASH) "#" else if (activeLang == CodeLanguage.SQL) "--" else "//",
                                fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent
                            )
                        }

                        IconButton(
                            onClick = {
                                val formatted = CodeEditorEngine.formatCode(editorValue.text, activeLang)
                                if (formatted != editorValue.text) {
                                    applyEditorChange(TextFieldValue(formatted, TextRange(editorValue.selection.start.coerceAtMost(formatted.length))))
                                    Toast.makeText(context, "Formatted", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Rounded.FormatAlignLeft, "Format", tint = accent, modifier = Modifier.size(16.dp)) }

                        IconButton(
                            onClick = { showFind = !showFind },
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Rounded.FindReplace, "Find", tint = if (showFind) accent else toolTint, modifier = Modifier.size(16.dp)) }

                        IconButton(
                            onClick = { wordWrap = !wordWrap },
                            modifier = Modifier.size(30.dp)
                        ) { Icon(Icons.Rounded.WrapText, "Word wrap", tint = if (wordWrap) accent else toolTint, modifier = Modifier.size(16.dp)) }
                    }

                    // Collapsible Find & Replace bar
                    if (showFind) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (darkMode) Color(0xFF0E202E) else Color(0xFFE7F3F7))
                                .border(0.5.dp, cardBorder)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                BasicTextField(
                                    value = findQuery,
                                    onValueChange = { findQuery = it; activeMatchIdx = 0 },
                                    singleLine = true,
                                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = ink),
                                    cursorBrush = SolidColor(accent),
                                    decorationBox = { inner ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(editorBg)
                                                .border(0.5.dp, cardBorder, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                        ) {
                                            if (findQuery.isEmpty()) Text("Find…", fontSize = 11.sp, color = muted)
                                            inner()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    if (searchMatches.isEmpty()) "0" else "${(activeMatchIdx % searchMatches.size) + 1}/${searchMatches.size}",
                                    fontSize = 10.sp, fontFamily = FontFamily.Monospace, color = muted
                                )
                                Box(modifier = Modifier.clip(RoundedCornerShape(5.dp)).clickable { findMatchCase = !findMatchCase }.padding(horizontal = 5.dp, vertical = 3.dp)) {
                                    Text("Aa", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (findMatchCase) accent else muted)
                                }
                                Icon(Icons.Rounded.KeyboardArrowUp, "Prev", tint = ink, modifier = Modifier.size(18.dp).clickable {
                                    if (searchMatches.isNotEmpty()) {
                                        activeMatchIdx = (activeMatchIdx - 1 + searchMatches.size) % searchMatches.size
                                        val r = searchMatches[activeMatchIdx]
                                        editorValue = editorValue.copy(selection = TextRange(r.first, r.last + 1))
                                    }
                                })
                                Icon(Icons.Rounded.KeyboardArrowDown, "Next", tint = ink, modifier = Modifier.size(18.dp).clickable {
                                    if (searchMatches.isNotEmpty()) {
                                        activeMatchIdx = (activeMatchIdx + 1) % searchMatches.size
                                        val r = searchMatches[activeMatchIdx]
                                        editorValue = editorValue.copy(selection = TextRange(r.first, r.last + 1))
                                    }
                                })
                                Icon(Icons.Rounded.Close, "Close", tint = muted, modifier = Modifier.size(18.dp).clickable { showFind = false })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                BasicTextField(
                                    value = replaceQuery,
                                    onValueChange = { replaceQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = ink),
                                    cursorBrush = SolidColor(accent),
                                    decorationBox = { inner ->
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(editorBg)
                                                .border(0.5.dp, cardBorder, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                        ) {
                                            if (replaceQuery.isEmpty()) Text("Replace with…", fontSize = 11.sp, color = muted)
                                            inner()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "All",
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(accent.copy(alpha = 0.16f))
                                        .clickable {
                                            if (findQuery.isNotEmpty() && searchMatches.isNotEmpty()) {
                                                val updated = editorValue.text.replace(findQuery, replaceQuery, ignoreCase = !findMatchCase)
                                                applyEditorChange(TextFieldValue(updated, TextRange(0)))
                                                Toast.makeText(context, "Replaced ${searchMatches.size}", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Editor surface + auto-width line gutter
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                editorFocus.requestFocus()
                                keyboardController?.show()
                            }
                            .verticalScroll(vScroll)
                    ) {
                        Column(
                            modifier = Modifier.width(gutterWidth).background(gutterBg).padding(vertical = 10.dp, horizontal = 5.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            for (ln in 1..lineCount) {
                                val isCurLine = (ln == curLine)
                                Text(
                                    "$ln",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp + 6).sp,
                                    fontWeight = if (isCurLine) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isCurLine) accent else muted.copy(alpha = 0.72f),
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                        Box(
                            modifier = if (wordWrap) {
                                Modifier.weight(1f).padding(10.dp)
                            } else {
                                Modifier.weight(1f).horizontalScroll(hScroll).padding(10.dp)
                            }
                        ) {
                            if (editorValue.text.isEmpty()) {
                                Text("Write ${activeLang.label} code here…", fontFamily = FontFamily.Monospace, fontSize = fontSizeSp.sp, color = muted)
                            }
                            BasicTextField(
                                value = editorValue,
                                onValueChange = { incoming ->
                                    val next = CodeEditorEngine.applySmartEdit(
                                        old = editorValue,
                                        incoming = incoming,
                                        lang = activeLang,
                                        autoIndent = autoIndent,
                                        autoClose = autoClose
                                    )
                                    applyEditorChange(next)
                                },
                                visualTransformation = highlighter,
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp + 6).sp, color = ink),
                                cursorBrush = SolidColor(accent),
                                modifier = (if (wordWrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 760.dp))
                                    .focusRequester(editorFocus)
                                    .focusProperties {
                                        // Trap arrow & Tab focus inside the code editor (tablet hardware keyboard fix)
                                        up = FocusRequester.Cancel
                                        down = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                        next = FocusRequester.Cancel
                                        previous = FocusRequester.Cancel
                                    }
                                    .onPreviewKeyEvent { ev ->
                                        val k = ev.key
                                        val ctrl = ev.isCtrlPressed || ev.isMetaPressed
                                        val shift = ev.isShiftPressed
                                        val alt = ev.isAltPressed
                                        val isDown = ev.type == KeyEventType.KeyDown
                                        val isUp = ev.type == KeyEventType.KeyUp

                                        // Handle arrow keys directly & always consume so neither Compose nor Android View focus jumps out
                                        if (k == Key.DirectionUp || k == Key.DirectionDown || k == Key.DirectionLeft || k == Key.DirectionRight) {
                                            if (!ctrl) {
                                                if (isDown) {
                                                    val nextVal = when (k) {
                                                        Key.DirectionLeft -> CodeEditorEngine.moveCursorHorizontal(editorValue, -1, shift)
                                                        Key.DirectionRight -> CodeEditorEngine.moveCursorHorizontal(editorValue, 1, shift)
                                                        Key.DirectionUp -> CodeEditorEngine.moveCursorVertical(editorValue, -1, shift)
                                                        else -> CodeEditorEngine.moveCursorVertical(editorValue, 1, shift)
                                                    }
                                                    editorValue = nextVal
                                                }
                                                return@onPreviewKeyEvent true
                                            }
                                            return@onPreviewKeyEvent false
                                        }

                                        // Smart Tab / Shift+Tab (never moves focus out of editor)
                                        if (k == Key.Tab) {
                                            if (isDown) {
                                                applyEditorChange(
                                                    if (shift) CodeEditorEngine.outdent(editorValue)
                                                    else CodeEditorEngine.insertTab(editorValue)
                                                )
                                            }
                                            return@onPreviewKeyEvent true
                                        }

                                        // Escape closes Find & Replace bar
                                        if (k == Key.Escape && showFind) {
                                            if (isDown) showFind = false
                                            return@onPreviewKeyEvent true
                                        }

                                        // F5 runs code
                                        if (k == Key.F5) {
                                            if (isDown) execute()
                                            return@onPreviewKeyEvent true
                                        }

                                        // Ctrl / Cmd keyboard shortcuts
                                        if (ctrl) {
                                            when (k) {
                                                Key.Z -> {
                                                    if (isDown) {
                                                        if (shift) {
                                                            if (redoStack.isNotEmpty()) {
                                                                undoStack = (undoStack + editorValue).takeLast(60)
                                                                editorValue = redoStack.last()
                                                                redoStack = redoStack.dropLast(1)
                                                            }
                                                        } else {
                                                            if (undoStack.isNotEmpty()) {
                                                                redoStack = (redoStack + editorValue).takeLast(60)
                                                                editorValue = undoStack.last()
                                                                undoStack = undoStack.dropLast(1)
                                                            }
                                                        }
                                                    }
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.Y -> {
                                                    if (isDown && redoStack.isNotEmpty()) {
                                                        undoStack = (undoStack + editorValue).takeLast(60)
                                                        editorValue = redoStack.last()
                                                        redoStack = redoStack.dropLast(1)
                                                    }
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.Slash -> {
                                                    if (isDown) applyEditorChange(CodeEditorEngine.toggleComment(editorValue, activeLang))
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.F -> {
                                                    if (isDown) showFind = !showFind
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.S -> {
                                                    if (isDown) {
                                                        persist()
                                                        activeFile?.let {
                                                            val ok = saveToDownloads(context, it.name, editorValue.text)
                                                            Toast.makeText(context, if (ok) "Saved to Downloads/DayCoder" else "Save failed", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.RightBracket -> {
                                                    if (isDown) applyEditorChange(CodeEditorEngine.insertTab(editorValue))
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.LeftBracket -> {
                                                    if (isDown) applyEditorChange(CodeEditorEngine.outdent(editorValue))
                                                    return@onPreviewKeyEvent true
                                                }
                                                Key.Enter -> {
                                                    if (isDown) execute()
                                                    return@onPreviewKeyEvent true
                                                }
                                                else -> {}
                                            }
                                        }

                                        // Shift+Alt+F formats code
                                        if (shift && alt && k == Key.F) {
                                            if (isDown) {
                                                val formatted = CodeEditorEngine.formatCode(editorValue.text, activeLang)
                                                if (formatted != editorValue.text) {
                                                    applyEditorChange(TextFieldValue(formatted, TextRange(editorValue.selection.start.coerceAtMost(formatted.length))))
                                                    Toast.makeText(context, "Formatted", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            return@onPreviewKeyEvent true
                                        }

                                        if (isUp && (k == Key.Tab || k == Key.F5)) return@onPreviewKeyEvent true
                                        false
                                    }
                            )
                        }
                    }

                    // Quick symbol bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(gutterBg)
                            .border(0.5.dp, cardBorder)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        QUICK_SYMBOLS.forEach { (ins, label) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (darkMode) Color(0xFF172D3C) else Color.White)
                                    .border(0.5.dp, cardBorder, RoundedCornerShape(8.dp))
                                    .clickable { insertSym(ins) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(label, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = accent)
                            }
                        }
                    }

                    // Editor status bar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (darkMode) Color(0xFF0A1F2E) else Color(0xFFE0F2F7))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            "Ln $curLine, Col $curCol  ·  Spaces: 4  ·  UTF-8",
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = muted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (autoIndent && autoClose) "Smart ON" else "Smart OFF",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (autoIndent && autoClose) accent else muted,
                                modifier = Modifier.clickable {
                                    val next = !(autoIndent && autoClose)
                                    autoIndent = next
                                    autoClose = next
                                }
                            )
                            Text(
                                activeLang.label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = ink.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // INTEGRATED TERMINAL (single surface — type right after the prompt & press Enter!)
            val termBg = if (darkMode) Color(0xFF07131C) else Color(0xFFF6FBFD)
            val termVisualTransform = remember(errRanges, darkMode, accent) {
                VisualTransformation { text ->
                    val raw = text.text
                    val builder = AnnotatedString.Builder(raw)
                    for ((s, e) in errRanges) {
                        val safeS = s.coerceIn(0, raw.length)
                        val safeE = e.coerceIn(safeS, raw.length)
                        if (safeE > safeS) {
                            builder.addStyle(SpanStyle(color = Color(0xFFEF4444)), safeS, safeE)
                        }
                    }
                    TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
                }
            }
            val termInteraction = remember { MutableInteractionSource() }

            Box(
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(termBg)
                    .border(
                        if (running || waitingForInput) 1.5.dp else 1.dp,
                        if (waitingForInput) accent else cardBorder,
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Compact terminal header bar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(gutterBg)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Terminal, null, tint = accent, modifier = Modifier.size(15.dp))
                            Text(
                                when {
                                    waitingForInput || (running && (activeNativeSession != null || activePySession != null)) ->
                                        "TERMINAL · type & press Enter"
                                    running -> "TERMINAL · running…"
                                    result != null -> buildString {
                                        append(result!!.engineLabel.ifBlank { "TERMINAL" })
                                        if (result!!.elapsedMs > 0) append(" · ${result!!.elapsedMs} ms")
                                    }
                                    else -> "TERMINAL · ${activeLang.activeEngineHint(runMode, nativeCAvailable, nativePyAvailable, offlineTsAvailable)}"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (waitingForInput || (running && (activeNativeSession != null || activePySession != null))) accent else muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (activeLang == CodeLanguage.HTML) {
                                Text(
                                    if (showHtmlPreview) "Terminal" else "Preview",
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent,
                                    modifier = Modifier.clickable { showHtmlPreview = !showHtmlPreview }
                                )
                            }
                            if (committedOutput.isNotEmpty() || pendingInput.isNotEmpty()) {
                                Icon(
                                    Icons.Rounded.ContentCopy, "Copy", tint = accent,
                                    modifier = Modifier.size(16.dp).clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Terminal", committedOutput + pendingInput))
                                        Toast.makeText(context, "Copied terminal", Toast.LENGTH_SHORT).show()
                                    }
                                )
                                Text("Clear", fontSize = 11.sp, color = muted, modifier = Modifier.clickable {
                                    committedOutput = ""
                                    pendingInput = ""
                                    terminalSelection = TextRange.Zero
                                    errRanges = emptyList()
                                    result = null
                                })
                            }
                        }
                    }

                    if (showHtmlPreview && activeLang == CodeLanguage.HTML) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.apply {
                                        javaScriptEnabled = true
                                        blockNetworkLoads = true
                                        allowFileAccess = false
                                        allowContentAccess = false
                                    }
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldInterceptRequest(v: WebView?, r: WebResourceRequest?): WebResourceResponse? =
                                            WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                    }
                                }
                            },
                            update = { it.loadDataWithBaseURL("about:blank", htmlPreview.ifBlank { editorValue.text }, "text/html", "UTF-8", null) },
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    } else {
                        // Single unified interactive terminal surface
                        val combined = committedOutput + pendingInput
                        val displaySelection = TextRange(
                            terminalSelection.start.coerceIn(0, combined.length),
                            terminalSelection.end.coerceIn(0, combined.length)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clickable(
                                    interactionSource = termInteraction,
                                    indication = null
                                ) {
                                    terminalSelection = TextRange(combined.length)
                                    terminalFocus.requestFocus()
                                    keyboardController?.show()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .verticalScroll(termScroll)
                        ) {
                            if (combined.isEmpty() && !running) {
                                Text(
                                    if (runMode == RunMode.ONLINE) {
                                        "Online mode: type any stdin lines here before tapping ▶ Run."
                                    } else {
                                        "Tap ▶ Run to start. Output & input appear right here — just type after any prompt and press Enter."
                                    },
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.5.sp,
                                    lineHeight = 17.sp,
                                    color = muted
                                )
                            }
                            BasicTextField(
                                value = TextFieldValue(combined, displaySelection),
                                onValueChange = { tv ->
                                    val newVal = tv.text
                                    if (newVal == combined) {
                                        terminalSelection = tv.selection
                                    } else if (running) {
                                        if (!newVal.startsWith(committedOutput)) {
                                            // Lock committed program output so Backspace can never erase it
                                            val delta = newVal.length - combined.length
                                            if (delta > 0) {
                                                val insEnd = tv.selection.start.coerceIn(0, newVal.length)
                                                val insStart = (insEnd - delta).coerceIn(0, insEnd)
                                                val inserted = newVal.substring(insStart, insEnd)
                                                if (inserted.contains('\n')) {
                                                    val merged = pendingInput + inserted
                                                    val nlIdx = merged.lastIndexOf('\n')
                                                    val block = merged.substring(0, nlIdx)
                                                    val rem = merged.substring(nlIdx + 1)
                                                    committedOutput += block + "\n"
                                                    pendingInput = rem
                                                    block.split('\n').forEach { submitTerminalLine(it) }
                                                } else {
                                                    pendingInput += inserted
                                                }
                                            }
                                            terminalSelection = TextRange((committedOutput + pendingInput).length)
                                        } else {
                                            val rawSuffix = newVal.substring(committedOutput.length)
                                            val nlIdx = rawSuffix.lastIndexOf('\n')
                                            if (nlIdx >= 0) {
                                                val linesBlock = rawSuffix.substring(0, nlIdx)
                                                val remainder = rawSuffix.substring(nlIdx + 1)
                                                committedOutput += linesBlock + "\n"
                                                pendingInput = remainder
                                                terminalSelection = TextRange((committedOutput + pendingInput).length)
                                                linesBlock.split('\n').forEach { submitTerminalLine(it) }
                                            } else {
                                                pendingInput = rawSuffix
                                                terminalSelection = tv.selection
                                            }
                                        }
                                    } else {
                                        // Idle: let user type pre-run stdin (used in Online mode or quick batch input) directly in terminal
                                        if (committedOutput.isEmpty()) {
                                            pendingInput = newVal
                                            terminalSelection = tv.selection
                                        } else if (newVal.startsWith(committedOutput)) {
                                            pendingInput = newVal.substring(committedOutput.length)
                                            terminalSelection = tv.selection
                                        } else {
                                            terminalSelection = TextRange(combined.length)
                                        }
                                    }
                                },
                                visualTransformation = termVisualTransform,
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    color = if (result?.isInfo == true) muted else ink
                                ),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(terminalFocus)
                                    .focusProperties {
                                        up = FocusRequester.Cancel
                                        down = FocusRequester.Cancel
                                        left = FocusRequester.Cancel
                                        right = FocusRequester.Cancel
                                        next = FocusRequester.Cancel
                                        previous = FocusRequester.Cancel
                                    }
                                    .onPreviewKeyEvent { ev ->
                                        val k = ev.key
                                        if (k == Key.DirectionUp || k == Key.DirectionDown || k == Key.DirectionLeft || k == Key.DirectionRight) {
                                            if (ev.type == KeyEventType.KeyDown) {
                                                val shift = ev.isShiftPressed
                                                val cur = TextFieldValue(combined, displaySelection)
                                                val nextVal = when (k) {
                                                    Key.DirectionLeft -> CodeEditorEngine.moveCursorHorizontal(cur, -1, shift)
                                                    Key.DirectionRight -> CodeEditorEngine.moveCursorHorizontal(cur, 1, shift)
                                                    Key.DirectionUp -> CodeEditorEngine.moveCursorVertical(cur, -1, shift)
                                                    else -> CodeEditorEngine.moveCursorVertical(cur, 1, shift)
                                                }
                                                terminalSelection = nextVal.selection
                                            }
                                            return@onPreviewKeyEvent true
                                        }
                                        false
                                    }
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    // Settings Bottom Sheet (Theme, Engine, Font, GitHub, Check for Updates, Credit!)
    if (showSettings) {
        ModalBottomSheet(onDismissRequest = { showSettings = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Day Coder Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Version ${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = muted)

                // Dark Mode
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(if (darkMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode, null, tint = accent)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark Mode", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Obsidian-cyan glass IDE theme", fontSize = 11.sp, color = muted)
                    }
                    Switch(checked = darkMode, onCheckedChange = { onToggleDark() })
                }

                // Font Size
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Editor Font Size", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onChangeFontSize(fontSizeSp - 1) }) { Text("A-", fontWeight = FontWeight.Bold) }
                        Text("${fontSizeSp} sp", fontWeight = FontWeight.Bold, color = accent)
                        TextButton(onClick = { onChangeFontSize(fontSizeSp + 1) }) { Text("A+", fontWeight = FontWeight.Bold) }
                    }
                }

                // GitHub & Check for Updates
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accent.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { openUrl(context, OnlineCodeRunner.GITHUB_REPO_URL) }
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, null, tint = accent)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Open GitHub Repository", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("github.com/RaceAnime/day-coder", fontSize = 11.sp, color = muted)
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable(enabled = !checkingUpdate) {
                                checkingUpdate = true
                                updateInfo = null
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        OnlineCodeRunner.checkForUpdates(BuildConfig.VERSION_NAME)
                                    }
                                    updateInfo = res
                                    checkingUpdate = false
                                }
                            }
                        ) {
                            if (checkingUpdate) {
                                CircularProgressIndicator(strokeWidth = 2.dp, color = accent, modifier = Modifier.size(20.dp))
                            } else {
                                Icon(Icons.Rounded.SystemUpdate, null, tint = accent)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Check for Updates", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                val statusMsg = when {
                                    checkingUpdate -> "Checking GitHub Releases…"
                                    updateInfo == null -> "Tap to check latest version on GitHub"
                                    updateInfo!!.error.isNotEmpty() -> updateInfo!!.error
                                    updateInfo!!.hasUpdate -> "New version ${updateInfo!!.latestTag} available!"
                                    else -> "You're on the latest version (${updateInfo!!.latestTag.ifBlank { "v${BuildConfig.VERSION_NAME}" }})"
                                }
                                Text(statusMsg, fontSize = 11.sp, color = if (updateInfo?.hasUpdate == true) Color(0xFF10B981) else muted)
                            }
                        }

                        if (updateInfo?.hasUpdate == true) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent)
                                    .clickable { openUrl(context, updateInfo!!.releaseUrl) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Download ${updateInfo!!.latestTag} on GitHub", color = onAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }

                // Credit Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(14.dp).fillMaxWidth()) {
                        Text(
                            "Made with \uD83D\uDC95 by Great Love Sovereign",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = ink,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    if (showFiles) {
        ModalBottomSheet(onDismissRequest = { showFiles = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.65f).padding(horizontal = 18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Workspace (${files.size})", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showFiles = false; importLauncher.launch(arrayOf("text/*", "application/json", "*/*")) }) {
                            Text("Import")
                        }
                        TextButton(onClick = {
                            newLang = activeLang
                            newName = "program.${activeLang.ext}"
                            showNew = true
                        }) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(files.sortedByDescending { it.updatedAt }, key = { it.id }) { f ->
                        val cur = f.id == activeFile?.id
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (cur) accent.copy(alpha = 0.16f) else Color.Transparent)
                                .border(0.5.dp, cardBorder, RoundedCornerShape(14.dp))
                                .clickable {
                                    persist()
                                    activeId = f.id
                                    editorValue = TextFieldValue(f.content)
                                    activeLang = f.language
                                    showFiles = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if (f.language.offlineCapable) Color(0xFF10B981) else Color(0xFF38BDF8)))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(f.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("${f.language.label} · ${f.content.lines().size} lines", fontSize = 11.sp, color = muted)
                            }
                            if (files.size > 1) {
                                IconButton(onClick = { onDeleteFile(f.id) }) {
                                    Icon(Icons.Rounded.Delete, "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNew) {
        AlertDialog(
            onDismissRequest = { showNew = false },
            title = { Text("New Code File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("File name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CodeLanguage.entries.forEach { l ->
                            val sel = newLang == l
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (sel) accent.copy(alpha = 0.22f) else Color.Transparent,
                                border = BorderStroke(1.dp, if (sel) accent else cardBorder),
                                modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                                    newLang = l
                                    val stem = newName.substringBeforeLast('.').ifBlank { "program" }
                                    newName = "$stem.${l.ext}"
                                }
                            ) { Text(l.label, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateFile(newName.trim().ifBlank { "program.${newLang.ext}" }, newLang, newLang.template)
                    showNew = false
                    showFiles = false
                }) { Text("Create", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showNew = false }) { Text("Cancel") } }
        )
    }
}
