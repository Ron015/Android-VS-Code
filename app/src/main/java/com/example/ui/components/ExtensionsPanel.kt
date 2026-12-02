package com.example.ui.components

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.terminal.MultiLanguageRunner
import com.example.data.terminal.RunnerRuntimeSpec
import com.example.data.terminal.TermuxExtensionPkg
import com.example.data.terminal.TermuxPkgCategory
import com.example.data.terminal.TermuxRuntimeRegistry
import com.example.ui.theme.LocalSyntaxPalette
import com.example.ui.viewmodel.MissingRuntimePrompt

/**
 * VS Code / Termux style Languages & Extensions panel inside the RonIDE workspace drawer.
 * Installs & manages language runtimes and Linux tools directly in the active Termux PTY via `pkg` / `apt`.
 */
@Composable
fun ExtensionsPanel(
    installedIds: Set<String>,
    installingIds: Set<String>,
    onInstallPackage: (TermuxExtensionPkg) -> Unit,
    onUninstallPackage: (TermuxExtensionPkg) -> Unit,
    onInstallCustomPackage: (String) -> Unit,
    onRunPkgUpdate: () -> Unit,
    onRefreshInstalled: () -> Unit,
    onCreateStarter: (RunnerRuntimeSpec) -> Unit,
    onOpenTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSyntaxPalette.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(TermuxPkgCategory.ALL) }
    var customPkgInput by remember { mutableStateOf("") }

    val filtered = remember(searchQuery, selectedCategory, installedIds) {
        TermuxRuntimeRegistry.catalog.filter { pkg ->
            val catOk = when (selectedCategory) {
                TermuxPkgCategory.ALL -> true
                TermuxPkgCategory.INSTALLED -> pkg.id in installedIds
                else -> pkg.category == selectedCategory
            }
            val queryOk = searchQuery.isBlank() ||
                pkg.displayName.contains(searchQuery, ignoreCase = true) ||
                pkg.pkgName.contains(searchQuery, ignoreCase = true) ||
                pkg.description.contains(searchQuery, ignoreCase = true)
            catOk && queryOk
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.surfaceChrome)
            .testTag("extensions_panel")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "EXTENSIONS & LANGUAGES",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${installedIds.size} installed in Termux • pkg / apt",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.gutterText
                )
            }
            IconButton(
                onClick = onRunPkgUpdate,
                modifier = Modifier.size(34.dp).testTag("ext_pkg_update_btn")
            ) {
                Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = "Run pkg update", tint = palette.accent, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = onRefreshInstalled,
                modifier = Modifier.size(34.dp).testTag("ext_refresh_btn")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh installed runtimes", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
            }
        }

        // Search Box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.gutterText, modifier = Modifier.size(16.dp))
            CompactIdeInput(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search python, clang, nodejs, rust, git...",
                modifier = Modifier.weight(1f).testTag("ext_search_input")
            )
        }

        Spacer(Modifier.height(8.dp))

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TermuxPkgCategory.entries.forEach { cat ->
                val active = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) palette.accent.copy(alpha = 0.22f) else palette.surfaceElevated)
                        .border(1.dp, if (active) palette.accent else palette.borderSubtle, RoundedCornerShape(8.dp))
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
                        .testTag("ext_cat_${cat.name.lowercase()}")
                ) {
                    Text(
                        text = if (cat == TermuxPkgCategory.INSTALLED) "${cat.label} (${installedIds.size})" else cat.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) palette.accent else palette.textPrimary,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Custom pkg install quick input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompactIdeInput(
                value = customPkgInput,
                onValueChange = { customPkgInput = it },
                placeholder = "Custom pkg install (e.g. jq tree)",
                modifier = Modifier.weight(1f).testTag("ext_custom_pkg_input")
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = palette.accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = customPkgInput.isNotBlank()) {
                        onInstallCustomPackage(customPkgInput)
                        customPkgInput = ""
                    }
                    .testTag("ext_custom_pkg_install_btn")
            ) {
                Text(
                    text = "pkg+",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF062033),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = palette.borderSubtle)

        // Package Catalog List
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(10.dp)
        ) {
            if (installingIds.isNotEmpty()) {
                item(key = "installing_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.accent.copy(alpha = 0.14f))
                            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenTerminal)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent
                        )
                        Text(
                            text = "Installing in Termux session... Tap to view live output",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    }
                }
            }

            items(filtered, key = { it.id }) { pkg ->
                val isInstalled = pkg.id in installedIds
                val isInstalling = pkg.id in installingIds
                val starterSpec = pkg.language?.let { MultiLanguageRunner.specFor(it) }

                ExtensionPackageCard(
                    pkg = pkg,
                    isInstalled = isInstalled,
                    isInstalling = isInstalling,
                    hasStarter = starterSpec != null,
                    onInstall = { onInstallPackage(pkg) },
                    onUninstall = { onUninstallPackage(pkg) },
                    onCreateStarter = { starterSpec?.let(onCreateStarter) }
                )
            }
        }
    }
}

@Composable
private fun ExtensionPackageCard(
    pkg: TermuxExtensionPkg,
    isInstalled: Boolean,
    isInstalling: Boolean,
    hasStarter: Boolean,
    onInstall: () -> Unit,
    onUninstall: () -> Unit,
    onCreateStarter: () -> Unit
) {
    val palette = LocalSyntaxPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.surfaceElevated)
            .border(
                width = 1.dp,
                color = if (isInstalled) palette.runGreen.copy(alpha = 0.45f) else palette.borderSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(10.dp)
            .testTag("ext_card_${pkg.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isInstalled) Icons.Rounded.CheckCircle else Icons.Rounded.Extension,
                contentDescription = null,
                tint = if (isInstalled) palette.runGreen else palette.accent,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pkg.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "pkg: ${pkg.pkgName}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when {
                            isInstalling -> palette.accent.copy(alpha = 0.2f)
                            isInstalled -> palette.runGreen.copy(alpha = 0.18f)
                            else -> palette.gutterBg
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = when {
                        isInstalling -> "Installing..."
                        isInstalled -> "Installed"
                        else -> "Available"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isInstalling -> palette.accent
                        isInstalled -> palette.runGreen
                        else -> palette.gutterText
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Text(
            text = pkg.description,
            style = MaterialTheme.typography.bodySmall,
            color = palette.gutterText,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isInstalled) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isInstalling, onClick = onInstall)
                        .testTag("ext_install_${pkg.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isInstalling) {
                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = Color(0xFF062033))
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = "Install ${pkg.displayName}", tint = Color(0xFF062033), modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = if (isInstalling) "Installing..." else "Install",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF062033),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.gutterBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                        .clickable(onClick = onUninstall)
                        .testTag("ext_uninstall_${pkg.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Uninstall ${pkg.displayName}", tint = palette.gutterText, modifier = Modifier.size(14.dp))
                        Text("Remove", style = MaterialTheme.typography.labelSmall, color = palette.gutterText)
                    }
                }
            }

            if (hasStarter) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.gutterBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                        .clickable(onClick = onCreateStarter)
                        .testTag("ext_starter_${pkg.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.NoteAdd, contentDescription = "Create starter file", tint = palette.textPrimary, modifier = Modifier.size(14.dp))
                        Text("Starter", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                    }
                }
            }
        }
    }
}

/**
 * Prompts the developer when running a file whose language runtime is not yet installed in Termux,
 * offering 1-tap `pkg`/`apt` installation inside the live Termux PTY session.
 */
@Composable
fun MissingRuntimeInstallDialog(
    prompt: MissingRuntimePrompt,
    cloudFallbackEnabled: Boolean,
    onInstallAndRun: () -> Unit,
    onInstallOnly: () -> Unit,
    onOpenExtensions: () -> Unit,
    onRunCloudFallback: (enableFirst: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSyntaxPalette.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceChrome,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = palette.accent)
                Text(
                    text = "${prompt.pkg.displayName} Not Installed",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "To run ${prompt.fileName} directly inside Termux, install '${prompt.pkg.pkgName}' first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.editorBg)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "$ ${prompt.pkg.installCommand}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = palette.accent
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onInstallAndRun,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.runGreen, contentColor = Color(0xFF042F1E)),
                        modifier = Modifier.fillMaxWidth().testTag("missing_runtime_install_run_btn")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Install via Termux & Run", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onInstallOnly,
                        modifier = Modifier.fillMaxWidth().testTag("missing_runtime_install_only_btn")
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Install in Termux Only")
                    }
                    if (cloudFallbackEnabled) {
                        OutlinedButton(
                            onClick = { onRunCloudFallback(false) },
                            modifier = Modifier.fillMaxWidth().testTag("missing_runtime_wandbox_btn")
                        ) {
                            Icon(Icons.Rounded.Cloud, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run via Wandbox (Secondary)")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenExtensions, modifier = Modifier.testTag("missing_runtime_extensions_btn")) {
                Text("Extensions")
            }
        },
        dismissButton = {
            Row {
                if (!cloudFallbackEnabled) {
                    TextButton(
                        onClick = { onRunCloudFallback(true) },
                        modifier = Modifier.testTag("missing_runtime_enable_wandbox_btn")
                    ) {
                        Text("Use Wandbox", color = palette.gutterText)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
