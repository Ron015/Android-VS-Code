package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardTab
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.ui.window.Dialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CodeLanguage
import com.example.data.model.CompletionItem
import com.example.data.model.DiagnosticIssue
import com.example.data.model.EditorSettings
import com.example.data.model.OpenTab
import com.example.data.model.OpenTabHeader
import com.example.editor.SyntaxHighlightTransformation
import com.example.ui.theme.IdeThemes
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.theme.toFontFamily
import com.example.util.DevicePerformanceProfile

@Composable
fun OpenTabsBar(
    tabs: List<OpenTabHeader>,
    activeTabPath: String?,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewFileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(palette.surfaceChrome),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(tabs, key = { it.relativePath }) { tab ->
                val isActive = tab.relativePath == activeTabPath
                val badgeColor = IdeThemes.languageBadgeColor(tab.language)
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .padding(horizontal = 2.dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                        .background(if (isActive) palette.editorBg else Color.Transparent)
                        .border(
                            width = if (isActive) 1.dp else 0.dp,
                            color = if (isActive) palette.borderSubtle else Color.Transparent,
                            shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                        )
                        .clickable { onSelectTab(tab.relativePath) }
                        .padding(start = 10.dp, end = 4.dp)
                        .testTag("tab_${tab.name}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Text(
                        text = tab.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isActive) palette.textPrimary else palette.gutterText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 136.dp)
                    )
                    if (tab.isDirty) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { onCloseTab(tab.relativePath) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close ${tab.name}",
                            tint = palette.gutterText,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        IconButton(
            onClick = onNewFileClick,
            modifier = Modifier
                .size(40.dp)
                .testTag("new_file_tab_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "New File",
                tint = palette.accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
    HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
}

@Composable
fun CodeEditorPane(
    activeTab: OpenTab?,
    settings: EditorSettings,
    completions: List<CompletionItem>,
    diagnostics: List<DiagnosticIssue>,
    showFindReplace: Boolean,
    findQuery: String,
    replaceQuery: String,
    findCaseSensitive: Boolean,
    onValueChange: (TextFieldValue) -> Unit,
    onApplyCompletion: (CompletionItem) -> Unit,
    onEmmetExpand: () -> Unit,
    onInsertSymbol: (String, Int) -> Unit,
    onMoveCursor: (Int) -> Unit,
    onToggleComment: () -> Unit,
    onDuplicateLine: () -> Unit,
    onFormatCode: () -> Unit,
    onSave: () -> Unit,
    onChangeLanguage: (CodeLanguage) -> Unit,
    onJumpToLine: (Int) -> Unit,
    onUpdateFindQuery: (String) -> Unit,
    onUpdateReplaceQuery: (String) -> Unit,
    onToggleFindCase: () -> Unit,
    onFindNext: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onCloseFindReplace: () -> Unit,
    onOpenDrawer: () -> Unit,
    onNewFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current

    if (activeTab == null) {
        EmptyWorkspaceHero(
            onOpenFiles = onOpenDrawer,
            onNewFile = onNewFile,
            modifier = modifier
        )
        return
    }

    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()
    val codeFontFamily = settings.fontChoice.toFontFamily()
    val fontSize = settings.fontSizeSp.sp
    val lineHeight = (settings.fontSizeSp * 1.48f).sp

    val text = activeTab.content.text
    val cursor = activeTab.content.selection.start.coerceIn(0, text.length)
    val lineCount = remember(text) {
        var count = 1
        for (i in 0 until text.length) {
            if (text[i] == '\n') count++
        }
        count
    }
    val currentLine = remember(text, cursor) {
        var count = 1
        for (i in 0 until cursor) {
            if (text[i] == '\n') count++
        }
        count
    }
    val currentCol = remember(text, cursor) {
        val lastNl = text.lastIndexOf('\n', (cursor - 1).coerceAtLeast(0))
        cursor - lastNl
    }

    val lineNumbersBaseText = remember(lineCount) {
        val sb = StringBuilder(lineCount * 5)
        for (i in 1..lineCount) {
            if (i > 1) sb.append('\n')
            sb.append(i)
        }
        sb.toString()
    }
    val maxHighlightedGutterLines = if (DevicePerformanceProfile.isLowEndDevice) 400 else 1200
    val highlightLineKey = if (settings.highlightActiveLine && lineCount <= maxHighlightedGutterLines) currentLine else -1
    val lineNumbersAnnotated = remember(lineNumbersBaseText, highlightLineKey, palette.accent) {
        if (highlightLineKey !in 1..lineCount) {
            androidx.compose.ui.text.AnnotatedString(lineNumbersBaseText)
        } else {
            val builder = androidx.compose.ui.text.AnnotatedString.Builder(lineNumbersBaseText)
            var lineIdx = 1
            var start = 0
            val len = lineNumbersBaseText.length
            while (lineIdx < highlightLineKey && start < len) {
                val nl = lineNumbersBaseText.indexOf('\n', start)
                if (nl < 0) break
                start = nl + 1
                lineIdx++
            }
            if (lineIdx == highlightLineKey && start < len) {
                val end = lineNumbersBaseText.indexOf('\n', start).let { if (it < 0) len else it }
                builder.addStyle(
                    androidx.compose.ui.text.SpanStyle(
                        color = palette.accent,
                        fontWeight = FontWeight.Bold
                    ),
                    start,
                    end
                )
            }
            builder.toAnnotatedString()
        }
    }

    val transformation = remember(activeTab.language, palette, findQuery, findCaseSensitive, showFindReplace) {
        SyntaxHighlightTransformation(
            language = activeTab.language,
            palette = palette,
            searchHighlightQuery = if (showFindReplace) findQuery else "",
            searchCaseSensitive = findCaseSensitive
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.editorBg)
            .imePadding()
            .navigationBarsPadding()
    ) {
        // In-File Find & Replace Overlay Bar (instant toggle without animation jank on low-end devices)
        if (showFindReplace) {
            FindReplaceBar(
                findQuery = findQuery,
                replaceQuery = replaceQuery,
                caseSensitive = findCaseSensitive,
                onFindChange = onUpdateFindQuery,
                onReplaceChange = onUpdateReplaceQuery,
                onToggleCase = onToggleFindCase,
                onFindNext = onFindNext,
                onReplaceOne = onReplaceOne,
                onReplaceAll = onReplaceAll,
                onClose = onCloseFindReplace
            )
        }

        // Real-time Diagnostics Strip
        val firstIssue = diagnostics.firstOrNull()
        if (firstIssue != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.diffRemoveBg)
                    .clickable { onJumpToLine(firstIssue.line) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "Syntax issue",
                    tint = palette.diffRemoveText,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Ln ${firstIssue.line}: ${firstIssue.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.diffRemoveText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (diagnostics.size > 1) {
                    Text(
                        text = "+${diagnostics.size - 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.diffRemoveText
                    )
                }
            }
        }

        // Scrollable Line Gutter + Syntax-Highlighted Code Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll)
            ) {
                if (settings.showLineNumbers) {
                    Box(
                        modifier = Modifier
                            .background(palette.gutterBg)
                            .padding(horizontal = 8.dp, vertical = 10.dp)
                            .widthIn(min = 34.dp),
                        contentAlignment = Alignment.TopEnd
                    ) {
                        Text(
                            text = lineNumbersAnnotated,
                            style = TextStyle(
                                fontFamily = codeFontFamily,
                                fontSize = fontSize,
                                lineHeight = lineHeight,
                                color = palette.gutterText,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End
                            )
                        )
                    }
                    VerticalDivider(color = palette.borderSubtle, thickness = 1.dp)
                }

                val fieldModifier = if (settings.wordWrap) {
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                } else {
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .horizontalScroll(horizontalScroll)
                        .widthIn(min = 900.dp)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                }

                BasicTextField(
                    value = activeTab.content,
                    onValueChange = onValueChange,
                    modifier = fieldModifier.testTag("code_editor_input"),
                    textStyle = TextStyle(
                        fontFamily = codeFontFamily,
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = palette.textPrimary
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    visualTransformation = transformation
                )
            }
        }

        // Autocomplete, Block & Emmet Suggestion Strip
        if (settings.showAutocomplete && completions.isNotEmpty()) {
            HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surfaceElevated)
                    .padding(vertical = 6.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(completions, key = { "${it.kind}_${it.label}_${it.detail}" }) { item ->
                    val kindColor = when (item.kind) {
                        "EMMET", "BLK" -> palette.runGreen
                        "SYM" -> palette.type
                        "SNIP", "TAG" -> palette.keyword
                        else -> palette.accent
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surfaceChrome)
                            .border(1.dp, kindColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .clickable { onApplyCompletion(item) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("completion_${item.label}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(color = kindColor.copy(alpha = 0.16f), shape = RoundedCornerShape(4.dp)) {
                            Text(
                                text = item.kind,
                                style = MaterialTheme.typography.labelSmall,
                                color = kindColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                        Column {
                            Text(
                                text = item.label,
                                style = TextStyle(
                                    fontFamily = codeFontFamily,
                                    fontSize = 12.sp,
                                    color = palette.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = item.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.gutterText,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Spck Signature Touch Extra Keyboard Row
        if (settings.showExtraKeyboard) {
            TouchExtraKeyboardRow(
                tabSize = settings.tabSize,
                onEmmetExpand = onEmmetExpand,
                onInsertSymbol = onInsertSymbol,
                onMoveCursor = onMoveCursor,
                onToggleComment = onToggleComment,
                onDuplicateLine = onDuplicateLine,
                onFormatCode = onFormatCode,
                onSave = onSave
            )
        }

        // Bottom IDE Status Bar
        EditorStatusFooter(
            line = currentLine,
            col = currentCol,
            language = activeTab.language,
            tabSize = settings.tabSize,
            isDirty = activeTab.isDirty,
            issuesCount = diagnostics.size,
            onChangeLanguage = onChangeLanguage
        )
    }
}

@Composable
private fun TouchExtraKeyboardRow(
    tabSize: Int,
    onEmmetExpand: () -> Unit,
    onInsertSymbol: (String, Int) -> Unit,
    onMoveCursor: (Int) -> Unit,
    onToggleComment: () -> Unit,
    onDuplicateLine: () -> Unit,
    onFormatCode: () -> Unit,
    onSave: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    val symbols = remember(tabSize) {
        listOf(
            "<" to 0,
            ">" to 0,
            "/" to 0,
            "=" to 0,
            "\"\"" to 1,
            "''" to 1,
            "{}" to 1,
            "()" to 1,
            "[]" to 1,
            ";" to 0,
            ":" to 0,
            "." to 0,
            "$" to 0,
            "=>" to 0,
            "&&" to 0,
            "||" to 0,
            "!" to 0,
            "`" to 0
        )
    }

    HorizontalDivider(color = palette.borderSubtle, thickness = 1.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(palette.surfaceChrome)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AccessoryIconKey(
            icon = Icons.Rounded.KeyboardTab,
            description = "Tab indent",
            tint = palette.accent,
            onClick = { onInsertSymbol(" ".repeat(tabSize), 0) }
        )
        AccessoryTextKey(
            label = "⚡",
            tint = palette.runGreen,
            tag = "key_emmet",
            onClick = onEmmetExpand
        )
        AccessoryIconKey(
            icon = Icons.Rounded.KeyboardArrowLeft,
            description = "Cursor left",
            onClick = { onMoveCursor(-1) }
        )
        AccessoryIconKey(
            icon = Icons.Rounded.KeyboardArrowRight,
            description = "Cursor right",
            onClick = { onMoveCursor(1) }
        )
        symbols.forEach { (sym, backOffset) ->
            AccessoryTextKey(
                label = sym,
                onClick = { onInsertSymbol(sym, backOffset) }
            )
        }
        AccessoryTextKey(label = "//", tint = palette.accent, onClick = onToggleComment)
        AccessoryIconKey(
            icon = Icons.Rounded.ContentCopy,
            description = "Duplicate line",
            onClick = onDuplicateLine
        )
        AccessoryIconKey(
            icon = Icons.Rounded.AutoFixHigh,
            description = "Format code",
            tint = palette.accent,
            onClick = onFormatCode
        )
        AccessoryIconKey(
            icon = Icons.Rounded.Save,
            description = "Save file",
            tint = palette.runGreen,
            onClick = onSave
        )
    }
}

@Composable
private fun AccessoryTextKey(
    label: String,
    tint: Color? = null,
    tag: String? = null,
    onClick: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 36.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surfaceElevated)
            .clickable(onClick = onClick)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = tint ?: palette.textPrimary,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun AccessoryIconKey(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = Modifier
            .size(36.dp, 34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.surfaceElevated)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint ?: palette.textPrimary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun EditorStatusFooter(
    line: Int,
    col: Int,
    language: CodeLanguage,
    tabSize: Int,
    isDirty: Boolean,
    issuesCount: Int,
    onChangeLanguage: (CodeLanguage) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    var showLangMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .background(palette.gutterBg)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Ln $line, Col $col",
                style = MaterialTheme.typography.labelSmall,
                color = palette.gutterText
            )
            Text(
                text = if (isDirty) "Modified" else "Saved",
                style = MaterialTheme.typography.labelSmall,
                color = if (isDirty) palette.accent else palette.runGreen
            )
            if (issuesCount > 0) {
                Text(
                    text = "$issuesCount issue${if (issuesCount > 1) "s" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.diffRemoveText
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Spaces: $tabSize",
                style = MaterialTheme.typography.labelSmall,
                color = palette.gutterText
            )
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { showLangMenu = true }
                        .padding(horizontal = 4.dp)
                        .testTag("status_language_picker_btn"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = language.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = IdeThemes.languageBadgeColor(language),
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Change syntax language",
                        tint = palette.gutterText,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }

    if (showLangMenu) {
        LanguagePickerDialog(
            currentLanguage = language,
            onSelect = { chosen ->
                showLangMenu = false
                onChangeLanguage(chosen)
            },
            onDismiss = { showLangMenu = false }
        )
    }
}

@Composable
private fun LanguagePickerDialog(
    currentLanguage: CodeLanguage,
    onSelect: (CodeLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) CodeLanguage.entries
        else CodeLanguage.entries.filter { lang ->
            lang.displayName.contains(query, ignoreCase = true) ||
                lang.shortBadge.contains(query, ignoreCase = true) ||
                lang.extensions.any { it.contains(query.trimStart('.'), ignoreCase = true) }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.surfaceChrome,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
                .testTag("language_picker_dialog")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Syntax Language (${CodeLanguage.entries.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    CompactIdeInput(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "Search language or extension (e.g. py, rs, sql)...",
                        modifier = Modifier.weight(1f).testTag("language_search_input")
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = palette.borderSubtle)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    items(filtered, key = { it.name }) { lang ->
                        val selected = lang == currentLanguage
                        val badgeColor = IdeThemes.languageBadgeColor(lang)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable { onSelect(lang) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = badgeColor.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = lang.shortBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lang.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                                Text(
                                    text = lang.extensions.take(4).joinToString("  ") { ".$it" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.gutterText
                                )
                            }
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = palette.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FindReplaceBar(
    findQuery: String,
    replaceQuery: String,
    caseSensitive: Boolean,
    onFindChange: (String) -> Unit,
    onReplaceChange: (String) -> Unit,
    onToggleCase: () -> Unit,
    onFindNext: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceElevated)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FindReplace,
                contentDescription = "Find",
                tint = palette.accent,
                modifier = Modifier.size(18.dp)
            )
            CompactIdeInput(
                value = findQuery,
                onValueChange = onFindChange,
                placeholder = "Find in file...",
                modifier = Modifier
                    .weight(1f)
                    .testTag("find_input")
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (caseSensitive) palette.accent else palette.surfaceChrome,
                modifier = Modifier.clickable(onClick = onToggleCase)
            ) {
                Text(
                    text = "Aa",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (caseSensitive) Color.Black else palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.surfaceChrome,
                modifier = Modifier.clickable(onClick = onFindNext)
            ) {
                Text(
                    text = "Next",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textPrimary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close find bar", tint = palette.gutterText)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Spacer(modifier = Modifier.width(24.dp))
            CompactIdeInput(
                value = replaceQuery,
                onValueChange = onReplaceChange,
                placeholder = "Replace with...",
                modifier = Modifier
                    .weight(1f)
                    .testTag("replace_input")
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.surfaceChrome,
                modifier = Modifier.clickable(onClick = onReplaceOne)
            ) {
                Text(
                    text = "Replace",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = palette.surfaceChrome,
                modifier = Modifier.clickable(onClick = onReplaceAll)
            ) {
                Text(
                    text = "All",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.runGreen,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
    HorizontalDivider(color = palette.borderSubtle)
}

@Composable
fun CompactIdeInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    Box(
        modifier = modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.surfaceChrome)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodySmall,
                color = palette.gutterText
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                color = palette.textPrimary,
                fontSize = 13.sp
            ),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun EmptyWorkspaceHero(
    onOpenFiles: () -> Unit,
    onNewFile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.editorBg)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .height(180.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, palette.borderSubtle, RoundedCornerShape(20.dp))
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_workspace_hero_1796222328192),
                contentDescription = "RonIDE workspace artwork",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, palette.editorBg.copy(alpha = 0.85f))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, tint = palette.accent)
                Text(
                    text = "RonIDE",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "No file currently open",
            style = MaterialTheme.typography.titleMedium,
            color = palette.textPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Open a file from the workspace sidebar or create a new source file to start coding.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.gutterText
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onOpenFiles,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF062033)),
                modifier = Modifier.testTag("empty_open_files_btn")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Browse Files")
            }
            OutlinedButton(
                onClick = onNewFile,
                modifier = Modifier.testTag("empty_new_file_btn")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("New File")
            }
        }
    }
}
