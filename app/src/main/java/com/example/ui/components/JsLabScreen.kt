package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.CodeLanguage
import com.example.data.model.ConsoleEntry
import com.example.data.model.ConsoleLevel
import com.example.data.model.EditorSettings
import com.example.editor.SyntaxHighlightTransformation
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.theme.toFontFamily
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private class JsLabBridge(private val onOutput: (ConsoleLevel, String) -> Unit) {
    @JavascriptInterface
    fun emit(level: String, text: String) {
        val lvl = when (level) {
            "WARN" -> ConsoleLevel.WARN
            "ERROR" -> ConsoleLevel.ERROR
            "INFO" -> ConsoleLevel.INFO
            "RESULT" -> ConsoleLevel.RESULT
            else -> ConsoleLevel.LOG
        }
        onOutput(lvl, text)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JsLabScreen(
    code: String,
    settings: EditorSettings,
    onCodeChange: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current
    val outputs = remember { mutableStateListOf<ConsoleEntry>() }
    var seq by remember { mutableStateOf(1L) }
    var runnerWebView by remember { mutableStateOf<WebView?>(null) }
    val codeFont = settings.fontChoice.toFontFamily()
    val transformation = remember(palette) {
        SyntaxHighlightTransformation(CodeLanguage.JAVASCRIPT, palette)
    }

    fun appendOut(level: ConsoleLevel, text: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        outputs.add(ConsoleEntry(seq++, level, text, ts))
    }

    fun executeScript() {
        val wv = runnerWebView ?: return
        outputs.clear()
        val quoted = JSONObject.quote(code)
        val harness = """
            (function() {
              const fmt = (args) => Array.from(args).map(a => {
                if (typeof a === 'object') { try { return JSON.stringify(a); } catch(e) { return String(a); } }
                return String(a);
              }).join(' ');
              const console = {
                log: (...a) => LabBridge.emit('LOG', fmt(a)),
                info: (...a) => LabBridge.emit('INFO', fmt(a)),
                warn: (...a) => LabBridge.emit('WARN', fmt(a)),
                error: (...a) => LabBridge.emit('ERROR', fmt(a))
              };
              try {
                const fn = new Function('console', $quoted);
                const ret = fn(console);
                if (ret !== undefined) LabBridge.emit('RESULT', '← ' + String(ret));
              } catch (err) {
                LabBridge.emit('ERROR', err.name + ': ' + err.message);
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(harness, null)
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
                    IconButton(onClick = onBack, modifier = Modifier.testTag("jslab_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = { Text("JavaScript Lab", style = MaterialTheme.typography.titleMedium) },
                actions = {
                    Button(
                        onClick = { executeScript() },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                        modifier = Modifier.padding(end = 8.dp).testTag("jslab_run_btn")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run JS")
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
            // Hidden JS execution engine WebView
            AndroidView(
                modifier = Modifier.size(0.dp),
                factory = { ctx ->
                    WebView(ctx).apply {
                        this.settings.javaScriptEnabled = true
                        addJavascriptInterface(
                            JsLabBridge { lvl, txt -> post { appendOut(lvl, txt) } },
                            "LabBridge"
                        )
                        loadDataWithBaseURL("https://lab.spck.local/", "<html><body></body></html>", "text/html", "UTF-8", null)
                        runnerWebView = this
                    }
                }
            )

            Box(
                modifier = Modifier
                    .weight(1.2f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                BasicTextField(
                    value = code,
                    onValueChange = onCodeChange,
                    textStyle = TextStyle(
                        fontFamily = codeFont,
                        fontSize = settings.fontSizeSp.sp,
                        lineHeight = (settings.fontSizeSp * 1.48f).sp,
                        color = palette.textPrimary
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    visualTransformation = transformation,
                    modifier = Modifier.fillMaxSize().testTag("jslab_editor_input")
                )
            }

            HorizontalDivider(color = palette.accent.copy(alpha = 0.5f), thickness = 1.5.dp)

            Column(
                modifier = Modifier
                    .weight(0.9f)
                    .fillMaxWidth()
                    .background(palette.surfaceChrome)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Output Console", style = MaterialTheme.typography.titleSmall, color = palette.textPrimary)
                    IconButton(onClick = { outputs.clear() }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear output", tint = palette.gutterText, modifier = Modifier.size(18.dp))
                    }
                }
                HorizontalDivider(color = palette.borderSubtle)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (outputs.isEmpty()) {
                        item {
                            Text(
                                text = "Tap 'Run JS' to execute code and inspect console output.",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.gutterText
                            )
                        }
                    } else {
                        items(outputs, key = { it.id }) { entry ->
                            ConsoleEntryRow(entry)
                        }
                    }
                }
            }
        }
    }
}
