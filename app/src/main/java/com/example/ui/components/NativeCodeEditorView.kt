package com.example.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.Spannable
import android.text.TextWatcher
import android.text.method.ArrowKeyMovementMethod
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.CodeLanguage
import com.example.data.model.EditorFontChoice
import com.example.data.model.EditorSettings
import com.example.editor.SyntaxHighlighter
import com.example.ui.theme.SyntaxPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private class SyntaxFgSpan(color: Int) : ForegroundColorSpan(color)
private class SyntaxBgSpan(color: Int) : BackgroundColorSpan(color)

internal data class NativeHighlightSpan(
    val start: Int,
    val end: Int,
    val fgArgb: Int,
    val bgArgb: Int
)

/**
 * Hardware-accelerated native Android [EditText] code editor with a built-in sticky line-number
 * gutter and active-line highlight drawn directly on [Canvas] for visible lines only.
 *
 * Runs entirely in AOT-compiled Android framework code (`framework.jar` / `libhwui`) so scrolling,
 * flinging, cursor movement, and typing stay 60-120 FPS with zero Compose pointer/layout overhead
 * even on debug APKs and low-end devices.
 */
class NativeCodeEditText(context: Context) : EditText(context) {

    private val gutterBgPaint = Paint()
    private val gutterDividerPaint = Paint()
    private val gutterTextPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gutterActiveTextPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val activeLinePaint = Paint()

    var showLineNumbers: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                updateEditorPadding()
                invalidate()
            }
        }

    var highlightActiveLine: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var onUserTextOrSelectionChanged: ((TextFieldValue) -> Unit)? = null

    private var suppressCallbacks = false
    private var gutterWidthPx = 0
    private val density = resources.displayMetrics.density
    private val topBottomPadPx = (10f * density).toInt()
    private val codeLeftPadPx = (10f * density).toInt()
    private val codeRightPadPx = (14f * density).toInt()
    private val gutterRightPadPx = (8f * density)

    // Debounced selection-only sync so tapping/scrolling never stalls Compose state
    private val selectionSyncRunnable = Runnable {
        if (!suppressCallbacks) {
            emitCurrentValue()
        }
    }

    private var cachedLineCount = 1
    private var appliedPalette: SyntaxPalette? = null
    private var appliedFontSizeSp: Int = -1
    private var appliedFontChoice: EditorFontChoice? = null
    private var appliedWordWrap: Boolean? = null
    private val fontCache = HashMap<EditorFontChoice, Typeface>(3)

    init {
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        background = null
        gravity = Gravity.TOP or Gravity.START
        includeFontPadding = false
        isVerticalScrollBarEnabled = true
        isHorizontalScrollBarEnabled = true
        scrollBarStyle = SCROLLBARS_INSIDE_OVERLAY
        movementMethod = ArrowKeyMovementMethod.getInstance()
        inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
        }
        setLineSpacing(0f, 1.48f)

        gutterTextPaint.textAlign = Paint.Align.RIGHT
        gutterActiveTextPaint.textAlign = Paint.Align.RIGHT
        gutterActiveTextPaint.isFakeBoldText = true

        updateGutterWidthForLines(1)

        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                if (suppressCallbacks) return
                val textStr = s?.toString().orEmpty()
                val newLines = countNewlines(textStr) + 1
                if (newLines != cachedLineCount) {
                    cachedLineCount = newLines
                    updateGutterWidthForLines(newLines)
                }
                removeCallbacks(selectionSyncRunnable)
                emitCurrentValue()
            }
        })
    }

    private fun resolveTypeface(choice: EditorFontChoice): Typeface {
        fontCache[choice]?.let { return it }
        val loaded = when (choice) {
            EditorFontChoice.JETBRAINS_MONO ->
                runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
                    ?: Typeface.MONOSPACE
            EditorFontChoice.ROBOTO_MONO ->
                runCatching { ResourcesCompat.getFont(context, R.font.roboto_mono) }.getOrNull()
                    ?: Typeface.MONOSPACE
            EditorFontChoice.SYSTEM_MONO -> Typeface.MONOSPACE
        }
        fontCache[choice] = loaded
        return loaded
    }

    fun applyThemeAndTypography(palette: SyntaxPalette, fontSizeSp: Int, fontChoice: EditorFontChoice, wordWrap: Boolean) {
        if (appliedPalette == palette &&
            appliedFontSizeSp == fontSizeSp &&
            appliedFontChoice == fontChoice &&
            appliedWordWrap == wordWrap
        ) {
            return
        }
        appliedPalette = palette
        appliedFontSizeSp = fontSizeSp
        appliedFontChoice = fontChoice
        appliedWordWrap = wordWrap

        val tf = resolveTypeface(fontChoice)
        if (typeface != tf) {
            typeface = tf
        }
        val targetTextPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            fontSizeSp.toFloat(),
            resources.displayMetrics
        )
        if (kotlin.math.abs(textSize - targetTextPx) > 0.5f) {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp.toFloat())
        }

        setBackgroundColor(palette.editorBg.toArgb())
        setTextColor(palette.textPrimary.toArgb())
        highlightColor = palette.accent.copy(alpha = 0.28f).toArgb()

        gutterBgPaint.color = palette.gutterBg.toArgb()
        gutterDividerPaint.color = palette.borderSubtle.toArgb()
        gutterTextPaint.color = palette.gutterText.toArgb()
        gutterTextPaint.typeface = tf
        gutterTextPaint.textSize = targetTextPx * 0.92f
        gutterActiveTextPaint.color = palette.accent.toArgb()
        gutterActiveTextPaint.typeface = tf
        gutterActiveTextPaint.textSize = targetTextPx * 0.92f
        activeLinePaint.color = palette.activeLineBg.toArgb()

        setHorizontallyScrolling(!wordWrap)
        updateGutterWidthForLines(cachedLineCount)
        invalidate()
    }

    fun syncExternalValue(external: TextFieldValue, filePathChanged: Boolean) {
        val currentEditable = text
        val currentText = currentEditable?.toString().orEmpty()
        val extText = external.text
        val targetStart = external.selection.start.coerceIn(0, extText.length)
        val targetEnd = external.selection.end.coerceIn(0, extText.length)

        val textDiffers = currentText != extText
        val selDiffers = selectionStart != targetStart || selectionEnd != targetEnd

        if (!textDiffers && !selDiffers && !filePathChanged) return

        suppressCallbacks = true
        try {
            if (textDiffers || filePathChanged) {
                setText(extText)
                cachedLineCount = countNewlines(extText) + 1
                updateGutterWidthForLines(cachedLineCount)
                if (filePathChanged) {
                    scrollTo(0, 0)
                }
            }
            val safeLen = text?.length ?: 0
            setSelection(
                targetStart.coerceIn(0, safeLen),
                targetEnd.coerceIn(0, safeLen)
            )
            if (filePathChanged || selDiffers) {
                bringPointIntoView(targetStart.coerceIn(0, safeLen))
            }
        } finally {
            suppressCallbacks = false
        }
    }

    internal fun applyHighlightSpans(expectedText: String, spans: List<NativeHighlightSpan>) {
        val editable = text ?: return
        if (editable.length != expectedText.length || editable.toString() != expectedText) {
            return
        }
        val oldFg = editable.getSpans(0, editable.length, SyntaxFgSpan::class.java)
        for (span in oldFg) editable.removeSpan(span)
        val oldBg = editable.getSpans(0, editable.length, SyntaxBgSpan::class.java)
        for (span in oldBg) editable.removeSpan(span)

        val len = editable.length
        for (item in spans) {
            val s = item.start.coerceIn(0, len)
            val e = item.end.coerceIn(s, len)
            if (e <= s) continue
            if (item.fgArgb != 0) {
                editable.setSpan(SyntaxFgSpan(item.fgArgb), s, e, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (item.bgArgb != 0) {
                editable.setSpan(SyntaxBgSpan(item.bgArgb), s, e, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
    }

    override fun onSelectionChanged(selStart: Int, selEnd: Int) {
        super.onSelectionChanged(selStart, selEnd)
        if (suppressCallbacks) return
        if (highlightActiveLine || showLineNumbers) {
            invalidate()
        }
        removeCallbacks(selectionSyncRunnable)
        postDelayed(selectionSyncRunnable, 90L)
    }

    override fun onDraw(canvas: Canvas) {
        val textLayout = layout

        // 1. Active line background highlight (1 single rect, <0.05ms)
        if (highlightActiveLine && textLayout != null && selectionStart >= 0) {
            val safeSel = selectionStart.coerceIn(0, text?.length ?: 0)
            val activeLine = textLayout.getLineForOffset(safeSel)
            val top = (textLayout.getLineTop(activeLine) + totalPaddingTop).toFloat()
            val bottom = (textLayout.getLineBottom(activeLine) + totalPaddingTop).toFloat()
            val left = (scrollX + if (showLineNumbers) gutterWidthPx else 0).toFloat()
            val right = (scrollX + width).toFloat()
            canvas.drawRect(left, top, right, bottom, activeLinePaint)
        }

        // 2. Native AOT text rendering
        super.onDraw(canvas)

        // 3. Sticky line-number gutter drawn ONLY for visible viewport lines
        if (showLineNumbers && textLayout != null && gutterWidthPx > 0) {
            val sx = scrollX.toFloat()
            val sy = scrollY
            val gutterRight = sx + gutterWidthPx

            canvas.drawRect(sx, sy.toFloat(), gutterRight, (sy + height).toFloat(), gutterBgPaint)
            canvas.drawLine(
                gutterRight - density,
                sy.toFloat(),
                gutterRight - density,
                (sy + height).toFloat(),
                gutterDividerPaint
            )

            val padTop = totalPaddingTop
            val firstVis = textLayout.getLineForVertical(max(0, sy - padTop))
            val lastVis = min(
                textLayout.lineCount - 1,
                textLayout.getLineForVertical(max(0, sy + height - padTop))
            )

            val seq = text ?: ""
            val safeSel = selectionStart.coerceIn(0, seq.length)
            val cursorVisualLine = if (safeSel >= 0) textLayout.getLineForOffset(safeSel) else -1

            // Compute logical line number of firstVis once
            val firstOffset = textLayout.getLineStart(firstVis)
            var logicalLine = 1
            for (i in 0 until min(firstOffset, seq.length)) {
                if (seq[i] == '\n') logicalLine++
            }

            val textX = gutterRight - gutterRightPadPx
            for (vLine in firstVis..lastVis) {
                val lineStart = textLayout.getLineStart(vLine)
                val isLogicalStart = (vLine == 0) || (lineStart > 0 && lineStart <= seq.length && seq[lineStart - 1] == '\n')
                if (isLogicalStart) {
                    if (vLine > firstVis) logicalLine++
                    val baseline = (textLayout.getLineBaseline(vLine) + padTop).toFloat()
                    val paint = if (highlightActiveLine && vLine == cursorVisualLine) {
                        gutterActiveTextPaint
                    } else {
                        gutterTextPaint
                    }
                    canvas.drawText(logicalLine.toString(), textX, baseline, paint)
                }
            }
        }
    }

    private fun updateGutterWidthForLines(lines: Int) {
        val digits = when {
            lines >= 10_000 -> 5
            lines >= 1_000 -> 4
            lines >= 100 -> 3
            else -> 2
        }
        val measured = gutterTextPaint.measureText("9".repeat(digits))
        val target = if (showLineNumbers) {
            max((38f * density).toInt(), (measured + 18f * density).toInt())
        } else 0
        if (target != gutterWidthPx) {
            gutterWidthPx = target
            updateEditorPadding()
        }
    }

    private fun updateEditorPadding() {
        val left = if (showLineNumbers) gutterWidthPx + codeLeftPadPx else codeLeftPadPx
        setPadding(left, topBottomPadPx, codeRightPadPx, topBottomPadPx * 2)
    }

    private fun emitCurrentValue() {
        val str = text?.toString().orEmpty()
        val start = selectionStart.coerceIn(0, str.length)
        val end = selectionEnd.coerceIn(0, str.length)
        onUserTextOrSelectionChanged?.invoke(
            TextFieldValue(
                text = str,
                selection = TextRange(start, end)
            )
        )
    }

    private fun countNewlines(s: String): Int {
        var count = 0
        for (i in 0 until s.length) {
            if (s[i] == '\n') count++
        }
        return count
    }

    fun cleanup() {
        removeCallbacks(selectionSyncRunnable)
        onUserTextOrSelectionChanged = null
    }
}

@Composable
fun NativeCodeEditorSurface(
    fileKey: String,
    value: TextFieldValue,
    language: CodeLanguage,
    settings: EditorSettings,
    palette: SyntaxPalette,
    searchHighlightQuery: String,
    searchCaseSensitive: Boolean,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier
) {
    val editorHolder = remember { arrayOfNulls<NativeCodeEditText>(1) }
    val lastFileKey = remember { arrayOfNulls<String>(1) }
    val latestOnValueChange = remember { arrayOf(onValueChange) }
    latestOnValueChange[0] = onValueChange

    // Run syntax highlighting off the UI thread so typing & scrolling never stall
    LaunchedEffect(
        fileKey,
        value.text,
        language,
        palette,
        searchHighlightQuery,
        searchCaseSensitive
    ) {
        val code = value.text
        if (code.length > 4_000) {
            delay(45L)
        }
        val computedSpans = withContext(Dispatchers.Default) {
            val annotated = SyntaxHighlighter.highlight(
                code = code,
                language = language,
                palette = palette,
                searchQuery = searchHighlightQuery,
                caseSensitive = searchCaseSensitive
            )
            annotated.spanStyles.map { range ->
                val fg = if (range.item.color != Color.Unspecified) range.item.color.toArgb() else 0
                val bg = if (range.item.background != Color.Unspecified) range.item.background.toArgb() else 0
                NativeHighlightSpan(range.start, range.end, fg, bg)
            }
        }
        editorHolder[0]?.applyHighlightSpans(code, computedSpans)
    }

    DisposableEffect(Unit) {
        onDispose {
            editorHolder[0]?.cleanup()
            editorHolder[0] = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            NativeCodeEditText(ctx).apply {
                editorHolder[0] = this
                showLineNumbers = settings.showLineNumbers
                highlightActiveLine = settings.highlightActiveLine
                applyThemeAndTypography(
                    palette = palette,
                    fontSizeSp = settings.fontSizeSp,
                    fontChoice = settings.fontChoice,
                    wordWrap = settings.wordWrap
                )
                onUserTextOrSelectionChanged = { latestOnValueChange[0](it) }
                syncExternalValue(value, filePathChanged = true)
                lastFileKey[0] = fileKey
            }
        },
        update = { view ->
            editorHolder[0] = view
            view.onUserTextOrSelectionChanged = { latestOnValueChange[0](it) }
            view.showLineNumbers = settings.showLineNumbers
            view.highlightActiveLine = settings.highlightActiveLine
            view.applyThemeAndTypography(
                palette = palette,
                fontSizeSp = settings.fontSizeSp,
                fontChoice = settings.fontChoice,
                wordWrap = settings.wordWrap
            )
            val fileChanged = lastFileKey[0] != fileKey
            if (fileChanged) {
                lastFileKey[0] = fileKey
            }
            view.syncExternalValue(value, filePathChanged = fileChanged)
        }
    )
}
