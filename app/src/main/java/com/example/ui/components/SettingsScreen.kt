package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.EditorFontChoice
import com.example.data.model.EditorSettings
import com.example.data.model.EditorThemeId
import com.example.ui.theme.IdeThemes
import com.example.ui.theme.LocalSyntaxPalette
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: EditorSettings,
    gitHubAccountCount: Int,
    activeGitHubUsername: String?,
    onOpenGitHubHub: () -> Unit,
    onUpdateSettings: ((EditorSettings) -> EditorSettings) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val palette = LocalSyntaxPalette.current

    Scaffold(
        containerColor = palette.editorBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = palette.surfaceChrome,
                    titleContentColor = palette.textPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                title = { Text("Editor Settings", style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .widthIn(max = 680.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            // Theme Picker Section
            item {
                SectionHeader("Appearance & Color Themes")
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(EditorThemeId.entries) { themeId ->
                        val bundle = IdeThemes.get(themeId)
                        val selected = settings.theme == themeId
                        Column(
                            modifier = Modifier
                                .width(126.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(bundle.syntax.editorBg)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) bundle.syntax.accent else bundle.syntax.borderSubtle,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onUpdateSettings { it.copy(theme = themeId) } }
                                .padding(10.dp)
                                .testTag("theme_card_${themeId.name}"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(bundle.syntax.keyword))
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(bundle.syntax.string))
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(bundle.syntax.accent))
                                }
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = bundle.syntax.accent, modifier = Modifier.size(16.dp))
                                }
                            }
                            Text(
                                text = themeId.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = bundle.syntax.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Font Family & Size
            item {
                SectionHeader("Typography")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorFontChoice.entries.forEach { font ->
                        val chosen = settings.fontChoice == font
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (chosen) palette.accent.copy(alpha = 0.18f) else palette.surfaceElevated)
                                .border(1.dp, if (chosen) palette.accent else palette.borderSubtle, RoundedCornerShape(10.dp))
                                .clickable { onUpdateSettings { it.copy(fontChoice = font) } }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = font.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (chosen) palette.accent else palette.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Font Size", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Text("${settings.fontSizeSp} sp", style = MaterialTheme.typography.labelLarge, color = palette.accent)
                }
                Slider(
                    value = settings.fontSizeSp.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(fontSizeSp = v.roundToInt()) } },
                    valueRange = 10f..24f,
                    steps = 13
                )
            }

            // Editor Toggles
            item {
                SectionHeader("Editor & Touch Workspace")
                Spacer(Modifier.height(6.dp))
                SettingToggleRow("Show Line Numbers", "Display line gutter beside code", settings.showLineNumbers) { v ->
                    onUpdateSettings { it.copy(showLineNumbers = v) }
                }
                SettingToggleRow("Word Wrap", "Wrap long code lines to fit viewport", settings.wordWrap) { v ->
                    onUpdateSettings { it.copy(wordWrap = v) }
                }
                SettingToggleRow("Auto-Indent", "Preserve indentation & expand after braces", settings.autoIndent) { v ->
                    onUpdateSettings { it.copy(autoIndent = v) }
                }
                SettingToggleRow("Auto-Close Brackets & Quotes", "Automatically insert matching pairs", settings.autoCloseBrackets) { v ->
                    onUpdateSettings { it.copy(autoCloseBrackets = v) }
                }
                SettingToggleRow("Touch Extra Keyboard Row", "Coding symbols bar above soft keyboard", settings.showExtraKeyboard) { v ->
                    onUpdateSettings { it.copy(showExtraKeyboard = v) }
                }
                SettingToggleRow("Smart Autocomplete & Emmet", "Show live tag, API, and Emmet chips", settings.showAutocomplete) { v ->
                    onUpdateSettings { it.copy(showAutocomplete = v) }
                }
                SettingToggleRow("Auto-Save Before Preview", "Save dirty tabs when tapping Play", settings.autoSaveOnPreview) { v ->
                    onUpdateSettings { it.copy(autoSaveOnPreview = v) }
                }
                SettingToggleRow("Tablet / Multi-Pane Split Mode", "Keep sidebar pinned on wide screens", settings.tabletSplitMode) { v ->
                    onUpdateSettings { it.copy(tabletSplitMode = v) }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tab Indentation Size", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 4).forEach { size ->
                            val active = settings.tabSize == size
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) palette.accent else palette.surfaceElevated)
                                    .clickable { onUpdateSettings { it.copy(tabSize = size) } }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "$size spaces",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) palette.surfaceChrome else palette.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Git Identity & GitHub Token
            item {
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(Modifier.height(12.dp))
                SectionHeader("Git Identity & Multiple GitHub Accounts")
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onOpenGitHubHub,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = androidx.compose.ui.graphics.Color(0xFF062033)),
                    modifier = Modifier.fillMaxWidth().testTag("settings_manage_github_accounts_btn")
                ) {
                    Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (activeGitHubUsername != null) "Manage GitHub Accounts (@$activeGitHubUsername • $gitHubAccountCount saved)"
                        else "Add / Switch GitHub Accounts ($gitHubAccountCount saved)"
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = settings.gitAuthorName,
                    onValueChange = { v -> onUpdateSettings { it.copy(gitAuthorName = v) } },
                    label = { Text("Git Author Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = settings.gitAuthorEmail,
                    onValueChange = { v -> onUpdateSettings { it.copy(gitAuthorEmail = v) } },
                    label = { Text("Git Author Email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = settings.gitToken,
                    onValueChange = { v -> onUpdateSettings { it.copy(gitToken = v) } },
                    label = { Text("GitHub Personal Access Token (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                HorizontalDivider(color = palette.borderSubtle)
                Spacer(Modifier.height(12.dp))
                SectionHeader("Terminal & Multi-Language Runner")
                Spacer(Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Enable Wandbox Cloud Fallback (Secondary)",
                    subtitle = "Disabled by default. Primary execution runs directly inside RonIDE Terminal via pkg/apt runtimes.",
                    checked = settings.enableCloudFallbackRunner,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(enableCloudFallbackRunner = v) } }
                )
                if (settings.enableCloudFallbackRunner) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = settings.customRunnerUrl,
                        onValueChange = { v -> onUpdateSettings { it.copy(customRunnerUrl = v) } },
                        label = { Text("Custom Cloud Runner URL (optional)") },
                        placeholder = { Text("Leave blank for default Wandbox Linux API") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_custom_runner_url")
                    )
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    val palette = LocalSyntaxPalette.current
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = palette.accent,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.gutterText)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
