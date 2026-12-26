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
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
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
import com.codestudio.app.engine.CodeFile
import com.codestudio.app.engine.CodeLanguage
import com.codestudio.app.engine.CodeRepository
import com.codestudio.app.engine.CodeRunResult
import com.codestudio.app.engine.LocalDbRunner
import com.codestudio.app.engine.MiniCLikeRunner
import com.codestudio.app.engine.MiniPythonRunner
import com.codestudio.app.engine.OnlineCodeRunner
import com.codestudio.app.engine.RunMode
import com.codestudio.app.engine.SyntaxHighlighter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream

private val QUICK_SYMBOLS = listOf(
    "    " to "Tab",
    "{" to "{", "}" to "}", "(" to "(", ")" to ")", "[" to "[", "]" to "]",
    ";" to ";", ":" to ":", "=" to "=", "\"" to "\"", "'" to "'",
    "#" to "#", "_" to "_", "->" to "->", "<<" to "<<", ">>" to ">>",
    "&&" to "&&", "||" to "||", "!=" to "!=", "==" to "==", "<=" to "<=", ">=" to ">="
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
                CodeStudioRoot(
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
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/CodeStudio")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "CodeStudio").apply { mkdirs() }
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

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun CodeStudioRoot(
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

    var stdinText by remember { mutableStateOf("") }
    var bottomTab by remember { mutableIntStateOf(0) } // 0=Console, 1=Preview, 2=Input
    var result by remember { mutableStateOf<CodeRunResult?>(null) }
    var running by remember { mutableStateOf(false) }
    var htmlPreview by remember { mutableStateOf("") }

    var showFiles by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("main.c") }
    var newLang by remember { mutableStateOf(CodeLanguage.C) }
    var jsWebView by remember { mutableStateOf<WebView?>(null) }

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

    fun runJsOffline(code: String) {
        val wv = jsWebView ?: run {
            running = false
            result = CodeRunResult("", "JS engine initializing — tap Run again", 0L, "Offline JS")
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
        wv.loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
    }

    fun execute() {
        persist()
        val code = editorValue.text
        val lang = activeLang
        if (lang == CodeLanguage.HTML) {
            htmlPreview = code
            bottomTab = 1
            result = CodeRunResult("Live HTML/CSS/JS preview updated.", "", 0L, "Local Preview", isInfo = true)
            return
        }
        if (lang == CodeLanguage.JSON) {
            bottomTab = 0
            result = LocalDbRunner.validateJson(code)
            return
        }
        val useOnline = when (runMode) {
            RunMode.ONLINE -> lang.wandboxCompiler != null
            RunMode.OFFLINE -> false
            RunMode.AUTO -> !lang.offlineCapable && lang.wandboxCompiler != null
        }
        running = true
        bottomTab = 0
        if (useOnline) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { OnlineCodeRunner.execute(lang, code, stdinText) }
                result = res
                running = false
            }
        } else {
            when (lang) {
                CodeLanguage.JAVASCRIPT -> runJsOffline(code)
                CodeLanguage.PYTHON -> scope.launch {
                    result = withContext(Dispatchers.Default) { MiniPythonRunner.run(code, stdinText).copy(engineLabel = "Offline Python") }
                    running = false
                }
                CodeLanguage.C, CodeLanguage.CPP, CodeLanguage.JAVA -> scope.launch {
                    result = withContext(Dispatchers.Default) { MiniCLikeRunner.run(lang, code, stdinText) }
                    running = false
                }
                CodeLanguage.SQL -> scope.launch {
                    result = withContext(Dispatchers.Default) { LocalDbRunner.runSql(code) }
                    running = false
                }
                else -> {
                    running = false
                    result = CodeRunResult("", "${lang.label} requires Online mode. Tap the mode pill at the top to switch to Online.", 0L, "Offline")
                }
            }
        }
    }

    fun insertSym(sym: String) {
        val c = editorValue
        val s = c.selection.min.coerceIn(0, c.text.length)
        val e = c.selection.max.coerceIn(s, c.text.length)
        editorValue = TextFieldValue(c.text.substring(0, s) + sym + c.text.substring(e), TextRange(s + sym.length))
    }

    val highlighter = remember(activeLang, darkMode) {
        VisualTransformation { text ->
            TransformedText(SyntaxHighlighter.highlight(text.text, activeLang, darkMode), OffsetMapping.Identity)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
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
                    result = CodeRunResult(out, err, ms, "Offline JS (ES6+)")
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
                        activeFile?.name ?: "Code Studio",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${activeLang.label} · Tap to switch files",
                        fontSize = 10.sp,
                        color = muted,
                        maxLines = 1
                    )
                }
                IconButton(onClick = onToggleDark) {
                    Icon(if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, "Theme", tint = ink, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { showFiles = true }) {
                    Icon(Icons.Rounded.FolderOpen, "Files", tint = ink, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = {
                    persist()
                    activeFile?.let {
                        val ok = saveToDownloads(context, it.name, editorValue.text)
                        Toast.makeText(context, if (ok) "Saved to Downloads/CodeStudio" else "Save failed", Toast.LENGTH_SHORT).show()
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
            }

            Spacer(Modifier.height(6.dp))

            // Mode switch + Run bar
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
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(accent)
                        .clickable(enabled = !running) { execute() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (running) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = onAccent, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Running", color = onAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.PlayArrow, null, tint = onAccent, modifier = Modifier.size(18.dp))
                            Text("Run", color = onAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Languages + font size row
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
                            if (l == CodeLanguage.HTML) htmlPreview = editorValue.text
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
                Surface(
                    shape = RoundedCornerShape(50), color = cardBg, border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onChangeFontSize(fontSizeSp - 1) }
                ) { Text("A-", fontSize = 11.sp, color = ink, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) }
                Surface(
                    shape = RoundedCornerShape(50), color = cardBg, border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onChangeFontSize(fontSizeSp + 1) }
                ) { Text("A+", fontSize = 11.sp, color = ink, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) }
            }

            Spacer(Modifier.height(8.dp))

            // Code editor panel
            val lineCount = editorValue.text.count { it == '\n' } + 1
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            Box(
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(editorBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(vScroll)) {
                        Column(
                            modifier = Modifier.width(38.dp).background(gutterBg).padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            for (ln in 1..lineCount) {
                                Text(
                                    "$ln",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp + 6).sp,
                                    color = muted,
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f).horizontalScroll(hScroll).padding(10.dp)) {
                            if (editorValue.text.isEmpty()) {
                                Text("Write ${activeLang.label} code here…", fontFamily = FontFamily.Monospace, fontSize = fontSizeSp.sp, color = muted)
                            }
                            BasicTextField(
                                value = editorValue,
                                onValueChange = { editorValue = it },
                                visualTransformation = highlighter,
                                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp + 6).sp, color = ink),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.widthIn(min = 680.dp)
                            )
                        }
                    }
                    // Symbol bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(gutterBg)
                            .border(0.5.dp, cardBorder)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 6.dp, vertical = 5.dp),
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
                }
            }

            Spacer(Modifier.height(8.dp))

            // Bottom Console / Preview / Stdin panel
            Box(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    TabRow(selectedTabIndex = bottomTab, containerColor = Color.Transparent) {
                        Tab(selected = bottomTab == 0, onClick = { bottomTab = 0 }, text = { Text("Console", fontSize = 12.sp) })
                        Tab(selected = bottomTab == 1, onClick = {
                            bottomTab = 1
                            if (activeLang == CodeLanguage.HTML) htmlPreview = editorValue.text
                        }, text = { Text("Preview", fontSize = 12.sp) })
                        Tab(selected = bottomTab == 2, onClick = { bottomTab = 2 }, text = { Text("Input", fontSize = 12.sp) })
                    }
                    when (bottomTab) {
                        0 -> {
                            val r = result
                            Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        if (r != null) buildString {
                                            append(r.engineLabel.ifBlank { "Output" })
                                            if (r.elapsedMs > 0) append(" · ${r.elapsedMs} ms")
                                        } else "Output",
                                        fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = muted
                                    )
                                    if (r != null && (r.output.isNotEmpty() || r.error.isNotEmpty())) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Icon(
                                                Icons.Rounded.ContentCopy, "Copy", tint = accent,
                                                modifier = Modifier.size(16.dp).clickable {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("Output", listOf(r.output, r.error).filter { it.isNotBlank() }.joinToString("\n")))
                                                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                                }
                                            )
                                            Text("Clear", fontSize = 11.sp, color = muted, modifier = Modifier.clickable { result = null })
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState())) {
                                    if (r == null) {
                                        Text(
                                            "Auto runs C/C++/Java/Python/JS/HTML/SQL/JSON offline instantaneously, and Go/Rust/TS/Bash via Online Wandbox.\nSwitch to Online anytime for full GCC 13 / OpenJDK 21 / CPython 3.13!",
                                            fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = muted
                                        )
                                    } else {
                                        if (r.output.isNotEmpty()) {
                                            Text(r.output, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = if (r.isInfo) muted else ink)
                                        }
                                        if (r.error.isNotEmpty()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(r.error, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = Color(0xFFEF4444))
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            if (activeLang != CodeLanguage.HTML && htmlPreview.isBlank()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Open or switch to HTML for live preview.", fontSize = 12.sp, color = muted)
                                }
                            } else {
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
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        2 -> {
                            Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                Text("Standard Input (stdin for scanf / cin / Scanner / input())", fontSize = 11.sp, color = muted)
                                Spacer(Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = stdinText,
                                    onValueChange = { stdinText = it },
                                    placeholder = { Text("Enter input values (space or newline separated)…", fontSize = 12.sp) },
                                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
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
