package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.ConsoleEntry
import com.example.data.model.ConsoleLevel
import com.example.data.model.ViewportMode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalSyntaxPalette
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream

private const val LOCAL_HOST = "spck.local"

private class SpckConsoleBridge(
    private val onLog: (ConsoleLevel, String) -> Unit
) {
    @JavascriptInterface
    fun postLog(level: String, message: String) {
        val mapped = when (level.uppercase()) {
            "WARN" -> ConsoleLevel.WARN
            "ERROR" -> ConsoleLevel.ERROR
            "INFO" -> ConsoleLevel.INFO
            "RESULT" -> ConsoleLevel.RESULT
            else -> ConsoleLevel.LOG
        }
        onLog(mapped, message)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LivePreviewScreen(
    projectDir: File,
    entryRelativePath: String,
    consoleLogs: List<ConsoleEntry>,
    onAppendLog: (ConsoleLevel, String) -> Unit,
    onClearLogs: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    var viewportMode by remember { mutableStateOf(ViewportMode.FULL) }
    var showConsole by remember { mutableStateOf(false) }
    var inspectorActive by remember { mutableStateOf(false) }
    var consoleFilter by remember { mutableStateOf<ConsoleLevel?>(null) }
    var replInput by remember { mutableStateOf("") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val entryUrl = "https://$LOCAL_HOST/$entryRelativePath"
    val filteredLogs = remember(consoleLogs, consoleFilter) {
        if (consoleFilter == null) consoleLogs else consoleLogs.filter { it.level == consoleFilter }
    }

    Scaffold(
        containerColor = palette.editorBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surfaceChrome,
                    titleContentColor = palette.textPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("preview_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close Preview", tint = palette.textPrimary)
                    }
                },
                title = {
                    Column {
                        Text(
                            text = entryRelativePath,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = viewportMode.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.accent
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            viewportMode = when (viewportMode) {
                                ViewportMode.FULL -> ViewportMode.MOBILE
                                ViewportMode.MOBILE -> ViewportMode.TABLET
                                ViewportMode.TABLET -> ViewportMode.DESKTOP
                                ViewportMode.DESKTOP -> ViewportMode.FULL
                            }
                        },
                        modifier = Modifier.testTag("preview_viewport_btn")
                    ) {
                        val icon = when (viewportMode) {
                            ViewportMode.MOBILE -> Icons.Rounded.PhoneAndroid
                            ViewportMode.TABLET -> Icons.Rounded.TabletAndroid
                            ViewportMode.DESKTOP -> Icons.Rounded.DesktopWindows
                            ViewportMode.FULL -> Icons.Rounded.Laptop
                        }
                        Icon(icon, contentDescription = "Switch viewport", tint = palette.accent)
                    }
                    IconButton(
                        onClick = {
                            inspectorActive = !inspectorActive
                            webViewRef?.evaluateJavascript(
                                if (inspectorActive) INSPECTOR_ENABLE_JS else INSPECTOR_DISABLE_JS,
                                null
                            )
                            if (inspectorActive) showConsole = true
                        },
                        modifier = Modifier.testTag("preview_inspector_btn")
                    ) {
                        Icon(
                            Icons.Rounded.BugReport,
                            contentDescription = "DOM Inspector",
                            tint = if (inspectorActive) palette.runGreen else palette.gutterText
                        )
                    }
                    IconButton(
                        onClick = { showConsole = !showConsole },
                        modifier = Modifier.testTag("preview_console_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Terminal,
                            contentDescription = "Toggle JS Console",
                            tint = if (showConsole) palette.accent else palette.textPrimary
                        )
                    }
                    IconButton(
                        onClick = {
                            onClearLogs()
                            webViewRef?.loadUrl(entryUrl)
                        },
                        modifier = Modifier.testTag("preview_refresh_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reload Preview", tint = palette.textPrimary)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(color = palette.borderSubtle)

            // Responsive WebView Stage
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(palette.gutterBg),
                contentAlignment = Alignment.TopCenter
            ) {
                val frameWidth = viewportMode.widthDp?.dp?.coerceAtMost(maxWidth) ?: maxWidth
                Box(
                    modifier = Modifier
                        .width(frameWidth)
                        .fillMaxHeight()
                        .border(
                            width = if (viewportMode == ViewportMode.FULL) 0.dp else 1.dp,
                            color = palette.borderSubtle
                        )
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true

                                addJavascriptInterface(
                                    SpckConsoleBridge { lvl, msg ->
                                        post { onAppendLog(lvl, msg) }
                                    },
                                    "SpckBridge"
                                )

                                webChromeClient = object : WebChromeClient() {
                                    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                                        val lvl = when (consoleMessage.messageLevel()) {
                                            ConsoleMessage.MessageLevel.ERROR -> ConsoleLevel.ERROR
                                            ConsoleMessage.MessageLevel.WARNING -> ConsoleLevel.WARN
                                            ConsoleMessage.MessageLevel.TIP -> ConsoleLevel.INFO
                                            else -> ConsoleLevel.LOG
                                        }
                                        post {
                                            onAppendLog(
                                                lvl,
                                                "${consoleMessage.message()} (Ln ${consoleMessage.lineNumber()})"
                                            )
                                        }
                                        return true
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView,
                                        request: WebResourceRequest
                                    ): WebResourceResponse? {
                                        val uri = request.url
                                        if (uri.host != LOCAL_HOST) return super.shouldInterceptRequest(view, request)
                                        val rel = uri.path?.trimStart('/').orEmpty().ifEmpty { "index.html" }
                                        return serveLocalProjectResource(projectDir, rel)
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        super.onPageFinished(view, url)
                                        view.evaluateJavascript(CONSOLE_HOOK_JS, null)
                                    }
                                }

                                loadUrl(entryUrl)
                                webViewRef = this
                            }
                        }
                    )
                }
            }

            // Collapsible Bottom JS Console & Interactive REPL
            AnimatedVisibility(visible = showConsole) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .background(palette.surfaceChrome)
                ) {
                    HorizontalDivider(color = palette.accent.copy(alpha = 0.5f), thickness = 1.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Console", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                        ConsoleFilterChip("All", consoleFilter == null) { consoleFilter = null }
                        ConsoleFilterChip("Log", consoleFilter == ConsoleLevel.LOG) { consoleFilter = ConsoleLevel.LOG }
                        ConsoleFilterChip("Warn", consoleFilter == ConsoleLevel.WARN) { consoleFilter = ConsoleLevel.WARN }
                        ConsoleFilterChip("Err", consoleFilter == ConsoleLevel.ERROR) { consoleFilter = ConsoleLevel.ERROR }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onClearLogs, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear console", tint = palette.gutterText, modifier = Modifier.size(18.dp))
                        }
                    }
                    HorizontalDivider(color = palette.borderSubtle)

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (filteredLogs.isEmpty()) {
                            item {
                                Text(
                                    text = "Console ready — logs, errors, and REPL results appear here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.gutterText,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        } else {
                            items(filteredLogs, key = { it.id }) { entry ->
                                ConsoleEntryRow(entry)
                            }
                        }
                    }

                    HorizontalDivider(color = palette.borderSubtle)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = ">",
                            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                        )
                        CompactIdeInput(
                            value = replInput,
                            onValueChange = { replInput = it },
                            placeholder = "Evaluate JavaScript expression...",
                            modifier = Modifier.weight(1f).testTag("console_repl_input")
                        )
                        IconButton(
                            onClick = {
                                val expr = replInput.trim()
                                if (expr.isNotEmpty()) {
                                    onAppendLog(ConsoleLevel.INFO, "> $expr")
                                    webViewRef?.evaluateJavascript(
                                        """(function(){ try { var r = eval(${org.json.JSONObject.quote(expr)}); return typeof r === 'object' ? JSON.stringify(r) : String(r); } catch(e) { return 'Error: ' + e.message; } })()"""
                                    ) { result ->
                                        val cleaned = result?.trim('"')?.replace("\\\"", "\"")?.replace("\\n", "\n") ?: "undefined"
                                        val lvl = if (cleaned.startsWith("Error:")) ConsoleLevel.ERROR else ConsoleLevel.RESULT
                                        onAppendLog(lvl, "← $cleaned")
                                    }
                                    replInput = ""
                                }
                            },
                            modifier = Modifier.size(36.dp).testTag("console_repl_run_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Evaluate JS", tint = palette.runGreen)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalSyntaxPalette.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) palette.accent.copy(alpha = 0.2f) else palette.surfaceElevated,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) palette.accent else palette.gutterText,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ConsoleEntryRow(entry: ConsoleEntry) {
    val palette = LocalSyntaxPalette.current
    val (color, bg) = when (entry.level) {
        ConsoleLevel.ERROR -> palette.diffRemoveText to palette.diffRemoveBg
        ConsoleLevel.WARN -> Color(0xFFFBBF24) to Color(0x22FBBF24)
        ConsoleLevel.RESULT -> palette.runGreen to palette.diffAddBg
        ConsoleLevel.INFO -> palette.accent to Color.Transparent
        ConsoleLevel.LOG -> palette.textPrimary to Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = entry.timestamp,
            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = palette.gutterText)
        )
        Text(
            text = entry.message,
            style = TextStyle(fontFamily = JetBrainsMonoFamily, fontSize = 12.sp, color = color),
            modifier = Modifier.weight(1f)
        )
    }
}

private fun serveLocalProjectResource(projectDir: File, relativePath: String): WebResourceResponse {
    val target = File(projectDir, relativePath)
    if (!target.canonicalPath.startsWith(projectDir.canonicalPath) || !target.exists() || !target.isFile) {
        val html404 = "<html><body style='background:#141824;color:#f87171;font-family:sans-serif;padding:24px;'><h3>404 — File Not Found</h3><p>$relativePath</p></body></html>"
        return WebResourceResponse("text/html", "UTF-8", 404, "Not Found", emptyMap(), ByteArrayInputStream(html404.toByteArray()))
    }

    val ext = target.extension.lowercase()
    if (ext == "md" || ext == "markdown") {
        val rendered = wrapMarkdownAsHtml(target.name, target.readText())
        return WebResourceResponse("text/html", "UTF-8", ByteArrayInputStream(rendered.toByteArray()))
    }
    if (ext == "svg") {
        val rendered = wrapSvgAsHtml(target.name, target.readText())
        return WebResourceResponse("text/html", "UTF-8", ByteArrayInputStream(rendered.toByteArray()))
    }

    val mime = when (ext) {
        "html", "htm" -> "text/html"
        "css" -> "text/css"
        "js", "mjs", "jsx" -> "application/javascript"
        "ts", "tsx" -> "text/plain"
        "json" -> "application/json"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "xml" -> "application/xml"
        else -> "text/plain"
    }
    return WebResourceResponse(mime, "UTF-8", FileInputStream(target))
}

private fun wrapMarkdownAsHtml(title: String, markdown: String): String {
    val escaped = markdown.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
    var html = escaped
        .replace(Regex("(?m)^### (.+)$"), "<h3>$1</h3>")
        .replace(Regex("(?m)^## (.+)$"), "<h2>$1</h2>")
        .replace(Regex("(?m)^# (.+)$"), "<h1>$1</h1>")
        .replace(Regex("(?m)^> (.+)$"), "<blockquote>$1</blockquote>")
        .replace(Regex("(?s)```[a-zA-Z]*\\n(.*?)```"), "<pre><code>$1</code></pre>")
        .replace(Regex("`([^`]+)`"), "<code>$1</code>")
        .replace(Regex("\\*\\*([^*]+)\\*\\*"), "<strong>$1</strong>")
        .replace(Regex("(?m)^- \\[x\\] (.+)$"), "<li class='done'>☑ $1</li>")
        .replace(Regex("(?m)^- \\[ \\] (.+)$"), "<li>☐ $1</li>")
        .replace(Regex("(?m)^- (.+)$"), "<li>• $1</li>")
        .replace("\n\n", "<br/><br/>")

    return """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0"/>
<title>$title</title>
<style>
  body { background:#0f1420; color:#e6edf7; font-family:system-ui,sans-serif; padding:22px; line-height:1.65; max-width:720px; margin:0 auto; }
  h1,h2,h3 { color:#38bdf8; margin-top:18px; }
  code { background:#1e293b; color:#6ee7b7; padding:2px 6px; border-radius:6px; font-family:monospace; }
  pre { background:#182032; border:1px solid #2a3652; padding:14px; border-radius:12px; overflow-x:auto; }
  pre code { background:none; padding:0; }
  blockquote { border-left:3px solid #38bdf8; margin:12px 0; padding:6px 14px; background:#182032; border-radius:0 8px 8px 0; color:#94a3b8; }
  li { list-style:none; margin:4px 0; }
  li.done { color:#34d399; }
</style>
</head>
<body>$html</body>
</html>
    """.trimIndent()
}

private fun wrapSvgAsHtml(title: String, svgSource: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0"/>
<title>$title</title>
<style>
  body {
    margin:0; min-height:100vh; display:grid; place-items:center;
    background-color:#141824;
    background-image: linear-gradient(45deg, #1d2436 25%, transparent 25%),
      linear-gradient(-45deg, #1d2436 25%, transparent 25%),
      linear-gradient(45deg, transparent 75%, #1d2436 75%),
      linear-gradient(-45deg, transparent 75%, #1d2436 75%);
    background-size: 24px 24px;
    background-position: 0 0, 0 12px, 12px -12px, -12px 0;
  }
  svg { max-width:92vw; max-height:85vh; }
</style>
</head>
<body>$svgSource</body>
</html>
""".trimIndent()

private val CONSOLE_HOOK_JS = """
(function() {
  if (window.__spckHooked) return;
  window.__spckHooked = true;
  window.addEventListener('error', function(e) {
    if (window.SpckBridge) SpckBridge.postLog('ERROR', e.message + ' (Ln ' + e.lineno + ')');
  });
  window.addEventListener('unhandledrejection', function(e) {
    if (window.SpckBridge) SpckBridge.postLog('ERROR', 'Unhandled Promise: ' + String(e.reason));
  });
})();
""".trimIndent()

private val INSPECTOR_ENABLE_JS = """
(function() {
  if (window.__spckInspector) return;
  window.__spckInspector = function(e) {
    e.preventDefault();
    e.stopPropagation();
    var el = e.target;
    var rect = el.getBoundingClientRect();
    var prevOutline = el.style.outline;
    el.style.outline = '2px solid #38bdf8';
    setTimeout(function(){ el.style.outline = prevOutline; }, 1200);
    var desc = '<' + el.tagName.toLowerCase() +
      (el.id ? '#' + el.id : '') +
      (el.className && typeof el.className === 'string' ? '.' + el.className.trim().split(/\s+/).join('.') : '') +
      '> ' + Math.round(rect.width) + 'x' + Math.round(rect.height) + 'px';
    if (window.SpckBridge) SpckBridge.postLog('INFO', 'DOM Inspect: ' + desc);
  };
  document.addEventListener('click', window.__spckInspector, true);
  if (window.SpckBridge) SpckBridge.postLog('INFO', 'DOM Inspector enabled — tap any element to inspect.');
})();
""".trimIndent()

private val INSPECTOR_DISABLE_JS = """
(function() {
  if (window.__spckInspector) {
    document.removeEventListener('click', window.__spckInspector, true);
    window.__spckInspector = null;
  }
})();
""".trimIndent()
