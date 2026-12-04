package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Typeface
import android.util.Log
import android.util.TypedValue
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Input
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.CodeRunResult
import com.example.data.model.EditorFontChoice
import com.example.data.model.OpenTab
import com.example.data.terminal.MultiLanguageRunner
import com.example.data.terminal.RunnerRuntimeSpec
import com.example.data.terminal.TermuxSessionManager
import com.example.ui.theme.LocalSyntaxPalette
import com.termux.app.RonTermuxBridge
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient

/**
 * Thin Jetpack Compose wrapper hosting the unmodified upstream [com.termux.view.TerminalView]
 * connected to live [com.termux.terminal.TerminalSession] instances managed by [TermuxSessionManager].
 */
@Composable
fun TermuxTerminalViewHost(
    sessionManager: TermuxSessionManager,
    activeSessionId: String?,
    fontSizeSp: Int,
    fontChoice: EditorFontChoice,
    onBootstrapReady: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    val context = LocalContext.current

    val bgArgb = palette.editorBg.toArgb()
    val fgArgb = palette.textPrimary.toArgb()
    val cursorArgb = palette.accent.toArgb()

    val typeface = remember(fontChoice, context) {
        when (fontChoice) {
            EditorFontChoice.JETBRAINS_MONO ->
                runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull() ?: Typeface.MONOSPACE
            EditorFontChoice.ROBOTO_MONO ->
                runCatching { ResourcesCompat.getFont(context, R.font.roboto_mono) }.getOrNull() ?: Typeface.MONOSPACE
            EditorFontChoice.SYSTEM_MONO -> Typeface.MONOSPACE
        }
    }

    LaunchedEffect(Unit) {
        if (!RonTermuxBridge.isBootstrapReady()) {
            context.findHostActivity()?.let { activity ->
                RonTermuxBridge.setupBootstrapIfNeeded(activity) {
                    onBootstrapReady()
                }
            }
        }
    }

    LaunchedEffect(bgArgb, fgArgb, cursorArgb) {
        sessionManager.applyThemeColors(bgArgb, fgArgb, cursorArgb)
    }

    var viewHolder by remember { mutableStateOf<TerminalView?>(null) }
    var lastAppliedFontPx by remember { mutableStateOf(-1) }
    var lastAppliedTypeface by remember { mutableStateOf<Typeface?>(null) }
    var lastAppliedBgArgb by remember { mutableStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            viewHolder?.let { sessionManager.unbindTerminalView(it) }
            viewHolder = null
        }
    }

    AndroidView(
        modifier = modifier
            .background(palette.editorBg)
            .testTag("termux_terminal_view"),
        factory = { ctx ->
            val tv = TerminalView(ctx, null)
            tv.isFocusable = true
            tv.isFocusableInTouchMode = true
            tv.setBackgroundColor(bgArgb)
            lastAppliedBgArgb = bgArgb

            val client = object : TerminalViewClient {
                override fun onScale(scale: Float): Float {
                    if (scale < 0.9f) {
                        sessionManager.adjustFontSize(-1)
                        return 1.0f
                    }
                    if (scale > 1.1f) {
                        sessionManager.adjustFontSize(1)
                        return 1.0f
                    }
                    return scale
                }

                override fun onSingleTapUp(e: MotionEvent?) {
                    tv.requestFocus()
                    val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    imm?.showSoftInput(tv, InputMethodManager.SHOW_IMPLICIT)
                }

                override fun shouldBackButtonBeMappedToEscape(): Boolean = false

                override fun shouldEnforceCharBasedInput(): Boolean = true

                override fun shouldUseCtrlSpaceWorkaround(): Boolean = false

                override fun isTerminalViewSelected(): Boolean = true

                override fun copyModeChanged(copyMode: Boolean) = Unit

                override fun onKeyDown(keyCode: Int, e: KeyEvent?, session: TerminalSession?): Boolean = false

                override fun onKeyUp(keyCode: Int, e: KeyEvent?): Boolean = false

                override fun onLongPress(event: MotionEvent?): Boolean = false

                override fun readControlKey(): Boolean = sessionManager.consumeCtrlSticky()

                override fun readAltKey(): Boolean = sessionManager.consumeAltSticky()

                override fun readShiftKey(): Boolean = false

                override fun readFnKey(): Boolean = false

                override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession?): Boolean = false

                override fun onEmulatorSet() {
                    sessionManager.applyThemeColors(bgArgb, fgArgb, cursorArgb)
                    sessionManager.onSessionEmulatorReady(tv.mTermSession)
                    tv.onScreenUpdated()
                }

                override fun logError(tag: String?, message: String?) {
                    Log.e(tag ?: "TermuxView", message.orEmpty())
                }

                override fun logWarn(tag: String?, message: String?) {
                    Log.w(tag ?: "TermuxView", message.orEmpty())
                }

                override fun logInfo(tag: String?, message: String?) {
                    Log.i(tag ?: "TermuxView", message.orEmpty())
                }

                override fun logDebug(tag: String?, message: String?) {
                    Log.d(tag ?: "TermuxView", message.orEmpty())
                }

                override fun logVerbose(tag: String?, message: String?) {
                    Log.v(tag ?: "TermuxView", message.orEmpty())
                }

                override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) {
                    Log.e(tag ?: "TermuxView", message.orEmpty(), e)
                }

                override fun logStackTrace(tag: String?, e: Exception?) {
                    Log.e(tag ?: "TermuxView", "Exception", e)
                }
            }

            // CRITICAL: setTerminalViewClient FIRST, then setTextSize (creates mRenderer), THEN setTypeface!
            tv.setTerminalViewClient(client)
            val initialPx = spToPx(ctx, fontSizeSp)
            tv.setTextSize(initialPx)
            tv.setTypeface(typeface)
            lastAppliedFontPx = initialPx
            lastAppliedTypeface = typeface

            sessionManager.bindTerminalView(tv)
            sessionManager.getActiveSession()?.let { session ->
                tv.attachSession(session)
            }
            viewHolder = tv
            tv
        },
        update = { tv ->
            sessionManager.bindTerminalView(tv)
            if (lastAppliedBgArgb != bgArgb) {
                tv.setBackgroundColor(bgArgb)
                lastAppliedBgArgb = bgArgb
            }
            val targetPx = spToPx(tv.context, fontSizeSp)
            if (tv.mRenderer == null || lastAppliedFontPx != targetPx) {
                tv.setTextSize(targetPx)
                lastAppliedFontPx = targetPx
            }
            if (tv.mRenderer != null && lastAppliedTypeface != typeface) {
                tv.setTypeface(typeface)
                lastAppliedTypeface = typeface
            }
            val targetSession = (activeSessionId?.let { sessionManager.getSession(it) }
                ?: sessionManager.getActiveSession())
            if (targetSession != null && tv.mTermSession !== targetSession) {
                tv.attachSession(targetSession)
                tv.onScreenUpdated()
            }
        }
    )
}

private fun Context.findHostActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun spToPx(context: Context, sp: Int): Int {
    return TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP,
        sp.toFloat(),
        context.resources.displayMetrics
    ).toInt().coerceAtLeast(18)
}

/**
 * Authentic 2-row Termux Extra Keys bar wired straight into [TermuxSessionManager].
 */
@Composable
fun TermuxExtraKeysBar(
    ctrlActive: Boolean,
    altActive: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onSendSequence: (String) -> Unit,
    onSendCtrlC: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.surfaceChrome)
            .testTag("termux_extra_keys_bar")
    ) {
        HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            ExtraKeyButton("ESC", Modifier.weight(1f)) { onSendSequence("\u001B") }
            ExtraKeyButton("/", Modifier.weight(1f)) { onSendSequence("/") }
            ExtraKeyButton("-", Modifier.weight(1f)) { onSendSequence("-") }
            ExtraKeyButton("HOME", Modifier.weight(1f)) { onSendSequence("\u001B[H") }
            ExtraKeyButton("↑", Modifier.weight(1f)) { onSendSequence("\u001B[A") }
            ExtraKeyButton("END", Modifier.weight(1f)) { onSendSequence("\u001B[F") }
            ExtraKeyButton("PGUP", Modifier.weight(1f)) { onSendSequence("\u001B[5~") }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            ExtraKeyButton("TAB", Modifier.weight(1f)) { onSendSequence("\t") }
            ExtraKeyButton("CTRL", Modifier.weight(1f), active = ctrlActive, onClick = onToggleCtrl)
            ExtraKeyButton("ALT", Modifier.weight(1f), active = altActive, onClick = onToggleAlt)
            ExtraKeyButton("←", Modifier.weight(1f)) { onSendSequence("\u001B[D") }
            ExtraKeyButton("↓", Modifier.weight(1f)) { onSendSequence("\u001B[B") }
            ExtraKeyButton("→", Modifier.weight(1f)) { onSendSequence("\u001B[C") }
            ExtraKeyButton("^C", Modifier.weight(1f), accentDanger = true, onClick = onSendCtrlC)
        }
    }
}

@Composable
private fun ExtraKeyButton(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    accentDanger: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    val bg = when {
        active -> palette.accent.copy(alpha = 0.28f)
        accentDanger -> Color(0xFFEF4444).copy(alpha = 0.16f)
        else -> palette.surfaceElevated
    }
    val border = when {
        active -> palette.accent
        accentDanger -> Color(0xFFEF4444).copy(alpha = 0.45f)
        else -> palette.borderSubtle
    }
    val textColor = when {
        active -> palette.accent
        accentDanger -> Color(0xFFF87171)
        else -> palette.textPrimary
    }

    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .testTag("termux_key_${label.lowercase()}"),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1
        )
    }
}

/**
 * Integrated 20+ language compiler & runtime output pane shared between the bottom split panel
 * and the full-screen terminal view.
 */
@Composable
fun CodeRunnerPane(
    activeTab: OpenTab?,
    isRunning: Boolean,
    lastResult: CodeRunResult?,
    stdin: String,
    onStdinChange: (String) -> Unit,
    onRunActiveFile: () -> Unit,
    onCreateStarter: (RunnerRuntimeSpec) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    val clipboard = LocalClipboardManager.current
    var showStdinBox by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.editorBg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Active file run controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeTab?.name ?: "No active code file",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = activeTab?.language?.displayName ?: "Pick a starter language below",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.gutterText,
                    maxLines = 1
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (showStdinBox || stdin.isNotBlank()) palette.accent.copy(alpha = 0.2f) else palette.surfaceElevated,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showStdinBox = !showStdinBox }
                    .testTag("runner_toggle_stdin_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Input, contentDescription = "Standard Input", tint = palette.textPrimary, modifier = Modifier.size(15.dp))
                    Text("stdin", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.runGreen,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !isRunning && activeTab != null, onClick = onRunActiveFile)
                    .testTag("runner_execute_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Run Code", tint = Color(0xFF042F1E), modifier = Modifier.size(16.dp))
                    Text("Run", style = MaterialTheme.typography.labelMedium, color = Color(0xFF042F1E), fontWeight = FontWeight.Bold)
                }
            }
        }

        if (showStdinBox) {
            OutlinedTextField(
                value = stdin,
                onValueChange = onStdinChange,
                label = { Text("Standard Input (stdin)") },
                placeholder = { Text("Optional input lines passed to program...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("runner_stdin_input")
            )
        }

        // Quick Starter Chips for 20 Languages
        if (!compact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MultiLanguageRunner.supportedSpecs.forEach { spec ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surfaceElevated)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                            .clickable { onCreateStarter(spec) }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(13.dp))
                        Text(spec.label, style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                    }
                }
            }
        }

        if (isRunning) {
            FlatLoadingBar(color = palette.accent)
            Text(
                text = "Compiling & running in Linux sandbox...",
                style = MaterialTheme.typography.labelSmall,
                color = palette.accent
            )
        }

        // Output Box
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.gutterBg)
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                .padding(10.dp)
        ) {
            if (lastResult == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Multi-Language Linux Code Runner",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Tap Run to execute Python, C, C++, Java, Go, Rust, Node.js, TypeScript, PHP, Ruby, C#, Swift, Lua, SQL, or Shell.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.gutterText
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val ok = lastResult.exitCode == 0
                        Text(
                            text = "${lastResult.runtimeLabel} • exit ${lastResult.exitCode} • ${lastResult.durationMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (ok) palette.runGreen else Color(0xFFF87171),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = {
                                val combined = buildString {
                                    if (lastResult.stdout.isNotBlank()) appendLine(lastResult.stdout)
                                    if (lastResult.stderr.isNotBlank()) append(lastResult.stderr)
                                }.trim()
                                clipboard.setText(AnnotatedString(combined))
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Output", tint = palette.gutterText, modifier = Modifier.size(15.dp))
                        }
                    }
                    HorizontalDivider(color = palette.borderSubtle)
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (lastResult.stdout.isNotEmpty()) {
                                Text(
                                    text = lastResult.stdout,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = palette.textPrimary
                                )
                            }
                            if (lastResult.stderr.isNotEmpty()) {
                                Text(
                                    text = lastResult.stderr,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = Color(0xFFF87171)
                                )
                            }
                            if (lastResult.stdout.isEmpty() && lastResult.stderr.isEmpty()) {
                                Text(
                                    text = "(program exited with no output)",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    color = palette.gutterText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
